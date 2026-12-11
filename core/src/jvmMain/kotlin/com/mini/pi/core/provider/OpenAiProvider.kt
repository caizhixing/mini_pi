package com.mini.pi.core.provider

import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.LlmProvider
import com.mini.pi.core.LlmRequest
import com.mini.pi.core.ProviderEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * OpenAI 兼容的流式客户端（DeepSeek / 通义 / 本地 vLLM 均可）。
 * 实现契约与 pi 的 StreamFn 相同：不抛异常，失败编码成 ProviderEvent.Failed。
 *
 * 由 context 任务实现：SSE 解析、工具调用增量聚合、429/5xx 重试一次。
 */
class OpenAiProvider(
    private val baseUrl: String,
    private val apiKey: String,
    private val model: String,
) : LlmProvider {
    override val name: String = "openai-compatible"

    override fun complete(request: LlmRequest): Flow<ProviderEvent> = flow {
        emit(ProviderEvent.Failed(ErrorCategory.MODEL, "OpenAI provider 尚未实现"))
    }
}
