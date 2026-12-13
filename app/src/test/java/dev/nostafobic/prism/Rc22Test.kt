package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.FrostedField
import dev.nostafobic.prism.design.GlassQuality
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.LocalFrostedField
import dev.nostafobic.prism.design.PageMotion
import dev.nostafobic.prism.design.PageSwitch
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.Textures
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.prismBackdrop
import dev.nostafobic.prism.design.pullMarkColor
import dev.nostafobic.prism.design.contrastRatio
import org.junit.Assert.assertEquals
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
 * rc22 (owner's recordings and words: "Fix this blur issue while changing tabs", "make every theme's texture like
 * linen", "the swipe up blur effect on the upper part of the screen", "change the refresh icon colour according to
 * theme").
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc22Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shoot(name: String? = null): Bitmap {
        compose.waitForIdle()
        val window = context.window
        val root = window.decorView
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, picture, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        if (result != PixelCopy.SUCCESS) compose.runOnIdle { root.draw(Canvas(picture)) }
        if (name != null) save(picture, name)
        return picture
    }

    /** How much fine detail (the texture) an area holds: each pixel's distance from its neighbours' average. */
    private fun detail(b: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Double {
        var sum = 0.0; var n = 0
        fun lum(x: Int, y: Int) = b.getPixel(x, y).let { ((it shr 16) and 255) * 0.299 + ((it shr 8) and 255) * 0.587 + (it and 255) * 0.114 }
        for (y in top + 3 until bottom - 3 step 2) for (x in left + 3 until right - 3 step 2) {
            val around = (lum(x - 3, y) + lum(x + 3, y) + lum(x, y - 3) + lum(x, y + 3)) / 4
            sum += abs(lum(x, y) - around); n++
        }
        return sum / n
    }

    private var tab by mutableStateOf("plain")

    @Test fun aPageNotShownYetLeavesNoFrostedPatchesWhileTabsChange() {
        Textures.load(context.applicationContext, "aurora")
        val field = FrostedField()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(look = PrismLooks.of("aurora"), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                Box(Modifier.fillMaxSize().prismBackdrop(field)) {
                    CompositionLocalProvider(LocalFrostedField provides field) {
                        PageSwitch(tab, motion = PageMotion.Glide, forward = { _, to -> to == "cards" }) { shown ->
                            // An empty page, and one with a big see-through card where the empty one shows the field.
                            Box(Modifier.fillMaxSize()) {
                                if (shown == "cards") Box(Modifier.padding(top = 300.dp, start = 24.dp, end = 24.dp).fillMaxWidth().height(260.dp)
                                    .glass(RoundedCornerShape(28.dp)))
                            }
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        val d = context.resources.displayMetrics.density
        // Where the card will be, away from where it glides in from (the right).
        fun area(b: Bitmap) = detail(b, (40 * d).toInt(), (330 * d).toInt(), (220 * d).toInt(), (530 * d).toInt())
        val sharp = area(shoot("rc22-tabs-plain"))
        compose.runOnIdle { tab = "cards" }
        compose.mainClock.advanceTimeByFrame(); compose.mainClock.advanceTimeByFrame()
        val starting = area(shoot("rc22-tabs-arriving"))
        assertTrue("the card's page isn't shown yet: no frosted patch where it will be ($sharp → $starting)", starting > sharp * 0.85)
        compose.mainClock.advanceTimeBy(2_000)
        val settled = area(shoot("rc22-tabs-cards"))
        assertTrue("shown, its card frosts the field ($sharp → $settled)", settled < sharp * 0.6)
        // And back: the card's page fades out, and with it the frost.
        compose.runOnIdle { tab = "plain" }
        compose.mainClock.advanceTimeBy(2_000)
        val back = area(shoot())
        assertTrue("left, the field is sharp again ($sharp → $back)", abs(back - sharp) < sharp * 0.1)
    }

    @Test fun thePullMarkTakesTheThemesColour() {
        PrismLooks.all.forEach { look ->
            val p = look.palette
            val mark = pullMarkColor(p)
            assertTrue("${look.key}: the mark stands out on the page", contrastRatio(mark, p.background) >= 3f)
            // Every coloured theme's mark is one of its colours, not its text colour (white on the night themes).
            if (look.themed) assertTrue("${look.key}: a theme colour", mark != p.ink || p.accent == p.ink)
        }
        assertEquals(PrismLooks.of("cognac").palette.accent, pullMarkColor(PrismLooks.of("cognac").palette))
        assertEquals(PrismLooks.of("aurora").palette.accent, pullMarkColor(PrismLooks.of("aurora").palette))
        assertEquals(PrismLooks.of("pitlane").palette.accent, pullMarkColor(PrismLooks.of("pitlane").palette))
    }
}
