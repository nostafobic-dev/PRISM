package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.PageIntro
import dev.nostafobic.qefto.ui.shell.PageIntros
import dev.nostafobic.qefto.ui.shell.QeftoLazyPage
import dev.nostafobic.qefto.ui.shell.QeftoPage
import kotlinx.coroutines.runBlocking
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
import kotlin.math.abs

/**
 * 2.1.0 design, part 3 (the owner's answers of 2026-12-19, N-326: N4, N5, N7; N-330). Page titles in sentence case and
 * the text colour in every theme, in the app and on the hub's pages; one filled button in a card (the Hub card: Start,
 * or Connect once the join form is ready; Scan QR code isn't filled); a page's explanation under its title shows until
 * the page has been left once, while live lines (counts, paths) always show. Pictures: app/build/screenshots/design3-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Design3Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** The themes that set titles in capitals until part 3. */
    private val capitals = listOf("zest", "pitlane", "cobalt", "radar")
    private val explanation = "Paste a link, choose the quality and Qefto saves it on this phone."

    @After fun reset() { GrabStore.get(compose.activity).setPreferences { it.copy(theme = "system", dayLook = "light", nightLook = "dark") } }

    private fun shot(name: String): Bitmap {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    private fun near(pixel: Int, color: Int, by: Int) =
        abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(color)) <= by &&
            abs(android.graphics.Color.green(pixel) - android.graphics.Color.green(color)) <= by &&
            abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(color)) <= by

    // ---- N4: titles -----------------------------------------------------------------------------------------------

    /**
     * Every theme's page titles are drawn in its text colour: Pitlane's were violet, Matcha's forest and Murano's oxblood.
     * Those stay the themes' second colour (`palette.title`), which the opening's tile and letters still use, so it ends
     * on the app icon (Rc12Test).
     */
    @Test fun titlesAreTheTextColourInEveryTheme() {
        var name by mutableStateOf("pitlane")
        compose.setContent {
            key(name) { QeftoTheme(look = QeftoLooks.of(name)) { QeftoPage { LargeTitle("Download") } } }
        }
        for (k in listOf("pitlane", "matcha", "murano", "cobalt")) {
            compose.runOnIdle { name = k }
            val b = shot("design3-title-$k")
            val p = QeftoLooks.of(k).palette
            val box = compose.onNodeWithText("Download").fetchSemanticsNode().boundsInRoot
            val at = IntArray(2).also { compose.activity.findViewById<android.view.View>(android.R.id.content).getLocationInWindow(it) }
            var ink = 0; var second = 0
            for (y in box.top.toInt() until box.bottom.toInt()) for (x in box.left.toInt() until box.right.toInt()) {
                val c = b.getPixel(at[0] + x, at[1] + y)
                if (near(c, p.ink.toArgb(), 4)) ink++
                if (k == "pitlane" && near(c, p.title.toArgb(), 40)) second++
            }
            assertTrue("$k: the title is the text colour ($ink px)", ink > 400)
            if (k == "pitlane") assertEquals("pitlane: no violet in the title", 0, second)
        }
        // The hub's pages: titles in the text colour, no capitals.
        val rules = File("src/main/assets/hub/themed.css").readText()
        val h1 = rules.substringAfter("h1,h2,").substringBefore("}")
        assertTrue("the hub's titles are the text colour: $h1", h1.contains("color:var(--ink)") && !h1.contains("text-transform"))
        QeftoLooks.all.filter { it.themed }.forEach { look ->
            assertFalse("${look.name}: no capitals on the hub's pages", WebThemes.css(look, "").contains("--caps"))
        }
    }

    /** The six themes that shouted their titles ("DOWNLOAD") now write them as they're spelled. */
    @Test fun titlesAreInSentenceCase() {
        var name by mutableStateOf(capitals.first())
        compose.setContent { key(name) { QeftoTheme(look = QeftoLooks.of(name)) { QeftoPage { LargeTitle("Download") } } } }
        for (k in capitals) {
            compose.runOnIdle { name = k }
            compose.waitForIdle()
            compose.onNodeWithText("Download").assertExists()
            assertEquals("$k: no capitals", 0, compose.onAllNodesWithText("DOWNLOAD").fetchSemanticsNodes().size)
        }
    }

    // ---- N7: page explanations ----------------------------------------------------------------------------------

    /** The explanation shows on the first visit; once the page is left it's gone, and only the title is left. */
    @Test fun anExplanationShowsUntilThePageIsLeft() {
        val context = compose.activity.applicationContext
        var page by mutableStateOf("download")
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Light) {
                when (page) {
                    "download" -> QeftoPage { LargeTitle("Download", intro = PageIntro("download", explanation)) }
                    else -> QeftoPage { LargeTitle("Queue") }
                }
            }
        }
        compose.onNodeWithText(explanation).assertExists()
        shot("design3-explanation-first")
        assertFalse("not read while still on the page", "download" in PageIntros.seen(context))
        compose.runOnIdle { page = "queue" }
        compose.waitForIdle()
        assertTrue("read once the page is left", "download" in PageIntros.seen(context))
        compose.runOnIdle { page = "download" }
        compose.waitForIdle()
        compose.onNodeWithText("Download").assertExists()
        compose.onNodeWithText(explanation).assertDoesNotExist()
        shot("design3-explanation-after")
    }

    /** In a long list the title's row is let go off screen; that isn't leaving, so the explanation is still there. */
    @Test fun scrollingAwayIsntLeaving() {
        val words = "Find any file on this phone by its name."
        var open by mutableStateOf(true)
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Light) {
                if (open) {
                    val list = rememberLazyListState()
                    QeftoLazyPage(state = list) {
                        item(key = "title") { LargeTitle("Search", intro = PageIntro("files.search", words)) }
                        items(80, key = { it }) { Box(Modifier.fillMaxWidth().height(72.dp)) }
                    }
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        list.scrollToItem(60)
                        list.scrollToItem(0)
                    }
                } else QeftoPage { LargeTitle("Clean") }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText(words).assertExists()
        assertFalse("files.search" in PageIntros.seen(compose.activity))
        compose.runOnIdle { open = false }
        compose.runOnIdle { open = true }
        compose.waitForIdle()
        compose.onNodeWithText(words).assertDoesNotExist()
    }

    /** Live lines aren't explanations: counts and places show on every visit; with both, the explanation follows. */
    @Test fun liveLinesStay() {
        var open by mutableStateOf(true)
        var rebuild by mutableStateOf(0)
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Light) {
                if (open) key(rebuild) { QeftoPage {
                    LargeTitle("Queue", "2 active · 1 done · 0 failed")
                    LargeTitle("Upload", "To Docs.", intro = PageIntro("cloud.upload", "Tap files to pick them, or hold a folder to send all of it."))
                } } else QeftoPage { LargeTitle("Library") }
            }
        }
        compose.onNodeWithText("2 active · 1 done · 0 failed").assertExists()
        compose.onNodeWithText("To Docs. Tap files to pick them, or hold a folder to send all of it.").assertExists()
        // Rebuilt in place (a theme change does this): not left, so the explanation is still there.
        compose.runOnIdle { rebuild++ }
        compose.waitForIdle()
        compose.onNodeWithText("To Docs. Tap files to pick them, or hold a folder to send all of it.").assertExists()
        // Left, and back.
        compose.runOnIdle { open = false }
        compose.waitForIdle()
        compose.runOnIdle { open = true }
        compose.waitForIdle()
        compose.onNodeWithText("2 active · 1 done · 0 failed").assertExists()
        compose.onNodeWithText("To Docs.").assertExists()
    }

    // ---- N5: one filled button per card -------------------------------------------------------------------------

    /** The middle of a button's left edge: its fill, or the card under it. */
    private fun fill(b: Bitmap, label: String): Int {
        val box = compose.onNode(hasText(label) and hasClickAction()).fetchSemanticsNode().boundsInRoot
        // The content view's place in the window: bounds are measured from it, the picture from the window.
        val at = IntArray(2).also { compose.activity.findViewById<android.view.View>(android.R.id.content).getLocationInWindow(it) }
        return b.getPixel(at[0] + box.left.toInt() + 8, at[1] + box.center.y.toInt())
    }

    /**
     * Hub is off: Start is the card's one filled button, Scan QR code isn't filled and Connect waits, greyed out. Once
     * the address and code are in, Connect is the filled one and Start steps back.
     */
    @Test fun theHubCardHasOneFilledButton() = runBlocking {
        val store = GrabStore.get(compose.activity)
        var key by mutableStateOf("pitlane")
        compose.mainClock.autoAdvance = false
        compose.setContent { key(key) { QeftoApp(store, Incoming(), {}, Destination.Hub) } }
        for (k in listOf("pitlane", "light", "cobalt")) {
            val look = QeftoLooks.of(k)
            compose.runOnIdle {
                store.setPreferences { it.copy(theme = if (look.dark) "dark" else "light", dayLook = look.key, nightLook = look.key) }
                key = k
            }
            compose.mainClock.advanceTimeBy(1_500)
            compose.waitForIdle()
            // The calmer night (N-361): the main action's fill is the primary fill (the bold colour by day, off-white at night).
            val accent = look.palette.primaryFill.toArgb()
            val b = shot("design3-hub-$k")
            assertTrue("$k: Start is filled", near(fill(b, "Start"), accent, 6))
            assertFalse("$k: Scan QR code isn't", near(fill(b, "Scan QR code"), accent, 40))
        }
        // The checkup's E7 (N-367): the form unfolds first, its Connect waiting.
        compose.onNodeWithText("Type it instead").performClick()
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        assertFalse("Connect waits", near(fill(shot("design3-hub-cobalt-form"), "Connect"), QeftoLooks.of("cobalt").palette.primaryFill.toArgb(), 40))
        // The form filled in: Connect takes the fill.
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextInput("192.168.1.5")
        fields[1].performTextInput("ABCD2345")
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        val accent = QeftoLooks.of("cobalt").palette.primaryFill.toArgb()
        val b = shot("design3-hub-cobalt-ready")
        assertTrue("Connect is filled", near(fill(b, "Connect"), accent, 6))
        assertFalse("Start steps back", near(fill(b, "Start"), accent, 40))
    }
}
