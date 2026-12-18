package dev.nostafobic.prism

import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The permissions PRISM's features need are declared, and the ones it gave up stay gone. Robolectric doesn't
 * enforce permissions, so without this a missing one only shows up on a phone (beta11: the Safe closed PRISM because
 * USE_BIOMETRIC wasn't declared).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ManifestPermissionsTest {
    private val requested: Set<String> by lazy {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toSet()
    }

    @Test fun featuresHaveTheirPermissions() {
        val needed = mapOf(
            "android.permission.USE_BIOMETRIC" to "Safe fingerprint unlock, the Safe's screen-lock check and the app lock",
            "android.permission.INTERNET" to "downloads, the hub, Cloud",
            "android.permission.POST_NOTIFICATIONS" to "progress notifications",
            "android.permission.POST_PROMOTED_NOTIFICATIONS" to "Android 16 Live Updates for transfers (rc4, owner's choice, N-251)",
            "android.permission.REQUEST_INSTALL_PACKAGES" to "the app installer",
            "android.permission.RECORD_AUDIO" to "sharing app sound with the screen",
            "android.permission.WAKE_LOCK" to "long transfers",
            "android.permission.CAMERA" to "the live QR scanner (beta68, the owner's choice over beta11's camera-app photo)",
            "android.permission.CHANGE_WIFI_MULTICAST_STATE" to "the hub's name, qefto.local (2.0.1 part 4, the owner's choice)",
        )
        for ((permission, why) in needed) assertTrue("$permission is missing ($why)", permission in requested)
    }

    @Test fun droppedPermissionsStayDropped() {
        // Wi-Fi Direct left in beta11. (The camera came back in beta68 for the live QR scanner, at the owner's request.)
        for (permission in listOf("android.permission.NEARBY_WIFI_DEVICES", "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION")) {
            assertTrue("$permission must not be requested", permission !in requested)
        }
    }
}
