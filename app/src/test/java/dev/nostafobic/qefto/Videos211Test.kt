package dev.nostafobic.qefto

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import dev.nostafobic.qefto.ui.shell.Destination as Page

/** 2.1.1 (N-402): the search and the order of a broadcast's videos, and what's said once some are out. */
class Videos211Test {
    private data class V(val name: String, val size: Long, val length: Long, val folder: String = "")
    private val all = listOf(V("Part 10.mp4", 30, 5), V("part 2.mp4", 10, 9), V("Birthday.mp4", 20, 7, "Family"), V("Part 1.mp4", 40, 7))
    private fun List<V>.names(words: String, sort: VideoSort) = found(words, sort, V::name, V::folder, V::size, V::length).map { shownName(it.name) }

    @Test fun `in each order`() {
        assertEquals("as they were added", all.map { shownName(it.name) }, all.names("", VideoSort.Added))
        assertEquals("numbers count", listOf("Birthday", "Part 1", "part 2", "Part 10"), all.names("", VideoSort.Name))
        assertEquals(listOf("Part 10", "part 2", "Part 1", "Birthday"), all.names("", VideoSort.NameDown))
        assertEquals("Part 1", all.names("", VideoSort.Largest).first()); assertEquals("part 2", all.names("", VideoSort.Smallest).first())
        assertEquals("equal ones stay as they were", listOf("part 2", "Birthday", "Part 1", "Part 10"), all.names("", VideoSort.Longest))
        assertEquals(listOf("Part 10", "Birthday", "Part 1", "part 2"), all.names("", VideoSort.Shortest))
        assertEquals(VideoSort.Added, VideoSort.of("gone")); assertEquals(listOf("Added", "Name ↑", "Name ↓", "Size ↓", "Size ↑", "Length ↓", "Length ↑"), VideoSort.entries.map { it.chip })
    }

    @Test fun `by name, not by what kind of file it is`() {
        assertEquals(listOf("part 2"), all.names(" PART 2 ", VideoSort.Name))
        assertEquals("the ending isn't shown, so it finds nothing", emptyList<String>(), all.names("mp4", VideoSort.Name))
        assertEquals("a folder's name does, as in the browser", listOf("Birthday"), all.names("family", VideoSort.Name))
        // Very long numbers, as cameras write them.
        assertTrue(inNumberOrder.compare("VID_20261224123456789012", "VID_20261224123456789013") < 0)
    }

    @Test fun `what is said`() {
        assertEquals("Removed from the broadcast", takenWords(1, 0, false)); assertEquals("Removed from the broadcast. It stopped for 1 viewer", takenWords(1, 1, false))
        assertEquals("3 videos removed", takenWords(3, 0, false)); assertEquals("3 videos removed. They stopped for 1 viewer", takenWords(3, 1, false))
        assertEquals("3 videos removed. They stopped for 2 viewers", takenWords(3, 2, false)); assertEquals("2 videos removed. The watch party on one of them ended", takenWords(2, 2, true))
    }
}

