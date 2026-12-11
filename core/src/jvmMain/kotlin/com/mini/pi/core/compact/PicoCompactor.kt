package com.mini.pi.core.compact

import com.mini.pi.core.AgentConfig
import com.mini.pi.core.ChatMessage
import com.mini.pi.core.CompactionOutcome
import com.mini.pi.core.Compactor
import com.mini.pi.core.LlmProvider
import com.mini.pi.core.TokenEstimator

/**
 * 压缩实现：保留最近 keepRecentTokens 的原文，更早的部分交给摘要模型生成五段摘要。
 * 切点绝不落在 toolResult 上（向前移动到 toolResult 所属的 assistant 消息）。
 *
 * 由 context 任务实现（PRD FR-X-2/3/4/5/6/8）。
 */
class PicoCompactor(
    private val provider: LlmProvider,
    private val model: String,
) : Compactor {
    override fun estimateTokens(messages: List<ChatMessage>): Int = TokenEstimator.estimateMessages(messages)

    override fun shouldCompact(messages: List<ChatMessage>, config: AgentConfig): Boolean {
        val tokens = TokenEstimator.estimateMessages(messages)
        return tokens > (config.contextWindow * config.autoCompactRatio).toInt()
    }

    override suspend fun compact(
        messages: List<ChatMessage>,
        focus: String?,
        config: AgentConfig,
    ): CompactionOutcome? {
        // STUB: 由 context 任务实现。
        return null
    }
}
