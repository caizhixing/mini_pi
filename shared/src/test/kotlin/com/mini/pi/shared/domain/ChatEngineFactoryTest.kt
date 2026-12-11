package com.mini.pi.shared.domain

import com.mini.pi.core.ConfirmationGate
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.EnvironmentInfo
import com.mini.pi.core.MessageRole
import com.mini.pi.core.PromptBuilder
import com.mini.pi.core.Shell
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.Workspace
import com.mini.pi.core.platform.JvmWorkspace
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.core.tool.DefaultTools
import com.mini.pi.shared.domain.impl.FakeShell
import com.mini.pi.shared.domain.impl.FakeSettingsStore
import com.mini.pi.shared.domain.impl.configuredSettings
import java.io.File
import kotlinx.coroutines.test.TestScope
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
    fun customToolFactoryReplacesDefaults() = runTest {
        val requestedTools = mutableListOf<String>()
        val engine = engine(
            toolFactory = { gateProvider ->
                requestedTools += GATED_TOOL
                listOf(GatedTool(GATED_TOOL, gateProvider.gateFor(GATED_TOOL)))
            },
        )

        engine.initialize()

        assertEquals(listOf(GATED_TOOL), requestedTools)
        assertFalse(requestedTools.contains("bash"))
        assertFalse(requestedTools.contains("edit"))
        engine.close()
    }

    @Test
    fun usesInjectedWorkspace() = runTest {
        val injected = JvmWorkspace(temp.newFolder("injected"))

        engine(workspace = injected).let { engine ->
            engine.initialize()
            val prompt = systemPromptOf(engine)
            assertTrue(prompt.contains(injected.rootPath))
            engine.close()
        }
    }

    @Test
    fun defaultPromptUsesPathsWorkspace() = runTest {
        val dataDir = temp.newFolder()
        val paths = EnginePaths(
            dataDir = dataDir,
            workspaceDir = File(dataDir, "workspace"),
            sessionsDir = File(dataDir, "sessions"),
            osName = "TestOS",
        )
        val engine = ChatEngineFactory.create(
            paths = paths,
            settingsStore = FakeSettingsStore(configuredSettings),
            parentScope = backgroundScope,
        )

        File(paths.workspaceDir, "AGENTS.md").writeText("paths-marker")
        engine.initialize()
        assertTrue(systemPromptOf(engine).contains("paths-marker"))
        engine.close()
    }

    @Test
    fun defaultPromptUsesInjectedWorkspace() = runTest {
        val dataDir = temp.newFolder()
        val paths = EnginePaths(
            dataDir = dataDir,
            workspaceDir = File(dataDir, "workspace"),
            sessionsDir = File(dataDir, "sessions"),
            osName = "TestOS",
        )
        paths.workspaceDir.mkdirs()
        File(paths.workspaceDir, "AGENTS.md").writeText("paths-marker")
        val injected = JvmWorkspace(temp.newFolder("injected"))
        File(injected.rootPath, "AGENTS.md").writeText("injected-marker")

        val engine = ChatEngineFactory.create(
            paths = paths,
            settingsStore = FakeSettingsStore(configuredSettings),
            parentScope = backgroundScope,
            workspace = injected,
        )

        engine.initialize()
        val prompt = systemPromptOf(engine)
        assertTrue(prompt.contains("injected-marker"))
        assertFalse(prompt.contains("paths-marker"))
        engine.close()
    }

    @Test
    fun usesInjectedShell() = runTest {
        val shell = FakeShell()

        engine(shell = shell).let { engine ->
            engine.initialize()
            engine.close()
        }

        assertEquals(1, shell.killAllCalls)
    }

    @Test
    fun defaultToolsUnchanged() = runTest {
        val names = DefaultTools.create(JvmWorkspace(temp.newFolder("tools")), FakeShell(), AlwaysAllow)
            .map { it.spec.name }

        assertEquals(listOf("read", "write", "edit", "bash", "ls"), names)
        assertTrue(names.contains("bash"))
        assertTrue(names.contains("edit"))
        assertFalse(names.contains("device_capabilities"))
    }
    private fun systemPromptOf(engine: ChatEngine): String =
        engine.state.value.messages.first { it.role == MessageRole.SYSTEM }.content

    private fun TestScope.engine(
        workspace: Workspace? = null,
        shell: Shell? = null,
        toolFactory: ((ToolGateProvider) -> List<AgentTool>)? = null,
        promptBuilderFactory: ((EnvironmentInfo) -> PromptBuilder)? = null,
    ): ChatEngine {
        val dataDir = temp.newFolder()
        return ChatEngineFactory.create(
            paths = EnginePaths(
                dataDir = dataDir,
                workspaceDir = File(dataDir, "workspace"),
                sessionsDir = File(dataDir, "sessions"),
                osName = "TestOS",
            ),
            settingsStore = FakeSettingsStore(configuredSettings),
            parentScope = backgroundScope,
            workspace = workspace,
            shell = shell,
            toolFactory = toolFactory,
            promptBuilderFactory = promptBuilderFactory,
        )
    }

    private class GatedTool(private val toolName: String, private val gate: ConfirmationGate) : AgentTool {
        override val spec: ToolSpec = ToolSpec(
            name = toolName,
            label = toolName,
            description = "test tool",
            parametersJson = "{\"type\":\"object\"}",
        )

        override suspend fun execute(call: ToolCall): ToolResult {
            val decision = gate.confirm(ConfirmationRequest(call.id, toolName, toolName))
            return ToolResult(call.id, toolName, decision.name)
        }
    }

    private companion object {
        const val GATED_TOOL = "device_shell"

        val AlwaysAllow = ConfirmationGate { com.mini.pi.core.ConfirmationDecision.ALLOW }
    }
}
