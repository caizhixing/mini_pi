package com.mini.pi.shared.device

import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.Shell
import com.mini.pi.core.ShellResult
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.platform.JvmWorkspace
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.shared.domain.ToolGateProvider
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

internal class DeviceToolSetTest {
    private val root: File = Files.createTempDirectory("device-toolset").toFile()

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun defaultNames() = runTest {
        val tools = DeviceToolSetCore.assemble(JvmWorkspace(root), NoShell, RecordingGateProvider(), FULL)

        assertEquals(listOf("read", "write", "ls", "device_capabilities"), tools.map { it.spec.name })
        assertEquals(DeviceToolSetCore.names(), tools.map { it.spec.name })
        assertFalse(tools.any { it.spec.name == "bash" })
        assertFalse(tools.any { it.spec.name == "edit" })
    }

    @Test
    fun deviceCapabilitiesReportsEveryCapability() = runTest {
        val tool = DeviceToolSetCore.assemble(JvmWorkspace(root), NoShell, RecordingGateProvider(), PARTIAL)
            .single { it.spec.name == "device_capabilities" }

        val result = tool.execute(ToolCall("c1", "device_capabilities", "{}"))

        assertFalse(result.isError)
        val lines = result.content.lines()
        assertEquals(Capability.entries.size, lines.size)
        assertTrue(lines.contains("WORKSPACE\tgranted=GRANTED\teffective=true"))
        assertTrue(lines.contains("ACCESSIBILITY_OBSERVE\tgranted=MISSING\teffective=false"))
        assertTrue(lines.contains("POST_NOTIFICATIONS\tgranted=GRANTED\teffective=false detail=通知权限已授予但通知开关关闭"))
    }

    @Test
    fun deviceCapabilitiesRejectsArguments() = runTest {
        val tool = DeviceToolSetCore.assemble(JvmWorkspace(root), NoShell, RecordingGateProvider(), FULL)
            .single { it.spec.name == "device_capabilities" }

        val result = tool.execute(ToolCall("c1", "device_capabilities", "{\"extra\":1}"))

        assertTrue(result.isError)
        assertTrue(result.content.contains(DeviceToolErrorCode.INVALID_ARGUMENT.code))
        assertTrue(result.content.contains("retryable=true"))
    }

    @Test
    fun missingWorkspaceReturnsNeedsPermission() = runTest {
        val gate = RecordingGateProvider()
        val tools = DeviceToolSetCore.assemble(JvmWorkspace(root), NoShell, gate, NO_WORKSPACE)

        val result = tools.single { it.spec.name == "read" }.execute(ToolCall("c1", "read", "{\"path\":\"a.txt\"}"))

        assertTrue(result.isError)
        assertTrue(result.content.contains(DeviceToolErrorCode.NEEDS_PERMISSION.code))
        assertTrue(result.content.contains("capability=WORKSPACE"))
        assertTrue(result.content.contains("status=MISSING"))
        assertTrue(result.content.contains("retryable=false"))
        assertEquals(emptyList<String>(), gate.requestedTools)
    }

    @Test
    fun ineffectiveWorkspaceIsDistinguishedFromMissing() = runTest {
        val tools = DeviceToolSetCore.assemble(JvmWorkspace(root), NoShell, RecordingGateProvider(), INEFFECTIVE)

        val result = tools.single { it.spec.name == "ls" }.execute(ToolCall("c1", "ls", "{}"))

        assertTrue(result.isError)
        assertTrue(result.content.contains("status=GRANTED_BUT_INEFFECTIVE"))
        assertTrue(result.content.contains("retryable=false"))
    }

    @Test
    fun writeAsksGateForWriteAndDeniedDoesNotExecute() = runTest {
        val gate = RecordingGateProvider(decision = ConfirmationDecision.DENY)
        val tools = DeviceToolSetCore.assemble(JvmWorkspace(root), NoShell, gate, FULL)

        val result = tools.single { it.spec.name == "write" }
            .execute(ToolCall("c1", "write", "{\"path\":\"denied.txt\",\"content\":\"secret\"}"))

        assertTrue(result.isError)
        assertTrue(result.content.contains(DeviceToolErrorCode.UNSUPPORTED.code))
        assertTrue(result.content.contains("retryable=false"))
        assertFalse(result.content.contains("需要用户确认"))
        assertEquals(listOf("write"), gate.requestedTools)
        assertEquals("denied.txt", gate.requests.single().command)
        assertFalse(File(root, "denied.txt").exists())
    }

