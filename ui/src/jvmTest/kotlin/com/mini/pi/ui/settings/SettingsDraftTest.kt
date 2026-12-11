package com.mini.pi.ui.settings

import com.mini.pi.shared.domain.AppSettings
import com.mini.pi.shared.domain.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsDraftTest {

    @Test
    fun defaultSettingsRoundTrip() {
        val settings = AppSettings()
        val draft = SettingsDraft.from(settings)
        assertTrue(draft.isValid)
        val round = draft.toSettings() ?: error("默认设置应当通过校验")
        assertEquals(settings.copy(autoCompactRatio = round.autoCompactRatio), round)
    }

    @Test
    fun timeoutIsSecondsInDraftAndMillisInSettings() {
        val draft = SettingsDraft.from(AppSettings(requestTimeoutMs = 90_000L))
        assertEquals("90", draft.requestTimeoutSeconds)
        val next = SettingsDraft.from(AppSettings()).copy(requestTimeoutSeconds = "30")
        assertEquals(30_000L, next.toSettings()?.requestTimeoutMs)
    }

    @Test
    fun baseUrlIsTrimmedAndTrailingSlashRemoved() {
        val draft = SettingsDraft.from(AppSettings()).copy(baseUrl = "  https://api.example.com/  ")
        assertEquals("https://api.example.com", draft.toSettings()?.baseUrl)
    }

    @Test
    fun invalidBaseUrlAndBlankModelAreReported() {
        val draft = SettingsDraft.from(AppSettings()).copy(baseUrl = "ftp://example.com", model = " ")
        assertFalse(draft.isValid)
        assertEquals(
            "请输入 http(s):// 开头的有效地址",
            draft.errors[SettingsField.BASE_URL],
        )
        assertEquals("模型名称不能为空", draft.errors[SettingsField.MODEL])
        assertNull(draft.toSettings())
    }

    @Test
    fun outOfRangeValuesAreReported() {
        val draft = SettingsDraft.from(AppSettings()).copy(
            contextWindow = "500",
            maxOutputTokens = "10",
            maxTurns = "0",
            requestTimeoutSeconds = "3",
        )
        assertFalse(draft.isValid)
        assertNotNull(draft.errors[SettingsField.CONTEXT_WINDOW])
        assertNotNull(draft.errors[SettingsField.MAX_OUTPUT_TOKENS])
        assertNotNull(draft.errors[SettingsField.MAX_TURNS])
        assertNotNull(draft.errors[SettingsField.REQUEST_TIMEOUT])
        assertNull(draft.toSettings())
    }

    @Test
    fun contextWindowBelowSyncMinimumIsRejected() {
        val draft = SettingsDraft.from(AppSettings()).copy(contextWindow = (SettingsLimits.MIN_CONTEXT_WINDOW - 1).toString())
        assertFalse(draft.isValid)
        assertNotNull(draft.errors[SettingsField.CONTEXT_WINDOW])
        assertEquals(
            "上下文窗口需在 ${SettingsLimits.MIN_CONTEXT_WINDOW}–${SettingsLimits.MAX_CONTEXT_WINDOW} 之间",
            draft.errors[SettingsField.CONTEXT_WINDOW],
        )
    }

    @Test
    fun keepRecentTokensCannotExceedContextWindow() {
        val draft = SettingsDraft.from(AppSettings()).copy(
            contextWindow = "4000",
            keepRecentTokens = "5000",
        )
        assertFalse(draft.isValid)
        assertNotNull(draft.errors[SettingsField.KEEP_RECENT_TOKENS])
    }

    @Test
    fun zeroKeepRecentTokensIsAllowed() {
        val draft = SettingsDraft.from(AppSettings()).copy(keepRecentTokens = "0")
        assertTrue(draft.isValid)
    }

    @Test
    fun extraInstructionsLengthIsValidated() {
        val draft = SettingsDraft.from(AppSettings()).copy(
            extraInstructions = "x".repeat(SettingsLimits.MAX_EXTRA_INSTRUCTIONS_LENGTH + 1),
        )
        assertFalse(draft.isValid)
        assertNotNull(draft.errors[SettingsField.EXTRA_INSTRUCTIONS])
    }

    @Test
    fun ratioAndThemeArePreserved() {
        val draft = SettingsDraft.from(AppSettings()).copy(autoCompactRatio = 0.65f, themeMode = ThemeMode.LIGHT)
        val settings = draft.toSettings()
        assertEquals(0.65, settings?.autoCompactRatio ?: 0.0, 0.0001)
        assertEquals(ThemeMode.LIGHT, settings?.themeMode)
    }
}
