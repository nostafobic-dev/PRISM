package dev.nostafobic.qefto

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** beta36: yt-dlp keeps its cache between runs, and a download can start from the analysis it follows. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AnalyzeSpeedTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun everyRunKeepsYtDlpsCache() {
        val command = MediaEngine.request(context, "https://youtu.be/L4F5K6TUOak", useCookies = false).buildCommand()
        val at = command.indexOf("--cache-dir")
        assertTrue("--cache-dir is passed, so the library doesn't add --no-cache-dir", at >= 0)
        assertTrue(command[at + 1].endsWith("yt-dlp"))
        assertFalse(command.contains("--no-cache-dir"))
    }

    @Test fun aDownloadCanStartFromTheSavedAnalysis() {
        val info = File(context.cacheDir, "info.json").apply { writeText("{}") }
        val command = MediaEngine.request(context, "https://youtu.be/L4F5K6TUOak", useCookies = false, info = info).buildCommand()
        assertEquals(info.absolutePath, command[command.indexOf("--load-info-json") + 1])
        // The page isn't read again: no link on the command line.
        assertFalse(command.any { it.contains("youtu") })
        assertTrue(command.contains("--cache-dir"))
    }
}