    @Test
    fun writeAllowedPersistsFile() = runTest {
        val tools = DeviceToolSetCore.assemble(JvmWorkspace(root), NoShell, RecordingGateProvider(), FULL)

        val result = tools.single { it.spec.name == "write" }
            .execute(ToolCall("c1", "write", "{\"path\":\"kept.txt\",\"content\":\"hello\"}"))

        assertFalse(result.isError)
        assertEquals("hello", File(root, "kept.txt").readText())
    }

    @Test
    fun readAndLsDoNotAskForConfirmation() = runTest {
        val gate = RecordingGateProvider(decision = ConfirmationDecision.DENY)
        val tools = DeviceToolSetCore.assemble(JvmWorkspace(root), NoShell, gate, FULL)
        File(root, "note.txt").writeText("observable")

        val read = tools.single { it.spec.name == "read" }.execute(ToolCall("c1", "read", "{\"path\":\"note.txt\"}"))
        val ls = tools.single { it.spec.name == "ls" }.execute(ToolCall("c2", "ls", "{}"))

        assertFalse(read.isError)
        assertTrue(read.content.contains("observable"))
        assertFalse(ls.isError)
        assertEquals(emptyList<String>(), gate.requestedTools)
    }

    private class RecordingGateProvider(private val decision: ConfirmationDecision = ConfirmationDecision.ALLOW) :
        ToolGateProvider {
        val requestedTools: MutableList<String> = mutableListOf()
        val requests: MutableList<ConfirmationRequest> = mutableListOf()

        override fun gateFor(toolName: String) = com.mini.pi.core.ConfirmationGate { request ->
            requestedTools += toolName
            requests += request
            decision
        }
    }

    private object NoShell : Shell {
        override suspend fun run(command: String, cwd: String, timeoutMs: Long): ShellResult =
            ShellResult(command = command, stdout = "", stderr = "设备端不执行命令", exitCode = 1)

        override fun killAll() = Unit
    }

    private companion object {
        val FULL: CapabilityView = CapabilityView { capability ->
            CapabilityState(capability, CapabilityStatus.GRANTED, effective = true)
        }
        val NO_WORKSPACE: CapabilityView = CapabilityView { capability ->
            if (capability == Capability.WORKSPACE) {
                CapabilityState(capability, CapabilityStatus.MISSING, effective = false)
            } else {
                CapabilityState(capability, CapabilityStatus.GRANTED, effective = true)
            }
        }
        val INEFFECTIVE: CapabilityView = CapabilityView { capability ->
            if (capability == Capability.WORKSPACE) {
                CapabilityState(capability, CapabilityStatus.NOT_APPLICABLE, effective = false)
            } else {
                CapabilityState(capability, CapabilityStatus.GRANTED, effective = true)
            }
        }
        val PARTIAL: CapabilityView = CapabilityView { capability ->
            when (capability) {
                Capability.WORKSPACE -> CapabilityState(capability, CapabilityStatus.GRANTED, effective = true)
                Capability.POST_NOTIFICATIONS ->
                    CapabilityState(capability, CapabilityStatus.GRANTED, effective = false, detail = "通知权限已授予但通知开关关闭")
                else -> CapabilityState(capability, CapabilityStatus.MISSING, effective = false)
            }
        }
    }
}

internal class DeviceCapabilityNeedTest {
    private val missing = CapabilityState(Capability.WORKSPACE, CapabilityStatus.MISSING, effective = false)
    private val ineffective = CapabilityState(Capability.WORKSPACE, CapabilityStatus.NOT_APPLICABLE, effective = false)
    private val granted = CapabilityState(Capability.WORKSPACE, CapabilityStatus.GRANTED, effective = true)

    @Test
    fun absentStateIsMissing() {
        val need = CapabilityView { null }.needFor(Capability.WORKSPACE)

        assertEquals(CapabilityNeed.Missing(Capability.WORKSPACE), need)
    }

