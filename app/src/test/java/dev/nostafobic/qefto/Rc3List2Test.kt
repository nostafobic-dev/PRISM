package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.semantics.SemanticsActions
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import dev.nostafobic.qefto.design.IconStyle
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.contrastRatio
import dev.nostafobic.qefto.files.PhoneFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
 * 2.1.0 rc3 bug list, part 2 (the owner's list of 2026-12-19, N-332/N-334): the player's page and controls. The page
 * keeps the title and Audio & subtitles, Details moved to ⋯ (item 8); the picture glows down into the page (item 8,
 * Q5); Previous and Next took the ±10 s buttons' place and the round buttons' tops aren't cut while they fade (item 12);
 * "Resumed at … · Start over" on the time's row (item 18); opened from the Library, the Library's videos then the
 * phone's (item 9); and the Phosphor weights nobody draws are gone. Pictures: app/build/screenshots/rc3list2-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc3List2Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val density get() = compose.activity.resources.displayMetrics.density

    private fun shot(): Bitmap {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private class Recorder(private val picture: Bitmap? = null) : PlayerActions {
        val events = ArrayList<String>()
        override fun playPause() { events += "playPause" }
        override fun seekTo(ms: Long) {}
        override fun skip(ms: Long) { events += "skip:$ms" }
        override fun next() { events += "next" }
        override fun previous() { events += "previous" }
        override fun jump(index: Int) {}
        override fun cycleRepeat() {}
        override fun toggleShuffle() {}
        override fun setSpeed(speed: Float) {}
        override fun setSleep(minutes: Int) {}
        override fun pip() {}
        override fun close() {}
        override fun fullscreen(on: Boolean) {}
        override fun startOver() { events += "startOver" }
        override fun frame(maxWidth: Int, done: (Bitmap?) -> Unit) = done(picture)
    }

    private val names = listOf("Dark S01E01.mkv", "Dark S01E02.mkv", "Dark S01E03.mkv", "Holiday in Lisbon.mp4", "Concert.mp4")
    private val queue = names.mapIndexed { i, n -> QueueEntry(Uri.parse("content://media/$i"), n) }
    private val all = queue.mapIndexed { i, e -> ShelfItem.Queued(e.uri, e.title, i) }
    private val video = PlayerView("Dark S01E02", playing = true, video = true, shaped = true, aspect = 16f / 9, wide = true, index = 1, queue = queue,
        details = VideoDetails(1920, 1080, 23.976f, "HEVC", "AAC", 2), hasNext = true, hasPrevious = true)

    /** A sky over a sea: warm above, cold blue below (the glow under the picture is the sea's). */
    private val scene: Bitmap = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        val paint = android.graphics.Paint()
        paint.color = 0xFFE0602A.toInt(); c.drawRect(0f, 0f, 640f, 180f, paint)
        paint.color = 0xFF2060E0.toInt(); c.drawRect(0f, 180f, 640f, 360f, paint)
    }

    // --- Phosphor: Light and Fill only ------------------------------------------------------------------------------

    @Test fun onlyTheLightAndFillWeightsAreLeft() {
        assertEquals(listOf(IconStyle.Qefto, IconStyle.Light, IconStyle.Fill), IconStyle.entries.toList())
        val res = File("src/main/res/drawable").takeIf { it.isDirectory } ?: File("app/src/main/res/drawable")
        val ph = res.list().orEmpty().filter { it.startsWith("ph_") }
        assertEquals("light and fill for each mapped icon", 2 * 107, ph.size)
        assertTrue(ph.all { it.startsWith("ph_light_") || it.startsWith("ph_fill_") })
        val tools = File("../tools/icons/phosphor.py").takeIf { it.isFile } ?: File("tools/icons/phosphor.py")
        assertTrue("the generator makes only those", tools.readText().contains("styles = [\"light\", \"fill\"]"))
    }

    // --- 8: the page ------------------------------------------------------------------------------------------------

    @Test fun thePageLeavesItsExtrasAndDetailsMovedToTheMenu() {
        val shelf = Shelf(ShelfSource.Phone, PlayerShelf.sections(ShelfSource.Phone, all, all[1]), all[1], all, "Download › QEFTO › Video")
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(video, PlayerClock().apply { position = 754_000; duration = 3_120_000 }, Recorder(), null, null, false, { null },
                        page = true, shelf = shelf) { m -> Box(m.background(Color(0xFF2C5364))) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        save(shot(), "rc3list2-page")
        // The rc5 list, item 7 (Q5, N-345): the title, its series place and the Audio & subtitles chip left too
        // (Rc5List2Test); here the page kept them.
        compose.onNodeWithText("2 of 3 · Dark").assertDoesNotExist()
        compose.onNodeWithText("Audio & subtitles").assertDoesNotExist()
        for (gone in listOf("Download › QEFTO › Video", "Details", "Loop", "Subtitles", "Pop out")) compose.onNodeWithText(gone).assertDoesNotExist()
        assertFalse("no time-left card", compose.onAllNodes(SemanticsMatcher("ends at") { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text.contains("ends at") } }).fetchSemanticsNodes().isNotEmpty())
        // ⋯: speed, sleep, order and now the details, with where the video lives.
        compose.onNodeWithContentDescription("Playback options").performClick()
        compose.mainClock.advanceTimeBy(800)
        for (there in listOf("Speed", "Sleep timer", "Order", "Details", "Where", "Download › QEFTO › Video", "1920 × 1080 · 23.98 fps · HEVC"))
            compose.onNodeWithText(there).assertExists()
        save(shot(), "rc3list2-menu-details")
    }

    // --- 8, Q5: the glow into the page --------------------------------------------------------------------------------

    @Test fun thePictureGlowsDownIntoThePage() {
        val picture = Bitmap.createScaledBitmap(scene, 64, 36, true)
        val shelf = Shelf(ShelfSource.Phone, PlayerShelf.sections(ShelfSource.Phone, all, all[1]), all[1], all)
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                Box(Modifier.fillMaxSize()) {
                    // Paused, so the controls stay (a paused player still reads one frame).
                    PlayerUi(video.copy(playing = false), PlayerClock().apply { position = 60_000; duration = 600_000 }, Recorder(picture), null, null, false, { null },
                        page = true, shelf = shelf) { m -> androidx.compose.foundation.Image(scene.asImageBitmap(), null, m,
                            contentScale = androidx.compose.ui.layout.ContentScale.FillBounds) }
                }
            }
        }
        compose.mainClock.autoAdvance = false
        // The frame is softened off the main thread; real time passes beside the test clock.
        repeat(30) { compose.mainClock.advanceTimeBy(100); Thread.sleep(20) }
        val bitmap = shot()
        save(bitmap, "rc3list2-page-glow")
        val full = compose.onNodeWithContentDescription("Full screen").fetchSemanticsNode().boundsInRoot
        val background = QeftoLooks.Dark.palette.background
        // Beside the page's cards (they start 16 dp in): just under the picture the page is blue from the sea; a
        // picture's height further down it's the page again.
        val x = (6 * density).toInt()
        val near = bitmap.getPixel(x, (full.bottom + 6 * density).toInt())
        val far = bitmap.getPixel(x, (full.bottom + 240 * density).toInt())
        assertTrue("blue under the picture: ${Integer.toHexString(near)}",
            android.graphics.Color.blue(near) > (background.blue * 255).toInt() + 25 && android.graphics.Color.blue(near) > android.graphics.Color.red(near) + 20)
        assertTrue("the page's own colour further down: ${Integer.toHexString(far)}",
            abs(android.graphics.Color.blue(far) - (background.blue * 255).toInt()) <= 3 && abs(android.graphics.Color.red(far) - (background.red * 255).toInt()) <= 3)
    }

    @Test fun theGlowNeverTakesTheWordsBelowTheirContrast() {
        val white = FrameTone(Color.White, Color.White)
        val black = FrameTone(Color.Black, Color.Black)
        assertEquals("no frame, no glow", 0f, pageGlowAlpha(PAGE_GLOW_NIGHT, Color.Black, emptyList(), null))
        assertTrue("softer by day", PAGE_GLOW_DAY < PAGE_GLOW_NIGHT)
        for (look in QeftoLooks.all) {
            val p = look.palette
            val base = if (p.dark) PAGE_GLOW_NIGHT else PAGE_GLOW_DAY
            for (tone in listOf(white, black, white + black, FrameTone(Color(0xFF2060E0), Color(0xFFE0602A)))) {
                val texts = listOf(p.ink to pageGlowShare(16f, 200f), p.muted to pageGlowShare(64f, 200f))
                val alpha = pageGlowAlpha(base, p.background, texts, tone)
                assertTrue("${look.key}: at most $base ($alpha)", alpha in 0f..base)
                for ((text, share) in texts) for (c in listOf(tone.lightest, tone.darkest)) {
                    val need = minOf(4.5f, contrastRatio(text, p.background))
                    val got = contrastRatio(text, over(p.background, c, alpha * share))
                    assertTrue("${look.key}: ${Integer.toHexString(c.hashCode())} keeps $need:1 ($got)", got >= need - 0.02f)
                }
            }
            // A frame in the page's own colours never needs holding back.
            assertEquals(base, pageGlowAlpha(base, p.background, listOf(p.ink to 1f), FrameTone(p.background, p.background)), 0.0001f)
        }
        assertEquals("the glow is gone at its end", 0f, pageGlowShare(200f, 200f), 0.0001f)
        assertEquals(1f, pageGlowShare(0f, 200f), 0.0001f)
    }

    // --- 12: Previous and Next in the middle; the tops whole while fading ---------------------------------------------

    @Test fun previousAndNextTakeTheSkipButtonsPlaceOnThePageAndInFullScreen() {
        val actions = Recorder()
        var page by androidx.compose.runtime.mutableStateOf(true)
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(video.copy(playing = false, hasNext = false), PlayerClock().apply { position = 60_000; duration = 600_000 }, actions, null, null, false,
                        { null }, page = page) { m -> Box(m.background(Color(0xFF2C5364))) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        for (mode in listOf("page", "full screen")) {
            compose.onNodeWithContentDescription("Back 10 seconds").assertDoesNotExist()
            compose.onNodeWithContentDescription("Forward 10 seconds").assertDoesNotExist()
            val previous = compose.onNodeWithContentDescription("Previous").fetchSemanticsNode().boundsInRoot
            val play = compose.onNodeWithContentDescription("Play").fetchSemanticsNode().boundsInRoot
            val next = compose.onNodeWithContentDescription("Next").fetchSemanticsNode().boundsInRoot
            assertTrue("$mode: previous, play, next in a row", previous.right <= play.left && play.right <= next.left)
            assertTrue("$mode: on one line", abs(previous.center.y - play.center.y) < 2 * density && abs(next.center.y - play.center.y) < 2 * density)
            assertTrue("$mode: no speed button on the bottom row", compose.onAllNodes(SemanticsMatcher("speed") { n ->
                n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.startsWith("Playback speed") } }).fetchSemanticsNodes().isEmpty())
            page = false
            compose.mainClock.advanceTimeBy(800)
        }
        // Nothing after it: Next is there, dimmed and not a button that does anything.
        compose.onNodeWithContentDescription("Next").performClick()
        compose.onNodeWithContentDescription("Previous").performClick()
        assertEquals(listOf("previous"), actions.events)
    }

    @Test fun theRoundButtonsAreWholeWhileTheyFadeIn() {
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(video, PlayerClock().apply { position = 60_000; duration = 600_000 }, Recorder(), null, null, false, { null },
                        page = true) { m -> Box(m.background(Color(0xFF2C5364))) }
                }
            }
        }
        // Playing, the controls go after a few seconds; a tap brings them back, fading and growing in.
        compose.mainClock.advanceTimeBy(4_500)
        compose.onNodeWithContentDescription("Pause").assertDoesNotExist()
        compose.mainClock.autoAdvance = false
        val root = compose.activity.window.decorView
        compose.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(root.width / 2f, root.height * 0.1f)) }
        // A lone tap waits out the double tap's time; then the controls start to come in. Part way into their fade:
        var waited = 0
        while (waited < 1_000 && compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Pause")))
                .fetchSemanticsNodes().isEmpty()) { compose.mainClock.advanceTimeBy(16); waited += 16 }
        compose.mainClock.advanceTimeBy(96)
        val bitmap = shot()
        val pause = compose.onNodeWithContentDescription("Pause").fetchSemanticsNode().boundsInRoot
        save(Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, (pause.bottom + 40 * density).toInt().coerceAtMost(bitmap.height)), "rc3list2-fading-buttons")
        // The disc's top edge (its rim and dark glass) is drawn mid-fade: the rows at its top differ from the picture.
        val x = pause.center.x.toInt()
        val rows = (pause.top + 1.5f * density).toInt()..(pause.top + 5f * density).toInt()
        val drawn = rows.count { y ->
            val c = bitmap.getPixel(x, y)
            abs(android.graphics.Color.red(c) - 0x2C) + abs(android.graphics.Color.green(c) - 0x53) + abs(android.graphics.Color.blue(c) - 0x64) > 8
        }
        // (Moved inside the fade's layer, the row's top 6 dp were cut: about 2 of these rows showed.)
        assertTrue("the top of play/pause is drawn while it fades in ($drawn of ${rows.count()} rows)", drawn >= rows.count() * 0.8f)
    }

    // --- 18: Resumed at … · Start over, on the time's row -----------------------------------------------------------------

    @Test fun theNoteSitsBesideTheTimeOverItOrOverTheWholeRow() {
        assertEquals("not showing", 0, resumeStep(false, 1000, 800, 100, 200, 10))
        assertEquals("room beside the time", 0, resumeStep(true, 1000, 800, 100, 200, 10))
        assertEquals("over the time", 1, resumeStep(true, 400, 300, 100, 200, 10))
        assertEquals("over the whole row", 2, resumeStep(true, 400, 300, 100, 320, 10))
    }

    @Test fun theResumeNoteSitsInTheMiddleOfTheTimesRow() {
        val actions = Recorder()
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(video.copy(resumedAt = 50_000), PlayerClock().apply { position = 50_000; duration = 3_120_000 }, actions, null, null, false, { null },
                        page = true) { m -> Box(m.background(Color(0xFF2C5364))) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        save(shot(), "rc3list2-resume-page")
        val note = compose.onNodeWithText("Resumed at 0:50").fetchSemanticsNode().boundsInRoot
        val full = compose.onNodeWithContentDescription("Full screen").fetchSemanticsNode().boundsInRoot
        val previous = compose.onNodeWithContentDescription("Previous").fetchSemanticsNode().boundsInRoot
        assertTrue("on the time's row", abs(note.center.y - full.center.y) < 4 * density)
        assertTrue("below the middle buttons", note.top > previous.bottom)
        assertTrue("left of the row's buttons", compose.onNodeWithText("Start over").fetchSemanticsNode().boundsInRoot.right < full.left)
        // The controls stay up while it shows (they'd go after about 3 s of playing).
        compose.mainClock.advanceTimeBy(4_000)
        compose.onNodeWithContentDescription("Previous").assertExists()
        compose.onNodeWithText("Start over").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("startOver"), actions.events)
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Resumed at 0:50").assertDoesNotExist()
    }

    /**
     * A narrow phone with larger text (ColorOS's, 328 dp at 1.3×): the note doesn't fit beside the buttons, so they step
     * aside too (and can't be pressed under it) and the note, whole, has the row.
     */
    @Config(qualifiers = "w328dp-h700dp-xxhdpi")
    @Test fun onANarrowPhoneWithLargeTextTheNoteStaysWhole() {
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit.Density(androidx.compose.ui.platform.LocalDensity.current.density, 1.3f)) {
                    Box(Modifier.fillMaxSize()) {
                        PlayerUi(video.copy(resumedAt = 4_011_000), PlayerClock().apply { position = 4_011_000; duration = 8_177_000 }, Recorder(), null, null, false,
                            { null }, page = true) { m -> Box(m.background(Color(0xFF2C5364))) }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        save(shot(), "rc3list2-resume-narrow")
        val words = compose.onNodeWithText("Resumed at 1:06:51").fetchSemanticsNode()
        val button = compose.onNodeWithText("Start over").fetchSemanticsNode()
        for (node in listOf(words, button)) {
            val layout = ArrayList<androidx.compose.ui.text.TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layout)
            val l = layout.single()
            assertFalse("${l.layoutInput.text} is whole", l.isLineEllipsized(0) || l.didOverflowHeight || l.lineCount > 1)
        }
        val width = compose.activity.window.decorView.width
        assertTrue("on screen (${words.boundsInRoot.left}…${button.boundsInRoot.right} of $width)", words.boundsInRoot.left >= 0f && button.boundsInRoot.right <= width)
        compose.onNodeWithContentDescription("Audio and subtitles").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Full screen").assertIsNotEnabled()
        // Once it's gone, they're back.
        compose.mainClock.advanceTimeBy(RESUME_NOTE_MS)
        compose.onNodeWithContentDescription("Audio and subtitles").assertIsEnabled()
    }

    @Config(qualifiers = "w891dp-h411dp-xxhdpi")
    @Test fun sidewaysTheNoteSitsBesideTheTime() {
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(video.copy(resumedAt = 1_011_000), PlayerClock().apply { position = 1_011_000; duration = 8_177_000 }, Recorder(), null, null, true,
                        { null }) { m -> Box(m.background(Color(0xFF2C5364))) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        save(shot(), "rc3list2-resume-full-screen")
        val note = compose.onNodeWithText("Resumed at 16:51").fetchSemanticsNode().boundsInRoot
        val time = compose.onNodeWithText("16:51").fetchSemanticsNode().boundsInRoot
        val width = compose.activity.window.decorView.width
        assertTrue("on the time's row", abs(note.center.y - time.center.y) < 6 * density)
        assertTrue("clear of the time", note.left > time.right + 8 * density)
        assertTrue("about the middle (${note.center.x} of $width)", abs(note.center.x - width / 2f) < width * 0.12f)
    }

    // --- 9: opened from the Library ---------------------------------------------------------------------------------

    private fun saved(name: String, size: Long, at: Long) =
        LibraryItem(Uri.parse("content://media/external/downloads/${name.hashCode()}"), name, "video/mp4", size, at, "Video")

    private fun phone(name: String, size: Long, at: Long) = PhoneFile("/storage/emulated/0/Movies/$name", name, size, at, false, "video/mp4")

    @Test fun theLibraryPlaysFirstThenThePhonesOtherVideosSeriesTogether() {
        // Newest first, as the Library and Files list them.
        val library = listOf(saved("Dark S01E02.mkv", 2, 90), saved("Holiday.mp4", 3, 80), saved("Dark S01E01.mkv", 1, 70), saved("notes.pdf", 9, 60).copy(mime = "application/pdf"))
        val onPhone = listOf(phone("Concert.mp4", 5, 95), phone("Holiday.mp4", 3, 80), phone("Lost S01E02.mp4", 7, 75), phone("Birthday.mp4", 6, 65),
            phone("Lost S01E01.mp4", 8, 50))
        val (first, then) = PlayerShelf.library(library, onPhone)
        assertEquals("the Library's videos, the series together in watching order",
            listOf("Dark S01E01.mkv", "Dark S01E02.mkv", "Holiday.mp4"), first.map { it.name })
        assertEquals("then the phone's others (the Library's own file left out), series together",
            listOf("Concert.mp4", "Lost S01E01.mp4", "Lost S01E02.mp4", "Birthday.mp4"), then.map { it.name })
        val sections = PlayerShelf.librarySections(first, then)
        assertEquals(listOf("Library", "On this phone"), sections.map { it.title })
        assertEquals(listOf("Plays first", "Plays after your Library"), sections.map { it.detail })
        assertFalse(sections.any { it.series })
        val all: List<ShelfItem> = first + then
        assertEquals("Dark", PlayerShelf.seriesOf(all, first[1])?.title)
        assertNull(PlayerShelf.seriesOf(all, then[0]))
        val shelf = Shelf(ShelfSource.Library, sections, first[1], all, "Library › Video", PlayerShelf.seriesOf(all, first[1]))
        assertTrue(shelf.library)
        assertEquals("Dark", shelf.series?.title)
        // A file with the same name but another size is another video.
        assertEquals(5, PlayerShelf.library(library, onPhone + phone("Dark S01E01.mkv", 99, 10)).second.size)
    }

    @Test fun thePageListsTheLibraryThenThePhone() {
        val library = listOf(saved("Dark S01E01.mkv", 1, 90), saved("Dark S01E02.mkv", 2, 80))
        val (first, then) = PlayerShelf.library(library, listOf(phone("Concert.mp4", 5, 95), phone("Birthday.mp4", 6, 65)))
        val all: List<ShelfItem> = first + then
        val shelf = Shelf(ShelfSource.Library, PlayerShelf.librarySections(first, then), first[1], all, "Library › Video", PlayerShelf.seriesOf(all, first[1]))
        val queue = library.map { QueueEntry(it.uri, it.name, PlayerActivity.LIBRARY) }
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Dark) {
                Box(Modifier.fillMaxSize()) {
                    PlayerUi(video.copy(queue = queue, index = 1), PlayerClock().apply { position = 60_000; duration = 600_000 }, Recorder(), null, null, false,
                        { null }, page = true, shelf = shelf) { m -> Box(m.background(Color(0xFF2C5364))) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        save(shot(), "rc3list2-library-page")
        // The rc5 list, item 7 (N-345): the page no longer names the series place; the shelf still knows it (above).
        compose.onNodeWithText("2 of 2 · Dark").assertDoesNotExist()
        val libraryTitle = compose.onNodeWithText("Library").fetchSemanticsNode().boundsInRoot
        val phoneTitle = compose.onNodeWithText("On this phone").fetchSemanticsNode().boundsInRoot
        assertTrue("the Library's group comes first", libraryTitle.top < phoneTitle.top)
    }

    @Test fun anItemKeepsTheGroupItWasQueuedFrom() {
        val marked = MediaItem.Builder().setMediaId("content://media/1")
            .setMediaMetadata(MediaMetadata.Builder().setTitle("a.mp4").setExtras(android.os.Bundle().apply { putString(PlayerActivity.GROUP, PlayerActivity.LIBRARY) }).build())
            .build()
        assertEquals(PlayerActivity.LIBRARY, PlayerActivity.groupOf(marked))
        assertEquals("", PlayerActivity.groupOf(MediaItem.Builder().setMediaId("content://media/2").build()))
        // A marked item survives being sent to the playback service and back (Media3 bundles it).
        assertEquals(PlayerActivity.LIBRARY, PlayerActivity.groupOf(MediaItem.fromBundle(marked.toBundle())))
    }
}
