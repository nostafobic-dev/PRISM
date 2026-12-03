package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.nostafobic.prism.design.PrismTheme
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.nostafobic.prism.ui.shell.Destination
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the real screens on the JVM and writes PNGs to app/build/screenshots, so layouts can be
 * checked without a device. Glass renders in its Static tier here (no GPU), so blur is not shown.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun download() = shoot("download", Destination.Download)
    @Test fun queue() = shoot("queue", Destination.Queue)
    @Test fun hub() = shoot("hub", Destination.Hub)
    @Test fun hubNearbyGate() = shoot("hub-nearby", Destination.Hub, HubPage.Nearby)
    @Test fun vault() = shoot("vault", Destination.Vault)
    @Test fun library() = shoot("library", Destination.Library)
    @Test fun settings() = shoot("settings", Destination.Settings)
    @Test fun queueActiveCards() = shootQueue("queue-active", QueueFilter.ACTIVE)
    @Test fun queueDoneCards() = shootQueue("queue-done", QueueFilter.DONE)
    @Test fun queueFailedCards() = shootQueue("queue-failed", QueueFilter.FAILED)

    /** Sample jobs in every state, so the compact Queue cards can be checked without downloading anything. */
    private val sampleJobs = run {
        val video = DownloadPlan("https://x.example/v", "Aurora timelapse over the fjords, 4K", "", false, "mp4", 1080, "", "", emptyList(), Destination())
        val song = video.copy(title = "Night drive (extended mix)", audio = true, format = "mp3")
        listOf(
            DownloadJob(plan = video, state = JobState.DOWNLOADING, percent = 42f, status = "3.2 MB/s · 1:05 left"),
            DownloadJob(plan = song, state = JobState.QUEUED),
            DownloadJob(plan = video.copy(title = "Conference keynote"), state = JobState.PROCESSING, status = "Merging audio and video"),
            DownloadJob(plan = video, state = JobState.DONE, status = "Saved to Movies/PRISM", uri = "content://x/1", fileName = "a.mp4"),
            DownloadJob(plan = song, state = JobState.DONE, status = "Saved to Music/PRISM", uri = "content://x/2", fileName = "b.mp3"),
            DownloadJob(plan = video.copy(title = "Lecture 4"), state = JobState.DONE, status = "Saved; subtitles weren't available",
                uri = "content://x/3", fileName = "c.mp4", missingCaptions = true),
            DownloadJob(plan = video.copy(title = "Private video"), state = JobState.FAILED, status = "This video is private."),
            DownloadJob(plan = song.copy(title = "Podcast episode 12"), state = JobState.CANCELLED, status = "Cancelled"),
        )
    }

    private fun shootQueue(name: String, filter: QueueFilter) = shootContent(name) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            PrismTheme { QueueScreen(sampleJobs, GrabStore.get(compose.activity), {}, { _, _ -> }, filter) {} }
        }
    }

    private fun shootContent(name: String, content: @Composable () -> Unit) {
        // Indeterminate progress animates forever; a paused clock keeps the test from waiting on it.
        compose.mainClock.autoAdvance = false
        compose.setContent(content)
        compose.mainClock.advanceTimeBy(1_000)
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shoot(name: String, destination: Destination, hub: HubPage = HubPage.Home) {
        compose.setContent { PrismApp(GrabStore.get(compose.activity), Incoming(), {}, destination, hub) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        // Draw the window into a software bitmap; captureToImage() waits for a hardware frame Robolectric never makes.
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