    @Test
    fun failedStatusIsMissing() {
        assertEquals(CapabilityNeed.Missing(Capability.WORKSPACE), CapabilityView { missing }.needFor(Capability.WORKSPACE))
        assertEquals(
            CapabilityNeed.Missing(Capability.WORKSPACE),
            CapabilityView { CapabilityState(Capability.WORKSPACE, CapabilityStatus.DENIED, false) }
                .needFor(Capability.WORKSPACE),
        )
    }

    @Test
    fun ineffectiveStatusIsIneffective() {
        assertEquals(
            CapabilityNeed.Ineffective(Capability.WORKSPACE),
            CapabilityView { ineffective }.needFor(Capability.WORKSPACE),
        )
        assertEquals(
            CapabilityNeed.Ineffective(Capability.WORKSPACE),
            CapabilityView { CapabilityState(Capability.WORKSPACE, CapabilityStatus.GRANTED, false) }
                .needFor(Capability.WORKSPACE),
        )
    }

    @Test
    fun grantedAndEffectiveIsNone() {
        assertEquals(CapabilityNeed.None, CapabilityView { granted }.needFor(Capability.WORKSPACE))
    }
}

internal class DeviceToolFailureTest {
    @Test
    fun retryableOnlyForFixableArguments() {
        assertEquals(
            true,
            DeviceToolFailure(DeviceToolErrorCode.INVALID_ARGUMENT, "bad").isRetryable,
        )
        assertEquals(true, DeviceToolFailure(DeviceToolErrorCode.NOT_FOUND, "missing").isRetryable)
        assertEquals(
            false,
            DeviceToolFailure(
                DeviceToolErrorCode.NEEDS_PERMISSION,
                "perm",
                CapabilityNeed.Missing(Capability.WORKSPACE),
            ).isRetryable,
        )
        assertEquals(false, DeviceToolFailure(DeviceToolErrorCode.UNSUPPORTED, "no").isRetryable)
    }

    @Test
    fun describeCarriesErrorCodeAndCapability() {
        val detailed = DeviceToolFailure(
            DeviceToolErrorCode.NEEDS_PERMISSION,
            "请先授权",
            CapabilityNeed.Ineffective(Capability.WORKSPACE),
        ).describe()
        val plain = DeviceToolFailure(DeviceToolErrorCode.INVALID_ARGUMENT, "bad").describe()

        assertTrue(detailed.startsWith("error=NEEDS_PERMISSION capability=WORKSPACE status=GRANTED_BUT_INEFFECTIVE"))
        assertTrue(detailed.contains("retryable=false"))
        assertTrue(detailed.lines().last() == "请先授权")
        assertTrue(plain.startsWith("error=INVALID_ARGUMENT retryable=true"))
        assertFalse(plain.contains("capability="))
    }

    @Test
    fun successAndFailureResultsKeepCallIdentity() {
        val call = ToolCall("c9", "ls", "{}")
        val success = DeviceToolResults.success(call, "content", terminate = true)
        val failure = DeviceToolResults.failure(call, DeviceToolFailure(DeviceToolErrorCode.UNSUPPORTED, "nope"))

        assertEquals("c9", success.toolCallId)
        assertEquals("ls", success.toolName)
        assertEquals("content", success.content)
        assertTrue(success.terminate)
        assertFalse(success.isError)
        assertTrue(failure.isError)
        assertFalse(failure.terminate)
        assertTrue(failure.content.contains("error=UNSUPPORTED"))
    }

    @Test
    fun needsPermissionNamesCapability() {
        val call = ToolCall("c7", "write", "{}")
        val result = DeviceToolResults.needsPermission(call, Capability.WORKSPACE, "需要授权", ineffective = true)

        assertTrue(result.isError)
        assertTrue(result.content.startsWith("error=NEEDS_PERMISSION capability=WORKSPACE"))
        assertTrue(result.content.contains("能力已授权但当前不可用：需要授权"))
    }
}

internal class DevicePromptRulesTest {
    @Test
    fun safetyRulesContainFourDistinctRules() {
        val rules = DevicePromptRules.safetyRules

        assertEquals(4, rules.size)
        assertTrue(rules[0].startsWith("先观察再操作"))
        assertTrue(rules[1].contains("app_launch"))
        assertTrue(rules[2].startsWith("危险动作先确认"))
        assertTrue(rules[3].startsWith("不操作本 App 与权限弹窗"))
        assertTrue(DevicePromptRules.all.size == 5)
    }
}
