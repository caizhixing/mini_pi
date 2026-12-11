package com.mini.pi.shared.domain.impl

import com.mini.pi.core.ConfirmationDecision
import com.mini.pi.core.ConfirmationGate
import com.mini.pi.core.Shell
import com.mini.pi.core.Workspace
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.core.tool.DefaultTools

/**
 * 工具装配：core Agent 内部固定构造 `AgentLoopHooks()`，app 拿不到 beforeToolCall 注入点
 * （D12），因此确认改由 app 层 ConfirmingTool 包装 write/edit/bash 实现。
 *
 * BashTool 自带一次白名单确认，这里给它恒 ALLOW 的 gate：确认已在 ConfirmingTool 完成，
 * 否则同一命令会弹两次确认。
 */
internal object ToolSetFactory {
    fun assemble(workspace: Workspace, shell: Shell, broker: ConfirmationBroker): List<AgentTool> {
        val alreadyAuthorized = ConfirmationGate { ConfirmationDecision.ALLOW }
        return DefaultTools.create(workspace, shell, alreadyAuthorized).map { tool ->
            when (tool.spec.name) {
                "write", "edit" -> ConfirmingTool(tool, broker)
                "bash" -> ConfirmingTool(tool, broker, requiresConfirmation = BashCommandPolicy::requiresConfirmation)
                else -> tool
            }
        }
    }
}
