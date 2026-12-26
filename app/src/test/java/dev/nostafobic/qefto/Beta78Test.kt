package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import dev.nostafobic.qefto.ui.shell.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta78, from the owner's three recordings: on a tab with views (Broadcast, Share, Clean) the title and the switch
 * stay still and whole while the view changes, the switch sits in one place on every view, a page swipe changes the tab
 * and dragging the switch changes the view. Frames: app/build/screenshots/beta78-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta78Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val store get() = GrabStore.get(compose.activity)

    @After fun reset() { store.setPreferences { it.copy(motion = "classic", bar = "glass") } }

    private fun app(start: Destination, bar: String = "glass") {
        store.setPreferences { it.copy(bar = bar, motion = "classic") }
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoApp(store, Incoming(), {}, start) }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
    }

    private fun settle() { compose.mainClock.advanceTimeBy(1_200); compose.waitForIdle() }
    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun boundsOf(text: String): List<Rect> = compose.onAllNodesWithText(text).fetchSemanticsNodes().map { it.boundsInRoot }

    private fun frame(): Bitmap {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun sheet(frames: List<Bitmap>, name: String, top: Float = 0f, height: Float = 1f) {
        val scale = 0.4f
        val crop = frames.map { Bitmap.createBitmap(it, 0, (it.height * top).toInt(), it.width, (it.height * height).toInt()) }
        val w = (crop[0].width * scale).toInt(); val h = (crop[0].height * scale).toInt()
        val out = Bitmap.createBitmap(w * crop.size + 6 * (crop.size - 1), h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(android.graphics.Color.DKGRAY)
        crop.forEachIndexed { i, f -> canvas.drawBitmap(Bitmap.createScaledBitmap(f, w, h, true), (i * (w + 6)).toFloat(), 0f, Paint(Paint.FILTER_BITMAP_FLAG)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** How different two pictures are inside [area] (share of pixels that differ clearly). */
    private fun difference(a: Bitmap, b: Bitmap, area: Rect): Float {
        var off = 0; var all = 0
        for (y in area.top.toInt() until area.bottom.toInt().coerceAtMost(a.height) step 2) for (x in area.left.toInt() until area.right.toInt().coerceAtMost(a.width) step 2) {
            all++
            val p = a.getPixel(x, y); val q = b.getPixel(x, y)
            val d = kotlin.math.abs((p shr 16 and 255) - (q shr 16 and 255)) + kotlin.math.abs((p shr 8 and 255) - (q shr 8 and 255)) + kotlin.math.abs((p and 255) - (q and 255))
            if (d > 60) off++
        }
        return off.toFloat() / all.coerceAtLeast(1)
    }

    @Test fun theTitleAndTheSwitchStayStillAndWholeWhileTheViewChanges() {
        app(Destination.HubBroadcast)
        val title = compose.onAllNodes(isHeading()).fetchSemanticsNodes().first().boundsInRoot
        val switch = boundsOf("Go live").single()
        val settled = frame()
        // 2.2.1: the switch stands beside the title (it was a row under it), above the view's own line.
        val line = boundsOf("Stream your videos or screen to the devices connected to this hub.").single()
        assertTrue("switch beside the title", switch.left >= title.right && switch.center.y in title.top..title.bottom && switch.bottom < line.top)
        val frames = mutableListOf(settled)
        compose.onNodeWithText("Watch").performClick()
        val band = Rect(0f, title.top - 8f, settled.width.toFloat(), switch.bottom + 6f)
        for (step in 1..8) {
            compose.mainClock.advanceTimeBy(40)
            compose.waitForIdle()
            // Both views' switches (the leaving one is still laid out) sit exactly where the first one did.
            boundsOf("Go live").forEach { assertEquals("switch moved at step $step", switch.top, it.top, 0.5f) }
            val now = frame()
            frames += now
            // The band (title and switch) is whole: apart from the highlight sliding, it looks as it did. Before beta78 the
            // leaving and arriving switches were each cut at their page's edge.
            val titleArea = Rect(0f, title.top - 4f, title.right, title.bottom + 4f)
            assertTrue("title changed at step $step", difference(settled, now, titleArea) < 0.01f)
        }
        settle()
        frames += frame()
        assertTrue(shows("Connect to a hub first"))
        assertEquals(switch.top, boundsOf("Go live").single().top, 0.5f)
        sheet(frames, "beta78-views-band", top = band.top / settled.height - 0.01f, height = (band.height + 40f) / settled.height)
        sheet(frames, "beta78-views-change")
    }

    @Test fun aSwipeOnTheWholePageChangesTheTabEvenOnTheSecondView() {
        app(Destination.HubBroadcast)
        compose.onNodeWithText("Watch").performClick()
        settle()
        assertTrue(shows("Connect to a hub first"))
        // From the second view, a swipe back goes to the tab before (Share), not to the first view.
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.2f, height * 0.6f), Offset(width * 0.8f, height * 0.6f), 220) }
        settle()
        assertFalse("Broadcast → Share, not Go live", shows("Go live"))
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.8f, height * 0.6f), Offset(width * 0.2f, height * 0.6f), 220) }
        settle()
        assertTrue("back on Broadcast", shows("Go live"))
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.8f, height * 0.6f), Offset(width * 0.2f, height * 0.6f), 220) }
        settle()
        // Broadcast is the last tab since Settings left the bar (N-367): it stays, on the view it was on.
        assertTrue("still Broadcast, on Watch", shows("Go live") && shows("Connect to a hub first"))
    }

    @Test fun draggingTheSwitchChangesTheViewButNotTheTab() {
        app(Destination.HubBroadcast)
        val switch = boundsOf("Go live").single()
        val frames = mutableListOf(frame())
        compose.onRoot().performTouchInput {
            val y = (switch.top + switch.bottom) / 2f
            down(Offset(switch.center.x, y))
            repeat(8) { moveBy(Offset(switch.width / 8f, 0f), 30) }
        }
        compose.mainClock.advanceTimeBy(60); compose.waitForIdle()
        frames += frame()
        compose.onRoot().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(80); compose.waitForIdle()
        frames += frame()
        settle()
        frames += frame()
        assertTrue("the Watch view", shows("Connect to a hub first"))
        assertTrue("still Broadcast", shows("Go live"))
        sheet(frames, "beta78-switch-drag", top = (switch.top - 40f) / frames[0].height, height = 0.12f)
        // A short drag that doesn't reach the other half springs back.
        compose.onRoot().performTouchInput {
            val y = (switch.top + switch.bottom) / 2f
            down(Offset(boundsOf("Watch").single().center.x, y)); moveBy(Offset(-switch.width * 0.25f, 0f), 60); up()
        }
        settle()
        assertTrue("still Watch", shows("Connect to a hub first"))
    }

    private fun tab(label: String): Rect = compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(label) and
        androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab))
        .fetchSemanticsNodes().first().boundsInRoot

    /** From the first to the last pixel close to [color] along row [y] (icons inside don't break it). */
    private fun extent(b: Bitmap, y: Int, color: Int): Int {
        var first = -1; var last = -1
        for (x in 0 until b.width) {
            val p = b.getPixel(x, y)
            val d = kotlin.math.abs((p shr 16 and 255) - (color shr 16 and 255)) + kotlin.math.abs((p shr 8 and 255) - (color shr 8 and 255)) + kotlin.math.abs((p and 255) - (color and 255))
            if (d < 40) { if (first < 0) first = x; last = x }
        }
        return if (first < 0) 0 else last - first + 1
    }

    /**
     * beta89: the Meniscus ball takes each tab's own colour and blends between them as it rolls, so it's found by any
     * colour on that path (the Light theme's tab colours, in order).
     */
    private val ballPath by lazy {
        val p = dev.nostafobic.qefto.design.QeftoLooks.of("light").palette
        dev.nostafobic.qefto.design.meniscusColours(p, if (p.hero.luminance() < 0.3f) p.hero else androidx.compose.ui.graphics.Color(0xFF141518))
            .map { it.toArgb() }.let { if (it.size == 1) it + it else it } // beta94: one colour, the accent
    }

    private fun onBallPath(p: Int): Boolean = ballPath.zipWithNext().any { (a, b) ->
        // The nearest point to p on the straight line from colour a to colour b.
        val ar = (a shr 16 and 255).toFloat(); val ag = (a shr 8 and 255).toFloat(); val ab = (a and 255).toFloat()
        val dr = (b shr 16 and 255) - ar; val dg = (b shr 8 and 255) - ag; val db = (b and 255) - ab
        val pr = (p shr 16 and 255) - ar; val pg = (p shr 8 and 255) - ag; val pb = (p and 255) - ab
        val t = ((pr * dr + pg * dg + pb * db) / (dr * dr + dg * dg + db * db).coerceAtLeast(1f)).coerceIn(0f, 1f)
        kotlin.math.abs(pr - dr * t) + kotlin.math.abs(pg - dg * t) + kotlin.math.abs(pb - db * t) < 40
    }

    private fun ballExtent(b: Bitmap, y: Int): Int {
        var first = -1; var last = -1
        for (x in 0 until b.width) if (onBallPath(b.getPixel(x, y))) { if (first < 0) first = x; last = x }
        return if (first < 0) 0 else last - first + 1
    }

    private fun ballRun(b: Bitmap, y: Int): Int {
        var best = 0; var now = 0
        for (x in 0 until b.width) { if (onBallPath(b.getPixel(x, y))) { now++; best = maxOf(best, now) } else now = 0 }
        return best
    }

    /** The longest run of pixels along row [y] that are close to [color]. */
    private fun run(b: Bitmap, y: Int, color: Int, from: Int = 0, to: Int = b.width): Int {
        var best = 0; var now = 0
        for (x in from until to) {
            val p = b.getPixel(x, y)
            val d = kotlin.math.abs((p shr 16 and 255) - (color shr 16 and 255)) + kotlin.math.abs((p shr 8 and 255) - (color shr 8 and 255)) + kotlin.math.abs((p and 255) - (color and 255))
            if (d < 40) { now++; best = maxOf(best, now) } else now = 0
        }
        return best
    }

    @Test fun theGlassBarsPillStretchesAsItTravelsAndADragAlongTheBarSwitches() {
        // The Files side: four tabs, the full bar (a side with three has a shorter one since N-367, so its pill travels less).
        app(Destination.Files)
        val first = tab("Browse")
        val y = ((first.top + first.bottom) / 2f).toInt()
        val rest = frame()
        val pill = rest.getPixel(((first.left + first.right) / 2f).toInt(), y - 30)
        val restWidth = run(rest, y - 30, pill)
        val frames = mutableListOf(rest)
        compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Apps")).fetchSemanticsNodes().let { assertTrue(it.isNotEmpty()) }
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Apps") and
            androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)).performClick()
        var widest = 0
        repeat(9) {
            compose.mainClock.advanceTimeBy(40); compose.waitForIdle()
            val f = frame(); frames += f
            widest = maxOf(widest, run(f, y - 30, pill))
        }
        settle()
        frames += frame()
        sheet(frames, "beta78-glass-pill", top = (first.top - 20f) / rest.height, height = (first.height + 40f) / rest.height)
        // On its way the pill is far longer than a resting one: its leading edge runs ahead, the trailing edge follows.
        // (1.25 when it ran from Download to Settings; Apps is a shorter name than Browse, so the pill also narrows on its way.)
        assertTrue("widest $widest vs resting $restWidth", widest > restWidth * 1.15f)

        // Drag along the bar from Apps back to the second tab: it shows each tab it passes, and chooses on letting go.
        val apps = tab("Apps"); val search = tab("Search")
        val dragFrames = mutableListOf<Bitmap>()
        compose.onRoot().performTouchInput {
            down(Offset((apps.left + apps.right) / 2f, (apps.top + apps.bottom) / 2f))
            val steps = 10
            val dx = ((search.left + search.right) / 2f - (apps.left + apps.right) / 2f) / steps
            repeat(steps) { moveBy(Offset(dx, 0f), 30) }
        }
        compose.mainClock.advanceTimeBy(200); compose.waitForIdle()
        dragFrames += frame()
        assertTrue("before letting go: still on Apps", shows("Back up your apps' install files"))
        compose.onRoot().performTouchInput { up() }
        settle()
        dragFrames += frame()
        assertTrue("let go over Search: Search", !shows("Back up your apps' install files") && shows("Allow access to your files"))
        sheet(dragFrames, "beta78-glass-drag", top = (first.top - 20f) / rest.height, height = (first.height + 40f) / rest.height)
    }

    @Test fun theMeniscusBallGoesAsADropAndLandsWithASplash() {
        app(Destination.Download, bar = "meniscus")
        val first = tab("Download")
        // The ball's centre sits on the bar's top edge, 1 dp down (MeniscusTabBar); a row through its upper half.
        val density = compose.activity.resources.displayMetrics.density
        val cy = (first.top + 1f * density).toInt()
        val rowY = (cy - 25f * density * 0.3f).toInt()
        val rest = frame()
        val restRun = ballRun(rest, rowY)
        val frames = mutableListOf(rest)
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Library") and
            androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab)).performClick()
        var longest = 0
        val runs = mutableListOf(ballExtent(rest, rowY))
        repeat(28) {
            compose.mainClock.advanceTimeBy(16); compose.waitForIdle()
            val f = frame(); if (it % 2 == 1) frames += f
            val r = ballExtent(f, rowY)
            runs += r
            longest = maxOf(longest, r)
        }
        // beta79 (owner: "it lags and jitters"): frame to frame the drop's length changes by small steps only, no pop as its
        // tail appears or vanishes.
        val jumps = runs.zipWithNext { a, b -> kotlin.math.abs(b - a) }
        assertTrue("steps $runs", jumps.max() <= runs[0] * 0.25f)
        settle()
        frames += frame()
        val barTop = (first.top - 30f * density)
        sheet(frames, "beta78-meniscus-drop", top = barTop / rest.height, height = (first.height + 34f * density) / rest.height)
        // Mid-way the ball is a drop: stretched, with its tail behind, longer than the round ball.
        assertTrue("drop $longest vs ball $restRun", longest > restRun * 1.25f)
        val end = frames.last()
        // 2.1.0 rc3 list, item 7: the ball's icon is Phosphor's filled one now (QEFTO's own outline before), which splits
        // the ball's colour along the row; its width from edge to edge doesn't care what's inside.
        val endWidth = ballExtent(end, rowY)
        val restWidth = ballExtent(rest, rowY)
        assertTrue("it landed round again: $endWidth vs $restWidth", kotlin.math.abs(endWidth - restWidth) <= restWidth * 0.08f + 2)
        assertTrue(shows("Videos and songs"))
    }

    private fun shell(content: @androidx.compose.runtime.Composable () -> Unit) = compose.setContent {
        dev.nostafobic.qefto.design.QeftoTheme(glass = dev.nostafobic.qefto.design.GlassStyle()) {
            dev.nostafobic.qefto.ui.shell.QeftoScaffold(dev.nostafobic.qefto.ui.shell.Side.Cloud, Destination.CloudSettings,
                listOf(dev.nostafobic.qefto.design.GlassTab("cloud-settings", "Settings", R.drawable.ic_settings)), {},
                dev.nostafobic.qefto.design.ToastState(), dev.nostafobic.qefto.ui.shell.TitleCollapse(), {}, {}) { _ -> content() }
        }
    }

    private fun shot(name: String) {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { frame().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun choosingABackupFolderIsAFullPage() {
        val root = android.os.Environment.getExternalStorageDirectory()
        listOf("DCIM/Camera", "DCIM/Screenshots", "Documents/Work", "Music").forEach { File(root, it).mkdirs() }
        var picked: File? = null
        var closed = 0
        shell { BackupFolderPage(close = { closed++ }) { picked = it } }
        compose.waitUntil(10_000) { shows("DCIM") }
        assertTrue(shows("Choose a folder"))
        compose.onNodeWithText("Back up all of Internal storage").assertExists()
        shot("beta78-backup-folders")
        compose.onNodeWithText("DCIM").performClick()
        compose.waitUntil(10_000) { shows("Camera") }
        compose.mainClock.advanceTimeBy(800); compose.waitForIdle()
        assertTrue("inside DCIM", shows("Back up DCIM"))
        shot("beta78-backup-folders-dcim")
        compose.onNodeWithText("Camera").performClick()
        compose.waitUntil(10_000) { shows("Back up Camera") }
        compose.onNodeWithText("Back up Camera").performClick()
        assertEquals(File(root, "DCIM/Camera").path, picked?.path)
        // Back goes up a folder at a time, then closes the page.
        compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeBy(800); compose.waitForIdle()
        assertTrue("back in DCIM", shows("Back up DCIM"))
        compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeBy(800); compose.waitForIdle()
        assertTrue(shows("Choose a folder"))
        compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        assertEquals(1, closed)
    }

    @Test fun numbersRollAndToastsDrawTheirTickOrShake() {
        var count by androidx.compose.runtime.mutableIntStateOf(98)
        val toast = dev.nostafobic.qefto.design.ToastState()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            dev.nostafobic.qefto.design.QeftoTheme(glass = dev.nostafobic.qefto.design.GlassStyle()) {
                androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(24.dp)) {
                    dev.nostafobic.qefto.design.RollingText("$count of 3,400", style = dev.nostafobic.qefto.design.Qefto.type.title)
                    dev.nostafobic.qefto.design.GlassToastHost(toast)
                }
            }
        }
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        // TalkBack reads it whole.
        compose.onNodeWithText("98 of 3,400").assertExists()
        val frames = mutableListOf(frame())
        count = 99; compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        count = 100
        toast.show("Saved to Downloads / QEFTO")
        repeat(6) { compose.mainClock.advanceTimeBy(50); compose.waitForIdle(); frames += frame() }
        compose.onNodeWithText("100 of 3,400").assertExists()
        toast.show("Couldn't save it.", error = true)
        repeat(6) { compose.mainClock.advanceTimeBy(50); compose.waitForIdle(); frames += frame() }
        sheet(frames, "beta78-rolling-and-toasts", top = 0f, height = 0.3f)
    }
}
