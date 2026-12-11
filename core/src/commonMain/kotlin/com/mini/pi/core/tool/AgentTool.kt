package com.mini.pi.core.tool

import com.mini.pi.core.AgentEvent
import com.mini.pi.core.ToolArgs
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import kotlinx.serialization.json.JsonObject

/**
 * 内核认识的工具。与 pi 的 AgentTool 对齐：
 * - spec 是给模型的 JSON Schema 声明
 * - execute 通过返回值表达失败（isError），也可以抛异常，由循环兜底转成错误结果
 */
interface AgentTool {
    val spec: ToolSpec

    suspend fun execute(call: ToolCall): ToolResult
}

/**
 * 工具参数 JSON Schema 校验（Pi 用 pi-schema，这里实现 v1 需要的子集）。
 * 返回空列表表示通过；否则每条是一句人类可读的校验错误。
 */
object JsonSchemaValidator {
    fun validate(schemaJson: String, args: JsonObject): List<String> = SchemaValidator.validate(schemaJson, args)
}

/**
 * 工具注册表：按名字查找工具，并给模型生成声明列表。
 */
class ToolRegistry(tools: List<AgentTool>) {
    private val byName: Map<String, AgentTool> = tools.associateBy { it.spec.name }

    val tools: List<AgentTool> = tools.toList()

    fun find(name: String): AgentTool? = byName[name]

    fun specs(): List<ToolSpec> = this.tools.map { it.spec }
}

/**
 * 工具调用的通用入口，负责参数解析与 schema 校验。
 * 校验失败不执行工具，把错误作为 toolResult 回传。
 */
suspend fun AgentTool.executeValidated(call: ToolCall): ToolResult {
    val parsed = ToolArgs.parse(call)
    val args = parsed.getOrElse {
        return ToolResult(
            toolCallId = call.id,
            toolName = call.name,
            content = "工具参数不是合法 JSON 对象：${it.message}。请修正后重试。",
            isError = true,
        )
    }
    val errors = JsonSchemaValidator.validate(spec.parametersJson, args)
    if (errors.isNotEmpty()) {
        return ToolResult(
            toolCallId = call.id,
            toolName = call.name,
            content = "工具参数校验失败：\n" + errors.joinToString("\n") { "- $it" },
            isError = true,
        )
    }
    return execute(call)
}

/**
 * 循环对工具执行的钩子。beforeToolCall 用于确认流程（bash 写操作），
 * afterToolCall 用于统一改写结果（例如追加提示）。
 */
data class AgentLoopHooks(
    val transformContext: suspend (List<com.mini.pi.core.ChatMessage>) -> List<com.mini.pi.core.ChatMessage> = { it },
    val beforeToolCall: suspend (ToolCall, JsonObject?) -> BeforeToolCallResult = { _, _ -> BeforeToolCallResult.Allow },
    val afterToolCall: suspend (ToolCall, ToolResult) -> ToolResult = { _, result -> result },
)

sealed interface BeforeToolCallResult {
    data object Allow : BeforeToolCallResult

    data class Block(
        val reason: String,
        val terminate: Boolean = false,
    ) : BeforeToolCallResult
}

/**
 * 供外部（UI / 测试）观察的单次循环结果。
 */
data class AgentLoopResult(
    val messages: List<com.mini.pi.core.ChatMessage>,
    val newMessages: List<com.mini.pi.core.ChatMessage>,
    val totalUsage: com.mini.pi.core.Usage,
    val lastAssistant: com.mini.pi.core.ChatMessage?,
    val turns: Int,
)

/** 事件发射器别名，减少长签名。 */
typealias AgentEventEmitter = suspend (AgentEvent) -> Unit
