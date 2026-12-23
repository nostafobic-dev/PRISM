package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Environment
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.work.Configuration
import androidx.work.WorkManager
import dev.nostafobic.qefto.design.EffectLevel
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.LocalTipAnchors
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoEffects
import dev.nostafobic.qefto.design.QeftoLook
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SectionCard
import dev.nostafobic.qefto.design.Textures
import dev.nostafobic.qefto.design.TipAnchors
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.chromeGlass
import dev.nostafobic.qefto.design.sectionShape
import dev.nostafobic.qefto.design.tipAnchor
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.FACE_SPOT
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.QeftoPage
import dev.nostafobic.qefto.ui.shell.QeftoScaffold
import dev.nostafobic.qefto.ui.shell.Side
import dev.nostafobic.qefto.ui.shell.TitleCollapse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * 2.1.0 (371), part 2 (N-372): the owner's points 13 (tips come at once and hold the page, only their buttons close them,
 * they grow out of their spot and shrink back) and 6 (a tip was see-through at Basic). What a stray tap does to a tip:
 * [TipGuardTest]. Pictures: app/build/screenshots/371-tip-*.png.
 */
abstract class Final371TipKit {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    protected val context get() = compose.activity.applicationContext
    protected val store get() = GrabStore.get(compose.activity)

    @Before fun start() {
        // The theme's weave is decoded on another thread as a page first shows: made here first (a race, as in Design2Test).
        Textures.load(context, "light")
        // 376: Robolectric's own picture library too. Set up by a background decode, it ended the whole test process about
        // one time in three ("Class not found: java/nio/FloatBuffer"); a phone has it set up before any app starts.
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).copyPixelsToBuffer(java.nio.ByteBuffer.allocate(4))
        FakeMedia.rows.clear()
        Robolectric.buildContentProvider(FakeMedia::class.java).create("media")
        runCatching { WorkManager.initialize(context, Configuration.Builder().build()) }
        PhoneFiles.accessCheck = { true }
        context.getSharedPreferences("qefto.tips", 0).edit().clear().commit()
        Tips.forget()
        store.setPreferences { it.copy(theme = "light", dayLook = "light", toured = true, sideHint = true) }
    }

    @After fun done() {
        FakeMedia.rows.clear()
        PhoneFiles.accessCheck = { Environment.isExternalStorageManager() }
        QeftoEffects.set(EffectLevel.High)
        context.getSharedPreferences("qefto.tips", 0).edit().clear().commit()
        Tips.forget()
        store.setPreferences { it.copy(theme = "system", dayLook = "light", toured = false, sideHint = false) }
    }

    // --- Frames, touches, pictures ------------------------------------------------------------------------------------

    protected fun pass(ms: Long) {
        compose.mainClock.advanceTimeBy(ms)
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    /** Changes state as the app would, so the next frame sees it. */
    protected fun act(change: () -> Unit) { compose.runOnUiThread { change(); Snapshot.sendApplyNotifications() } }

    protected fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    protected fun step(label: String) = compose.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty()
    protected fun box(text: String): Rect = compose.onAllNodesWithText(text).fetchSemanticsNodes().first().boundsInRoot
    protected fun tapOn(at: Offset) { compose.onRoot().performTouchInput { click(at) }; pass(32) }
    protected fun press(text: String) = tapOn(compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.center)

    /** A finger dragged up the page over the next twenty frames. */
    protected fun drag(frames: Int = 20) {
        compose.onRoot().performTouchInput { down(Offset(width * 0.5f, height * 0.75f)) }
        repeat(frames) { compose.onRoot().performTouchInput { moveBy(Offset(0f, -height * 0.4f / frames)) }; pass(16) }
        compose.onRoot().performTouchInput { up() }
        pass(16)
    }

    protected fun shot(): Bitmap {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    protected fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    protected fun apart(a: Int, b: Int): Int =
        maxOf(abs((a shr 16 and 255) - (b shr 16 and 255)), abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255)))
}

