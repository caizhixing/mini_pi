package com.mini.pi.shared.domain

import com.mini.pi.core.ConfirmationGate

/**
 * 给工具集注入确认入口。自定义工具集拿不到 internal 的 `ConfirmationBroker`，
 * 只能经这个公开接口按工具名取 gate（contract §2.2）。
 */
fun interface ToolGateProvider {
    fun gateFor(toolName: String): ConfirmationGate
}
