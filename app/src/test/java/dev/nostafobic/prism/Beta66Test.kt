package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismTheme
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
 * beta66 (owner): a compact theme picker, an opening for every theme, a sharp logo, and no colour flash before a
 * themed opening. Pictures: app/build/screenshots/beta66-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta66Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun splashColor(style: Int): Int {
        val theme = compose.activity.resources.newTheme().apply { applyStyle(style, true) }
        val values = theme.obtainStyledAttributes(intArrayOf(android.R.attr.windowSplashScreenBackground))
        try { return values.getColor(0, 0) } finally { values.recycle() }
    }

    @Test fun eachThemeOpensFromItsOwnColour() {
        PrismLooks.all.forEach { look ->
            val style = if (look.dark) SplashLooks.style(true, "light", look.key) else SplashLooks.style(false, look.key, "dark")
            assertEquals(look.name, look.palette.background.toArgb(), splashColor(style))
        }
        // Auto by day: each pair opens from its day theme's colour.
        PrismLooks.light.forEach { day ->
            PrismLooks.dark.forEach { night ->
                assertEquals("${day.key}/${night.key}", day.palette.background.toArgb(), splashColor(SplashLooks.style(null, day.key, night.key)))
            }
        }
    }

    @Config(qualifiers = "+night")
    @Test fun autoByNightOpensFromTheNightThemesColour() {
        PrismLooks.light.forEach { day ->
            PrismLooks.dark.forEach { night ->
                assertEquals("${day.key}/${night.key}", night.palette.background.toArgb(), splashColor(SplashLooks.style(null, day.key, night.key)))
            }
        }
    }

    @Test fun thePickerIsSmallChipsAndPicksATheme() {
        val store = GrabStore.get(compose.activity)
        store.setPreferences { it.copy(theme = "system", dayLook = "light", nightLook = "dark") }
        compose.setContent {
            val prefs by store.settings.collectAsState()
            PrismTheme(look = PrismLooks.Dark) {
                Column(Modifier.fillMaxSize().background(PrismColors.Background).padding(PrismSpace.l)) {
                    Column(Modifier.testTag("picker")) { ThemeGallery(store, prefs) }
                }
            }
        }
        compose.waitForIdle()
        // The two rows and the note fit in well under a third of the screen (beta65's cards took more than half). rc16 (owner:
        // the chips were too small for what's drawn in them): previews four to a row, two rows a half, still under half the screen.
        val height = compose.onNodeWithTag("picker").getUnclippedBoundsInRoot().let { it.bottom - it.top }
        assertTrue("picker is $height tall", height < 440.dp)
        compose.onNodeWithText("Light").assertExists()
        compose.onNodeWithText("Dark").assertExists()
        shoot("beta66-theme-picker")
        compose.onNodeWithContentDescription("Indigo", substring = true).performClick()
        compose.waitForIdle()
        assertEquals("indigo", store.settings.value.nightLook)
        compose.onNodeWithText("Indigo").assertExists()
        shoot("beta66-theme-picker-indigo")
    }

    @Test fun everyThemeHasItsOwnOpening() {
        var look by mutableStateOf(PrismLooks.Light)
        var prepared = 0
        var finished = 0
        compose.mainClock.autoAdvance = false
        compose.setContent { key(look.key) { PrismIntro(look, { prepared++ }, { finished++ }) } }
        PrismLooks.all.forEachIndexed { n, l ->
            compose.runOnIdle { look = l }
            compose.waitForIdle() // the new opening is composed and its clock starts from here
            // Early, middle and settled.
            listOf(380L to "a", 820L to "b", 1720L to "c").fold(0L) { at, (time, frame) ->
                compose.mainClock.advanceTimeBy(time - at)
                shoot("beta66-intro-${l.key}-$frame")
                time
            }
            compose.mainClock.advanceTimeBy(700)
            compose.waitForIdle()
            assertEquals("${l.name} hands over once", n + 1, finished)
            assertEquals(n + 1, prepared)
        }
    }

    private fun shoot(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
