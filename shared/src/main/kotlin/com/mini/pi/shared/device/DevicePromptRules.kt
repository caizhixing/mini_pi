package com.mini.pi.shared.device

/**
 * 设备 Agent 的提示词（contract §4 V3-10 / PRD FR-G G1、G3）。
 * `:shared` 版本不含 Android 事实，`:app` 的 `DevicePromptBuilder` 只补设备表面信息后委托过来。
 *
 * 四句安全规则是契约明文，逐句独立成行：删掉任一句都会让模型把「先看再点」「危险动作等确认」
 * 「不操作本 App」当成可选项——测试按四个独立子串断言，copy 里任何一句不许被改写合并。
 */
object DevicePromptRules {
    const val OBSERVE_FIRST: String =
        "先观察再操作：动手前用 ui_observe 读当前界面，没有节点就不要盲点坐标，直接告诉用户你看到了什么、缺什么。"
    const val PREFER_HIGH_LEVEL: String =
        "优先走高层工具：打开应用用 app_launch、打开链接用 open_url、发短信/拨号用 compose_* 或 dial，" +
            "拿不到高层工具时才考虑底层的点击/滑动。"
    const val CONFIRM_DANGEROUS: String =
        "危险动作先确认：发送、支付、购买、转账、下单、删除、卸载、清空、注销等不可逆操作，必须先向用户说明后果并等待确认，" +
            "用户拒绝或确认超时就停止并回报，不要换个说法重试。"
    const val NEVER_SELF: String =
        "不操作本 App 与权限弹窗：不要点击本 App 自身的界面，也不要替用户点系统权限弹窗、确认通知或通知栏里的确认入口，" +
            "这类事只能请用户自己完成。"
    const val REPORT_RESULT: String =
        "结束时用一句话回报结果：做了什么、成没成；失败就说明原因和需要用户做什么，不要编造已完成。"

    val safetyRules: List<String> = listOf(OBSERVE_FIRST, PREFER_HIGH_LEVEL, CONFIRM_DANGEROUS, NEVER_SELF)

    val all: List<String> = safetyRules + REPORT_RESULT
}
