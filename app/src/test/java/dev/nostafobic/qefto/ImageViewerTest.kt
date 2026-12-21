package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.arrivalsFor
import dev.nostafobic.qefto.design.hasTarget
import dev.nostafobic.qefto.design.flying
import dev.nostafobic.qefto.design.qeftoField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** QEFTO's picture viewer (beta26): growing out of a tile, fully open, and deleting a picture. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ImageViewerTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun picture(color: Int): Bitmap = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply {
        eraseColor(color)
        Canvas(this).drawCircle(200f, 150f, 90f, Paint().apply { this.color = 0xFFFFFFFF.toInt() })
    }

    @Test fun opensFromItsTile() {
        val state = ImageViewerState()
        var removed = ""
        compose.setContent {
            QeftoTheme(dark = false) {
                Box(Modifier.fillMaxSize().qeftoField(true)) { ImageViewer(state) }
            }
        }
        compose.mainClock.autoAdvance = false
        val tile = Rect(60f, 600f, 400f, 940f)
        state.show(listOf(
            ViewerItem("a", "IMG_0001.jpg", System.currentTimeMillis(), load = { picture(0xFF6C8EBF.toInt()) }, share = {}, openElsewhere = {}, delete = { true }),
            ViewerItem("b", "IMG_0002.jpg", System.currentTimeMillis(), load = { picture(0xFFBF8F6C.toInt()) }),
        ), 0, boundsOf = { if (it == "a") tile else null }) { removed = it }
        for ((i, t) in listOf(120L, 60L, 60L, 80L).withIndex()) { compose.mainClock.advanceTimeBy(t); capture("viewer-opening-$i") }
        compose.mainClock.advanceTimeBy(1_200)
        capture("viewer-open")
        state.drop("a")
        assertEquals("a", removed)
        assertEquals(listOf("b"), state.items.map { it.key })
        state.drop("b")
        assertFalse(state.open)
    }

    /** beta27: an action's icon flies from the finger to its target (N-354: which no longer bounces on landing). */
    @Test fun flightLands() {
        val fx = dev.nostafobic.qefto.design.FlyFx()
        compose.setContent {
            QeftoTheme(dark = false) {
                Box(Modifier.fillMaxSize().qeftoField(true)) {
                    Box(Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(40.dp).size(56.dp)
                        .then(dev.nostafobic.qefto.design.FlyTargetForTest(fx, "tab:x")))
                    dev.nostafobic.qefto.design.FlyFxHost(fx)
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        org.junit.Assert.assertTrue("the target is registered", fx.hasTarget("tab:x"))
        compose.runOnUiThread { fx.fly(R.drawable.ic_cloud_upload, "tab:x", from = androidx.compose.ui.geometry.Offset(200f, 700f)) }
        org.junit.Assert.assertEquals(1, fx.flying())
        // The test clock hands the new flight to composition a few frames late; wait for it, then catch it mid-air.
        var waited = 0
        while (compose.onAllNodesWithContentDescription("Sent").fetchSemanticsNodes().isEmpty() && waited < 1_000) { compose.mainClock.advanceTimeBy(16); waited += 16 }
        compose.mainClock.advanceTimeBy(260)
        capture("feedback-flight")
        compose.mainClock.advanceTimeBy(900)
        assertEquals("landed once", 1, fx.arrivalsFor("tab:x"))
        assertEquals(0, fx.flying())
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
