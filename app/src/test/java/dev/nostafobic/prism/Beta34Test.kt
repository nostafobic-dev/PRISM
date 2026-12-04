package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import dev.nostafobic.prism.cloud.CloudNode
import dev.nostafobic.prism.cloud.CloudSpace
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.prismField
import dev.nostafobic.prism.files.FileSort
import dev.nostafobic.prism.files.PhoneFile
import dev.nostafobic.prism.ui.shell.LargeTitle
import dev.nostafobic.prism.ui.shell.PrismLazyPage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** beta34: the Cloud Explorer is the Files side's explorer, exploring the cloud. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta34Test {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val day = 86_400_000L
    private val now = 1_796_000_000_000L
    private fun folder(id: String, name: String, at: Long, encrypted: Boolean = true) =
        CloudNode(id, "", name, folder = true, encrypted = encrypted, modified = at)
    private fun file(id: String, name: String, size: Long, at: Long, encrypted: Boolean = true) =
        CloudNode(id, "", name, folder = false, encrypted = encrypted, size = size, modified = at, mime = "")

    private val nodes = listOf(
        folder("f1", "Folder backups", now - day),
        folder("f2", "Music", now - 3 * day),
        folder("f3", "Shared with friends", now - 2 * day, encrypted = false),
        file("a", "Holiday.mp4", 412L shl 20, now - 5 * day),
        file("b", "Notes.pdf", 2L shl 20, now - 1 * day),
        file("c", "zebra.mp3", 7L shl 20, now - 9 * day),
    )
    private val counts = mapOf("f1" to 37, "f2" to 6, "f3" to 1)

    @Test fun cloudSortsLikeTheFilesSide() {
        // Folders first, then the chosen order; a folder's size is how many things are in it.
        assertEquals(listOf("f1", "f3", "f2", "b", "a", "c"), sortCloud(nodes, FileSort("date", true), counts).map { it.id })
        assertEquals(listOf("f1", "f2", "f3", "a", "b", "c"), sortCloud(nodes, FileSort("name"), counts).map { it.id })
        assertEquals(listOf("f1", "f2", "f3", "a", "c", "b"), sortCloud(nodes, FileSort("size", true), counts).map { it.id })
        // Type: videos, then audio, then documents (the Files side's kinds).
        assertEquals(listOf("a", "c", "b"), sortCloud(nodes, FileSort("type"), counts).filter { !it.folder }.map { it.id })
    }

    @Test fun cloudExplorer() = explorer("cloud-explorer", dark = true)
    @Test fun cloudExplorerLight() = explorer("cloud-explorer-light", dark = false)

    private fun explorer(name: String, dark: Boolean) {
        compose.setContent {
            PrismTheme(dark = dark) {
                Box(Modifier.fillMaxSize().prismField(true)) {
                    PrismLazyPage {
                        item { LargeTitle("Cloud Explorer", "6 items · 421 MB", onBack = {}) }
                        item {
                            SortBar(FileSort("date", true), {}, false, {}, {},
                                listOf(ExplorerTool(R.drawable.ic_cloud_upload, "Upload here") {}))
                        }
                        items(sortCloud(nodes, FileSort("date", true), counts), key = { it.id }) { node ->
                            CloudEntryRow(node, counts[node.id] ?: 0, CloudSpace.Cloud, selecting = false, selected = false, onClick = {}, onLongClick = {})
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithText("Folder backups").assertExists()
        compose.onNodeWithText("37 items", substring = true).assertExists()
        capture(name)
    }

    /** The same page on the Files side, to put next to it. */
    @Test fun filesExplorerForComparison() {
        compose.setContent {
            PrismTheme(dark = true) {
                Box(Modifier.fillMaxSize().prismField(true)) {
                    PrismLazyPage {
                        item { LargeTitle("Internal storage", "6 items · 421 MB", onBack = {}) }
                        item { SortBar(FileSort("date", true), {}, false, {}, {}) }
                        items(listOf(
                            PhoneFile("/x/Download", "Download", 37, now - day, true),
                            PhoneFile("/x/Music", "Music", 6, now - 3 * day, true),
                            PhoneFile("/x/Notes.pdf", "Notes.pdf", 2L shl 20, now - day, false),
                        ), key = { it.path }) { f -> FileRow(f, false, false, false, onClick = {}, backedUp = false, onLongClick = {}) }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        capture("files-explorer-compare")
    }

    @Test fun cloudSelecting() {
        compose.setContent {
            PrismTheme(dark = true) {
                Box(Modifier.fillMaxSize().background(PrismColors.Background)) {
                    PrismLazyPage {
                        items(sortCloud(nodes, FileSort("name"), counts), key = { it.id }) { node ->
                            CloudEntryRow(node, counts[node.id] ?: 0, CloudSpace.Cloud, selecting = true, selected = node.id in setOf("f2", "b"), onClick = {}, onLongClick = {})
                        }
                    }
                    androidx.compose.foundation.layout.Column(Modifier.align(androidx.compose.ui.Alignment.BottomCenter)) {
                        SelectionBar(true, listOf(
                            SelectionKey(R.drawable.ic_download, "Save") {}, SelectionKey(R.drawable.ic_move, "Move") {},
                            SelectionKey(R.drawable.ic_share, "Share") {}, SelectionKey(R.drawable.ic_trash, "Delete", danger = true) {},
                            SelectionKey(R.drawable.ic_more, "More") {},
                        ))
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        compose.onNodeWithText("Share").assertExists()
        capture("cloud-explorer-selecting")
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
