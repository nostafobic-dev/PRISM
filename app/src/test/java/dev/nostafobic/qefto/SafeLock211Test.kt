package dev.nostafobic.qefto

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.SafeLock
import dev.nostafobic.qefto.cloud.SafePhase
import dev.nostafobic.qefto.cloud.close
import dev.nostafobic.qefto.cloud.forgetSafe
import dev.nostafobic.qefto.cloud.openRememberedSafe
import dev.nostafobic.qefto.cloud.safeFingerprint
import dev.nostafobic.qefto.cloud.safeRemembered
import dev.nostafobic.qefto.cloud.safeScreenLock
import dev.nostafobic.qefto.cloud.setSafeFingerprint
import dev.nostafobic.qefto.cloud.setSafeScreenLock
import dev.nostafobic.qefto.cloud.setStrict
import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.QeftoLang
import dev.nostafobic.qefto.ui.shell.QeftoPage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBiometricManager

private fun Context.screenLocked(on: Boolean) = shadowOf(getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(on)
private fun Context.fingerprint(on: Boolean) =
    Shadow.extract<ShadowBiometricManager>(getSystemService(BiometricManager::class.java)).setCanAuthenticate(on)
private fun freshCloud(context: Context) {
    Cloud.live().forEach { Cloud.forget(it.accountId)?.close() }
    CloudAccounts.resetForTest(context)
}

/**
 * 2.1.1 (the owner: "the safe only allows phone's fingerprint, it doesn't allow typing password/pin/pattern", N-401): the
 * phone's screen lock may open the Safe once its switch is on, which it isn't at first.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SafeLock211Test {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val cloud get() = Cloud.of(context, CloudAccounts.FIRST)

    @Before fun before() = freshCloud(context)
    @After fun after() = freshCloud(context)

    @Test fun theScreenLockIsOffUntilThePersonTurnsItOn() {
        cloud.secrets.putPlain(Cloud.SAFE_KEY, "sealed")
        assertFalse(cloud.safeScreenLock)
        assertFalse("a kept key alone opens nothing", cloud.safeRemembered)
        cloud.setSafeScreenLock(true)
        assertTrue(cloud.safeScreenLock); assertTrue(cloud.safeRemembered)
        assertFalse("the fingerprint is its own switch", cloud.safeFingerprint)
        cloud.setSafeScreenLock(false)
        assertFalse(cloud.safeRemembered)
        assertNull("no way in left on this phone, so no key either", cloud.secrets.plain(Cloud.SAFE_KEY))
    }

    @Test fun eachSwitchKeepsTheKeyTheOtherOneNeeds() {
        cloud.secrets.putPlain(Cloud.SAFE_KEY, "sealed")
        cloud.setSafeFingerprint(true); cloud.setSafeScreenLock(true)
        cloud.setSafeFingerprint(false)
        assertFalse(cloud.safeFingerprint); assertTrue(cloud.safeRemembered)
        cloud.setSafeFingerprint(true); cloud.setSafeScreenLock(false)
        assertTrue(cloud.safeFingerprint); assertTrue(cloud.safeRemembered)
        cloud.setSafeFingerprint(false)
        assertNull(cloud.secrets.plain(Cloud.SAFE_KEY))
    }

    @Test fun askForBothLeavesNoRoomForTheScreenLock() {
        cloud.secrets.putPlain(Cloud.SAFE_KEY, "sealed")
        cloud.setSafeFingerprint(true); cloud.setSafeScreenLock(true)
        cloud.setStrict(true)
        assertFalse(cloud.safeScreenLock); assertFalse(cloud.safeRemembered)
        cloud.setSafeScreenLock(true)
        assertFalse("not while both are asked for", cloud.safeScreenLock)
        cloud.setStrict(false)
        assertFalse("and it doesn't come back by itself", cloud.safeScreenLock)
    }

    @Test fun aForgottenSafeForgetsTheSwitch() {
        cloud.secrets.putPlain(Cloud.SAFE_KEY, "sealed"); cloud.setSafeScreenLock(true)
        cloud.forgetSafe()
        assertFalse(cloud.safeScreenLock); assertNull(cloud.secrets.plain(Cloud.SAFE_SCREEN_LOCK))
    }

    @Test fun androidIsAskedOnlyForWhatIsTurnedOnAndThere() {
        context.screenLocked(true); context.fingerprint(true)
        assertEquals(0, SafeLock.waysIn(context, finger = false, screenLock = false))
        assertEquals(BIOMETRIC_STRONG, SafeLock.waysIn(context, finger = true, screenLock = false))
        assertEquals(DEVICE_CREDENTIAL, SafeLock.waysIn(context, finger = false, screenLock = true))
        assertEquals(BIOMETRIC_STRONG or DEVICE_CREDENTIAL, SafeLock.waysIn(context, finger = true, screenLock = true))
        context.fingerprint(false)
        assertEquals(DEVICE_CREDENTIAL, SafeLock.waysIn(context, finger = true, screenLock = true))
    }

    /** The app lock opens by itself on a phone without a screen lock. The Safe never may. */
    @Test fun aPhoneWithoutAScreenLockNeverOpensTheSafe() {
        context.screenLocked(false); context.fingerprint(false)
        var answer: ByteArray? = byteArrayOf(1)
        SafeLock.openKept(context, cloud.place, "kept1:${BIOMETRIC_STRONG or DEVICE_CREDENTIAL}:AAAA", finger = true, screenLock = true, other = "Use PIN", lost = {}) { key, _ -> answer = key }
        assertNull(answer)
        cloud.secrets.putPlain(Cloud.SAFE_KEY, "sealed"); cloud.setSafeScreenLock(true)
        cloud.openRememberedSafe(context)
        assertTrue(cloud.safeState.value !is SafePhase.Open)
        var app: Boolean? = null
        SafeLock.confirm(context) { ok, _ -> app = ok }
        assertEquals("the app lock's check, as before", true, app)
    }
}

