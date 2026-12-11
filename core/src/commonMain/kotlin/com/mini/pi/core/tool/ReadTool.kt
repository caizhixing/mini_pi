package com.mini.pi.core.tool

import com.mini.pi.core.PathCheck
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.Workspace
import kotlinx.serialization.json.JsonObject

/**
 * 读取文件。默认最多 2000 行，超过则截断并提示剩余行数；
 * 支持 offset（1 开始）/ limit。
 * 行为清单见 PRD FR-T-1。
 */
class ReadTool(private val workspace: Workspace) : AgentTool {
    override val spec: ToolSpec = ToolSpec(
        name = "read",
        label = "读取文件",
        description = "读取工作区内的文本文件。path 为相对路径；可用 offset/limit 读取片段。",
        parametersJson = """
            {
              "type": "object",
              "properties": {
                "path": { "type": "string", "description": "相对工作区根目录的文件路径" },
                "offset": { "type": "integer", "minimum": 1, "description": "起始行号，从 1 开始" },
                "limit": { "type": "integer", "minimum": 1, "maximum": 2000, "description": "最多读取行数" }
              },
              "required": ["path"]
            }
        """.trimIndent(),
    )

    override suspend fun execute(call: ToolCall): ToolResult = guardedToolCall(call) {
        val args = toolArgs(call)
            ?: return@guardedToolCall toolResult(call, "工具参数不是合法 JSON 对象", isError = true)
        val path = args.stringArg("path")
            ?: return@guardedToolCall toolResult(call, "缺少必填参数 path", isError = true)
        when (val check = workspace.resolvePath(path)) {
            is PathCheck.Denied -> deniedPath(call, check)
            is PathCheck.Allowed -> readLines(call, path, args)
        }
    }

    private suspend fun readLines(call: ToolCall, path: String, args: JsonObject): ToolResult {
        val lines = splitLines(workspace.readText(path))
        val offset = (args.intArg("offset") ?: 1).coerceAtLeast(1)
        val limit = (args.intArg("limit") ?: MAX_LINES).coerceIn(1, MAX_LINES)
        if (lines.isEmpty()) {
            return if (offset > 1) outOfRange(call, offset, 0) else toolResult(call, "")
        }
        if (offset > lines.size) return outOfRange(call, offset, lines.size)
        val start = offset - 1
        val endExclusive = minOf(start + limit, lines.size)
        val body = lines.subList(start, endExclusive).joinToString("\n")
        val remaining = lines.size - endExclusive
        if (remaining == 0) return toolResult(call, body)
        return toolResult(call, body + "\n\n[还有 $remaining 行未读取，可用 offset=${endExclusive + 1} 继续读取]")
    }

    private fun outOfRange(call: ToolCall, offset: Int, lineCount: Int): ToolResult =
        toolResult(
            call,
            "offset 越界：要求从第 $offset 行开始，但文件只有 $lineCount 行",
            isError = true,
        )

    private fun splitLines(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val lines = text.split('\n').map { it.removeSuffix("\r") }
        return if (lines.last().isEmpty()) lines.dropLast(1) else lines
    }

    private companion object {
        const val MAX_LINES = 2000
    }
}
