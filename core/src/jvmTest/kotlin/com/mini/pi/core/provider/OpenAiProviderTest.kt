package com.mini.pi.core.provider

import com.mini.pi.core.ChatMessage
import com.mini.pi.core.ErrorCategory
import com.mini.pi.core.LlmRequest
import com.mini.pi.core.ProviderEvent
import com.mini.pi.core.StopReason
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.support.FakeResponse
import com.mini.pi.core.support.RecordingHttpServer
import com.mini.pi.core.support.sseDone
import com.mini.pi.core.support.sseEvent
import com.mini.pi.core.support.sseTextDelta
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenAiProviderTest {
    private fun stream(vararg chunks: String): FakeResponse = FakeResponse.Stream(chunks.toList())

    private fun provider(server: RecordingHttpServer): OpenAiProvider =
        OpenAiProvider(baseUrl = server.baseUrl, apiKey = "test-key", model = "test-model")

    private fun request(): LlmRequest = LlmRequest(
        model = "request-model",
        messages = listOf(
            ChatMessage.system("be nice"),
            ChatMessage.user("hi"),
            ChatMessage.assistant(
                content = "",
                toolCalls = listOf(ToolCall("call_1", "read_file", "{\"path\":\"a.txt\"}")),
            ),
            ChatMessage.toolResult("call_1", "read_file", "content"),
        ),
        tools = listOf(
            ToolSpec("read_file", "Read file", "reads a file", "{\"type\":\"object\"}"),
        ),
        temperature = 0.3,
        maxTokens = 256,
    )

    @Test
    fun textDeltasAndFinished() = runTest {
        RecordingHttpServer().use { server ->
            server.enqueue(stream(sseTextDelta("Hel"), sseTextDelta("lo"), sseDone()))
            val events = provider(server).complete(request()).toList()
            val deltas = events.filterIsInstance<ProviderEvent.TextDelta>().map { it.text }
            assertEquals(listOf("Hel", "lo"), deltas)
            val finished = events.filterIsInstance<ProviderEvent.Finished>().single()
            assertEquals("Hello", finished.message.content)
            assertEquals(StopReason.STOP, finished.message.stopReason)
            assertEquals(1, server.requests.size)
        }
    }

    @Test
    fun multiLineDataPayloadIsJoined() = runTest {
        RecordingHttpServer().use { server ->
            val chunk = "data: {\"choices\":[{\"index\":0,\"delta\":\ndata: {\"content\":\"Hi\"}}]}\n\n"
            server.enqueue(stream(chunk, sseDone()))
            val events = provider(server).complete(request()).toList()
            assertEquals("Hi", events.filterIsInstance<ProviderEvent.TextDelta>().single().text)
        }
    }

    @Test
    fun toolCallDeltasAreAggregatedByIndex() = runTest {
        RecordingHttpServer().use { server ->
            server.enqueue(
                stream(
                    sseEvent("{\"choices\":[{\"index\":0,\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"call_1\",\"type\":\"function\",\"function\":{\"name\":\"read_file\",\"arguments\":\"\"}}]}}]}"),
                    sseEvent("{\"choices\":[{\"index\":0,\"delta\":{\"tool_calls\":[{\"index\":0,\"function\":{\"arguments\":\"{\\\"path\\\":\"}}]}}]}"),
                    sseEvent("{\"choices\":[{\"index\":0,\"delta\":{\"tool_calls\":[{\"index\":0,\"function\":{\"arguments\":\"\\\"a.txt\\\"}\"}}]}}]}"),
                    sseEvent("{\"choices\":[{\"index\":0,\"finish_reason\":\"tool_calls\",\"delta\":{}}]}"),
                    sseDone(),
                ),
            )
            val events = provider(server).complete(request()).toList()
            assertEquals(3, events.filterIsInstance<ProviderEvent.ToolCallDelta>().size)
            val finished = events.filterIsInstance<ProviderEvent.Finished>().single()
            assertEquals(listOf(ToolCall("call_1", "read_file", "{\"path\":\"a.txt\"}")), finished.message.toolCalls)
            assertEquals(StopReason.TOOL_USE, finished.message.stopReason)
        }
    }

    @Test
    fun mapsDeepSeekUsage() = runTest {
        RecordingHttpServer().use { server ->
            server.enqueue(
                stream(
                    sseTextDelta("ok"),
                    sseEvent("{\"choices\":[],\"usage\":{\"prompt_tokens\":10,\"completion_tokens\":5,\"prompt_cache_hit_tokens\":4}}"),
                    sseDone(),
                ),
            )
            val events = provider(server).complete(request()).toList()
            val finished = events.filterIsInstance<ProviderEvent.Finished>().single()
            assertEquals(10, finished.message.usage?.inputTokens)
            assertEquals(5, finished.message.usage?.outputTokens)
            assertEquals(4, finished.usage.cachedInputTokens)
        }
    }

    @Test
    fun mapsOpenAiCachedTokensUsage() = runTest {
        RecordingHttpServer().use { server ->
            server.enqueue(
                stream(
                    sseEvent("{\"choices\":[],\"usage\":{\"prompt_tokens\":7,\"completion_tokens\":3,\"prompt_tokens_details\":{\"cached_tokens\":2}}}"),
                    sseDone(),
                ),
            )
            val events = provider(server).complete(request()).toList()
            val finished = events.filterIsInstance<ProviderEvent.Finished>().single()
            assertEquals(7, finished.usage.inputTokens)
            assertEquals(3, finished.usage.outputTokens)
            assertEquals(2, finished.usage.cachedInputTokens)
        }
    }

    @Test
    fun retriesOnceOn429ThenSucceeds() = runTest {
        RecordingHttpServer().use { server ->
            server.enqueue(FakeResponse.Error(429, "{\"error\":\"rate limited\"}"))
            server.enqueue(stream(sseTextDelta("ok"), sseDone()))
            val events = provider(server).complete(request()).toList()
            assertEquals("ok", events.filterIsInstance<ProviderEvent.Finished>().single().message.content)
            assertTrue(events.none { it is ProviderEvent.Failed })
            assertEquals(2, server.requests.size)
        }
    }

    @Test
    fun failsAfterTwoServerErrors() = runTest {
        RecordingHttpServer().use { server ->
            server.enqueue(FakeResponse.Error(503, "overloaded"))
            server.enqueue(FakeResponse.Error(503, "overloaded"))
            val events = provider(server).complete(request()).toList()
            val failed = events.filterIsInstance<ProviderEvent.Failed>().single()
            assertEquals(ErrorCategory.MODEL, failed.category)
            assertTrue(failed.message.contains("[model]"))
            assertEquals(2, server.requests.size)
        }
    }

    @Test
    fun doesNotRetryClientAuthErrors() = runTest {
        listOf(401, 402, 403).forEach { status ->
            RecordingHttpServer().use { server ->
                server.enqueue(FakeResponse.Error(status, "denied"))
                val events = provider(server).complete(request()).toList()
                val failed = events.filterIsInstance<ProviderEvent.Failed>().single()
                assertTrue(failed.message.contains("API key"))
                assertEquals(1, server.requests.size)
            }
        }
    }

    @Test
    fun retriesOnceOnServerErrorThenSucceeds() = runTest {
        RecordingHttpServer().use { server ->
            server.enqueue(FakeResponse.Error(500, "boom"))
            server.enqueue(stream(sseTextDelta("ok"), sseDone()))
            val events = provider(server).complete(request()).toList()
            assertEquals(2, server.requests.size)
            assertEquals("ok", events.filterIsInstance<ProviderEvent.Finished>().single().message.content)
        }
    }

    @Test
    fun classifiesContextLength400() = runTest {
        RecordingHttpServer().use { server ->
            server.enqueue(FakeResponse.Error(400, "{\"error\":{\"message\":\"maximum context_length is 4096\"}}"))
            val events = provider(server).complete(request()).toList()
            val failed = events.filterIsInstance<ProviderEvent.Failed>().single()
            assertEquals(ErrorCategory.MODEL, failed.category)
            assertTrue(failed.message.contains("context"))
            assertEquals(1, server.requests.size)
        }
    }

    @Test
    fun retriesOnceOnStreamInterruption() = runTest {
        RecordingHttpServer().use { server ->
            server.enqueue(stream(sseTextDelta("par")))
            server.enqueue(stream(sseTextDelta("tial"), sseDone()))
            val events = provider(server).complete(request()).toList()
            assertEquals(2, server.requests.size)
            assertEquals("tial", events.filterIsInstance<ProviderEvent.Finished>().single().message.content)
        }
    }

    @Test
    fun failsAfterTwoStreamInterruptions() = runTest {
        RecordingHttpServer().use { server ->
            server.enqueue(stream(sseTextDelta("a")))
            server.enqueue(stream(sseTextDelta("b")))
            val events = provider(server).complete(request()).toList()
            val failed = events.filterIsInstance<ProviderEvent.Failed>().single()
            assertTrue(failed.message.contains("流式响应中断"))
            assertEquals(2, server.requests.size)
        }
    }

    @Test
    fun serializesRequestAsOpenAiChatCompletion() = runTest {
        RecordingHttpServer().use { server ->
            server.enqueue(stream(sseTextDelta("ok"), sseDone()))
            provider(server).complete(request()).toList()
            val recorded = server.requests.single()
            assertEquals("Bearer test-key", recorded.authorization)
            val body = Json.parseToJsonElement(recorded.body).jsonObject
            assertEquals("test-model", body["model"]?.jsonPrimitive?.content)
            assertEquals("true", body["stream"]?.jsonPrimitive?.content)
            assertEquals("0.3", body["temperature"]?.jsonPrimitive?.content)
            assertEquals("256", body["max_tokens"]?.jsonPrimitive?.content)
            val messages = body["messages"]?.jsonArray ?: error("messages missing")
            assertEquals(4, messages.size)
            assertToolCallMessage(messages)
            assertToolResultMessage(messages)
            assertEquals("read_file", body["tools"]?.jsonArray?.single()?.jsonObject
                ?.get("function")?.jsonObject?.get("name")?.jsonPrimitive?.content)
        }
    }

    private fun assertToolCallMessage(messages: JsonArray) {
        val assistant = messages[2].jsonObject
        val calls = assistant["tool_calls"]?.jsonArray ?: error("tool_calls missing")
        val call = calls.single().jsonObject
        assertEquals("call_1", call["id"]?.jsonPrimitive?.content)
        assertEquals("function", call["type"]?.jsonPrimitive?.content)
        assertEquals("read_file", call["function"]?.jsonObject?.get("name")?.jsonPrimitive?.content)
        assertEquals("{\"path\":\"a.txt\"}", call["function"]?.jsonObject?.get("arguments")?.jsonPrimitive?.content)
    }

    private fun assertToolResultMessage(messages: JsonArray) {
        val tool = messages[3].jsonObject
        assertEquals("tool", tool["role"]?.jsonPrimitive?.content)
        assertEquals("call_1", tool["tool_call_id"]?.jsonPrimitive?.content)
        assertEquals("read_file", tool["name"]?.jsonPrimitive?.content)
    }
}
