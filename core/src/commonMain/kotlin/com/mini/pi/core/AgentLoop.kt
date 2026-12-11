package com.mini.pi.core

import com.mini.pi.core.tool.AgentEventEmitter
import com.mini.pi.core.tool.AgentLoopHooks
import com.mini.pi.core.tool.AgentLoopResult
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.core.tool.BeforeToolCallResult
import com.mini.pi.core.tool.JsonSchemaValidator
import com.mini.pi.core.tool.ToolRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collect
import kotlin.time.TimeSource

/**
 * 双层循环：内层续跑工具，外层接 steering / followUp。
 *
 * 移植自 pi `packages/agent/src/agent-loop.ts` 的 runLoop / executeToolCalls /
 * failToolCallsFromTruncatedMessage / streamAssistantResponse。
 *
 * 契约：
 * - 请求失败不抛异常，编码为 stopReason=ERROR/ABORTED 的 assistant 消息。
 * - 一批工具并行执行，结果按模型给出的顺序返回。
 * - length + toolCall 时整批作废，给每个调用补 isError 结果并结束本轮。
 */
class AgentLoop(
    private val config: AgentConfig,
    private val provider: LlmProvider,
    private val tools: List<AgentTool>,
    private val hooks: AgentLoopHooks = AgentLoopHooks(),
) {
    private val registry = ToolRegistry(tools)
    private val specs: List<ToolSpec> = registry.specs()

    suspend fun run(
        context: List<ChatMessage>,
        newMessages: List<ChatMessage>,
        emit: AgentEventEmitter,
    ): AgentLoopResult {
        validateContinue(context, newMessages)
        val state = LoopState(context.toMutableList(), mutableListOf(), emit)
        emit(AgentEvent.AgentStart)
        emit(AgentEvent.TurnStart)
        for (message in newMessages) appendMessage(state, message)
        runLoop(state)
        emit(AgentEvent.AgentEnd(state.messages.toList()))
        return AgentLoopResult(
            messages = state.messages.toList(),
            newMessages = state.added.toList(),
            totalUsage = state.totalUsage,
            lastAssistant = state.lastAssistant,
            turns = state.turns,
        )
    }

    private fun validateContinue(context: List<ChatMessage>, newMessages: List<ChatMessage>) {
        if (newMessages.isNotEmpty()) return
        if (context.isEmpty()) throw PicoException(ErrorCategory.USER, "无法继续：上下文中没有消息")
        if (context.last().role == MessageRole.ASSISTANT) {
            throw PicoException(ErrorCategory.USER, "无法从 assistant 消息继续")
        }
    }

    private suspend fun runLoop(state: LoopState) {
        var keepGoing = true
        while (keepGoing) {
            if (state.turns > 0) state.emit(AgentEvent.TurnStart)
            val assistant = streamAssistantResponse(state)
            state.turns += 1
            state.lastAssistant = assistant
            val usage = assistant.usage ?: Usage()
            state.totalUsage += usage
            val turnCost = config.pricing.cost(usage)
            state.totalCostUsd += turnCost
            if (assistant.stopReason == StopReason.ERROR || assistant.stopReason == StopReason.ABORTED) {
                state.emit(AgentEvent.TurnEnd(assistant, emptyList()))
                state.emit(AgentEvent.Cost(turnCost, state.totalCostUsd))
                return
            }
            val batch = if (assistant.hasToolCalls) executeBatch(assistant, state) else null
            if (batch != null) {
                for (message in batch.messages) appendMessage(state, message)
            }
            state.emit(AgentEvent.TurnEnd(assistant, batch?.messages ?: emptyList()))
            state.emit(AgentEvent.Cost(turnCost, state.totalCostUsd))
            if (assistant.stopReason == StopReason.LENGTH) return
            keepGoing = batch != null && batch.messages.isNotEmpty() && !batch.terminate
            if (state.turns >= config.maxTurns) keepGoing = false
        }
    }

    private suspend fun executeBatch(assistant: ChatMessage, state: LoopState): ToolBatch {
        if (assistant.stopReason == StopReason.LENGTH) {
            return failTruncatedToolCalls(assistant.toolCalls, state)
        }
        return executeToolCalls(assistant.toolCalls, state)
    }

    private suspend fun executeToolCalls(toolCalls: List<ToolCall>, state: LoopState): ToolBatch = coroutineScope {
        val running: MutableList<Deferred<FinalizedToolCall>> = mutableListOf()
        for (call in toolCalls) {
            state.emit(AgentEvent.ToolExecutionStart(call.id, call.name, call.argumentsJson))
            running += async { executeToolCall(call, state) }
        }
        val finalized = running.awaitAll()
        val messages = finalized.map { toResultMessage(it) }
        ToolBatch(messages, finalized.isNotEmpty() && finalized.all { it.result.terminate })
    }

    private suspend fun executeToolCall(call: ToolCall, state: LoopState): FinalizedToolCall {
        val result = runToolCall(call)
        val normalized = result.copy(toolCallId = call.id, toolName = call.name)
        state.emit(AgentEvent.ToolExecutionEnd(call.id, call.name, normalized))
        return FinalizedToolCall(call, normalized)
    }

    private suspend fun runToolCall(call: ToolCall): ToolResult {
        val startedAt = TimeSource.Monotonic.markNow()
        val mark = TimeSource.Monotonic.markNow()
        fun failed(content: String, terminate: Boolean = false): ToolResult = ToolResult(
            toolCallId = call.id,
            toolName = call.name,
            content = content,
            isError = true,
            terminate = terminate,
            durationMs = mark.elapsedNow().inWholeMilliseconds,
        )

        val tool = registry.find(call.name) ?: return failed("工具不存在：${call.name}")
        val args = ToolArgs.parse(call).getOrElse {
            return failed("工具参数不是合法 JSON 对象：${it.message}。请修正后重试。")
        }
        val errors = JsonSchemaValidator.validate(tool.spec.parametersJson, args)
        if (errors.isNotEmpty()) {
            return failed("工具参数校验失败：\n" + errors.joinToString("\n") { "- $it" })
        }
        when (val before = hooks.beforeToolCall(call, args)) {
            is BeforeToolCallResult.Block -> return failed(before.reason, before.terminate)
            BeforeToolCallResult.Allow -> Unit
        }
        val executed = try {
            tool.execute(call)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            return failed("[tool] 工具执行异常：${error.message ?: "未知错误"}")
        }
        val normalized = executed.copy(
            toolCallId = call.id,
            toolName = call.name,
            durationMs = startedAt.elapsedNow().inWholeMilliseconds,
        )
        return try {
            hooks.afterToolCall(call, normalized)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            failed("[tool] 工具收尾异常：${error.message ?: "未知错误"}")
        }
    }

    private suspend fun failTruncatedToolCalls(toolCalls: List<ToolCall>, state: LoopState): ToolBatch {
        val messages = mutableListOf<ChatMessage>()
        for (call in toolCalls) {
            state.emit(AgentEvent.ToolExecutionStart(call.id, call.name, call.argumentsJson))
            val content =
                "工具调用「${call.name}」未执行：响应触达输出 token 上限，参数可能已被截断。请带完整参数重新发起调用。"
            val result = ToolResult(call.id, call.name, content, isError = true)
            state.emit(AgentEvent.ToolExecutionEnd(call.id, call.name, result))
            messages += ChatMessage.toolResult(call.id, call.name, content, isError = true)
        }
        return ToolBatch(messages, terminate = false)
    }

    private suspend fun streamAssistantResponse(state: LoopState): ChatMessage {
        val request = LlmRequest(
            model = config.model,
            messages = hooks.transformContext(state.messages.toList()),
            tools = specs,
            temperature = config.temperature,
            maxTokens = config.maxOutputTokens,
        )
        var partial: ChatMessage? = null
        var started = false
        var finished: ChatMessage? = null
        var failure: ProviderEvent.Failed? = null
        provider.complete(request).collect { event ->
            when (event) {
                is ProviderEvent.TextDelta -> {
                    val next = (partial ?: ChatMessage.assistant("")).let { it.copy(content = it.content + event.text) }
                    partial = next
                    emitPartial(state, next, started)
                    started = true
                }
                is ProviderEvent.ToolCallDelta -> {
                    val next = appendToolCallDelta(partial ?: ChatMessage.assistant(""), event)
                    partial = next
                    emitPartial(state, next, started)
                    started = true
                }
                is ProviderEvent.Finished -> finished = event.message.copy(usage = event.usage)
                is ProviderEvent.Failed -> failure = event
            }
        }
        failure?.let { return finishFailedAssistant(state, partial, it, started) }
        val final = finished
        if (final == null) {
            val interrupted = ProviderEvent.Failed(ErrorCategory.MODEL, "[model] 响应流在结束前中断")
            return finishFailedAssistant(state, partial, interrupted, started)
        }
        if (final.hasToolCalls && final.stopReason == StopReason.STOP) {
            throw PicoException(ErrorCategory.MODEL, "[model] 非法响应：stopReason=stop 但包含工具调用")
        }
        if (!started) state.emit(AgentEvent.MessageStart(final))
        state.emit(AgentEvent.MessageEnd(final))
        commitMessage(state, final)
        return final
    }

    private suspend fun finishFailedAssistant(
        state: LoopState,
        partial: ChatMessage?,
        failure: ProviderEvent.Failed,
        started: Boolean,
    ): ChatMessage {
        val message = ChatMessage(
            role = MessageRole.ASSISTANT,
            content = partial?.content ?: "",
            toolCalls = partial?.toolCalls ?: emptyList(),
            stopReason = failure.stopReason,
        )
        if (!started) state.emit(AgentEvent.MessageStart(message))
        state.emit(AgentEvent.MessageEnd(message))
        state.emit(AgentEvent.Failure(failure.category, failure.message))
        commitMessage(state, message)
        return message
    }

    private suspend fun emitPartial(state: LoopState, message: ChatMessage, started: Boolean) {
        state.emit(if (started) AgentEvent.MessageUpdate(message) else AgentEvent.MessageStart(message))
    }

    private fun appendToolCallDelta(base: ChatMessage, delta: ProviderEvent.ToolCallDelta): ChatMessage {
        val calls = base.toolCalls.toMutableList()
        while (calls.size <= delta.index) calls += ToolCall(id = "", name = "", argumentsJson = "")
        val current = calls[delta.index]
        calls[delta.index] = current.copy(
            id = delta.id ?: current.id,
            name = delta.name ?: current.name,
            argumentsJson = current.argumentsJson + delta.argumentsDelta,
        )
        return base.copy(toolCalls = calls)
    }

    private suspend fun appendMessage(state: LoopState, message: ChatMessage) {
        state.emit(AgentEvent.MessageStart(message))
        state.emit(AgentEvent.MessageEnd(message))
        commitMessage(state, message)
    }

    private fun commitMessage(state: LoopState, message: ChatMessage) {
        state.messages += message
        state.added += message
    }

    private fun toResultMessage(finalized: FinalizedToolCall): ChatMessage = ChatMessage.toolResult(
        toolCallId = finalized.call.id,
        toolName = finalized.call.name,
        content = finalized.result.content,
        isError = finalized.result.isError,
    )
}

private class LoopState(
    val messages: MutableList<ChatMessage>,
    val added: MutableList<ChatMessage>,
    val emit: AgentEventEmitter,
) {
    var totalUsage: Usage = Usage()
    var turns: Int = 0
    var lastAssistant: ChatMessage? = null
    var totalCostUsd: Double = 0.0
}

private class ToolBatch(
    val messages: List<ChatMessage>,
    val terminate: Boolean,
)

private class FinalizedToolCall(
    val call: ToolCall,
    val result: ToolResult,
)
