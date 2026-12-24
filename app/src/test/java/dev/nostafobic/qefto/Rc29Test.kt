package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.files.Starred
import dev.nostafobic.qefto.ui.shell.QeftoScaffold
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
 * rc29 (owner's batch, 2026-12-14): Files → Kinds → Downloads and Files → Places → Starred are gone; Back returns to the
 * page a place was opened from (Places → Download back to the Files home, not Internal storage), on the Cloud side too;
 * the Save location sheet's choices are one set of full-width rows, and settings cards' buttons are as wide as the card.
 * Pictures: app/build/screenshots/rc29-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc29Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun waitFor(text: String) = compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun gone(text: String) = compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }
    private fun back() { compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle() }
    private fun tap(text: String) = compose.onNodeWithText(text).performScrollTo().performSemanticsAction(SemanticsActions.OnClick)

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The page and every pop-up window over it, as the phone draws them. */
    private fun shot(name: String) {
        compose.waitForIdle()
        val window = compose.activity.window
        val root = window.decorView
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, picture, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        compose.runOnIdle {
            val canvas = Canvas(picture)
            if (result != PixelCopy.SUCCESS) root.draw(canvas)
            val global = Class.forName("android.view.WindowManagerGlobal")
            @Suppress("UNCHECKED_CAST")
            val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(global.getMethod("getInstance").invoke(null)) as List<android.view.View>
            views.filter { it !== root && it.isShown && it.width > 0 }.forEach { it.draw(canvas) }
        }
        save(picture, name)
    }

    private fun files() {
        PhoneFiles.accessCheck = { true }
        val root = Environment.getExternalStorageDirectory()
        File(root, "Download/Holiday").mkdirs()
        File(root, "Download/Holiday/beach.jpg").writeText("jpg")
        File(root, "Download/report.pdf").writeText("pdf")
        File(root, "DCIM/Camera").mkdirs()
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("dark")) {
                QeftoScaffold(dev.nostafobic.qefto.ui.shell.Side.Files, dev.nostafobic.qefto.ui.shell.Destination.Files,
                    listOf(dev.nostafobic.qefto.design.GlassTab("files", "Browse", R.drawable.ic_folder)), {}, ToastState(),
                    dev.nostafobic.qefto.ui.shell.TitleCollapse(), {}, {}) { _ ->
                    PhoneBrowser(Preferences(), "Browse", "Everything on this phone, by kind and by folder.")
                }
            }
        }
        waitFor("Places")
    }

    @Test fun backFromAPlaceGoesToTheFilesHome() {
        files()
        // The owner's case: Places → Download, then Back: the Files home, not Internal storage.
        tap("Download"); waitFor("Holiday")
        back(); waitFor("Places")
        compose.onNodeWithText("Holiday").assertDoesNotExist()
        compose.onNodeWithText("All folders").assertExists()
        // A folder opened inside it comes back to it, then to the home.
        tap("Download"); waitFor("Holiday")
        compose.onNodeWithText("Holiday").performClick(); waitFor("beach.jpg")
        back(); waitFor("Holiday")
        compose.onNodeWithText("report.pdf").assertExists()
        back(); waitFor("Places")
        // From Internal storage, Back still climbs the way it went in.
        tap("Internal storage"); waitFor("Download")
        compose.onAllNodesWithText("Download")[0].performClick(); waitFor("Holiday")
        back(); waitFor("DCIM")
        back(); waitFor("Places")
        // The home again: Download is its place row only, not a folder in a listing.
        compose.onNodeWithText("Downloads from any app").assertExists()
        assertEquals(1, compose.onAllNodesWithText("Download").fetchSemanticsNodes().size)
        // The title's back arrow goes the same way as the phone's Back.
        tap("Camera"); waitFor("Camera")
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Back"))).performClick()
        waitFor("Places")
        compose.onNodeWithText("All folders").assertExists()
    }

    @Test fun theFilesHomeHasNoDownloadsKindAndNoStarredRow() {
        val root = Environment.getExternalStorageDirectory()
        File(root, "Download/Holiday").mkdirs()
        Starred.load(compose.activity)
        val holiday = File(root, "Download/Holiday").path
        if (holiday !in Starred.paths.value) Starred.toggle(compose.activity, holiday)
        files()
        waitFor("Images")
        shot("rc29-files-home")
        compose.onNodeWithText("Downloads").assertDoesNotExist()
        compose.onNodeWithText("Starred").assertDoesNotExist()
        compose.onNodeWithText("Star files and folders to find them here").assertDoesNotExist()
        // A starred folder is still a place, a tap away.
        compose.onNodeWithText("Holiday").assertExists()
        Starred.toggle(compose.activity, holiday)
        assertFalse(dev.nostafobic.qefto.files.Category.entries.any { it.label == "Downloads" })
    }

    @Test fun aPlaceTrailReturnsWhereEachPageWasOpenedFrom() {
        val trail = PlaceTrail(mutableStateOf(emptyList()))
        assertTrue(trail.isEmpty)
        trail.opened("home"); trail.opened("dir:/a")
        assertEquals("dir:/a", trail.back())
        assertEquals("home", trail.back())
        assertNull("nothing kept: the caller climbs to the parent", trail.back())
        repeat(TRAIL_MAX + 10) { trail.opened("p$it") }
        var kept = 0
        while (trail.back() != null) kept++
        assertEquals(TRAIL_MAX, kept)
    }

    @Test fun cloudBackFollowsTheTrailAndSearchGoesBackToSearch() {
        val src = File("src/main/java/dev/nostafobic/qefto/CloudScreen.kt").readText()
        val files = src.substringAfter("private fun CloudFiles(")
        assertTrue("opening a place remembers where from", "if (from == place) trail.opened(from)" in files)
        assertTrue("Back takes the trail first, then the parent", "trail.back() ?: parentOf(p)" in files)
        assertTrue("a folder from Search goes back to Search", "to.startsWith(FROM_SEARCH)" in files && "toSearch()" in files)
        assertTrue("Search leaves a step back to it", "cloudTrail.opened(FROM_SEARCH + cloudPlace.value)" in src)
        assertTrue("the upload picker and Edit albums go back the same way", "space) { up(current) }" in files && "CloudAlbumsEdit(cloud) { up(current) }" in files)
        // Kept beside the places, so they live as long as them (the Safe's page leaves composition when it locks).
        assertTrue(src.substringAfter("private fun CloudHome(").substringBefore("PageSwitch").let { "rememberPlaceTrail()" in it })
    }

    @Test fun theSaveLocationChoicesAreOneSetOfRows() {
        val current = mutableStateOf(Destination())
        val look = mutableStateOf("dark")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(look.value)) {
                Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                    DestinationDialog(current.value, {}, {})
                }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        // 2.1.0 (owner after rc13): Pick a folder is gone; a folder picked with it before shows only while it's in use.
        val choices = listOf("Downloads / Qefto", "Custom path")
        fun rows() = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)).fetchSemanticsNodes()
        assertEquals("two choices, each a radio row", 2, rows().size)
        val widths = rows().map { it.boundsInRoot.width }
        assertTrue("as wide as each other: $widths", widths.all { abs(it - widths[0]) < 1f })
        assertEquals("the one in use is ticked", listOf(true, false), rows().map { it.config.getOrNull(SemanticsProperties.Selected) })
        compose.onNodeWithText("Pick a folder").assertDoesNotExist()
        choices.forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("Current · Downloads / Qefto").assertDoesNotExist()
        shot("rc29-save-location-dark")
        compose.runOnUiThread {
            look.value = "linen"; current.value = Destination("tree", "content://x", "Movies")
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        }
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals("the folder picked before, ticked between the two", listOf(false, true, false), rows().map { it.config.getOrNull(SemanticsProperties.Selected) })
        compose.onNodeWithText("Movies").assertExists()
        shot("rc29-save-location-linen")
    }

    @Test fun settingsCardsButtonsAreAsWideAsTheCard() {
        // Each card's lone button was as wide as its words while the selects and the button pairs filled the card.
        for ((file, calls) in mapOf(
            "SettingsScreen.kt" to listOf("GlassButton(\"Change folder\"", "GlassButton(\"Diagnostics and cleanup\""),
            "HubScreen.kt" to listOf("GlassButton(trAs(\"Back to \${Preferences.HUB_PORT}\"", "GlassButton(said.value"), // 371: "Stop the hub", then "Stopping…"
            "FilesScreen.kt" to listOf("GlassButton(if (granted) \"Review in Android settings\"", "GlassButton(\"Forget what you watched\""),
            "CloudBackupPage.kt" to listOf("GlassButton(\"Allow all files access\""),
        )) {
            val src = File("src/main/java/dev/nostafobic/qefto/$file").inEnglish()
            calls.forEach { call ->
                val at = src.indexOf(call)
                assertTrue("$call in $file", at >= 0)
                // The button's own arguments, up to its closing parenthesis.
                var depth = 0; var end = src.indexOf('(', at)
                while (true) { when (src[end]) { '(' -> depth++; ')' -> { depth--; if (depth == 0) break } }; end++ }
                assertTrue("$call fills its card", "Modifier.fillMaxWidth()" in src.substring(at, end))
            }
        }
    }
}
