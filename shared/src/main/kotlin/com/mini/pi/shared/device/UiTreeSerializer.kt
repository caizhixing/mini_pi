package com.mini.pi.shared.device

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 把 [UiTree] 序列化成 `ui_observe` 的 JSON 结果（contract §4 V3-07）：
 * 顶层固定 `app`/`screen`/`nodes`/`truncated`；节点上限 [MAX_NODES]，文本上限 [MAX_TEXT]；
 * `password=true` 的文本永远只输出 [MASKED_TEXT]（FR-A A2 / NFR-5）。
 *
 * 不用 kotlinx-serialization：`:shared` 只拿到 `:core` 的 api 依赖，序列化库是 `:core` 的
 * `implementation`，这里手写固定 schema，也避免模型看到反射生成的额外字段。
 *
 * [Mutex] 覆盖整个序列化：AgentLoop 会并发 `async` 多个工具调用，而 ref 注册表与
 * 节点计数是共享状态；不加锁会出现同一代内 ref 交错或 `truncated` 计数错乱。
 * [replace] 把「失效旧树 + 生成新 ref + 截断」放在同一把锁内；只调 [serialize] 会让
 * `invalidate()` 与序列化分开，两个并发观察可交错出同代 ref 覆盖。
 */
class UiTreeSerializer(private val refs: UiRefRegistry = UiRefRegistry()) {
    private val mutex = Mutex()

    suspend fun serialize(tree: UiTree): String = mutex.withLock { encode(tree) }

    suspend fun replace(tree: UiTree): String = mutex.withLock {
        refs.invalidate()
        encode(tree)
    }

    suspend fun invalidate() {
        mutex.withLock { refs.invalidate() }
    }

    private suspend fun encode(tree: UiTree): String {
        val output = StringBuilder(INITIAL_CAPACITY)
        val state = SerializationState(output)
        output.append("{\"app\":")
        appendNullableString(output, tree.app)
        output.append(",\"screen\":")
        appendNullableString(output, tree.screen)
        output.append(",\"nodes\":[")
        tree.nodes.forEachIndexed { index, node -> state.appendNode(node, index.toString()) }
        output.append("],\"truncated\":").append(state.truncated).append('}')
        return output.toString()
    }

    private inner class SerializationState(private val output: StringBuilder) {
        var truncated: Boolean = false
        private var written: Int = 0
        private var needsComma: Boolean = false

        suspend fun appendNode(node: UiNode, path: String) {
            if (written >= MAX_NODES) {
                truncated = true
                return
            }
            written += 1
            if (needsComma) output.append(',')
            needsComma = true
            val ref = refs.refFor(path)
            refs.register(ref, node)
            output.append("{\"ref\":")
            appendString(output, ref)
            output.append(",\"role\":")
            appendNullableString(output, node.role)
            output.append(",\"text\":")
            appendNullableString(output, maskedText(node))
            output.append(",\"desc\":")
            appendNullableString(output, maskedDesc(node))
            output.append(",\"id\":")
            appendNullableString(output, node.viewId)
            output.append(",\"clickable\":").append(node.clickable)
            output.append(",\"editable\":").append(node.editable)
            output.append(",\"scrollable\":").append(node.scrollable)
            output.append(",\"checked\":").append(node.checked)
            output.append(",\"enabled\":").append(node.enabled)
            output.append(",\"focused\":").append(node.focused)
            output.append(",\"password\":").append(node.password)
            output.append(",\"children\":[")
            node.children.forEachIndexed { index, child -> appendNode(child, "$path.$index") }
            output.append("]}")
        }
    }

    private fun maskedText(node: UiNode): String? =
        if (node.password) MASKED_TEXT else truncate(node.text)

    private fun maskedDesc(node: UiNode): String? = when {
        !node.password -> truncate(node.desc)
        node.desc == null -> null
        else -> MASKED_TEXT
    }

    private fun truncate(value: String?): String? {
        if (value == null || value.length <= MAX_TEXT) return value
        var codePoints = 0
        var end = 0
        while (end < value.length && codePoints < MAX_TEXT) {
            end += Character.charCount(Character.codePointAt(value, end))
            codePoints += 1
        }
        return value.substring(0, end)
    }

    companion object {
        const val MAX_NODES: Int = 120
        const val MAX_TEXT: Int = 80
        const val MASKED_TEXT: String = "••••"

        private const val INITIAL_CAPACITY = 1024
    }
}

private fun appendNullableString(output: StringBuilder, value: String?) {
    if (value == null) {
        output.append("null")
    } else {
        appendString(output, value)
    }
}

private fun appendString(output: StringBuilder, value: String) {
    output.append('"')
    value.forEach { character ->
        when (character) {
            '"' -> output.append("\\\"")
            '\\' -> output.append("\\\\")
            '\n' -> output.append("\\n")
            '\r' -> output.append("\\r")
            '\t' -> output.append("\\t")
            '\b' -> output.append("\\b")
            '\u000C' -> output.append("\\f")
            else -> {
                if (character < ' ') {
                    output.append("\\u").append(character.code.toString(16).padStart(4, '0'))
                } else {
                    output.append(character)
                }
            }
        }
    }
    output.append('"')
}
