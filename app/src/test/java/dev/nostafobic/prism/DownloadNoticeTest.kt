package dev.nostafobic.prism

import android.app.Notification
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** yt-dlp progress parsing, the live notification's content, and the notification Android actually gets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DownloadNoticeTest {
    private fun plan(title: String, notBefore: Long = 0) = DownloadPlan("https://example.com/$title", title, "", false, "mp4", 1080,
        "", "", emptyList(), Destination().forMedia(false), notBefore = notBefore)

    @Test fun videoAndAudioPartsBecomeOneForwardOnlyPercentage() {
        val tracker = DownloadTracker("mp4")
        assertNull(tracker.read("[youtube] abc: Downloading webpage"))
        assertNull(tracker.read("[info] abc: Downloading 1 format(s): 137+140"))
        assertNull(tracker.read("[download] Destination: /cache/media.f137.mp4"))
        assertEquals(DownloadEvent.Progress(25f, "3.1 MB/s", 4, 5_242_880, 10_485_760), tracker.read("[download]  50.0% of   10.00MiB at    3.10MiB/s ETA 00:04"))
        // A finished part has no live speed or time left.
        assertEquals(DownloadEvent.Progress(50f, "", -1, 10_485_760, 10_485_760), tracker.read("[download] 100% of   10.00MiB in 00:00:03 at 3.81MiB/s"))
        assertNull(tracker.read("[download] Destination: /cache/media.f140.m4a"))
        assertEquals(DownloadEvent.Progress(75f, "512 KB/s", 61, 11_010_048, 11_534_336), tracker.read("[download]  50.0% of    1.00MiB at  512.00KiB/s ETA 01:01"))
        // A retried fragment that reports less never moves the bar backwards.
        assertEquals(75f, (tracker.read("[download]  10.0% of    1.00MiB at  1.00MiB/s ETA 00:02") as DownloadEvent.Progress).percent)
        assertEquals(DownloadEvent.Phase("Merging video and audio"), tracker.read("[Merger] Merging formats into \"/cache/media.mp4\""))
    }

    @Test fun unknownSpeedAndTimeAreLeftOut() {
        val event = DownloadTracker("mp3").read("[download]   0.0% of ~  12.34MiB at  Unknown B/s ETA Unknown (frag 0/20)") as DownloadEvent.Progress
        assertEquals(0f, event.percent)
        assertEquals("", event.speed)
        assertEquals(-1L, event.eta)
        assertEquals("", event.detail)
        assertEquals("3.1 MB/s · 1:02:03 left", DownloadEvent.Progress(10f, "3.1 MB/s", 3723).detail)
    }

    @Test fun postProcessingStepsHavePlainNames() {
        val tracker = DownloadTracker("mp3")
        assertEquals(DownloadEvent.Phase("Converting to MP3"), tracker.read("[ExtractAudio] Destination: /cache/media.mp3"))
        assertEquals(DownloadEvent.Phase("Adding cover art"), tracker.read("[ThumbnailsConvertor] Converting thumbnail \"x.webp\" to jpg"))
        assertEquals(DownloadEvent.Phase("Adding cover art"), tracker.read("[EmbedThumbnail] ffmpeg: Adding thumbnail to \"media.mp3\""))
        assertEquals(DownloadEvent.Phase("Adding title and details"), tracker.read("[Metadata] Adding metadata to \"media.mp3\""))
        assertEquals(DownloadEvent.Phase("Finishing file"), tracker.read("[FixupM4a] Correcting container of \"media.m4a\""))
        assertNull(tracker.read("WARNING: something unrelated"))
    }

    @Test fun speedsAreFormattedCleanly() {
        assertEquals("850 B/s", DownloadTracker.speedText(850.0))
        assertEquals("2 KB/s", DownloadTracker.speedText(2048.0))
        assertEquals("3.1 MB/s", DownloadTracker.speedText("3.10", "MiB"))
        assertEquals("150 MB/s", DownloadTracker.speedText("150", "MiB"))
        assertEquals("1.5 GB/s", DownloadTracker.speedText("1.5", "GiB"))
        assertNull(DownloadTracker.speedText("x", "MiB"))
        assertEquals(3723L, DownloadTracker.seconds("01:02:03"))
        assertEquals(48L, DownloadTracker.seconds("00:48"))
    }

    @Test fun noticeFollowsTheRunningJob() {
        val now = 1_000_000L
        val running = DownloadJob(plan = plan("Mountain timelapse"), state = JobState.DOWNLOADING, percent = 42.6f, speed = "3.1 MB/s", eta = 48)
        val jobs = listOf(DownloadJob(plan = plan("Later tonight", notBefore = now + 60_000)), DownloadJob(plan = plan("Next one")),
            DownloadJob(plan = plan("After that")), running, DownloadJob(plan = plan("Old"), state = JobState.DONE))
        val notice = DownloadNotice.of(jobs, now)
        assertEquals(running.id, notice.job)
        assertEquals("Mountain timelapse", notice.title)
        assertEquals("Downloading · 42%", notice.text)
        assertEquals(42, notice.percent)
        assertEquals("3.1 MB/s · 48 s left · 2 more queued", notice.subText) // the job scheduled for later isn't counted
        assertTrue(notice.cancellable)

        // Progress within the same state is throttled; a new state is shown at once.
        val later = DownloadNotice.of(jobs.map { if (it.id == running.id) it.copy(percent = 60f, eta = -1, speed = "") else it }, now)
        assertEquals("Downloading · 60%", later.text)
        assertEquals(notice.stage, later.stage)
        val merging = DownloadNotice.of(jobs.map { if (it.id == running.id) it.copy(state = JobState.PROCESSING, status = "Merging video and audio") else it }, now)
        assertEquals("Merging video and audio", merging.text)
        assertNull(merging.percent) // indeterminate while processing
        assertNotEquals(notice.stage, merging.stage)

        val connecting = DownloadNotice.of(listOf(running.copy(percent = 0f, status = "Connecting to source")), now)
        assertEquals("Connecting to source", connecting.text)
        assertNull(connecting.percent)
        assertNull(connecting.subText)

        val idle = DownloadNotice.of(emptyList(), now)
        assertNull(idle.job)
        assertFalse(idle.cancellable)
    }

    @Test fun storeDropsSpeedAndTimeLeftOutsideDownloading() {
        val store = GrabStore.get(ApplicationProvider.getApplicationContext())
        val job = store.enqueue(plan("Speed check"))
        store.update(job.id) { it.copy(state = JobState.DOWNLOADING, percent = 30f, speed = "2.0 MB/s", eta = 12) }
        assertEquals("2.0 MB/s", store.get(job.id)!!.speed)
        store.update(job.id) { it.copy(state = JobState.PROCESSING, status = "Saving file") }
        assertEquals("", store.get(job.id)!!.speed)
        assertEquals(-1L, store.get(job.id)!!.eta)
        // Never saved: a restart can't bring back a stale speed.
        assertFalse(store.get(job.id)!!.json().has("speed"))
    }

    @Test fun resultSummarisesWhatFinished() {
        val done = DownloadJob(plan = plan("Song"), state = JobState.DONE)
        val failed = DownloadJob(plan = plan("Private video"), state = JobState.FAILED, status = "This video is private.")
        val cancelled = DownloadJob(plan = plan("Stopped"), state = JobState.CANCELLED)
        assertEquals(DownloadResult(done.id, "Saved", "Song"), DownloadNotice.result(listOf(done, cancelled)))
        assertEquals(DownloadResult(failed.id, "Download failed", "Private video · This video is private."), DownloadNotice.result(listOf(failed)))
        assertEquals("2 saved · 1 failed", DownloadNotice.result(listOf(done, done.copy(id = "x"), failed))!!.title)
        assertNull(DownloadNotice.result(listOf(cancelled)))
    }

    @Test fun notificationCancelsAndOpensTheRightJob() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        DownloadNotifications.channels(context)
        val notice = DownloadNotice("job-7", "Mountain timelapse", "Downloading · 42% · 3.1 MB/s · 0:48 left", 2, 42, true)
        val notification = DownloadNotifications.live(context, notice)
        assertEquals("Mountain timelapse", notification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Downloading · 42% · 3.1 MB/s · 0:48 left", notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(42, notification.extras.getInt(Notification.EXTRA_PROGRESS))
        assertFalse(notification.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE))
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(Notification.CATEGORY_PROGRESS, notification.category)

        val cancel = notification.actions.single()
        assertEquals("Cancel", cancel.title)
        val cancelIntent = shadowOf(cancel.actionIntent).savedIntent
        assertEquals(DownloadService.ACTION_CANCEL, cancelIntent.action)
        assertEquals("job-7", cancelIntent.getStringExtra("job"))

        val open = shadowOf(notification.contentIntent).savedIntent
        assertTrue(open.getBooleanExtra("queue", false))
        assertEquals("job-7", open.getStringExtra("job"))

        val processing = DownloadNotifications.live(context, notice.copy(text = "Merging video and audio", percent = null))
        assertTrue(processing.extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE))
    }
}
