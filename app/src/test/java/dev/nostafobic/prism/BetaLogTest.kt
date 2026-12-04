package dev.nostafobic.prism

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The beta log (beta15): kept on test builds, off on request, cleared, and shared as one file. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BetaLogTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun start() { PrismLog.init(context); PrismLog.setEnabled(context, true); PrismLog.clear() }
    @After fun stop() { PrismLog.setEnabled(context, true); PrismLog.clear() }

    @Test fun testBuildsKeepALogThatCanBeTurnedOffAndCleared() {
        assertTrue("debug and optimized builds have the beta log", PrismLog.available)
        PrismLog.i("cloud", "Opening the cloud · channel known: true")
        PrismLog.w("tdlib", "GetMessage failed: 404 Not Found", IllegalStateException("boom"))
        val text = PrismLog.tail()
        assertTrue(text.contains("I/cloud") && text.contains("Opening the cloud"))
        assertTrue("errors keep their stack trace", text.contains("W/tdlib") && text.contains("IllegalStateException: boom"))
        assertTrue(PrismLog.size() > 0)

        PrismLog.setEnabled(context, false)
        PrismLog.i("cloud", "not written while off")
        assertFalse(PrismLog.tail().contains("not written while off"))

        PrismLog.clear()
        assertEquals(0L, PrismLog.size())
        assertEquals("", PrismLog.tail())
    }

    @Test fun sharingMakesOneFileWithEverything() {
        PrismLog.i("hub", "Hub started on port 7743")
        val file = PrismLog.export(context)
        val text = file.readText()
        assertTrue(text.startsWith("PRISM ${BuildConfig.VERSION_NAME}"))
        assertTrue(text.contains("===== PRISM =====") && text.contains("Hub started on port 7743"))
        assertTrue(text.contains("===== Telegram library (warnings) =====") && text.contains("===== Android (this process) ====="))
        assertTrue("shared from the cache folder the file provider serves", file.parentFile!!.name == "logs" && file.parentFile!!.parentFile == context.cacheDir)
    }
}
