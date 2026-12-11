package com.mini.pi.shared.domain.impl

import com.mini.pi.core.AgentEvent
import com.mini.pi.core.ChatMessage
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.MessageEntry
import com.mini.pi.core.MessageRole
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.session.JsonlSessionStore
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.shared.domain.AppSettings
import com.mini.pi.shared.domain.ToolGateProvider
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ChatEngineImplTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun unconfiguredInitializeReturnsFalseAndKeepsUsableEmptyState() = runTest {
        val fixture = newFixture(temp.newFolder("unconfigured"))

        assertFalse(fixture.engine.initialize())

        val state = fixture.engine.state.value
        assertTrue(state.messages.isEmpty())
        assertEquals("", state.sessionId)
        assertEquals(0, fixture.engine.sessions.value.size)
    }

    @Test
    fun newSessionCreatesVersionOneHeaderAndRefreshesSessions() = runTest {
        val fixture = newFixture(temp.newFolder("new-session"))
        fixture.engine.initialize()
        advanceUntilIdle()

        fixture.engine.newSession()

        val files = sessionFiles(fixture.sessionsDir)
        assertEquals(1, files.size)
        assertTrue(files.first().readLines().first().contains("\"version\":1"))
        assertEquals(1, fixture.engine.sessions.value.size)
        assertEquals(fixture.engine.sessions.value.first().id, fixture.engine.state.value.sessionId)
    }

    @Test
    fun configuredInitializeBuildsAgentWithSession() = runTest {
        val fixture = newFixture(temp.newFolder("configured"), configuredSettings)

        assertTrue(fixture.engine.initialize())

        val state = fixture.engine.state.value
        assertTrue(state.sessionId.isNotBlank())
        assertEquals(listOf(MessageRole.SYSTEM), state.messages.map { it.role })
        assertTrue(state.messages.single().content.isNotBlank())
        assertEquals(1, fixture.engine.sessions.value.size)
        assertEquals(configuredSettings.model, fixture.engine.sessions.value.first().model)
    }

    @Test
    fun sendWithoutConfigurationSetsErrorMessage() = runTest {
        val fixture = newFixture(temp.newFolder("send-unconfigured"))
        fixture.engine.initialize()

        fixture.engine.send("你好")
        advanceUntilIdle()

        assertEquals("请先在设置中填写 API Key", fixture.engine.state.value.errorMessage)
    }

    @Test
    fun sendWithConfiguredSettingsPropagatesAgentFailure() = runTest {
        val fixture = newFixture(temp.newFolder("send-configured"), configuredSettings)
        fixture.engine.initialize()
        advanceUntilIdle()
        val events = mutableListOf<AgentEvent>()
        val failures = CompletableDeferred<AgentEvent.Failure>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            fixture.engine.events.collect { event ->
                events += event
                if (event is AgentEvent.Failure) failures.complete(event)
            }
        }

        fixture.engine.send("你好")
        awaitRequests(fixture)
        withContext(Dispatchers.Default) {
            withTimeout(5_000) { failures.await() }
        }
        advanceUntilIdle()

        val failure = events.filterIsInstance<AgentEvent.Failure>().singleOrNull()
        assertNotNull(failure)
        assertEquals(ErrorCategory.MODEL, failure?.category)
        assertFalse(fixture.engine.state.value.errorMessage.isNullOrBlank())
        assertFalse(fixture.engine.state.value.isStreaming)
    }

    @Test
    fun openSessionRestoresProjectedMessagesAndSkipsBrokenLines() = runTest {
        val fixture = newFixture(temp.newFolder("open-session"))
        val store = JsonlSessionStore.create(fixture.sessionsDir, fixture.workspace.rootPath, "test-model", fixture.clock)
        store.append(MessageEntry(store.newEntryId(), null, 1L, ChatMessage.user("上一句")))
        store.append(MessageEntry(store.newEntryId(), null, 2L, ChatMessage.assistant("上一句的回答")))
        sessionFiles(fixture.sessionsDir).first().appendText("这不是 JSON\n")
        fixture.engine.initialize()
        advanceUntilIdle()

        fixture.engine.openSession(store.sessionId)

        val state = fixture.engine.state.value
        assertEquals(store.sessionId, state.sessionId)
        assertEquals(listOf("上一句", "上一句的回答"), state.messages.map { it.content })
        assertEquals(1, fixture.engine.sessions.value.size)
    }

    @Test
    fun openSessionIgnoresUnsupportedVersionWithoutCrashing() = runTest {
        val fixture = newFixture(temp.newFolder("bad-version"))
        val directory = File(fixture.sessionsDir, "broken").apply { mkdirs() }
        val badFile = File(directory, "bad.jsonl")
        badFile.writeText("{\"type\":\"session_header\",\"version\":2,\"id\":\"bad\",\"cwd\":\"x\",\"createdAt\":1,\"model\":\"m\"}\n")
        fixture.engine.initialize()
        advanceUntilIdle()
        val stateBefore = fixture.engine.state.value

        fixture.engine.openSession("bad")
        advanceUntilIdle()

        assertEquals(stateBefore, fixture.engine.state.value)
    }

    @Test
    fun updateSettingsPersistsAndUpdatesFlow() = runTest {
        val fixture = newFixture(temp.newFolder("settings"))
        fixture.engine.initialize()
        val next = AppSettings(apiKey = "new-key", model = "new-model", readOnlyMode = true)

        fixture.engine.updateSettings(next)

        assertEquals(next, fixture.engine.settings.value)
        assertEquals(next, fixture.settingsStore.stored)
        assertEquals(1, fixture.settingsStore.saveCalls)
    }

    @Test
    fun compactWithoutAgentReturnsFalse() = runTest {
        val fixture = newFixture(temp.newFolder("compact"))
        fixture.engine.initialize()

        assertFalse(fixture.engine.compact(null))
    }

    @Test
    fun defaultToolsUnchanged() = runTest {
        val fixture = newFixture(temp.newFolder("default-tools"), configuredSettings)
        fixture.engine.initialize()

        fixture.engine.send("hi")
        awaitRequests(fixture)

        assertEquals(DEFAULT_TOOL_NAMES, toolNames(fixture))
    }

    @Test
    fun customToolFactoryReplacesDefaults() = runTest {
        val requestedTools = mutableListOf<String>()
        val fixture = newFixture(
            root = temp.newFolder("custom-tools"),
            settings = configuredSettings,
            toolFactory = { gateProvider ->
                requestedTools += GATED_TOOL
                listOf(GatedTool(GATED_TOOL, gateProvider.gateFor(GATED_TOOL)))
            },
        )
        fixture.engine.initialize()

        fixture.engine.send("hi")
        awaitRequests(fixture)

        assertEquals(listOf(GATED_TOOL), requestedTools)
        assertEquals(listOf(GATED_TOOL), toolNames(fixture))
    }

    @Test
    fun usesInjectedShell() = runTest {
        val fixture = newFixture(temp.newFolder("injected-shell"), configuredSettings)
        fixture.engine.initialize()

        fixture.engine.close()

        assertEquals(1, fixture.shell.killAllCalls)
    }

    @Test
    fun closeIsIdempotentAndStopsFurtherStateChanges() = runTest {
        val fixture = newFixture(temp.newFolder("close"), configuredSettings)
        fixture.engine.initialize()
        advanceUntilIdle()

        fixture.engine.close()
        fixture.engine.close()

        assertEquals(1, fixture.shell.killAllCalls)
        val stateBefore = fixture.engine.state.value
        fixture.engine.send("关闭后")
        advanceUntilIdle()
        assertEquals(stateBefore, fixture.engine.state.value)
    }

    private suspend fun TestScope.awaitRequests(fixture: EngineFixture) {
        advanceUntilIdle()
        withContext(Dispatchers.Default) {
            withTimeout(5_000) { fixture.provider.requested.await() }
        }
        advanceUntilIdle()
    }
    private fun toolNames(fixture: EngineFixture): List<String> =
        fixture.provider.requests.last().tools.map { it.name }

    private class GatedTool(private val toolName: String, private val gate: com.mini.pi.core.ConfirmationGate) : AgentTool {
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
        val DEFAULT_TOOL_NAMES = listOf("read", "write", "edit", "bash", "ls")
    }
}
