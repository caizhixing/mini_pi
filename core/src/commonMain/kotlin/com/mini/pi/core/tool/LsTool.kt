package com.mini.pi.core.tool

import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.Workspace

/**
 * 列目录，含文件大小与类型标记（目录以 / 结尾）。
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

    override suspend fun execute(call: ToolCall): ToolResult {
        // STUB: 由 tools 任务实现。
        return ToolResult(call.id, call.name, "ls 工具尚未实现", isError = true)
    }
}
