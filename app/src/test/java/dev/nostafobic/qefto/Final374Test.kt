package dev.nostafobic.qefto

import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.unit.IntSize
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.qefto.design.Chase
import dev.nostafobic.qefto.design.MotionStyle
import dev.nostafobic.qefto.design.PillEdges
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.WithinScreen
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.abs

/**
 * 2.1.0 (374), the owner's list of 2026-12-23: a channel's 300 videos, the tab bar's pill, loops with a seam, heights that
 * shot past, and the main button's colour. What can be told without a screen; the rest is in [Final374ScreensTest].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Final374Test {

    // --- The tab bar's pill ---------------------------------------------------------------------------------------

    /** On a slow page (a frame of 32 ms or more) each step went further past its aim than the last, and the pill left the screen. */
    @Test fun thePillStaysBetweenItsTabsHoweverSlowTheFrames() {
        for (style in MotionStyle.entries) for (frame in listOf(4L, 8L, 16L, 33L, 50L, 120L, 600L)) for (right in listOf(true, false)) {
            val pill = PillEdges().apply { this.style = style }
            val tabs = listOf(20f to 420f, 700f to 1_100f).let { if (right) it else it.reversed() }
            pill.aimL = tabs[0].first; pill.aimR = tabs[0].second; pill.snap()
            pill.aimL = tabs[1].first; pill.aimR = tabs[1].second
            var frames = 0
            while (!pill.step(frame * 1_000_000L)) {
                val what = "$style, $frame ms, frame $frames: ${pill.left}…${pill.right}"
                assertTrue(what, pill.left in 19f..701f && pill.right in 419f..1_101f && pill.left < pill.right)
                assertTrue(what, ++frames < 2_000)
            }
            assertEquals(tabs[1].first, pill.left, 0f); assertEquals(tabs[1].second, pill.right, 0f)
        }
    }

    /** At a steady 120 or 60 frames a second it's the motion it was: the exact step only takes the error out. */
    @Test fun aSmoothPhoneSeesTheSamePill() {
        fun at(frame: Long, ms: Long): Float { val c = Chase(0f); repeat((ms / frame).toInt()) { c.step(1_000f, frame * 1_000_000L, 420f) }; return c.at }
        for (ms in listOf(48L, 96L, 192L, 288L)) assertEquals("at $ms ms", at(8, ms), at(16, ms), 0.5f)
    }

    // --- Loops ----------------------------------------------------------------------------------------------------

    private fun smooth(what: String, end: Float, most: Float, read: (Float) -> Float) {
        val steps = 4_000
        for (i in 0..steps) {
            val a = read(end * i / steps); val b = read((end * (i + 1) / steps).mod(end))
            assertTrue("$what jumps from $a to $b at ${end * i / steps}", abs(b - a) <= most)
        }
    }

    @Test fun dayTurnsIntoNightAndOnIntoDay() {
        smooth("how much it's night", 2f, 0.004f) { DayNight.at(it).night }
        // Both sweeps grow, the same way and alike: nothing runs backwards.
        for (half in 0..1) {
            var last = -1f
            for (i in 0 until 500) { val t = DayNight.at(half + i / 500f); assertEquals(half == 0, t.toNight); assertTrue(t.sweep >= last); last = t.sweep }
            assertTrue("it covers the whole tile", last * DayNight.REACH > 1.42f)
            assertEquals(DayNight.at(0.4f).sweep, DayNight.at(1.4f).sweep, 1e-5f)
        }
        assertEquals("where it ends is where it starts", DayNight.at(1.9999f).night, DayNight.at(0f).night, 0.001f)
    }

    @Test fun theOtherLoopsHaveNoSeam() {
        smooth("the mark's breath", 1f, 0.002f, ::breath)
        // At the seam it also stands still (it turned round at full speed).
        assertTrue(breath(0.01f) < 0.002f && breath(0.99f) < 0.002f)
        for (arrow in 0..2) smooth("arrow $arrow", 3f, 0.002f) { skipLight(it, arrow) }
        for (tile in 0..8) {
            smooth("tile $tile across", 4f, 0.02f) { gridSpot(tile, it).x }
            smooth("tile $tile down", 4f, 0.02f) { gridSpot(tile, it).y }
            smooth("tile $tile's lean", 4f, 0.1f) { gridSpot(tile, it).tilt }
            assertEquals("in order", tile, (gridSpot(tile, 1f).y * 3 + gridSpot(tile, 1f).x).toInt())
        }
        // Every tile has a place of its own at each rest.
        for (rest in 0..3) assertEquals(9, (0..8).map { gridSpot(it, rest.toFloat()).let { s -> s.x to s.y } }.distinct().size)
    }

    // --- Heights ---------------------------------------------------------------------------------------------------

    @Test fun aListManyScreensLongUnfoldsAtTheSamePaceAsAScreenful() {
        val screen = 2_400
        val plain = spring<IntSize>(dampingRatio = 1f, stiffness = 380f, visibilityThreshold = IntSize(1, 1))
        val spec = WithinScreen(plain, screen).vectorize(IntSize.VectorConverter)
        val c = IntSize.VectorConverter
        fun v(h: Int) = c.convertToVector(IntSize(1_000, h))
        fun run(from: Int, to: Int): List<Int> {
            val zero = c.convertToVector(IntSize(0, 0))
            val total = spec.getDurationNanos(v(from), v(to), zero)
            return (0..(total / 8_000_000L + 1)).map { c.convertFromVector(spec.getValueFromNanos(it * 8_000_000L, v(from), v(to), zero)).height }
        }
        val open = run(100, 30_000)
        assertEquals(30_000, open.last())
        // What's on screen moves as it does for one screenful, and what's past it is passed over in one go.
        assertEquals(run(100, screen).dropLast(1).take(20), open.take(20))
        val shut = run(30_000, 100)
        assertEquals(100, shut.last())
        assertTrue("it moves from the first frames on: ${shut.take(8)}", shut[4] < screen - 40)
        assertTrue(shut.zipWithNext { a, b -> a - b }.drop(1).max() < screen * 0.09f)
        assertEquals("within the screen nothing changes", run(100, 900).last(), 900)
    }

    // --- The playlist ----------------------------------------------------------------------------------------------

    private fun line(i: Int, title: String = "Video $i") = Playlists.MARK + JSONObject().put("url", "https://www.youtube.com/watch?v=v$i").put("title", title)
        .put("duration", 60 + i).put("playlist_title", "SamZone - Videos").put("playlist_uploader", "SamZone")
        .put("thumbnails", JSONArray("""[{"url":"https://i/$i-s.jpg","width":168},{"url":"https://i/$i-m.jpg","width":360},{"url":"https://i/$i-l.jpg","width":720}]"""))

    @Test fun aListIsReadLineByLine() {
        val reading = Playlists.Reading("https://www.youtube.com/@samzonebd/videos")
        assertFalse(reading.take("[youtube:tab] Downloading page 1")); assertFalse(reading.take(Playlists.MARK + "{half a li"))
        for (i in 1..30) assertTrue(reading.take(line(i)))
        assertFalse("the same video twice", reading.take(line(7)))
        val part = reading.details()
        assertEquals("SamZone - Videos", part.title); assertEquals("SamZone", part.owner); assertEquals(30, part.entries.size); assertFalse(part.truncated)
        assertEquals("https://i/1-l.jpg", part.entries[0].thumbnail)
        assertEquals("a row's picture is no bigger than it needs", "https://i/1-m.jpg", part.entries[0].preview)
        for (i in 31..Playlists.LIMIT + 1) reading.take(line(i))
        val all = reading.details()
        assertEquals(Playlists.LIMIT, all.entries.size); assertTrue(all.truncated)
        // Fields yt-dlp leaves empty come as null, not as the word.
        val bare = Playlists.Reading("x").apply { take(Playlists.MARK + """{"url":null,"id":"b2","ie_key":"Youtube","title":null,"duration":null,"thumbnail":null,"playlist_title":null}""") }.details()
        assertEquals("Playlist", bare.title); assertEquals("Untitled", bare.entries.single().title); assertEquals("https://www.youtube.com/watch?v=b2", bare.entries.single().url)
        assertEquals("", bare.entries.single().preview)
    }

    @Test fun whatArrivesIsTickedUntilNoneIsTapped() {
        val model = DownloadModel()
        fun part(n: Int) = PlaylistDetails("u", "t", "o", List(n) { PlaylistEntry("https://x/$it", "V$it", 1, "") }, false)
        model.arrive(part(30)); assertEquals(30, model.picked.size)
        model.picked = model.picked - "https://x/3"
        model.arrive(part(60))
        assertEquals("what was unticked stays so", 59, model.picked.size); assertFalse("https://x/3" in model.picked)
        model.pickNone(); model.arrive(part(90)); assertTrue(model.picked.isEmpty())
        model.pickAll(part(90)); model.arrive(part(120)); assertEquals(120, model.picked.size)
    }

    @Test fun aPlaylistIsQueuedInOneGoAndInItsOrder() {
        val store = GrabStore.get(ApplicationProvider.getApplicationContext())
        val plans = List(300) { DownloadPlan("https://x.example/$it", "Video $it", "", false, "mp4", 0, "", "", emptyList(), Destination()) }
        var told = 0
        val began = System.nanoTime()
        val jobs = store.enqueue(plans) { told++; null }
        assertTrue("queueing took ${(System.nanoTime() - began) / 1_000_000} ms", (System.nanoTime() - began) / 1_000_000 < 400)
        assertEquals(300, told)
        // The newest stands on top; the first of the playlist is the first to go.
        assertEquals("Video 299", store.downloads.value.first().plan.title)
        assertEquals("Video 0", store.downloads.value.last { DownloadScheduler.ready(it, System.currentTimeMillis(), true) }.plan.title)
        // The store's own: it's made once, for the first test that asks.
        val prefs = GrabStore::class.java.getDeclaredField("prefs").apply { isAccessible = true }.get(store) as android.content.SharedPreferences
        fun saved(until: (JSONArray) -> Boolean): JSONArray {
            val end = System.currentTimeMillis() + 10_000
            while (true) { val now = JSONArray(prefs.getString("queue", "[]")); if (until(now) || System.currentTimeMillis() > end) return now; Thread.sleep(20) }
        }
        assertEquals("they're on the phone too", 300, saved { it.length() == 300 }.length())
        val id = jobs[0].id
        store.update(id) { it.copy(state = JobState.DOWNLOADING, status = "Going") }
        saved { all -> (0 until all.length()).any { all.getJSONObject(it).getString("state") == "DOWNLOADING" } }
        val before = prefs.getString("queue", null)
        repeat(20) { n -> store.update(id) { it.copy(percent = n * 5f, done = n * 10L) } }
        assertEquals(95f, store.get(id)!!.percent, 0f)
        Thread.sleep(200)
        assertSame("how far it is isn't written", before, prefs.getString("queue", null))
        store.update(id) { it.copy(state = JobState.DONE) }
        assertTrue(saved { it.toString().contains("\"DONE\"") }.toString().contains("\"DONE\""))
        jobs.forEach { store.drop(it.id) }
        assertEquals(0, saved { it.length() == 0 }.length())
    }

    @Test fun aSelectionIsLookedUpNotSearched() {
        val picked = mutableStateListOf<String>().apply { addAll(List(10_000) { "id$it" }) }
        assertSame("made once", picked.asSet(), picked.asSet())
        val began = System.nanoTime()
        assertEquals(10_000, List(10_000) { "id$it" }.count { it in picked.asSet() })
        assertTrue("${(System.nanoTime() - began) / 1_000_000} ms", (System.nanoTime() - began) / 1_000_000 < 200)
        picked.remove("id5"); assertFalse("id5" in picked.asSet()); picked.add("new"); assertTrue("new" in picked.asSet())
    }

    // --- The theme's colour ----------------------------------------------------------------------------------------

    @Test fun theMainButtonIsTheThemesColourEverywhere() {
        for (look in QeftoLooks.all) {
            assertEquals(look.name, look.palette.accent, look.palette.primaryFill)
            assertEquals(look.name, look.palette.onAccent, look.palette.onPrimaryFill)
        }
        // A tick is the app's own, never typed.
        File("src/main/java/dev/nostafobic/qefto").walkTopDown().filter { it.extension == "kt" && it.name != "SecureKeys.kt" }.forEach {
            assertFalse(it.name, Regex("\"[^\"]*[✓✔][^\"]*\"").containsMatchIn(it.readLines().filterNot { l -> l.trimStart().startsWith("*") || l.trimStart().startsWith("//") || l.trimStart().startsWith("/**") }.joinToString("\n")))
        }
        assertNull(QeftoLooks.all.firstOrNull { it.palette.primaryFill == androidx.compose.ui.graphics.Color.White })
    }
}
