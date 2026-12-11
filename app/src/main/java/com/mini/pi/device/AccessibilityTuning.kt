package com.mini.pi.device

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityEvent

object AccessibilityTuning {
    const val DEFAULT_NOTIFICATION_TIMEOUT_MS: Int = 100

    fun apply(service: AccessibilityService) {
        val info = service.serviceInfo ?: return
        info.eventTypes = EVENT_TYPES
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
        info.notificationTimeout = DEFAULT_NOTIFICATION_TIMEOUT_MS.toLong()
        info.flags = ACCESSIBILITY_FLAGS
        service.serviceInfo = info
    }

    private val EVENT_TYPES: Int = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
        AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED

    private val ACCESSIBILITY_FLAGS: Int = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
        AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
}
