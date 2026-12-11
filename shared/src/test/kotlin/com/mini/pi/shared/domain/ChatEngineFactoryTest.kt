package com.mini.pi.shared.domain

import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationGate
import com.mini.pi.core.EnvironmentInfo
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.LlmProvider
import com.mini.pi.core.LlmRequest
import com.mini.pi.core.PromptBuilder
import com.mini.pi.core.ProviderEvent
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.Workspace
import com.mini.pi.core.platform.JvmWorkspace
import com.mini.pi.core.prompt.PicoPromptBuilder
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.shared.domain.impl.FakeSettingsStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ChatEngineFactoryTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun createMakesDirectoriesAndInitializesUnconfiguredEngine() = runTest {
        val dataDir = temp.newFolder("data")
        val paths = EnginePaths(
            dataDir = dataDir,
            workspaceDir = File(dataDir, "workspace"),
            sessionsDir = File(dataDir, "sessions"),
            osName = "TestOS",
        )
        val engine = ChatEngineFactory.create(paths, FakeSettingsStore(AppSettings()), backgroundScope)
        try {
            assertFalse(engine.initialize())
            assertTrue(paths.workspaceDir.isDirectory)
            assertTrue(paths.sessionsDir.isDirectory)
        } finally {
            engine.close()
        }
    }

    @Test
    fun defaultToolsUnchanged() = runTest {
        val provider = RecordingProvider()
        val engine = engine(provider)

        promptAndSettle(engine, provider)

        assertEquals(DEFAULT_TOOL_NAMES, toolNames(provider))
        engine.close()
    }

    @Test
    fun customToolFactoryReplacesDefaults() = runTest {
        val provider = RecordingProvider()
        val requestedTools = mutableListOf<String>()
        val engine = engine(
            provider,
            toolFactory = { gateProvider ->
                requestedTools += GATED_TOOL
                listOf(GatedTool(GATED_TOOL, gateProvider.gateFor(GATED_TOOL)))
            },
        )

        promptAndSettle(engine, provider)

        assertEquals(listOf(GATED_TOOL), toolNames(provider))
        assertEquals(listOf(GATED_TOOL), requestedTools)
        engine.close()
    }

    @Test
    fun usesInjectedWorkspace() = runTest {
        val injected = JvmWorkspace(temp.newFolder("injected"))
        val prompt = RecordingPromptBuilder(PicoPromptBuilder(injected, environment()))

        engine(RecordingProvider(), workspace = injected, promptBuilderFactory = { prompt }).let { engine ->
            engine.initialize()
            assertEquals(injected.rootPath, prompt.environments.single().cwd)
            engine.close()
        }
    }

    private suspend fun TestScope.promptAndSettle(engine: ChatEngine, provider: RecordingProvider) {
        engine.initialize()
        engine.send("hi")
        val deadline = System.nanoTime() + 10_000_000_000L
        while (provider.requests.isEmpty() && System.nanoTime() < deadline) {
            advanceUntilIdle()
        }
    }

    private fun toolNames(provider: RecordingProvider): List<String> =
        provider.requests.last().tools.map { it.name }

    private fun TestScope.engine(
        provider: LlmProvider,
        workspace: Workspace? = null,
        toolFactory: ((ToolGateProvider) -> List<AgentTool>)? = null,
        promptBuilderFactory: (EnvironmentInfo) -> PromptBuilder = { environment ->
            PicoPromptBuilder(JvmWorkspace(File(temp.root, "workspace")), environment)
        },
        providerFactory: (AppSettings) -> LlmProvider = { provider },
    ): ChatEngine {
        val dataDir = temp.newFolder()
        return ChatEngineFactory.create(
            paths = EnginePaths(
                dataDir = dataDir,
                workspaceDir = File(dataDir, "workspace"),
                sessionsDir = File(dataDir, "sessions"),
                osName = "TestOS",
            ),
            settingsStore = FakeSettingsStore(
                AppSettings(baseUrl = "https://example.invalid", apiKey = "test-key", model = "test-model"),
            ),
            parentScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)),
            workspace = workspace,
            providerFactory = providerFactory,
            toolFactory = toolFactory,
            promptBuilderFactory = promptBuilderFactory,
        )
    }

    private inner class RecordingProvider : LlmProvider {
        val requests = mutableListOf<LlmRequest>()
        override val name: String = "recording"

        override fun complete(request: LlmRequest): Flow<ProviderEvent> = flow {
            requests += request
            emit(ProviderEvent.Failed(ErrorCategory.MODEL, "recording provider"))
        }
    }

    private class RecordingPromptBuilder(private val delegate: PromptBuilder) : PromptBuilder {
        val environments = mutableListOf<EnvironmentInfo>()

        override suspend fun build(environment: EnvironmentInfo): String {
            environments += environment
            return delegate.build(environment)
        }
    }

    private class GatedTool(private val toolName: String, private val gate: ConfirmationGate) : AgentTool {
        override val spec: ToolSpec = ToolSpec(
            name = toolName,
            label = toolName,
            description = "test tool",
            parametersJson = "{\"type\":\"object\"}",
        )

        override suspend fun execute(call: ToolCall): ToolResult {
            val decision: ConfirmationDecision = gate.confirm(com.mini.pi.core.ConfirmationRequest(call.id, toolName, toolName))
            return ToolResult(call.id, toolName, decision.name)
        }
    }

    private companion object {
        const val GATED_TOOL = "device_shell"
        val DEFAULT_TOOL_NAMES = listOf("read", "write", "edit", "bash", "ls")

        fun environment(): EnvironmentInfo = EnvironmentInfo(cwd = "", os = "TestOS", date = "2026-01-01")
    }
}









