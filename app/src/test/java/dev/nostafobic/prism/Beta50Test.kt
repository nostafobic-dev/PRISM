package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import dev.nostafobic.prism.cloud.CloudNode
import dev.nostafobic.prism.cloud.missingCopy
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.ui.shell.PrismLazyPage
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
 * beta50 (owner): the Library's two-to-a-row video cards in Files and Cloud too ([VideoTile], [videoRows]); the
 * cloud's Photos and Videos apart, Backups gone; a song can be streamed right after its upload; files sent without a
 * useful type are sorted by name. Pictures: app/build/screenshots/beta50-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta50Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun anUploadsDeletedCopyIsForgotten() {
        val gone: (String) -> Boolean = { false }
        val there: (String) -> Boolean = { true }
        // Right after an upload: TDLib lists PRISM's temporary file, deleted once sent, as the whole file.
        assertTrue(missingCopy("/data/cache/upload-1.part", complete = true, prefix = 0, exists = gone))
        assertTrue(missingCopy("/data/files/documents/a.bin", complete = false, prefix = 1 shl 20, exists = gone))
        // A real copy, or none at all, is left alone.
        assertFalse(missingCopy("/data/files/documents/a.bin", complete = true, prefix = 0, exists = there))
        assertFalse(missingCopy("", complete = false, prefix = 0, exists = gone))
        assertFalse(missingCopy(null, complete = true, prefix = 0, exists = gone))
        assertFalse(missingCopy("/data/files/documents/a.bin", complete = false, prefix = 0, exists = gone))
    }

    @Test fun filesWithoutAUsefulTypeAreSortedByName() {
        fun kind(name: String, mime: String) = CloudNode("id", "", name, folder = false, encrypted = true, mime = mime).kind
        assertEquals(CloudNode.Kind.Audio, kind("SEM CONTROLE (Slowed).m4a", "application/octet-stream"))
        assertEquals(CloudNode.Kind.Audio, kind("song.opus", "application/ogg"))
        assertEquals(CloudNode.Kind.Audio, kind("song.FLAC", ""))
        assertEquals(CloudNode.Kind.Video, kind("clip.mkv", "application/octet-stream"))
        assertEquals(CloudNode.Kind.Image, kind("photo.heic", ""))
        assertEquals(CloudNode.Kind.File, kind("notes.bin", "application/octet-stream"))
        // A type that says something still decides.
        assertEquals(CloudNode.Kind.Audio, kind("song.m4a", "audio/mp4"))
        assertEquals(CloudNode.Kind.File, kind("song.mp3", "application/pdf"))
    }

    private data class Clip(val name: String, val w: Int, val h: Int, val ms: Long)
    private val clips = listOf(Clip("Dark S01E01", 1920, 1080, 3_091_000), Clip("Interstellar", 3840, 1600, 10_140_000),
        Clip("Clip from the phone", 1080, 1920, 38_000))

    private fun tiles(selected: Set<String>?, picked: (Clip) -> Unit = {}, held: (Clip) -> Unit = {}) = compose.setContent {
        PrismTheme(dark = true) { Box(Modifier.fillMaxSize().background(PrismColors.Background)) {
            PrismLazyPage {
                videoRows(clips, { it.name }) { clip, modifier, _ ->
                    VideoTile(clip.name, "700 MB · 2 days ago", null, modifier, resolution = resolutionLabel(clip.w, clip.h), corner = mediaClock(clip.ms),
                        selected = selected?.let { clip.name in it }, longLabel = "Select", onClick = { picked(clip) }, onHold = { held(clip) })
                }
            }
        } }
    }

    @Test fun videosTwoToARowAnywhere() {
        val picked = ArrayList<String>()
        tiles(null, picked = { picked += it.name })
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithText("Interstellar").assertExists()
        compose.onAllNodesWithText("4K").assertCountEquals(1)
        compose.onAllNodesWithText("1080p").assertCountEquals(2)
        compose.onNode(clickLabel("Play Dark S01E01")).performClick()
        assertEquals(listOf("Dark S01E01"), picked)
        shoot("beta50-video-cards")
    }

    @Test fun videoCardsShowTheSelection() {
        val held = ArrayList<String>()
        tiles(setOf("Interstellar"), held = { held += it.name })
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNode(clickLabel("Play Clip from the phone")).performTouchInput { longClick() }
        assertEquals(listOf("Clip from the phone"), held)
        shoot("beta50-video-cards-selecting")
    }

    private fun clickLabel(label: String) = SemanticsMatcher("click label $label") { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }

    private fun shoot(name: String) {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
