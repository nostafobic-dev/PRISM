package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SectionCard
import dev.nostafobic.qefto.design.qeftoBackdrop
import org.junit.After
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
 * The owner after rc15 (N-363), with two screenshots of You → Style in Jade: "why some new option's selection ui are
 * different? There's only white border. But it should be filled with theme colour … Make them all same … across the
 * app". The chosen Motion, Tab bar and Effects choice is filled with the theme's colour like every chip; the chosen
 * theme and app icon sit on a plate of it. Pictures: filledchoice-<theme>-style.png, filledchoice-<theme>-themes.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class FilledChoiceTest {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val looks = listOf("jade", "cobalt", "dark", "light", "linen", "zest")

    @After fun reset() {
        GrabStore.get(compose.activity).setPreferences { it.copy(theme = "system", dayLook = "light", nightLook = "dark", motion = "classic", effects = "auto", bar = "glass") }
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shoot(): Bitmap {
        compose.waitForIdle()
        val window = compose.activity.window
        val root = window.decorView
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, picture, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        if (result != PixelCopy.SUCCESS) compose.runOnIdle { root.draw(Canvas(picture)) }
        return picture
    }

    private fun near(pixel: Int, color: Color, by: Int = 10): Boolean {
        val c = color.toArgb()
        return abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(c)) <= by &&
            abs(android.graphics.Color.green(pixel) - android.graphics.Color.green(c)) <= by &&
            abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(c)) <= by
    }

    private fun hex(pixel: Int) = "#%06X".format(pixel and 0xFFFFFF)

    private fun bounds(description: String): Rect = compose.onNode(SemanticsMatcher("starts with $description") { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith(description) } == true
    }).fetchSemanticsNode().boundsInWindow

    @Test fun theStylesChoicesAreFilledWithTheThemesColour() {
        val store = GrabStore.get(compose.activity)
        store.setPreferences { it.copy(motion = "crisp", effects = "auto", bar = "glass") }
        var name by mutableStateOf(looks.first())
        compose.setContent {
            val prefs by store.settings.collectAsState()
            QeftoTheme(look = QeftoLooks.of(name)) {
                Box(Modifier.fillMaxSize().qeftoBackdrop().padding(QeftoSpace.l, 80.dp)) {
                    SectionCard("Style", detail = "How Qefto moves and feels.") { StylePicker(store, prefs) }
                }
            }
        }
        for (look in looks) {
            compose.runOnIdle { name = look }
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
            val p = QeftoLooks.of(look).palette
            val picture = shoot()
            save(picture, "filledchoice-$look-style")
            // Inside each chosen chip, left of its words: the theme's colour. An unchosen one isn't.
            for (chosen in listOf("Crisp motion", "Auto effects", "Glass tab bar")) {
                val b = bounds(chosen)
                val pixel = picture.getPixel((b.left + with(compose.density) { 10.dp.toPx() }).toInt(), (b.top + b.height * 0.5f).toInt())
                assertTrue("$look: $chosen is filled with the theme's colour (${hex(pixel)} vs ${hex(p.accent.toArgb())})", near(pixel, p.accent))
            }
            for (other in listOf("Calm motion", "Basic effects", "Meniscus tab bar")) {
                val b = bounds(other)
                val pixel = picture.getPixel((b.left + with(compose.density) { 10.dp.toPx() }).toInt(), (b.top + b.height * 0.5f).toInt())
                assertTrue("$look: $other isn't (${hex(pixel)})", !near(pixel, p.accent, 24))
            }
        }
    }

    @Test fun theChosenThemeAndIconSitOnAPlateOfTheThemesColour() {
        val store = GrabStore.get(compose.activity)
        var name by mutableStateOf(looks.first())
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(name)) {
                Box(Modifier.fillMaxSize().qeftoBackdrop().padding(QeftoSpace.l, 60.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                        SectionCard("Themes") { ThemeGallery(store, Preferences(theme = "dark", dayLook = "linen", nightLook = "jade")) }
                        SectionCard("App icon") { Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) { AppIconSettings() } }
                    }
                }
            }
        }
        for (look in looks) {
            compose.runOnIdle { name = look }
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
            val p = QeftoLooks.of(look).palette
            val picture = shoot()
            save(picture, "filledchoice-$look-themes")
            // The chosen night theme (Jade): the plate shows between the preview's edge and the tap area's.
            val theme = bounds("Jade.")
            val tx = (theme.left + theme.width * 0.03f).toInt(); val ty = (theme.top + theme.height * 0.5f).toInt()
            assertTrue("$look: the chosen theme's plate (${hex(picture.getPixel(tx, ty))} vs ${hex(p.accent.toArgb())})", near(picture.getPixel(tx, ty), p.accent))
            val other = bounds("Cobalt.")
            assertTrue("$look: an unchosen theme has no plate", !near(picture.getPixel((other.left + other.width * 0.03f).toInt(), (other.top + other.height * 0.5f).toInt()), p.accent, 24))
            // The app icon in use: on its plate, between the tile's edge and the smaller icon.
            val icon = compose.onNode(SemanticsMatcher("in use") { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.endsWith(", in use") } == true
            }).fetchSemanticsNode().boundsInWindow
            val ix = (icon.left + icon.width * 0.115f).toInt(); val iy = (icon.top + icon.height * 0.5f).toInt()
            assertTrue("$look: the icon in use sits on a plate (${hex(picture.getPixel(ix, iy))} vs ${hex(p.accent.toArgb())})", near(picture.getPixel(ix, iy), p.accent))
        }
        val gallery = File("src/main/java/dev/nostafobic/qefto/ThemeGallery.kt").readText()
        val style = File("src/main/java/dev/nostafobic/qefto/StylePicker.kt").readText()
        val icons = File("src/main/java/dev/nostafobic/qefto/AppIcons.kt").readText()
        assertTrue("no white ring left on a choice", listOf(gallery, style, icons).none { it.contains("QeftoColors.White, corner") || it.contains("val edge = QeftoColors.White") })
    }
}
