package com.mini.pi.ui.platform

import org.junit.Assert.assertEquals
import org.junit.Test

class BackActionTest {

    @Test
    fun confirmationVisibleSwallowsBackOnEveryRoute() {
        assertEquals(BackAction.SWALLOW, backAction(confirmationVisible = true, drawerOpen = false, onSettings = false, isConfigured = true))
        assertEquals(BackAction.SWALLOW, backAction(confirmationVisible = true, drawerOpen = false, onSettings = true, isConfigured = true))
        assertEquals(BackAction.SWALLOW, backAction(confirmationVisible = true, drawerOpen = false, onSettings = true, isConfigured = false))
        assertEquals(BackAction.SWALLOW, backAction(confirmationVisible = true, drawerOpen = true, onSettings = false, isConfigured = true))
    }

    @Test
    fun openDrawerClosesBeforeLeavingChat() {
        assertEquals(BackAction.CLOSE_DRAWER, backAction(confirmationVisible = false, drawerOpen = true, onSettings = false, isConfigured = true))
        assertEquals(BackAction.CLOSE_DRAWER, backAction(confirmationVisible = false, drawerOpen = true, onSettings = false, isConfigured = false))
    }

    @Test
    fun configuredSettingsReturnsToChat() {
        assertEquals(BackAction.BACK_TO_CHAT, backAction(confirmationVisible = false, drawerOpen = false, onSettings = true, isConfigured = true))
    }

    @Test
    fun unconfiguredSettingsExitsApp() {
        assertEquals(BackAction.EXIT_APP, backAction(confirmationVisible = false, drawerOpen = false, onSettings = true, isConfigured = false))
    }

    @Test
    fun configuredChatExitsApp() {
        assertEquals(BackAction.EXIT_APP, backAction(confirmationVisible = false, drawerOpen = false, onSettings = false, isConfigured = true))
    }

    @Test
    fun unconfiguredChatExitsApp() {
        assertEquals(BackAction.EXIT_APP, backAction(confirmationVisible = false, drawerOpen = false, onSettings = false, isConfigured = false))
    }
}
