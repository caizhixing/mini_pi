package com.mini.pi.ui.chat

import com.mini.pi.core.AgentEvent
import com.mini.pi.core.AgentState
import com.mini.pi.core.ChatMessage
import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.SessionSummary
import com.mini.pi.core.ToolResult
import com.mini.pi.shared.domain.AppSettings
import com.mini.pi.shared.domain.ChatEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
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
    fun `send clears input and maps streaming to finished state`() = runTest(dispatcher) {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)
        assertTrue(viewModel.uiState.value.initialized)
        assertEquals(1, engine.initializeCount)

        viewModel.onInputChange("你好")
        assertTrue(viewModel.uiState.value.canSend)

        viewModel.send()
        assertEquals(listOf("你好"), engine.sent)
        assertEquals("", viewModel.uiState.value.input)

        engine.applyState(
            AgentState(
                messages = listOf(ChatMessage.user("你好")),
                isStreaming = true,
                streamingMessage = ChatMessage.assistant("正在"),
            ),
        )
        val streaming = viewModel.uiState.value
        assertTrue(streaming.isStreaming)
        assertEquals("正在", streaming.streamingMessage?.content)
        assertFalse(streaming.canSend)

        engine.applyState(
            AgentState(
                messages = listOf(ChatMessage.user("你好"), ChatMessage.assistant("你好！")),
                isStreaming = false,
                turnCount = 1,
            ),
        )
        val finished = viewModel.uiState.value
        assertFalse(finished.isStreaming)
        assertNull(finished.streamingMessage)
        assertEquals(2, finished.messages.size)
        assertEquals(1, finished.turnCount)
    }

    @Test
    fun `unconfigured settings keep send disabled`() = runTest(dispatcher) {
        val engine = FakeChatEngine(configured = false)
        val viewModel = ChatViewModel(engine)

        viewModel.onInputChange("hi")
        assertFalse(viewModel.uiState.value.canSend)

        viewModel.send()
        assertTrue(engine.sent.isEmpty())
    }

    @Test
    fun `confirmations queue in order and resolve decisions`() = runTest(dispatcher) {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)

        engine.emitConfirmation(ConfirmationRequest("c1", "rm -rf build", "删除构建目录"))
        engine.emitConfirmation(ConfirmationRequest("c2", "echo hi > a.txt", "写文件"))
        advanceUntilIdle()

        assertEquals("c1", viewModel.uiState.value.currentConfirmation?.id)
        assertEquals(2, viewModel.uiState.value.confirmations.size)

        viewModel.resolveConfirmation(ConfirmationDecision.ALLOW)
        assertEquals(listOf("c1" to ConfirmationDecision.ALLOW), engine.resolved)
        assertEquals("c2", viewModel.uiState.value.currentConfirmation?.id)

        viewModel.resolveConfirmation(ConfirmationDecision.DENY)
        assertNull(viewModel.uiState.value.currentConfirmation)
        assertEquals(
            listOf(
                "c1" to ConfirmationDecision.ALLOW,
                "c2" to ConfirmationDecision.DENY,
            ),
            engine.resolved,
        )
    }

    @Test
    fun `tool events become live tool rows`() = runTest(dispatcher) {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)

        engine.emitEvent(
            AgentEvent.ToolExecutionStart("call-1", "bash", """{"command":"git status"}"""),
        )
        advanceUntilIdle()
        val running = toolRows(viewModel)
        assertEquals(1, running.size)
        assertEquals("git status", running.single().summary)
        assertTrue(running.single().isPending)

        engine.emitEvent(
            AgentEvent.ToolExecutionEnd("call-1", "bash", ToolResult("call-1", "bash", "clean", false)),
        )
        advanceUntilIdle()
        val finished = toolRows(viewModel).single()
        assertFalse(finished.isPending)
        assertEquals("clean", finished.output)
        assertFalse(finished.isError)
    }

    @Test
    fun `failure event renders category label`() = runTest(dispatcher) {
        val engine = FakeChatEngine()
        val viewModel = ChatViewModel(engine)

        engine.emitEvent(AgentEvent.Failure(ErrorCategory.MODEL, "401 Unauthorized"))
        advanceUntilIdle()
        val error = viewModel.uiState.value.error
        assertEquals("[model] 401 Unauthorized", error?.let { it.label + it.message })
    }

    @Test
    fun `prefixed failure messages are not double labeled`() = runTest(dispatcher) {
        listOf(
            ErrorCategory.MODEL to "[model] 模型不可用",
            ErrorCategory.TOOL to "[tool] 工具执行失败",
            ErrorCategory.SESSION to "[session] 会话文件损坏",
            ErrorCategory.USER to "[user] 已中断",
        ).forEach { (category, message) ->
            val engine = FakeChatEngine()
            val viewModel = ChatViewModel(engine)
            engine.emitEvent(AgentEvent.Failure(category, message))
            advanceUntilIdle()
            val error = viewModel.uiState.value.error
            assertEquals(message, error?.let { it.label + it.message })
        }
    }

    @Test
    fun `existing engine session skips initialize and keeps streaming state`() = runTest(dispatcher) {
        val inFlight = AgentState(
            sessionId = "session-live",
            messages = listOf(ChatMessage.user("继续写"), ChatMessage.assistant("好的")),
            isStreaming = true,
            streamingMessage = ChatMessage.assistant("正在写"),
        )
        val engine = FakeChatEngine(initialState = inFlight)
        val viewModel = ChatViewModel(engine)
        advanceUntilIdle()

        assertEquals(0, engine.initializeCount)
        val state = viewModel.uiState.value
        assertTrue(state.initialized)
        assertTrue(state.isStreaming)
        assertEquals("正在写", state.streamingMessage?.content)
        assertEquals(2, state.messages.size)
    }

    @Test
    fun `save settings delegates to engine and invokes callback`() = runTest(dispatcher) {
        val engine = FakeChatEngine(configured = false)
        val viewModel = ChatViewModel(engine)

        var saved = false
        viewModel.saveSettings(AppSettings(apiKey = "sk-new")) { saved = true }
        advanceUntilIdle()

        assertEquals(1, engine.updateSettingsCount)
        assertTrue(saved)
        assertTrue(viewModel.uiState.value.isConfigured)
    }

    private fun toolRows(viewModel: ChatViewModel): List<ChatListItem.Tool> =
        viewModel.uiState.value.chatItems().filterIsInstance<ChatListItem.Tool>()
}

