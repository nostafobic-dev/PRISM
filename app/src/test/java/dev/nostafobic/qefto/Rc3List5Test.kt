package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.GlassTabBar
import dev.nostafobic.qefto.design.LocalTipAnchors
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.TipAnchors
import dev.nostafobic.qefto.design.qeftoField
import dev.nostafobic.qefto.design.tipAnchor
import dev.nostafobic.qefto.ui.shell.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 2.1.0 rc3 list, part 5 (the owner's items 3, 15 and 14; N-337). Items 3 and 15 (the spotlight's ring and a tab's
 * circle) went with the owner's rc5 list (item 3, N-343: the hole is the element itself, Rc5List1Test); their walk
 * pictures stay, to compare. Item 14: the jobs mark grows in and shrinks out in place (it popped in and was gone in about
 * 90 ms). Pictures: rc3list5-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc3List5Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before fun fresh() {
        compose.activity.getSharedPreferences("qefto.tips", 0).edit().clear().commit()
        Tips.forget()
    }

    @After fun motionBack() {
        Settings.Global.putFloat(compose.activity.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }

    private fun shot(): Bitmap {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val px get() = compose.activity.resources.displayMetrics.density
    private fun dp(v: Float) = (v * px).toInt()

    private fun rgb(c: Int) = floatArrayOf(((c shr 16) and 0xFF).toFloat(), ((c shr 8) and 0xFF).toFloat(), (c and 0xFF).toFloat())
    private fun distance(a: Int, b: Int): Float = rgb(a).zip(rgb(b).toList()).map { (x, y) -> (x - y) * (x - y) }.sum().let { sqrt(it) }

    // ---- Items 3 and 15: the spotlight's walk (pictures) ---------------------------------------------------------------

    /** Pictures for the owner: the walk over a page and the real tab bar, in six themes, the card's step and a tab's step. */
    @Test fun ringPictures() {
        val tabs = listOf(GlassTab("files", "Files", R.drawable.ic_folder), GlassTab("clean", "Clean", R.drawable.ic_clean),
            GlassTab("search", "Search", R.drawable.ic_search), GlassTab("settings", "Settings", R.drawable.ic_settings))
        var look by mutableStateOf(QeftoLooks.Light)
        var walk by mutableStateOf<TipWalk?>(null)
        val anchors = TipAnchors()
        compose.setContent {
            key(look.key) {
                QeftoTheme(look = look) {
                    CompositionLocalProvider(LocalTipAnchors provides anchors) {
                        Box(Modifier.fillMaxSize().qeftoField(true)) {
                            Box(Modifier.padding(start = QeftoSpace.l, end = QeftoSpace.l, top = 140.dp).fillMaxWidth().height(132.dp)
                                .tipAnchor("files.storage", RoundedCornerShape(28.dp)).background(QeftoColors.Surface, RoundedCornerShape(28.dp)))
                            GlassTabBar(tabs, "files", {}, Modifier.align(Alignment.BottomCenter).padding(24.dp).fillMaxWidth())
                            TipLayer(anchors, null, walk, onBubbleDone = {}, onWalk = { walk = it })
                        }
                    }
                }
            }
        }
        listOf(QeftoLooks.Light, QeftoLooks.Linen, QeftoLooks.Pitlane, QeftoLooks.Dark, QeftoLooks.Orchid, QeftoLooks.Espresso).forEach { l ->
            compose.runOnIdle { look = l; walk = TipWalk("walk:Files", Tips.walks.getValue(dev.nostafobic.qefto.ui.shell.Side.Files).let { steps ->
                steps.map { if (it.anchor.startsWith(TAB_SPOT)) it.copy(anchor = "${TAB_SPOT}clean") else it }.take(2) }) }
            compose.waitForIdle()
            save(shot(), "rc3list5-walk-${l.key}-1")
            compose.onNodeWithText("Next").performClick()
            compose.waitForIdle()
            save(shot(), "rc3list5-walk-${l.key}-2")
        }
    }

    // ---- Item 14: the jobs mark's motion ------------------------------------------------------------------------------

    private val bar = Color(0xFF202020)
    private val neighbour = Color(0xFFC04040)

    private fun job() = WorkJob("files", JobKind.Copy, "Copying 12 items to Download", "clip.mp4", 3, 12, 0.5f, Destination.Files, false,
        JobStop.Tracked("files"))

    /** The mark beside a 36 dp neighbour at the top right, as in the top bar (its room opens to the left). */
    private fun markScene(jobs: () -> List<WorkJob>) {
        val ui = JobsUi()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                Box(Modifier.fillMaxSize().background(bar)) {
                    Row(Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 40.dp), horizontalArrangement = Arrangement.spacedBy(0.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        JobsMark(jobs(), ui, gap = QeftoSpace.s)
                        Box(Modifier.size(36.dp).background(neighbour))
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
    }

    /** How much the mark's own box (36 dp, left of the gap and the neighbour) differs from the bar. */
    private fun ink(b: Bitmap): Double {
        val right = b.width - dp(40f) - dp(36f) - dp(QeftoSpace.s.value)
        var sum = 0.0
        for (x in right - dp(36f) until right) for (y in dp(40f) until dp(76f)) sum += distance(b.getPixel(x, y), bar.toArgb())
        return sum
    }

    /** Whether anything but the neighbour shows over the neighbour's box (the mark slid over it before). */
    private fun neighbourClean(b: Bitmap): Boolean {
        val left = b.width - dp(40f) - dp(36f)
        for (x in left until left + dp(36f) step 3) for (y in dp(40f) until dp(76f) step 3) if (b.getPixel(x, y) != neighbour.toArgb()) return false
        return true
    }

    @Test fun theJobsMarkGrowsInAndShrinksOutInPlace() {
        var jobs by mutableStateOf(emptyList<WorkJob>())
        markScene { jobs }
        assertTrue(ink(shot()) < 1.0)
        compose.runOnIdle { jobs = listOf(job()); Snapshot.sendApplyNotifications() }
        val inFrames = (1..20).map { compose.mainClock.advanceTimeBy(32); shot() }
        compose.mainClock.advanceTimeBy(1_500)
        val full = ink(shot())
        // It comes in over its 400 ms: part-way after 100 ms, not yet whole after 200 ms, and never over its neighbour.
        inFrames.forEachIndexed { i, b -> assertTrue("frame $i: the neighbour stays clear", neighbourClean(b)) }
        val at = inFrames.map { ink(it) / full }
        save(inFrames[2], "rc3list5-jobsmark-in-96ms")
        assertTrue("in, 96 ms: ${at[2]}", at[2] in 0.05..0.8)
        assertTrue("in, 192 ms: ${at[5]}", at[5] in 0.3..0.97)
        // The ring draws itself in from empty: half its 0.5 isn't there yet after 160 ms.
        val ringAt = { b: Bitmap -> (0 until 8).count { k ->
            val right = b.width - dp(40f) - dp(36f) - dp(QeftoSpace.s.value)
            // Points along the ring's right half (from the top, clockwise): x, y on a circle of 13.5 dp round the middle.
            val a = Math.toRadians(-90.0 + 22.5 * k)
            val x = right - dp(18f) + (13.5 * px * kotlin.math.cos(a)).toInt()
            val y = dp(58f) + (13.5 * px * kotlin.math.sin(a)).toInt()
            rgb(b.getPixel(x, y)).all { it > 160f }
        } }
        assertTrue("the ring fills in (${ringAt(inFrames[4])} of 8 lit at 160 ms)", ringAt(inFrames[4]) < ringAt(shot()))
        // The last job ends: the tick for a moment, then it shrinks and fades out in place over 360 ms.
        compose.runOnIdle { jobs = emptyList(); Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeBy(JOBS_MARK_DONE_MS - 100)
        val ticked = ink(shot())
        assertTrue("still there with its tick", ticked > full * 0.6)
        compose.mainClock.advanceTimeBy(100)
        val outFrames = (1..14).map { compose.mainClock.advanceTimeBy(32); shot() }
        outFrames.forEachIndexed { i, b -> assertTrue("out frame $i: the neighbour stays clear", neighbourClean(b)) }
        val left = outFrames.map { ink(it) / ticked }
        save(outFrames[5], "rc3list5-jobsmark-out-192ms")
        // Before: gone in about 90 ms. Now still in sight after 190 ms, gone after 450.
        assertTrue("out, 96 ms: ${left[2]}", left[2] in 0.3..0.95)
        assertTrue("out, 192 ms: ${left[5]}", left[5] in 0.08..0.7)
        assertTrue("out, 448 ms: ${left[13]}", left[13] < 0.01)
    }

    @Test fun withRemoveAnimationsTheMarkComesAndGoesAtOnce() {
        Settings.Global.putFloat(compose.activity.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        var jobs by mutableStateOf(emptyList<WorkJob>())
        markScene { jobs }
        compose.runOnIdle { jobs = listOf(job()); Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeBy(48)
        val first = ink(shot())
        compose.mainClock.advanceTimeBy(1_500)
        val later = ink(shot())
        assertTrue("whole at once: $first of $later", abs(first - later) < later * 0.05)
        compose.runOnIdle { jobs = emptyList(); Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeBy(JOBS_MARK_DONE_MS + 48)
        val gone = ink(shot())
        assertTrue("gone at once: $gone", gone < 1.0)
    }
}
