package com.mini.pi.ui.chat

import com.mini.pi.core.AgentEvent
import com.mini.pi.core.AgentState
import com.mini.pi.core.ChatMessage
import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.MessageRole
import com.mini.pi.core.ToolResult
import com.mini.pi.shared.domain.AppSettings
import com.mini.pi.shared.domain.ThemeMode
import com.mini.pi.ui.FakeChatEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initializeRunsOnceAndProjectsInitializedState() = runTest {
        val engine = FakeChatEngine(initialState = AgentState())
        val viewModel = ChatViewModel(engine)
        assertEquals(1, engine.initializeCalls)
        assertTrue(viewModel.uiState.value.initialized)
        assertTrue(viewModel.uiState.value.isConfigured)
    }

    @Test
    fun restoredSessionSkipsInitialize() = runTest {
        val engine = FakeChatEngine(initialState = AgentState(sessionId = "session-1"))
        ChatViewModel(engine)
        assertEquals(0, engine.initializeCalls)
    }

    @Test
    fun sendForwardsTrimmedTextAndClearsInput() = runTest {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        viewModel.onInputChange("  你好  ")
        viewModel.send()
        assertEquals(listOf("你好"), engine.sent)
        assertEquals("", viewModel.uiState.value.input)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun sendIsIgnoredWithoutConfigurationOrInput() = runTest {
        val unconfigured = FakeChatEngine(initialSettings = AppSettings())
        val viewModel = ChatViewModel(unconfigured)
        viewModel.onInputChange("hello")
        viewModel.send()
        assertTrue(unconfigured.sent.isEmpty())

        val configured = FakeChatEngine()
        val configuredViewModel = ChatViewModel(configured)
        configuredViewModel.onInputChange("   ")
        configuredViewModel.send()
        assertTrue(configured.sent.isEmpty())
        assertFalse(configuredViewModel.uiState.value.canSend)
    }

    @Test
    fun abortDelegatesToEngineAndClearsLiveTools() = runTest {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        viewModel.abort()
        assertEquals(1, engine.abortCalls)
        assertTrue(viewModel.uiState.value.liveTools.isEmpty())
    }

    @Test
    fun failureEventSurfacesCategorizedError() = runTest {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        engine.events.emit(AgentEvent.Failure(ErrorCategory.MODEL, "rate limited"))
        val error = viewModel.uiState.value.error
        assertEquals(ErrorCategory.MODEL, error?.category)
        assertEquals("rate limited", error?.message)
        assertEquals("[model] ", error?.label)
    }

    @Test
    fun confirmationQueueResolvesThroughEngine() = runTest {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        engine.confirmations.emit(ConfirmationRequest(id = "c-1", command = "rm -rf build", reason = "危险命令"))
        assertEquals("c-1", viewModel.uiState.value.currentConfirmation?.id)
        viewModel.resolveConfirmation(ConfirmationDecision.DENY)
        assertEquals(listOf("c-1" to ConfirmationDecision.DENY), engine.resolved)
        assertNull(viewModel.uiState.value.currentConfirmation)
    }

    @Test
    fun resolveWithoutPendingConfirmationIsNoOp() = runTest {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        viewModel.resolveConfirmation(ConfirmationDecision.ALLOW)
        assertTrue(engine.resolved.isEmpty())
    }

    @Test
    fun openSessionSwitchesAndRefreshes() = runTest {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        val before = engine.refreshCalls
        viewModel.openSession("session-2")
        assertEquals(listOf("session-2"), engine.openedSessions)
        assertTrue(engine.refreshCalls > before)
    }

    @Test
    fun newSessionStartsAndRefreshes() = runTest {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        val before = engine.refreshCalls
        viewModel.newSession()
        assertEquals(1, engine.newSessionCalls)
        assertTrue(engine.refreshCalls > before)
    }

    @Test
    fun saveSettingsForwardsAndInvokesCallback() = runTest {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        var saved = false
        val next = AppSettings(apiKey = "next-key", model = "deepseek-reasoner", themeMode = ThemeMode.LIGHT)
        viewModel.saveSettings(next) { saved = true }
        assertEquals(listOf(next), engine.updatedSettings)
        assertTrue(saved)
        assertEquals("next-key", viewModel.uiState.value.settings.apiKey)
        assertEquals(ThemeMode.LIGHT, viewModel.uiState.value.settings.themeMode)
    }

    @Test
    fun toolExecutionEventsProjectLiveTools() = runTest {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        engine.events.emit(AgentEvent.ToolExecutionStart("t-1", "bash", "{\"command\":\"ls\"}"))
        val pending = viewModel.uiState.value.liveTools.single()
        assertTrue(pending.isPending)
        assertEquals("bash", pending.toolName)

        engine.events.emit(
            AgentEvent.ToolExecutionEnd(
                toolCallId = "t-1",
                toolName = "bash",
                result = ToolResult(toolCallId = "t-1", toolName = "bash", content = "file.txt"),
            ),
        )
        val done = viewModel.uiState.value.liveTools.single()
        assertFalse(done.isPending)
        assertFalse(done.isError)
        assertEquals("file.txt", done.output)
    }

    @Test
    fun sendClearsPreviousFailure() = runTest {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        engine.events.emit(AgentEvent.Failure(ErrorCategory.TOOL, "tool failed"))
        viewModel.onInputChange("retry")
        viewModel.send()
        assertEquals(listOf("retry"), engine.sent)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun currentSessionIdTracksAgentState() = runTest {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        assertEquals("session-1", viewModel.uiState.value.currentSessionId)
        engine.applyState(AgentState(sessionId = "session-2"))
        assertEquals("session-2", viewModel.uiState.value.currentSessionId)
        engine.applyState(AgentState())
        assertNull(viewModel.uiState.value.currentSessionId)
    }

    @Test
    fun streamingMessageIsProjectedWhileDeltasArrive() = runTest {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        engine.applyState(
            AgentState(
                sessionId = "session-1",
                isStreaming = true,
                streamingMessage = ChatMessage(
                    role = MessageRole.ASSISTANT,
                    content = "正在",
                    createdAt = 5_000L,
                ),
            ),
        )
        assertEquals("正在", viewModel.uiState.value.streamingMessage?.content)
        assertTrue(viewModel.uiState.value.isStreaming)
        engine.applyState(
            engine.state.value.copy(
                streamingMessage = engine.state.value.streamingMessage?.copy(content = "正在回答"),
            ),
        )
        assertEquals("正在回答", viewModel.uiState.value.streamingMessage?.content)
    }

    @Test
    fun restoredSessionKeepsStreamingState() = runTest {
        val engine = FakeChatEngine(
            initialState = AgentState(
                sessionId = "session-1",
                isStreaming = true,
                streamingMessage = ChatMessage(
                    role = MessageRole.ASSISTANT,
                    content = "partial",
                    createdAt = 1_000L,
                ),
            ),
        )
        val viewModel = ChatViewModel(engine)
        assertTrue(viewModel.uiState.value.isStreaming)
        assertEquals("partial", viewModel.uiState.value.streamingMessage?.content)
        assertEquals(0, engine.initializeCalls)
    }

    @Test
    fun confirmationQueueShowsFirstThenAdvances() = runTest {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        engine.confirmations.emit(ConfirmationRequest(id = "c-1", command = "git push", reason = "推送"))
        engine.confirmations.emit(ConfirmationRequest(id = "c-2", command = "rm file", reason = "删除"))
        assertEquals("c-1", viewModel.uiState.value.currentConfirmation?.id)

        viewModel.resolveConfirmation(ConfirmationDecision.ALLOW)
        assertEquals(listOf("c-1" to ConfirmationDecision.ALLOW), engine.resolved)
        assertEquals("c-2", viewModel.uiState.value.currentConfirmation?.id)

        viewModel.resolveConfirmation(ConfirmationDecision.DENY)
        assertEquals(2, engine.resolved.size)
        assertNull(viewModel.uiState.value.currentConfirmation)
    }

    @Test
    fun errorLabelsCoverEveryCategory() = runTest {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        val expected = mapOf(
            ErrorCategory.MODEL to "[model] ",
            ErrorCategory.TOOL to "[tool] ",
            ErrorCategory.SESSION to "[session] ",
            ErrorCategory.USER to "[user] ",
        )
        for ((category, prefix) in expected) {
            engine.events.emit(AgentEvent.Failure(category, "timeout"))
            val error = viewModel.uiState.value.error
            assertEquals(prefix, error?.label)
            assertEquals("timeout", error?.message)
        }
        engine.events.emit(AgentEvent.Failure(ErrorCategory.TOOL, "[tool] already prefixed"))
        assertEquals("", viewModel.uiState.value.error?.label)
    }

    @Test
    fun usageAndCostAreProjected() = runTest {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        engine.applyState(
            AgentState(
                sessionId = "session-1",
                contextTokens = 12_345,
                totalCostUsd = 0.42,
                turnCount = 7,
            ),
        )
        val state = viewModel.uiState.value
        assertEquals(12_345, state.contextTokens)
        assertEquals(0.42, state.totalCostUsd, 0.0001)
        assertEquals(7, state.turnCount)
    }

    @Test
    fun agentEndRefreshesSessions() = runTest {
        val engine = FakeChatEngine()
        ChatViewModel(engine)
        val before = engine.refreshCalls
        engine.events.emit(AgentEvent.AgentEnd(messages = emptyList()))
        assertTrue(engine.refreshCalls > before)
    }

    @Test
    fun finishedStreamingProjectsMessagesAndCanSend() = runTest {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        viewModel.onInputChange("你好")
        assertTrue(viewModel.uiState.value.canSend)
        viewModel.send()
        assertEquals(listOf("你好"), engine.sent)
        viewModel.onInputChange("继续")

        engine.applyState(
            AgentState(
                sessionId = "session-1",
                messages = listOf(ChatMessage(role = MessageRole.USER, content = "你好")),
                isStreaming = true,
                streamingMessage = ChatMessage(role = MessageRole.ASSISTANT, content = "正在"),
            ),
        )
        val streaming = viewModel.uiState.value
        assertTrue(streaming.isStreaming)
        assertEquals("正在", streaming.streamingMessage?.content)
        assertFalse(streaming.canSend)

        engine.applyState(
            AgentState(
                sessionId = "session-1",
                messages = listOf(
                    ChatMessage(role = MessageRole.USER, content = "你好"),
                    ChatMessage(role = MessageRole.ASSISTANT, content = "你好！"),
                ),
                isStreaming = false,
                turnCount = 1,
            ),
        )
        val finished = viewModel.uiState.value
        assertFalse(finished.isStreaming)
        assertNull(finished.streamingMessage)
        assertEquals(2, finished.messages.size)
        assertEquals(1, finished.turnCount)
        assertTrue(finished.canSend)
    }
}
