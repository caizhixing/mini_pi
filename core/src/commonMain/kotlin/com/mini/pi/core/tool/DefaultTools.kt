package com.mini.pi.core.tool

import com.mini.pi.core.ConfirmationGate
import com.mini.pi.core.Shell
import com.mini.pi.core.Workspace

/**
 * 默认工具集：固定 5 个（与 pi 的 8 个相比去掉 grep/find，见 PRD D4）。
 */
object DefaultTools {
    fun create(
        workspace: Workspace,
        shell: Shell,
        confirmation: ConfirmationGate,
    ): List<AgentTool> = listOf(
        ReadTool(workspace),
        WriteTool(workspace),
        EditTool(workspace),
        BashTool(shell, confirmation),
        LsTool(workspace),
    )
}
