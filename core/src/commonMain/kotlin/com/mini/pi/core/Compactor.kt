package com.mini.pi.core

/**
 * 上下文压缩。Agent 只依赖接口，摘要模型调用在实现里。
 */
interface Compactor {
    fun estimateTokens(messages: List<ChatMessage>): Int

    fun shouldCompact(messages: List<ChatMessage>, config: AgentConfig): Boolean

    /**
     * 生成摘要。返回 null 表示压缩失败，调用方保持原历史不变。
     * 切点绝不落在 toolResult 上。
     */
    suspend fun compact(
        messages: List<ChatMessage>,
        focus: String?,
        config: AgentConfig,
    ): CompactionOutcome?
}

data class CompactionOutcome(
    val summary: String,
    val keptMessages: List<ChatMessage>,
    val tokensBefore: Int,
)

/**
 * 降级实现：禁用自动压缩，供不支持摘要的 provider 使用。
 */
object NoopCompactor : Compactor {
    override fun estimateTokens(messages: List<ChatMessage>): Int = TokenEstimator.estimateMessages(messages)

    override fun shouldCompact(messages: List<ChatMessage>, config: AgentConfig): Boolean = false

    override suspend fun compact(
        messages: List<ChatMessage>,
        focus: String?,
        config: AgentConfig,
    ): CompactionOutcome? = null
}

/**
 * 4 段固定系统提示词之外的环境信息。
 */
data class EnvironmentInfo(
    val cwd: String,
    val os: String,
    val date: String,
    val appVersion: String = "0.1.0",
    val gitStatus: String? = null,
    val extraInstructions: String? = null,
)

interface PromptBuilder {
    suspend fun build(environment: EnvironmentInfo): String
}

object EmptyPromptBuilder : PromptBuilder {
    override suspend fun build(environment: EnvironmentInfo): String = buildString {
        appendLine("## 角色")
        appendLine("你是 pico，一个运行在 ${environment.os} 上的极简 coding agent。")
        appendLine()
        appendLine("## 环境")
        appendLine("cwd: ${environment.cwd}")
        appendLine("date: ${environment.date}")
    }
}
