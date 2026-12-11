package com.mini.pi.device

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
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
        assertEquals(
            setOf(
                "发送", "支付", "购买", "转账", "下单", "删除", "卸载",
                "清空", "退出", "注销", "拉黑", "举报", "格式化",
            ),
            settings.dangerousKeywords,
        )
        assertEquals(
            setOf("com.tencent.mm", "com.eg.android.AlipayGphone"),
            settings.highRiskPackages,
        )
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

    @Test
    fun whitespaceKeywordsRoundTrip() = runTest {
        val dataStore = FakeDevicePreferencesDataStore()
        val store = DataStoreDeviceSettingsStore(dataStore)
        store.save(DeviceSettings(dangerousKeywords = setOf(" 转账 ", "支付\n")))
        val reloaded = DataStoreDeviceSettingsStore(dataStore)

        reloaded.load()

        assertEquals(setOf("转账", "支付"), reloaded.settings.value.dangerousKeywords)
    }

    @Test
    fun separatorInKeywordIsRejected() = runTest {
        val store = DataStoreDeviceSettingsStore(FakeDevicePreferencesDataStore())
        var rejected = false

        try {
            store.save(DeviceSettings(dangerousKeywords = setOf("转账\n支付")))
        } catch (error: IllegalArgumentException) {
            rejected = true
        }

        assertTrue("含换行的关键词应被拒绝", rejected)
        assertEquals(DeviceSettings(), store.settings.value)
    }

    @Test
    fun loadRejectsSeparatorInStoredValue() = runTest {
        val dataStore = FakeDevicePreferencesDataStore(
            mutablePreferencesOf(stringPreferencesKey("dangerous_keywords") to "转账\n支付"),
        )
        val store = DataStoreDeviceSettingsStore(dataStore)

        store.load()

        assertEquals(DeviceSettings().dangerousKeywords, store.settings.value.dangerousKeywords)
    }

    @Test
    fun allBlankKeywordsBecomeEmptySet() = runTest {
        val dataStore = FakeDevicePreferencesDataStore()
        val store = DataStoreDeviceSettingsStore(dataStore)
        store.save(DeviceSettings(dangerousKeywords = setOf(" ", "\t")))
        val reloaded = DataStoreDeviceSettingsStore(dataStore)

        reloaded.load()

        assertEquals(emptySet<String>(), reloaded.settings.value.dangerousKeywords)
    }

    @Test
    fun loadFailureKeepsCurrentValue() = runTest {
        val dataStore = FakeDevicePreferencesDataStore()
        val store = DataStoreDeviceSettingsStore(dataStore)
        val custom = DeviceSettings(maxTaskSteps = 7)
        store.save(custom)
        dataStore.failRead = true

        store.load()

        assertEquals(custom, store.settings.value)
    }

    @Test
    fun saveFailureKeepsInMemoryValue() = runTest {
        val dataStore = FakeDevicePreferencesDataStore()
        val store = DataStoreDeviceSettingsStore(dataStore)
        val custom = DeviceSettings(maxTaskSteps = 9, dangerousKeywords = setOf("清空"))
        dataStore.failWrite = true

        store.save(custom)

        assertEquals(custom, store.settings.value)
        assertEquals(emptyPreferences(), dataStore.raw.value)
        dataStore.failWrite = false
        val reloaded = DataStoreDeviceSettingsStore(dataStore)
        reloaded.load()
        assertEquals(DeviceSettings(), reloaded.settings.value)
    }
}

private class FakeDevicePreferencesDataStore(
    initial: Preferences = emptyPreferences(),
) : DataStore<Preferences> {
    private val current = MutableStateFlow(initial)
    var failRead: Boolean = false
    var failWrite: Boolean = false
    val raw: StateFlow<Preferences> get() = current

    override val data: Flow<Preferences> = flow {
        if (failRead) throw IOException("read failed")
        emit(current.value)
    }

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
        if (failWrite) throw IOException("write failed")
        val updated = transform(current.value.toMutablePreferences())
        current.value = updated
        return updated
    }
}
