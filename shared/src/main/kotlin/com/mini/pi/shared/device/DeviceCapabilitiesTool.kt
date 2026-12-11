package com.mini.pi.shared.device

import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationGate
import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.tool.AgentTool

/**
 * 设备工具的结构化失败。错误码与 PRD §5 / FR-B / FR-P 的工具清单同名，模型可以按码分支。
 * 缺能力的码固定为 `NEEDS_PERMISSION`，需要的能力名写在 `capability=...`。
 */
enum class DeviceToolErrorCode(val code: String) {
    NEEDS_PERMISSION("NEEDS_PERMISSION"),
    INVALID_ARGUMENT("INVALID_ARGUMENT"),
    NO_HANDLER("NO_HANDLER"),
    NOT_FOUND("NOT_FOUND"),
    UNSUPPORTED("UNSUPPORTED"),
    NO_ACCESSIBLE_NODES("NO_ACCESSIBLE_NODES"),
    TIMEOUT("TIMEOUT"),
}

data class DeviceToolFailure(
    val code: DeviceToolErrorCode,
    val message: String,
    val need: CapabilityNeed = CapabilityNeed.None,
) {
    val capability: Capability? get() = need.capability

    val isRetryable: Boolean
        get() = when (code) {
            DeviceToolErrorCode.INVALID_ARGUMENT, DeviceToolErrorCode.NOT_FOUND,
            DeviceToolErrorCode.NO_ACCESSIBLE_NODES, DeviceToolErrorCode.TIMEOUT -> true
            DeviceToolErrorCode.NEEDS_PERMISSION, DeviceToolErrorCode.NO_HANDLER,
            DeviceToolErrorCode.UNSUPPORTED -> false
        }

    /**
     * 不可重试的失败也显式写 `retryable=false`：确认被拒绝后模型不得自动重试同一动作（FR-S S6），
     * 让模型看到明确的 false 比让它自己猜更可靠。
     */
    fun describe(): String = buildString {
        append("error=").append(code.code)
        capability?.let {
            append(" capability=").append(it.name)
            when (need) {
                is CapabilityNeed.Missing -> append(" status=MISSING")
                is CapabilityNeed.Ineffective -> append(" status=GRANTED_BUT_INEFFECTIVE")
                CapabilityNeed.None -> Unit
            }
        }
        append(" retryable=").append(isRetryable)
        append(System.lineSeparator())
        append(message)
    }
}

object DeviceToolResults {
    fun failure(call: ToolCall, failure: DeviceToolFailure): ToolResult = ToolResult(
        toolCallId = call.id,
        toolName = call.name,
        content = failure.describe(),
        isError = true,
    )

    fun success(call: ToolCall, content: String, terminate: Boolean = false): ToolResult = ToolResult(
        toolCallId = call.id,
        toolName = call.name,
        content = content,
        terminate = terminate,
    )

    fun needsPermission(
        call: ToolCall,
        capability: Capability,
        detail: String,
        ineffective: Boolean = false,
    ): ToolResult {
        val need = if (ineffective) CapabilityNeed.Ineffective(capability) else CapabilityNeed.Missing(capability)
        val hint = if (ineffective) "能力已授权但当前不可用" else "缺少能力"
        return failure(call, DeviceToolFailure(DeviceToolErrorCode.NEEDS_PERMISSION, hint + "：" + detail, need))
    }
}

object DeviceToolSpecs {
    /** 无参数：schema 里 additionalProperties=false，模型传多余字段会被参数校验拒掉而不是静默忽略。 */
    val deviceCapabilities: ToolSpec = ToolSpec(
        name = DeviceToolName.DEVICE_CAPABILITIES.toolName,
        label = "设备能力",
        description = "列出设备 Agent 各项能力当前是否可用（granted/effective）。只读，无副作用。",
        parametersJson = """{"type":"object","properties":{},"additionalProperties":false}""",
    )
}

private const val EMPTY_ARGUMENTS = "{}"
private const val MAX_SUMMARY = 80

