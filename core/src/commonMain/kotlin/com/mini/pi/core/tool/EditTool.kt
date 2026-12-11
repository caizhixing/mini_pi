package com.mini.pi.core.tool

import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.Workspace

/**
 * 精确字符串替换：oldText 必须在文件中唯一匹配。
 * 行为清单见 PRD FR-T-3；文件 mtime 变化时拒绝覆盖（Q7）。
 */
class EditTool(private val workspace: Workspace) : AgentTool {
    override val spec: ToolSpec = ToolSpec(
        name = "edit",
        label = "编辑文件",
        description = "把文件中的 oldText 精确替换为 newText。oldText 必须在文件中唯一出现，否则报错。",
        parametersJson = """
            {
              "type": "object",
              "properties": {
                "path": { "type": "string", "description": "相对工作区根目录的文件路径" },
                "oldText": { "type": "string", "description": "要被替换的原文，必须唯一匹配" },
                "newText": { "type": "string", "description": "替换后的文本" }
              },
              "required": ["path", "oldText", "newText"]
            }
        """.trimIndent(),
    )

    override suspend fun execute(call: ToolCall): ToolResult {
        // STUB: 由 tools 任务实现。
        return ToolResult(call.id, call.name, "edit 工具尚未实现", isError = true)
    }
}
