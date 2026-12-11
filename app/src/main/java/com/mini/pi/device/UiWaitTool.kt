package com.mini.pi.device

import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityNeed
import com.mini.pi.shared.device.CapabilityView
import com.mini.pi.shared.device.DeviceToolErrorCode
import com.mini.pi.shared.device.DeviceToolFailure
import com.mini.pi.shared.device.DeviceToolResults
import com.mini.pi.shared.device.UiNode
import com.mini.pi.shared.device.UiTree
import com.mini.pi.shared.device.UiTreeSerializer
import com.mini.pi.shared.device.needFor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * `ui_wait`（contract §4 V3-07 / FR-A A5）：轮询当前树直到条件满足，满足后返回与
 * `ui_observe` 同 schema 的树；超时返回 `TIMEOUT`，不无限挂起。
 *
 * 参数集契约只写了「按文本/包名/树稳定等待」，未冻结字段名。这里选最小集
 * `textContains`（节点 text/desc 包含，忽略 ASCII 大小写）、`packageIs`（前台包名相等）、
 * `timeoutMs`（默认 5000，1..30000）；树稳定等待等 V3-08 的 `ui_act` 落地后再评估。
 * 每轮读树、匹配与序列化都在 [treeDispatcher] 上执行，`delay` 不阻塞线程（NFR-2）。
 */
