package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.FINE_SETTLE
import dev.nostafobic.qefto.design.FrostedField
import dev.nostafobic.qefto.design.MotionStyle
import dev.nostafobic.qefto.design.PageSwitch
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoMotion
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.Shadows
import dev.nostafobic.qefto.design.ThemeType
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.fineSpring
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.ui.shell.QeftoScaffold
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * rc30 (owner's smoothness batch, 2026-12-14, with two recordings): every page change ended with a jump (Compose stops
 * a spring within 0.01 of its target, and a page's 0…1 share of the width jumped the last 1 %, 11 px on the owner's
 * phone, in one frame), the storage card's bar the same (7 px), a pressed card's bounce back was cut short; a page's
 * first frame made a dozen shadow pictures on the UI thread; the see-through themes' field joined every card with path
 * operations on every frame of a page change; Linen's and Velvet's fonts gave way to bold, modern ones.
 * Pictures: app/build/screenshots/rc30-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc30Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** Where a spring from 0 to 1 over [width] pixels is at each frame of a 120 Hz screen, to its end. */
    private fun frames(spec: AnimationSpec<Float>, width: Float): List<Float> {
        val animation = TargetBasedAnimation(spec, Float.VectorConverter, 0f, 1f)
        val step = 1_000_000_000L / 120
        val out = ArrayList<Float>()
        var t = 0L
        while (true) {
            out += animation.getValueFromNanos(t) * width
            if (animation.isFinishedFromNanos(t)) break
            t += step
        }
        return out
    }

    private fun lastStep(positions: List<Float>) = abs(positions.last() - positions[positions.size - 2])

    @Test fun pageChangesEndWithoutAJumpInEveryMotionStyle() {
        // About the owner's phone's width in pixels.
        val width = 1240f
        // The bug, kept as a measure: Classic's old spring ended with a jump of about 1 % of the width.
        val old = frames(MotionStyle.Classic.page(), width)
        assertTrue("the old ending jumped ${lastStep(old)} px", lastStep(old) > 8f)
        MotionStyle.entries.forEach { style ->
            val moves = frames(style.finePage(), width)
            assertTrue("${style.label}: the last frame moves ${lastStep(moves)} px", lastStep(moves) < 0.5f)
            // The tail is sub-pixel, so a change still settles in good time.
            assertTrue("${style.label}: ${moves.size} frames", moves.size < 120 * 1.2)
        }
    }

    @Test fun barsSheetsAndPressesSettleWithoutAJump() {
        // The storage card's bar (track about 1100 px), the sheet's rise (about 1500 px), the viewer's grow.
        listOf(fineSpring(0.9f, 120f) to 1100f, fineSpring(0.84f, 360f) to 1500f, fineSpring(0.86f, 280f) to 1500f).forEach { (spec, way) ->
            assertTrue(lastStep(frames(spec, way)) < 0.5f)
        }
        // A pressed card's release: its scale settles to FINE_SETTLE, so the bounce isn't cut off a third of the way in.
        listOf(QeftoMotion.pressIn, QeftoMotion.pressOut).forEach { assertEquals(FINE_SETTLE, (it as SpringSpec<Float>).visibilityThreshold) }
        assertEquals(FINE_SETTLE, MotionStyle.Classic.fineTab().visibilityThreshold)
        // The fractions that move a long way use it (read from the sources, as Rc29 does).
        fun src(path: String) = File("src/main/java/dev/nostafobic/qefto/$path").readText()
        assertTrue("the page share", "transitionSpec = { if (reduced) snap() else pageShare }" in src("design/PageMotion.kt"))
        assertTrue("the sheet's rise", "shown.animateTo(1f, fineSpring(" in src("design/Sheet.kt"))
        assertTrue("the sides' turn", "else dev.nostafobic.qefto.design.fineSpring(dampingRatio = 0.9f, stiffness = 230f)" in src("ui/shell/QeftoShell.kt"))
        assertTrue("the picture viewer", src("ImageViewer.kt").split("appear.animateTo(").drop(1).all { it.contains("fineSpring") })
        assertTrue("the sides menu", src("SidesMenu.kt").split("progress.animateTo(").drop(1).all { it.substringBefore('\n').contains("fineSpring") })
        val files = src("FilesScreen.kt").substringAfter("private fun StorageCard(")
        assertTrue("the storage bar", "fill.animateTo(target, dev.nostafobic.qefto.design.fineSpring(" in files)
        assertTrue("the storage bar is read when drawn", "drawBehind {" in files.substringBefore("QeftoText(\"\${"))
    }

    @Test fun aPushedPageGlidesIntoPlaceWithoutAFinalJump() {
        val page = mutableIntStateOf(0)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("light")) {
                PageSwitch(page.intValue, Modifier.fillMaxSize()) { p -> Box(Modifier.fillMaxSize().testTag("page$p")) }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        page.intValue = 1
        val xs = ArrayList<Float>()
        repeat(90) {
            compose.mainClock.advanceTimeByFrame()
            runCatching { compose.onNodeWithTag("page1").fetchSemanticsNode().positionInRoot.x }.getOrNull()?.let { xs += it }
        }
        assertTrue("it arrived: ${xs.takeLast(3)}", abs(xs.last()) < 0.01f)
        val width = compose.onNodeWithTag("page1").fetchSemanticsNode().size.width
        assertTrue("it came from the right: ${xs.first()}", xs.first() > width * 0.5f)
        val steps = xs.zipWithNext { a, b -> abs(b - a) }
        val lastMove = steps.indexOfLast { it > 0f }
        // The step that brings it home is under half a pixel (it was about 1 % of the width, 12 px here, before rc30).
        assertTrue("the last move is ${steps[lastMove]} px (before it ${steps[lastMove - 1]} px)", steps[lastMove] < 0.5f)
    }

    @Test fun cardsOfOneSizeShareTheirShadowAndAPressMakesNoOther() {
        val before = Shadows.count
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("light")) {
                Column {
                    // A size no other test uses, so the count starts from nothing.
                    repeat(4) { Box(Modifier.size(213.dp, 77.dp).glass(RoundedCornerShape(QeftoRadius.card))) }
                    Box(Modifier.testTag("lift").size(219.dp, 71.dp).qeftoClickable(shape = RoundedCornerShape(QeftoRadius.card), lift = true) {})
                }
            }
        }
        drawn()
        assertEquals("four cards of one size, one picture", 1, Shadows.count - before)
        compose.onNodeWithTag("lift").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(400)
        drawn()
        // N-350: a held card lifts no more, so pressing makes no second shadow.
        assertEquals("no lift's shadow while held", 1, Shadows.count - before)
        compose.onNodeWithTag("lift").performTouchInput { up() }
    }

    @Test fun theFrostedAreaIsBuiltWithoutPathOperations() {
        val field = FrostedField()
        val density = androidx.compose.ui.unit.Density(3f)
        val shape = RoundedCornerShape(20.dp)
        val one: () -> Float = { 1f }
        val other: () -> Float = { 0.5f }
        // A whole card, and one cut off at the top by what holds it (a list's edge).
        field.put("a", FrostedField.Spot(Rect(0f, 100f, 300f, 200f), Rect(0f, 100f, 300f, 200f), shape, density, LayoutDirection.Ltr, one))
        field.put("b", FrostedField.Spot(Rect(0f, 250f, 300f, 400f), Rect(0f, 300f, 300f, 400f), shape, density, LayoutDirection.Ltr, one))
        var frost = field.area(Offset.Zero)!!
        assertEquals(1, frost.pages.size)
        val bounds = frost.all.getBounds()
        assertEquals("the cut card starts where it shows", Rect(0f, 100f, 300f, 400f), bounds)
        // While a page changes, the other page's cards are a page of their own, frosted as much as it shows.
        field.put("c", FrostedField.Spot(Rect(100f, 150f, 400f, 250f), Rect(100f, 150f, 400f, 250f), shape, density, LayoutDirection.Ltr, other))
        frost = field.area(Offset.Zero)!!
        assertEquals(2, frost.pages.size)
        assertEquals(listOf(1f, 0.5f), frost.pages.map { it.shown() })
        assertFalse("built by adding outlines (no Path.op)", File("src/main/java/dev/nostafobic/qefto/design/Textures.kt").readText()
            .substringAfter("internal fun area(").substringBefore("\n}\n").contains(".op("))
    }

    @Test fun linenAndVelvetHaveBoldModernFaces() {
        // 2.1.0 rc3 list part 7 (N-339): Velvet went with its Plus Jakarta Sans (removed_features/night-themes-2.1.0/).
        assertEquals(FontWeight.ExtraBold, ThemeType.LinenType.weight)
        val (linenDisplay, linenText) = WebThemes.faces.getValue(ThemeType.LinenType)
        assertEquals(listOf("theme_bricolage_grotesque_800"), linenDisplay.map { it.name })
        // 2.1.0 part 4 (N9): the text is Host Grotesk in every theme (Design4Test).
        assertEquals(listOf("theme_host_grotesk_400", "theme_host_grotesk_500", "theme_host_grotesk_600"), linenText.map { it.name })
        assertTrue("theme_plus_jakarta_sans_800", File("../removed_features/night-themes-2.1.0/app/res/font/theme_plus_jakarta_sans_800.ttf").exists())
        assertTrue("no italic titles any more", linenDisplay.none { it.italic })
        val context = compose.activity
        (linenDisplay + linenText).forEach { face ->
            context.resources.openRawResource(face.res).use { assertTrue(face.name, it.read() >= 0) }
        }
        val licence = File("../licenses/ThemeFonts-OFL.txt").readText()
        listOf("bricolage-grotesque", "manrope", "plus-jakarta-sans", "figtree", "host-grotesk").forEach { assertTrue(it, licence.contains("- $it:")) }
        // The faces only they used are out of the app (kept in removed_features/fonts-rc30).
        listOf("theme_instrument_sans_400", "theme_cormorant_garamond_600_italic", "theme_mulish_400").forEach {
            assertFalse(it, File("src/main/res/font/$it.ttf").exists())
            assertTrue(it, File("../removed_features/fonts-rc30/app/res/font/$it.ttf").exists())
        }
    }

    @Test fun pictures() {
        PhoneFiles.accessCheck = { true }
        File(Environment.getExternalStorageDirectory(), "DCIM/Camera").mkdirs()
        val look = mutableStateOf("linen")
        // Glass themes' backdrops never stop moving: the clock is stepped by hand.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(look.value)) {
                QeftoScaffold(dev.nostafobic.qefto.ui.shell.Side.Files, dev.nostafobic.qefto.ui.shell.Destination.Files,
                    listOf(dev.nostafobic.qefto.design.GlassTab("files", "Browse", R.drawable.ic_folder)), {}, ToastState(),
                    dev.nostafobic.qefto.ui.shell.TitleCollapse(), {}, {}) { _ ->
                    PhoneBrowser(Preferences(), "Browse", "Everything on this phone, by kind and by folder.")
                }
            }
        }
        listOf("linen").forEach { key ->  // 2.1.0 rc3 list part 7: Velvet went
            look.value = key
            until("Places")
            compose.mainClock.advanceTimeBy(2_000)
            shot("rc30-files-$key")
        }
    }

    /** Draws the window once (Robolectric draws nothing by itself), so the cards' shadows are made. */
    private fun drawn() = compose.runOnIdle {
        val root = compose.activity.window.decorView
        root.draw(Canvas(Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)))
    }

    private fun until(text: String) {
        repeat(200) {
            if (compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()) return
            compose.mainClock.advanceTimeBy(100)
            Thread.sleep(10)
            shadowOf(Looper.getMainLooper()).idle()
        }
        throw AssertionError("$text never showed")
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        val window = compose.activity.window
        val root = window.decorView
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, picture, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        compose.runOnIdle { if (result != PixelCopy.SUCCESS) root.draw(Canvas(picture)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
