package com.mini.pi.ui.chat

internal sealed interface MessageSegment {
    data class Text(val text: String) : MessageSegment

    data class Code(val language: String?, val code: String) : MessageSegment
}

private const val FENCE = "```"

internal fun parseMessageSegments(content: String): List<MessageSegment> {
    if (content.isEmpty()) return emptyList()
    val lines = content.split('\n')
    val segments = mutableListOf<MessageSegment>()
    val textBuffer = StringBuilder()
    var codeLanguage: String? = null
    val codeBuffer = StringBuilder()
    fun flushText() {
        if (textBuffer.isNotEmpty()) {
            segments += MessageSegment.Text(textBuffer.toString().trimEnd('\n'))
            textBuffer.clear()
        }
    }
    for (line in lines) {
        val trimmed = line.trimStart()
        if (codeLanguage == null && trimmed.startsWith(FENCE)) {
            flushText()
            codeLanguage = trimmed.removePrefix(FENCE).trim().ifEmpty { null }
            continue
        }
        if (codeLanguage != null) {
            if (trimmed.startsWith(FENCE)) {
                segments += MessageSegment.Code(codeLanguage, codeBuffer.toString().trimEnd('\n'))
                codeBuffer.clear()
                codeLanguage = null
            } else {
                if (codeBuffer.isNotEmpty()) codeBuffer.append('\n')
                codeBuffer.append(line)
            }
            continue
        }
        if (textBuffer.isNotEmpty()) textBuffer.append('\n')
        textBuffer.append(line)
    }
    if (codeLanguage != null) {
        segments += MessageSegment.Code(codeLanguage, codeBuffer.toString().trimEnd('\n'))
    }
    flushText()
    return segments
}
