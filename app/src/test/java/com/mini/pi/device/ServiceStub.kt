package com.mini.pi.device

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

internal class ServiceStub : AccessibilityService() {
    override fun onServiceConnected() = Unit

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
}
