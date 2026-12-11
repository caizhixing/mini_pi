package com.mini.pi.core.tool

import com.mini.pi.core.ConfirmationGate
import com.mini.pi.core.Shell
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec

/**
 * 执行 shell 命令。返回 stdout + stderr + 退出码；输出超过 50KB 截断。
 * 默认超时 120s，超时杀进程组。写操作前走 y/n 确认（PRD FR-T-4/5/9）。
 *
 * 只读命令判定采用白名单：命中白名单直接执行，其余一律确认。
 */
class BashTool(
    private val shell: Shell,
    private val confirmation: ConfirmationGate,
) : AgentTool {
    override val spec: ToolSpec = ToolSpec(
        name = "bash",
        label = "执行命令",
        description = "在工作区根目录执行 shell 命令，返回 stdout、stderr 与退出码。" +
            "非零退出码会作为结果返回，不代表工具失败。",
        parametersJson = """
            {
              "type": "object",
              "properties": {
                "command": { "type": "string", "description": "要执行的完整命令" },
                "timeoutMs": { "type": "integer", "minimum": 1000, "maximum": 600000, "description": "超时毫秒数，默认 120000" }
              },
              "required": ["command"]
            }
        """.trimIndent(),
    )

    override suspend fun execute(call: ToolCall): ToolResult {
        // STUB: 由 tools 任务实现。
        return ToolResult(call.id, call.name, "bash 工具尚未实现", isError = true)
    }
}
