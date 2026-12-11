package com.mini.pi.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.mini.pi.shared.domain.AppSettings
import com.mini.pi.shared.domain.ThemeMode
import com.mini.pi.ui.chat.ChatActions
import com.mini.pi.ui.chat.ChatUiState
import com.mini.pi.ui.theme.MiniPiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposeSmokeTest {

    private fun noopActions(): ChatActions = ChatActions(
        onInputChange = {},
        onSend = {},
        onAbort = {},
        onNewSession = {},
        onOpenSession = {},
        onResolveConfirmation = { _, _ -> },
        onSaveSettings = { _, _ -> },
        onRefreshSessions = {},
        onOpenSettings = {},
    )

    @Test
    fun chatContentComposesWithoutEngineAtDesktopWidth() {
        System.setProperty("skiko.renderApi", "SOFTWARE")
        val scene = ImageComposeScene(width = 1280, height = 820, density = Density(1f)) {
            MiniPiAppContent(
                state = ChatUiState(
                    initialized = true,
                    isConfigured = true,
                    settings = AppSettings(apiKey = "test-key", themeMode = ThemeMode.DARK),
                ),
                actions = noopActions(),
            )
        }
        try {
            val image = scene.render()
            assertEquals(1280, image.width)
            assertTrue(image.height > 0)
        } finally {
            scene.close()
        }
    }

    @Test
    fun chatContentComposesAtCompactWidth() {
        System.setProperty("skiko.renderApi", "SOFTWARE")
        val scene = ImageComposeScene(width = 390, height = 844, density = Density(1f)) {
            MiniPiAppContent(
                state = ChatUiState(
                    initialized = true,
                    isConfigured = true,
                    settings = AppSettings(apiKey = "test-key"),
                ),
                actions = noopActions(),
            )
        }
        try {
            val image = scene.render()
            assertEquals(390, image.width)
        } finally {
            scene.close()
        }
    }

    @Test
    fun settingsRouteComposesForUnconfiguredState() {
        System.setProperty("skiko.renderApi", "SOFTWARE")
        val engineSettings = AppSettings(themeMode = ThemeMode.LIGHT)
        val scene = ImageComposeScene(width = 1024, height = 768, density = Density(1f)) {
            MiniPiTheme(themeMode = engineSettings.themeMode) {
                com.mini.pi.ui.settings.SettingsScreen(
                    settings = engineSettings,
                    onSave = { _, _ -> },
                    onBack = {},
                )
            }
        }
        try {
            val image = scene.render()
            assertEquals(1024, image.width)
        } finally {
            scene.close()
        }
    }
}
