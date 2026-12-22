package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.qeftoField
import dev.nostafobic.qefto.files.PhoneFile
import dev.nostafobic.qefto.files.PhoneFiles
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Hold to select (beta22): the selection bars and rows, and moving, copying and zipping files. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class FileSelectionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun selectionLooksRight() {
        compose.setContent {
            QeftoTheme(dark = false) {
                Box(Modifier.fillMaxSize().qeftoField(true)) {
                    Column(Modifier.padding(QeftoSpace.l), verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                        Box(Modifier.fillMaxWidth().height(56.dp)) { SelectionTop(2, 5_400_000, all = false, close = {}, toggleAll = {}) }
                        FileRow(PhoneFile("/x/Grab", "Grab", 12, 0, folder = true), false, true, false, {})
                        FileRow(PhoneFile("/x/report.pdf", "report.pdf", 293_000, 0, folder = false), false, true, true, {})
                        FileRow(PhoneFile("/x/song.mp3", "song.mp3", 4_200_000, 0, folder = false), true, true, true, {})
                        SelectionActions(true, "To cloud", {}, {}, {}, {}, {})
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "files-selection.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The Google Photos-style grid (beta25): day headers, rounded tiles, ticks while selecting. */
    @Test fun photoGrid() {
        val day = 86_400_000L
        val now = System.currentTimeMillis()
        val colors = listOf(0xFF7C9CBF, 0xFFBF8F7C, 0xFF8FBF7C, 0xFFB57CBF, 0xFFBFB47C, 0xFF7CBFB8).map { it.toInt() }
        val tiles = (0 until 11).map { i ->
            GridTile("t$i", now - (if (i < 4) 0 else if (i < 8) day else 9 * day) - i * 60_000L, video = i % 4 == 1, label = "Photo $i",
                badge = if (i % 4 == 1) "0:42" else "") {
                android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(colors[i % colors.size]) }
            }
        }
        compose.setContent {
            QeftoTheme(dark = false) {
                Box(Modifier.fillMaxSize().qeftoField(true)) {
                    val selected = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateListOf("t1", "t2", "t5") }
                    val state = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
                    val scope = androidx.compose.runtime.rememberCoroutineScope()
                    val touch = androidx.compose.runtime.remember { MediaGridTouch(state, scope) }
                    androidx.compose.runtime.CompositionLocalProvider(dev.nostafobic.qefto.ui.shell.LocalPagePadding provides androidx.compose.foundation.layout.PaddingValues(QeftoSpace.l)) {
                        dev.nostafobic.qefto.ui.shell.QeftoLazyGridPage(state = state) {
                            mediaTiles(MediaGroups.of(tiles, grouped = true), selecting = true, selected = selected, touch = touch, tap = {}, hold = {})
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "files-grid.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** beta26: a tap picks the tile under the finger, even with the page's top padding (beta25 picked the one below). */
    @Test fun tapPicksTheTileUnderTheFinger() {
        val tiles = (0 until 9).map { i -> GridTile("t$i", System.currentTimeMillis() - i * 60_000L, video = false, label = "Photo $i") { null } }
        val selected = androidx.compose.runtime.mutableStateListOf<String>()
        compose.setContent {
            QeftoTheme(dark = false) {
                val state = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                val touch = androidx.compose.runtime.remember { MediaGridTouch(state, scope) }
                val view = androidx.compose.ui.platform.LocalView.current
                androidx.compose.runtime.CompositionLocalProvider(dev.nostafobic.qefto.ui.shell.LocalPagePadding provides
                    androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 140.dp, bottom = 120.dp)) {
                    dev.nostafobic.qefto.ui.shell.QeftoLazyGridPage(
                        Modifier.mediaGridTouch(touch, selected, { true }, {}, open = { _, _ -> }, edge = 10f, view = view), state = state) {
                        mediaTiles(MediaGroups.of(tiles, grouped = false), selecting = true, selected = selected, touch = touch, tap = {}, hold = {})
                    }
                }
            }
        }
        compose.waitForIdle()
        for (name in listOf("Photo 0", "Photo 4", "Photo 8")) {
            compose.onNodeWithContentDescription(name, substring = true).performTouchInput { click(center) }
            compose.mainClock.advanceTimeBy(600)
        }
        assertEquals(listOf("t0", "t4", "t8"), selected.toList())
    }

    @Test fun takenNamesGetANumber() {
        val dir = temp.newFolder("a")
        File(dir, "photo.jpg").writeText("1")
        assertEquals("photo (2).jpg", PhoneFiles.freeName(dir, "photo.jpg").name)
        File(dir, "photo (2).jpg").writeText("2")
        assertEquals("photo (3).jpg", PhoneFiles.freeName(dir, "photo.jpg").name)
        assertEquals("notes", PhoneFiles.freeName(dir, "notes").name)
    }

    @Test fun copyAndMoveFilesAndFolders() = runBlocking {
        val from = temp.newFolder("from")
        val to = temp.newFolder("to")
        val tree = File(from, "album").apply { mkdirs() }
        File(tree, "one.txt").writeText("one")
        File(tree, "inner").mkdirs(); File(tree, "inner/two.txt").writeText("two")
        val copy = PhoneFiles.copyInto(context, tree, to)
        assertNotNull(copy)
        assertEquals("two", File(copy, "inner/two.txt").readText())
        assertTrue(File(tree, "one.txt").exists())
        // A second copy gets a free name.
        assertEquals("album (2)", PhoneFiles.copyInto(context, tree, to)!!.name)
        // A folder can't go inside itself.
        assertNull(PhoneFiles.copyInto(context, tree, File(tree, "inner")))
        val single = File(from, "loose.txt").apply { writeText("loose") }
        val moved = PhoneFiles.moveInto(context, single, to)
        assertEquals("loose", moved!!.readText())
        assertTrue(!single.exists())
    }

    @Test fun zipHoldsEverything() = runBlocking {
        val dir = temp.newFolder("z")
        val a = File(dir, "a.txt").apply { writeText("alpha") }
        val sub = File(dir, "sub").apply { mkdirs() }
        File(sub, "b.txt").writeText("beta")
        val zip = PhoneFiles.zip(context, listOf(a, sub), dir, "Archive")!!
        assertEquals("Archive.zip", zip.name)
        val names = java.util.zip.ZipFile(zip).use { z -> z.entries().toList().map { it.name } }
        assertTrue(names.containsAll(listOf("a.txt", "sub/", "sub/b.txt")))
        assertEquals(9L, PhoneFiles.sizeOf(listOf(a, sub)))
    }
}
