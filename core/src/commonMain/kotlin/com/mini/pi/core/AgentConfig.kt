package com.mini.pi.core

import kotlin.math.ceil

/**
 * 单请求时给模型的价格（美元 / 百万 token）。
 */
data class ModelPricing(
    val inputPerMillionUsd: Double = 0.27,
    val outputPerMillionUsd: Double = 1.10,
    val cachedInputPerMillionUsd: Double = 0.07,
) {
    fun cost(usage: Usage): Double {
        val cached = usage.cachedInputTokens.coerceAtMost(usage.inputTokens)
        val fresh = usage.inputTokens - cached
        return fresh / 1_000_000.0 * inputPerMillionUsd +
            cached / 1_000_000.0 * cachedInputPerMillionUsd +
            usage.outputTokens / 1_000_000.0 * outputPerMillionUsd
    }
}

/**
 * 一次运行的静态配置。工具集在 Agent 构造时固定，因此与 pi 不同，不需要请求级工具增删。
 */
data class AgentConfig(
    val model: String = "deepseek-chat",
    val contextWindow: Int = 128_000,
    val maxOutputTokens: Int = 8_192,
    val temperature: Double = 0.2,
    val autoCompactRatio: Double = 0.8,
    val keepRecentTokens: Int = 20_000,
    val maxTurns: Int = 50,
    val requestTimeoutMs: Long = 120_000,
    val pricing: ModelPricing = ModelPricing(),
)

/**
 * token 估算器。优先用上次 usage，缺失时按字符数估算（约 4 字符 / token）。
 */
object TokenEstimator {
    private const val CHARS_PER_TOKEN = 4.0
    private const val PER_MESSAGE_OVERHEAD = 4

    fun estimateText(text: String): Int = ceil(text.length / CHARS_PER_TOKEN).toInt()

    fun estimateMessage(message: ChatMessage): Int {
        var tokens = PER_MESSAGE_OVERHEAD + estimateText(message.content)
        for (call in message.toolCalls) {
            tokens += PER_MESSAGE_OVERHEAD + estimateText(call.name) + estimateText(call.argumentsJson)
        }
        return tokens
    }

    fun estimateMessages(messages: List<ChatMessage>): Int = messages.sumOf { estimateMessage(it) }
}

/**
 * 失败抛出时唯一的对外异常类型，避免把内部异常直接泄漏给 UI。
 */
class PicoException(
    val category: ErrorCategory,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
