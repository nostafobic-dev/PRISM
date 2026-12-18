package dev.nostafobic.qefto

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** Playlist parsing and scheduled-download rules. */
class PlaylistScheduleTest {
    @Test fun channelRootsPointAtTheVideosTab() {
        assertEquals("https://www.youtube.com/@prism/videos", Playlists.normalize("https://www.youtube.com/@prism"))
        assertEquals("https://youtube.com/channel/UC1/videos", Playlists.normalize("https://youtube.com/channel/UC1/"))
        assertEquals("https://www.youtube.com/playlist?list=PL1", Playlists.normalize("https://www.youtube.com/playlist?list=PL1"))
        assertTrue(Playlists.looksLikeList("https://www.youtube.com/playlist?list=PL1"))
        assertTrue(Playlists.looksLikeList("https://m.youtube.com/@prism/shorts"))
        assertFalse(Playlists.looksLikeList("https://www.youtube.com/watch?v=abc&list=PL1"))
    }

    @Test fun flatPlaylistIsParsedAndNestedTabsFlattened() {
        val json = JSONObject("""{"title":"Mix","uploader":"Me","entries":[
            {"url":"https://www.youtube.com/watch?v=a1","title":"One","duration":61.5,"thumbnails":[{"url":"https://i/1.jpg"},{"url":"https://i/2.jpg"}]},
            {"id":"b2","ie_key":"Youtube","title":"Two"},
            {"_type":"playlist","entries":[{"url":"https://www.youtube.com/watch?v=c3","title":"Three"}]},
            {"url":"https://www.youtube.com/watch?v=a1","title":"Duplicate"},
            {"id":"nolink","ie_key":"Other"}]}""")
        val list = Playlists.parse("https://www.youtube.com/playlist?list=X", json)
        assertEquals("Mix", list.title); assertEquals("Me", list.owner)
        assertEquals(listOf("One", "Two", "Three"), list.entries.map { it.title })
        assertEquals("https://www.youtube.com/watch?v=b2", list.entries[1].url)
        assertEquals(61, list.entries[0].durationSec); assertEquals("https://i/2.jpg", list.entries[0].thumbnail)
        assertFalse(list.truncated)
    }

    @Test fun startTimesAreInTheFuture() {
        val now = Calendar.getInstance().apply { set(2026, 11, 2, 23, 30, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        assertEquals(0, DownloadScheduler.startTime(DownloadScheduler.When.Now, now))
        assertEquals(now + 3_600_000, DownloadScheduler.startTime(DownloadScheduler.When.Hour, now))
        val night = Calendar.getInstance().apply { timeInMillis = DownloadScheduler.startTime(DownloadScheduler.When.Night, now) }
        assertEquals(1, night.get(Calendar.HOUR_OF_DAY)); assertEquals(3, night.get(Calendar.DAY_OF_MONTH))
        val early = Calendar.getInstance().apply { set(2026, 11, 2, 0, 30, 0) }.timeInMillis
        val sameNight = Calendar.getInstance().apply { timeInMillis = DownloadScheduler.startTime(DownloadScheduler.When.Night, early) }
        assertEquals(2, sameNight.get(Calendar.DAY_OF_MONTH))
    }

    @Test fun readinessRespectsTimeAndWifi() {
        val base = DownloadPlan("https://x.example/v", "t", "", false, "mp4", 0, "", "", emptyList(), Destination())
        fun job(plan: DownloadPlan, state: JobState = JobState.QUEUED) = DownloadJob(plan = plan, state = state)
        assertTrue(DownloadScheduler.ready(job(base), 1000, unmetered = false))
        assertFalse(DownloadScheduler.ready(job(base.copy(notBefore = 2000)), 1000, true))
        assertTrue(DownloadScheduler.ready(job(base.copy(notBefore = 2000)), 2000, false))
        assertFalse(DownloadScheduler.ready(job(base.copy(wifiOnly = true)), 1000, unmetered = false))
        assertTrue(DownloadScheduler.ready(job(base.copy(wifiOnly = true)), 1000, unmetered = true))
        assertFalse(DownloadScheduler.ready(job(base, JobState.DONE), 1000, true))
        val saved = DownloadPlan.read(base.copy(notBefore = 5, wifiOnly = true).json())
        assertEquals(5, saved.notBefore); assertTrue(saved.wifiOnly)
    }
}
