package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.LocalPullBottomInset
import dev.nostafobic.qefto.design.LocalPullInset
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.onWhite
import dev.nostafobic.qefto.design.deepenForWhite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * rc3: the owner's rc2 test list, batch A (fixes): the pull mark in the gap above the page and the end dots in the gap
 * below it, the App icon grid on narrow sheets, the white unlock knob, a firmer swipe to minimize a video.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc3Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity
    private val red = Color(0xFFE04030)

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

    private fun isRed(pixel: Int) = abs(android.graphics.Color.red(pixel) - 0xE0) < 30 && abs(android.graphics.Color.green(pixel) - 0x40) < 30 &&
        abs(android.graphics.Color.blue(pixel) - 0x30) < 30

    /** Dark ink (the mark and the dots on the Light theme). */
    private fun isInk(pixel: Int) = android.graphics.Color.red(pixel) < 90 && android.graphics.Color.green(pixel) < 90 && android.graphics.Color.blue(pixel) < 90

    /** A page like QEFTO's: content under a floating top bar ([top] of padding) and above the tab bar ([bottom]). */
    private fun page(scrolled: Boolean) {
        compose.setContent {
            QeftoTheme(dark = false) {
                CompositionLocalProvider(LocalPullInset provides 120.dp, LocalPullBottomInset provides 110.dp) {
                    val scroll = rememberScrollState()
                    if (scrolled) androidx.compose.runtime.LaunchedEffect(Unit) { scroll.scrollTo(scroll.maxValue) }
                    Column(Modifier.fillMaxSize().testTag("page").verticalScroll(scroll).padding(top = 120.dp, bottom = 110.dp)) {
                        Box(Modifier.fillMaxWidth().height(1_400.dp).background(red))
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
    }

    /** Rows (in the page's middle column) that hold ink, and where the red content starts and ends there. */
    private fun column(bitmap: Bitmap): Triple<List<Int>, Int, Int> {
        val x0 = bitmap.width / 2 - 60
        val inked = (0 until bitmap.height).filter { y -> (x0 until x0 + 120 step 2).any { x -> isInk(bitmap.getPixel(x, y)) } }
        val reds = (0 until bitmap.height).filter { y -> isRed(bitmap.getPixel(bitmap.width / 2, y)) }
        return Triple(inked, reds.firstOrNull() ?: -1, reds.lastOrNull() ?: -1)
    }

    @Test fun thePullMarkShowsInTheGapAboveThePage() {
        page(scrolled = false)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("page").performTouchInput {
            down(Offset(centerX, 700f))
            repeat(12) { moveBy(Offset(0f, 40f)) }
        }
        compose.mainClock.advanceTimeBy(100)
        val shot = frame()
        save(shot, "rc3-pull-mark")
        val (inked, contentTop, _) = column(shot)
        val top = IntArray(2).also { context.findViewById<android.view.View>(android.R.id.content).getLocationInWindow(it) }[1]
        val bar = top + (120 * context.resources.displayMetrics.density).toInt()
        assertTrue("the page moved down under the finger ($contentTop > $bar)", contentTop > bar + 20)
        assertTrue("the mark is drawn", inked.isNotEmpty())
        // The owner's rc2 screenshot: the mark sat on the page's title, one gap too low.
        assertTrue("the mark is in the gap: ${inked.first()}…${inked.last()}, gap $bar…$contentTop", inked.first() >= bar - 2 && inked.last() <= contentTop + 2)
        compose.onNodeWithTag("page").performTouchInput { up() }
    }

    @Test fun theEndDotsShowInTheGapBelowThePage() {
        page(scrolled = true)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("page").performTouchInput {
            down(Offset(centerX, 900f))
            repeat(12) { moveBy(Offset(0f, -40f)) }
        }
        compose.mainClock.advanceTimeBy(100)
        val shot = frame()
        save(shot, "rc3-end-dots")
        val (inked, _, contentEnd) = column(shot)
        val base = shot.height - (110 * context.resources.displayMetrics.density).toInt()
        assertTrue("the dots are drawn", inked.isNotEmpty())
        // The owner's rc2 screenshot: the dots sat over the last row's text, one gap too high.
        assertTrue("the dots are below the page's end: ${inked.first()}…${inked.last()}, end $contentEnd, base $base", inked.first() >= contentEnd - 2 && inked.last() <= base + 2)
        compose.onNodeWithTag("page").performTouchInput { up() }
    }

    @Test fun appIconSlotsFitANarrowSheet() {
        // The owner's phone: the last of six icons was squeezed (fixed 48 dp slots on a narrower sheet). rc16: each icon
        // has an equal cell of the row's width (in whole pixels), six to a row, five where six would be under 48 dp.
        for (width in listOf(260, 296, 328, 360, 420)) {
            val columns = iconColumns(width.dp)
            assertTrue("$columns cells of ${width / columns} dp at $width dp", width.dp / columns >= 48.dp || columns == 5)
        }
        assertEquals("wide enough: six", 6, iconColumns(420.dp))
    }

    @Test fun theUnlockKnobsLockReadsOnWhiteInEveryTheme() {
        for (look in QeftoLooks.all) {
            val ink = onWhite(look.palette)
            val contrast = 1.05f / (ink.luminance() + 0.05f)
            assertTrue("${look.name}: ${Integer.toHexString(ink.toArgb())} on white ($contrast)", contrast >= 2.5f)
        }
        // 2.0.1 (owner): the night themes whose accent is too light for white use it deepened (same hue), not their page.
        // 2.1.0 rc3 list part 7 (N-339): the night sets.
        assertEquals("Radar: its green, deepened", deepenForWhite(QeftoLooks.Radar.palette.accent), onWhite(QeftoLooks.Radar.palette))
        assertNotEquals("Radar: not its page", QeftoLooks.Radar.palette.background, onWhite(QeftoLooks.Radar.palette))
        assertEquals("Cobalt: its pink", QeftoLooks.Cobalt.palette.accent, onWhite(QeftoLooks.Cobalt.palette))
        assertEquals("Orchid: its lime, deepened", deepenForWhite(QeftoLooks.Orchid.palette.accent), onWhite(QeftoLooks.Orchid.palette))
        assertNotEquals("Orchid: not its plum", QeftoLooks.Orchid.palette.background, onWhite(QeftoLooks.Orchid.palette))
        assertEquals("Murano: its jade", QeftoLooks.Murano.palette.accent, onWhite(QeftoLooks.Murano.palette))
    }

    @Test fun aSmallSwipeDownNoLongerMinimizes() {
        val density = 3f
        val height = 891f * density
        fun swipe(dp: Float) = MinimizeSwipe(height, density).apply { add(dp * density) }
        // The dead zone (12 dp since the rc3 list's part 3): the picture doesn't follow yet.
        assertEquals(0f, swipe(10f).progress(height * 0.6f))
        assertTrue(swipe(60f).progress(height * 0.6f) > 0f)
        // An eighth of the way, slowly: it settles back.
        assertFalse(swipe(891f / 8 + 12f).minimizes(velocityY = 300f * density))
        // 2.1.0 rc3 list, part 3 (owner's item 20: "needs less effort"): a fifth goes (it was a third)…
        assertTrue(swipe(891f / 5 + 13f).minimizes(velocityY = 0f))
        // …and so does a lighter flick (900 dp/s once it has moved 16 dp; it was 1,600 dp/s past an eighth); a flick
        // that barely moved doesn't.
        assertTrue(swipe(12f + 20f).minimizes(velocityY = 1_000f * density))
        assertFalse(swipe(12f + 10f).minimizes(velocityY = 3_000f * density))
        // Item 16: let go moving back up, it never goes, however far down it was.
        assertFalse(swipe(891f / 3).minimizes(velocityY = -1_000f * density))
        // Moving back up undoes it, and the swipe remembers it went down (so it's never taken for a swipe up).
        val back = swipe(891f / 3 + 30f).apply { add(-200f * density) }
        assertFalse(back.over)
        assertEquals((891f / 3 + 30f) * density, back.deepest, 0.5f)
        // Where the finger is counts, not the way it went: up 50 dp, then down 40 dp is still above the start.
        val upDown = swipe(-50f).apply { add(40f * density) }
        assertEquals(0f, upDown.travel)
        assertEquals(10f * density, upDown.rise, 0.5f)
    }

    @Test fun backupHasActiveDoneAndFailedLikeTheQueue() {
        assertEquals(listOf("Active", "Done", "Failed"), BackupView.entries.map { it.label })
        val t = dev.nostafobic.qefto.cloud.CloudTransfer("1", "a.mp4", upload = true)
        fun of(state: dev.nostafobic.qefto.cloud.CloudTransfer.State) = BackupView.entries.filter { it.matches(t.copy(state = state)) }
        assertEquals(listOf(BackupView.Active), of(dev.nostafobic.qefto.cloud.CloudTransfer.State.Waiting))
        assertEquals(listOf(BackupView.Active), of(dev.nostafobic.qefto.cloud.CloudTransfer.State.Running))
        assertEquals(listOf(BackupView.Done), of(dev.nostafobic.qefto.cloud.CloudTransfer.State.Done))
        assertEquals(listOf(BackupView.Failed), of(dev.nostafobic.qefto.cloud.CloudTransfer.State.Failed))
        // Cloud → Upload → APKs: the owner's two sections.
        assertEquals(listOf("Not installed", "Installed"), ApkView.entries.map { it.label })
    }

    @Test fun lookAtTheIconGridOnANarrowSheetAndTheWhiteUnlockKnob() {
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Radar) {
                Column(Modifier.fillMaxSize().background(QeftoLooks.Radar.palette.background).padding(16.dp)) {
                    // The owner's phone: a sheet narrower than six 48 dp icons and their gaps.
                    Column(Modifier.width(300.dp)) { AppIconSettings() }
                    androidx.compose.foundation.layout.Spacer(Modifier.height(24.dp))
                    Box(Modifier.background(Color.Black).padding(16.dp)) { dev.nostafobic.qefto.design.SwipeToUnlock({}) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(800)
        // rc16: the row opens to every icon.
        compose.onNodeWithContentDescription("Show all 12 icons").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(800)
        save(frame(), "rc3-icons-and-unlock")
        val icons = compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(" icon", substring = true)).fetchSemanticsNodes()
            .filter { node -> node.config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].none { it.startsWith("Show ") } }
        assertEquals("all twelve icons", 12, icons.size)
        val widths = icons.map { it.boundsInRoot.width }
        assertTrue("every icon slot is the same size (none squeezed): $widths", widths.max() - widths.min() < 1.5f)
    }
}
