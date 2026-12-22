package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.GlassSegmented
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.GlassTabBar
import dev.nostafobic.qefto.design.GlassToastHost
import dev.nostafobic.qefto.design.MeniscusTabBar
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.qeftoBackdrop
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * rc8: the owner's list: red dots where something runs or waits for an answer (and on its section), gone once you go
 * there; the notice card only moves sideways.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc8Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    @Before fun clean() { TabDots.reset() }
    @After fun forget() { TabDots.reset() }

    private fun frame(): Bitmap {
        compose.waitForIdle()
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Red dots
    // ---------------------------------------------------------------------------------------------------------------

    @Test fun aDotStaysUntilYouGoThere() {
        var book = DotBook().report("queue", setOf("a"))
        assertTrue("something new running", book.dot("queue"))
        book = book.look("queue")
        assertFalse("gone once you're there", book.dot("queue"))
        book = book.report("queue", setOf("a", "b"))
        assertFalse("what starts while you look is seen", book.dot("queue"))
        book = book.leave("queue").report("queue", setOf("a", "b", "c"))
        assertTrue("what starts after you left lights it again", book.dot("queue"))
        book = book.report("queue", setOf("a", "b"))
        assertFalse("and it goes out when that one finishes", book.dot("queue"))
        book = book.report("queue", setOf("c"))
        assertTrue("an id that finished and came back is new again", book.dot("queue"))
        assertFalse("a place nobody reported has no dot", book.dot("cloud-backup"))
    }

    @Test fun filesAskingToComeInMarkShareAndReceiveButNotSend() {
        fun file(id: String, phase: Sharing.InPhase) = Sharing.Incoming(id, "$id.jpg", "image/jpeg", 10, "hub", "Hub", phase)
        DotSources.incoming(listOf(file("1", Sharing.InPhase.Asking), file("2", Sharing.InPhase.Saved)))
        val book = TabDots.dots.value
        assertTrue(book.dot(DotSources.SHARE))
        assertTrue(book.dot(DotSources.SHARE_RECEIVE))
        // Going to the Share tab clears its dot, but Receive keeps its own until it's opened.
        TabDots.look(DotSources.SHARE)
        assertFalse(TabDots.dots.value.dot(DotSources.SHARE))
        assertTrue(TabDots.dots.value.dot(DotSources.SHARE_RECEIVE))
        TabDots.look(DotSources.SHARE_RECEIVE)
        assertFalse(TabDots.dots.value.dot(DotSources.SHARE_RECEIVE))
        TabDots.leave(DotSources.SHARE); TabDots.leave(DotSources.SHARE_RECEIVE)
        // 2.0.1 part 2 (item 11): a file on its way is running work: the progress mark shows it, no dot.
        DotSources.incoming(listOf(file("3", Sharing.InPhase.Receiving)))
        assertFalse(TabDots.dots.value.dot(DotSources.SHARE))
        assertFalse(TabDots.dots.value.dot(DotSources.SHARE_RECEIVE))
        // Everything done: no dots.
        DotSources.incoming(emptyList())
        assertFalse(TabDots.dots.value.dot(DotSources.SHARE))
    }

    @Test fun theTabBarsAndTheSectionSwitchShowTheDot() {
        val tabs = listOf(
            GlassTab("download", "Download", R.drawable.ic_download),
            GlassTab("queue", "Queue", R.drawable.ic_queue, badge = 2, dot = true),
            GlassTab("library", "Library", R.drawable.ic_library, dot = true),
            GlassTab("settings", "Settings", R.drawable.ic_settings),
        )
        var meniscus by mutableStateOf(false)
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("dark")) {
                Box(Modifier.fillMaxSize().qeftoBackdrop()) {
                    Column(Modifier.fillMaxWidth().padding(QeftoSpace.l)) {
                        GlassSegmented(listOf(1 to "Send", 2 to "Receive", 3 to "Clipboard"), 1, {}, Modifier.fillMaxWidth(), dots = setOf(2))
                    }
                    if (meniscus) MeniscusTabBar(tabs, "download", {}, Modifier.align(Alignment.BottomCenter).padding(24.dp).fillMaxWidth())
                    else GlassTabBar(tabs, "download", {}, Modifier.align(Alignment.BottomCenter).padding(24.dp).fillMaxWidth())
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithContentDescription("Queue, 2 active, something new").assertExists()
        compose.onNodeWithContentDescription("Library, something new").assertExists()
        compose.onNodeWithContentDescription("Download").assertExists()
        assertEquals("one section marked", 1, compose.onAllNodesWithContentDescription("something new", useUnmergedTree = true).fetchSemanticsNodes().size)
        // The label itself (the option merges its words and dot for a screen reader).
        val receive = compose.onAllNodesWithText("Receive", useUnmergedTree = true)[0].getBoundsInRoot()
        val dot = compose.onNodeWithContentDescription("something new", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("the section's dot sits just after Receive", dot.left >= receive.right && dot.left < receive.right + 12.dp)
        save(frame(), "rc8-dots-glass")
        meniscus = true
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithContentDescription("Library, something new").assertExists()
        save(frame(), "rc8-dots-meniscus")
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The hub's web pages
    // ---------------------------------------------------------------------------------------------------------------

    private val hub = File("src/main/assets/hub").takeIf { it.isDirectory } ?: File("app/src/main/assets/hub")

    @Test fun notEncryptedHasACloseButtonAndGoesAfterFiveSeconds() {
        val index = File(hub, "index.html").readText()
        assertTrue(index.contains("id=\"plain-note-close\"") && index.contains("aria-label=\"Dismiss\""))
        val js = File(hub, "hub.js").readText()
        assertTrue(js.contains("by(\"plain-note-close\").addEventListener(\"click\", hide)"))
        assertTrue(js.contains("if (!note.hidden) setTimeout(hide, 5000)"))
        // It floats over the page instead of pushing it down.
        assertTrue(File(hub, "hub.css").readText().contains(".dock{position:fixed;"))
        assertTrue("in the dock with the page's messages (checkup part 4, A2)",
            Regex("class=\"dock\">\\s*<p id=\"plain-note\".*?</p>\\s*<div id=\"toast\"", RegexOption.DOT_MATCHES_ALL).containsMatchIn(index))
    }

    @Test fun theWebPagesAreSizedByTheScreenNotInPixels() {
        for (name in listOf("hub.css", "watch.css")) {
            val css = File(hub, name).readText()
            // Outside media queries, only hairlines (borders, 1.5 px strokes) and the root's own sizes are in px.
            val outside = css.replace(Regex("@media[^{]*"), "")
            val px = Regex("(?<![\\w.#])-?(\\d*\\.?\\d+)px").findAll(outside).map { it.groupValues[1].toFloat() }.filter { it > 1.5f }.toList()
            assertTrue("$name: lengths in px: $px", px.all { it in setOf(11.25f, 12f, 15f, 16f, 17f) })
            // The root's size is a share of the screen, and an upright phone always takes the phone layout.
            assertTrue(name, css.contains("@media (orientation:portrait) and (pointer:coarse){\n  :root{font-size:min("))
            assertTrue(name, Regex("max-width:6[45]0px\\),\\(orientation:portrait\\) and \\(pointer:coarse\\)").containsMatchIn(css))
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // The notice card moves only sideways
    // ---------------------------------------------------------------------------------------------------------------

    @Test fun theCardOnlySwipesSideways() {
        val toast = ToastState()
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("light")) {
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxWidth().padding(start = QeftoSpace.l, end = QeftoSpace.l, top = 40.dp)) { GlassToastHost(toast) }
                }
            }
        }
        compose.runOnIdle { toast.show("Saved to Downloads", glyph = dev.nostafobic.qefto.design.ToastGlyph.Download) }
        compose.mainClock.advanceTimeBy(900)
        val before = compose.onNodeWithText("Saved to Downloads").getBoundsInRoot()
        compose.onNodeWithText("Saved to Downloads").performTouchInput { swipeDown() }
        compose.mainClock.advanceTimeBy(600)
        assertNotNull("a swipe down doesn't dismiss it", toast.current)
        compose.onNodeWithText("Saved to Downloads").performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(600)
        assertNotNull("nor does a swipe up", toast.current)
        val after = compose.onNodeWithText("Saved to Downloads").getBoundsInRoot()
        assertEquals("and the card stayed put", before.top, after.top)
        compose.onNodeWithText("Saved to Downloads").performTouchInput { swipeLeft() }
        compose.mainClock.advanceTimeBy(600)
        assertNull("a swipe to the side dismisses it", toast.current)
    }
}
