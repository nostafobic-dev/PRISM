package dev.nostafobic.prism

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.media3.exoplayer.ExoPlayer
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.GlassTab
import dev.nostafobic.prism.design.MeniscusTabBar
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.TapOrigin
import dev.nostafobic.prism.design.meniscusColours
import dev.nostafobic.prism.design.meniscusInk
import org.junit.Assert.assertEquals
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
 * beta89 (owner, the bucket list's motion items): the Meniscus ball in each theme's own colours per tab, pop-ups that
 * grow from the button that opened them, loading skeletons, and progress bars that ease in near the end without ever
 * running ahead. Pictures: app/build/screenshots/beta89-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta89Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    private fun frame(): Bitmap {
        compose.waitForIdle()
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    /** Where the app's content starts in [frame]'s picture (below the status bar). */
    private fun contentTop(): Int = IntArray(2).also { context.findViewById<android.view.View>(android.R.id.content).getLocationInWindow(it) }[1]

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun near(pixel: Int, color: Color, by: Int = 24): Boolean {
        val c = color.toArgb()
        return abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(c)) < by &&
            abs(android.graphics.Color.green(pixel) - android.graphics.Color.green(c)) < by &&
            abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(c)) < by
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private val tabs = listOf(GlassTab("home", "Home", R.drawable.ic_home), GlassTab("queue", "Queue", R.drawable.ic_queue),
        GlassTab("library", "Library", R.drawable.ic_library), GlassTab("settings", "Settings", R.drawable.ic_settings))

    // --- The Meniscus ball's colours ---------------------------------------------------------------

    @Test fun everyThemeGivesItsTabsColoursOfItsOwn() {
        for (look in PrismLooks.all) {
            val p = look.palette
            val bar = if (p.hero.luminance() < 0.3f) p.hero else Color(0xFF141518)
            val colours = meniscusColours(p, bar)
            println("COLOURS ${look.key}: " + colours.joinToString { "#%06X".format(it.toArgb() and 0xFFFFFF) })
            assertEquals("${look.key}: the first tab keeps the accent", p.accent, colours[0])
            assertTrue("${look.key}: at least two colours", colours.size >= 2)
            // Only the theme's own colours.
            colours.forEach { c -> assertTrue("${look.key}: own colour", c in listOf(p.accent, p.blue, p.violet, p.green, p.orange, p.rose, p.title, p.background)) }
            // Its icon reads on each.
            colours.drop(1).forEach { c ->
                val ink = meniscusInk(c)
                val l1 = maxOf(c.luminance(), ink.luminance()) + 0.05f; val l2 = minOf(c.luminance(), ink.luminance()) + 0.05f
                assertTrue("${look.key}: icon contrast ${l1 / l2}", l1 / l2 >= 3f)
            }
        }
    }

    @Test fun theBallTakesEachTabsColourAndBlendsOnTheWay() {
        var selected by mutableStateOf("home")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(dark = true) {
                Box(Modifier.fillMaxSize().background(PrismColors.Background)) {
                    MeniscusTabBar(tabs, selected, { selected = it }, Modifier.align(androidx.compose.ui.Alignment.BottomCenter).fillMaxWidth().padding(24.dp))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        val p = PrismLooks.of("dark").palette
        val colours = meniscusColours(p, if (p.hero.luminance() < 0.3f) p.hero else Color(0xFF141518))
        val density = context.resources.displayMetrics.density
        fun ballPixel(b: Bitmap, tab: Int): Int {
            // The ball sits over its tab, its centre on the bar's top edge (24 dp padding, 64 dp bar, 26 dp rise).
            val width = b.width - 48 * density
            val gap = 32 * density + 25 * density * 1.45f * 1.15f
            val x = 24 * density + gap + (width - gap * 2) / 3 * tab
            val y = b.height - 24 * density - 64 * density + 1 * density - 25 * density * 0.55f
            return b.getPixel((x - 25 * density * 0.6f).toInt(), y.toInt())
        }
        val frames = ArrayList<Bitmap>()
        for ((i, key) in tabs.map { it.key }.withIndex()) {
            selected = key
            compose.mainClock.advanceTimeBy(140); frames += frame()
            compose.mainClock.advanceTimeBy(1_500)
            val f = frame(); frames += f
            assertTrue("tab $i shows its own colour", near(ballPixel(f, i), colours[i % colours.size]))
        }
        // Sheet: the bar strip of each frame, stacked.
        val strip = (150 * density).toInt()
        val sheet = Bitmap.createBitmap(frames[0].width, strip * frames.size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        frames.forEachIndexed { n, f ->
            canvas.drawBitmap(Bitmap.createBitmap(f, 0, f.height - strip, f.width, strip), 0f, (n * strip).toFloat(), null)
        }
        save(sheet, "beta89-meniscus-colours")
    }

    // --- Pop-ups grow from their button ---------------------------------------------------------------

    /** Every window PRISM shows (the activity's, then dialogs and menus), each drawn where it sits on the screen. */
    private fun screen(): Bitmap {
        compose.waitForIdle()
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle {
            val canvas = Canvas(bitmap)
            root.draw(canvas)
            val global = Class.forName("android.view.WindowManagerGlobal")
            @Suppress("UNCHECKED_CAST")
            val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(global.getMethod("getInstance").invoke(null)) as List<android.view.View>
            views.filter { it !== root && it.isShown && it.width > 0 }.forEach { view ->
                val at = IntArray(2).also { view.getLocationOnScreen(it) }
                canvas.save(); canvas.translate(at[0].toFloat(), at[1].toFloat()); view.draw(canvas); canvas.restore()
            }
        }
        return bitmap
    }

    /** The box around pixels that differ from [base]: where the pop-up is drawn. */
    private fun changed(base: Bitmap, now: Bitmap): android.graphics.Rect? {
        var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var r = -1; var b = -1
        for (y in 0 until now.height step 3) for (x in 0 until now.width step 3) {
            val p = now.getPixel(x, y); val q = base.getPixel(x, y)
            if (abs(android.graphics.Color.red(p) - android.graphics.Color.red(q)) + abs(android.graphics.Color.green(p) - android.graphics.Color.green(q)) +
                abs(android.graphics.Color.blue(p) - android.graphics.Color.blue(q)) > 60) { l = minOf(l, x); t = minOf(t, y); r = maxOf(r, x); b = maxOf(b, y) }
        }
        return if (r < 0) null else android.graphics.Rect(l, t, r, b)
    }

    @Test fun theGrowPointIsWhereTheFingerWasOnTheCard() {
        val card = androidx.compose.ui.geometry.Rect(100f, 1000f, 1100f, 1400f)
        val o = TapOrigin.origin(androidx.compose.ui.geometry.Offset(600f, 1200f), card)!!
        assertEquals(0.5f, o.pivotFractionX, 0.001f); assertEquals(0.5f, o.pivotFractionY, 0.001f)
        // A button below the sheet: the point is below it (outside 0…1), so the sheet comes up out of the button.
        val below = TapOrigin.origin(androidx.compose.ui.geometry.Offset(150f, 2200f), card)!!
        assertEquals(0.05f, below.pivotFractionX, 0.001f); assertEquals(3f, below.pivotFractionY, 0.001f)
        assertEquals(null, TapOrigin.origin(null, card))
        // Only a recent tap counts: a question PRISM asks by itself comes in as before.
        TapOrigin.down(10f, 20f, time = 1_000)
        assertEquals(androidx.compose.ui.geometry.Offset(10f, 20f), TapOrigin.recent(now = 1_500))
        assertEquals(null, TapOrigin.recent(now = 3_000))
        TapOrigin.forget()
    }

    private fun popups(dialog: Boolean): Pair<List<android.graphics.Rect?>, android.graphics.Rect> {
        var open by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(dark = false) {
                Box(Modifier.fillMaxSize().background(PrismColors.Background)) {
                    if (open && dialog) dev.nostafobic.prism.design.GlassDialog({ open = false }, "Rename", actions = {
                        dev.nostafobic.prism.design.GlassButton("Done", { open = false }, kind = dev.nostafobic.prism.design.ButtonKind.Primary)
                    }) { dev.nostafobic.prism.design.Note("The dialog grows out of the button that opened it.") }
                    if (open && !dialog) dev.nostafobic.prism.design.GlassMenu(listOf(
                        dev.nostafobic.prism.design.MenuItem(R.drawable.ic_edit, "Rename") {},
                        dev.nostafobic.prism.design.MenuItem(R.drawable.ic_info, "Details") {},
                    ), { open = false })
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        val base = screen()
        val density = context.resources.displayMetrics.density
        // (Robolectric puts a dialog's window at the top of the screen and a menu's at the bottom right; the finger is
        // at the left, level with where each settles.)
        if (dialog) TapOrigin.down(16 * density, 100 * density) else TapOrigin.down(16 * density, base.height - 150 * density)
        open = true
        val frames = ArrayList<Bitmap>()
        val boxes = ArrayList<android.graphics.Rect?>()
        repeat(8) { compose.mainClock.advanceTimeBy(24); val f = screen(); frames += f; boxes += changed(base, f) }
        compose.mainClock.advanceTimeBy(1_500)
        val settled = screen(); frames += settled
        val strip = Bitmap.createBitmap(base.width / 3 * frames.size, base.height / 3, Bitmap.Config.ARGB_8888)
        Canvas(strip).apply { frames.forEachIndexed { i, f -> drawBitmap(Bitmap.createScaledBitmap(f, base.width / 3, base.height / 3, true), (i * base.width / 3).toFloat(), 0f, null) } }
        save(strip, if (dialog) "beta89-dialog-grows" else "beta89-menu-grows")
        TapOrigin.forget()
        return boxes to changed(base, settled)!!
    }

    @Test fun aDialogGrowsOutOfTheButtonThatOpenedIt() {
        val (boxes, full) = popups(dialog = true)
        println("GROW boxes=$boxes full=$full")
        val early = boxes.first { it != null && it.width() > 8 }!!
        // At first it's small, and towards the finger on the left; then the whole sheet.
        assertTrue("small at first: $early vs $full", early.width() < full.width() * 0.75f)
        assertTrue("towards the finger: $early vs $full", early.exactCenterX() < full.exactCenterX() - full.width() * 0.12f)
    }

    @Test fun aMenuGrowsOutOfTheButtonThatOpenedIt() {
        val (boxes, full) = popups(dialog = false)
        println("MENU boxes=$boxes full=$full")
        val early = boxes.first { it != null && it.width() > 8 }!!
        assertTrue("small at first: $early vs $full", early.width() < full.width() * 0.8f)
        assertTrue("towards the finger, not out of its corner: $early vs $full", early.exactCenterX() < full.exactCenterX())
    }

    // --- Loading skeletons ----------------------------------------------------------------------------

    @Test fun placeholdersTakeTheRowsPlaceAndTheLightSweepsLeftToRight() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(dark = false) {
                Column(Modifier.fillMaxSize().background(PrismColors.Background).padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                    // The real row and its placeholder, one above the other: the same height, so nothing jumps.
                    Box(Modifier.testTag("real")) {
                        ExplorerRow("Holiday.mp4", "1.2 GB · 3 Dec", R.drawable.ic_video, false, false, false, {})
                    }
                    Box(Modifier.testTag("placeholder")) { dev.nostafobic.prism.design.SkeletonRow(0) }
                    repeat(4) { dev.nostafobic.prism.design.SkeletonRow(it + 1) }
                    dev.nostafobic.prism.design.SkeletonTiles(3, modifier = Modifier.testTag("tiles"))
                    dev.nostafobic.prism.design.SkeletonVideoCards(0)
                }
            }
        }
        compose.mainClock.advanceTimeBy(300)
        val real = compose.onNode(androidx.compose.ui.test.hasTestTag("real")).fetchSemanticsNode().boundsInRoot
        val placeholder = compose.onNode(androidx.compose.ui.test.hasTestTag("placeholder")).fetchSemanticsNode().boundsInRoot
        assertEquals("same height as the row it stands for", real.height, placeholder.height, 1f)
        // The light: it reaches a block on the left (the row's picture) before one on the right (the last tile).
        val density = context.resources.displayMetrics.density
        val tiles = compose.onNode(androidx.compose.ui.test.hasTestTag("tiles")).fetchSemanticsNode().boundsInRoot
        val a = android.graphics.Point((placeholder.left + 8 * density + 24 * density).toInt(), contentTop() + placeholder.center.y.toInt())
        val b = android.graphics.Point((tiles.right - tiles.width / 6).toInt(), contentTop() + tiles.center.y.toInt())
        fun light(f: Bitmap, p: android.graphics.Point) = f.getPixel(p.x, p.y).let { android.graphics.Color.red(it) + android.graphics.Color.green(it) + android.graphics.Color.blue(it) }
        val atA = ArrayList<Int>(); val atB = ArrayList<Int>()
        var shot: Bitmap? = null
        repeat(52) { step ->
            compose.mainClock.advanceTimeBy(25)
            val f = frame(); atA += light(f, a); atB += light(f, b)
            if (step == 20) shot = f
        }
        save(shot!!, "beta89-skeletons")
        val peakA = atA.indices.maxBy { atA[it] }; val peakB = atB.indices.maxBy { atB[it] }
        val after = Math.floorMod(peakB - peakA, 52) * 25
        println("SWEEP A=$atA B=$atB peakA=$peakA peakB=$peakB after=$after ms")
        assertTrue("the light moves", atA.max() - atA.min() > 20)
        assertTrue("left to right: the right block lights up $after ms after the left one", after in 150..800)
    }

    // --- Progress -------------------------------------------------------------------------------------

    @Test fun progressBarsAreQuickerNearTheEndAndNeverAhead() {
        var progress by mutableStateOf(0f)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(dark = false) {
                Box(Modifier.fillMaxSize().background(PrismColors.Background).padding(24.dp)) {
                    dev.nostafobic.prism.design.GlassProgress(progress, Modifier.fillMaxWidth())
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        val density = context.resources.displayMetrics.density
        val accent = PrismLooks.of("light").palette.accent
        fun drawn(): Float {
            val b = frame(); val y = contentTop() + (24 * density + 3 * density).toInt()
            val left = (24 * density).toInt(); val width = b.width - left * 2
            return (left until left + width).count { near(b.getPixel(it, y), accent, 40) }.toFloat() / width
        }
        /** Sets the real progress and lets the bar see it (the frame it takes isn't counted). */
        fun set(value: Float) { progress = value; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); compose.mainClock.advanceTimeByFrame() }
        // Early: 0 → 20 %. After 120 ms, how much of that step is drawn.
        set(0.2f)
        compose.mainClock.advanceTimeBy(120)
        val early = drawn() / 0.2f
        compose.mainClock.advanceTimeBy(2_000)
        set(0.8f)
        compose.mainClock.advanceTimeBy(2_000)
        // Near the end: 80 → 100 %, the same size of step, in the same time.
        set(1f)
        var ahead = false
        compose.mainClock.advanceTimeBy(120)
        val late = (drawn() - 0.8f) / 0.2f
        repeat(10) { compose.mainClock.advanceTimeBy(32); if (drawn() > 1.001f) ahead = true }
        println("PROGRESS early=$early late=$late")
        assertTrue("quicker near the end: $late vs $early", late > early + 0.15f)
        assertTrue("never past the real value", !ahead)
        // A step down (a new phase) is shown at once: never more than what's real.
        set(0.1f)
        assertTrue(drawn() <= 0.11f)
    }

    // --- The player: memory, minimize and open, pop-up buttons, spinner -------------------------------------

    private val noActions = object : PlayerActions {
        val events = ArrayList<String>()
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
        override fun minimize() { events += "minimize" }
        override fun see(through: Boolean) { events += "see:$through" }
        override fun upright() { events += "upright" }
        override fun settled() { events += "settled" }
        override fun startOver() { events += "startOver" }
    }

    @Test fun whatTheMemoryResumesAndWhatItDoesnt() {
        PlaybackMemory.reload()
        val movie = PlaybackMemory.Entry("Movie.mkv", 1_011_000, 8_177_000, 0, video = true)
        assertEquals(1_011_000L, movie.resumeAt)
        // Into the credits (the last 5 %): finished, starts from the beginning.
        assertEquals(null, movie.copy(position = 7_900_000).resumeAt)
        assertTrue(movie.copy(position = 7_900_000).finished)
        // Too early, too short, a song: not resumed.
        assertEquals(null, movie.copy(position = 6_000).resumeAt)
        assertEquals(null, movie.copy(duration = 45_000, position = 20_000).resumeAt)
        assertEquals(null, PlaybackMemory.Entry("song.mp3", 60_000, 240_000, 0, video = false).resumeAt)
        // A long talk or audiobook is.
        assertEquals(600_000L, PlaybackMemory.Entry("talk.m4a", 600_000, 3_600_000, 0, video = false).resumeAt)
        // Kept by name: the same file from Files, the Library or the cloud; only when it's as long as it was.
        PlaybackMemory.savePosition(context, PlaybackMemory.key("Holiday.MP4"), "Holiday.MP4", "content://a/1", 95_000, 600_000, true)
        assertEquals(95_000L, PlaybackMemory.forFile(context, "holiday.mp4", 600_500)?.resumeAt)
        assertEquals(null, PlaybackMemory.forFile(context, "holiday.mp4", 300_000))
        // A few seconds in and never before: nothing kept.
        PlaybackMemory.savePosition(context, PlaybackMemory.key("short.mp4"), "short.mp4", "", 4_000, 600_000, true)
        assertEquals(null, PlaybackMemory.forFile(context, "short.mp4"))
        assertEquals(listOf("Holiday.MP4"), PlaybackMemory.unfinished(context).map { it.name })
    }

    private fun exo(): ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(androidx.media3.datasource.DefaultDataSource.Factory(context), PrismExtractors()))
        .build()

    private fun media(name: String): androidx.media3.common.MediaItem {
        val uri = android.net.Uri.fromFile(File(javaClass.getResource("/subs/$name")!!.toURI()))
        return androidx.media3.common.MediaItem.Builder().setUri(uri).setMediaId(uri.toString())
            .setMediaMetadata(androidx.media3.common.MediaMetadata.Builder().setTitle(name).build()).build()
    }

    private fun idle(until: () -> Boolean = { false }, max: Int = 120) {
        var n = 0
        while (n++ < max) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50)); Thread.sleep(3); if (until()) return }
    }

    private fun audioLanguage(p: ExoPlayer) = p.currentTracks.groups.filter { it.type == androidx.media3.common.C.TRACK_TYPE_AUDIO && it.isSelected }
        .map { it.getTrackFormat((0 until it.length).first { t -> it.isTrackSelected(t) }).language }.firstOrNull()

    @Test fun aVideoOpensWhereItWasStoppedInItsAudioTrackAndSpeed() {
        PlaybackMemory.reload()
        // First time: Hindi picked, 1.5x, stopped at 40 s.
        val first = exo()
        PlaybackMemory.restore(context, first)
        val keeper = PlaybackMemory.Keeper(context, first).also(first::addListener)
        first.setMediaItem(media("twoaudio.mkv")); first.prepare()
        idle({ first.playbackState == androidx.media3.common.Player.STATE_READY })
        assertEquals("the file's own first track to begin with", "en", audioLanguage(first))
        PlaybackMemory.saveAudio(context, PlaybackMemory.key("twoaudio.mkv"), "twoaudio.mkv", "hi", "Hindi")
        assertTrue(PlaybackMemory.pickAudio(first, "hi", "Hindi"))
        first.setPlaybackSpeed(1.5f)
        first.seekTo(40_000)
        idle({ first.playbackState == androidx.media3.common.Player.STATE_READY && audioLanguage(first) == "hi" }, 40)
        keeper.release(); first.release()

        // PRISM closed and opened again: the same file carries on at 40 s, in Hindi, at 1.5x, and says so.
        PlaybackMemory.reload()
        val again = exo()
        PlaybackMemory.restore(context, again)
        again.addListener(PlaybackMemory.Keeper(context, again))
        again.setMediaItem(media("twoaudio.mkv")); again.prepare()
        idle({ again.playbackState == androidx.media3.common.Player.STATE_READY && audioLanguage(again) == "hi" })
        assertEquals(40_000f, again.currentPosition.toFloat(), 1_500f)
        assertEquals("hi", audioLanguage(again))
        assertEquals(1.5f, again.playbackParameters.speed)
        assertEquals(40_000L, PlaybackMemory.resumed.value?.position)
        // Another file has no speed of its own: the last one picked. Set it back to 1x there...
        again.setMediaItem(media("subonly-default.mkv")); again.prepare()
        idle({ again.playbackState == androidx.media3.common.Player.STATE_READY })
        assertEquals(1.5f, again.playbackParameters.speed)
        again.setPlaybackSpeed(1f)
        idle(max = 4)
        // ...and the first file still opens at its own 1.5x.
        again.setMediaItem(media("twoaudio.mkv")); again.prepare()
        idle({ again.playbackState == androidx.media3.common.Player.STATE_READY })
        assertEquals(1.5f, again.playbackParameters.speed)
        again.release()
    }

    @Test fun repeatAndShuffleStayAfterPrismCloses() {
        val p = exo()
        PlaybackMemory.restore(context, p)
        p.addListener(PlaybackMemory.Keeper(context, p))
        p.repeatMode = androidx.media3.common.Player.REPEAT_MODE_ALL; p.shuffleModeEnabled = true
        idle(max = 4); p.release()
        val next = exo()
        PlaybackMemory.restore(context, next)
        assertEquals(androidx.media3.common.Player.REPEAT_MODE_ALL, next.repeatMode)
        assertTrue(next.shuffleModeEnabled)
        next.release()
    }

    @Test fun thePopUpWindowHasItsOwnWhiteButtons() {
        assertEquals(listOf("Previous", "Pause", "Next"), pipKeys(hasPrevious = true, playing = true, hasNext = true).map { it.second })
        assertEquals(listOf("Play", "Next"), pipKeys(hasPrevious = false, playing = false, hasNext = true).map { it.second })
        assertEquals(listOf("Pause"), pipKeys(hasPrevious = false, playing = true, hasNext = false).map { it.second })
        // Each icon is drawn white (Android's own, which HyperOS drew invisibly, aren't used).
        for ((icon, name, _) in pipKeys(true, true, true) + pipKeys(true, false, true)) {
            val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            context.getDrawable(icon)!!.apply { setBounds(0, 0, 96, 96) }.draw(Canvas(b))
            var ink = 0; var white = 0
            for (y in 0 until 96) for (x in 0 until 96) { val px = b.getPixel(x, y); if (android.graphics.Color.alpha(px) > 200) { ink++; if (near(px, Color.White, 10)) white++ } }
            assertTrue("$name drawn", ink > 300)
            assertEquals("$name white", ink, white)
        }
    }

    @Test fun minimizingSidewaysTurnsUprightThenShrinksOverThePage() {
        var fullscreen by mutableStateOf(true)
        compose.mainClock.autoAdvance = false
        val clock = PlayerClock().apply { position = 83_000; duration = 214_000 }
        compose.setContent {
            PrismTheme(dark = true) {
                // The page behind the see-through player.
                Box(Modifier.fillMaxSize().background(Color(0xFFE04030))) {
                    PlayerUi(PlayerView("Movie", playing = true, video = true, shaped = true, aspect = 16f / 9, index = 0,
                        queue = listOf(QueueEntry(android.net.Uri.parse("content://media/1"), "Movie.mkv"))), clock, noActions, null, null, fullscreen, { null }) { m ->
                        Box(m.background(Color(0xFF203050)))
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        noActions.events.clear()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeBy(100)
        // Sideways: first upright, nothing see-through yet (the page behind is upright).
        assertEquals(listOf("upright"), noActions.events)
        fullscreen = false
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(200)
        assertEquals(listOf("upright", "see:true"), noActions.events)
        // Half-way, the page shows behind the shrinking picture (not a blank page in the theme's colour).
        compose.mainClock.advanceTimeBy(160)
        val red = Color(0xFFE04030)
        val mid = frame()
        var page = 0
        for (y in 0 until mid.height step 8) for (x in 0 until mid.width step 8) if (near(mid.getPixel(x, y), red, 60)) page++
        assertTrue("the page shows through ($page)", page > 200)
        save(mid, "beta89-minimize-midway")
        compose.mainClock.advanceTimeBy(600)
        assertEquals(listOf("upright", "see:true", "minimize"), noActions.events)
    }

    @Test fun openingFromTheBoxGrowsOverThePageThenSettles() {
        compose.mainClock.autoAdvance = false
        val density = context.resources.displayMetrics.density
        val box = androidx.compose.ui.geometry.Rect(200 * density, 600 * density, 395 * density, 710 * density)
        compose.setContent {
            PrismTheme(dark = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFFE04030))) {
                    PlayerUi(PlayerView("Movie", playing = true, video = true, shaped = true, aspect = 16f / 9, index = 0,
                        queue = listOf(QueueEntry(android.net.Uri.parse("content://media/1"), "Movie.mkv"))), PlayerClock(), noActions, null, null, false, { null },
                        fromMini = box) { m -> Box(m.background(Color(0xFF203050))) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(16)
        val red = Color(0xFFE04030)
        fun page(b: Bitmap): Int { var n = 0; for (y in 0 until b.height step 8) for (x in 0 until b.width step 8) if (near(b.getPixel(x, y), red, 60)) n++; return n }
        val start = frame()
        assertTrue("it starts over the page, where the box was", page(start) > 1_000)
        assertTrue(!noActions.events.contains("settled"))
        compose.mainClock.advanceTimeBy(1_200)
        val end = frame()
        assertEquals("then covers it", 0, page(end))
        assertTrue(noActions.events.contains("settled"))
        val sheet = Bitmap.createBitmap(start.width / 3 * 2, start.height / 3, Bitmap.Config.ARGB_8888)
        Canvas(sheet).apply {
            drawBitmap(Bitmap.createScaledBitmap(start, start.width / 3, start.height / 3, true), 0f, 0f, null)
            drawBitmap(Bitmap.createScaledBitmap(end, start.width / 3, start.height / 3, true), start.width / 3f, 0f, null)
        }
        save(sheet, "beta89-open-from-box")
    }

    @Test fun theResumeChipSaysWhereItCarriesOn() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(dark = true) {
                PlayerUi(PlayerView("The Amazing Spider-Man", playing = true, video = true, shaped = true, aspect = 16f / 9, index = 0, resumedAt = 1_011_000,
                    queue = listOf(QueueEntry(android.net.Uri.parse("content://media/1"), "Movie.mkv"))), PlayerClock().apply { position = 1_011_000; duration = 8_177_000 },
                    noActions, null, null, false, { null }) { m -> Box(m.background(Color(0xFF203050))) }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        assertTrue(shows("Resumed at 16:51"))
        save(frame(), "beta89-resume-chip")
        compose.onNodeWithText("Start over").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(noActions.events.contains("startOver"))
        compose.mainClock.advanceTimeBy(6_000)
        assertTrue(!shows("Resumed at"))
    }

    @Test fun theSpinnerIsThePrismMarkLitInTurn() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(dark = false) {
                Box(Modifier.fillMaxSize().background(Color(0xFF203050)), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    dev.nostafobic.prism.design.PrismSpinner(size = 160.dp)
                }
            }
        }
        // Light's accent is black, too dark over a picture: its blue lights the pieces.
        val lit = PrismLooks.of("light").palette.blue
        // The light: pixels close to the lit colour (it blends in and out of each piece as it passes).
        fun litCentre(b: Bitmap): android.graphics.PointF {
            var n = 0; var sx = 0f; var sy = 0f
            for (y in 0 until b.height step 2) for (x in 0 until b.width step 2) if (near(b.getPixel(x, y), lit, 70)) { n++; sx += x; sy += y }
            assertTrue("lit piece drawn ($n)", n > 50)
            return android.graphics.PointF(sx / n, sy / n)
        }
        compose.mainClock.advanceTimeBy(300)
        val a = frame()
        compose.mainClock.advanceTimeBy(300)
        val b = frame()
        val pa = litCentre(a); val pb = litCentre(b)
        assertTrue("the light moved to another piece", kotlin.math.hypot(pa.x - pb.x, pa.y - pb.y) > 40)
        val crop = { f: Bitmap -> Bitmap.createBitmap(f, f.width / 2 - 300, f.height / 2 - 300, 600, 600) }
        val sheet = Bitmap.createBitmap(1200, 600, Bitmap.Config.ARGB_8888)
        Canvas(sheet).apply { drawBitmap(crop(a), 0f, 0f, null); drawBitmap(crop(b), 600f, 0f, null) }
        save(sheet, "beta89-spinner")
    }

    @Test fun continueWatchingShowsWhereYouStopped() {
        PlaybackMemory.reload()
        fun item(n: Int, name: String) = LibraryItem(android.net.Uri.parse("content://media/external/video/$n"), name, "video/mp4", 900_000_000, 0, "", 1920, 1080, 6_000_000)
        val items = listOf(item(1, "John Wick Chapter 2.mkv"), item(2, "The Amazing Spider-Man.mkv"), item(3, "Scene.mkv"))
        PlaybackMemory.savePosition(context, PlaybackMemory.key(items[0].name), items[0].name, "", 2_400_000, 6_000_000, true)
        Thread.sleep(5)
        PlaybackMemory.savePosition(context, PlaybackMemory.key(items[1].name), items[1].name, "", 1_011_000, 6_000_000, true)
        val going = continuing(context, items)
        assertEquals("newest first, only the ones stopped part-way", listOf(items[1], items[0]), going)
        compose.setContent {
            PrismTheme(dark = true) {
                Column(Modifier.fillMaxSize().background(PrismColors.Background).padding(16.dp)) { ContinueWatching(going) {} }
            }
        }
        compose.waitForIdle()
        assertTrue(shows("Continue watching"))
        val shot = frame()
        save(shot, "beta89-continue-watching")
        val bar = PrismLooks.of("dark").palette.accent
        var n = 0
        for (y in 0 until shot.height / 2) for (x in 0 until shot.width step 2) if (near(shot.getPixel(x, y), bar, 20)) n++
        assertTrue("the watched bars ($n)", n > 40)
    }

    @Test fun prismReopensWhereYouLeftUnlessItWasHoursAgo() {
        LastPlace.save(context, "library", now = 1_000_000)
        assertEquals("library", LastPlace.restore(context, now = 1_000_000 + 60_000))
        assertEquals(null, LastPlace.restore(context, now = 1_000_000 + 7 * 3_600_000L))
        LastPlace.save(context, "no-such-tab", now = 1_000_000)
        assertEquals(null, LastPlace.restore(context, now = 1_000_000))
    }
}

