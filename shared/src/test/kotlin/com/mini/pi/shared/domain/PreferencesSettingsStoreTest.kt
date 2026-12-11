package com.mini.pi.shared.domain

import java.util.UUID
import java.util.prefs.Preferences
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class PreferencesSettingsStoreTest {
    private val nodes = mutableListOf<Preferences>()

    @After
    fun removeNodes() {
        nodes.forEach { node -> runCatching { node.removeNode() } }
    }

    @Test
    fun loadWithoutPersistedValuesKeepsDefaults() = runTest {
        val store = PreferencesSettingsStore(newNode())

        store.load()

        assertEquals(AppSettings(), store.settings.value)
    }

    @Test
    fun savedSettingsRoundTripThroughNewStoreInstance() = runTest {
        val node = newNode()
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

        PreferencesSettingsStore(node).save(custom)
        val reloaded = PreferencesSettingsStore(node).apply { load() }

        assertEquals(custom, reloaded.settings.value)
    }

    @Test
    fun invalidThemeModeFallsBackToDark() = runTest {
        val node = newNode()
        node.put(SettingsKeys.THEME_MODE, "NEON")

        val store = PreferencesSettingsStore(node).apply { load() }

        assertEquals(ThemeMode.DARK, store.settings.value.themeMode)
    }

    @Test
    fun missingKeysFallBackPerField() = runTest {
        val node = newNode()
        node.put(SettingsKeys.API_KEY, "only-key")
        node.put(SettingsKeys.THEME_MODE, ThemeMode.SYSTEM.name)

        val store = PreferencesSettingsStore(node).apply { load() }

        val settings = store.settings.value
        assertEquals("only-key", settings.apiKey)
        assertEquals(ThemeMode.SYSTEM, settings.themeMode)
        assertEquals(AppSettings().model, settings.model)
        assertEquals(AppSettings().contextWindow, settings.contextWindow)
    }

    private fun newNode(): Preferences =
        Preferences.userRoot().node("com/mini/pi/test-${UUID.randomUUID()}").also { nodes += it }
}
