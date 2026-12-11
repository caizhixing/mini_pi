package com.mini.pi.core.provider

import com.mini.pi.core.ChatMessage
import com.mini.pi.core.MessageRole
import com.mini.pi.core.ProviderEvent
import com.mini.pi.core.StopReason
import com.mini.pi.core.ToolCall
import com.mini.pi.core.Usage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

internal class OpenAiStreamFailure(message: String, cause: Throwable? = null) : Exception(message, cause)

internal class OpenAiStreamDecoder {
    private val content = StringBuilder()
    private val toolBuilders = linkedMapOf<Int, ToolCallBuilder>()
    private var finishReason: String? = null

    var usage: Usage = Usage()
        private set

    fun onData(payload: String): List<ProviderEvent> {
        val root = runCatching { Json.parseToJsonElement(payload) }.getOrNull()
        if (root !is JsonObject) throw OpenAiStreamFailure("SSE 数据不是合法 JSON 对象")
        parseUsage(root)
        val choices = root["choices"] as? JsonArray ?: return emptyList()
        val choice = choices.firstOrNull() as? JsonObject ?: return emptyList()
        choice["finish_reason"].asString()?.let { finishReason = it }
        val delta = choice["delta"] as? JsonObject ?: return emptyList()
        return buildList {
            delta["content"].asString()?.let { text ->
                content.append(text)
                add(ProviderEvent.TextDelta(text))
            }
            addAll(parseToolCallDeltas(delta))
        }
    }

    fun toFinishedMessage(createdAt: Long): ChatMessage {
        val calls = toolBuilders.toSortedMap().values.mapNotNull { it.toToolCall() }
        return ChatMessage(
            role = MessageRole.ASSISTANT,
            content = content.toString(),
            toolCalls = calls,
            usage = usage,
            stopReason = mapStopReason(calls.isNotEmpty()),
            createdAt = createdAt,
        )
    }

    private fun parseUsage(root: JsonObject) {
        val raw = root["usage"] as? JsonObject ?: return
        val cacheDetails = raw["prompt_tokens_details"] as? JsonObject
        usage = Usage(
            inputTokens = raw["prompt_tokens"].asInt() ?: 0,
            outputTokens = raw["completion_tokens"].asInt() ?: 0,
            cachedInputTokens = raw["prompt_cache_hit_tokens"].asInt()
                ?: cacheDetails?.get("cached_tokens").asInt()
                ?: 0,
        )
    }

    private fun parseToolCallDeltas(delta: JsonObject): List<ProviderEvent> {
        val rawCalls = delta["tool_calls"] as? JsonArray ?: return emptyList()
        return rawCalls.mapIndexedNotNull { position, element ->
            val call = element as? JsonObject ?: return@mapIndexedNotNull null
            val index = call["index"].asInt() ?: position
            val function = call["function"] as? JsonObject
            val id = call["id"].asString()
            val name = function?.get("name").asString()
            val argumentsDelta = function?.get("arguments").asString().orEmpty()
            val builder = toolBuilders.getOrPut(index) { ToolCallBuilder() }
            builder.id = builder.id ?: id
            builder.name = builder.name ?: name
            builder.arguments.append(argumentsDelta)
            ProviderEvent.ToolCallDelta(index, id, name, argumentsDelta)
        }
    }

    private fun mapStopReason(hasToolCalls: Boolean): StopReason = when {
        finishReason == "tool_calls" -> StopReason.TOOL_USE
        finishReason == "length" -> StopReason.LENGTH
        finishReason == "stop" -> StopReason.STOP
        finishReason != null -> StopReason.STOP
        hasToolCalls -> StopReason.TOOL_USE
        else -> StopReason.STOP
    }
}

private class ToolCallBuilder {
    var id: String? = null
    var name: String? = null
    val arguments = StringBuilder()

    fun toToolCall(): ToolCall? {
        val callId = id ?: return null
        val callName = name ?: return null
        return ToolCall(callId, callName, arguments.toString().ifEmpty { "{}" })
    }
}

private fun JsonElement?.asString(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonElement?.asInt(): Int? = (this as? JsonPrimitive)?.intOrNull
