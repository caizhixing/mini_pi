package com.mini.pi.core

import kotlinx.serialization.Serializable

/**
 * 可注入时钟：会话时间戳与文件名都走它，测试里可固定时间。
 */
interface Clock {
    fun nowMillis(): Long

    fun nowIso(): String
}

expect object SystemClock : Clock

data class AgentState(
    val sessionId: String = "",
    val isStreaming: Boolean = false,
    val messages: List<ChatMessage> = emptyList(),
    val streamingMessage: ChatMessage? = null,
    val pendingToolCalls: Set<String> = emptySet(),
    val errorMessage: String? = null,
    val turnCount: Int = 0,
    val totalUsage: Usage = Usage(),
    val totalCostUsd: Double = 0.0,
    val contextTokens: Int = 0,
    val lastStopReason: StopReason? = null,
)

/**
 * 从磁盘恢复会话时需要的初始状态。systemPrompt 只用于新会话，
 * 恢复时 messages 里已经包含历史 system 消息。
 */
data class AgentInitialState(
    val systemPrompt: String = "",
    val messages: List<ChatMessage> = emptyList(),
    val sessionId: String = "",
)

data class SessionSummary(
    val id: String,
    val filePath: String,
    val createdAt: Long,
    val model: String,
    val cwd: String,
    val messageCount: Int,
    val title: String,
)
