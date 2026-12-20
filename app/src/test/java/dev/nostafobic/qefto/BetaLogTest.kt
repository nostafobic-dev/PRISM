package dev.nostafobic.qefto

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

    @Before fun start() { QeftoLog.init(context); QeftoLog.setEnabled(context, true); QeftoLog.clear() }
    @After fun stop() { QeftoLog.setEnabled(context, true); QeftoLog.clear() }

    @Test fun testBuildsKeepALogThatCanBeTurnedOffAndCleared() {
        assertTrue("debug and optimized builds have the beta log", QeftoLog.available)
        QeftoLog.i("cloud", "Opening the cloud · channel known: true")
        QeftoLog.w("tdlib", "GetMessage failed: 404 Not Found", IllegalStateException("boom"))
        val text = QeftoLog.tail()
        assertTrue(text.contains("I/cloud") && text.contains("Opening the cloud"))
        assertTrue("errors keep their stack trace", text.contains("W/tdlib") && text.contains("IllegalStateException: boom"))
        assertTrue(QeftoLog.size() > 0)

        QeftoLog.setEnabled(context, false)
        QeftoLog.i("cloud", "not written while off")
        assertFalse(QeftoLog.tail().contains("not written while off"))

        QeftoLog.clear()
        assertEquals(0L, QeftoLog.size())
        assertEquals("", QeftoLog.tail())
    }

    @Test fun sharingMakesOneFileWithEverything() {
        QeftoLog.i("hub", "Hub started on port 7743")
        val file = QeftoLog.export(context)
        val text = file.readText()
        assertTrue(text.startsWith("Qefto ${BuildConfig.VERSION_NAME}"))
        assertTrue(text.contains("===== Qefto =====") && text.contains("Hub started on port 7743"))
        assertTrue(text.contains("===== Telegram library (warnings) =====") && text.contains("===== Android (this process) ====="))
        assertTrue("shared from the cache folder the file provider serves", file.parentFile!!.name == "logs" && file.parentFile!!.parentFile == context.cacheDir)
    }
}
