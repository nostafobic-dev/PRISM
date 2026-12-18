package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoMark
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The owner's mark (N-38): in-app tiles, the launcher icon and the opening, in both themes (app/build/screenshots/brand-*.png). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class BrandScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun glyphStaysInsideItsBox() {
        assertEquals(4, QeftoMark.paths.size)
        QeftoMark.paths.forEachIndexed { i, path ->
            val bounds = path.getBounds()
            // beta66: the round corners' control points may stand up to 2 units past the box; the drawn curve doesn't.
            assertTrue("piece $i: $bounds", bounds.left >= -2f && bounds.top >= -2f && bounds.right <= 102f && bounds.bottom <= 102f)
            assertTrue("piece $i is a real shape", bounds.width > 20f && bounds.height > 20f)
            assertTrue("centroid $i inside its piece", bounds.contains(QeftoMark.centroids[i]))
        }
    }

    @Test fun tilesLight() = tiles("brand-tiles-light", dark = false)

    @Test fun tilesDark() = tiles("brand-tiles-dark", dark = true)

    @Test fun launcherIcon() {
        val context = compose.activity
        val size = 432
        val bitmap = Bitmap.createBitmap(size * 3 + 80, size + 40, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFFDCE3EA.toInt())
        val foreground = context.getDrawable(R.drawable.ic_qefto_launcher)!!
        val tile = context.getColor(R.color.qefto_icon_tile)
        // Three common launcher masks over the 108 dp layers: rounded square, squircle-ish, circle.
        listOf(0.16f, 0.30f, 0.5f).forEachIndexed { i, corner ->
            canvas.save()
            canvas.translate(20f + i * (size + 20f), 20f)
            val inset = size * 18f / 108f
            val visible = RectF(inset, inset, size - inset, size - inset)
            canvas.clipPath(Path().apply { addRoundRect(visible, visible.width() * corner, visible.width() * corner, Path.Direction.CW) })
            canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), Paint().apply { color = tile })
            foreground.setBounds(0, 0, size, size)
            foreground.draw(canvas)
            canvas.restore()
        }
        save("brand-launcher", bitmap)
    }

    @Test fun openingLight() = opening("brand-intro-light", dev.nostafobic.qefto.design.QeftoLooks.Light)

    @Test fun openingDark() = opening("brand-intro-dark", dev.nostafobic.qefto.design.QeftoLooks.Dark)

    private fun tiles(name: String, dark: Boolean) {
        compose.setContent {
            QeftoTheme(dark = dark) {
                Column(
                    Modifier.fillMaxSize().background(QeftoColors.Background).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(30, 44, 72, 128).forEach { QeftoLogo(Modifier.size(it.dp)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        QeftoLogo(Modifier.size(30.dp))
                        QeftoWordmark(fontSize = 21.sp)
                    }
                }
            }
        }
        capture(name)
    }

    private fun opening(name: String, look: dev.nostafobic.qefto.design.QeftoLook) {
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoIntro(look, {}, {}) }
        // Pieces mid-flight, pieces home with the tile opening, the settled mark with its wordmark.
        listOf(320L to "a", 640L to "b", 1450L to "c").fold(0L) { at, (time, frame) ->
            compose.mainClock.advanceTimeBy(time - at)
            capture("$name-$frame")
            time
        }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        save(name, bitmap)
    }

    private fun save(name: String, bitmap: Bitmap) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
