package com.mini.pi.device

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.pm.ResolveInfo
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus


/**
 * 在系统设置里被勾选（且该 Service 被启用）才算 `GRANTED`；"服务声明存在但未启用"
 * 对用户只是可申请缺失，冒用 `DENIED` 会让能力中心把它误显示成被用户拒绝。
 * `:shared` 的 `CapabilityProbe` 已由 e8e5efd 删除（随 V3-02 一起回来），暂用直接签名。
 */
class AccessibilityCapabilityProbe(
    private val enabledSource: AccessibilityEnabledSource,
    private val connectionState: AccessibilityConnectionState,
) {
    fun probe(): List<CapabilityState> {
        val enabled = enabledSource.isPicoServiceEnabled()
        val status = if (enabled) CapabilityStatus.GRANTED else CapabilityStatus.MISSING
        val effective = enabled && connectionState.isConnected
        return ACCESSIBILITY_CAPABILITIES.map { capability ->
            CapabilityState(capability = capability, status = status, effective = effective)
        }
    }

    private companion object {
        val ACCESSIBILITY_CAPABILITIES: List<Capability> =
            listOf(Capability.ACCESSIBILITY_OBSERVE, Capability.ACCESSIBILITY_ACT)
    }
}

fun interface AccessibilityEnabledSource {
    fun isPicoServiceEnabled(): Boolean
}

/**
 * `getEnabledAccessibilityServiceList` 在部分厂商 ROM 上只返回系统框架自带服务，且只在
 * 系统广播后刷新、不反映刚拨的开关，所以读两处：列表（权威）或
 * `ENABLED_ACCESSIBILITY_SERVICES` 字符串（实时兜底，匹配限本包前缀避免误判）。
 */
class SettingsAccessibilityEnabledSource(context: Context) : AccessibilityEnabledSource {
    private val appContext = context.applicationContext

    override fun isPicoServiceEnabled(): Boolean =
        isEnabledInManager() || isEnabledInSecureSettings()

    private fun isEnabledInManager(): Boolean {
        val manager = appContext.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val enabled = manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        return enabled.any { resolvesToPico(it.resolveInfo) }
    }

    private fun isEnabledInSecureSettings(): Boolean {
        val raw = readSecureString(ENABLED_SERVICES_KEY) ?: return false
        return raw.split(':').any { it.trim().replace('/', '.') == FLATTENED_COMPONENT }
    }

    private fun resolvesToPico(info: ResolveInfo?): Boolean {
        val serviceInfo = info?.serviceInfo ?: return false
        val packageName = serviceInfo.packageName ?: return false
        if (packageName != appContext.packageName) return false
        return serviceInfo.name == FULL_SERVICE_NAME
    }

    private fun readSecureString(key: String): String? = try {
        Settings.Secure.getString(appContext.contentResolver, key)
    } catch (securityException: SecurityException) {
        null
    }

    private companion object {
        const val ENABLED_SERVICES_KEY = "enabled_accessibility_services"
        const val FULL_SERVICE_NAME = "com.mini.pi.device.PicoAccessibilityService"
        const val FLATTENED_COMPONENT = "com.mini.pi/com.mini.pi.device.PicoAccessibilityService"
    }
}
