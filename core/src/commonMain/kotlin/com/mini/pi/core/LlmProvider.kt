package com.mini.pi.core

import kotlinx.coroutines.flow.Flow

/**
 * 一次模型请求。system 提示词与历史都在 messages 里（transcript 单一真相），
 * tools 是工具声明；转换由 provider 负责。
 */
data class LlmRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val tools: List<ToolSpec> = emptyList(),
    val temperature: Double = 0.2,
    val maxTokens: Int = 8_192,
)

/**
 * provider 的流式事件。provider 契约与 pi 的 StreamFn 相同：
 * 不抛异常，失败编码成 Failed + stopReason。
 */
sealed interface ProviderEvent {
    data class TextDelta(val text: String) : ProviderEvent

    data class ToolCallDelta(
        val index: Int,
        val id: String? = null,
        val name: String? = null,
        val argumentsDelta: String = "",
    ) : ProviderEvent

    data class Finished(val message: ChatMessage, val usage: Usage) : ProviderEvent

    data class Failed(
        val category: ErrorCategory,
        val message: String,
        val stopReason: StopReason = StopReason.ERROR,
    ) : ProviderEvent
}

/**
 * 模型层的唯一依赖点。实现可以是 OpenAI 兼容 HTTP 客户端，也可以是测试假 provider。
 */
interface LlmProvider {
    val name: String

    fun complete(request: LlmRequest): Flow<ProviderEvent>
}
