package com.mini.pi.ui.session

import com.mini.pi.core.SessionSummary
import com.mini.pi.ui.platform.SessionTimeGroup
import com.mini.pi.ui.platform.currentEpochMillis
import com.mini.pi.ui.platform.sessionTimeGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionListTest {

    private fun session(id: String, createdAt: Long): SessionSummary = SessionSummary(
        id = id,
        filePath = "sessions/$id.jsonl",
        createdAt = createdAt,
        model = "deepseek-chat",
        cwd = "E:/demo",
        messageCount = 2,
        title = "会话 $id",
    )

    @Test
    fun sessionsAreGroupedByDayFromNewestToOldest() {
        val now = currentEpochMillis()
        val sessions = listOf(
            session("older", now - 3 * DAY_MILLIS),
            session("today", now - 60_000L),
            session("yesterday", now - DAY_MILLIS - 60_000L),
        )
        val entries = groupSessions(sessions, now)
        assertEquals(listOf("今天", "昨天", "更早"), entries.filterIsInstance<SessionListEntry.Group>().map { it.group.label })
        assertEquals(listOf("today", "yesterday", "older"), entries.filterIsInstance<SessionListEntry.SessionEntry>().map { it.session.id })
    }

    @Test
    fun sessionsAreSortedByCreationTimeDescending() {
        val now = currentEpochMillis()
        val entries = groupSessions(
            listOf(session("a", now - 3 * 60_000L), session("b", now - 60_000L)),
            now,
        )
        assertEquals(listOf("b", "a"), entries.filterIsInstance<SessionListEntry.SessionEntry>().map { it.session.id })
    }

    @Test
    fun groupLabelsReflectDayDistance() {
        val now = currentEpochMillis()
        assertEquals(SessionTimeGroup.TODAY, sessionTimeGroup(now - 60_000L, now))
        assertEquals(SessionTimeGroup.YESTERDAY, sessionTimeGroup(now - DAY_MILLIS - 60_000L, now))
        assertEquals(SessionTimeGroup.EARLIER, sessionTimeGroup(now - 3 * DAY_MILLIS, now))
    }

    @Test
    fun rowVisualHighlightsSelectedSession() {
        val colors = com.mini.pi.ui.theme.MiniPiColorTokens.Dark
        val selected = sessionRowVisual(selected = true, hovered = false, colors = colors)
        assertTrue(selected.showSelectionBar)
        assertEquals(colors.accentMuted, selected.background)

        val hovered = sessionRowVisual(selected = false, hovered = true, colors = colors)
        assertFalse(hovered.showSelectionBar)
        assertEquals(colors.surfaceMuted, hovered.background)

        val idle = sessionRowVisual(selected = false, hovered = false, colors = colors)
        assertEquals(colors.surface, idle.background)
    }

    private companion object {
        const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    }
}
