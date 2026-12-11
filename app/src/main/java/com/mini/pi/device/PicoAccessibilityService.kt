package com.mini.pi.device

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class PicoAccessibilityService : AccessibilityService() {
    private val serviceId: String = "${javaClass.name}@${System.identityHashCode(this)}"

    override fun onServiceConnected() {
        AccessibilityTuning.apply(this)
        connectionState.connect(serviceId)
    }

    override fun onInterrupt() {
        connectionState.disconnect(serviceId)
    }

    override fun onDestroy() {
        connectionState.disconnect(serviceId)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    companion object {
        val connectionState: AccessibilityConnectionState = AccessibilityConnectionState()
    }
}
