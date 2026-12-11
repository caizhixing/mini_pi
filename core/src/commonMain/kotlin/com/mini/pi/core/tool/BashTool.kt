package com.mini.pi.core.tool

import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationGate
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.Shell
import com.mini.pi.core.ShellResult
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

    override suspend fun execute(call: ToolCall): ToolResult = guardedToolCall(call) {
        val args = toolArgs(call)
            ?: return@guardedToolCall toolResult(call, "工具参数不是合法 JSON 对象", isError = true)
        val command = args.stringArg("command")
            ?: return@guardedToolCall toolResult(call, "缺少必填参数 command", isError = true)
        if (command.isBlank()) return@guardedToolCall toolResult(call, "command 不能为空", isError = true)
        val timeoutMs = (args.longArg("timeoutMs") ?: DEFAULT_TIMEOUT_MS).coerceIn(MIN_TIMEOUT_MS, MAX_TIMEOUT_MS)
        if (!isReadOnly(command)) {
            val request = ConfirmationRequest(
                id = call.id,
                command = command,
                reason = "执行可能修改工作区的命令",
            )
            if (confirmation.confirm(request) == ConfirmationDecision.DENY) {
                return@guardedToolCall toolResult(call, "用户拒绝执行：$command", isError = true)
            }
        }
        val result = shell.run(command, WORKING_DIRECTORY, timeoutMs)
        toolResult(call, formatOutput(result), isError = result.timedOut)
    }

    private fun formatOutput(result: ShellResult): String {
        val body = buildString {
            append("退出码：").append(result.exitCode)
            if (result.timedOut) append("（超时，进程已终止）")
            append('\n')
            append("stdout:\n").append(result.stdout)
            if (!result.stdout.endsWith("\n")) append('\n')
            append("stderr:\n").append(result.stderr)
        }
        val limited = truncateToBytes(body, MAX_OUTPUT_BYTES)
        val truncated = limited.length < body.length || result.truncated
        return if (truncated) "$limited\n[输出超过 50KB，已截断]" else limited
    }

    private fun truncateToBytes(text: String, maxBytes: Int): String {
        val bytes = text.encodeToByteArray()
        if (bytes.size <= maxBytes) return text
        var end = maxBytes
        while (end > 0 && (bytes[end].toInt() and CONTINUATION_MASK) == CONTINUATION_PREFIX) end--
        return bytes.copyOfRange(0, end).decodeToString()
    }

    private fun isReadOnly(command: String): Boolean {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return false
        if (WRITE_MARKERS.any { trimmed.contains(it) }) return false
        val executable = trimmed.split(' ', '\t').first()
            .substringAfterLast('/')
            .substringAfterLast('\\')
        return executable in READ_ONLY_COMMANDS
    }

    private companion object {
        const val DEFAULT_TIMEOUT_MS = 120_000L
        const val MIN_TIMEOUT_MS = 1_000L
        const val MAX_TIMEOUT_MS = 600_000L
        const val MAX_OUTPUT_BYTES = 50 * 1024

        /**
         * BashTool 构造签名冻结，拿不到 workspace；空 cwd 在 Windows 上会触发
         * CreateProcess error=123，因此传 "." 交给 Shell 实现解析工作目录。
         */
        const val WORKING_DIRECTORY = "."

        /** 只收确定性只读命令；含重定向 / 管道 / 分隔符的一律走确认，宁可多确认不放过写操作。 */
        val READ_ONLY_COMMANDS = setOf(
            "ls", "dir", "cat", "type", "pwd", "echo", "head", "tail", "wc", "grep",
            "which", "where", "whoami", "uname", "stat", "file", "tree", "du", "df",
            "diff", "cmp", "printf", "basename", "dirname", "realpath",
            "readlink", "id", "hostname", "nproc", "true", "false",
        )
        val WRITE_MARKERS = listOf(">", "|", ";", "&", "`", "\$(", "\n", "\r")

        const val CONTINUATION_MASK = 0xC0
        const val CONTINUATION_PREFIX = 0x80
    }
}
