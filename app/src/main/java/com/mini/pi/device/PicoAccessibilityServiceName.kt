package com.mini.pi.device

/**
 * Service 全名解析出的扁平组件名，Manifest 里 Service 类名以 `.` 开头相对包名解析，
 * 改名会同时断掉系统设置里已勾选的 `ENABLED_ACCESSIBILITY_SERVICES` 记录。
 */
internal object PicoAccessibilityServiceName {
    const val FULL: String = "com.mini.pi.device.PicoAccessibilityService"
    const val FLATTENED: String = "com.mini.pi/com.mini.pi.device.PicoAccessibilityService"
}
