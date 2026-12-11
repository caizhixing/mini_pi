package com.mini.pi.device

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.mini.pi.shared.device.Capability
import com.mini.pi.shared.device.CapabilityProbe
import com.mini.pi.shared.device.CapabilityState
import com.mini.pi.shared.device.CapabilityStatus

interface CapabilitySources {
    fun notificationsGranted(): Boolean
    fun notificationsEnabled(): Boolean
    fun notificationListenerEnabled(): Boolean
    fun overlayGranted(): Boolean
    fun writeSettingsGranted(): Boolean
    fun installGranted(): Boolean
    fun appQueryGranted(): Boolean
    fun workspaceGranted(): Boolean
    fun safGranted(): Boolean
}

class PlatformCapabilityProbe(
    private val sources: CapabilitySources,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
) : CapabilityProbe {
    override fun probe(): List<CapabilityState> = listOf(
        stateOf(Capability.POST_NOTIFICATIONS) { notificationsState() },
        stateOf(Capability.NOTIFICATION_LISTENER) {
            grantState(Capability.NOTIFICATION_LISTENER, sources.notificationListenerEnabled())
        },
        stateOf(Capability.OVERLAY) { grantState(Capability.OVERLAY, sources.overlayGranted()) },
        stateOf(Capability.WRITE_SETTINGS) {
            grantState(Capability.WRITE_SETTINGS, sources.writeSettingsGranted())
        },
        stateOf(Capability.INSTALL_PACKAGES) { installState() },
        stateOf(Capability.APP_QUERY) { grantState(Capability.APP_QUERY, sources.appQueryGranted()) },
        stateOf(Capability.WORKSPACE) {
            grantState(Capability.WORKSPACE, sources.workspaceGranted())
        },
        stateOf(Capability.SAF_TREE) { grantState(Capability.SAF_TREE, sources.safGranted()) },
    )

    private fun notificationsState(): CapabilityState {
        val enabled = sources.notificationsEnabled()
        if (sdkInt < Build.VERSION_CODES.TIRAMISU) {
            return CapabilityState(
                capability = Capability.POST_NOTIFICATIONS,
                status = CapabilityStatus.GRANTED,
                effective = enabled,
                detail = if (enabled) null else "通知已在系统设置中关闭",
            )
        }
        val granted = sources.notificationsGranted()
        return when {
            !granted -> CapabilityState(
                capability = Capability.POST_NOTIFICATIONS,
                status = CapabilityStatus.DENIED,
                effective = false,
                detail = "通知权限未授予",
            )

            !enabled -> CapabilityState(
                capability = Capability.POST_NOTIFICATIONS,
                status = CapabilityStatus.GRANTED,
                effective = false,
                detail = "通知权限已授予，但通知已在系统设置中关闭",
            )

            else -> CapabilityState(
                capability = Capability.POST_NOTIFICATIONS,
                status = CapabilityStatus.GRANTED,
                effective = true,
            )
        }
    }

    private fun installState(): CapabilityState {
        if (sdkInt < Build.VERSION_CODES.O) {
            return CapabilityState(
                capability = Capability.INSTALL_PACKAGES,
                status = CapabilityStatus.NOT_APPLICABLE,
                effective = true,
                detail = "系统未引入按应用安装来源授权",
            )
        }
        return grantState(Capability.INSTALL_PACKAGES, sources.installGranted())
    }

    private fun stateOf(capability: Capability, block: () -> CapabilityState): CapabilityState = try {
        block()
    } catch (_: Exception) {
        CapabilityState(capability = capability, status = CapabilityStatus.MISSING, effective = false)
    }

    private fun grantState(capability: Capability, granted: Boolean): CapabilityState =
        CapabilityState(
            capability = capability,
            status = if (granted) CapabilityStatus.GRANTED else CapabilityStatus.MISSING,
            effective = granted,
        )
}

class AndroidCapabilitySources(context: Context) : CapabilitySources {
    private val appContext = context.applicationContext

    override fun notificationsGranted(): Boolean = hasNotificationPermission(appContext)

    override fun notificationsEnabled(): Boolean = safe(true) {
        NotificationManagerCompat.from(appContext).areNotificationsEnabled()
    }

    override fun notificationListenerEnabled(): Boolean = safe(false) {
        val enabled = Settings.Secure.getString(appContext.contentResolver, ENABLED_LISTENERS_KEY).orEmpty()
        enabled.split(':').any { entry ->
            val component = ComponentName.unflattenFromString(entry.trim()) ?: return@any false
            component.packageName == appContext.packageName
        }
    }

    override fun overlayGranted(): Boolean = safe(false) { Settings.canDrawOverlays(appContext) }

    override fun writeSettingsGranted(): Boolean = safe(false) { Settings.System.canWrite(appContext) }

    override fun installGranted(): Boolean = safe(false) { appContext.packageManager.canRequestPackageInstalls() }

    override fun appQueryGranted(): Boolean = safe(false) {
        @Suppress("DEPRECATION")
        val info = appContext.packageManager.getPackageInfo(appContext.packageName, PackageManager.GET_PERMISSIONS)
        info.requestedPermissions?.contains(Manifest.permission.QUERY_ALL_PACKAGES) == true
    }

    override fun workspaceGranted(): Boolean = true

    override fun safGranted(): Boolean = safe(false) {
        appContext.contentResolver.persistedUriPermissions.any { permission ->
            permission.isReadPermission &&
                permission.isWritePermission &&
                DocumentsContract.isTreeUri(permission.uri)
        }
    }

    private inline fun safe(default: Boolean, block: () -> Boolean): Boolean = try {
        block()
    } catch (_: Exception) {
        default
    }

    private companion object {
        const val ENABLED_LISTENERS_KEY = "enabled_notification_listeners"
    }
}
