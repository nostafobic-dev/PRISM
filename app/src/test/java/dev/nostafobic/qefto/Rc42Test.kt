package dev.nostafobic.qefto

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.qefto.cloud.channelPhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

/**
 * rc42 (owner, 2026-12-15): the QEFTO Cloud channel had no picture: it gets QEFTO's default logo
 * (`cloud/CloudChannel.kt`, `giveChannelPhoto` and `channelPhoto`). With the same screenshot of Cloud's phone sign-in:
 * the keyboard opened a blank band above itself and pushed the top under the status bar, as Android panned the window
 * on top of the page's own keyboard padding; QEFTO's activities with text fields now resize instead.
 * Picture: app/build/screenshots/rc42-channel-photo.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class Rc42Test {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun channelPhotoIsQeftosDefaultIconAndFitsTelegramsRoundCrop() {
        val bytes = channelPhoto(context)
        val photo = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)) { "Not a picture" }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "rc42-channel-photo.png").outputStream().use { photo.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertEquals(640, photo.width)
        assertEquals(640, photo.height)
        // The tile is Light's (the default icon's) colour, edge to edge.
        val tile = context.getColor(R.color.qefto_icon_tile)
        for ((x, y) in listOf(2 to 2, 637 to 2, 2 to 637, 637 to 637, 320 to 4)) {
            val c = photo.getPixel(x, y)
            assertTrue("Corner ($x, $y) isn't the tile colour", near(c, tile))
        }
        // The white mark is there, and all of it sits well inside the circle Telegram crops the photo to.
        var white = 0
        var farthest = 0.0
        for (y in 0 until photo.height step 2) for (x in 0 until photo.width step 2) {
            val c = photo.getPixel(x, y)
            if (Color.red(c) > 220 && Color.green(c) > 220 && Color.blue(c) > 220) {
                white++
                farthest = maxOf(farthest, hypot(x - 319.5, y - 319.5))
            }
        }
        assertTrue("Too little of the mark shows ($white samples)", white > 640 * 640 / 4 / 20)
        assertTrue("The mark reaches $farthest px from the centre, past the round crop", farthest < 300)
    }

    @Test fun keyboardResizesPagesInsteadOfPanningTheWindow() {
        for (activity in listOf(QeftoActivity::class.java, BroadcastActivity::class.java)) {
            val info = context.packageManager.getActivityInfo(ComponentName(context, activity), PackageManager.GET_META_DATA)
            assertEquals("${activity.simpleName} pans for the keyboard", WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
                info.softInputMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST)
        }
    }

    private fun near(a: Int, b: Int) =
        abs(Color.red(a) - Color.red(b)) <= 6 && abs(Color.green(a) - Color.green(b)) <= 6 && abs(Color.blue(a) - Color.blue(b)) <= 6
}
