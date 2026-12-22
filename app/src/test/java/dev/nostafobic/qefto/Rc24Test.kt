package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.nostafobic.qefto.design.QeftoTheme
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
 * rc24 (the owner's rc23 test: "Zoom to fill works, ambient mode doesn't. Investigate it and remove the zoom to fill
 * button from the three dot menu"): a wide video turns the player sideways by itself, so the glow now lights full
 * screen's bars too, and the menu has Ambient mode but no Zoom to fill.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w891dp-h411dp-land-xxhdpi")
class Rc24Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    private val queue = listOf("Dark S01E01.mkv").map { QueueEntry(Uri.parse("content://media/1"), it) }
    private val clock = PlayerClock().apply { position = 1_234_000; duration = 3_091_000 }
    private val calls = ArrayList<String>()

    /** A warm sky over a cold sea, with the sun on the left: a scene whose glow is easy to tell apart. */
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
    private val frame: Bitmap = Bitmap.createScaledBitmap(scene, 64, 36, true)

    private val actions = object : PlayerActions {
        override fun playPause() {}
        override fun seekTo(ms: Long) {}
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
        override fun frame(maxWidth: Int, done: (Bitmap?) -> Unit) { calls += "frame"; done(frame) }
        override fun setAmbient(on: Boolean) { calls += "ambient $on" }
    }

    private fun player(fullscreen: Boolean, ambient: Boolean = true, playing: Boolean = true) {
        compose.setContent {
            QeftoTheme(dark = true) {
                PlayerUi(PlayerView("Dark S01E01", playing = playing, video = true, queue = queue, wide = true, ambient = ambient),
                    clock, actions, null, null, fullscreen) { modifier ->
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
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun settle() {
        compose.mainClock.autoAdvance = false
        // The frame is softened off the main thread; real time passes beside the test clock, past the zones' labels.
        repeat(45) { compose.mainClock.advanceTimeBy(100); Thread.sleep(20) }
    }

    private fun sum(c: Int) = android.graphics.Color.red(c) + android.graphics.Color.green(c) + android.graphics.Color.blue(c)

    @Test fun fullScreenSideBarsGlowWithTheVideo() {
        player(fullscreen = true)
        settle()
        val bitmap = shot()
        save(bitmap, "rc24-ambient-full-screen")
        assertTrue("frames are read in full screen: $calls", "frame" in calls)
        // 16:9 on this 891×411 screen leaves 80 dp bars at the sides; at their outer edge the glow still shows, upper
        // half warm, lower half cold.
        val x = (bitmap.width * 0.02f).toInt()
        val upper = bitmap.getPixel(x, (bitmap.height * 0.25f).toInt())
        val lower = bitmap.getPixel(x, (bitmap.height * 0.8f).toInt())
        assertTrue("warm light beside the sky: ${Integer.toHexString(upper)}",
            android.graphics.Color.red(upper) > 40 && android.graphics.Color.red(upper) > android.graphics.Color.blue(upper) + 20)
        assertTrue("cold light beside the sea: ${Integer.toHexString(lower)}",
            android.graphics.Color.blue(lower) > 30 && android.graphics.Color.blue(lower) > android.graphics.Color.red(lower) + 10)
    }

    @Test fun ambientModeOffKeepsFullScreensBarsBlack() {
        player(fullscreen = true, ambient = false)
        settle()
        val bar = shot().let { it.getPixel((it.width * 0.02f).toInt(), it.height / 2) }
        assertTrue("black: ${Integer.toHexString(bar)}", sum(bar) < 20)
        assertFalse("no frames read while off", "frame" in calls)
    }

    @Test fun theMenuHasAmbientModeButNoZoomToFill() {
        // The checkup's E10 (N-367): full screen's first swipe hint hides the buttons; it has been seen here.
        compose.activity.getSharedPreferences("qefto.player", 0).edit().putInt("zoneIntro", ZONE_INTRO_TIMES).commit()
        player(fullscreen = true, playing = false)
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("Playback options").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Zoom to fill").assertDoesNotExist()
        compose.onNodeWithText("Ambient mode").performClick()
        compose.mainClock.advanceTimeBy(300)
        assertTrue("ambient mode switched off: $calls", "ambient false" in calls)
    }

    @Test fun theMirroredCopiesMeetThePictureWithoutGaps() {
        // A 731-px picture from 80 to 811: a copy before it from -651, one after it to 1542, edges shared.
        org.junit.Assert.assertArrayEquals(intArrayOf(-651, 80, 811, 1542), mirrorEdges(80f, 811f))
        // Each copy shows the frame's nearer half: the left half before the picture, the right half after it.
        assertTrue(mirrorSource(0, 64) == (0 to 32) && mirrorSource(2, 64) == (32 to 32) && mirrorSource(1, 64) == (0 to 64))
        // The glow never reaches past the copies.
        val picture = fitRect(androidx.compose.ui.geometry.Size(891f, 411f), 16f / 9)
        val glow = glowRect(picture)
        assertTrue(glow.left >= picture.left - picture.width && glow.top >= picture.top - picture.height)
    }

    @Test fun blackFramesAreToldApart() {
        val black = Bitmap.createBitmap(8, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF000000.toInt()) }
        assertTrue(black.allBlack())
        assertFalse(frame.allBlack())
    }
}
