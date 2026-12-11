package com.mini.pi.domain.impl

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mini.pi.domain.AppSettings
import com.mini.pi.domain.SettingsStore
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/**
 * DataStore Preferences 实现。apiKey 明文存储（DECISIONS D4），只用于 Authorization 头，
 * 不写日志、不进会话文件。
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

private object SettingsKeys {
    val baseUrl = stringPreferencesKey("base_url")
    val apiKey = stringPreferencesKey("api_key")
    val model = stringPreferencesKey("model")
    val contextWindow = intPreferencesKey("context_window")
    val keepRecentTokens = intPreferencesKey("keep_recent_tokens")
    val maxOutputTokens = intPreferencesKey("max_output_tokens")
    val autoCompactRatio = doublePreferencesKey("auto_compact_ratio")
    val maxTurns = intPreferencesKey("max_turns")
    val requestTimeoutMs = longPreferencesKey("request_timeout_ms")
    val extraInstructions = stringPreferencesKey("extra_instructions")
    val readOnlyMode = booleanPreferencesKey("read_only_mode")
}

private fun Preferences.toAppSettings(): AppSettings {
    val defaults = AppSettings()
    return AppSettings(
        baseUrl = this[SettingsKeys.baseUrl] ?: defaults.baseUrl,
        apiKey = this[SettingsKeys.apiKey] ?: defaults.apiKey,
        model = this[SettingsKeys.model] ?: defaults.model,
        contextWindow = this[SettingsKeys.contextWindow] ?: defaults.contextWindow,
        keepRecentTokens = this[SettingsKeys.keepRecentTokens] ?: defaults.keepRecentTokens,
        maxOutputTokens = this[SettingsKeys.maxOutputTokens] ?: defaults.maxOutputTokens,
        autoCompactRatio = this[SettingsKeys.autoCompactRatio] ?: defaults.autoCompactRatio,
        maxTurns = this[SettingsKeys.maxTurns] ?: defaults.maxTurns,
        requestTimeoutMs = this[SettingsKeys.requestTimeoutMs] ?: defaults.requestTimeoutMs,
        extraInstructions = this[SettingsKeys.extraInstructions] ?: defaults.extraInstructions,
        readOnlyMode = this[SettingsKeys.readOnlyMode] ?: defaults.readOnlyMode,
    )
}

private fun MutablePreferences.write(settings: AppSettings) {
    this[SettingsKeys.baseUrl] = settings.baseUrl
    this[SettingsKeys.apiKey] = settings.apiKey
    this[SettingsKeys.model] = settings.model
    this[SettingsKeys.contextWindow] = settings.contextWindow
    this[SettingsKeys.keepRecentTokens] = settings.keepRecentTokens
    this[SettingsKeys.maxOutputTokens] = settings.maxOutputTokens
    this[SettingsKeys.autoCompactRatio] = settings.autoCompactRatio
    this[SettingsKeys.maxTurns] = settings.maxTurns
    this[SettingsKeys.requestTimeoutMs] = settings.requestTimeoutMs
    this[SettingsKeys.extraInstructions] = settings.extraInstructions
    this[SettingsKeys.readOnlyMode] = settings.readOnlyMode
}
