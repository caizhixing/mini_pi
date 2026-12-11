package com.mini.pi.core.compact

import com.mini.pi.core.AgentConfig
import com.mini.pi.core.ChatMessage
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.LlmProvider
import com.mini.pi.core.LlmRequest
import com.mini.pi.core.MessageRole
import com.mini.pi.core.ProviderEvent
import com.mini.pi.core.StopReason
import com.mini.pi.core.TokenEstimator
import com.mini.pi.core.ToolCall
import com.mini.pi.core.Usage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PicoCompactorTest {
    private val summary = """
        ## 目标
        完成 issue 3
        ## 已完成
        写 provider
        ## 关键发现
        切点要避开 toolResult
        ## 当前状态
        测试中
        ## 下一步
        提 PR
    """.trimIndent()

    private fun config(
        keepRecentTokens: Int = 8,
        contextWindow: Int = 128_000,
        autoCompactRatio: Double = 0.8,
    ): AgentConfig = AgentConfig(
        model = "test-model",
        contextWindow = contextWindow,
        autoCompactRatio = autoCompactRatio,
        keepRecentTokens = keepRecentTokens,
    )

    private fun message(role: MessageRole, content: String): ChatMessage = ChatMessage(role, content)

    private fun history(): List<ChatMessage> = listOf(
        ChatMessage.system("sys!"),
        message(MessageRole.USER, "earlier user message"),
        ChatMessage.assistant("recent assistant"),
        message(MessageRole.USER, "recent user"),
    )

    @Test
    fun keepsRecentMessagesAndSummarizesPrefix() = runTest {
        val provider = FakeProvider { listOf(finished(summary)) }
        val messages = history()
        val outcome = PicoCompactor(provider, "compactor-model").compact(messages, null, config())

        assertEquals(summary, outcome?.summary)
        assertEquals(messages.drop(2), outcome?.keptMessages)
        assertEquals(TokenEstimator.estimateMessages(messages), outcome?.tokensBefore)
        val request = provider.requests.single()
        assertEquals("compactor-model", request.model)
        assertEquals(MessageRole.SYSTEM, request.messages[0].role)
        assertTrue(request.messages[0].content.contains("## 目标"))
        assertTrue(request.messages[0].content.contains("## 已完成"))
        assertTrue(request.messages[0].content.contains("## 关键发现"))
        assertTrue(request.messages[0].content.contains("## 当前状态"))
        assertTrue(request.messages[0].content.contains("## 下一步"))
        val transcript = request.messages[1].content
        assertTrue(transcript.contains("earlier user message"))
        assertFalse(transcript.contains("recent assistant"))
    }

    @Test
    fun neverCutsBetweenToolCallAndResult() = runTest {
        val messages = listOf(
            ChatMessage.system("sys!"),
            message(MessageRole.USER, "run tool"),
            ChatMessage.assistant("", toolCalls = listOf(ToolCall("call_1", "read", "{}"))),
            ChatMessage.toolResult("call_1", "read", "file body"),
            ChatMessage.assistant("done"),
        )
        val provider = FakeProvider { listOf(finished(summary)) }
        val outcome = PicoCompactor(provider, "m").compact(messages, null, config(keepRecentTokens = 6))

        assertEquals(messages.drop(2), outcome?.keptMessages)
        assertEquals(MessageRole.ASSISTANT, outcome?.keptMessages?.first()?.role)
        assertEquals("call_1", outcome?.keptMessages?.first()?.toolCalls?.single()?.id)
        assertEquals(MessageRole.TOOL, outcome?.keptMessages?.get(1)?.role)
    }

    @Test
    fun passesFocusToProvider() = runTest {
        val provider = FakeProvider { listOf(finished(summary)) }
        PicoCompactor(provider, "m").compact(history(), "重构 provider", config())

        assertTrue(provider.requests.single().messages[1].content.contains("本次压缩关注点：重构 provider"))
    }

    @Test
    fun returnsNullWhenProviderFails() = runTest {
        val provider = FakeProvider {
            listOf(ProviderEvent.Failed(ErrorCategory.MODEL, "[model] boom"))
        }
        assertNull(PicoCompactor(provider, "m").compact(history(), null, config()))
    }

    @Test
    fun returnsNullWhenProviderThrows() = runTest {
        val provider = FakeProvider { error("network down") }
        assertNull(PicoCompactor(provider, "m").compact(history(), null, config()))
    }

    @Test
    fun returnsNullWhenSummaryIsBlank() = runTest {
        val provider = FakeProvider { listOf(finished("   ")) }
        assertNull(PicoCompactor(provider, "m").compact(history(), null, config()))
    }

    @Test
    fun returnsNullWhenNothingCanBeSummarized() = runTest {
        val provider = FakeProvider { listOf(finished(summary)) }
        val outcome = PicoCompactor(provider, "m").compact(history(), null, config(keepRecentTokens = 10_000))

        assertNull(outcome)
        assertTrue(provider.requests.isEmpty())
    }

    @Test
    fun shouldCompactUsesAutoCompactRatio() = runTest {
        val compactor = PicoCompactor(FakeProvider { emptyList() }, "m")
        val below = listOf(ChatMessage.system("x".repeat(304)))
        val above = listOf(ChatMessage.system("x".repeat(308)))

        assertFalse(compactor.shouldCompact(below, config(contextWindow = 100)))
        assertTrue(compactor.shouldCompact(above, config(contextWindow = 100)))
    }

    @Test
    fun estimateTokensMatchesEstimator() {
        val messages = history()
        val compactor = PicoCompactor(FakeProvider { emptyList() }, "m")
        assertEquals(TokenEstimator.estimateMessages(messages), compactor.estimateTokens(messages))
    }

    private fun finished(content: String): ProviderEvent.Finished = ProviderEvent.Finished(
        message = ChatMessage.assistant(content = content, usage = Usage(), stopReason = StopReason.STOP),
        usage = Usage(),
    )

    private class FakeProvider(
        private val behavior: (LlmRequest) -> List<ProviderEvent>,
    ) : LlmProvider {
        val requests = mutableListOf<LlmRequest>()

        override val name: String = "fake"

        override fun complete(request: LlmRequest): Flow<ProviderEvent> = flow {
            requests.add(request)
            behavior(request).forEach { emit(it) }
        }
    }
}
