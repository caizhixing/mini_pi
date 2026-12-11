package com.mini.pi.core

import com.mini.pi.core.tool.AgentLoopHooks
import com.mini.pi.core.tool.AgentLoopResult
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.core.tool.ToolRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 运行态：持有 transcript、事件流、steering / followUp 队列与 abort。
 * 与 pi 的 Agent 类对齐，但去掉 thinking level / 动态工具声明等 v1 不做的能力。
 */
class Agent(
    private val initialState: AgentInitialState,
    private val config: AgentConfig,
    private val provider: LlmProvider,
    private val tools: List<AgentTool>,
    private val scope: CoroutineScope,
    private val session: SessionStore? = null,
    private val compactor: Compactor = NoopCompactor,
    private val clock: Clock = SystemClock,
) {
    private val registry = ToolRegistry(tools)
    private val loop = AgentLoop(
        config = config,
        provider = provider,
        tools = tools,
        hooks = AgentLoopHooks(),
    )

    private val _state = MutableStateFlow(
        AgentState(
            sessionId = initialState.sessionId,
            messages = initialState.messages,
        ),
    )
    val state: StateFlow<AgentState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<AgentEvent>(extraBufferCapacity = 256)
    val events: SharedFlow<AgentEvent> = _events.asSharedFlow()

    private var transcript: List<ChatMessage> = initialMessages()
    private val runMutex = Mutex()
    private var activeJob: Job? = null

    fun prompt(text: String): Job = startRun(listOf(ChatMessage.user(text)))

    fun continueRun(): Job = startRun(emptyList())

    fun steer(text: String) {
        // STUB: 由 core-loop 任务实现队列注入。
    }

    fun followUp(text: String) {
        // STUB: 由 core-loop 任务实现队列注入。
    }

    fun abort() {
        activeJob?.cancel()
        _state.value = _state.value.copy(isStreaming = false, errorMessage = null)
    }

    suspend fun compactNow(focus: String? = null): Boolean {
        // STUB: 由 context 任务与 core-loop 任务共同实现。
        return false
    }

    fun reset() {
        transcript = initialMessages()
        _state.value = AgentState(sessionId = initialState.sessionId, messages = transcript)
    }

    private fun initialMessages(): List<ChatMessage> {
        if (initialState.messages.isNotEmpty()) return initialState.messages
        val prompt = initialState.systemPrompt
        return if (prompt.isBlank()) emptyList() else listOf(ChatMessage.system(prompt))
    }

    private fun startRun(newMessages: List<ChatMessage>): Job {
        val job = scope.launch {
            runMutex.withLock {
                _state.value = _state.value.copy(isStreaming = true, errorMessage = null)
                try {
                    val result: AgentLoopResult = loop.run(
                        context = transcript,
                        newMessages = newMessages,
                        emit = { event -> _events.emit(event) },
                    )
                    transcript = result.messages
                    _state.value = _state.value.copy(
                        isStreaming = false,
                        messages = transcript,
                        streamingMessage = null,
                        pendingToolCalls = emptySet(),
                        turnCount = _state.value.turnCount + result.turns,
                        totalUsage = _state.value.totalUsage + result.totalUsage,
                        lastStopReason = result.lastAssistant?.stopReason,
                    )
                } catch (error: PicoException) {
                    _events.emit(AgentEvent.Failure(error.category, error.message ?: "未知错误"))
                    _state.value = _state.value.copy(
                        isStreaming = false,
                        errorMessage = error.message,
                    )
                } finally {
                    activeJob = null
                }
            }
        }
        activeJob = job
        return job
    }

    fun close() {
        abort()
    }
}