class UiWaitTool(
    private val reader: UiTreeReader,
    private val capabilities: CapabilityView,
    private val serializer: UiTreeSerializer,
    override val spec: ToolSpec = UiToolSpecs.wait,
    private val pollIntervalMs: Long = DEFAULT_POLL_INTERVAL_MS,
    private val treeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : AgentTool {
    override suspend fun execute(call: ToolCall): ToolResult =
        when (val parsed = parseWaitArguments(call.argumentsJson)) {
            is WaitParseResult.Failure -> invalidArgument(call, parsed.message)
            is WaitParseResult.Success -> waitFor(call, parsed)
        }

    private suspend fun waitFor(call: ToolCall, args: WaitParseResult.Success): ToolResult {
        val need = capabilities.needFor(Capability.ACCESSIBILITY_OBSERVE)
            ?: CapabilityNeed.Missing(Capability.ACCESSIBILITY_OBSERVE)
        if (need != CapabilityNeed.None) {
            return DeviceToolResults.needsPermission(
                call = call,
                capability = Capability.ACCESSIBILITY_OBSERVE,
                detail = "需要无障碍服务轮询当前界面（D39：只读无障碍树，不截图/OCR）",
                ineffective = need is CapabilityNeed.Ineffective,
            )
        }
        val condition = WaitCondition(args.textContains, args.packageIs)
        return try {
            withTimeout(args.timeoutMs) { awaitTree(call, condition) }
        } catch (timeout: TimeoutCancellationException) {
            timeoutResult(call, args.timeoutMs, timeout)
        }
    }

    private suspend fun awaitTree(call: ToolCall, condition: WaitCondition): ToolResult {
        while (true) {
            val payload = withContext(treeDispatcher) {
                val tree = reader.readTree()
                if (tree != null && condition.matches(tree)) {
                    serializer.invalidate()
                    serializer.serialize(tree)
                } else {
                    null
                }
            }
            if (payload != null) return DeviceToolResults.success(call, payload)
            delay(pollIntervalMs)
        }
    }

    private fun timeoutResult(
        call: ToolCall,
        timeoutMs: Long,
        error: TimeoutCancellationException,
    ): ToolResult = DeviceToolResults.failure(
        call,
        DeviceToolFailure(
            DeviceToolErrorCode.TIMEOUT,
            "ui_wait 超时：已等待 ${timeoutMs}ms，条件仍未满足（${error.message}）。" +
                "可重新 ui_observe 查看当前界面，或调整条件/超时后重试。",
        ),
    )

    private fun invalidArgument(call: ToolCall, message: String): ToolResult =
        DeviceToolResults.failure(
            call,
            DeviceToolFailure(DeviceToolErrorCode.INVALID_ARGUMENT, "参数校验失败：$message"),
        )

    private companion object {
        const val DEFAULT_POLL_INTERVAL_MS = 250L
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val MAX_TIMEOUT_MS = 30000L
        const val MIN_TIMEOUT_MS = 1L
        const val MAX_TEXT_LENGTH = 200
        const val MAX_PACKAGE_LENGTH = 256
    }
}

private sealed interface WaitParseResult {
    data class Success(
        val textContains: String?,
        val packageIs: String?,
        val timeoutMs: Long,
    ) : WaitParseResult

    data class Failure(val message: String) : WaitParseResult
}

private sealed interface MemberRead {
    data object Accepted : MemberRead

    data class Rejected(val message: String) : MemberRead
}

private class WaitArgumentParser(private val source: String) {
    private var index: Int = 0
    private var textContains: String? = null
    private var packageIs: String? = null
    private var timeoutMs: Long? = null

    fun parse(): WaitParseResult {
        skipWhitespace()
        if (!consume('{')) return WaitParseResult.Failure("参数必须是 JSON 对象")
        skipWhitespace()
        if (consume('}')) return validate()
        while (true) {
            skipWhitespace()
            val key = readString() ?: return WaitParseResult.Failure("参数名必须是字符串")
            skipWhitespace()
            if (!consume(':')) return WaitParseResult.Failure("参数 $key 缺少冒号")
            skipWhitespace()
            val member = readMember(key)
            if (member is MemberRead.Rejected) return WaitParseResult.Failure(member.message)
            skipWhitespace()
            if (consume('}')) return validate()
            if (!consume(',')) return WaitParseResult.Failure("缺少逗号或右花括号")
        }
    }

    private fun readMember(key: String): MemberRead = when (key) {
        TEXT_KEY -> readStringMember(TEXT_KEY)
        PACKAGE_KEY -> readStringMember(PACKAGE_KEY)
        TIMEOUT_KEY -> readTimeoutMember()
        else -> MemberRead.Rejected("未知参数：$key")
    }

    private fun readStringMember(key: String): MemberRead {
        val value = readString() ?: return MemberRead.Rejected("$key 必须是字符串")
        if (key == TEXT_KEY) {
            if (textContains != null) return MemberRead.Rejected("$key 重复")
            textContains = value
        } else {
            if (packageIs != null) return MemberRead.Rejected("$key 重复")
            packageIs = value
        }
        return MemberRead.Accepted
    }

    private fun readTimeoutMember(): MemberRead {
        val value = readLong() ?: return MemberRead.Rejected("timeoutMs 必须是整数")
        if (timeoutMs != null) return MemberRead.Rejected("timeoutMs 重复")
        timeoutMs = value
        return MemberRead.Accepted
    }

    private fun validate(): WaitParseResult {
        val text = textContains
        val packageName = packageIs
        if (text == null && packageName == null) {
            return WaitParseResult.Failure("至少提供 textContains 或 packageIs")
        }
        if (text != null && text.isBlank()) return WaitParseResult.Failure("textContains 不能为空白")
        if (text != null && text.length > MAX_TEXT_LENGTH) {
            return WaitParseResult.Failure("textContains 最长 $MAX_TEXT_LENGTH 字符")
        }
        if (packageName != null && packageName.isBlank()) {
            return WaitParseResult.Failure("packageIs 不能为空白")
        }
        if (packageName != null && packageName.length > MAX_PACKAGE_LENGTH) {
            return WaitParseResult.Failure("packageIs 最长 $MAX_PACKAGE_LENGTH 字符")
        }
        val timeout = timeoutMs ?: DEFAULT_TIMEOUT_MS
        if (timeout < MIN_TIMEOUT_MS || timeout > MAX_TIMEOUT_MS) {
            return WaitParseResult.Failure("timeoutMs 必须在 $MIN_TIMEOUT_MS..$MAX_TIMEOUT_MS")
        }
        return WaitParseResult.Success(text, packageName, timeout)
    }

    private fun readString(): String? {
        if (!consume('"')) return null
        val value = StringBuilder()
        while (index < source.length) {
            val character = source[index]
            index += 1
            when (character) {
                '"' -> return value.toString()
                '\\' -> {
                    if (index >= source.length) return null
                    when (val escaped = source[index]) {
                        '"', '\\', '/' -> value.append(escaped)
                        'n' -> value.append('\n')
                        'r' -> value.append('\r')
                        't' -> value.append('\t')
                        'b' -> value.append('\b')
                        'f' -> value.append('\u000C')
                        'u' -> {
                            if (index + 5 > source.length) return null
                            val code = source.substring(index + 1, index + 5).toIntOrNull(16) ?: return null
                            value.append(code.toChar())
                            index += 4
                        }
                        else -> return null
                    }
                    index += 1
                }
                else -> value.append(character)
            }
        }
        return null
    }

    private fun readLong(): Long? {
        val start = index
        if (index < source.length && source[index] == '-') index += 1
        val digitsStart = index
        while (index < source.length && source[index].isDigit()) index += 1
        if (index == digitsStart) return null
        return source.substring(start, index).toLongOrNull()
    }

    private fun skipWhitespace() {
        while (index < source.length && source[index].isWhitespace()) index += 1
    }

    private fun consume(expected: Char): Boolean {
        if (index < source.length && source[index] == expected) {
            index += 1
            return true
        }
        return false
    }

    private companion object {
        const val TEXT_KEY = "textContains"
        const val PACKAGE_KEY = "packageIs"
        const val TIMEOUT_KEY = "timeoutMs"
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val MAX_TIMEOUT_MS = 30000L
        const val MIN_TIMEOUT_MS = 1L
        const val MAX_TEXT_LENGTH = 200
        const val MAX_PACKAGE_LENGTH = 256
    }
}

private class WaitCondition(
    private val textContains: String?,
    private val packageIs: String?,
) {
    fun matches(tree: UiTree): Boolean {
        if (packageIs != null && tree.app != packageIs) return false
        val text = textContains ?: return true
        return tree.nodes.any { node -> contains(node, text) }
    }

    /**
     * password 节点自身 text/desc 不参与匹配，但仍递归 children：否则反复调用 ui_wait 会变成
     * 密码子串 oracle（NFR-5 / FR-A A2 要求密码文本永不参与输出）。
     */
    private fun contains(node: UiNode, text: String): Boolean {
        val ownTextMatches = if (node.password) {
            false
        } else {
            node.text?.contains(text, ignoreCase = true) == true ||
                node.desc?.contains(text, ignoreCase = true) == true
        }
        return ownTextMatches || node.children.any { child -> contains(child, text) }
    }
}

private fun parseWaitArguments(json: String): WaitParseResult = WaitArgumentParser(json).parse()