/** When tips come, what they do to the page, and the daily card ([Final371TipKit]). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class Final371TipsTest : Final371TipKit() {
    // --- The page is held from its first frame -------------------------------------------------------------------------

    private var incoming by mutableStateOf(Incoming())

    private fun app(at: Destination) {
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoApp(store, incoming, {}, at) }
    }

    /** A short screen, so the page scrolls: a swipe from its first frame on moves nothing, and does once the walk is over. */
    @Test @Config(qualifiers = "w411dp-h640dp-xhdpi")
    fun aSwipeFromTheFirstFrameOnMovesNothing() {
        app(Destination.Files)
        drag()
        assertTrue("the walk is up", step("Step 1 of 3"))
        val card = box("Phone storage")
        repeat(3) { drag() }
        assertEquals("the page hasn't moved", card, box("Phone storage"))
        listOf("Next", "Next", "Got it").forEach { press(it); pass(600) }
        assertFalse(step("Step 3 of 3"))
        assertEquals("nor while it was up", card, box("Phone storage"))
        drag()
        assertTrue("the page works again: ${box("Phone storage")} was $card", box("Phone storage").top < card.top - 100f)
    }

    @Test fun aSidesTurnBringsItsWalkAsTheTurnEnds() {
        Tips.markSeen(context, "walk:Media")
        app(Destination.Download)
        pass(1_000)
        assertFalse("seen: none here", step("Step 1 of 2"))
        act { incoming = Incoming(hub = true, event = 7) }
        var came = -1
        for (frame in 0 until 90) {
            pass(16)
            // The tab a tap in the turn would have opened.
            if (frame == 6) compose.onAllNodesWithContentDescription("Broadcast").fetchSemanticsNodes().firstOrNull()?.let { tapOn(it.boundsInRoot.center) }
            if (step("Step 1 of 2")) { came = frame; break }
        }
        assertTrue("it comes as the turn ends: frame $came", came in 8..60)
        pass(600)
        assertTrue("on Share, still on the Hub's first page", shows("Send files to a phone nearby with a pairing code. No cable, no internet."))
        assertFalse(Destination.HubBroadcast.route == context.getSharedPreferences("qefto.place", 0).getString("route", null))
        save(shot(), "371-tip-hub-walk")
        // A notification's tap moves the app on under it: the walk goes with its page and isn't counted as seen.
        act { incoming = Incoming(queue = true, event = 8) }
        pass(1_500)
        assertFalse(step("Step 1 of 2"))
        assertFalse("walk:Hub" in Tips.seen(context).value.orEmpty())
    }

    /** Files before it may see the files: no storage card to point at, so the page is let go in well under a second. */
    @Test fun aSpotThatNeverComesLetsThePageGo() {
        PhoneFiles.accessCheck = { false }
        app(Destination.Files)
        val search = { compose.onAllNodesWithContentDescription("Search").fetchSemanticsNodes().first().boundsInRoot.center }
        pass(200)
        tapOn(search())
        assertEquals("held at first", "files", place())
        pass(600)
        assertFalse(step("Step 1 of 3"))
        tapOn(search())
        pass(300)
        assertEquals("then it works", Destination.FilesSearch.route, place())
        assertFalse("and the walk is still to come", "walk:Files" in Tips.seen(context).value.orEmpty())
    }

    private fun place() = context.getSharedPreferences("qefto.place", 0).getString("route", null)

    /** A floating tip: on the spotlight too, so the button it's on can't be moved or missed. */
    @Test fun aFloatingTipHoldsItsPageToo() {
        Tips.markSeen(context, "walk:Files")
        val root = File(context.filesDir, "photos").apply { mkdirs() }
        repeat(3) { i -> File(root, "p$i.jpg").also { f ->
            // Real pictures: the grid decodes them on another thread.
            f.outputStream().use { Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
            FakeMedia.rows += FakeMedia.Row(f, "image/jpeg", 1_000L + i) } }
        app(Destination.Files)
        pass(1_500)
        assertFalse(step("Step 1 of 3"))
        press("Images")
        var came = -1
        for (frame in 0 until 90) { if (shows("Got it")) { came = frame; break }; pass(16) }
        assertTrue("it comes with its page: frame $came", came in 0..60)
        pass(500)
        save(shot(), "371-tip-albums")
        assertTrue(shows("Qefto can sort your photos into albums by what's in them. Have a look."))
        assertTrue("no ✕", compose.onAllNodesWithContentDescription("Close tip").fetchSemanticsNodes().isEmpty())
        pass(20_000)
        assertTrue("no timer", shows("Got it"))
        press("Got it")
        pass(500)
        assertFalse(shows("Got it"))
        assertTrue("pageAlbums" in Tips.seen(context).value.orEmpty())
    }

    /** A page of Cloud's with a card on it that has a floating tip, [above] dp down the page and [tall] dp tall. */
    private fun cardPage(above: Int, tall: Int): TipStage {
        val anchors = TipAnchors()
        val stage = TipStage(anchors)
        var seen by mutableStateOf(setOf("walk:Cloud"))
        val tabs = Side.Cloud.tabs.map { GlassTab(it.route, it.label, it.icon) }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Light) {
                CompositionLocalProvider(LocalTipAnchors provides anchors) {
                    StageTips(stage, FACE_SPOT + Side.Cloud.key, typing = { false },
                        due = { Tips.due(Side.Cloud, seen, false, there = { true }, inView = stage::inView) }) {}
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().heldFor(stage)) {
                            QeftoScaffold(Side.Cloud, Destination.CloudBackup, tabs, {}, ToastState(), TitleCollapse(), { Box(Modifier.size(48.dp).tipAnchor("top.side")) }, {}) {
                                QeftoPage {
                                    LargeTitle("Backup", null)
                                    Spacer(Modifier.height(above.dp))
                                    SectionCard("Folder backup", Modifier.tipAnchor("cloud.backup", sectionShape())) { Spacer(Modifier.height(tall.dp)) }
                                    Spacer(Modifier.height(900.dp))
                                }
                            }
                        }
                        TipLayer(anchors, stage.walk, onWalk = { if (it == null) seen = seen + stage.walk!!.marks; stage.walk = it })
                    }
                }
            }
        }
        return stage
    }

    /** A spot scrolled into view: the scroll isn't cut short, and the tip comes once the finger has lifted and it stands still. */
    @Test fun aSpotScrolledIntoViewWaitsForTheFinger() {
        cardPage(above = 760, tall = 120)
        pass(1_000)
        assertFalse("not in view yet", shows("Got it"))
        compose.onRoot().performTouchInput { down(Offset(width * 0.5f, height * 0.75f)) }
        val tops = (0 until 20).map { compose.onRoot().performTouchInput { moveBy(Offset(0f, -40f)) }; pass(16); box("Folder backup").top }
        assertTrue("the scroll goes on as the card comes in: $tops", tops.zipWithNext { a, b -> a - b }.drop(3).all { it > 30f })
        pass(1_000)
        assertFalse("nothing under the finger", shows("Got it"))
        compose.onRoot().performTouchInput { up() }
        pass(1_200)
        assertTrue("then it comes", shows("Got it"))
    }

    /** A card taller than the room between the bars: its tip comes on a good part of it, and its button stays on the screen. */
    @Test fun aTallCardsTipStaysOnTheScreen() {
        cardPage(above = 60, tall = 900)
        pass(1_500)
        assertTrue(shows("Got it"))
        val b = shot()
        save(b, "371-tip-tall-card")
        // The light ends above the tab bar, which stays dimmed like the rest of the page.
        val bar = compose.onAllNodesWithContentDescription("Search").fetchSemanticsNodes().first().boundsInRoot
        assertTrue("the bar is dimmed", (b.getPixel(bar.center.x.toInt(), bar.top.toInt() + 6) and 255) < 110)
        assertTrue("the card is lit above it", (b.getPixel(bar.center.x.toInt(), bar.top.toInt() - 60) and 255) > 230)
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("${box("Got it")}", box("Got it").bottom < root.bottom && box("Got it").height > 20f)
        press("Got it")
        pass(600)
        assertFalse(shows("Got it"))
    }

    // --- What's due ----------------------------------------------------------------------------------------------------

    @Test fun everythingDueComesInOneGo() {
        val all: (String) -> Boolean = { true }
        fun due(side: Side, seen: Set<String> = emptySet(), untaught: Boolean = false, there: (String) -> Boolean = all, inView: (String) -> Boolean = { false }) =
            Tips.due(side, seen, untaught, there, inView)
        assertEquals("the first start: the sides, then this side's walk", listOf("Turn Qefto's sides", "Queue", "Library"), due(Side.Media, untaught = true)!!.steps.map { it.title })
        assertEquals(setOf("turning", "walk:Media"), due(Side.Media, untaught = true)!!.marks)
        assertEquals(listOf("Queue", "Library"), due(Side.Media)!!.steps.map { it.title })
        assertNull(due(Side.Media, setOf("walk:Media")))
        // A floating tip whose spot is on the page joins the end, unless the walk points at that spot already.
        assertEquals(listOf("Backup", "Search", "Folder backup"), due(Side.Cloud, inView = { it == "cloud.backup" })!!.steps.map { it.title })
        assertEquals(listOf("Folder backup"), due(Side.Cloud, setOf("walk:Cloud"), inView = { it == "cloud.backup" })!!.steps.map { it.title })
        assertNull(due(Side.Cloud, setOf("walk:Cloud", "pageBackup"), inView = { it == "cloud.backup" }))
        // Files without its storage card: due, to wait for; on a first start the sides come meanwhile, and its walk later.
        val waiting = due(Side.Files, there = { false })!!
        assertEquals("files.storage", waiting.steps.first().anchor)
        assertEquals(setOf("turning"), due(Side.Files, untaught = true, there = { false })!!.marks)
        assertTrue("words on the sides: the owner's demo", "Slide onto one and let go" in Tips.turning.text)
    }

    @Test fun showTheWalksAgainStartsWithTheSidesToo() {
        store.setPreferences { it.copy(sideHint = true) }
        Tips.markSeen(context, setOf("walk:Media", "pageBackup"))
        var again by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            if (!again) CompositionLocalProvider(dev.nostafobic.qefto.design.LocalToast provides dev.nostafobic.qefto.design.ToastState()) {
                QeftoTheme(look = QeftoLooks.Light) { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    YouCards(store, store.settings.value, null, null, Side.Media, {}, {}, {}, {}, {})
                } }
            } else QeftoApp(store, Incoming(), {}, Destination.Download)
        }
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Show the walks again").performScrollTo()
        compose.mainClock.autoAdvance = false
        pass(500)
        press("Show the walks again")
        act { again = true }
        pass(300)
        assertTrue(step("Step 1 of 3") && shows("Turn Qefto's sides"))
        assertTrue("floating tips stay seen", "pageBackup" in Tips.seen(context).value.orEmpty())
    }

    // --- The day's card ------------------------------------------------------------------------------------------------

    @Test fun theDaysCardComesWithoutAWaitAndClosesOnlyWithItsButtons() {
        context.getSharedPreferences("qefto.tips", 0).edit().putInt("launches", 1).commit()
        Tips.markSeen(context, "walk:Media")
        app(Destination.Download)
        val words = "Did you know Qefto can back up your files for you?"
        var came = -1
        for (frame in 0 until 60) { if (shows(words)) { came = frame; break }; Thread.sleep(5); pass(16) }
        assertTrue("the backup tip on the second start, at once: $came", came >= 0)
        pass(600)
        save(shot(), "371-tip-card")
        val at = box(words).center
        compose.onRoot().performTouchInput { down(at) }
        repeat(12) { compose.onRoot().performTouchInput { moveBy(Offset(60f, 0f)) }; pass(16) }
        compose.onRoot().performTouchInput { up() }
        pass(60_000)
        assertTrue("no swipe, no timer", shows(words))
        assertEquals("it hasn't moved", at, box(words).center)
        // It doesn't hold the page.
        tapOn(compose.onAllNodesWithContentDescription("Queue").fetchSemanticsNodes().first().boundsInRoot.center)
        pass(500)
        assertEquals(Destination.Queue.route, place())
        assertTrue(shows(words))
        press("Never show")
        pass(1_000)
        assertFalse(shows(words))
        assertTrue("backup" in Tips.book(context).never)
    }

    @Test fun aNotificationsTapGetsNoCard() {
        context.getSharedPreferences("qefto.tips", 0).edit().putInt("launches", 1).commit()
        Tips.markSeen(context, "walk:Media")
        act { incoming = Incoming(queue = true, event = 3) }
        app(Destination.Download)
        repeat(20) { Thread.sleep(5); pass(200) }
        assertFalse(shows("Back up your phone"))
    }
}