/** The switch in the Safe's settings and the phone's key beside the PIN pad (app/build/screenshots/list211-safe-*.png). */
class SafeLock211ShotsTest : List211Pages() {
    private val cloud get() = Cloud.of(context, CloudAccounts.FIRST)

    @Before fun fresh() { freshCloud(context); context.screenLocked(true); cloud.secrets.putPlain(Cloud.SAFE_KEY, "sealed") }
    @After fun away() { freshCloud(context); QeftoLang.set(compose.activity, Lang.English) }

    private fun toggle(at: Int) { compose.onAllNodes(isToggleable())[at].performSemanticsAction(SemanticsActions.OnClick); settle(1_200) }

    @Test fun theSwitch() {
        context.fingerprint(true)
        page { SafeSettingsDialog(cloud) {} }
        assertTrue(shows("Unlock with the phone's screen lock")); assertTrue(shows("Anyone who knows it can open the Safe."))
        assertFalse(cloud.safeScreenLock)
        shoot("safe-settings-off", all = true)
        toggle(1); assertTrue(cloud.safeScreenLock); assertFalse(cloud.safeFingerprint)
        toggle(0); assertTrue(cloud.safeFingerprint); assertTrue(shows("Ask for both"))
        shoot("safe-settings-on", all = true)
    }

    @Test fun aPhoneWithoutAFingerprintHasTheSwitchToo() {
        context.fingerprint(false)
        page(look = "light") { SafeSettingsDialog(cloud) {} }
        assertTrue(shows("Fingerprint unlock needs a fingerprint"))
        toggle(0); assertTrue(cloud.safeScreenLock)
        assertFalse("the Safe no longer asks only for its PIN", shows("Until then the Safe asks"))
        shoot("safe-settings-no-finger", all = true)
    }

    @Test fun ask_for_both_folds_the_switch_away() {
        context.fingerprint(true)
        cloud.setSafeFingerprint(true); cloud.setStrict(true); cloud.secrets.putPlain(Cloud.SAFE_BIO, "sealed")
        page { SafeSettingsDialog(cloud) {} }
        assertTrue(shows("Ask for both")); assertFalse(shows("Unlock with the phone's screen lock"))
    }

    private fun locked(finger: Boolean) {
        context.fingerprint(finger); if (finger) cloud.setSafeFingerprint(true)
        cloud.setSafeScreenLock(true)
        // An error on the page: nothing is asked for by itself, so the page can be looked at.
        page(scroll = false) { QeftoPage { SafeGate(cloud, SafePhase.Locked("That PIN doesn't open the Safe.")) } }
        if (!shows("Use password instead")) tap(hasText("Use PIN instead"))
    }
    @Test fun thePhonesKeyBesideThePad() { locked(false); shoot("safe-gate-phone") }
    @Test fun theFingerprintStaysTheKeyWithBoth() { locked(true); shoot("safe-gate-both") }

    @Test fun inBangla() {
        context.fingerprint(true)
        QeftoLang.set(compose.activity, Lang.Bangla)
        page { SafeSettingsDialog(cloud) {} }
        toggle(1); assertTrue(shows("ফোনের স্ক্রিন লক দিয়ে খুলুন"))
        shoot("safe-settings-bangla", all = true)
    }
}
