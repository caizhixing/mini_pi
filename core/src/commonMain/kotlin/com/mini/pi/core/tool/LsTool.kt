package com.mini.pi.core.tool

import com.mini.pi.core.FileEntry
import com.mini.pi.core.PathCheck
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.Workspace

/**
 * 列目录，每项含类型（目录/文件）、路径、字节大小与 mtime。
 * 行为清单见 PRD FR-T-6。
 */
class LsTool(private val workspace: Workspace) : AgentTool {
    override val spec: ToolSpec = ToolSpec(
        name = "ls",
        label = "列目录",
        description = "列出工作区内目录的内容，返回每项的名称、类型与字节大小。",
        parametersJson = """
            {
              "type": "object",
              "properties": {
                "path": { "type": "string", "description": "相对工作区根目录的目录路径，默认 ." }
              }
            }
        """.trimIndent(),
    )

    override suspend fun execute(call: ToolCall): ToolResult = guardedToolCall(call) {
        val args = toolArgs(call)
            ?: return@guardedToolCall toolResult(call, "工具参数不是合法 JSON 对象", isError = true)
        val path = args.stringArg("path") ?: DEFAULT_PATH
        when (val check = workspace.resolvePath(path)) {
            is PathCheck.Denied -> deniedPath(call, check)
            is PathCheck.Allowed -> listEntries(call, path)
        }
    }

    private suspend fun listEntries(call: ToolCall, path: String): ToolResult {
        val entries = workspace.list(path)
        if (entries.isEmpty()) return toolResult(call, "目录为空：$path")
        return toolResult(call, entries.joinToString("\n") { formatEntry(it) })
    }

    private fun formatEntry(entry: FileEntry): String {
        val kind = if (entry.isDirectory) "目录" else "文件"
        return "$kind\t${entry.path}\t${entry.sizeBytes} 字节\tmtime=${entry.modifiedAt}"
    }

    private companion object {
        const val DEFAULT_PATH = "."
    }
}