/** The page itself, from the Broadcast page's card (app/build/screenshots/list211-videos-*.png). */
class Videos211ScreensTest : List211Pages() {
    private fun many(n: Int = 14) = (0 until n).map { i ->
        BroadcastItem("w$i", if (i < 6) items(6)[i].name else "Holiday ${i - 5}.mp4", "video/mp4", 96_000_000L + i * 40_000_000L, opener = { throw java.io.IOException() },
            thumbnailer = { java.io.ByteArrayOutputStream().also { out -> scene(i + 3, 480, 270).compress(Bitmap.CompressFormat.JPEG, 85, out) }.toByteArray() }, durationMs = 95_000L + i * 212_000L)
    }
    private val on get() = hub!!.broadcast.current
    /** The tablet joins and plays [item]. */
    private fun tabletPlays(item: String) {
        val b = on!!; val key = hub!!.broadcast.join(b.id, hub!!.access.peers().first { it.name == "Tablet" }, "test")
        hub!!.broadcast.viewer(b.id, key).second.watching = item
    }
    private fun live(look: String = "jade", n: Int = 14) { startHub(); app(Page.HubBroadcast, look); change { hub!!.broadcast.start("Movie night", many(n), 8); tabletPlays("w1") }; settle(1_500) }
    private fun find(words: String) { compose.onNode(hasSetTextAction()).performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(words)) }; settle(900) }
    private fun picks() = compose.onAllNodes(SemanticsMatcher("a ticked video") { it.config.getOrNull(SemanticsProperties.StateDescription) == "Selected" }).fetchSemanticsNodes().size

    @Test fun `ticked and removed together`() {
        live()
        assertTrue("the card counts them", shows("14 on now · 1 being watched")); assertTrue(shows("+11")); assertFalse("their list isn't on this page any more", shows("First snow"))
        shoot("videos-card")
        press("Open Videos"); settle(1_500)
        assertTrue(shows("Garden in spring")); assertTrue(shows("Tick the ones to remove")); shoot("videos")
        press("Pick Garden in spring"); press("Pick Mountain timelapse")
        assertEquals(2, picks()); assertTrue(shows("2 picked")); assertTrue(shows("Stops for 1 viewer")); shoot("videos-picked")
        // A tap on a ticked one takes its tick back.
        press("Pick Mountain timelapse"); assertTrue(shows("1 picked")); press("Pick Birthday")
        tap(hasText("Remove"))
        assertEquals(12, on!!.items.size); assertFalse(on!!.has("w1")); assertFalse(on!!.has("w2")); assertTrue(on!!.has("w0"))
        assertEquals("nothing is ticked any more", 0, picks()); assertTrue("the count follows", shows("12 on now"))
        assertTrue("the toast's title and its line", shows("2 videos removed") && shows("They stopped for 1 viewer"))
        press("Back"); settle(900); assertTrue(shows("Viewers")); assertTrue(shows("12 on now"))
    }

    @Test fun `found by name, in an order`() {
        live(look = "light")
        press("Open Videos"); find("holiday")
        assertTrue(shows("Holiday 3")); assertFalse(shows("Birthday"))
        press("Pick Holiday 3"); find("birth"); assertTrue("a tick stays while searching for the next", shows("1 picked")); press("Pick Birthday"); assertTrue(shows("2 picked")); shoot("videos-search")
        find("nothing like it"); assertTrue(shows("No matches")); press("Clear"); settle(600); assertTrue(shows("Garden in spring"))
        press("Clear the picks"); assertEquals(0, picks())
        val order = SemanticsMatcher("the order") { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.startsWith("Sorted by") } }
        // 2.2.1: at the bottom left, across from +, as high as it; the search has its row for itself.
        val at = compose.onNode(order).fetchSemanticsNode().boundsInRoot
        val plus = compose.onNode(SemanticsMatcher("+") { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().contains("Add videos") }).fetchSemanticsNode().boundsInRoot
        val search = compose.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        assertEquals(plus.center.y, at.center.y, 2f); assertTrue("left of +", at.right < plus.left); assertTrue("under the search", at.top > search.bottom)
        tap(order); tap(hasText("Name A–Z"))
        assertTrue(shows("Name ↑")); assertTrue(shows("Birthday")); assertFalse("the last by name is further down", shows("River walk"))
    }

    @Test fun `all of them asks to stop the broadcast`() {
        live(n = 2)
        assertTrue(shows("2 on now")); assertFalse(shows("+"))
        press("Open Videos"); press("Pick Mountain timelapse"); press("Pick Garden in spring"); tap(hasText("Remove"))
        assertTrue(shows("Stop broadcast?")); assertEquals(2, on!!.items.size)
        tap(hasText("Keep going")); assertEquals("the ticks are still there", 2, picks()); assertNotNull(on)
        tap(hasText("Remove")); tap(hasText("Stop")); settle(4_000)
        assertNull(on); assertTrue("back on the Broadcast page", shows("New broadcast"))
    }

    @Test fun `more are added from here`() {
        live()
        assertFalse(shows("Add videos")); press("Open Videos"); press("Add videos"); settle(600)
        assertTrue(shows("Add to the broadcast")); assertTrue(shows("Folder")); shoot("videos-add", all = true)
    }

    @Test @Config(sdk = [36], qualifiers = "w320dp-h700dp-xhdpi", fontScale = 1.3f) fun `on a narrow phone with large text`() {
        live(look = "orchid"); shoot("videos-card-narrow"); press("Open Videos"); press("Pick Mountain timelapse"); assertTrue(shows("1 picked")); shoot("videos-narrow")
    }

    @Test fun `the Watch page finds and sorts too, and plays on in the order shown`() {
        var played: Pair<List<String>, Int>? = null
        page(scroll = false) {
            dev.nostafobic.qefto.watch.WatchFiles("Movie night", "Pixel 8", many().map { it.json() }, thumb = { id -> scene(id.removePrefix("w").toInt() + 3, 480, 270) }) { list, i ->
                played = list.map { it: JSONObject -> it.getString("id") } to i }
        }
        shoot("videos-watch")
        find("holiday"); assertFalse(shows("Birthday"))
        tap(SemanticsMatcher("the order") { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.startsWith("Sorted by") } })
        compose.onAllNodes(hasText("Longest first") and hasClickAction()).fetchSemanticsNodes().let { assertEquals(1, it.size) }
        tap(hasText("Longest first")); press("Play Holiday 7")
        assertEquals("the longest first, only what was found", listOf("w13", "w12", "w11", "w10", "w9", "w8", "w7", "w6") to 1, played)
    }
}

/** The studio on its own, as the screen share's notice opens it: no frame around it, so it shows the ticked videos' bar itself. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class Videos211StudioTest {
    @get:org.junit.Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<BroadcastActivity>()
    private var hub: HubRuntime? = null
    @org.junit.After fun off() { HubService.current.value = null; hub?.close() }

    private fun settle(ms: Long = 1_200) {
        val end = System.currentTimeMillis() + ms / 2
        while (System.currentTimeMillis() < end) { Thread.sleep(8); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(40)); compose.mainClock.advanceTimeBy(40) }
    }
    private fun press(label: String) { compose.onNode(SemanticsMatcher("does $label") { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }).performSemanticsAction(SemanticsActions.OnClick); settle() }

    @Test fun `the bar for ticked videos shows here too`() {
        compose.mainClock.autoAdvance = false
        hub = HubRuntime(org.robolectric.RuntimeEnvironment.getApplication(), port = 31125)
        compose.runOnUiThread { HubService.current.value = hub }
        hub!!.broadcast.start("Movie night", listOf("a", "b", "c").map { BroadcastItem(it, "$it.mp4", "video/mp4", 10, opener = { throw java.io.IOException() }) }, 4)
        settle(3_000)
        press("Open Videos"); press("Pick b")
        val remove = compose.onNode(hasText("Remove") and hasClickAction()).fetchSemanticsNode()
        assertTrue("on the screen, at its foot", remove.boundsInRoot.let { it.height > 0 && it.bottom <= compose.activity.window.decorView.height && it.top > compose.activity.window.decorView.height * 0.8f })
        compose.onNode(hasText("Remove") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick); settle()
        assertEquals(listOf("a", "c"), hub!!.broadcast.current!!.items.map { it.id })
    }
}
