package com.mini.pi.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mini.pi.shared.domain.AppSettings
import com.mini.pi.shared.domain.SettingsKeys
import com.mini.pi.shared.domain.ThemeMode
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreSettingsStoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun dataStoreSettingsStoreRoundTripsAllFields() = runTest {
        val store = DataStoreSettingsStore(FakePreferencesDataStore())

        store.load()
        assertEquals(AppSettings(), store.settings.value)

        val custom = AppSettings(
            baseUrl = "https://custom.example.com",
            apiKey = "custom-key",
            model = "custom-model",
            contextWindow = 32_000,
            keepRecentTokens = 4_000,
            maxOutputTokens = 1_024,
            autoCompactRatio = 0.65,
            maxTurns = 7,
            requestTimeoutMs = 9_000L,
            extraInstructions = "保持简洁",
            readOnlyMode = true,
            themeMode = ThemeMode.LIGHT,
        )
        store.save(custom)
        store.load()

        assertEquals(custom, store.settings.value)
    }

    @Test
    fun v1PreferencesWithoutThemeModeUpgradeToDark() = runTest {
        val v1Preferences = mutablePreferencesOf(
            stringPreferencesKey(SettingsKeys.API_KEY) to "v1-key",
            stringPreferencesKey(SettingsKeys.MODEL) to "v1-model",
        )
        val store = DataStoreSettingsStore(FakePreferencesDataStore(v1Preferences))

        store.load()

        assertEquals("v1-key", store.settings.value.apiKey)
        assertEquals("v1-model", store.settings.value.model)
        assertEquals(ThemeMode.DARK, store.settings.value.themeMode)
    }

    @Test
    fun invalidThemeModeFallsBackToDark() = runTest {
        val preferences = mutablePreferencesOf(
            stringPreferencesKey(SettingsKeys.THEME_MODE) to "PURPLE",
        )
        val store = DataStoreSettingsStore(FakePreferencesDataStore(preferences))

        store.load()

        assertEquals(ThemeMode.DARK, store.settings.value.themeMode)
    }

    @Test
    fun realDataStoreSettingsStorePersistsToPreferencesFile() = runTest {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val directory = temp.newFolder("real-datastore")
            val file = File(directory, "settings.preferences_pb")
            val store = DataStoreSettingsStore(
                PreferenceDataStoreFactory.create(scope = scope, produceFile = { file }),
            )
            store.load()
            store.save(AppSettings(apiKey = "real-key", model = "real-model"))
            store.load()

            assertEquals("real-key", store.settings.value.apiKey)
            assertEquals("real-model", store.settings.value.model)
            assertTrue(file.isFile)
            assertTrue(String(file.readBytes(), Charsets.ISO_8859_1).contains("real-key"))
        } finally {
            scope.cancel()
        }
    }
}

private class FakePreferencesDataStore(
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
