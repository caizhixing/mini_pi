package com.mini.pi.device

import com.mini.pi.core.EnvironmentInfo
import com.mini.pi.core.PromptBuilder
import com.mini.pi.core.Shell
import com.mini.pi.core.ShellResult
import com.mini.pi.core.Workspace
import com.mini.pi.core.tool.AgentTool
import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus
import com.mini.pi.shared.device.CapabilityView
import com.mini.pi.shared.device.DevicePromptRules
import com.mini.pi.shared.device.DeviceToolSetCore
import com.mini.pi.shared.domain.ToolGateProvider

/**
 * 设备表面的提示词（contract §4 V3-10）：规则正文逐字来自 [DevicePromptRules]（:shared），
 * 这里只补「在哪台设备、哪块目录」这类规则文本表达不了的事实。
 * 用户补充指令截断到 [MAX_EXTRA_INSTRUCTIONS_LENGTH]：它来自 AGENTS.md 外部文件，
 * 原样拼接会让一条超长指令挤掉后面的四句安全规则。
 */
class DevicePromptBuilder(
    private val rules: List<String> = DevicePromptRules.all,
) : PromptBuilder {
    override suspend fun build(environment: EnvironmentInfo): String {
        val sections = header(environment) + rules
        return sections.joinToString(SECTION_SEPARATOR)
    }

    private fun header(environment: EnvironmentInfo): List<String> {
        val surface = "你在这台 Android 设备上操作（系统 ${environment.os}）。"
        val cwd = "App 私有 workspace 根目录：${environment.cwd}；read/write/ls 只在这里生效。"
        val extra = environment.extraInstructions
            ?.takeIf { it.isNotBlank() }
            ?.let { listOf("用户补充指令（优先级最高）：" + it.take(MAX_EXTRA_INSTRUCTIONS_LENGTH)) }
            .orEmpty()
        return listOf(surface, cwd) + extra
    }

    private companion object {
        const val SECTION_SEPARATOR = "\n\n"
        const val MAX_EXTRA_INSTRUCTIONS_LENGTH = 2_000
    }
}
