package com.mini.pi.device

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 只覆盖 [AccessibilityServiceLifecycle] 的接线；[PicoAccessibilityService] 的覆写是 protected
 * 且不能降低可见性，`AccessibilityService` 在 JVM 里又不可实例化，因此生产覆写的转发
 * 只能在真机上验证（`ServiceCallbackProbe` 这类子类方案无法替换 Service 的 companion lifecycle）。
 */
class PicoAccessibilityServiceTest {
    @Test
    fun connectMarksConnectedAfterTuning() {
        val connectionState = AccessibilityConnectionState()
        val seen = mutableListOf<Boolean>()
        val lifecycle = AccessibilityServiceLifecycle(connectionState) { seen += connectionState.isConnected }
        val service = ServiceStub()

        lifecycle.onServiceConnected(service)

        assertFalse(seen.single())
        assertTrue(connectionState.isConnected)
    }

    @Test
    fun interruptMarksDisconnected() {
        val connectionState = AccessibilityConnectionState()
        val lifecycle = AccessibilityServiceLifecycle(connectionState) { }
        val service = ServiceStub()
        lifecycle.onServiceConnected(service)

        lifecycle.onInterrupt(service)

        assertFalse(connectionState.isConnected)
    }

    @Test
    fun destroyMarksDisconnected() {
        val connectionState = AccessibilityConnectionState()
        val lifecycle = AccessibilityServiceLifecycle(connectionState) { }
        val service = ServiceStub()
        lifecycle.onServiceConnected(service)

        lifecycle.onDestroy(service)

        assertFalse(connectionState.isConnected)
    }
}

