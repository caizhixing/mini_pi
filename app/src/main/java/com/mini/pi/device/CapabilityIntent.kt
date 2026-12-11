package com.mini.pi.device

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.mini.pi.shared.device.Capability

data class CapabilitySettingsTarget(
    val action: String,
    val data: String? = null,
    val packageExtra: String? = null,
)

object CapabilityIntent {
    fun targetFor(
        capability: Capability,
        packageName: String,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): CapabilitySettingsTarget? = when (capability) {
        Capability.ACCESSIBILITY_OBSERVE,
        Capability.ACCESSIBILITY_ACT,
        -> CapabilitySettingsTarget(action = Settings.ACTION_ACCESSIBILITY_SETTINGS)

        Capability.POST_NOTIFICATIONS -> if (sdkInt >= Build.VERSION_CODES.O) {
            CapabilitySettingsTarget(
                action = Settings.ACTION_APP_NOTIFICATION_SETTINGS,
                packageExtra = packageName,
            )
        } else {
            CapabilitySettingsTarget(
                action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                data = packageUri(packageName),
            )
        }

        Capability.NOTIFICATION_LISTENER -> CapabilitySettingsTarget(
            action = Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
        )

        Capability.OVERLAY -> CapabilitySettingsTarget(
            action = Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            data = packageUri(packageName),
        )

        Capability.WRITE_SETTINGS -> CapabilitySettingsTarget(
            action = Settings.ACTION_MANAGE_WRITE_SETTINGS,
            data = packageUri(packageName),
        )

        Capability.INSTALL_PACKAGES -> if (sdkInt >= Build.VERSION_CODES.O) {
            CapabilitySettingsTarget(
                action = Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                data = packageUri(packageName),
            )
        } else {
            null
        }

        Capability.SAF_TREE -> CapabilitySettingsTarget(action = Intent.ACTION_OPEN_DOCUMENT_TREE)

        Capability.APP_QUERY,
        Capability.WORKSPACE,
        -> null
    }

    fun intentFor(
        capability: Capability,
        packageName: String,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): Intent? = targetFor(capability, packageName, sdkInt)?.toIntent()

    fun fallbackIntent(packageName: String): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse(packageUri(packageName)))

    private fun CapabilitySettingsTarget.toIntent(): Intent {
        val intent = Intent(action)
        data?.let { intent.data = Uri.parse(it) }
        packageExtra?.let { intent.putExtra(Settings.EXTRA_APP_PACKAGE, it) }
        return intent
    }

    private fun packageUri(packageName: String): String = "package:$packageName"
}
