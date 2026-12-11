package com.mini.pi.core.support

import com.mini.pi.core.ChatMessage
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.LlmProvider
import com.mini.pi.core.LlmRequest
import com.mini.pi.core.MessageRole
import com.mini.pi.core.ProviderEvent
import com.mini.pi.core.StopReason
import com.mini.pi.core.ToolCall
import com.mini.pi.core.Usage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

sealed interface FakeTurn {
    data class Text(
        val content: String,
        val chunks: List<String> = listOf(content),
        val usage: Usage = Usage(inputTokens = 10, outputTokens = 5),
        val stopReason: StopReason = StopReason.STOP,
    ) : FakeTurn

    data class Calls(
        val calls: List<ToolCall>,
        val content: String = "",
        val usage: Usage = Usage(inputTokens = 10, outputTokens = 5),
        val stopReason: StopReason = StopReason.TOOL_USE,
    ) : FakeTurn

    data class Failure(
        val category: ErrorCategory = ErrorCategory.MODEL,
        val message: String = "fake provider 失败",
        val stopReason: StopReason = StopReason.ERROR,
    ) : FakeTurn
}

class FakeLlmProvider(private val turns: List<FakeTurn>) : LlmProvider {
    override val name: String = "fake"

    val requests: MutableList<LlmRequest> = mutableListOf()

    private var index: Int = 0

    override fun complete(request: LlmRequest): Flow<ProviderEvent> = flow {
        validateToolPairing(request.messages)
        requests += request
        val turn = turns.getOrNull(index)
        index += 1
        if (turn == null) {
            emit(ProviderEvent.Failed(ErrorCategory.MODEL, "fake provider 没有更多响应"))
            return@flow
        }
        when (turn) {
            is FakeTurn.Failure -> emit(ProviderEvent.Failed(turn.category, turn.message, turn.stopReason))
            is FakeTurn.Text -> emitText(turn)
            is FakeTurn.Calls -> emitCalls(turn)
        }
    }

    private fun validateToolPairing(messages: List<ChatMessage>) {
        var index = 0
        while (index < messages.size) {
            val message = messages[index]
            if (message.role != MessageRole.ASSISTANT || message.toolCalls.isEmpty()) {
                index += 1
                continue
            }
            val expected = message.toolCalls.map { it.id }
            val actual = mutableListOf<String>()
            var cursor = index + 1
            while (cursor < messages.size && messages[cursor].role == MessageRole.TOOL) {
                actual += messages[cursor].toolCallId.orEmpty()
                cursor += 1
            }
            check(expected == actual) {
                "非法消息序列：assistant.tool_calls=$expected 与后续 tool 结果=$actual 不配对"
            }
            index = cursor
        }
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<ProviderEvent>.emitText(turn: FakeTurn.Text) {
        for (chunk in turn.chunks) emit(ProviderEvent.TextDelta(chunk))
        val message = ChatMessage.assistant(turn.content, usage = turn.usage, stopReason = turn.stopReason)
        emit(ProviderEvent.Finished(message, turn.usage))
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<ProviderEvent>.emitCalls(turn: FakeTurn.Calls) {
        for ((position, call) in turn.calls.withIndex()) {
            emit(ProviderEvent.ToolCallDelta(index = position, id = call.id, name = call.name))
            if (call.argumentsJson.isNotEmpty()) {
                emit(ProviderEvent.ToolCallDelta(index = position, argumentsDelta = call.argumentsJson))
            }
        }
        val message = ChatMessage.assistant(
            content = turn.content,
            toolCalls = turn.calls,
            usage = turn.usage,
            stopReason = turn.stopReason,
        )
        emit(ProviderEvent.Finished(message, turn.usage))
    }
}

fun textTurn(content: String, chunks: List<String> = listOf(content)): FakeTurn.Text =
    FakeTurn.Text(content = content, chunks = chunks)

fun callTurn(vararg calls: ToolCall): FakeTurn.Calls = FakeTurn.Calls(calls.toList())
