package com.mini.pi.core

import com.mini.pi.core.internal.SessionAppender
import com.mini.pi.core.tool.AgentEventEmitter
import com.mini.pi.core.tool.AgentLoopHooks
import com.mini.pi.core.tool.AgentLoopResult
import com.mini.pi.core.tool.AgentTool
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 持有 transcript、队列与会话的 Agent 门面，循环语义在 [AgentLoop]。
 *
 * 冻结契约见 docs/prd/pico-android.md §2。transcript 是唯一真相；steering 在
 * 下一次请求前注入，followUp 在 agent_end 之后开启新一轮 run。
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
    private val runMutex = Mutex()
    private val steeringQueue = Channel<ChatMessage>(Channel.UNLIMITED)
    private val followUpQueue = Channel<ChatMessage>(Channel.UNLIMITED)

    private var transcript: List<ChatMessage> = initialTranscript()
    private var projection: CompactionProjection? = null
    private val entryIds = mutableListOf<String?>()
    private var contextEntryIds: MutableList<String?> = mutableListOf()
    private var runMessages = mutableListOf<ChatMessage>()
    private val steeringInjections = mutableListOf<SteeringInjection>()
    private var sessionAligned = false
    private val sessionAppender = SessionAppender(session, clock) { error -> reportSessionFailure(error) }
    private var activeJob: Job? = null
    private val systemMessage: ChatMessage? = resolveSystemMessage()

    private val _state = MutableStateFlow(AgentState(sessionId = initialState.sessionId, messages = transcript))
    val state: StateFlow<AgentState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<AgentEvent>(extraBufferCapacity = 256)
    val events: SharedFlow<AgentEvent> = _events.asSharedFlow()

    private val loop = AgentLoop(
        config = config,
        provider = provider,
        tools = tools,
        hooks = AgentLoopHooks(transformContext = { messages -> requestContext(messages) }),
    )

    fun prompt(text: String): Job = startRun(listOf(ChatMessage.user(text)))

    fun continueRun(): Job = startRun(emptyList())

    fun steer(text: String) {
        steeringQueue.trySend(ChatMessage.user(text))
    }

    fun followUp(text: String) {
        followUpQueue.trySend(ChatMessage.user(text))
    }

    fun abort() {
        activeJob?.cancel()
    }

    fun reset() {
        transcript = initialTranscript()
        projection = null
        entryIds.clear()
        contextEntryIds = mutableListOf()
        runMessages = mutableListOf()
        steeringInjections.clear()
        sessionAligned = false
        sessionAppender.reset()
        clearQueue(steeringQueue)
        clearQueue(followUpQueue)
        _state.value = AgentState(sessionId = initialState.sessionId, messages = transcript)
    }

    fun close() {
        abort()
    }

    suspend fun compactNow(focus: String? = null): Boolean = runMutex.withLock {
        ensureSessionAligned()
        val outcome = compactor.compact(requestViewport(transcript), focus, config) ?: return@withLock false
        applyCompaction(outcome, transcript, entryIds)
        _state.value = _state.value.copy(contextTokens = compactor.estimateTokens(requestViewport(transcript)))
        true
    }

    private fun startRun(newMessages: List<ChatMessage>): Job {
        val job = scope.launch {
            runMutex.withLock { execute(newMessages) }
        }
        activeJob = job
        return job
    }

    private suspend fun execute(newMessages: List<ChatMessage>) {
        _state.value = _state.value.copy(isStreaming = true, errorMessage = null)
        ensureSessionAligned()
        var pending = newMessages
        try {
            do {
                pending = runOnce(pending)
            } while (pending.isNotEmpty())
            _state.value = _state.value.copy(isStreaming = false)
        } catch (cancel: CancellationException) {
            finishCancelled()
            throw cancel
        } catch (error: PicoException) {
            finishFailed(error)
        } finally {
            activeJob = null
        }
    }

    private suspend fun runOnce(newMessages: List<ChatMessage>): List<ChatMessage> {
        runMessages = mutableListOf()
        steeringInjections.clear()
        contextEntryIds = entryIds.toMutableList()
        _state.value = _state.value.copy(isStreaming = true)
        val handler: AgentEventEmitter = { event -> handleEvent(event) }
        val result = loop.run(context = transcript, newMessages = newMessages, emit = handler)
        transcript = transcript + runMessages
        applyResult(result)
        return drain(followUpQueue)
    }

    private suspend fun handleEvent(event: AgentEvent) {
        projectState(event)
        _events.emit(event)
        if (event !is AgentEvent.MessageEnd) return
        val entryId = sessionAppender.appendMessage(event.message)
        runMessages += event.message
        entryIds += entryId
        contextEntryIds += entryId
    }

    private suspend fun injectSteering(message: ChatMessage) {
        projectState(AgentEvent.MessageStart(message))
        _events.emit(AgentEvent.MessageStart(message))
        projectState(AgentEvent.MessageEnd(message))
        _events.emit(AgentEvent.MessageEnd(message))
        val entryId = sessionAppender.appendMessage(message)
        runMessages += message
        entryIds += entryId
    }

    private suspend fun requestContext(messages: List<ChatMessage>): List<ChatMessage> {
        var viewport = requestViewport(messages)
        if (compactor.shouldCompact(viewport, config)) {
            val outcome = compactor.compact(viewport, null, config)
            if (outcome != null) viewport = applyCompaction(outcome, messages, contextEntryIds)
        }
        for (message in drain(steeringQueue)) {
            steeringInjections += SteeringInjection(messages.size, message)
            injectSteering(message)
        }
        return ensureSystem(mergeSteering(viewport, projection))
    }

    private fun resolveSystemMessage(): ChatMessage? {
        val fromState = initialState.messages.firstOrNull()?.takeIf { it.role == MessageRole.SYSTEM }
        if (fromState != null) return fromState
        return initialState.systemPrompt.takeIf { it.isNotBlank() }?.let(ChatMessage::system)
    }

    private fun ensureSystem(messages: List<ChatMessage>): List<ChatMessage> {
        val system = systemMessage ?: return messages
        if (messages.firstOrNull()?.role == MessageRole.SYSTEM) return messages
        return listOf(system) + messages
    }

    private fun requestViewport(messages: List<ChatMessage>): List<ChatMessage> {
        val current = projection ?: return messages
        return current.projectionMessages + messages.drop(current.sourceSize)
    }

    private fun mergeSteering(base: List<ChatMessage>, current: CompactionProjection?): List<ChatMessage> {
        if (steeringInjections.isEmpty()) return base
        val sourceSize = current?.sourceSize ?: 0
        val projectionSize = current?.projectionMessages?.size ?: 0
        val merged = ArrayList<ChatMessage>(base.size + steeringInjections.size)
        var index = 0
        for (position in base.indices) {
            val rawIndex = position - projectionSize + sourceSize
            while (index < steeringInjections.size && steeringInjections[index].rawIndex <= rawIndex) {
                merged += steeringInjections[index].message
                index += 1
            }
            merged += base[position]
        }
        while (index < steeringInjections.size) {
            merged += steeringInjections[index].message
            index += 1
        }
        return merged
    }

    private suspend fun applyCompaction(
        outcome: CompactionOutcome,
        currentContext: List<ChatMessage>,
        ids: List<String?>,
    ): List<ChatMessage> {
        val projected = listOf(summaryMessage(outcome.summary)) + outcome.keptMessages
        val firstKeptEntryId = resolveFirstKeptEntryId(currentContext, outcome.keptMessages, ids)
        projection = CompactionProjection(projected, currentContext.size)
        _events.emit(AgentEvent.Compaction(outcome.summary, outcome.tokensBefore))
        sessionAppender.appendCompaction(outcome.summary, firstKeptEntryId, outcome.tokensBefore)
        return projected
    }

    private fun resolveFirstKeptEntryId(
        currentContext: List<ChatMessage>,
        keptMessages: List<ChatMessage>,
        ids: List<String?>,
    ): String? {
        if (keptMessages.isEmpty()) return null
        if (keptMessages.size > currentContext.size || keptMessages.size > ids.size) return null
        if (currentContext.takeLast(keptMessages.size) != keptMessages) return null
        return ids.getOrNull(currentContext.size - keptMessages.size)
    }

    private suspend fun ensureSessionAligned() {
        if (sessionAligned) return
        sessionAligned = true
        entryIds.clear()
        entryIds.addAll(sessionAppender.alignTo(transcript))
    }

    private suspend fun reportSessionFailure(error: Exception) {
        val event = AgentEvent.Failure(ErrorCategory.SESSION, "[session] 历史未落盘：${error.message ?: "未知错误"}")
        projectState(event)
        _events.emit(event)
    }

    private fun projectState(event: AgentEvent) {
        val current = _state.value
        _state.value = when (event) {
            is AgentEvent.MessageStart -> if (event.message.role == MessageRole.ASSISTANT) {
                current.copy(streamingMessage = event.message)
            } else {
                current
            }
            is AgentEvent.MessageUpdate -> current.copy(streamingMessage = event.message)
            is AgentEvent.MessageEnd -> if (event.message.role == MessageRole.ASSISTANT) {
                current.copy(streamingMessage = null)
            } else {
                current
            }
            is AgentEvent.ToolExecutionStart -> current.copy(
                pendingToolCalls = current.pendingToolCalls + event.toolCallId,
            )
            is AgentEvent.ToolExecutionEnd -> current.copy(
                pendingToolCalls = current.pendingToolCalls - event.toolCallId,
            )
            is AgentEvent.Failure -> current.copy(errorMessage = event.message)
            is AgentEvent.AgentEnd -> current.copy(streamingMessage = null, pendingToolCalls = emptySet())
            else -> current
        }
    }

    private fun applyResult(result: AgentLoopResult) {
        val current = _state.value
        _state.value = current.copy(
            messages = transcript,
            streamingMessage = null,
            pendingToolCalls = emptySet(),
            turnCount = current.turnCount + result.turns,
            totalUsage = current.totalUsage + result.totalUsage,
            totalCostUsd = current.totalCostUsd + config.pricing.cost(result.totalUsage),
            contextTokens = compactor.estimateTokens(requestViewport(transcript)),
            lastStopReason = result.lastAssistant?.stopReason,
        )
    }

    private suspend fun finishCancelled() {
        withContext(NonCancellable) {
            appendAbortedToolResults()
            transcript = transcript + runMessages
            runMessages = mutableListOf()
            val failure = AgentEvent.Failure(ErrorCategory.USER, "已中断")
            projectState(failure)
            _events.emit(failure)
            _events.emit(AgentEvent.AgentEnd(transcript))
            _state.value = _state.value.copy(
                isStreaming = false,
                messages = transcript,
                streamingMessage = null,
                pendingToolCalls = emptySet(),
                lastStopReason = StopReason.ABORTED,
            )
        }
    }

    private suspend fun appendAbortedToolResults() {
        for (call in unansweredToolCalls(runMessages)) {
            val result = ChatMessage.toolResult(call.id, call.name, "Operation aborted：工具调用已取消，未返回结果。", isError = true)
            handleEvent(AgentEvent.MessageStart(result))
            handleEvent(AgentEvent.MessageEnd(result))
        }
    }

    private fun unansweredToolCalls(messages: List<ChatMessage>): List<ToolCall> {
        val answered = messages.filter { it.role == MessageRole.TOOL }.mapNotNull { it.toolCallId }.toSet()
        return messages
            .filter { it.role == MessageRole.ASSISTANT }
            .flatMap { it.toolCalls }
            .filterNot { it.id in answered }
    }

    private suspend fun finishFailed(error: PicoException) {
        transcript = transcript + runMessages
        runMessages = mutableListOf()
        val failure = AgentEvent.Failure(error.category, error.message ?: "未知错误")
        projectState(failure)
        _events.emit(failure)
        _state.value = _state.value.copy(
            isStreaming = false,
            messages = transcript,
            streamingMessage = null,
            pendingToolCalls = emptySet(),
            errorMessage = error.message ?: "未知错误",
        )
    }

    private fun initialTranscript(): List<ChatMessage> {
        if (initialState.messages.isNotEmpty()) return initialState.messages
        if (initialState.systemPrompt.isEmpty()) return emptyList()
        return listOf(ChatMessage.system(initialState.systemPrompt))
    }

    private fun drain(queue: Channel<ChatMessage>): List<ChatMessage> {
        val drained = mutableListOf<ChatMessage>()
        while (true) {
            val message = queue.tryReceive().getOrNull() ?: return drained
            drained += message
        }
    }

    private fun clearQueue(queue: Channel<ChatMessage>) {
        while (queue.tryReceive().isSuccess) Unit
    }
}

private class CompactionProjection(
    val projectionMessages: List<ChatMessage>,
    val sourceSize: Int,
)

private class SteeringInjection(
    val rawIndex: Int,
    val message: ChatMessage,
)

private fun summaryMessage(summary: String): ChatMessage =
    ChatMessage.user("以下是更早对话的结构化摘要，请据此继续工作：\n\n$summary")
