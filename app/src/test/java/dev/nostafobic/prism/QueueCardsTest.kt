package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.design.GlassTab
import dev.nostafobic.prism.ui.shell.PrismScaffold
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The Queue's three filters over a realistic mix of jobs, rendered so the compact cards can be checked. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class QueueCardsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun seed(): GrabStore {
        val store = GrabStore.get(compose.activity)
        // The store is a process-wide singleton, so later tests in this class find the jobs already there.
        if (store.downloads.value.isNotEmpty()) return store
        fun plan(title: String, audio: Boolean = false) = DownloadPlan("https://example.com/$title", title, "", audio,
            if (audio) "mp3" else "mp4", if (audio) 0 else 1080, "", "", emptyList(), Destination().forMedia(audio))
        fun add(title: String, audio: Boolean = false, change: (DownloadJob) -> DownloadJob) =
            store.enqueue(plan(title, audio)).also { job -> store.update(job.id, change) }
        add("Mountain timelapse in 4K") { it.copy(state = JobState.DOWNLOADING, percent = 42f, status = "3.1 MB/s · 0:48 left") }
        add("Evening podcast, episode 112", audio = true) { it }
        add("Studio session (live)") { it.copy(state = JobState.DONE, percent = 100f, status = "Saved to Downloads/PRISM/Video",
            uri = "content://media/1", fileName = "Studio session.mp4", missingCaptions = true) }
        add("Rain sounds for sleep", audio = true) { it.copy(state = JobState.DONE, percent = 100f, status = "Saved to Downloads/PRISM/Audio",
            uri = "content://media/2", fileName = "Rain sounds.mp3") }
        add("Private video") { it.copy(state = JobState.FAILED, status = "This video is private. Sign in with site cookies in Settings and retry.") }
        add("Long lecture") { it.copy(state = JobState.CANCELLED, status = "Download cancelled") }
        return store
    }

    @Test fun filtersSplitJobsIntoActiveDoneAndFailed() {
        val jobs = seed().downloads.value
        assertEquals(listOf("Active", "Done", "Failed"), QueueFilter.entries.map { it.label })
        assertEquals(2, jobs.count(QueueFilter.ACTIVE::matches))
        assertEquals(2, jobs.count(QueueFilter.DONE::matches))
        // Cancelled jobs stay reachable (to retry or dismiss) under Failed.
        assertEquals(setOf(JobState.FAILED, JobState.CANCELLED), jobs.filter(QueueFilter.FAILED::matches).map { it.state }.toSet())
        assertEquals(jobs.size, QueueFilter.entries.sumOf { f -> jobs.count(f::matches) })
    }

    @Test fun active() = shoot("queue-active", QueueFilter.ACTIVE)
    @Test fun done() = shoot("queue-done", QueueFilter.DONE)
    @Test fun failed() = shoot("queue-failed", QueueFilter.FAILED)

    private fun shoot(name: String, filter: QueueFilter) {
        val store = seed()
        // Progress bars animate forever on the Active filter; drive the clock by hand instead of waiting for idle.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val jobs by store.downloads.collectAsState()
            PrismTheme(spectrum = true, glass = GlassStyle()) {
                PrismScaffold(dev.nostafobic.prism.ui.shell.Side.Media, dev.nostafobic.prism.ui.shell.Destination.Queue, listOf(GlassTab("queue", "Queue", R.drawable.ic_queue)), {}, ToastState(), dev.nostafobic.prism.ui.shell.TitleCollapse(), {}, {}) { _ ->
                    QueueScreen(jobs, store, {}, { _, _ -> }, start = filter)
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
