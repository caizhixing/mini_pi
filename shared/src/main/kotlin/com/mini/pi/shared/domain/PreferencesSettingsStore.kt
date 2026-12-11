package com.mini.pi.shared.domain

import java.util.prefs.Preferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PreferencesSettingsStore(
    private val node: Preferences = Preferences.userRoot().node(NODE_PATH),
) : SettingsStore {
    private val current = MutableStateFlow(AppSettings())
    override val settings: StateFlow<AppSettings> = current.asStateFlow()

    override suspend fun load() {
        current.value = try {
            node.toAppSettings()
        } catch (error: Exception) {
            System.err.println("[settings] 读取失败，使用默认值：${error.message}")
            current.value
        }
    }

    override suspend fun save(settings: AppSettings) {
        current.value = settings
        try {
            node.write(settings)
            node.flush()
        } catch (error: Exception) {
            System.err.println("[settings] 写入失败：${error.message}")
        }
    }

    private companion object {
        const val NODE_PATH = "com/mini/pi/settings"
    }
}

private fun Preferences.toAppSettings(): AppSettings {
    val defaults = AppSettings()
    return AppSettings(
        baseUrl = get(SettingsKeys.BASE_URL, defaults.baseUrl),
        apiKey = get(SettingsKeys.API_KEY, defaults.apiKey),
        model = get(SettingsKeys.MODEL, defaults.model),
        contextWindow = getInt(SettingsKeys.CONTEXT_WINDOW, defaults.contextWindow),
        keepRecentTokens = getInt(SettingsKeys.KEEP_RECENT_TOKENS, defaults.keepRecentTokens),
        maxOutputTokens = getInt(SettingsKeys.MAX_OUTPUT_TOKENS, defaults.maxOutputTokens),
        autoCompactRatio = getDouble(SettingsKeys.AUTO_COMPACT_RATIO, defaults.autoCompactRatio),
        maxTurns = getInt(SettingsKeys.MAX_TURNS, defaults.maxTurns),
        requestTimeoutMs = getLong(SettingsKeys.REQUEST_TIMEOUT_MS, defaults.requestTimeoutMs),
        extraInstructions = get(SettingsKeys.EXTRA_INSTRUCTIONS, defaults.extraInstructions),
        readOnlyMode = getBoolean(SettingsKeys.READ_ONLY_MODE, defaults.readOnlyMode),
        themeMode = themeModeOf(get(SettingsKeys.THEME_MODE, defaults.themeMode.name)),
    )
}

private fun themeModeOf(raw: String): ThemeMode =
    ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.DARK

private fun Preferences.write(settings: AppSettings) {
    put(SettingsKeys.BASE_URL, settings.baseUrl)
    put(SettingsKeys.API_KEY, settings.apiKey)
    put(SettingsKeys.MODEL, settings.model)
    putInt(SettingsKeys.CONTEXT_WINDOW, settings.contextWindow)
    putInt(SettingsKeys.KEEP_RECENT_TOKENS, settings.keepRecentTokens)
    putInt(SettingsKeys.MAX_OUTPUT_TOKENS, settings.maxOutputTokens)
    putDouble(SettingsKeys.AUTO_COMPACT_RATIO, settings.autoCompactRatio)
    putInt(SettingsKeys.MAX_TURNS, settings.maxTurns)
    putLong(SettingsKeys.REQUEST_TIMEOUT_MS, settings.requestTimeoutMs)
    put(SettingsKeys.EXTRA_INSTRUCTIONS, settings.extraInstructions)
    putBoolean(SettingsKeys.READ_ONLY_MODE, settings.readOnlyMode)
    put(SettingsKeys.THEME_MODE, settings.themeMode.name)
}
