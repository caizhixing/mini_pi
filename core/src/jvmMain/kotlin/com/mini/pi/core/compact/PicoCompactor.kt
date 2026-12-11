package com.mini.pi.core.compact

import com.mini.pi.core.AgentConfig
import com.mini.pi.core.ChatMessage
import com.mini.pi.core.CompactionOutcome
import com.mini.pi.core.Compactor
import com.mini.pi.core.LlmProvider
import com.mini.pi.core.LlmRequest
import com.mini.pi.core.MessageRole
import com.mini.pi.core.ProviderEvent
import com.mini.pi.core.TokenEstimator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.toList

/**
 * 压缩实现：保留最近 keepRecentTokens 的原文，更早的部分交给摘要模型生成五段摘要。
 * 切点绝不落在 toolResult 上（向前移动到 toolResult 所属的 assistant 消息之前）。
 * 摘要失败返回 null，调用方保持原历史不变。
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
        val cut = findCutIndex(messages, config.keepRecentTokens)
        if (cut <= 0) return null
        val summary = summarize(messages.subList(0, cut), focus, config) ?: return null
        return CompactionOutcome(
            summary = summary,
            keptMessages = messages.drop(cut),
            tokensBefore = estimateTokens(messages),
        )
    }

    private fun findCutIndex(messages: List<ChatMessage>, keepRecentTokens: Int): Int {
        var keptTokens = 0
        var cut = messages.size
        while (cut > 0 && keptTokens < keepRecentTokens) {
            cut -= 1
            keptTokens += TokenEstimator.estimateMessage(messages[cut])
        }
        while (cut > 0 && messages[cut].role == MessageRole.TOOL) {
            cut -= 1
        }
        return cut
    }

    private suspend fun summarize(prefix: List<ChatMessage>, focus: String?, config: AgentConfig): String? {
        val request = LlmRequest(
            model = model,
            messages = listOf(
                ChatMessage.system(SUMMARY_SYSTEM_PROMPT),
                ChatMessage.user(renderTranscript(prefix, focus)),
            ),
            temperature = config.temperature,
            maxTokens = config.maxOutputTokens,
        )
        val events = try {
            provider.complete(request).toList()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return null
        }
        val finished = events.filterIsInstance<ProviderEvent.Finished>().lastOrNull() ?: return null
        return finished.message.content.takeIf { it.isNotBlank() }
    }

    private fun renderTranscript(prefix: List<ChatMessage>, focus: String?): String = buildString {
        appendLine("请压缩以下对话历史。")
        if (!focus.isNullOrBlank()) {
            appendLine("本次压缩关注点：$focus")
        }
        appendLine()
        prefix.forEach { appendLine(renderMessage(it)) }
    }

    private fun renderMessage(message: ChatMessage): String = buildString {
        append('[').append(message.role.wireName()).append("] ").appendLine(message.content)
        message.toolCalls.forEach { call ->
            appendLine("  工具调用 ${call.name}(${call.argumentsJson}) id=${call.id}")
        }
        if (message.role == MessageRole.TOOL) {
            append("  工具结果 tool_call_id=").append(message.toolCallId.orEmpty())
            append(" name=").append(message.toolName.orEmpty())
            appendLine(" error=${message.isError}")
        }
    }

    private fun MessageRole.wireName(): String = when (this) {
        MessageRole.SYSTEM -> "system"
        MessageRole.USER -> "user"
        MessageRole.ASSISTANT -> "assistant"
        MessageRole.TOOL -> "tool"
    }

    private companion object {
        const val SUMMARY_SYSTEM_PROMPT = """你是对话压缩器。把给定的对话历史压缩成一份结构化摘要。
必须且只能使用以下五个固定标题，顺序不变：
## 目标
## 已完成
## 关键发现
## 当前状态
## 下一步
要求：保留后续工作必需的文件路径、命令、错误信息与未决问题；不要编造未出现的信息；直接输出摘要正文，不要额外解释。"""
    }
}
