package com.mini.pi.shared.device

import com.mini.pi.core.ChatMessage
import com.mini.pi.core.MessageRole
import com.mini.pi.core.EmptyPromptBuilder
import com.mini.pi.core.EnvironmentInfo
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.LlmProvider
import com.mini.pi.core.LlmRequest
import com.mini.pi.core.NoopCompactor
import com.mini.pi.core.PromptBuilder
import com.mini.pi.core.ProviderEvent
import com.mini.pi.core.Shell
import com.mini.pi.core.ShellResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.Workspace
import com.mini.pi.core.platform.JvmWorkspace
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.shared.domain.ChatEngineFactory
import com.mini.pi.shared.domain.EnginePaths
import com.mini.pi.shared.domain.ToolGateProvider
import com.mini.pi.shared.domain.impl.ChatEngineImpl
import com.mini.pi.shared.domain.impl.FakeClock
import com.mini.pi.shared.domain.impl.FakeSettingsStore
import com.mini.pi.shared.domain.impl.awaitRequestsFor
import com.mini.pi.shared.domain.impl.configuredSettings
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 工厂接线（contract §4 V3-10）：`create` 不新增参数，设备端靠 V3-01 已有的
 * workspace / shell / toolFactory / promptBuilderFactory 四个注入口把设备工具集与设备提示词挂上去。
 * 这里不是直接调工厂：工厂把 provider 硬绑到 OpenAiProvider，测试只能走同签名的 ChatEngineImpl
 * 构造（与 ChatEngineFactory 逐项对齐），并用工厂签名编译期断言「没有新增参数」。
 */
internal class ChatEngineFactoryTest {
    private val root: File = Files.createTempDirectory("factory-device").toFile()

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun defaultToolsUnchanged() = runTest {
        val fixture = fixture(toolFactory = null, promptBuilderFactory = null)
        fixture.engine.initialize()

        fixture.engine.send("hi")
        awaitRequestsFor(fixture.provider.requested)

        assertEquals(DEFAULT_TOOL_NAMES, fixture.provider.requests.last().tools.map { it.name })
    }

    @Test
    fun deviceToolsRegisteredThroughFactory() = runTest {
        val gateProvider = RecordingGateProvider()
        val brokerNames = mutableListOf<String>()
        val fixture = fixture(
            toolFactory = { gate ->
                brokerNames += gate.javaClass.simpleName
                DeviceToolSetCore.assemble(workspace(), NoShell, gateProvider, FULL)
            },
            promptBuilderFactory = null,
        )
        fixture.engine.initialize()

        fixture.engine.send("hi")
        awaitRequestsFor(fixture.provider.requested)

        assertEquals(DEVICE_TOOL_NAMES, fixture.provider.requests.last().tools.map { it.name })
        assertEquals(listOf("ConfirmationBroker"), brokerNames)
    }

    @Test
    fun promptBuilderFactoryReceivesEnvironment() = runTest {
        val environments = mutableListOf<EnvironmentInfo>()
        val fixture = fixture(
            toolFactory = { gate -> DeviceToolSetCore.assemble(workspace(), NoShell, gate, FULL) },
            promptBuilderFactory = { environment ->
                environments += environment
                SimplePromptBuilder { DevicePromptRules.all.joinToString(LINE) }
            },
        )
        fixture.engine.initialize()

        fixture.engine.send("hi")
        awaitRequestsFor(fixture.provider.requested)

        val systemPrompt = fixture.provider.requests.last().messages.single { it.role == MessageRole.SYSTEM }.content
        DevicePromptRules.all.forEach { assertTrue(systemPrompt.contains(it)) }
        assertEquals(workspace().rootPath, environments.single().cwd)
        assertEquals("windows", environments.single().os)
        assertEquals(null, environments.single().extraInstructions)
    }

