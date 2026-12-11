package com.mini.pi.device

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * 生命周期接线集中在 [AccessibilityServiceLifecycle]：这里每个覆写体只允许一条调用表达式，
 * `onDestroy` 也不额外调 `super`（`Service.onDestroy` 在 JVM 单测里是未 mock 的空方法，
 * 调用只会抛 RuntimeException 而没有任何实际工作）。`ServiceWiringTest` 按源码文本守着这
 * 三条转发，防止覆写被改成空实现而断开路径无测试覆盖。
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


