package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.MeniscusTabBar
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.meniscusEdge
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.Side
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.random.Random

/**
 * beta76: the owner's crash log (changing tabs closed QEFTO: the Meniscus ball's fading icon looked up a tab of the
 * side it had just left), the Meniscus dip beside the ball over the end tabs (owner's screenshots), and swiping between
 * pages "all over the app". Pictures: app/build/screenshots/beta76-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta76Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val store get() = GrabStore.get(compose.activity)

    @After fun reset() { store.setPreferences { it.copy(motion = "classic", bar = "glass") } }

    private val media = listOf(GlassTab("download", "Download", R.drawable.ic_download), GlassTab("queue", "Queue", R.drawable.ic_queue),
        GlassTab("library", "Library", R.drawable.ic_library), GlassTab("media-settings", "Settings", R.drawable.ic_settings))
    private val hub = listOf(GlassTab("hub", "Hub", R.drawable.ic_hub), GlassTab("hub-share", "Share", R.drawable.ic_share),
        GlassTab("hub-broadcast", "Broadcast", R.drawable.ic_cast), GlassTab("hub-clipboard", "Clipboard", R.drawable.ic_clipboard),
        GlassTab("hub-settings", "Settings", R.drawable.ic_settings))

    /** The owner's crash, exactly: the tabs change (another side) while the ball's icon is still fading. */
    @Test fun theBallsIconSurvivesAChangeOfSide() {
        var tabs by mutableStateOf(media)
        var selected by mutableStateOf("media-settings")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Light) {
                Box(Modifier.fillMaxSize().background(QeftoColors.Background), contentAlignment = Alignment.BottomCenter) {
                    MeniscusTabBar(tabs, selected, { selected = it }, Modifier.fillMaxWidth().padding(QeftoSpace.l))
                }
            }
        }
        compose.mainClock.advanceTimeBy(800)
        // A tab change starts the ball rolling and its icon fading; the side changes at every moment of that, frame by
        // frame (the owner changed tabs right after changing sides).
        for (delay in 0L..520L step 16L) {
            tabs = media; selected = "download"
            compose.mainClock.advanceTimeBy(1_500)
            selected = "media-settings"
            compose.mainClock.advanceTimeBy(delay)
            tabs = hub; selected = "hub"
            repeat(20) { compose.mainClock.advanceTimeByFrame() }
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        assertTrue("the ball names the chosen tab", compose.onAllNodesWithText("Hub").fetchSemanticsNodes().isNotEmpty())
    }

    /** The end tabs: the dip sits right under the ball, the flat top stays flat, and the ends stay round. */
    @Test fun theDipSitsUnderTheBallOverTheEndTabs() {
        val width = 1_000f; val height = 192f; val ballR = 75f
        val gap = height / 2 + ballR * 1.45f * 1.15f
        val spacing = (width - gap * 2) / 3
        for (i in 0..3) {
            val bx = gap + spacing * i
            val edge = meniscusEdge(width, height, bx, ballR)
            // The dip's lowest point (within a ball's width of it; the rounded ends are as low at the very edge).
            val deepest = ((bx - ballR).toInt()..(bx + ballR).toInt()).maxBy { edge(it.toFloat()) }.toFloat()
            assertEquals("tab $i: the dip's lowest point is under the ball", bx, deepest, 4f)
            assertTrue("tab $i: deep enough to cradle the ball", edge(bx) >= ballR * 1.2f)
            // Both sides of the ball rise away from it: no lump of bar beside the ball (what the owner saw).
            assertTrue("tab $i: lower under the ball than beside it", edge(bx) > edge(bx - ballR) && edge(bx) > edge(bx + ballR))
            // From the rounded end to the dip the edge only falls or only rises: no horn of bar between them.
            val toBall = if (bx < width / 2) (0..bx.toInt()).map { edge(it.toFloat()) } else (bx.toInt()..width.toInt()).map { edge(it.toFloat()) }.reversed()
            val turns = toBall.zipWithNext { a, b -> b - a }.filter { kotlin.math.abs(it) > 0.05f }.zipWithNext { a, b -> (a > 0) != (b > 0) }.count { it }
            assertTrue("tab $i: one smooth valley from the end to the ball ($turns turns)", turns <= 1)
        }
        val middle = meniscusEdge(width, height, gap, ballR)
        assertEquals("away from the ball the top is flat", 0f, middle(width * 0.7f), 0.001f)
        assertEquals("the right end is still round", height / 2, middle(width), 0.5f)
        drawBars()
    }

    /** Pictures of the bar over each tab, light and dark (beta76-meniscus-tabs.png). */
    private fun drawBars() {
        val shots = mutableListOf<Bitmap>()
        var selected by mutableStateOf("download")
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Light) {
                Box(Modifier.fillMaxSize().background(QeftoColors.Background), contentAlignment = Alignment.BottomCenter) {
                    MeniscusTabBar(media, selected, { selected = it }, Modifier.fillMaxWidth().padding(QeftoSpace.l))
                }
            }
        }
        for (tab in media) {
            selected = tab.key
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1_500)
            compose.waitForIdle()
            val root = compose.activity.window.decorView
            val full = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            compose.runOnIdle { root.draw(Canvas(full)) }
            shots += Bitmap.createBitmap(full, 0, full.height - full.height / 6, full.width, full.height / 6)
        }
        sheet(shots, "beta76-meniscus-tabs", vertical = true)
    }

    private fun app(start: Destination, bar: String = "meniscus", motion: String = "classic") {
        store.setPreferences { it.copy(bar = bar, motion = motion) }
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoApp(store, Incoming(), {}, start) }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
    }

    private fun settle() { compose.mainClock.advanceTimeBy(1_200); compose.waitForIdle() }

    /** A sideways swipe across the middle of the page; [fraction] of the width, [ms] long. */
    private fun swipeSideways(left: Boolean, fraction: Float = 0.6f, ms: Long = 220) {
        compose.onRoot().performTouchInput {
            val y = height * 0.45f
            val from = if (left) width * (0.5f + fraction / 2) else width * (0.5f - fraction / 2)
            val to = if (left) width * (0.5f - fraction / 2) else width * (0.5f + fraction / 2)
            swipe(androidx.compose.ui.geometry.Offset(from, y), androidx.compose.ui.geometry.Offset(to, y), ms)
        }
        settle()
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    // 2.1.0 part 3 (N7): words each page shows on every visit (its explanation under the title goes once it's been left).
    private val downloadPage = "Media link"
    private val queuePage = "Analyze a link in Download to add your first item"
    private val libraryPage = "Videos and audio you download appear here"

    @Test fun swipingMovesBetweenTabsAndStopsAtTheEnds() {
        app(Destination.Download)
        assertTrue(shows(downloadPage))
        swipeSideways(left = true)
        assertTrue("swipe left: the next tab", shows(queuePage))
        swipeSideways(left = true); swipeSideways(left = true)
        assertTrue("Library, the last tab (Settings left the bar, N-367)", shows(libraryPage))
        swipeSideways(left = true)
        assertTrue("nothing after the last tab: it stays", shows(libraryPage))
        repeat(3) { swipeSideways(left = false) }
        assertTrue("back to the first tab", shows(downloadPage))
        swipeSideways(left = false)
        assertTrue("nothing before the first tab", shows(downloadPage))
        // A short, slow drag springs back; a flick goes.
        swipeSideways(left = true, fraction = 0.12f, ms = 600)
        assertTrue("a short drag stays", shows(downloadPage))
        swipeSideways(left = true, fraction = 0.15f, ms = 60)
        assertTrue("a quick flick goes", shows(queuePage))
    }

    @Test fun scrollingDownDoesntChangeTheTab() {
        app(Destination.MediaSettings)
        compose.onRoot().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * 0.5f, height * 0.75f), androidx.compose.ui.geometry.Offset(width * 0.55f, height * 0.25f), 300) }
        settle()
        assertTrue("still Settings, scrolled", shows("Download presets"))
        assertTrue("not another tab", !shows(queuePage) && !shows(downloadPage))
    }

    /** beta78 (owner chose "change the tab"): on a tab with views, a page swipe goes to the next tab, not the next view. */
    @Test fun aViewsPageSwipeChangesTheTab() {
        app(Destination.HubBroadcast)
        assertTrue(shows("Go live"))
        // Broadcast is the Hub's last tab since Settings left the bar (N-367).
        swipeSideways(left = true)
        assertTrue("nothing after the last tab: still Go live, not Watch", shows("Go live") && !shows("Connect to a hub first"))
        swipeSideways(left = false)
        assertTrue("the tab before, Share", !shows("Go live") && shows("Connect first"))
        swipeSideways(left = true)
        assertTrue("back on Broadcast, on its first view", shows("Go live") && shows("Broadcasting runs on this phone's hub"))
        shot("beta76-views-swipe")
    }

    /** Every tab of every side, by tapping and by swiping, with the owner's Meniscus bar and a springy motion style. */
    @Test fun everyTabOnEverySideWithTheMeniscusBar() {
        val sides = Side.entries.associateWith { it.tabs }
        app(Destination.Download, motion = "electric")
        var current = Side.Media
        for ((side, tabs) in sides) {
            if (side != current) { switchSide(current, side); current = side }
            compose.onNodeWithContentDescription("Qefto, ${side.title} side", substring = true).assertExists()
            for (tab in tabs) {
                compose.onAllNodesWithContentDescription(tab.label, substring = true).fetchSemanticsNodes().let { assertTrue("${side.title} › ${tab.label} has a tab", it.isNotEmpty()) }
                compose.onAllNodesWithContentDescription(tab.label, substring = true)[0].performClick()
                settle()
            }
            repeat(tabs.size) { swipeSideways(left = false) }
            repeat(tabs.size) { swipeSideways(left = true) }
        }
        shot("beta76-every-tab")
    }

    /** Hold the logo and pick another side, as the owner switches sides. */
    private fun switchSide(from: Side, to: Side) {
        compose.onNodeWithContentDescription("Qefto, ${from.title} side", substring = true).performTouchInput { longClick() }
        compose.mainClock.advanceTimeBy(900)
        compose.onAllNodesWithContentDescription(to.title).fetchSemanticsNodes()
        val pieces = compose.onAllNodesWithContentDescription(to.title)
        pieces[pieces.fetchSemanticsNodes().lastIndex].performClick()
        settle()
    }

    /**
     * A long, random walk through the app (the owner: "test everything … helps troubleshooting unknown bugs"): tabs
     * tapped, swipes both ways, short drags, scrolls, sides switched, the bar changed, with a fixed seed so a failure
     * can be replayed. Any crash fails the test.
     */
    @Test fun aLongRandomWalkThroughTheAppDoesntCrash() {
        app(Destination.Download)
        var side = Side.Media
        for (seed in SEEDS) {
        val random = Random(seed)
        repeat(160) { step ->
            when (random.nextInt(9)) {
                0, 1 -> {
                    val tabs = side.tabs
                    val tab = tabs[random.nextInt(tabs.size)]
                    compose.onAllNodesWithContentDescription(tab.label, substring = true).fetchSemanticsNodes()
                        .takeIf { it.isNotEmpty() }?.let { compose.onAllNodesWithContentDescription(tab.label, substring = true)[0].performClick() }
                    compose.mainClock.advanceTimeBy(random.nextLong(16, 700))
                }
                2, 3 -> swipeSideways(left = random.nextBoolean(), fraction = random.nextFloat() * 0.7f + 0.05f, ms = random.nextLong(40, 500))
                4 -> compose.onRoot().performTouchInput {
                    swipe(androidx.compose.ui.geometry.Offset(width * 0.5f, height * 0.7f), androidx.compose.ui.geometry.Offset(width * 0.5f, height * 0.3f), 200)
                }.also { compose.mainClock.advanceTimeBy(300) }
                5 -> {
                    val next = Side.entries[random.nextInt(Side.entries.size)]
                    if (next != side) { switchSide(side, next); side = next }
                }
                6 -> {
                    // Tap a tab and change side straight away, before the bar settles (how the owner's crash happened).
                    val tabs = side.tabs
                    compose.onAllNodesWithContentDescription(tabs.last().label, substring = true).fetchSemanticsNodes()
                        .takeIf { it.isNotEmpty() }?.let { compose.onAllNodesWithContentDescription(tabs.last().label, substring = true)[0].performClick() }
                    compose.mainClock.advanceTimeBy(40)
                    val next = Side.entries[(side.ordinal + 1) % Side.entries.size]
                    switchSide(side, next); side = next
                }
                7 -> {
                    val bar = if (random.nextBoolean()) "meniscus" else "glass"
                    val motion = listOf("classic", "playful", "calm", "crisp", "electric")[random.nextInt(5)]
                    store.setPreferences { it.copy(bar = bar, motion = motion) }
                    compose.mainClock.advanceTimeBy(300)
                }
                else -> compose.mainClock.advanceTimeBy(random.nextLong(16, 1_000))
            }
            compose.waitForIdle()
            if (step % 40 == 39) shot("beta76-walk-$seed-$step")
        }
        }
    }

    private companion object {
        /** Three walks of 160 steps each; a failure names its seed in the screenshots before it. */
        val SEEDS = listOf(76, 1, 2026)
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun sheet(frames: List<Bitmap>, name: String, vertical: Boolean) {
        val w = frames[0].width; val h = frames[0].height
        val out = if (vertical) Bitmap.createBitmap(w, h * frames.size, Bitmap.Config.ARGB_8888) else Bitmap.createBitmap(w * frames.size, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        frames.forEachIndexed { i, f -> canvas.drawBitmap(f, if (vertical) 0f else (i * w).toFloat(), if (vertical) (i * h).toFloat() else 0f, Paint()) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
