package com.mini.pi.core.provider

import com.mini.pi.core.ChatMessage
import com.mini.pi.core.LlmRequest
import com.mini.pi.core.MessageRole
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolSpec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

internal object OpenAiWire {
    fun encodeRequest(request: LlmRequest, model: String): String {
        val payload = buildJsonObject {
            put("model", model)
            put("messages", buildJsonArray { request.messages.forEach { add(encodeMessage(it)) } })
            if (request.tools.isNotEmpty()) {
                put("tools", buildJsonArray { request.tools.forEach { add(encodeTool(it)) } })
            }
            put("temperature", request.temperature)
            put("max_tokens", request.maxTokens)
            put("stream", true)
        }
        return payload.toString()
    }

    private fun encodeMessage(message: ChatMessage): JsonObject = buildJsonObject {
        put("role", message.role.wireName())
        put("content", message.content)
        when (message.role) {
            MessageRole.TOOL -> {
                put("tool_call_id", message.toolCallId.orEmpty())
                message.toolName?.let { put("name", it) }
            }
            MessageRole.ASSISTANT -> if (message.toolCalls.isNotEmpty()) {
                put("tool_calls", buildJsonArray { message.toolCalls.forEach { add(encodeToolCall(it)) } })
            }
            else -> Unit
        }
    }

    private fun encodeToolCall(call: ToolCall): JsonObject = buildJsonObject {
        put("id", call.id)
        put("type", "function")
        putJsonObject("function") {
            put("name", call.name)
            put("arguments", call.argumentsJson)
        }
    }

    private fun encodeTool(spec: ToolSpec): JsonObject = buildJsonObject {
        put("type", "function")
        putJsonObject("function") {
            put("name", spec.name)
            put("description", spec.description)
            put("parameters", parseParameters(spec.parametersJson))
        }
    }

    private fun parseParameters(raw: String): JsonElement = runCatching { Json.parseToJsonElement(raw) }
        .getOrElse { buildJsonObject { put("type", "object") } }

    private fun MessageRole.wireName(): String = when (this) {
        MessageRole.SYSTEM -> "system"
        MessageRole.USER -> "user"
        MessageRole.ASSISTANT -> "assistant"
        MessageRole.TOOL -> "tool"
    }
}
