package dev.nostafobic.qefto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.qefto.design.IconStyle
import dev.nostafobic.qefto.design.QeftoStyle
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.Styles
import dev.nostafobic.qefto.design.qeftoField
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.QeftoPage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 2.1.0 rc3 bug list, part 1 (the owner's list of 2026-12-19, N-332): About with the owner's logo and their words
 * (item 1), no count line under Library (item 5), the icons always Phosphor Light (item 7), hub transfers on the hub
 * mark only (item 17). Item 6 (the page locked while it refreshes) is in Beta94Test, item 19 (Sign out last) in
 * Rc33Test, the hub's Not encrypted note in tools/hub/theme-check.mjs. Pictures: app/build/screenshots/rc3list1-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc3List1Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @After fun reset() = QeftoStyle.set(Styles())

    // --- 1: About ---------------------------------------------------------------------------------------------------

    @Test fun aboutHasTheOwnersLogoAndWords() {
        compose.setContent { QeftoTheme { Box(Modifier.fillMaxSize().qeftoField(true)) { QeftoPage { AboutCards() } } } }
        compose.onNodeWithText("Hi, I'm Farhan").assertExists()
        compose.onNodeWithText("AKA ISeeBlueZz · I made QEFTO").assertExists()
        assertTrue(About.BIO, About.BIO.startsWith("I'm currently 19. "))
        assertFalse("the name and AKA are in the header, not the paragraph", About.BIO.contains("Farhan") || About.BIO.contains("aka"))
        capture("rc3list1-about")
        // The logo is drawn in its own colours: the header shows its blues, which no theme's text colour is.
        val shot = shot()
        val blues = (0 until shot.height / 3).sumOf { y -> (0 until shot.width / 2).count { x -> shot.getPixel(x, y) == 0xFF096FED.toInt() } }
        assertTrue("the logo's own blue is on screen ($blues px)", blues > 20)
    }

    /** Side by side the GitHub button read "QEFTO's code…"; now it's whole, also on a narrow phone with large text. */
    @Test fun theCodeButtonIsNeverCut() {
        compose.setContent {
            QeftoTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.3f)) {
                    Box(Modifier.width(328.dp).qeftoField(true)) { QeftoPage { AboutCards() } }
                }
            }
        }
        capture("rc3list1-about-narrow")
        for (label in listOf("QEFTO's code ↗", "My projects ↗")) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(label).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            val layout = layouts.single()
            // Whole: one line, not ended in "…", and it ends inside the room the button gives it.
            assertTrue("$label fits (${layout.getLineRight(0)} of ${layout.layoutInput.constraints.maxWidth} px)",
                layout.lineCount == 1 && !layout.isLineEllipsized(0) && layout.getLineRight(0) <= layout.layoutInput.constraints.maxWidth)
        }
    }

    // --- 5: Library -------------------------------------------------------------------------------------------------

    @Test fun libraryHasNoCountLine() {
        val store = GrabStore.get(compose.activity)
        compose.setContent { QeftoApp(store, Incoming(), {}, Destination.Library) }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onNodeWithText("No videos yet").assertExists()
        compose.onNodeWithText("Other files are in Files.", substring = true).assertDoesNotExist()
        compose.onNodeWithText("0 songs", substring = true).assertDoesNotExist()
    }

    // --- 7: icons ---------------------------------------------------------------------------------------------------

    @Test fun theIconsArePhosphorLightWhateverWasSaved() {
        // Whatever else is picked, the app draws Phosphor Light; Preferences has no icon choice to keep.
        val store = GrabStore.get(compose.activity)
        store.setPreferences { it.copy(motion = "playful", bar = "meniscus") }
        assertEquals(IconStyle.Light, QeftoStyle.current.value.icons)
        store.setPreferences { it.copy(motion = "classic", bar = "glass") }
        assertEquals(IconStyle.Light, QeftoStyle.current.value.icons)
        assertEquals(IconStyle.Light, Styles().icons)
        assertFalse(Preferences::class.java.declaredFields.any { it.name == "icons" })
    }

    // --- 17: hub transfers ------------------------------------------------------------------------------------------

    @Test fun theJobsMarkLeavesTheHubsTransfersToTheHubMark() {
        fun job(key: String, kind: JobKind) = WorkJob(key, kind, key, "clip.mp4", 0, 1, 0.5f, null, true, JobStop.Tracked(key), true)
        val all = listOf(job("hub-send", JobKind.Send), job("downloads", JobKind.Download), job("hub-receive", JobKind.Receive), job("files", JobKind.Copy))
        assertEquals(listOf("downloads", "files"), markedJobs(all).map { it.key })
        assertTrue(markedJobs(listOf(job("hub-send", JobKind.Send))).isEmpty())
    }

    private fun shot(): Bitmap {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun capture(name: String) {
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        val bitmap = shot()
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
