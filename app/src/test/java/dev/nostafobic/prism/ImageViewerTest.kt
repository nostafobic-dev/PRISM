package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.prismField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** PRISM's picture viewer (beta26): growing out of a tile, fully open, and deleting a picture. */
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
            PrismTheme(dark = false) {
                Box(Modifier.fillMaxSize().prismField(true)) { ImageViewer(state) }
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

    private fun capture(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