internal class DeviceCapabilitiesTool(
    private val needs: CapabilityView,
    override val spec: ToolSpec = DeviceToolSpecs.deviceCapabilities,
    private val capabilities: List<Capability> = Capability.entries,
) : AgentTool {
    /**
     * 参数校验在 :shared 内自己写：core 的 `JsonSchemaValidator` 入参类型是 kotlinx-serialization 的
     * `JsonObject`，而 :core 只用 `implementation` 引入该库，:shared 拿不到这个类型（编译报
     * "Cannot access class 'JsonObject'"），改 :core 依赖范围属本单禁改范围。
     * 该工具没有业务参数：空对象合法，其余一律 INVALID_ARGUMENT（等价 additionalProperties=false）。
     */
    override suspend fun execute(call: ToolCall): ToolResult {
        if (!call.argumentsJson.trim().contentEquals(EMPTY_ARGUMENTS)) {
            return DeviceToolResults.failure(
                call,
                DeviceToolFailure(DeviceToolErrorCode.INVALID_ARGUMENT, "参数校验失败：argumentsJson 必须是空 JSON 对象"),
            )
        }
        return DeviceToolResults.success(call, capabilities.joinToString(System.lineSeparator(), transform = ::line))
    }

    private fun line(capability: Capability): String {
        val state = needs.stateOf(capability)
        val detail = state?.detail?.takeIf { it.isNotBlank() }?.let { " detail=" + it }
        return capability.name + "\tgranted=" + (state?.status ?: CapabilityStatus.MISSING).name +
            "\teffective=" + (state?.effective ?: false) + detail.orEmpty()
    }
}

/**
 * 能力门：能力不可用时返回结构化 `NEEDS_PERMISSION`，不调用内层工具、不抛异常（FR-G G2）。
 * 必须包在确认装饰器**外层**：能力缺口是廉价且无副作用的拒绝，不该先弹一次确认再告诉模型没授权。
 */
internal class CapabilityCheckedTool(
    private val delegate: AgentTool,
    private val needs: CapabilityView,
) : AgentTool {
    override val spec: ToolSpec get() = delegate.spec

    override suspend fun execute(call: ToolCall): ToolResult {
        val need = needs.needFor(Capability.WORKSPACE)
        if (need == CapabilityNeed.None) return delegate.execute(call)
        return DeviceToolResults.needsPermission(
            call = call,
            capability = Capability.WORKSPACE,
            detail = "read/write/ls 只能操作 App 私有 workspace（D41）",
            ineffective = need is CapabilityNeed.Ineffective,
        )
    }
}

/**
 * 确认装饰器：先确认再执行；broker 的 DENY → `retryable=false` 的失败结果。
 * 不拦 ALWAYS：broker 已把 ALWAYS 记成许可，这里再拦会破坏「同一动作不再重复确认」。
 */
internal class ConfirmedTool(
    private val delegate: AgentTool,
    private val gate: ConfirmationGate,
) : AgentTool {
    override val spec: ToolSpec get() = delegate.spec

    override suspend fun execute(call: ToolCall): ToolResult {
        val request = ConfirmationRequest(
            id = "",
            command = summarize(call.argumentsJson),
            reason = delegate.spec.name + " 需要用户确认（D38）",
        )
        if (gate.confirm(request) == ConfirmationDecision.DENY) {
            return DeviceToolResults.failure(
                call,
                DeviceToolFailure(
                    DeviceToolErrorCode.UNSUPPORTED,
                    "动作未执行：用户未确认。请向用户说明，不要自动重试同一动作。",
                ),
            )
        }
        return delegate.execute(call)
    }

    // 确认弹窗只展示 path：把整段 file content 塞进确认框既无用也泄露内容（对齐 v2 ConfirmingTool）。
    private fun summarize(argumentsJson: String): String =
        pathSummary(argumentsJson) ?: argumentsJson.take(MAX_SUMMARY)
}

/**
 * 从 `{"path":"..."}` 摘出 path 供确认弹窗展示；不用正则：:shared 的 MinSdk/平台无关，
 * 但正则字面量在 Windows 编辑 pipeline 里反复被转义改坏，这里按结构解析更稳且无正则依赖。
 */
private fun pathSummary(argumentsJson: String): String? {
    val key = "\"path\""
    val keyIndex = argumentsJson.indexOf(key)
    if (keyIndex < 0) return null
    val colonIndex = argumentsJson.indexOf(':', keyIndex + key.length)
    if (colonIndex < 0) return null
    var quoteIndex = colonIndex + 1
    while (quoteIndex < argumentsJson.length && argumentsJson[quoteIndex].isWhitespace()) quoteIndex++
    if (quoteIndex >= argumentsJson.length || argumentsJson[quoteIndex] != '"') return null
    val close = argumentsJson.indexOf('"', quoteIndex + 1)
    if (close < 0) return null
    return argumentsJson.substring(quoteIndex + 1, close)
}
