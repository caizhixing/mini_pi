package com.mini.pi.domain

/**
 * 用户设置。默认指向 DeepSeek 的 OpenAI 兼容端点，可改成任意兼容服务。
 */
data class AppSettings(
    val baseUrl: String = "https://api.deepseek.com",
    val apiKey: String = "",
    val model: String = "deepseek-chat",
    val contextWindow: Int = 128_000,
    val keepRecentTokens: Int = 20_000,
    val maxOutputTokens: Int = 8_192,
    val autoCompactRatio: Double = 0.8,
    val maxTurns: Int = 50,
    val requestTimeoutMs: Long = 120_000,
    val extraInstructions: String = "",
    val readOnlyMode: Boolean = false,
) {
    val isConfigured: Boolean get() = apiKey.isNotBlank() && baseUrl.isNotBlank() && model.isNotBlank()
}
