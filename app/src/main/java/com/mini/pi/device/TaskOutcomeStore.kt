package com.mini.pi.device

import java.io.File
import java.io.IOException

enum class TaskOutcomeKind { SUCCESS, FAILURE, CANCELLED, TIMEOUT }

data class TaskOutcome(
    val kind: TaskOutcomeKind,
    val summary: String,
    val finishedAtMillis: Long,
)

/**
 * FR-N5 / DECISIONS D37：只保留最近一次任务结果供 App 展示。本 store 没有 resume API，
 * 启动路径读到的历史不得触发 `startService` 或自动续跑——进程被杀后任务一律视为中断。
 */
class TaskOutcomeStore(private val file: File) {
    fun load(): TaskOutcome? {
        if (!file.isFile) return null
        return try {
            file.readLines().firstOrNull()?.let(::parse)
        } catch (_: IOException) {
            null
        }
    }

    fun save(outcome: TaskOutcome) {
        try {
            file.parentFile?.mkdirs()
            file.writeText(recordOf(outcome))
        } catch (_: IOException) {
            return
        }
    }

    private fun recordOf(outcome: TaskOutcome): String = buildString {
        append(outcome.kind.name)
        append(FIELD_SEPARATOR)
        append(outcome.finishedAtMillis)
        append(FIELD_SEPARATOR)
        append(escape(outcome.summary))
    }

    private fun parse(line: String): TaskOutcome? {
        val fields = line.split(FIELD_SEPARATOR, limit = FIELD_COUNT)
        if (fields.size != FIELD_COUNT) return null
        val kind = TaskOutcomeKind.entries.firstOrNull { it.name == fields[0] } ?: return null
        val finishedAtMillis = fields[1].toLongOrNull() ?: return null
        return TaskOutcome(kind, unescape(fields[2]), finishedAtMillis)
    }

    private fun escape(value: String): String = value
        .replace("\\", "\\\\")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\t", "\\t")

    private fun unescape(value: String): String {
        val builder = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val char = value[index]
            if (char == '\\' && index + 1 < value.length) {
                when (value[index + 1]) {
                    'n' -> builder.append('\n')
                    'r' -> builder.append('\r')
                    't' -> builder.append('\t')
                    '\\' -> builder.append('\\')
                    else -> builder.append(value[index + 1])
                }
                index += 2
            } else {
                builder.append(char)
                index += 1
            }
        }
        return builder.toString()
    }

    private companion object {
        const val FIELD_SEPARATOR = '\t'
        const val FIELD_COUNT = 3
    }
}
