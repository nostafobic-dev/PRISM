package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import dev.nostafobic.prism.design.PrismTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * rc23 (the owner: "add YouTube's ambient mode and zoom to fill … when I try to pull down the control center or
 * notification panel, the volume/brightness changes"): swipes from the screen's top and bottom edges are the system's,
 * a pinch fills the screen (and the options switch it), and upright the video's colours glow around it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc23Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    private val queue = listOf("Dark S01E01.mkv").map { QueueEntry(Uri.parse("content://media/1"), it) }
    private val clock = PlayerClock().apply { position = 1_234_000; duration = 3_091_000 }
    private val calls = ArrayList<String>()
    private var ambient = true

    /** A scene for ambient mode: a warm sky above a cold sea, with a sun on the left. */
    private val scene: Bitmap = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        val paint = android.graphics.Paint()
        paint.shader = android.graphics.LinearGradient(0f, 0f, 0f, 190f, 0xFFE0402A.toInt(), 0xFFF0A040.toInt(), android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 640f, 190f, paint)
        paint.shader = android.graphics.LinearGradient(0f, 190f, 0f, 360f, 0xFF2060C0.toInt(), 0xFF102A60.toInt(), android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 190f, 640f, 360f, paint)
        paint.shader = null; paint.color = 0xFFFFE080.toInt()
        c.drawCircle(170f, 150f, 46f, paint)
    }

    /** The scene as the 64-px copy ambient mode reads. */
    private val frame: Bitmap = Bitmap.createScaledBitmap(scene, 64, 36, true)

    private val actions = object : PlayerActions {
        override fun playPause() {}
        override fun seekTo(ms: Long) { calls += "seek" }
        override fun skip(ms: Long) {}
        override fun next() {}
        override fun previous() {}
        override fun jump(index: Int) {}
        override fun cycleRepeat() {}
        override fun toggleShuffle() {}
        override fun setSpeed(speed: Float) {}
        override fun setSleep(minutes: Int) {}
        override fun pip() {}
        override fun close() {}
        override fun fullscreen(on: Boolean) {}
        override fun setBrightness(level: Float) { calls += "brightness" }
        override fun setVolume(level: Float) { calls += "volume" }
        override fun see(through: Boolean) { calls += "see $through" }
        override fun frame(maxWidth: Int, done: (Bitmap?) -> Unit) { calls += "frame"; done(frame) }
        override fun setAmbient(on: Boolean) { ambient = on; calls += "ambient $on" }
    }

    private fun player(fullscreen: Boolean, ambientOn: Boolean = true, playing: Boolean = true) {
        compose.setContent {
            PrismTheme(dark = true) {
                PlayerUi(PlayerView("Dark S01E01", playing = playing, video = true, queue = queue, wide = true, ambient = ambientOn),
                    clock, actions, null, null, fullscreen, { null }) { modifier ->
                    androidx.compose.foundation.Image(scene.asImageBitmap(), null, modifier, contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
                }
            }
        }
    }

    private fun shot(): Bitmap {
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun theEdgeBandsAndTheZoomArithmetic() {
        // A touch within the top or bottom band is the system's.
        assertTrue(fromSystemEdge(10f, 2400f, top = 120f, bottom = 100f))
        assertTrue(fromSystemEdge(2350f, 2400f, top = 120f, bottom = 100f))
        assertFalse(fromSystemEdge(600f, 2400f, top = 120f, bottom = 100f))
        // 16:9 on a 20:9 phone sideways grows a quarter; a tall 9:16 video upright on the same phone too; a fitting one not at all.
        assertEquals(1.25f, fillScale(2400f, 1080f, 16f / 9), 0.001f)
        assertEquals(1.25f, fillScale(1080f, 2400f, 9f / 16), 0.001f)
        assertEquals(1f, fillScale(1920f, 1080f, 16f / 9), 0.001f)
        // A pinch decides only past its thresholds; in between, the picture stays as it was.
        assertTrue(pinchFill(1.2f, filling = false))
        assertFalse(pinchFill(0.8f, filling = true))
        assertTrue(pinchFill(1.02f, filling = true))
        assertFalse(pinchFill(1.02f, filling = false))
        // The glow: a 16:9 picture centred upright, its light reaching 0.9 of its height above and below.
        val picture = fitRect(Size(1080f, 2400f), 16f / 9)
        assertEquals(1080f, picture.width, 0.5f)
        assertEquals((2400f - 607.5f) / 2, picture.top, 0.5f)
        assertEquals(picture.top - 607.5f * AMBIENT_REACH, glowRect(picture).top, 0.5f)
        // The soft copy keeps a flat colour flat and smooths a hard edge.
        val flat = softenPixels(IntArray(16) { 0xFF808080.toInt() }, 4, 4, 2)
        assertTrue(flat.all { it == 0xFF808080.toInt() })
        val edge = softenPixels(IntArray(20) { if (it % 10 < 5) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }, 10, 2, 2)
        val middle = edge[4] and 0xFF
        assertTrue("an edge softens: $middle", middle in 40..215)
    }

    @Test fun swipesFromTheTopOrBottomEdgeAreTheSystems() {
        player(fullscreen = false)
        compose.mainClock.advanceTimeBy(1_000)
        fun swipe(x: Float, fromY: (Float) -> Float, toY: (Float) -> Float) = compose.onRoot().performTouchInput {
            swipe(Offset(width * x, fromY(height.toFloat())), Offset(width * x, toY(height.toFloat())), 350)
        }
        // Pulling the shade or ColorOS's control centre down from the top: brightness, volume and minimize stay still.
        swipe(0.15f, { 6f }, { it * 0.45f })
        swipe(0.85f, { 6f }, { it * 0.45f })
        swipe(0.5f, { 6f }, { it * 0.6f })
        // Swiping up from the bottom edge (home, recents) likewise.
        swipe(0.15f, { it - 6f }, { it * 0.55f })
        swipe(0.85f, { it - 6f }, { it * 0.55f })
        // A pull at a slant from the top doesn't seek either.
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.6f, 6f), Offset(width * 0.95f, 60f), 300) }
        compose.mainClock.advanceTimeBy(600)
        assertTrue("edge swipes do nothing: $calls", calls.none { it == "brightness" || it == "volume" || it.startsWith("see") || it == "seek" })
        // The same swipes a little lower still work.
        swipe(0.15f, { it * 0.62f }, { it * 0.38f })
        swipe(0.85f, { it * 0.62f }, { it * 0.38f })
        compose.mainClock.advanceTimeBy(500)
        assertTrue("brightness and volume still work away from the edges: $calls", "brightness" in calls && "volume" in calls)
    }

    @Test fun fullScreenEdgeSwipesToo() {
        player(fullscreen = true)
        compose.mainClock.advanceTimeBy(1_000)
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.1f, 4f), Offset(width * 0.1f, height * 0.7f), 300) }
        compose.onRoot().performTouchInput { swipe(Offset(width * 0.9f, 4f), Offset(width * 0.9f, height * 0.7f), 300) }
        compose.mainClock.advanceTimeBy(600)
        assertTrue("full screen edge swipes do nothing: $calls", calls.none { it == "brightness" || it == "volume" })
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land-xxhdpi") fun aPinchZoomsToFillAndBack() {
        player(fullscreen = true, ambientOn = false)
        compose.mainClock.advanceTimeBy(4_000)
        val before = shot()
        // 16:9 on this 891×411 screen leaves black bars at the sides.
        val side = before.getPixel((before.width * 0.03f).toInt(), before.height / 2)
        assertTrue("bars at the sides first", android.graphics.Color.red(side) < 12 && android.graphics.Color.blue(side) < 12)
        compose.onRoot().performTouchInput {
            pinch(Offset(centerX - 60f, centerY), Offset(centerX - 260f, centerY), Offset(centerX + 60f, centerY), Offset(centerX + 260f, centerY), 400)
        }
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Zoomed to fill").assertExists()
        compose.mainClock.advanceTimeBy(800)
        val after = shot()
        save(after, "rc23-zoom-fill")
        val filled = after.getPixel((after.width * 0.03f).toInt(), after.height / 2)
        assertTrue("the picture fills to the edges: ${Integer.toHexString(filled)}",
            android.graphics.Color.red(filled) + android.graphics.Color.green(filled) + android.graphics.Color.blue(filled) > 60)
        assertTrue("a pinch is no swipe: $calls", calls.none { it == "brightness" || it == "volume" || it == "seek" || it.startsWith("see") })
        compose.mainClock.advanceTimeBy(ZOOM_NOTE_MS)
        compose.onRoot().performTouchInput {
            pinch(Offset(centerX - 260f, centerY), Offset(centerX - 60f, centerY), Offset(centerX + 260f, centerY), Offset(centerX + 60f, centerY), 400)
        }
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Original").assertExists()
        compose.mainClock.advanceTimeBy(1_000)
        val back = shot()
        val bar = back.getPixel((back.width * 0.03f).toInt(), back.height / 2)
        assertTrue("whole again", android.graphics.Color.red(bar) < 12 && android.graphics.Color.blue(bar) < 12)
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land-xxhdpi") fun theOptionsSwitchZoomAndAmbient() {
        player(fullscreen = true, ambientOn = true, playing = false)
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("Playback options").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Zoom to fill").performClick()
        compose.onNodeWithText("Ambient mode").performClick()
        compose.mainClock.advanceTimeBy(400)
        assertTrue("ambient mode switched off: $calls", "ambient false" in calls)
        compose.onNodeWithText("Zoomed to fill").assertExists()
    }

    @Test fun uprightWideVideosOfferNoZoom() {
        player(fullscreen = false, playing = false)
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("Playback options").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Ambient mode").assertExists()
        compose.onNodeWithText("Zoom to fill").assertDoesNotExist()
    }

    /** The glow's colour at [yDp] down the screen, a fifth of the way across. */
    private fun glowAt(bitmap: Bitmap, yDp: Float): Int {
        val density = context.resources.displayMetrics.density
        return bitmap.getPixel((bitmap.width * 0.2f).toInt(), (yDp * density).toInt())
    }

    private fun waitForGlow() {
        compose.mainClock.autoAdvance = false
        // The frame is softened off the main thread; let real time pass alongside the test clock, past the swipe zones'
        // first-time labels.
        repeat(45) { compose.mainClock.advanceTimeBy(100); Thread.sleep(20) }
    }

    @Test fun uprightTheVideosColoursGlowAroundIt() {
        player(fullscreen = false)
        waitForGlow()
        val bitmap = shot()
        save(bitmap, "rc23-ambient")
        assertTrue("frames are read: $calls", "frame" in calls)
        // The picture (16:9 at 411 dp wide) spans 330…561 dp; the light shows above it in the frame's top colour and
        // below it in its bottom colour, and is gone near the screen's ends.
        val above = glowAt(bitmap, 300f); val below = glowAt(bitmap, 590f); val far = glowAt(bitmap, 140f)
        fun r(c: Int) = android.graphics.Color.red(c)
        fun b(c: Int) = android.graphics.Color.blue(c)
        assertTrue("red light above: ${Integer.toHexString(above)}", r(above) > 40 && r(above) > b(above) + 20)
        assertTrue("blue light below: ${Integer.toHexString(below)}", b(below) > 40 && b(below) > r(below) + 20)
        assertTrue("faded out further away: ${Integer.toHexString(far)}", r(far) < r(above) / 2)
    }

    @Test fun ambientModeOffOrFullScreenKeepsTheBlack() {
        player(fullscreen = false, ambientOn = false)
        waitForGlow()
        val off = glowAt(shot(), 300f)
        assertTrue("off: black: ${Integer.toHexString(off)}", android.graphics.Color.red(off) < 10 && android.graphics.Color.blue(off) < 10)
        assertFalse("no frames read while off", "frame" in calls)
    }
}