private class FakeChatEngine(
    configured: Boolean = true,
    initialState: AgentState = AgentState(),
) : ChatEngine {
    private val agentState = MutableStateFlow(initialState)
    private val eventFlow = MutableSharedFlow<AgentEvent>(extraBufferCapacity = 16)
    private val confirmationFlow = MutableSharedFlow<ConfirmationRequest>(extraBufferCapacity = 16)
    private val settingsFlow = MutableStateFlow(AppSettings(apiKey = if (configured) "sk-test" else ""))
    private val sessionsFlow = MutableStateFlow<List<SessionSummary>>(emptyList())

    override val state: StateFlow<AgentState> = agentState.asStateFlow()
    override val events: SharedFlow<AgentEvent> = eventFlow.asSharedFlow()
    override val confirmations: SharedFlow<ConfirmationRequest> = confirmationFlow.asSharedFlow()
    override val settings: StateFlow<AppSettings> = settingsFlow.asStateFlow()
    override val sessions: StateFlow<List<SessionSummary>> = sessionsFlow.asStateFlow()

    val sent = mutableListOf<String>()
    val resolved = mutableListOf<Pair<String, ConfirmationDecision>>()
    var updateSettingsCount = 0
    var initializeCount = 0

    override suspend fun initialize(): Boolean {
        initializeCount++
        return true
    }

    override fun send(text: String) {
        sent += text
    }

    override fun steer(text: String) = Unit

    override fun abort() = Unit

    override suspend fun newSession() = Unit

    override suspend fun openSession(sessionId: String) = Unit

    override suspend fun refreshSessions() = Unit

    override suspend fun compact(focus: String?): Boolean = true

    override suspend fun updateSettings(newSettings: AppSettings) {
        updateSettingsCount++
        settingsFlow.value = newSettings
    }

    override fun resolveConfirmation(requestId: String, decision: ConfirmationDecision) {
        resolved += requestId to decision
    }

    override fun close() = Unit

    fun applyState(newState: AgentState) {
        agentState.value = newState
    }

    suspend fun emitEvent(event: AgentEvent) {
        eventFlow.emit(event)
    }

    suspend fun emitConfirmation(request: ConfirmationRequest) {
        confirmationFlow.emit(request)
    }
}
