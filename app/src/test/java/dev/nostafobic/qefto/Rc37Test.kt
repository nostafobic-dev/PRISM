package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.ExoPlayer
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.IconStyle
import dev.nostafobic.qefto.design.LocalIconStyle
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.photos.PhotoAlbums
import dev.nostafobic.qefto.ui.shell.LargeTitle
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
 * rc37 (owner, 2026-12-15, with a recording and two screenshots): full screen → minimize glides into the box, the play
 * mark sits in the middle of Continue watching's button (and the box's, and round glass buttons), and the albums are a
 * page of Photos (Cloud) and Images (Files) behind an Albums button beside the title. Pictures: rc37-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc37Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val density get() = compose.activity.resources.displayMetrics.density

    @After fun noLanding() { MiniBox.landing = 0L }

    private fun frame(): Bitmap {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** How far right of [centre] the white mark inside [half] px of it sits, and its width (as Rc32Test measures). */
    private fun mark(picture: Bitmap, centre: androidx.compose.ui.geometry.Offset, half: Int): Pair<Float, Int> {
        var left = Int.MAX_VALUE; var right = -1
        for (y in centre.y.toInt() - half until centre.y.toInt() + half) for (x in centre.x.toInt() - half until centre.x.toInt() + half) {
            val c = picture.getPixel(x, y)
            if ((c shr 16 and 0xFF) > 160 && (c shr 8 and 0xFF) > 160 && (c and 0xFF) > 160) { left = minOf(left, x); right = maxOf(right, x) }
        }
        assertTrue("a mark is drawn", right > left)
        return (left + right + 1) / 2f - centre.x to (right - left + 1)
    }

    @Test fun thePlayMarkSitsInTheMiddleOfContinueWatchingTheBoxAndRoundButtons() {
        val exo = ExoPlayer.Builder(compose.activity).build()
        MiniBox.landing = 0L
        var style by mutableStateOf(IconStyle.Regular)
        val item = LibraryItem(Uri.parse("content://media/external/video/1"), "Love and Other Drugs.mkv", "video/x-matroska", 3L shl 30,
            1_700_000_000_000, "Video", 1920, 1080, 6_720_000)
        try {
            compose.setContent {
                QeftoTheme(dark = true) {
                    CompositionLocalProvider(LocalIconStyle provides style) {
                        Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            ContinueCard(item, Modifier.width(CONTINUE_WIDTH), load = { null }) {}
                            GlassIconButton(R.drawable.ic_play, "Play the song", {})
                            Box(Modifier.fillMaxWidth().height(220.dp)) {
                                FloatingVideo(exo, MiniState(title = "Love and Other Drugs", playing = false, video = true, aspect = 16f / 9), { 0.4f },
                                    Modifier.align(Alignment.BottomCenter))
                            }
                        }
                    }
                }
            }
            for (each in IconStyle.entries) {
                compose.runOnIdle { style = each }
                compose.mainClock.advanceTimeBy(1_200)
                val picture = frame()
                if (each == IconStyle.Regular) save(picture, "rc37-play-centred")
                // Continue watching: the button is in the middle of the picture (its click area); the ring is 26 dp out.
                val card = compose.onNodeWithContentDescription("Continue Love and Other Drugs").fetchSemanticsNode().boundsInRoot
                val (cardOffset, cardWidth) = mark(picture, card.center, (18 * density).toInt())
                assertEquals("$each: Continue watching's triangle is a twelfth of its width right of centre (offset $cardOffset px, width $cardWidth px)",
                    cardWidth / 12f, cardOffset, 1.6f)
                // The floating box's play button, and a round glass button (the songs' mini bar).
                for (label in listOf("Play", "Play the song")) {
                    val b = compose.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInRoot
                    val (offset, width) = mark(picture, b.center, (b.width / 2 - 6).toInt())
                    assertEquals("$each, $label: the triangle is a twelfth of its width right of centre (offset $offset px, width $width px)", width / 12f, offset, 1.6f)
                }
            }
        } finally { exo.release() }
    }

    @Test fun afterFullScreenTheBoxGlidesInFromTheUprightPlayersPlace() {
        // The glide's start: the video as the upright player shows it, in the window's middle.
        val upright = MiniBox.uprightRect(1080f, 2400f, 16f / 9)
        assertEquals(Rect(0f, 896.25f, 1080f, 1503.75f), upright)
        assertEquals("a tall video is as tall as the window, no more", Rect(140f, 0f, 940f, 1600f), MiniBox.uprightRect(1080f, 1600f, 0.5f))
        assertFalse("never left full screen", MiniBox.landingFresh(0L))
        assertFalse("an old landing doesn't glide", MiniBox.landingFresh(android.os.SystemClock.uptimeMillis() - 2_000))

        val exo = ExoPlayer.Builder(compose.activity).build()
        try {
            compose.mainClock.autoAdvance = false
            MiniBox.start = false
            MiniBox.landing = android.os.SystemClock.uptimeMillis()
            compose.setContent {
                QeftoTheme(look = QeftoLooks.of("pitlane")) {
                    Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                        QeftoPage { repeat(6) { Box(Modifier.fillMaxWidth().height(120.dp).background(QeftoColors.Well)) } }
                        FloatingVideo(exo, MiniState(title = "Love and Other Drugs", playing = true, video = true, aspect = 16f / 9), { 0.4f },
                            Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = MiniBox.Lift))
                    }
                }
            }
            val screen = compose.activity.window.decorView.let { Rect(0f, 0f, it.width.toFloat(), it.height.toFloat()) }
            fun box() = compose.onNodeWithContentDescription("Open the player: Love and Other Drugs").fetchSemanticsNode().boundsInRoot
            compose.mainClock.advanceTimeByFrame()
            compose.mainClock.advanceTimeByFrame()
            val start = box()
            save(frame(), "rc37-glide-start")
            assertTrue("it starts about as wide as the screen (${start.width} of ${screen.width} px)", start.width > screen.width * 0.9f)
            assertEquals("…in the screen's middle", screen.center.y, start.center.y, screen.height * 0.06f)
            compose.mainClock.advanceTimeBy(130)
            val middle = box()
            save(frame(), "rc37-glide-middle")
            assertTrue("on its way down and in", middle.width < start.width && middle.center.y > start.center.y && middle.center.x > start.center.x)
            compose.mainClock.advanceTimeBy(1_500)
            val end = box()
            save(frame(), "rc37-glide-end")
            val size = MiniBox.size(((screen.width - 32 * density) / density).dp, 16f / 9)
            assertEquals("it lands at the box's own size", size.width.value * density, end.width, 2f)
            assertEquals("…in the bottom corner", screen.width - 16 * density, end.right, 2f)
            assertEquals("the landing is used once", 0L, MiniBox.landing)
        } finally { exo.release() }
    }

    @Test fun albumsSitBesidePhotosTitleAndOnAPageOfTheirOwn() {
        var opened = 0
        var scale by mutableStateOf(1f)
        var chip by mutableStateOf(false)
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                QeftoTheme(look = QeftoLooks.of("pitlane")) {
                    Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                        QeftoPage {
                            LargeTitle("Photos", "355 items · 361 MB", onBack = {}, trailing = {
                                AlbumsTitleButton("Photos", { opened++ }, if (chip) ({ Box(Modifier.width(dev.nostafobic.qefto.design.MinTouch).height(32.dp)) }) else null)
                            })
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        save(frame(), "rc37-photos-title")
        // A pill with the word, on the title's line, at its end.
        val pill = compose.onAllNodes(hasClickAction() and hasText("Albums")).fetchSemanticsNodes().single().boundsInRoot
        // 2.1.0 part 3 (N4): Pitlane's title is "Photos", no longer in capitals.
        val title = compose.onAllNodesWithText("Photos").fetchSemanticsNodes().single().boundsInRoot
        assertEquals("the pill is 48 dp to touch", 48f, pill.height / density, 0.6f)
        assertEquals("…centred on the title's line", title.center.y, pill.center.y, 6 * density)
        assertTrue("…after the title", pill.left > title.left)
        compose.onNodeWithText("Albums").performClick()
        assertEquals(1, opened)
        // Large text and the account chip: the icon alone, so the title isn't squeezed. 2.1.0 part 3 (N4): "Photos" in
        // sentence case is narrower than "PHOTOS" was, so at 160 % the word still fits; at 200 % it doesn't.
        compose.runOnIdle { scale = 2f; chip = true }
        compose.mainClock.advanceTimeBy(1_000)
        save(frame(), "rc37-photos-title-large")
        assertTrue("no word when it can't fit", compose.onAllNodesWithText("Albums").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithContentDescription("Albums").assertExistsAndClick()
        assertEquals(2, opened)
        val big = compose.onAllNodesWithText("Photos").fetchSemanticsNodes().single().boundsInRoot
        assertTrue("the title keeps one line (${big.height} px, ${title.height} px at 100 %)", big.height < title.height * 2f * 1.5f)

        // The Cloud keeps the Albums page when the account on screen changes, as it does the kinds.
        assertEquals(ALBUMS, samePlace(ALBUMS, null, null, "home"))
    }

    @Test fun theAlbumsPage() {
        var work by mutableStateOf<PhotoAlbums.Work>(PhotoAlbums.Work.Off)
        var back = 0
        val opened = mutableListOf<String>()
        fun cover(color: Int) = Bitmap.createBitmap(160, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        val cards = listOf(AlbumCard("selfies", "Selfies & portraits", 9, "s") { cover(android.graphics.Color.rgb(170, 120, 100)) },
            AlbumCard("nature", "Nature & travel", 214, "n") { cover(android.graphics.Color.rgb(60, 140, 90)) },
            AlbumCard("screenshots", "Screenshots", 388, "c", null))
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("pitlane")) {
                Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                    AlbumsPage(work, if (work is PhotoAlbums.Work.Ready) cards else emptyList(), "in your cloud", {}, {}, { opened += ALBUMS_EDIT },
                        { opened += it }, { back++ })
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        save(frame(), "rc37-albums-off")
        compose.onNodeWithText("Sort photos").assertExists()
        assertTrue("nothing to edit before sorting", compose.onAllNodes(hasContentDescription("Edit albums")).fetchSemanticsNodes().isEmpty())
        compose.runOnIdle { work = PhotoAlbums.Work.Ready(0) }
        compose.mainClock.advanceTimeBy(1_500)
        save(frame(), "rc37-albums-ready")
        compose.onNodeWithText("3 albums").assertExists()
        val edit = compose.onAllNodes(hasClickAction() and hasContentDescription("Edit albums")).fetchSemanticsNodes().single().boundsInRoot
        assertEquals("Edit albums keeps 48 dp to touch", 48f, edit.height / density, 0.6f)
        val tile = compose.onAllNodes(hasClickAction() and hasText("Selfies & portraits", substring = true)).fetchSemanticsNodes().single().boundsInRoot
        assertTrue("album cards stay low (${tile.height / density} dp)", tile.height / density < 180f)
        compose.onNodeWithText("Nature & travel").performClick()
        compose.onNodeWithContentDescription("Edit albums").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf(ALBUM_PLACE + "nature", ALBUMS_EDIT), opened)
        assertEquals(1, back)
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertExistsAndClick() { assertExists(); performClick() }
}
