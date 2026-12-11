package com.mini.pi.core.tool

import com.mini.pi.core.PathCheck
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.Workspace

/**
 * 整文件写入。父目录不存在时创建。行为清单见 PRD FR-T-2。
 */
class WriteTool(private val workspace: Workspace) : AgentTool {
    override val spec: ToolSpec = ToolSpec(
        name = "write",
        label = "写入文件",
        description = "把 content 完整写入 path（覆盖已有内容）。父目录会自动创建。",
        parametersJson = """
            {
              "type": "object",
              "properties": {
                "path": { "type": "string", "description": "相对工作区根目录的文件路径" },
                "content": { "type": "string", "description": "要写入的完整文本内容" }
              },
              "required": ["path", "content"]
            }
        """.trimIndent(),
    )

    override suspend fun execute(call: ToolCall): ToolResult = guardedToolCall(call) {
        val args = toolArgs(call)
            ?: return@guardedToolCall toolResult(call, "工具参数不是合法 JSON 对象", isError = true)
        val path = args.stringArg("path")
            ?: return@guardedToolCall toolResult(call, "缺少必填参数 path", isError = true)
        val content = args.stringArg("content")
            ?: return@guardedToolCall toolResult(call, "缺少必填参数 content", isError = true)
        when (val check = workspace.resolvePath(path)) {
            is PathCheck.Denied -> deniedPath(call, check)
            is PathCheck.Allowed -> {
                workspace.writeText(path, content)
                toolResult(call, "已写入 $path：${content.encodeToByteArray().size} 字节")
            }
        }
    }
}
