package com.mini.pi.domain.impl

import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.tool.AgentTool

/**
 * 写文件类工具的确认装饰器。core 的 AgentLoop 默认放行 beforeToolCall，
 * 因此 app 层在工具入口处补确认：write/edit 先过 broker，拿到 Allow 才真正执行。
 */
internal class ConfirmingTool(
    private val delegate: AgentTool,
    private val broker: ConfirmationBroker,
) : AgentTool {
    override val spec: ToolSpec get() = delegate.spec

    override suspend fun execute(call: ToolCall): ToolResult {
        val request = ConfirmationRequest(
            id = "",
            command = summarize(call.argumentsJson),
            reason = "写入工具需要确认",
        )
        return when (val decision = broker.awaitDecision(spec.name, request)) {
            BrokerDecision.Allowed -> delegate.execute(call)
            is BrokerDecision.Denied -> ToolResult(call.id, call.name, decision.reason, isError = true)
        }
    }

    private fun summarize(argumentsJson: String): String =
        ARGUMENT_PATTERN.find(argumentsJson)?.groupValues?.get(2) ?: argumentsJson

    companion object {
        private val ARGUMENT_PATTERN = Regex("\"(path|command|file_path)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
    }
}
