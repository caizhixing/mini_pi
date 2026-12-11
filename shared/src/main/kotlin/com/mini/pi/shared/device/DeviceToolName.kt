package com.mini.pi.shared.device

/**
 * 设备工具集里由本单（V3-10）注册的 P0 工具名。V3-07 的 `ui_observe`/`ui_wait` 追加 `UI_OBSERVE`/`UI_WAIT`。
 * 用枚举而不是字符串常量：注册点、gate 选择、prompt 提示都按同一枚举引用，改名不会两边漂移。
 */
enum class DeviceToolName(val toolName: String) {
    DEVICE_CAPABILITIES("device_capabilities"),
    READ("read"),
    WRITE("write"),
    LS("ls"),
    UI_OBSERVE("ui_observe"),
    UI_WAIT("ui_wait"),
    ;

    /**
     * 需要 `ToolGateProvider` 确认的工具。当前只有 `write`：它覆盖 workspace 文件，
     * 对齐 v2 的写工具确认。`device_capabilities` 是只读。
     * `ui_act`（V3-07）落地时必须按 D38 重新判定——它对设备是写操作，风险分类由 V3-09 提供。
     */
    val requiresConfirmation: Boolean get() = this == WRITE
}
