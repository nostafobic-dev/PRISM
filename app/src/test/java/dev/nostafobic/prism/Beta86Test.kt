package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import dev.nostafobic.prism.design.PrismLooks
import org.junit.Assert.assertEquals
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
 * beta86 (owner: Signal's blue icon looked like Voltage's, but Signal is midnight and sunset orange; chose a midnight
 * tile with an orange mark and an "orange beacon" intro). Pictures: app/build/screenshots/beta86-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta86Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val signal = PrismLooks.of("signal").palette

    private fun near(pixel: Int, color: Color, by: Int = 40): Boolean {
        val c = color.toArgb()
        return abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(c)) < by &&
            abs(android.graphics.Color.green(pixel) - android.graphics.Color.green(c)) < by &&
            abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(c)) < by
    }

    private fun count(bitmap: Bitmap, color: Color): Int {
        var n = 0
        for (y in 0 until bitmap.height step 3) for (x in 0 until bitmap.width step 3) if (near(bitmap.getPixel(x, y), color)) n++
        return n
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun signalsIconIsMidnightWithAnOrangeMark() {
        val context = compose.activity
        fun draw(id: Int) = Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888).also { b ->
            context.getDrawable(id)!!.apply { setBounds(0, 0, 216, 216) }.draw(Canvas(b))
        }
        val icon = draw(R.mipmap.ic_prism_signal)
        val voltage = draw(R.mipmap.ic_prism_voltage)
        save(Bitmap.createBitmap(448, 216, Bitmap.Config.ARGB_8888).also { sheet ->
            Canvas(sheet).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(icon, 0f, 0f, null); drawBitmap(voltage, 232f, 0f, null) }
        }, "beta86-signal-icon")
        // The tile is Signal's midnight; the mark its sunset orange.
        assertTrue(near(icon.getPixel(24, 24), signal.background, 6))
        assertTrue("an orange mark", count(icon, signal.accent) > 300)
        // Nothing of the old electric blue, and nothing like Voltage's cobalt tile.
        assertEquals(0, count(icon, Color(0xFF2A62F0)))
        assertTrue(!near(icon.getPixel(24, 24), Color(0xFF2A3BF5), 120))
    }

    @Test fun signalsIntroIsAnOrangeBeacon() {
        compose.mainClock.autoAdvance = false
        compose.setContent { PrismIntro(PrismLooks.of("signal"), {}, {}) }
        compose.waitForIdle()
        var at = 0L
        for ((time, frame) in listOf(380L to "a", 820L to "b", 1720L to "c")) {
            compose.mainClock.advanceTimeBy(time - at); at = time
            compose.waitForIdle()
            val root = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            compose.runOnIdle { root.draw(Canvas(bitmap)) }
            save(bitmap, "beta86-intro-signal-$frame")
            if (frame == "c") {
                // Settled: the orange mark is there and the old blue tile and corner dot are gone.
                assertTrue("orange mark", count(bitmap, signal.accent) > 200)
                assertEquals("no blue tile", 0, count(bitmap, Color(0xFF2A62F0)))
            }
        }
    }
}
