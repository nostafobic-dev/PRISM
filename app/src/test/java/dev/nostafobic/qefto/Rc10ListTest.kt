package dev.nostafobic.qefto

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.close
import dev.nostafobic.qefto.cloud.safeFingerprint
import dev.nostafobic.qefto.cloud.safeRemembered
import dev.nostafobic.qefto.cloud.setSafeFingerprint
import dev.nostafobic.qefto.cloud.setStrict
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The owner's list after rc10, part 1 (NEXT_SESSION › 2.1.0 rc10 list plan): "after I open the safe, the fingerprint
 * unlock option automatically turned on. Keep it off by default. Let the user decide." (You no longer coming back
 * after a theme change: Rc3List6Test; the zoomed picture's swipe: Rc10ViewerTest.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Rc10ListTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun fresh() {
        Cloud.live().forEach { Cloud.forget(it.accountId)?.close() }
        CloudAccounts.resetForTest(context)
    }

    @Before fun before() = fresh()
    @After fun after() = fresh()

    @Test fun fingerprintUnlockIsOffUntilThePersonTurnsItOn() {
        val cloud = Cloud.of(context, CloudAccounts.FIRST)
        // Up to rc10 every unlock kept the Safe's key unless fingerprint unlock had been turned off: that wasn't a choice.
        cloud.secrets.putPlain(Cloud.SAFE_KEY, "sealed")
        assertFalse("off until turned on", cloud.safeFingerprint)
        assertFalse("the kept key doesn't open the Safe", cloud.safeRemembered)
        // Turned on in the Safe's settings (the Safe open, so its key is kept).
        cloud.setSafeFingerprint(true)
        assertEquals("1", cloud.secrets.plain(Cloud.SAFE_FINGER_ON))
        assertTrue(cloud.safeFingerprint)
        assertTrue(cloud.safeRemembered)
        // And off again: every key on this phone forgotten.
        cloud.setSafeFingerprint(false)
        assertFalse(cloud.safeFingerprint)
        assertFalse(cloud.safeRemembered)
        assertNull(cloud.secrets.plain(Cloud.SAFE_KEY))
    }

    @Test fun askForBothWasAChoiceAndStaysOn() {
        val cloud = Cloud.of(context, CloudAccounts.FIRST)
        // A phone from before 2.1.0 with "Ask for both" on: the fingerprint key and the strict mark, no new mark yet.
        cloud.secrets.putPlain(Cloud.SAFE_BIO, "sealed")
        cloud.secrets.putPlain(Cloud.SAFE_STRICT, "1")
        assertTrue(cloud.safeFingerprint)
        // Turning "Ask for both" off keeps fingerprint unlock on, now as a saved choice.
        cloud.setStrict(false)
        assertEquals("1", cloud.secrets.plain(Cloud.SAFE_FINGER_ON))
        assertTrue(cloud.safeFingerprint)
    }
}
