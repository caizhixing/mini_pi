package com.mini.pi.device

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Test

class AccessibilityTreeProbeTest {
    @Test
    fun nodeCount() {
        assertEquals(7, AccessibilityTreeProbe(FakeNodeSource(connected = true) { 7 }).nodeCount())
    }

    @Test
    fun emptyTreeCountsZero() {
        assertEquals(0, AccessibilityTreeProbe(FakeNodeSource(connected = true) { 0 }).nodeCount())
    }

    @Test
    fun unreadableRootCountsZero() {
        assertEquals(0, AccessibilityTreeProbe(FakeNodeSource(connected = true) { null }).nodeCount())
    }

    @Test
    fun disconnectedSourceCountsNothing() {
        assertEquals(0, AccessibilityTreeProbe(FakeNodeSource(connected = false) { 7 }).nodeCount())
    }

    private class FakeNodeSource(connected: Boolean, private val rootCount: () -> Int?) : UiNodeSource {
        override val connected: StateFlow<Boolean> = MutableStateFlow(connected)

        override fun countNodes(): Int {
            val count = rootCount() ?: return 0
            return if (connected.value) count else 0
        }
    }
}
