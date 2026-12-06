package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.cloud.CloudIndex
import dev.nostafobic.prism.cloud.CloudOp
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.GlassTab
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.photos.PhotoAlbums
import dev.nostafobic.prism.ui.shell.Destination
import dev.nostafobic.prism.ui.shell.PrismScaffold
import dev.nostafobic.prism.ui.shell.Side
import dev.nostafobic.prism.ui.shell.TitleCollapse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta79, the owner's list after beta78: four kinds of button, the Cloud and Safe cards in each theme's own colours,
 * subtitles that rise only to just above the seek bar, exact Duplicates in the cloud, Look again without a flicker,
 * and Edit albums with Sort again and folders. Pictures: app/build/screenshots/beta79-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta79Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before fun fresh() {
        PhotoAlbums.reset()
        PhotoAlbums.eyes = { FakeEyes() }
        compose.activity.getSharedPreferences(PhotoAlbums.PREFS, 0).edit().clear().commit()
    }

    @After fun done() {
        PhotoAlbums.reset()
        dev.nostafobic.prism.files.PhoneFiles.accessCheck = { android.os.Environment.isExternalStorageManager() }
    }

    private fun shot(name: String) {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun everyButtonHasAnEdgeAndItsKindSaysWhatItDoes() {
        // Two themes side by side; then two more. Polar and Kiln had the near-white hero card.
        var looks by mutableStateOf(listOf("light", "polar"))
        compose.setContent {
            Row(Modifier.fillMaxSize()) {
                looks.forEach { key ->
                    PrismTheme(look = PrismLooks.of(key)) {
                        Column(Modifier.weight(1f).fillMaxHeight().background(PrismColors.Background).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            PrismText(PrismLooks.of(key).name, style = Prism.type.headline)
                            GlassButton("Connect", {}, Modifier.fillMaxWidth(), icon = R.drawable.ic_link, kind = ButtonKind.Primary)
                            GlassButton("Connect", {}, Modifier.fillMaxWidth(), icon = R.drawable.ic_link, kind = ButtonKind.Primary, enabled = false)
                            GlassButton("Browser setup", {}, Modifier.fillMaxWidth(), icon = R.drawable.ic_link, kind = ButtonKind.Secondary)
                            GlassButton("Stop", {}, Modifier.fillMaxWidth(), icon = R.drawable.ic_stop, kind = ButtonKind.Danger)
                            GlassButton("Stop", {}, Modifier.fillMaxWidth(), icon = R.drawable.ic_stop, kind = ButtonKind.Danger, enabled = false)
                            GlassButton("Back to 7743", {}, Modifier.fillMaxWidth(), icon = R.drawable.ic_reset, kind = ButtonKind.Quiet)
                            GlassButton("Cancel", {}, Modifier.fillMaxWidth(), icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
                        }
                    }
                }
            }
        }
        shot("beta79-buttons-light-polar")
        looks = listOf("dark", "kiln")
        shot("beta79-buttons-dark-kiln")
        // Both Connects are there; the one waiting for its fields is greyed and can't be pressed.
        val connects = compose.onAllNodesWithText("Connect").fetchSemanticsNodes()
        assertEquals(4, connects.size)
        assertEquals(2, connects.count { SemanticsProperties.Disabled in it.config })
    }

    @Test fun theCloudAndSafeCardsTakeEachThemesColours() {
        var key by mutableStateOf("light")
        compose.setContent {
            PrismTheme(look = PrismLooks.of(key)) {
                Box(Modifier.fillMaxSize().background(PrismColors.Background)) {
                    CloudHomeContent("ISeeBlueZz", 216, 16, "1.5 GB", mapOf("photos" to (190 to 211_000_000L)), emptyList(),
                        {}, {}, {}, {}, {})
                }
            }
        }
        for (look in listOf("light", "dark", "polar", "afterhours", "kiln")) {
            key = look
            shot("beta79-cloud-home-$look")
            assertTrue(shows("216"))
        }
    }

    @Config(qualifiers = "w891dp-h411dp-xxhdpi")
    @Test fun subtitlesRiseOnlyToJustAboveTheSeekBar() {
        val queue = listOf("a.mp4", "b.mp4", "c.mp4").mapIndexed { i, n -> QueueEntry(Uri.parse("content://media/$i"), n) }
        val actions = object : PlayerActions {
            override fun playPause() {}
            override fun seekTo(ms: Long) {}
            override fun skip(ms: Long) {}
            override fun next() {}
            override fun previous() {}
            override fun jump(index: Int) {}
            override fun cycleRepeat() {}
            override fun toggleShuffle() {}
            override fun setSpeed(speed: Float) {}
            override fun setSleep(minutes: Int) {}
            override fun pip() {}
            override fun close() {}
            override fun fullscreen(on: Boolean) {}
        }
        val clock = PlayerClock().apply { position = 83_000; duration = 214_000 }
        var playing by mutableStateOf(false)
        compose.setContent {
            PrismTheme(dark = true) {
                PlayerUi(PlayerView("Lecture 04", playing = playing, video = true, index = 1, queue = queue, cue = "Oh, my cutie, don't play with my heart."),
                    clock, actions, null, null, true, { null }) { modifier ->
                    Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF1B3B6F), Color(0xFF6A2C70), Color(0xFFE07A5F)))))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        compose.waitForIdle()
        val cue = compose.onNodeWithText("Oh, my cutie, don't play with my heart.").fetchSemanticsNode().boundsInRoot
        val seek = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).fetchSemanticsNodes().maxBy { it.boundsInRoot.top }.boundsInRoot
        val density = compose.activity.resources.displayMetrics.density
        // Clear of the seek bar, and close above it: no more than about 40 dp (beta78 lifted it 76 dp, to mid-screen).
        assertTrue("cue ${cue.bottom} seek ${seek.top}", cue.bottom <= seek.top)
        assertTrue("cue ${cue.bottom} seek ${seek.top}", seek.top - cue.bottom <= 40 * density)
        // Previous sits before Next (an icon, named for TalkBack).
        assertEquals(1, compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Previous"))).fetchSemanticsNodes().size)
        shot("beta79-player-cues-controls")
        // Playing, the controls go after about 3 s and the subtitles go back down to where they were.
        playing = true
        compose.mainClock.advanceTimeBy(4_500)
        compose.waitForIdle()
        val rest = compose.onNodeWithText("Oh, my cutie, don't play with my heart.").fetchSemanticsNode().boundsInRoot
        assertTrue("rest ${rest.bottom} raised ${cue.bottom}", rest.bottom > cue.bottom + 8 * density)
        shot("beta79-player-cues-plain")
    }

    @Test fun theCloudsDuplicatesAreFilesWithTheSameChecksum() {
        val index = CloudIndex()
        index.apply(CloudOp.MakeFolder("f", CloudIndex.ROOT, "Holiday", true), 1)
        fun file(id: String, parent: String, name: String, size: Long, sha: String, n: Long) =
            index.apply(CloudOp.AddFile(id, parent, name, size, "image/jpeg", 0, sha, true, null, listOf(n), at = n), n)
        file("a", CloudIndex.ROOT, "beach.jpg", 5000, "s1", 2)
        file("b", "f", "beach (1).jpg", 5000, "s1", 3)
        file("c", "f", "beach copy.jpg", 5000, "s1", 4)
        file("d", CloudIndex.ROOT, "song.mp3", 9000, "s2", 5)
        file("e", "f", "song.mp3", 9000, "s2", 6)
        file("x", CloudIndex.ROOT, "other.jpg", 5000, "s3", 7)
        file("z", CloudIndex.ROOT, "empty.txt", 0, "", 8)
        val groups = cloudDuplicates(index.all())
        // Biggest waste first; each group two or more of the same content; files without a checksum are left out.
        assertEquals(listOf(setOf("a", "b", "c"), setOf("d", "e")), groups.map { g -> g.map { it.id }.toSet() })
    }

    @Test fun lookAgainKeepsTheResultAndSaysWhatItFound() {
        dev.nostafobic.prism.files.PhoneFiles.accessCheck = { true }
        val toast = ToastState()
        compose.setContent {
            PrismTheme(spectrum = true, glass = GlassStyle()) {
                PrismScaffold(Side.Files, Destination.FilesClean, listOf(GlassTab("clean", "Clean", R.drawable.ic_clean)), {}, toast, TitleCollapse(), {}, {}) { _ ->
                    FilesScreen(GrabStore.get(compose.activity), Preferences(), Destination.FilesClean) {}
                }
            }
        }
        compose.onNodeWithText("Duplicates").performClick()
        compose.waitUntil(5_000) { shows("Find duplicates") }
        compose.onNodeWithText("Find duplicates").performClick()
        compose.waitUntil(10_000) { toast.current?.text == "No duplicates found" }
        compose.waitUntil(5_000) { shows("Every file on this phone is one of a kind.") }
        // Look again: the result stays on screen while it looks (it used to vanish and come back), and the toast says so.
        toast.dismiss()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Look again").performClick()
        compose.mainClock.advanceTimeBy(16)
        assertTrue("the result stays", shows("Every file on this phone is one of a kind."))
        compose.mainClock.autoAdvance = true
        compose.waitUntil(10_000) { toast.current?.text == "No duplicates found" }
        shot("beta79-duplicates-again")
    }

    @Test fun editAlbumsOffersSortAgainAndFoldersForYourOwnAlbums() {
        val root = android.os.Environment.getExternalStorageDirectory()
        listOf("DCIM/Camera", "DCIM/Trip", "Pictures/WhatsApp").forEach { File(root, it).mkdirs() }
        val trip = PhotoAlbums.add(compose.activity, "Trip")
        PhotoAlbums.edit(compose.activity) { it.toggleFolder(trip, "phone:" + File(root, "DCIM/Trip").path) }
        var again = 0
        var foldersFor: String? = null
        compose.setContent {
            PrismTheme(spectrum = true, glass = GlassStyle()) {
                PrismScaffold(Side.Files, Destination.Files, listOf(GlassTab("files", "Browse", R.drawable.ic_folder)), {}, ToastState(), TitleCollapse(), {}, {}) { _ ->
                    AlbumsEditPage(mapOf("documents" to 3, trip to 12), {}, side = "phone", onFolders = { foldersFor = it }, onSortAgain = { again++ })
                }
            }
        }
        compose.waitUntil(5_000) { shows("Documents & cards") }
        assertTrue("its folder shows", shows("from Trip"))
        shot("beta79-edit-albums")
        // Under the tab bar until scrolled; the bar takes taps, so press it as TalkBack would.
        compose.onNodeWithText("Sort again").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(1, again)
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Folders for Trip"))).performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(trip, foldersFor)
    }
}