/** How a tip moves and looks ([Final371TipKit]). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class Final371TipLooksTest : Final371TipKit() {
    // --- The motion ----------------------------------------------------------------------------------------------------

    private val anchors = TipAnchors()
    private val grey = Color(0xFF808080)
    private var walk by mutableStateOf<TipWalk?>(null)
    private val two = TipWalk("walk:test", listOf(TipStep("a", "Storage at a glance", "How much of this phone is used and free."), TipStep("b", "Clean", "Finds exact duplicates and big files.")))

    /** A grey page with a card near the top and a pill low on the right. */
    private fun scene(look: QeftoLook = QeftoLooks.Cobalt, scale: Float = 1f) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = look) {
                CompositionLocalProvider(LocalTipAnchors provides anchors, LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    Box(Modifier.fillMaxSize().background(grey)) {
                        Box(Modifier.offset(24.dp, 120.dp).size(300.dp, 110.dp).tipAnchor("a", RoundedCornerShape(28.dp)))
                        Box(Modifier.align(Alignment.BottomEnd).padding(24.dp).size(96.dp, 56.dp).tipAnchor("b", RoundedCornerShape(50)))
                        TipLayer(anchors, walk, onWalk = { walk = it })
                    }
                }
            }
        }
        pass(100)
    }

    /** How dark the page is at ([x], [y]) dp: 0 as it is, 1 at the spotlight's full dim. */
    private fun dim(b: Bitmap, x: Float, y: Float): Float {
        val d = compose.activity.resources.displayMetrics.density
        return (128 - (b.getPixel((x * d).toInt(), (y * d).toInt()) and 255)) / (128f * dev.nostafobic.qefto.design.SPOTLIGHT_DIM)
    }

    /** Where the lit hole ends down the page (dp), in one column of it; null while there's none. */
    private fun lightAt(b: Bitmap, x: Float): Float? {
        val d = compose.activity.resources.displayMetrics.density
        val lit = (0 until b.height step 2).filter { apart(b.getPixel((x * d).toInt(), it), grey.toArgb()) <= 3 }
        return if (lit.isEmpty()) null else lit.last() / d
    }

    @Test fun itGrowsOutOfItsSpotSlidesToTheNextAndShrinksBack() {
        scene()
        act { walk = two }
        val dims = (0..24).map { pass(16); shot() }
        val fade = dims.map { dim(it, 380f, 60f) }
        assertTrue("the dim comes in over a dozen frames, never back: $fade", fade.first() < 0.35f && fade.last() > 0.99f && fade.zipWithNext { a, b -> b - a }.all { it >= -0.01f })
        dims.forEachIndexed { i, b -> if (i in listOf(3, 6, 10, 24)) save(b, "371-tip-grow-%02d".format(i)) }
        // The tip grows from its spot: its far end arrives last and nothing overshoots.
        fun low(b: Bitmap): Int { val d = compose.activity.resources.displayMetrics.density
            val x = (174 * d).toInt(); val dark = b.getPixel((380 * d).toInt(), (60 * d).toInt())
            return ((240 * d).toInt() until (500 * d).toInt()).lastOrNull { apart(b.getPixel(x, it), dark) > 24 } ?: 0 }
        val ends = dims.map(::low)
        assertTrue("it reaches further each frame: $ends", ends.last() > 0 && ends.max() <= ends.last() + 3)
        press("Next")
        val slide = (0..26).map { pass(16); shot() }
        slide.forEachIndexed { i, b -> if (i in listOf(2, 6, 12, 26)) save(b, "371-tip-slide-%02d".format(i)) }
        assertTrue("the dim stays between two steps: ${slide.map { dim(it, 380f, 60f) }}", slide.all { dim(it, 380f, 60f) > 0.99f })
        val path = slide.mapNotNull { lightAt(it, 318f) }
        assertTrue("the light slides down to the next spot: $path", path.size > 4 && path.zipWithNext { a, b -> b - a }.all { it >= -1f } && path.first() < 500f && path.last() > 850f)
        press("Got it")
        val out = (0..20).map { pass(16); shot() }
        out.forEachIndexed { i, b -> if (i in listOf(2, 6, 9)) save(b, "371-tip-out-%02d".format(i)) }
        val gone = out.map { dim(it, 380f, 60f) }
        assertTrue("the way out is drawn too: $gone", gone[1] > 0.5f && gone.last() < 0.01f && gone.zipWithNext { a, b -> a - b }.all { it >= -0.01f })
    }

    /** Between its last frame and the page answering there's no gap a second tap on Got it could fall through. */
    @Test fun aSecondTapOnGotItDoesntReachThePage() {
        var under = 0
        compose.mainClock.autoAdvance = false
        act { walk = TipWalk("p", listOf(two.steps.first())) }
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Cobalt) {
                CompositionLocalProvider(LocalTipAnchors provides anchors) {
                    Box(Modifier.fillMaxSize().background(grey)) {
                        Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { under++ } })
                        Box(Modifier.offset(24.dp, 120.dp).size(300.dp, 110.dp).tipAnchor("a", RoundedCornerShape(28.dp)))
                        TipLayer(anchors, walk, onWalk = { walk = it })
                    }
                }
            }
        }
        pass(700)
        val at = box("Got it").center
        tapOn(at)
        assertNull(walk)
        repeat(4) { compose.onRoot().performTouchInput { click(at) }; pass(32) }
        assertEquals("the double tap's second", 0, under)
        pass(300)
        tapOn(at)
        assertEquals("then the page answers", 1, under)
    }

    private fun litButton(look: QeftoLook, name: String) {
        scene(look)
        act { walk = TipWalk("p", listOf(two.steps.first())) }
        pass(700)
        val word = box("Got it")
        // In the button's pill, before its word.
        val x = (word.left + 14f).toInt(); val y = word.center.y.toInt()
        val rest = shot().getPixel(x, y)
        compose.onRoot().performTouchInput { click(Offset(width * 0.5f, height * 0.8f)) }
        val seen = (0..45).map { pass(16); shot() }
        val far = seen.map { apart(it.getPixel(x, y), rest) }
        assertTrue("$name: it lights up: $far", far.max() > 40)
        assertTrue("$name: and settles: $far", far.last() <= 2)
        assertNotNull("$name: nothing closed", walk)
        save(seen[far.indexOf(far.max())], "371-tip-lit-$name")
    }

    @Test fun aTapBesideItLightsUpGotItAtNight() = litButton(QeftoLooks.Cobalt, "cobalt")
    @Test fun aTapBesideItLightsUpGotItByDay() = litButton(QeftoLooks.Linen, "linen")
    @Test fun aTapBesideItLightsUpGotItInLight() = litButton(QeftoLooks.Light, "light")
    @Test fun aTapBesideItLightsUpGotItInDark() = litButton(QeftoLooks.Dark, "dark")

    @Test fun withoutAnimationsItJustAppearsAndStillLightsUp() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        try {
            scene()
            act { walk = two }
            pass(48)
            assertTrue("whole at once", dim(shot(), 380f, 60f) > 0.99f)
            val next = box("Next")
            pass(500)
            assertEquals("it doesn't move", next, box("Next"))
            val rest = shot().getPixel((next.left + 14f).toInt(), next.center.y.toInt())
            compose.onRoot().performTouchInput { click(Offset(width * 0.5f, height * 0.7f)) }
            pass(200)
            assertTrue(apart(shot().getPixel((next.left + 14f).toInt(), next.center.y.toInt()), rest) > 40)
            pass(600)
            assertTrue(apart(shot().getPixel((next.left + 14f).toInt(), next.center.y.toInt()), rest) <= 2)
            press("Next"); pass(500); press("Got it"); pass(48)
            assertTrue("gone at once", dim(shot(), 380f, 60f) < 0.01f)
        } finally { Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }
    }

    /** Only its buttons close it, so they're always on the screen: the largest text, a phone held sideways, a tall card. */
    @Test @Config(qualifiers = "w640dp-h320dp-land-xhdpi")
    fun itsButtonsAreAlwaysOnTheScreen() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Cobalt) {
                CompositionLocalProvider(LocalTipAnchors provides anchors, LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    Box(Modifier.fillMaxSize().background(grey)) {
                        Box(Modifier.offset(24.dp, 40.dp).fillMaxWidth(0.9f).height(240.dp).tipAnchor("a", RoundedCornerShape(28.dp)))
                        TipLayer(anchors, walk, onWalk = { walk = it })
                    }
                }
            }
        }
        act { walk = TipWalk("p", listOf(Tips.pages.first().step.copy(anchor = "a"), two.steps.first())) }
        pass(800)
        save(shot(), "371-tip-large-sideways")
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        listOf("Skip", "Next").forEach { assertTrue("$it: ${box(it)} in $root", box(it).height > 20f && box(it).bottom <= root.bottom && box(it).top >= root.top) }
        press("Next")
        assertEquals(1, walk?.at)
    }

    // --- 6: see-through ------------------------------------------------------------------------------------------------

    /** Black and white stripes under each floating card: none of them may show through at Basic. */
    @Test fun nothingShowsThroughATipAtBasic() {
        listOf(QeftoLooks.Light, QeftoLooks.Linen, QeftoLooks.Zest, QeftoLooks.Cobalt).let { looks ->
            var look by mutableStateOf(looks.first())
            QeftoEffects.set(EffectLevel.Basic)
            compose.setContent {
                QeftoTheme(look = look) {
                    Box(Modifier.fillMaxSize().drawBehind {
                        val w = 9.dp.toPx()
                        repeat((size.width / w).toInt() + 1) { drawRect(if (it % 2 == 0) Color.Black else Color.White, Offset(it * w, 0f), Size(w, size.height)) }
                    }) {
                        Column(Modifier.padding(24.dp)) {
                            TipCard(Tips.of("backup")!!, Tips.of("backup")!!.text, {}, {}, {})
                            Box(Modifier.padding(top = 24.dp).fillMaxWidth().height(64.dp).chromeGlass(RoundedCornerShape(50)))
                            SelectionBar(true, emptyList())
                        }
                    }
                }
            }
            looks.forEach { l ->
                compose.runOnIdle { look = l }
                compose.waitForIdle()
                val b = shot()
                save(b, "371-tip-basic-${l.key}")
                val d = compose.activity.resources.displayMetrics.density
                val card = compose.onNodeWithText(Tips.of("backup")!!.text).fetchSemanticsNode().boundsInRoot
                // A line of the card with no words on it, the bar's middle, the selection bar's.
                fun flat(what: String, y: Int, from: Int, to: Int) {
                    val row = (from until to).map { b.getPixel(it, y) }
                    assertTrue("${l.key} $what: ${row.toSet().size} colours, ${row.maxOf { apart(it, row.first()) }} apart", row.maxOf { apart(it, row.first()) } <= 2)
                }
                flat("card", (card.bottom + 6 * d).toInt(), (60 * d).toInt(), (180 * d).toInt())
                flat("bar", (card.bottom + (6 + 48 + 8 + 24 + 32) * d).toInt(), (80 * d).toInt(), (300 * d).toInt())
            }
        }
    }
}
