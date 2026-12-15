package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import dev.nostafobic.prism.cloud.CloudNode
import dev.nostafobic.prism.cloud.CloudSpace
import dev.nostafobic.prism.cloud.CloudStreams
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.GlassTab
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.ui.shell.PrismScaffold
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta72 (owner's plan, step 3): the Cloud's Upload opens the Files browser as a picker; Safe names stay out of the
 * media notification. The log tidy (N-163) is tested in CloudTest. Pictures: app/build/screenshots/beta72-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta72Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** Folders are listed off the main thread: waits until [text] shows. */
    private fun waitFor(text: String) = compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun shot(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun theUploadPickerPicksFilesOpensFoldersAndHandsBothOver() {
        val root = Environment.getExternalStorageDirectory()
        File(root, "Download").mkdirs()
        File(root, "Download/report.pdf").writeText("pdf")
        File(root, "Download/song.mp3").writeText("mp3")
        File(root, "Download/Holiday").mkdirs()
        File(root, "Download/Holiday/beach.jpg").writeText("jpg")
        var got: Pair<List<File>, List<File>>? = null
        var closed = 0
        compose.setContent {
            PrismTheme(spectrum = true, glass = GlassStyle()) {
                PrismScaffold(dev.nostafobic.prism.ui.shell.Side.Cloud, dev.nostafobic.prism.ui.shell.Destination.Cloud,
                    listOf(GlassTab("cloud", "Files", R.drawable.ic_cloud)), {}, ToastState(), dev.nostafobic.prism.ui.shell.TitleCollapse(), {}, {}) { _ ->
                    PhoneBrowser(Preferences(), "Upload", "To Docs. Tap files to pick them, or hold a folder to send all of it.",
                        upload = { files, folders -> got = files to folders }, uploadLabel = "Upload", onBack = { closed++ },
                        homeExtra = { dev.nostafobic.prism.design.GlassButton("From another app", {}, icon = R.drawable.ic_apps) })
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("From another app").assertExists()
        shot("beta72-upload-picker")
        // beta78: the tab bar catches touches across all of it now (drag to switch), so a row scrolled only just on screen
        // sits under it; its own click action is used.
        compose.onNodeWithText("Download").performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitFor("Holiday")
        // A folder still opens with a tap; a file is picked with one.
        compose.onNodeWithText("Holiday").performClick()
        waitFor("beach.jpg")
        compose.onNodeWithText("beach.jpg").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("1 selected").assertExists()
        shot("beta72-upload-picked")
        compose.onNodeWithText("Upload").performClick()
        compose.waitForIdle()
        assertEquals(listOf("beach.jpg"), got!!.first.map { it.name })
        assertTrue(got!!.second.isEmpty())
        // Only Upload: a picker doesn't offer Move, Copy or Delete.
        compose.onNodeWithText("Delete").assertDoesNotExist()
        assertEquals(0, closed)
    }

    @Test fun safeFilesShowAsFromTheSafeOutsidePrism() {
        val context = compose.activity
        val safe = SafeMedia.metadata(context)
        assertEquals("From the Safe", safe.title.toString())
        assertEquals("PRISM", safe.artist.toString())
        // Set, so the file's own tags and cover can't show through when the player merges them.
        assertEquals("", safe.albumTitle.toString())
        assertNotNull(safe.artworkData)
        val merged = MediaMetadata.Builder().setTitle("Secret song").setArtist("Someone").setAlbumTitle("Private").setArtworkData(byteArrayOf(1, 2, 3), null)
            .build().buildUpon().populate(safe).build()
        assertEquals("From the Safe", merged.title.toString())
        assertEquals("PRISM", merged.artist.toString())
        assertEquals("", merged.albumTitle.toString())
        assertFalse(merged.artworkData!!.contentEquals(byteArrayOf(1, 2, 3)))

        // PRISM's own screens still know the real name, until the queue changes.
        val id = "prism-cloud://safe/abc/file.mp3"
        SafeMedia.remember(id, "Secret song.mp3")
        val item = MediaItem.Builder().setMediaId(id).setMediaMetadata(safe).build()
        assertEquals("Secret song.mp3", SafeMedia.title(item))
        assertTrue(SafeMedia.isSafe(id))
        PlaybackService.markSecure(false)
        assertFalse(SafeMedia.isSafe(id))
        assertEquals("From the Safe", SafeMedia.title(item))
    }

    @Test fun aSafeFilesAddressCarriesOnlyItsExtension() {
        val node = CloudNode("abc", "", "Passport scan.mp4", folder = false, encrypted = true)
        val safe = CloudStreams.uri(CloudSpace.Safe, node, dev.nostafobic.prism.cloud.CloudAccounts.FIRST)
        assertEquals("file.mp4", safe.lastPathSegment)
        assertFalse(safe.toString().contains("Passport"))
        assertEquals(CloudSpace.Safe to "abc", CloudStreams.parse(safe))
        // The main cloud keeps the name (its notification shows it anyway).
        assertEquals("Passport scan.mp4", CloudStreams.uri(CloudSpace.Cloud, node, dev.nostafobic.prism.cloud.CloudAccounts.FIRST).lastPathSegment)
        assertEquals("file", CloudStreams.safeName("README"))
        assertEquals("file", CloudStreams.safeName("odd.ext with spaces"))
        assertNull(CloudStreams.parse(android.net.Uri.parse("https://example.com/a.mp4")))
    }
}
