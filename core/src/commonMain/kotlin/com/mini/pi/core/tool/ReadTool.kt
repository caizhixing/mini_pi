package com.mini.pi.core.tool

import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.Workspace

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

    override suspend fun execute(call: ToolCall): ToolResult {
        // STUB: 由 tools 任务实现。
        return ToolResult(call.id, call.name, "read 工具尚未实现", isError = true)
    }
}
