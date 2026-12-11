package com.mini.pi.ui.chat

import com.mini.pi.core.AgentEvent
import com.mini.pi.core.AgentState
import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.ErrorCategory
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
}
