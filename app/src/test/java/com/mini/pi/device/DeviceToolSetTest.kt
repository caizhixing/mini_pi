package com.mini.pi.device

import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationGate
import com.mini.pi.core.EnvironmentInfo
import com.mini.pi.core.ToolCall
import com.mini.pi.core.Workspace
import com.mini.pi.core.platform.JvmWorkspace
import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus
import com.mini.pi.shared.device.CapabilityView
import com.mini.pi.shared.device.DevicePromptRules
import com.mini.pi.shared.domain.ToolGateProvider
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * contract §4 V3-10 的三条设备侧验收：默认名单不带 bash/edit、缺能力结构化失败、
 * prompt 四句安全规则各占一个独立子串。工具内容本身由 :shared `DeviceToolSetTest` 覆盖，
 * 这里只验 :app 的接线（Workspace 能力与 gate 来源）。
 */
class DeviceToolSetTest {
    private val temp = Files.createTempDirectory("device-tool-set").toFile()
    private val workspace: Workspace = JvmWorkspace(temp)

    @After
    fun cleanUp() {
        temp.deleteRecursively()
    }

    @Test
    fun defaultNames() {
        val names = DeviceToolSet.create(workspace, UnprobedCapabilities, RecordingGateProvider())
            .map { it.spec.name }

        assertEquals(listOf("read", "write", "ls", "device_capabilities", "ui_observe", "ui_wait"), names)
        assertEquals(names, DeviceToolSetFactory.names())
        assertFalse(names.contains("bash"))
        assertFalse(names.contains("edit"))
    }

    @Test
    fun factoryUsesUnprobedCapabilitiesWhenSourceMissing() {
        assertEquals(UnprobedCapabilities, DeviceToolSetFactory.capabilities(null))
        val injected: CapabilityView = CapabilityView { capability ->
            CapabilityState(capability, CapabilityStatus.MISSING, effective = false)
        }
        assertEquals(injected, DeviceToolSetFactory.capabilities(injected))
        assertEquals(
            CapabilityState(Capability.WORKSPACE, CapabilityStatus.GRANTED, effective = true),
            DeviceToolSetFactory.workspaceState(),
        )
        val defaultTools = DeviceToolSetFactory.create(workspace, capabilities = null, RecordingGateProvider())
        assertEquals(DeviceToolSetFactory.names(), defaultTools.map { it.spec.name })
    }

    @Test
    fun shelllessDeviceFailsLoudly() = runTest {
        val result = DeviceToolSet.DeviceShell.run("id", "/", 1_000L)

        assertEquals(126, result.exitCode)
        assertFalse(result.timedOut)
        assertTrue(result.stderr.contains("不提供 shell"))
        DeviceToolSet.DeviceShell.killAll()
    }

    @Test
    fun writeAsksGateProvider() = runTest {
        val gate = RecordingGateProvider(ConfirmationDecision.DENY)
        val tools = DeviceToolSet.create(workspace, UnprobedCapabilities, gate)
        val result = tools.single { it.spec.name == "write" }.execute(call("write", """{"path":"a.txt","content":"x"}"""))

        assertEquals(listOf("write"), gate.requestedTools)
        assertTrue(result.isError)
        assertTrue(result.content.contains("UNSUPPORTED"))
        assertFalse(File(temp, "a.txt").exists())
    }

    @Test
    fun readDoesNotAskGate() = runTest {
        val gate = RecordingGateProvider(ConfirmationDecision.DENY)
        File(temp, "note.txt").writeText("hello")
        val result = DeviceToolSet.create(workspace, UnprobedCapabilities, gate)
            .single { it.spec.name == "read" }
            .execute(call("read", """{"path":"note.txt"}"""))

        assertTrue(gate.requestedTools.isEmpty())
        assertFalse(result.isError)
        assertTrue(result.content.contains("hello"))
    }

    @Test
    fun missingWorkspaceReturnsStructuredFailure() = runTest {
        val noWorkspace = CapabilityView { capability ->
            CapabilityState(capability, CapabilityStatus.MISSING, effective = false)
        }
        val result = DeviceToolSet.create(workspace, noWorkspace, RecordingGateProvider())
            .single { it.spec.name == "ls" }
            .execute(call("ls", """{"path":"."}"""))

        assertTrue(result.isError)
        assertTrue(result.content.contains("NEEDS_PERMISSION"))
        assertTrue(result.content.contains(Capability.WORKSPACE.name))
    }

    @Test
    fun uiObserveGatedAtRegistrationPoint() = runTest {
        val result = DeviceToolSet.create(workspace, UnprobedCapabilities, RecordingGateProvider())
            .single { it.spec.name == "ui_observe" }
            .execute(call("ui_observe", "{}"))

        assertTrue(result.isError)
        assertTrue(result.content.contains("NEEDS_PERMISSION"))
        assertTrue(result.content.contains(Capability.ACCESSIBILITY_OBSERVE.name))
    }

    @Test
    fun deviceCapabilitiesReportsWorkspaceGranted() = runTest {
        val result = DeviceToolSet.create(workspace, UnprobedCapabilities, RecordingGateProvider())
            .single { it.spec.name == "device_capabilities" }
            .execute(call("device_capabilities", "{}"))

        assertFalse(result.isError)
        assertTrue(result.content.contains("${Capability.WORKSPACE}\tgranted=${CapabilityStatus.GRANTED}"))
    }

    @Test
    fun unprobedReportsMissingExceptWorkspace() {
        val workspaceState = UnprobedCapabilities.stateOf(Capability.WORKSPACE)

        assertNotNull(workspaceState)
        assertEquals(CapabilityStatus.GRANTED, workspaceState?.status)
        assertEquals(true, workspaceState?.effective)
        assertEquals(CapabilityStatus.MISSING, UnprobedCapabilities.stateOf(Capability.ACCESSIBILITY_OBSERVE)?.status)
    }

    private fun call(name: String, arguments: String): ToolCall =
        ToolCall(id = "call-1", name = name, argumentsJson = arguments)

    private class RecordingGateProvider(private val decision: ConfirmationDecision = ConfirmationDecision.ALLOW) :
        ToolGateProvider {
        val requestedTools: MutableList<String> = mutableListOf()

        override fun gateFor(toolName: String): ConfirmationGate = ConfirmationGate {
            requestedTools += toolName
            decision
        }
    }
}
