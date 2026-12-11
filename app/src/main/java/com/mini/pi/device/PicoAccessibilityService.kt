package com.mini.pi.device

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * 生命周期接线集中在 [AccessibilityServiceLifecycle]，这里只转发：Android 的
 * `AccessibilityService` 在 JVM 单测里无法直接实例化，行为覆盖放在纯逻辑类上。
 */
class PicoAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        lifecycle.onServiceConnected(this)
    }

    override fun onInterrupt() {
        lifecycle.onInterrupt(this)
    }

    override fun onDestroy() {
        lifecycle.onDestroy(this)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    companion object {
        val connectionState: AccessibilityConnectionState = AccessibilityConnectionState()

        internal val lifecycle: AccessibilityServiceLifecycle = AccessibilityServiceLifecycle(
            connectionState = connectionState,
            tuneServiceInfo = { AccessibilityTuning.apply(it) },
        )
    }
}