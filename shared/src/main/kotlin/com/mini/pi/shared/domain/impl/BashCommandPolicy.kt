package com.mini.pi.shared.domain.impl

import com.mini.pi.core.ToolCall

/**
 * 判断 bash 调用是否需要 app 层确认。
 *
 * core BashTool 自带同一份只读白名单（构造签名冻结，无法从 app 注入判定），而 E4 要求
 * 只读模式下写命令返回精确文案「只读模式已开启」而不是 core 的「用户拒绝执行」，因此这里
 * 提前做一次同一判定交给 ConfirmingTool；BashTool 本身拿到的是恒 ALLOW 的 gate。
 * 改 core 白名单时必须同步本文件；未知、转义或不合法的命令一律按写命令处理，宁可多确认。
 */
internal object BashCommandPolicy {
    fun requiresConfirmation(call: ToolCall): Boolean {
        val command = commandOf(call) ?: return true
        return !isReadOnly(command)
    }

    private fun commandOf(call: ToolCall): String? {
        val raw = COMMAND_PATTERN.find(call.argumentsJson)?.groupValues?.get(1) ?: return null
        if (raw.isEmpty() || raw.contains('\\')) return null
        return raw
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

    /** 只取简单字符串参数；含 JSON 转义的命令视为未知，交回确认流程。 */
    private val COMMAND_PATTERN = Regex("\"command\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")

    /** 与 core BashTool 的白名单保持一致；含重定向 / 管道 / 分隔符的一律按写命令处理。 */
    private val READ_ONLY_COMMANDS = setOf(
        "ls", "dir", "cat", "type", "pwd", "echo", "head", "tail", "wc", "grep",
        "which", "where", "whoami", "uname", "stat", "file", "tree", "du", "df",
        "diff", "cmp", "printf", "basename", "dirname", "realpath",
        "readlink", "id", "hostname", "nproc", "true", "false",
    )
    private val WRITE_MARKERS = listOf(">", "|", ";", "&", "`", "\$(", "\n", "\r")
}
