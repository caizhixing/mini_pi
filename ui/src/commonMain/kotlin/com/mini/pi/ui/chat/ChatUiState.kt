package com.mini.pi.ui.chat

import com.mini.pi.core.ChatMessage
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.MessageRole
import com.mini.pi.core.SessionSummary
import com.mini.pi.shared.domain.AppSettings

data class ChatUiState(
    val initialized: Boolean = false,
    val isConfigured: Boolean = false,
    val messages: List<ChatMessage> = emptyList(),
    val streamingMessage: ChatMessage? = null,
    val isStreaming: Boolean = false,
    val pendingToolCalls: Set<String> = emptySet(),
    val liveTools: List<ToolExecutionUi> = emptyList(),
    val input: String = "",
    val error: ChatError? = null,
    val confirmations: List<ConfirmationRequest> = emptyList(),
    val sessions: List<SessionSummary> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val contextTokens: Int = 0,
    val totalCostUsd: Double = 0.0,
    val turnCount: Int = 0,
    val currentSessionId: String? = null,
) {
    val currentConfirmation: ConfirmationRequest?
        get() = confirmations.firstOrNull()

    val canSend: Boolean
        get() = initialized && isConfigured && input.isNotBlank() && !isStreaming
}

data class ToolExecutionUi(
    val toolCallId: String,
    val toolName: String,
    val argumentsJson: String,
    val isPending: Boolean = true,
    val output: String? = null,
    val isError: Boolean = false,
)

data class ChatError(
    val category: ErrorCategory?,
    val message: String,
) {
    val label: String
        get() {
            if (category == null) return ""
            val prefix = "[${category.name.lowercase()}]"
            return if (message.trimStart().startsWith(prefix)) "" else "$prefix "
        }
}

sealed interface ChatListItem {
    data class Bubble(val message: ChatMessage) : ChatListItem

    data class Tool(
        val toolCallId: String,
        val toolName: String,
        val summary: String,
        val output: String?,
        val isError: Boolean,
        val isPending: Boolean,
    ) : ChatListItem
}

fun ChatUiState.chatItems(): List<ChatListItem> {
    val resultsByCallId = messages
        .filter { it.role == MessageRole.TOOL }
        .mapNotNull { message -> message.toolCallId?.let { it to message } }
        .toMap()
    val persistedToolIds = messages
        .filter { it.role == MessageRole.ASSISTANT }
        .flatMap { message -> message.toolCalls.map { it.id } }
        .toSet()
    val items = mutableListOf<ChatListItem>()
    for (message in messages) {
        when (message.role) {
            MessageRole.ASSISTANT -> {
                if (message.content.isNotBlank() || message.toolCalls.isEmpty()) {
                    items += ChatListItem.Bubble(message)
                }
                for (call in message.toolCalls) {
                    val result = resultsByCallId[call.id]
                    items += ChatListItem.Tool(
                        toolCallId = call.id,
                        toolName = call.name,
                        summary = toolArgumentsSummary(call.argumentsJson),
                        output = result?.content,
                        isError = result?.isError == true,
                        isPending = result == null && call.id in pendingToolCalls,
                    )
                }
            }
            MessageRole.TOOL -> {
                if (message.toolCallId == null || message.toolCallId !in persistedToolIds) {
                    items += ChatListItem.Bubble(message)
                }
            }
            else -> items += ChatListItem.Bubble(message)
        }
    }
    for (tool in liveTools) {
        if (tool.toolCallId !in persistedToolIds) {
            items += ChatListItem.Tool(
                toolCallId = tool.toolCallId,
                toolName = tool.toolName,
                summary = toolArgumentsSummary(tool.argumentsJson),
                output = tool.output,
                isError = tool.isError,
                isPending = tool.isPending,
            )
        }
    }
    return items
}

private const val MAX_TOOL_SUMMARY_LENGTH = 80

private val ARGUMENT_PATTERN = Regex("\"(command|path|pattern|query)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")

fun toolArgumentsSummary(argumentsJson: String): String {
    val extracted = ARGUMENT_PATTERN.find(argumentsJson)?.groupValues?.get(2)
        ?: argumentsJson.takeIf { it.isNotBlank() && it != "{}" }
        ?: return ""
    val singleLine = extracted
        .replace("\\n", " ")
        .replace("\\t", " ")
        .replace("\\\"", "\"")
        .replace('\n', ' ')
        .trim()
    return if (singleLine.length > MAX_TOOL_SUMMARY_LENGTH) {
        singleLine.take(MAX_TOOL_SUMMARY_LENGTH) + "…"
    } else {
        singleLine
    }
}
