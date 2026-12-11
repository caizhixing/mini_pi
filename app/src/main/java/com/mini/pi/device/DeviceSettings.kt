package com.mini.pi.device

/**
 * Android 设备 Agent 的行为参数（contract §2.4 / DECISIONS D40、D42）。
 * 与 coding 用的 AppSettings 分仓保存：设备参数会随 v3 继续增长，且桌面端不需要。
 */
data class DeviceSettings(
    val idleNotificationEnabled: Boolean = true,
    val overlayPanicEnabled: Boolean = false,
    val confirmationTimeoutMs: Long = 60_000L,
    val maxTaskSteps: Int = 40,
    val maxTaskDurationMs: Long = 600_000L,
    val dangerousKeywords: Set<String> = DEFAULT_DANGEROUS_KEYWORDS,
    val highRiskPackages: Set<String> = DEFAULT_HIGH_RISK_PACKAGES,
) {
    companion object {
        val DEFAULT_DANGEROUS_KEYWORDS: Set<String> = setOf(
            "发送", "支付", "购买", "转账", "下单", "删除", "卸载",
            "清空", "退出", "注销", "拉黑", "举报", "格式化",
        )
        val DEFAULT_HIGH_RISK_PACKAGES: Set<String> = setOf(
            "com.tencent.mm", "com.eg.android.AlipayGphone",
        )
    }
}
