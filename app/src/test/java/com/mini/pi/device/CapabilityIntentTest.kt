package com.mini.pi.device

import android.content.Intent
import android.provider.Settings
import com.mini.pi.shared.device.Capability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CapabilityIntentTest {
    @Test
    fun targets() {
        assertTarget(
            capability = Capability.ACCESSIBILITY_OBSERVE,
            action = Settings.ACTION_ACCESSIBILITY_SETTINGS,
        )
        assertTarget(
            capability = Capability.ACCESSIBILITY_ACT,
            action = Settings.ACTION_ACCESSIBILITY_SETTINGS,
        )
        assertTarget(
            capability = Capability.POST_NOTIFICATIONS,
            action = Settings.ACTION_APP_NOTIFICATION_SETTINGS,
            packageExtra = PACKAGE,
            sdkInt = 33,
        )
        assertTarget(
            capability = Capability.POST_NOTIFICATIONS,
            action = Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            data = PACKAGE_URI,
            sdkInt = 25,
        )
        assertTarget(
            capability = Capability.NOTIFICATION_LISTENER,
            action = Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
        )
        assertTarget(
            capability = Capability.OVERLAY,
            action = Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            data = PACKAGE_URI,
        )
        assertTarget(
            capability = Capability.WRITE_SETTINGS,
            action = Settings.ACTION_MANAGE_WRITE_SETTINGS,
            data = PACKAGE_URI,
        )
        assertTarget(
            capability = Capability.INSTALL_PACKAGES,
            action = Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            data = PACKAGE_URI,
            sdkInt = 33,
        )
        assertTarget(
            capability = Capability.SAF_TREE,
            action = Intent.ACTION_OPEN_DOCUMENT_TREE,
        )
        assertTarget(capability = Capability.APP_QUERY, action = null)
        assertTarget(capability = Capability.WORKSPACE, action = null)
    }

    @Test
    fun installTargetRequiresApi26() {
        assertNull(CapabilityIntent.targetFor(Capability.INSTALL_PACKAGES, PACKAGE, sdkInt = 25))
    }

    @Test
    fun capabilitiesWithoutSettingsPageReturnNull() {
        assertEquals(2, Capability.entries.count { CapabilityIntent.targetFor(it, PACKAGE, 33) == null })
        assertEquals(3, Capability.entries.count { CapabilityIntent.targetFor(it, PACKAGE, 25) == null })
    }

    private fun assertTarget(
        capability: Capability,
        action: String?,
        data: String? = null,
        packageExtra: String? = null,
        sdkInt: Int = 33,
    ) {
        val target = CapabilityIntent.targetFor(capability, PACKAGE, sdkInt)
        assertEquals(action, target?.action)
        assertEquals(data, target?.data)
        assertEquals(packageExtra, target?.packageExtra)
    }

    private companion object {
        const val PACKAGE = "com.mini.pi"
        const val PACKAGE_URI = "package:com.mini.pi"
    }
}
