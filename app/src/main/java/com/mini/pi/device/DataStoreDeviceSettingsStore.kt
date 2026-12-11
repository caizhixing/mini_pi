package com.mini.pi.device

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/**
 * 设备设置存放于独立 DataStore（contract §2.4，文件名 `device_settings`），不塞进
 * settings：两者生命周期与 UI 归属不同，混写会让 coding 设置读写时连带覆盖设备字段。
 */
class DataStoreDeviceSettingsStore(
    private val dataStore: DataStore<Preferences>,
) : DeviceSettingsStore {
    private val current = MutableStateFlow(DeviceSettings())
    override val settings: StateFlow<DeviceSettings> = current.asStateFlow()

    override suspend fun load() {
        current.value = try {
            dataStore.data.first().toDeviceSettings()
        } catch (error: IOException) {
            System.err.println("[device-settings] 读取失败，使用默认值：${error.message}")
            current.value
        }
    }

    override suspend fun save(settings: DeviceSettings) {
        current.value = settings
        try {
            dataStore.edit { preferences -> preferences.write(settings) }
        } catch (error: IOException) {
            System.err.println("[device-settings] 写入失败：${error.message}")
        }
    }
}

private object DevicePreferenceKeys {
    val idleNotificationEnabled = booleanPreferencesKey("idle_notification_enabled")
    val overlayPanicEnabled = booleanPreferencesKey("overlay_panic_enabled")
    val confirmationTimeoutMs = longPreferencesKey("confirmation_timeout_ms")
    val maxTaskSteps = intPreferencesKey("max_task_steps")
    val maxTaskDurationMs = longPreferencesKey("max_task_duration_ms")
    val dangerousKeywords = stringPreferencesKey("dangerous_keywords")
    val highRiskPackages = stringPreferencesKey("high_risk_packages")
}

private const val LIST_SEPARATOR = "\n"

private fun Preferences.toDeviceSettings(): DeviceSettings {
    val defaults = DeviceSettings()
    return DeviceSettings(
        idleNotificationEnabled = this[DevicePreferenceKeys.idleNotificationEnabled]
            ?: defaults.idleNotificationEnabled,
        overlayPanicEnabled = this[DevicePreferenceKeys.overlayPanicEnabled] ?: defaults.overlayPanicEnabled,
        confirmationTimeoutMs = this[DevicePreferenceKeys.confirmationTimeoutMs] ?: defaults.confirmationTimeoutMs,
        maxTaskSteps = this[DevicePreferenceKeys.maxTaskSteps] ?: defaults.maxTaskSteps,
        maxTaskDurationMs = this[DevicePreferenceKeys.maxTaskDurationMs] ?: defaults.maxTaskDurationMs,
        dangerousKeywords = decodeSet(this[DevicePreferenceKeys.dangerousKeywords], defaults.dangerousKeywords),
        highRiskPackages = decodeSet(this[DevicePreferenceKeys.highRiskPackages], defaults.highRiskPackages),
    )
}

private fun MutablePreferences.write(settings: DeviceSettings) {
    this[DevicePreferenceKeys.idleNotificationEnabled] = settings.idleNotificationEnabled
    this[DevicePreferenceKeys.overlayPanicEnabled] = settings.overlayPanicEnabled
    this[DevicePreferenceKeys.confirmationTimeoutMs] = settings.confirmationTimeoutMs
    this[DevicePreferenceKeys.maxTaskSteps] = settings.maxTaskSteps
    this[DevicePreferenceKeys.maxTaskDurationMs] = settings.maxTaskDurationMs
    this[DevicePreferenceKeys.dangerousKeywords] = encodeSet(settings.dangerousKeywords)
    this[DevicePreferenceKeys.highRiskPackages] = encodeSet(settings.highRiskPackages)
}

/** 未写入时返回默认集；用户清空后的空集要原样保留，因此只在 key 缺失时回落。 */
private fun decodeSet(raw: String?, defaults: Set<String>): Set<String> =
    raw?.split(LIST_SEPARATOR)?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: defaults

/**
 * 词项含分隔符时无法无损落盘，显式失败而不是静默丢弃：用户以为保存了关键词、
 * 下次匹配却少了条目，比保存时报错危险得多。
 */
private fun encodeSet(values: Set<String>): String =
    values.map { it.trim() }
        .filter { it.isNotEmpty() }
        .onEach { require(!it.contains(LIST_SEPARATOR)) { "关键词不能包含换行" } }
        .joinToString(LIST_SEPARATOR)
