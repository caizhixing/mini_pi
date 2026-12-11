package com.mini.pi.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mini.pi.shared.domain.AppSettings
import com.mini.pi.shared.domain.SettingsKeys
import com.mini.pi.shared.domain.SettingsStore
import com.mini.pi.shared.domain.ThemeMode
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/**
 * FR-21 / D4：settings 以明文 Preferences 存在 app 私有目录，apiKey 仅用于 HTTP Authorization 头，
 * 禁止写入日志、会话 JSONL 或崩溃上报；因此 res/xml 的备份规则必须排除 datastore/，不做云备份与设备迁移。
 */
class DataStoreSettingsStore(
    private val dataStore: DataStore<Preferences>,
) : SettingsStore {
    private val current = MutableStateFlow(AppSettings())
    override val settings: StateFlow<AppSettings> = current.asStateFlow()

    override suspend fun load() {
        current.value = try {
            dataStore.data.first().toAppSettings()
        } catch (error: IOException) {
            System.err.println("[settings] 读取失败，使用默认值：${error.message}")
            current.value
        }
    }

    override suspend fun save(settings: AppSettings) {
        current.value = settings
        try {
            dataStore.edit { preferences -> preferences.write(settings) }
        } catch (error: IOException) {
            System.err.println("[settings] 写入失败：${error.message}")
        }
    }
}

private object PreferenceKeys {
    val baseUrl = stringPreferencesKey(SettingsKeys.BASE_URL)
    val apiKey = stringPreferencesKey(SettingsKeys.API_KEY)
    val model = stringPreferencesKey(SettingsKeys.MODEL)
    val contextWindow = intPreferencesKey(SettingsKeys.CONTEXT_WINDOW)
    val keepRecentTokens = intPreferencesKey(SettingsKeys.KEEP_RECENT_TOKENS)
    val maxOutputTokens = intPreferencesKey(SettingsKeys.MAX_OUTPUT_TOKENS)
    val autoCompactRatio = doublePreferencesKey(SettingsKeys.AUTO_COMPACT_RATIO)
    val maxTurns = intPreferencesKey(SettingsKeys.MAX_TURNS)
    val requestTimeoutMs = longPreferencesKey(SettingsKeys.REQUEST_TIMEOUT_MS)
    val extraInstructions = stringPreferencesKey(SettingsKeys.EXTRA_INSTRUCTIONS)
    val readOnlyMode = booleanPreferencesKey(SettingsKeys.READ_ONLY_MODE)
    val themeMode = stringPreferencesKey(SettingsKeys.THEME_MODE)
}

private fun Preferences.toAppSettings(): AppSettings {
    val defaults = AppSettings()
    return AppSettings(
        baseUrl = this[PreferenceKeys.baseUrl] ?: defaults.baseUrl,
        apiKey = this[PreferenceKeys.apiKey] ?: defaults.apiKey,
        model = this[PreferenceKeys.model] ?: defaults.model,
        contextWindow = this[PreferenceKeys.contextWindow] ?: defaults.contextWindow,
        keepRecentTokens = this[PreferenceKeys.keepRecentTokens] ?: defaults.keepRecentTokens,
        maxOutputTokens = this[PreferenceKeys.maxOutputTokens] ?: defaults.maxOutputTokens,
        autoCompactRatio = this[PreferenceKeys.autoCompactRatio] ?: defaults.autoCompactRatio,
        maxTurns = this[PreferenceKeys.maxTurns] ?: defaults.maxTurns,
        requestTimeoutMs = this[PreferenceKeys.requestTimeoutMs] ?: defaults.requestTimeoutMs,
        extraInstructions = this[PreferenceKeys.extraInstructions] ?: defaults.extraInstructions,
        readOnlyMode = this[PreferenceKeys.readOnlyMode] ?: defaults.readOnlyMode,
        themeMode = themeModeOf(this[PreferenceKeys.themeMode]),
    )
}

private fun themeModeOf(raw: String?): ThemeMode =
    ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.DARK

private fun MutablePreferences.write(settings: AppSettings) {
    this[PreferenceKeys.baseUrl] = settings.baseUrl
    this[PreferenceKeys.apiKey] = settings.apiKey
    this[PreferenceKeys.model] = settings.model
    this[PreferenceKeys.contextWindow] = settings.contextWindow
    this[PreferenceKeys.keepRecentTokens] = settings.keepRecentTokens
    this[PreferenceKeys.maxOutputTokens] = settings.maxOutputTokens
    this[PreferenceKeys.autoCompactRatio] = settings.autoCompactRatio
    this[PreferenceKeys.maxTurns] = settings.maxTurns
    this[PreferenceKeys.requestTimeoutMs] = settings.requestTimeoutMs
    this[PreferenceKeys.extraInstructions] = settings.extraInstructions
    this[PreferenceKeys.readOnlyMode] = settings.readOnlyMode
    this[PreferenceKeys.themeMode] = settings.themeMode.name
}
