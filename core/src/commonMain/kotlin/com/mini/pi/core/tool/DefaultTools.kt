package com.mini.pi.core.tool

import com.mini.pi.core.ConfirmationGate
import com.mini.pi.core.PathCheck
import com.mini.pi.core.Shell
import com.mini.pi.core.ToolArgs
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.Workspace
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 默认工具集：固定 5 个（与 pi 的 8 个相比去掉 grep/find，见 PRD D4）。
 */
object DefaultTools {
    fun create(
        workspace: Workspace,
        shell: Shell,
        confirmation: ConfirmationGate,
    ): List<AgentTool> = listOf(
        ReadTool(workspace),
        WriteTool(workspace),
        EditTool(workspace),
        BashTool(shell, confirmation),
        LsTool(workspace),
    )
}

internal fun toolResult(call: ToolCall, content: String, isError: Boolean = false): ToolResult =
    ToolResult(toolCallId = call.id, toolName = call.name, content = content, isError = isError)

internal fun toolArgs(call: ToolCall): JsonObject? = ToolArgs.parse(call).getOrNull()

internal fun JsonObject.stringArg(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.longArg(name: String): Long? = stringArg(name)?.toLongOrNull()

internal fun JsonObject.intArg(name: String): Int? = stringArg(name)?.toIntOrNull()

internal fun deniedPath(call: ToolCall, check: PathCheck.Denied): ToolResult =
    toolResult(call, "路径被拒绝：${check.reason}", isError = true)

internal suspend fun guardedToolCall(call: ToolCall, block: suspend () -> ToolResult): ToolResult =
    try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        toolResult(call, "${call.name} 执行失败：${error.message ?: error::class.simpleName}", isError = true)
    }
