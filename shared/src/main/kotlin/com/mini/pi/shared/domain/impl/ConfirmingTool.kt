package com.mini.pi.shared.domain.impl

import com.mini.pi.core.ConfirmationRequest
import com.mini.pi.core.ToolCall
import com.mini.pi.core.ToolResult
import com.mini.pi.core.ToolSpec
import com.mini.pi.core.tool.AgentTool

/**
 * 工具确认装饰器。core 的 Agent 内部固定构造 beforeToolCall 钩子（D12），app 无注入点，
 * 因此在工具入口处补确认：write/edit/bash 先过 broker，拿到 Allow 才真正执行。
 * bash 只对写命令确认，只读命令直接放行由 BashCommandPolicy 判定。
 */
internal class ConfirmingTool(
    private val delegate: AgentTool,
    private val broker: ConfirmationBroker,
    private val requiresConfirmation: (ToolCall) -> Boolean = { true },
) : AgentTool {
    override val spec: ToolSpec get() = delegate.spec

    override suspend fun execute(call: ToolCall): ToolResult {
        if (!requiresConfirmation(call)) return delegate.execute(call)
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
