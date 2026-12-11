package com.mini.pi.device

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceSettingsTest {
    @Test
    fun defaults() {
        val settings = DeviceSettings()

        assertEquals(40, settings.maxTaskSteps)
        assertEquals(600_000L, settings.maxTaskDurationMs)
        assertEquals(60_000L, settings.confirmationTimeoutMs)
        assertTrue(settings.idleNotificationEnabled)
        assertFalse(settings.overlayPanicEnabled)
        assertTrue(settings.dangerousKeywords.isNotEmpty())
        assertTrue(settings.dangerousKeywords.containsAll(setOf("发送", "支付", "删除")))
        assertTrue(settings.highRiskPackages.isNotEmpty())
    }

    @Test
    fun storeStartsFromDefaultsBeforeLoad() {
        val store = DataStoreDeviceSettingsStore(FakeDevicePreferencesDataStore())

        assertEquals(DeviceSettings(), store.settings.value)
    }

    @Test
    fun storeRoundTripsAllFields() = runTest {
        val store = DataStoreDeviceSettingsStore(FakeDevicePreferencesDataStore())
        val custom = DeviceSettings(
            idleNotificationEnabled = false,
            overlayPanicEnabled = true,
            confirmationTimeoutMs = 15_000L,
            maxTaskSteps = 12,
            maxTaskDurationMs = 90_000L,
            dangerousKeywords = setOf("转账", "清空"),
            highRiskPackages = setOf("com.example.bank"),
        )

        store.save(custom)
        store.load()

        assertEquals(custom, store.settings.value)
    }

    @Test
    fun emptyKeywordSetSurvivesReload() = runTest {
        val dataStore = FakeDevicePreferencesDataStore()
        val store = DataStoreDeviceSettingsStore(dataStore)
        store.save(DeviceSettings(dangerousKeywords = emptySet()))
        val reloaded = DataStoreDeviceSettingsStore(dataStore)

        reloaded.load()

        assertEquals(emptySet<String>(), reloaded.settings.value.dangerousKeywords)
        assertEquals(DeviceSettings().maxTaskSteps, reloaded.settings.value.maxTaskSteps)
    }

    @Test
    fun missingKeysFallBackToDefaults() = runTest {
        val store = DataStoreDeviceSettingsStore(
            FakeDevicePreferencesDataStore(mutablePreferencesOf()),
        )

        store.load()

        assertEquals(DeviceSettings(), store.settings.value)
    }
}

private class FakeDevicePreferencesDataStore(
    initial: Preferences = emptyPreferences(),
) : DataStore<Preferences> {
    private val current = MutableStateFlow(initial)
    override val data: Flow<Preferences> = current

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
        val updated = transform(current.value.toMutablePreferences())
        current.value = updated
        return updated
    }
}
