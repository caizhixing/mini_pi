package com.mini.pi.core

/**
 * agent 对外发射的事件。UI 只订阅事件，不读内部状态。
 */
sealed interface AgentEvent {
    data object AgentStart : AgentEvent

    data class AgentEnd(val messages: List<ChatMessage>) : AgentEvent

    data object TurnStart : AgentEvent

    data class TurnEnd(
        val message: ChatMessage,
        val toolResults: List<ChatMessage>,
    ) : AgentEvent

    data class MessageStart(val message: ChatMessage) : AgentEvent

    /** 流式增量：message 是「当前已收到的完整半成品」，UI 原位替换即可。 */
    data class MessageUpdate(val message: ChatMessage) : AgentEvent

    data class MessageEnd(val message: ChatMessage) : AgentEvent

    data class ToolExecutionStart(
        val toolCallId: String,
        val toolName: String,
        val argumentsJson: String,
    ) : AgentEvent

    data class ToolExecutionUpdate(
        val toolCallId: String,
        val toolName: String,
        val partialContent: String,
    ) : AgentEvent

    data class ToolExecutionEnd(
        val toolCallId: String,
        val toolName: String,
        val result: ToolResult,
    ) : AgentEvent

    data class Compaction(
        val summary: String,
        val tokensBefore: Int,
    ) : AgentEvent

    data class Cost(
        val turnCostUsd: Double,
        val totalCostUsd: Double,
    ) : AgentEvent

    data class Failure(
        val category: ErrorCategory,
        val message: String,
    ) : AgentEvent
}
