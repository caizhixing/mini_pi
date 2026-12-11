package com.mini.pi.ui.settings

import com.mini.pi.shared.domain.AppSettings
import com.mini.pi.shared.domain.ThemeMode

internal object SettingsLimits {
    const val MIN_CONTEXT_WINDOW = 1_000
    const val MAX_CONTEXT_WINDOW = 2_000_000
    const val MIN_OUTPUT_TOKENS = 128
    const val MAX_OUTPUT_TOKENS = 500_000
    const val MIN_MAX_TURNS = 1
    const val MAX_MAX_TURNS = 500
    const val MIN_TIMEOUT_SECONDS = 5L
    const val MAX_TIMEOUT_SECONDS = 600L
    const val MAX_EXTRA_INSTRUCTIONS_LENGTH = 4_000
    const val MIN_COMPACT_RATIO = 0.5f
    const val MAX_COMPACT_RATIO = 0.9f
}

internal enum class SettingsField {
    BASE_URL,
    MODEL,
    CONTEXT_WINDOW,
    KEEP_RECENT_TOKENS,
    MAX_OUTPUT_TOKENS,
    MAX_TURNS,
    REQUEST_TIMEOUT,
    EXTRA_INSTRUCTIONS,
}

internal data class SettingsDraft(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val contextWindow: String,
    val keepRecentTokens: String,
    val maxOutputTokens: String,
    val autoCompactRatio: Float,
    val maxTurns: String,
    val requestTimeoutSeconds: String,
    val extraInstructions: String,
    val readOnlyMode: Boolean,
    val themeMode: ThemeMode,
) {
    val errors: Map<SettingsField, String>
        get() = buildMap {
            val contextWindowValue = contextWindow.toIntOrNull()
            if (contextWindowValue == null ||
                contextWindowValue !in SettingsLimits.MIN_CONTEXT_WINDOW..SettingsLimits.MAX_CONTEXT_WINDOW
            ) {
                put(
                    SettingsField.CONTEXT_WINDOW,
                    "上下文窗口需在 ${SettingsLimits.MIN_CONTEXT_WINDOW}–${SettingsLimits.MAX_CONTEXT_WINDOW} 之间",
                )
            }
            val keepRecentValue = keepRecentTokens.toIntOrNull()
            if (keepRecentValue == null || keepRecentValue < 0 ||
                (contextWindowValue != null && keepRecentValue > contextWindowValue)
            ) {
                put(SettingsField.KEEP_RECENT_TOKENS, "保留 token 数需在 0 与上下文窗口之间")
            }
            val outputValue = maxOutputTokens.toIntOrNull()
            if (outputValue == null ||
                outputValue !in SettingsLimits.MIN_OUTPUT_TOKENS..SettingsLimits.MAX_OUTPUT_TOKENS
            ) {
                put(
                    SettingsField.MAX_OUTPUT_TOKENS,
                    "最大输出 token 需在 ${SettingsLimits.MIN_OUTPUT_TOKENS}–${SettingsLimits.MAX_OUTPUT_TOKENS} 之间",
                )
            }
            val maxTurnsValue = maxTurns.toIntOrNull()
            if (maxTurnsValue == null || maxTurnsValue !in SettingsLimits.MIN_MAX_TURNS..SettingsLimits.MAX_MAX_TURNS) {
                put(SettingsField.MAX_TURNS, "最大轮数需在 ${SettingsLimits.MIN_MAX_TURNS}–${SettingsLimits.MAX_MAX_TURNS} 之间")
            }
            val timeoutValue = requestTimeoutSeconds.toLongOrNull()
            if (timeoutValue == null ||
                timeoutValue !in SettingsLimits.MIN_TIMEOUT_SECONDS..SettingsLimits.MAX_TIMEOUT_SECONDS
            ) {
                put(
                    SettingsField.REQUEST_TIMEOUT,
                    "请求超时需在 ${SettingsLimits.MIN_TIMEOUT_SECONDS}–${SettingsLimits.MAX_TIMEOUT_SECONDS} 秒之间",
                )
            }
            if (!isValidBaseUrl(baseUrl)) {
                put(SettingsField.BASE_URL, "请输入 http(s):// 开头的有效地址")
            }
            if (model.isBlank()) {
                put(SettingsField.MODEL, "模型名称不能为空")
            }
            if (extraInstructions.length > SettingsLimits.MAX_EXTRA_INSTRUCTIONS_LENGTH) {
                put(
                    SettingsField.EXTRA_INSTRUCTIONS,
                    "附加指令不能超过 ${SettingsLimits.MAX_EXTRA_INSTRUCTIONS_LENGTH} 字符",
                )
            }
        }

    val isValid: Boolean
        get() = errors.isEmpty()

    fun toSettings(): AppSettings? {
        if (!isValid) return null
        return AppSettings(
            baseUrl = baseUrl.trim().trimEnd('/'),
            apiKey = apiKey.trim(),
            model = model.trim(),
            contextWindow = contextWindow.toInt(),
            keepRecentTokens = keepRecentTokens.toInt(),
            maxOutputTokens = maxOutputTokens.toInt(),
            autoCompactRatio = autoCompactRatio.toDouble(),
            maxTurns = maxTurns.toInt(),
            requestTimeoutMs = requestTimeoutSeconds.toLong() * 1_000L,
            extraInstructions = extraInstructions.trim(),
            readOnlyMode = readOnlyMode,
            themeMode = themeMode,
        )
    }

    companion object {
        fun from(settings: AppSettings): SettingsDraft = SettingsDraft(
            baseUrl = settings.baseUrl,
            apiKey = settings.apiKey,
            model = settings.model,
            contextWindow = settings.contextWindow.toString(),
            keepRecentTokens = settings.keepRecentTokens.toString(),
            maxOutputTokens = settings.maxOutputTokens.toString(),
            autoCompactRatio = settings.autoCompactRatio.toFloat(),
            maxTurns = settings.maxTurns.toString(),
            requestTimeoutSeconds = (settings.requestTimeoutMs / 1_000L).toString(),
            extraInstructions = settings.extraInstructions,
            readOnlyMode = settings.readOnlyMode,
            themeMode = settings.themeMode,
        )
    }
}

internal fun isValidBaseUrl(value: String): Boolean {
    val trimmed = value.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return false
    val rest = when {
        trimmed.startsWith("https://") -> trimmed.removePrefix("https://")
        trimmed.startsWith("http://") -> trimmed.removePrefix("http://")
        else -> return false
    }
    val host = rest.substringBefore('/').substringBefore('?')
    return host.isNotEmpty() && host != "."
}
