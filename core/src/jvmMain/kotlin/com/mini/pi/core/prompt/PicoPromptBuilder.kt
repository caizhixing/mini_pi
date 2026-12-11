package com.mini.pi.core.prompt

import com.mini.pi.core.EnvironmentInfo
import com.mini.pi.core.PromptBuilder
import com.mini.pi.core.Workspace

/**
 * 4 段固定系统提示词：角色 / 工具说明 / 规则 / 环境，外加 AGENTS.md 项目指令段。
 * 由 context 任务实现（PRD FR-P-1/2/3/4）。
 */
class PicoPromptBuilder(
    private val workspace: Workspace,
    private val environment: EnvironmentInfo,
) : PromptBuilder {
    override suspend fun build(environment: EnvironmentInfo): String {
        return buildString {
            appendLine("## 角色")
            appendLine("你是 pico，一个运行在 ${environment.os} 上的极简 coding agent。")
            appendLine("你的目标是完成用户交代的编码任务：读代码、改代码、跑测试，直到验证通过。")
            appendLine()
            appendLine("## 工具")
            appendLine("你可以使用 read / write / edit / bash / ls 五个工具。优先 read 再 edit；bash 用于运行测试与检查。")
            appendLine()
            appendLine("## 规则")
            appendLine("- 先看清文件内容再修改，修改必须精确匹配。")
            appendLine("- 工具失败时读错误信息并自行修正，不要假设成功。")
            appendLine("- 完成任务后用一句话总结改了什么、验证结果如何。")
            appendLine()
            appendLine("## 环境")
            appendLine("cwd: ${environment.cwd}")
            appendLine("os: ${environment.os}")
            appendLine("date: ${environment.date}")
            environment.gitStatus?.takeIf { it.isNotBlank() }?.let {
                appendLine("git:")
                appendLine(it)
            }
            appendLine()
            appendLine("## 项目指令")
            val agentsMd = runCatching { workspace.readText("AGENTS.md") }.getOrNull()
            if (agentsMd.isNullOrBlank()) {
                appendLine("（工作区根目录没有 AGENTS.md）")
            } else {
                appendLine("来源: ${workspace.rootPath}/AGENTS.md")
                appendLine(agentsMd)
            }
            environment.extraInstructions?.takeIf { it.isNotBlank() }?.let {
                appendLine()
                appendLine("## 附加指令")
                appendLine(it)
            }
        }
    }
}
