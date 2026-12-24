package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLang
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.Side
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 2.1.1 part 2 (N-387): the frame, the tour, You and a tip in Bangla, with pictures. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class BanglaScreensTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before fun fresh() = GrabStore::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    @After fun english() = QeftoLang.set(RuntimeEnvironment.getApplication(), Lang.English)

    private fun speak(lang: Lang) = QeftoLang.set(RuntimeEnvironment.getApplication(), lang)

    private fun menu(name: String) {
        compose.setContent { QeftoApp(GrabStore.get(compose.activity), Incoming(), {}, Destination.Download) }
        compose.mainClock.advanceTimeBy(1_000)
        capture("bangla-frame-$name")
        compose.onNodeWithContentDescription("Qefto,", substring = true).performTouchInput { longClick() }
        compose.mainClock.advanceTimeBy(1_200)
        capture("bangla-sides-$name")
    }

    @Test fun `the sides menu, English`() = menu("en")
    @Test fun `the sides menu, Bangla`() { speak(Lang.Bangla); menu("bn") }
    @Test @Config(qualifiers = "w411dp-h891dp-night-xxhdpi") fun `the sides menu, Bangla, night`() { speak(Lang.Bangla); menu("bn-night") }
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi") fun `the sides menu, Bangla, narrow`() {
        RuntimeEnvironment.setFontScale(1.3f); speak(Lang.Bangla); menu("bn-narrow")
    }

    private fun tour(name: String, dark: Boolean = false) {
        compose.setContent { QeftoTheme(dark = dark) { WelcomeTour {} } }
        compose.mainClock.advanceTimeBy(1_600)
        capture("bangla-tour-$name")
    }

    @Test fun `the tour's switch sits beside the logo and changes the language at once`() {
        tour("en")
        val bangla = compose.onNodeWithContentDescription("বাংলা")
        compose.onNodeWithContentDescription("English").assertIsSelected().assertHeightIsAtLeast(48.dp)
        val at = bangla.assertIsNotSelected().getUnclippedBoundsInRoot()
        assertTrue("in the upper left: $at", at.right < 200.dp && at.top < 80.dp)
        bangla.performClick()
        compose.mainClock.advanceTimeBy(600)
        assertEquals(Lang.Bangla, QeftoLang.current)
        bangla.assertIsSelected()
        compose.onNodeWithText("Qefto-তে স্বাগতম", substring = true).assertExists()
        capture("bangla-tour-bn")
    }

    @Test fun `the tour in Bangla, dark`() { speak(Lang.Bangla); tour("bn-dark", dark = true) }
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi") fun `the tour in Bangla, narrow with larger text`() {
        RuntimeEnvironment.setFontScale(1.3f); speak(Lang.Bangla); tour("bn-narrow")
    }

    private fun you(name: String, dark: Boolean = false) {
        val store = GrabStore.get(compose.activity)
        compose.setContent {
            QeftoTheme(dark = dark) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).verticalScroll(rememberScrollState()).padding(QeftoSpace.l),
                    verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                    YouCards(store, Preferences(), null, null, Side.Media, {}, {}, {}, {}, {})
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        capture("bangla-you-$name")
    }

    @Test fun `You has the language after Settings`() {
        you("en")
        compose.onNodeWithText("Language").performScrollTo().assertExists()
        compose.onNodeWithText("বাংলা").performClick()
        compose.mainClock.advanceTimeBy(600)
        assertEquals(Lang.Bangla, QeftoLang.current)
        compose.onNodeWithText("ভাষা").assertExists()
        capture("bangla-you-bn")
    }

    @Test @Config(qualifiers = "w411dp-h4000dp-xhdpi") fun `You in Bangla, whole`() { speak(Lang.Bangla); you("bn-whole") }
    @Test @Config(qualifiers = "w411dp-h4000dp-xhdpi") fun `You in Bangla, whole, dark`() { speak(Lang.Bangla); you("bn-whole-dark", dark = true) }
    @Test @Config(qualifiers = "w320dp-h5200dp-xhdpi") fun `You in Bangla, narrow with larger text`() {
        RuntimeEnvironment.setFontScale(1.3f); speak(Lang.Bangla); you("bn-narrow")
    }

    @Test @Config(qualifiers = "w320dp-h5200dp-xhdpi") fun `You in English, narrow with larger text`() { RuntimeEnvironment.setFontScale(1.3f); you("en-narrow") }

    /** The words longer than their share of the row: the buttons go under one another, side by side where they fit. */
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi") fun `a row of buttons breaks rather than cut a word`() {
        val large = androidx.compose.runtime.mutableStateOf(false)
        compose.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, if (large.value) 1.3f else 0.8f)) {
                QeftoTheme(dark = false) {
                    dev.nostafobic.qefto.design.ButtonRow(Modifier.padding(QeftoSpace.xl)) {
                        for (word in listOf("লগ শেয়ার", "কপি করুন", "মুছে ফেলুন")) dev.nostafobic.qefto.design.GlassButton(word, {}, Modifier.weight(1f))
                    }
                }
            }
        }
        fun top(word: String) = compose.onNodeWithText(word).getUnclippedBoundsInRoot().top
        assertEquals(top("লগ শেয়ার"), top("মুছে ফেলুন"))
        large.value = true
        compose.waitForIdle()
        assertTrue(top("কপি করুন") > top("লগ শেয়ার"))
        assertEquals("the two that fit share a row", top("কপি করুন"), top("মুছে ফেলুন"))
    }

    @Test fun `the tip about Bangla has one button and no Never show`() {
        val tip = Tips.of(Tips.LANGUAGE)!!
        compose.setContent {
            QeftoTheme(dark = false) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(QeftoSpace.l)) { TipCard(tip, tip.text, {}, {}, {}) }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        capture("bangla-tip")
        compose.onNodeWithText("ভাষা বদলান").assertExists()
        compose.onNodeWithText("Never show").assertDoesNotExist()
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
