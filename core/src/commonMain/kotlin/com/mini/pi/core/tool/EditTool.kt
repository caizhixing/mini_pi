package com.mini.pi.core.tool

import com.mini.pi.core.EditOutcome
import com.mini.pi.core.PathCheck
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.Workspace

/**
 * 精确字符串替换：oldText 必须在文件中唯一匹配。
 * 行为清单见 PRD FR-T-3；文件 mtime 变化时拒绝覆盖（Q7 / DECISIONS D7）。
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
                "newText": { "type": "string", "description": "替换后的文本" },
                "expectedModifiedAt": { "type": "number", "description": "可选。上次看到的文件 mtime 毫秒时间戳；与磁盘不一致时拒绝写入" }
              },
              "required": ["path", "oldText", "newText"]
            }
        """.trimIndent(),
    )

    override suspend fun execute(call: ToolCall): ToolResult = guardedToolCall(call) {
        val args = toolArgs(call)
            ?: return@guardedToolCall toolResult(call, "工具参数不是合法 JSON 对象", isError = true)
        val path = args.stringArg("path")
            ?: return@guardedToolCall toolResult(call, "缺少必填参数 path", isError = true)
        val oldText = args.stringArg("oldText")
            ?: return@guardedToolCall toolResult(call, "缺少必填参数 oldText", isError = true)
        val newText = args.stringArg("newText")
            ?: return@guardedToolCall toolResult(call, "缺少必填参数 newText", isError = true)
        val expectedModifiedAt = if (args.containsKey("expectedModifiedAt")) {
            args.longArg("expectedModifiedAt")
                ?: return@guardedToolCall toolResult(call, "expectedModifiedAt 必须是整数毫秒时间戳", isError = true)
        } else {
            null
        }
        when (val check = workspace.resolvePath(path)) {
            is PathCheck.Denied -> deniedPath(call, check)
            is PathCheck.Allowed -> applyEdit(call, path, oldText, newText, expectedModifiedAt)
        }
    }

    private suspend fun applyEdit(
        call: ToolCall,
        path: String,
        oldText: String,
        newText: String,
        expectedModifiedAt: Long?,
    ): ToolResult = when (val outcome = workspace.editText(path, oldText, newText, expectedModifiedAt)) {
        is EditOutcome.Applied -> toolResult(call, "已编辑 $path：替换 ${outcome.replacements} 处")
        is EditOutcome.NotFound -> toolResult(call, "未找到：${outcome.message}（匹配数 0）", isError = true)
        is EditOutcome.NotUnique -> toolResult(
            call,
            "多处匹配：${outcome.message}（匹配数 ${outcome.matches}）",
            isError = true,
        )
        is EditOutcome.Conflict -> toolResult(call, "编辑冲突：${outcome.message}", isError = true)
    }
}
