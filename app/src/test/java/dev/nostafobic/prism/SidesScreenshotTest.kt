package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.ui.shell.Destination
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The sides frame (N-39): the side picker, the profile sheet, the tour and the pull at the top of a page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SidesScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun app(start: Destination = Destination.Download) {
        compose.setContent { PrismApp(GrabStore.get(compose.activity), Incoming(), {}, start) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun holdLogo(side: String = "Media") =
        compose.onNodeWithContentDescription("PRISM, $side side", substring = true).performTouchInput { longClick() }

    @Test fun sidePicker() {
        app()
        holdLogo()
        compose.mainClock.advanceTimeBy(900)
        capture("sides-picker")
    }

    /** The live sides menu (beta22.1): frames of it opening, then the held finger sliding onto Hub. */
    @Test fun sidesMenuMotion() {
        app()
        compose.mainClock.autoAdvance = false
        val logo = compose.onNodeWithContentDescription("PRISM, Media side", substring = true)
        val bounds = logo.fetchSemanticsNode().boundsInRoot
        val root = compose.onRoot().fetchSemanticsNode().size
        logo.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(560)
        for ((i, t) in listOf(60L, 90L, 110L, 160L, 400L).withIndex()) { compose.mainClock.advanceTimeBy(t); capture("sides-open-$i") }
        // Slide the same finger onto Hub (the right-hand piece).
        val big = minOf(root.width, root.height) * 0.62f
        val target = androidx.compose.ui.geometry.Offset(root.width / 2f + big * 0.3f, root.height * 0.45f + big * 0.15f)
        logo.performTouchInput { moveTo(target - bounds.topLeft) }
        compose.mainClock.advanceTimeBy(300)
        capture("sides-hover")
        logo.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithContentDescription("PRISM, Hub side", substring = true).assertExists()
    }

    /** beta23.1: a tap doesn't turn sides; the logo wiggles and asks to be held. */
    @Test fun tappingTheLogoAsksToHold() {
        app()
        compose.onNodeWithContentDescription("PRISM, Media side", substring = true).performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("Hold to switch sides").assertExists()
        capture("sides-next")
        compose.mainClock.advanceTimeBy(2_500)
        compose.onNodeWithContentDescription("PRISM, Media side", substring = true).assertExists()
    }

    @Test fun turningToTheCloudSide() {
        app()
        holdLogo()
        compose.mainClock.advanceTimeBy(900)
        compose.onNodeWithText("Cloud").performClick()
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(160)
        capture("sides-turn")
        compose.mainClock.advanceTimeBy(1_500)
        capture("sides-cloud")
    }

    @Test fun profileSheet() {
        app(Destination.Cloud)
        compose.onNodeWithText("Sign in").performClick()
        compose.mainClock.advanceTimeBy(800)
        capture("sides-you")
    }

    @Test fun betaLogInTheProfileSheet() {
        app(Destination.Cloud)
        compose.onNodeWithText("Sign in").performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("Keep a detailed log").performScrollTo()
        compose.mainClock.advanceTimeBy(400)
        capture("sides-you-beta-log")
    }

    @Test fun betaLogPanel() {
        compose.setContent {
            PrismTheme(dark = false) {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(dev.nostafobic.prism.design.PrismSpace.l)) { BetaLogPanel() }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        capture("beta-log-panel")
    }

    @Test fun pullAtTheTop() {
        app(Destination.MediaSettings)
        compose.onNodeWithText("Where downloads go, formats and sign-ins for sites.").performTouchInput {
            down(center)
            repeat(12) { moveBy(androidx.compose.ui.geometry.Offset(0f, 40f)) }
        }
        compose.mainClock.advanceTimeBy(100)
        capture("sides-pull")
    }

    @Test fun tour() {
        compose.setContent { PrismTheme(dark = false) { WelcomeTour {} } }
        compose.mainClock.advanceTimeBy(1_600)
        capture("tour-1")
        compose.onNodeWithText("Next").performClick()
        compose.mainClock.advanceTimeBy(1_600)
        capture("tour-2")
    }

    @Test fun tourDark() {
        compose.setContent { PrismTheme(dark = true) { WelcomeTour {} } }
        repeat(4) { compose.mainClock.advanceTimeBy(400) }
        compose.onNodeWithText("Next").performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("Next").performClick()
        compose.mainClock.advanceTimeBy(1_600)
        capture("tour-3-dark")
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
