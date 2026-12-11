package com.mini.pi.shared.domain.impl

import com.mini.pi.core.ConfirmationGate
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.EnvironmentInfo
import com.mini.pi.core.MessageRole
import com.mini.pi.core.PromptBuilder
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.Workspace
import com.mini.pi.core.platform.JvmWorkspace
import com.mini.pi.core.prompt.PicoPromptBuilder
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.shared.domain.ChatEngine
import com.mini.pi.shared.domain.ChatEngineFactory
import com.mini.pi.shared.domain.EnginePaths
import com.mini.pi.shared.domain.ToolGateProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatEngineFactoryTest {
    @Test
    fun defaultToolsUnchanged() = runTest {
        val prompt = RecordingPromptBuilder(PicoPromptBuilder(JvmWorkspace(workspaceDir(ROOT)), anyEnvironment()))
        val engine = engine(ROOT, promptBuilderFactory = { prompt })

        engine.initialize()

        val systemPrompt = systemPromptOf(engine)
        assertTrue(systemPrompt.contains(DEFAULT_TOOLS_LINE))
        assertEquals(workspaceDir(ROOT).absolutePath, prompt.environments.single().cwd)
        assertEquals(DEFAULT_TOOL_NAMES, engine.toolNames())
        engine.close()
    }

    @Test
    fun customToolFactoryReplacesDefaults() = runTest {
        val requestedGates = mutableListOf<String>()
        val prompt = RecordingPromptBuilder(FixedPromptBuilder(CUSTOM_PROMPT))
        val engine = engine(
            root = ROOT,
            toolFactory = { provider ->
                requestedGates += GATED_TOOL
                listOf(GatedTool(GATED_TOOL, provider.gateFor(GATED_TOOL)))
            },
            promptBuilderFactory = { prompt },
        )

        engine.initialize()

        assertEquals(CUSTOM_PROMPT, systemPromptOf(engine))
        assertEquals(listOf(GATED_TOOL), engine.toolNames())
        assertEquals(listOf(GATED_TOOL), requestedGates)
        engine.close()
    }

    @Test
    fun usesInjectedWorkspace() = runTest {
        val injected = JvmWorkspace(File(ROOT, "injected").apply { mkdirs() })
        val prompt = RecordingPromptBuilder(PicoPromptBuilder(injected, anyEnvironment()))
        val engine = engine(ROOT, workspace = injected, promptBuilderFactory = { prompt })

        engine.initialize()

        assertEquals(injected.rootPath, prompt.environments.single().cwd)
        engine.close()
    }

    @Test
    fun workspaceDefaultsToPathsWorkspace() = runTest {
        val prompt = RecordingPromptBuilder(PicoPromptBuilder(JvmWorkspace(workspaceDir(ROOT)), anyEnvironment()))
        val engine = engine(ROOT, promptBuilderFactory = { prompt })

        engine.initialize()

        assertEquals(workspaceDir(ROOT).absolutePath, prompt.environments.single().cwd)
        engine.close()
    }

    private fun systemPromptOf(engine: ChatEngine): String =
        engine.state.value.messages.single { it.role == MessageRole.SYSTEM }.content

    private fun TestScope.engine(
        root: String,
        workspace: Workspace? = null,
        toolFactory: ((ToolGateProvider) -> List<AgentTool>)? = null,
        promptBuilderFactory: (EnvironmentInfo) -> PromptBuilder = { throw IllegalStateException("未配置 promptBuilderFactory") },
    ): ChatEngine = ChatEngineFactory.create(
        paths = EnginePaths(
            dataDir = File(root, "data"),
            workspaceDir = workspaceDir(root),
            sessionsDir = File(root, "sessions"),
            osName = "Windows 11",
        ),
        settingsStore = FakeSettingsStore(configuredSettings),
        parentScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)),
        workspace = workspace,
        toolFactory = toolFactory,
        promptBuilderFactory = promptBuilderFactory,
    )

    private class RecordingPromptBuilder(private val delegate: PromptBuilder) : PromptBuilder {
        val environments = mutableListOf<EnvironmentInfo>()

        override suspend fun build(environment: EnvironmentInfo): String {
            environments += environment
            return delegate.build(environment)
        }
    }

    private class FixedPromptBuilder(private val prompt: String) : PromptBuilder {
        override suspend fun build(environment: EnvironmentInfo): String = prompt
    }

    private class GatedTool(private val toolName: String, private val gate: ConfirmationGate) : AgentTool {
        override val spec = RecordingTool(toolName).spec

        override suspend fun execute(call: ToolCall): ToolResult {
            val decision = gate.confirm(ConfirmationRequest(call.id, toolName, toolName))
            return ToolResult(call.id, toolName, decision.name)
        }
    }

    private companion object {
        const val ROOT = "build/tmp/factory-default"
        const val DEFAULT_TOOLS_LINE = "read / write / edit / bash / ls"
        const val GATED_TOOL = "device_shell"
        const val CUSTOM_PROMPT = "custom tool prompt"
        val DEFAULT_TOOL_NAMES = listOf("read", "write", "edit", "bash", "ls")

        fun workspaceDir(root: String): File = File(root, "workspace").apply { mkdirs() }

        fun anyEnvironment(): EnvironmentInfo = EnvironmentInfo(
            cwd = File(ROOT, "workspace").absolutePath,
            os = "Windows 11",
            date = "2026-01-01",
        )
    }
}





