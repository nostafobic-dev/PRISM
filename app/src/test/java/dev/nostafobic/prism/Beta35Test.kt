package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismFx
import dev.nostafobic.prism.design.PrismRadius
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.prismFx
import dev.nostafobic.prism.design.rememberPrismFx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** beta35: the light that crosses a card when you tap Analyze stays inside the card's rounded corners. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta35Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun analyzeLightStaysInsideTheCard() {
        var fx: PrismFx? = null
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(dark = true) {
                Box(Modifier.fillMaxSize().background(PrismColors.Background).padding(16.dp)) {
                    val effect = rememberPrismFx().also { fx = it }
                    GlassPanel(Modifier.height(220.dp).testTag("card").prismFx(effect, RoundedCornerShape(PrismRadius.card))) {
                        PrismText("Media link")
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        val card = compose.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot
        val before = window()
        compose.runOnIdle { fx!!.start() }
        compose.mainClock.advanceTimeBy(330)
        val during = window()
        capture("analyze-light")
        // The very corners lie outside the rounded card: they must look the same with the light crossing.
        val l = card.left.toInt() + 2; val t = card.top.toInt() + 2; val r = card.right.toInt() - 3; val b = card.bottom.toInt() - 3
        for ((x, y) in listOf(l to t, r to t, l to b, r to b)) assertEquals("corner at $x,$y", before.getPixel(x, y), during.getPixel(x, y))
        // And the light does show inside.
        val cx = card.center.x.toInt(); val cy = card.center.y.toInt()
        assertTrue("the light crosses the card", (card.left.toInt() + 20 until card.right.toInt() - 20 step 8).any { x -> before.getPixel(x, cy) != during.getPixel(x, cy) } || before.getPixel(cx, cy) != during.getPixel(cx, cy))
    }

    private fun window(): Bitmap {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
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
