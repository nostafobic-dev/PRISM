package dev.nostafobic.qefto

import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.qefto.ui.shell.ShellBars
import kotlinx.coroutines.runBlocking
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
import java.io.IOException

/**
 * 2.1.0 (375): the owner's picks of 2026-12-23 after 374: a list's Queue in a bar in the tab bar's place, the next 300
 * videos at a list's end, every folder in Custom path. On screen: [Final375ScreensTest].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Final375Test {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    // --- Where a list goes on ---------------------------------------------------------------------------------------

    private fun line(id: String, place: Int?) = Playlists.MARK + JSONObject().put("url", "https://www.youtube.com/watch?v=$id").put("title", id)
        .put("playlist_title", "A channel").apply { if (place != null) put("playlist_index", place) }

    @Test fun aListGoesOnWhereTheSiteSaysItWasLeft() {
        assertEquals("1:301", Playlists.places(1)); assertEquals("301:601", Playlists.places(301))
        val first = Playlists.Reading("u").apply { for (i in 1..301) take(line("v$i", i)) }.details()
        assertEquals(300, first.entries.size); assertTrue(first.truncated); assertEquals(301, first.next)
        val second = Playlists.Reading("u", 301).apply { for (i in 301..601) take(line("v$i", i)) }.details()
        assertEquals("v301", second.entries.first().title); assertTrue(second.truncated); assertEquals(601, second.next)
        val last = Playlists.Reading("u", 601).apply { for (i in 601..640) take(line("v$i", i)) }.details()
        assertFalse(last.truncated); assertEquals(0, last.next)
        val all = first.followedBy(second).followedBy(last)
        assertEquals(List(640) { "v${it + 1}" }, all.entries.map { it.title }); assertEquals(0, all.next); assertFalse(all.truncated)
        // A list of exactly 300 is whole: there's nothing to load.
        assertEquals(0, Playlists.Reading("u").apply { for (i in 1..300) take(line("v$i", i)) }.details().next)
    }

    @Test fun aVideoThatIsInTheListTwiceDoesNotEndIt() {
        // 301 places, 299 videos: 374 counted the videos and took the list for whole.
        val some = Playlists.Reading("u").apply { for (i in 1..301) take(line(if (i in 100..102) "same" else "v$i", i)) }.details()
        assertEquals(299, some.entries.size); assertTrue(some.truncated); assertEquals(301, some.next)
        // One that has moved into the next part meanwhile stays where it was.
        val next = Playlists.Reading("u", 301).apply { take(line("v300", 301)); take(line("v301", 302)) }.details()
        val both = some.followedBy(next)
        assertEquals(both.entries.size, both.entries.map { it.url }.toSet().size)
        assertEquals("v301", both.entries.last().title)
    }

    @Test fun aStoppedListGoesOnAfterItsLastItem() {
        val reading = Playlists.Reading("u", 301).apply { for (i in 301..345) take(line("v$i", i)) }
        assertEquals(346, reading.details(stopped = true).next)
        assertEquals("nothing came: from the same place", 301, Playlists.Reading("u", 301).details(stopped = true, trouble = "No connection").next)
        assertEquals("the end of the list", 0, Playlists.Reading("u", 301).details().next)
        // A site that doesn't number its items.
        assertEquals(41, Playlists.Reading("u").apply { for (i in 1..40) take(line("v$i", null)) }.details(stopped = true).next)
    }

    // --- Reading on -------------------------------------------------------------------------------------------------

    private fun items(places: IntRange) = places.map { PlaylistEntry("https://x/$it", "V$it", 1, "") }
    private fun part(places: IntRange, goesOn: Boolean, stopped: Boolean = false, trouble: String = "") =
        PlaylistDetails("u", "t", "o", items(places), goesOn, stopped, trouble, next = if (goesOn || stopped) places.last + 1 else 0)

    private fun reading(reader: ListReader, test: suspend (DownloadModel) -> Unit) = runBlocking { test(DownloadModel(reader)) }

    @Test fun theNext300ComeOntoTheEndTickedLikeTheRest() {
        val asked = ArrayList<Int>()
        reading({ _, _, _, from, _ -> asked += from; if (from == 1) part(1..300, true) else part(from..from + 99, false) }) { model ->
            model.read(app, "u")
            assertEquals(300, model.picked.size)
            model.picked = model.picked - "https://x/7"
            model.more = 300
            model.readOn(app)
            assertEquals(listOf(1, 301), asked)
            assertEquals(400, model.list!!.entries.size); assertEquals(0, model.list!!.next); assertFalse(model.adding)
            assertEquals("the new ones are ticked, and what was unticked stays so", 399, model.picked.size); assertFalse("https://x/7" in model.picked)
            assertEquals("the first of them show", 350, model.more)
            model.readOn(app)
            assertEquals("there's no more to ask for", 2, asked.size)
        }
    }

    @Test fun afterNoneTheNextOnesAreNotTicked() = reading({ _, _, _, from, _ -> part(from..from + 299, true) }) { model ->
        model.read(app, "u"); model.pickNone(); model.readOn(app)
        assertEquals(600, model.list!!.entries.size); assertTrue(model.picked.isEmpty())
        assertEquals("the page still shows its first 50", Playlists.STEP, model.more)
    }

    @Test fun afterQueueingOnlyTheNextOnesAreTicked() = reading({ _, _, _, from, _ -> part(from..from + 299, true) }) { model ->
        model.read(app, "u"); model.queued(); model.readOn(app)
        assertEquals(items(301..600).map { it.url }, model.picked.toList())
    }

    @Test fun whatIsThereStaysWhenTheNextOnesDoNotCome() {
        var go: (Int) -> PlaylistDetails = { part(1..300, true) }
        reading({ _, _, _, from, _ -> go(from) }) { model ->
            model.read(app, "u")
            go = { throw IOException("No connection") }
            model.readOn(app)
            assertEquals(300, model.list!!.entries.size); assertEquals("it can be tried again", 301, model.list!!.next)
            assertTrue(model.stuck.isNotBlank()); assertFalse(model.adding)
            // The site stops half way: what came is kept, and it goes on from there.
            go = { from -> part(from..from + 44, false, stopped = true, trouble = "The site stopped answering") }
            model.readOn(app)
            assertEquals(345, model.list!!.entries.size); assertEquals(346, model.list!!.next); assertEquals("The site stopped answering", model.stuck)
            assertEquals("said at the end, where it was asked for, not twice", "", model.list!!.trouble)
            go = { from -> part(from..from + 9, false) }
            model.readOn(app)
            assertEquals(355, model.list!!.entries.size); assertEquals("", model.stuck); assertEquals(355, model.picked.size)
        }
    }

    // --- The bar ----------------------------------------------------------------------------------------------------

    @Test fun theBarSaysWhatAListIsSavedAs() {
        val now = DownloadScheduler.When.Now
        assertEquals("MP4, best quality", listChoice(false, "mp4", 0, "", now, 0, false))
        assertEquals("MKV, 1080p · Tonight, 1 AM", listChoice(false, "mkv", 1080, "", DownloadScheduler.When.Night, 0, false))
        assertEquals("MP3, 320 kbps · Wi-Fi only", listChoice(true, "mp3", 0, "320", now, 0, true))
        assertEquals("FLAC", listChoice(true, "flac", 0, "320", now, 0, false))
        assertEquals("M4A, best quality", listChoice(true, "m4a", 0, "", now, 0, false))
    }

    @Test fun aPageLeavingTakesOnlyItsOwnBars() {
        val bars = ShellBars()
        bars.top = {}; bars.bottom = { error("the page left behind") }
        val library = bars.leaving(true)
        // The page that comes sets its bar before the one left behind is gone.
        val queue: @androidx.compose.runtime.Composable () -> Unit = { error("the new page") }
        bars.bottom = queue
        val download = bars.leaving(true)
        library()
        assertNull(bars.top); assertSame(queue, bars.bottom)
        bars.leaving(false)()
        assertSame("a page with no bars of its own takes none away", queue, bars.bottom)
        download()
        assertNull(bars.bottom)
    }
}