    @Test
    fun factoryPassesInjectedWorkspaceAndShell() = runTest {
        val workspace = workspace()
        val shell = RecordingShell()
        val provider = RecordingProvider()
        val engine = ChatEngineImpl(
            settingsStore = FakeSettingsStore(configuredSettings),
            workspace = workspace,
            shell = shell,
            providerFactory = { provider },
            compactorFactory = { _, _ -> NoopCompactor },
            promptBuilderFactory = { environment -> SimplePromptBuilder { "cwd=" + environment.cwd } },
            sessionsDir = File(root, "sessions").apply { mkdirs() },
            clock = FakeClock(),
            parentScope = fixtureScope(),
            osName = "windows",
            toolFactory = { gate -> DeviceToolSetCore.assemble(workspace, shell, gate, FULL) },
        )

        engine.initialize()
        engine.send("hi")
        awaitRequestsFor(provider.requested)
        engine.close()

        assertEquals(listOf("read", "write", "ls", "device_capabilities"), provider.requests.last().tools.map { it.name })
        assertEquals(1, shell.killAllCalls)
    }

    @Test
    fun factoryKeepsFrozenParameters() {
        val create = ChatEngineFactory::class.java.declaredMethods.single { it.name == "create" }

        assertEquals(7, create.parameterCount)
        assertNotNull(create.parameterAnnotations)
    }

    private fun TestScope.fixture(
        toolFactory: ((ToolGateProvider) -> List<AgentTool>)?,
        promptBuilderFactory: ((EnvironmentInfo) -> PromptBuilder)?,
    ): Fixture {
        val provider = RecordingProvider()
        val engine = ChatEngineImpl(
            settingsStore = FakeSettingsStore(configuredSettings),
            workspace = workspace(),
            shell = NoShell,
            providerFactory = { provider },
            compactorFactory = { _, _ -> NoopCompactor },
            promptBuilderFactory = promptBuilderFactory ?: { EmptyPromptBuilder },
            sessionsDir = File(root, "sessions").apply { mkdirs() },
            clock = FakeClock(),
            parentScope = fixtureScope(),
            osName = "windows",
            toolFactory = toolFactory,
        )
        return Fixture(engine, provider)
    }

    private fun TestScope.fixtureScope(): CoroutineScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))

    private fun workspace(): Workspace = JvmWorkspace(File(root, "workspace").apply { mkdirs() })

    private fun paths(): EnginePaths {
        val data = File(root, "data")
        return EnginePaths(
            dataDir = data,
            workspaceDir = File(data, "workspace"),
            sessionsDir = File(data, "sessions"),
            osName = "windows",
        )
    }

    private data class Fixture(val engine: ChatEngineImpl, val provider: RecordingProvider)

    private class RecordingProvider : LlmProvider {
        val requests: MutableList<LlmRequest> = mutableListOf()
        val requested = CompletableDeferred<LlmRequest>()
        override val name: String = "recording"

        override fun complete(request: LlmRequest): Flow<ProviderEvent> = flow {
            requests += request
            requested.complete(request)
            emit(ProviderEvent.Failed(ErrorCategory.MODEL, "recording provider 不返回内容"))
        }
    }

    private class SimplePromptBuilder(private val render: (EnvironmentInfo) -> String) : PromptBuilder {
        override suspend fun build(environment: EnvironmentInfo): String = render(environment)
    }

    private class RecordingGateProvider : ToolGateProvider {
        override fun gateFor(toolName: String) =
            com.mini.pi.core.ConfirmationGate { com.mini.pi.core.ConfirmationDecision.ALLOW }
    }

    private object NoShell : Shell {
        override suspend fun run(command: String, cwd: String, timeoutMs: Long): ShellResult =
            ShellResult(command = command, stdout = "", stderr = "设备端不执行命令", exitCode = 1)

        override fun killAll() = Unit
    }

    private class RecordingShell : Shell {
        var killAllCalls: Int = 0

        override suspend fun run(command: String, cwd: String, timeoutMs: Long): ShellResult =
            ShellResult(command = command, stdout = "", stderr = "", exitCode = 0)

        override fun killAll() {
            killAllCalls += 1
        }
    }

    private companion object {
        const val LINE = "\n"
        val DEFAULT_TOOL_NAMES = listOf("read", "write", "edit", "bash", "ls")
        val DEVICE_TOOL_NAMES = listOf("read", "write", "ls", "device_capabilities")
        val FULL: CapabilityView = CapabilityView { capability ->
            CapabilityState(capability, CapabilityStatus.GRANTED, effective = true)
        }
    }
}
