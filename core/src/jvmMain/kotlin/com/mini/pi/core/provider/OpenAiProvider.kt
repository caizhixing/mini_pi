package com.mini.pi.core.provider

import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.LlmProvider
import com.mini.pi.core.LlmRequest
import com.mini.pi.core.ProviderEvent
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.accept
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readUTF8Line
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow

/**
 * OpenAI 兼容的流式客户端（DeepSeek / 通义 / 本地 vLLM 均可）。
 * 契约与 pi 的 StreamFn 相同：不抛异常，失败编码成 ProviderEvent.Failed。
 * 单次请求最多重试一次：429/5xx、连接中断、流提前关闭。
 */
class OpenAiProvider(
    private val baseUrl: String,
    private val apiKey: String,
    private val model: String,
) : LlmProvider {
    override val name: String = "openai-compatible"

    override fun complete(request: LlmRequest): Flow<ProviderEvent> = flow {
        val payload = OpenAiWire.encodeRequest(request, model)
        val createdAt = System.currentTimeMillis()
        var retried = false
        while (true) {
            try {
                emitAttempt(payload, createdAt)
                return@flow
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: OpenAiRequestFailure) {
                if (!failure.retryable || retried) {
                    emit(ProviderEvent.Failed(ErrorCategory.MODEL, failure.message ?: "请求失败"))
                    return@flow
                }
                retried = true
                delay(RETRY_DELAY_MS)
            } catch (failure: OpenAiStreamFailure) {
                if (retried) {
                    emit(ProviderEvent.Failed(ErrorCategory.MODEL, "[model] 流式响应中断: ${failure.message}"))
                    return@flow
                }
                retried = true
                delay(RETRY_DELAY_MS)
            } catch (error: Exception) {
                if (retried) {
                    emit(ProviderEvent.Failed(ErrorCategory.MODEL, "[model] 请求失败: ${describe(error)}"))
                    return@flow
                }
                retried = true
                delay(RETRY_DELAY_MS)
            }
        }
    }

    private suspend fun FlowCollector<ProviderEvent>.emitAttempt(payload: String, createdAt: Long) {
        val response = httpClient.post(baseUrl) {
            contentType(ContentType.Application.Json)
            header(HttpHeaders.Authorization, "Bearer $apiKey")
            accept(ContentType.Text.EventStream)
            setBody(payload)
        }
        if (!response.status.isSuccess()) {
            throw classify(response.status.value, response.bodyAsText())
        }
        emitSse(response, createdAt)
    }

    private suspend fun FlowCollector<ProviderEvent>.emitSse(response: HttpResponse, createdAt: Long) {
        val decoder = OpenAiStreamDecoder()
        val channel = response.bodyAsChannel()
        val dataLines = StringBuilder()
        while (true) {
            val line = channel.readUTF8Line() ?: throw OpenAiStreamFailure("连接在 [DONE] 之前关闭")
            when {
                line.isEmpty() -> {
                    if (dataLines.isNotEmpty()) {
                        val done = dispatch(decoder, dataLines.toString())
                        dataLines.clear()
                        if (done) break
                    }
                }
                line.startsWith("data:") -> {
                    dataLines.append(line.removePrefix("data:").trimStart()).append('\n')
                }
            }
        }
        emit(ProviderEvent.Finished(decoder.toFinishedMessage(createdAt), decoder.usage))
    }

    private suspend fun FlowCollector<ProviderEvent>.dispatch(
        decoder: OpenAiStreamDecoder,
        data: String,
    ): Boolean {
        val payload = data.trim()
        if (payload == "[DONE]") return true
        decoder.onData(payload).forEach { emit(it) }
        return false
    }

    private fun classify(status: Int, body: String): OpenAiRequestFailure {
        val excerpt = body.replace('\n', ' ').take(MAX_ERROR_BODY_CHARS)
        return when {
            status == 401 || status == 402 || status == 403 -> OpenAiRequestFailure(
                retryable = false,
                message = "[model] HTTP $status 请求被拒绝，请检查 API key 与账户状态: $excerpt",
            )
            status == 429 || status >= 500 -> OpenAiRequestFailure(
                retryable = true,
                message = "[model] HTTP $status 服务暂不可用: $excerpt",
            )
            status == 400 && isContextLength(body) -> OpenAiRequestFailure(
                retryable = false,
                message = "[model] context 超限（context_length），压缩历史后重试: $excerpt",
            )
            else -> OpenAiRequestFailure(
                retryable = false,
                message = "[model] HTTP $status: $excerpt",
            )
        }
    }

    private fun isContextLength(body: String): Boolean {
        val lower = body.lowercase()
        return "context_length" in lower || "context length" in lower
    }
}

private class OpenAiRequestFailure(
    val retryable: Boolean,
    message: String,
) : Exception(message)

private val httpClient: HttpClient by lazy {
    HttpClient(OkHttp) {
        engine {
            config {
                connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            }
        }
    }
}

private fun describe(error: Exception): String = error.message ?: error::class.simpleName ?: "未知错误"

private const val RETRY_DELAY_MS = 2_000L
private const val CONNECT_TIMEOUT_SECONDS = 15L
private const val READ_TIMEOUT_SECONDS = 120L
private const val MAX_ERROR_BODY_CHARS = 300
