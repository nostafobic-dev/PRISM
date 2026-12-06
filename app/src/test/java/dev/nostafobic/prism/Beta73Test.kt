package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import dev.nostafobic.prism.design.PageChangeMs
import dev.nostafobic.prism.ui.shell.Destination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta73 (owner: switching tabs looked "linear"): tabs glide. The new page comes a short way from its tab's side while
 * it grows and fades in; the old one drifts the other way and fades out first. Folders and deeper pages still slide
 * side by side (Beta63Test). Frames: app/build/screenshots/beta73-tab-glide.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta73Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val download = "Paste a link, choose the quality and PRISM saves it on this phone."
    private val queue = "Track progress and open saved files."

    private fun leftOf(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.left

    private fun frame(): Bitmap {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    @Test fun tabsGlideInsteadOfSlidingBySideBySide() {
        compose.mainClock.autoAdvance = false
        compose.setContent { PrismApp(GrabStore.get(compose.activity), Incoming(), {}, Destination.Download) }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        val width = compose.activity.window.decorView.width.toFloat()
        val settled = leftOf(download)!!
        val frames = mutableListOf(frame())
        compose.onNodeWithContentDescription("Queue").performClick()
        var leaving = 0f
        var arriving = 0f
        for (step in 1..6) {
            compose.mainClock.advanceTimeBy(48)
            frames += frame()
            if (step == 2) {
                leaving = settled - (leftOf(download) ?: settled)
                arriving = (leftOf(queue) ?: settled) - settled
            }
        }
        // Mid-way: the old page has drifted left, but only a little; the new one is close, coming from the right.
        assertTrue("leaving moved $leaving", leaving > 0f && leaving <= width * 0.1f + 1f)
        assertTrue("arriving at $arriving", arriving > 0f && arriving <= width * 0.18f + 1f)
        compose.mainClock.advanceTimeBy(PageChangeMs.toLong() + 300)
        frames += frame()
        assertEquals(0, compose.onAllNodesWithText(download).fetchSemanticsNodes().size)
        assertEquals(settled, leftOf(queue)!!, 0.5f)
        sheet(frames, "beta73-tab-glide")
    }

    /** The frames side by side, scaled down, for looking at the motion in one picture. */
    private fun sheet(frames: List<Bitmap>, name: String) {
        val scale = 0.3f
        val w = (frames[0].width * scale).toInt()
        val h = (frames[0].height * scale).toInt()
        val out = Bitmap.createBitmap(w * frames.size + 8 * (frames.size - 1), h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(android.graphics.Color.DKGRAY)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        frames.forEachIndexed { i, f -> canvas.drawBitmap(Bitmap.createScaledBitmap(f, w, h, true), (i * (w + 8)).toFloat(), 0f, paint) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
