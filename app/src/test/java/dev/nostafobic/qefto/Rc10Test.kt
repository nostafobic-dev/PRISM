package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nostafobic.qefto.design.BackdropHost
import dev.nostafobic.qefto.design.BannerAction
import dev.nostafobic.qefto.design.GlassQuality
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.NOTICE_SIDE
import dev.nostafobic.qefto.design.NOTICE_UNDER_BAR
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.TopBanner
import dev.nostafobic.qefto.design.backdropUpper
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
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
 * rc10 (owner: "ColorOS-style Notification Refinement & Share Card Compaction", a ColorOS heads-up shot, the Hub and
 * Share screens and a screen recording): the notice card's stronger blur over the page and the top bar, its motion from
 * the recording (follows the finger, eases back, flies off on a flick or past 60 %), its shadow staying round while
 * swiped, the glow on a held button, and the Share tab's narrower incoming card.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc10Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    @After fun forget() { Sharing.reset() }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shoot(name: String): Bitmap {
        compose.waitForIdle()
        val window = context.window
        val root = window.decorView
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, picture, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        if (result != PixelCopy.SUCCESS) compose.runOnIdle { root.draw(Canvas(picture)) }
        save(picture, name)
        return picture
    }

    private enum class Scene { HubLight, FilesDark }

    /** Stand-ins for the owner's shots: QEFTO's light Hub page, and a dark file list with an orange folder. */
    @Composable
    private fun Page(scene: Scene) {
        when (scene) {
            Scene.HubLight -> Box(Modifier.fillMaxSize().background(Color(0xFFF2F1EE))) {
                Column(Modifier.statusBarsPadding().padding(start = 16.dp, top = 120.dp)) {
                    QeftoText("Hub", style = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold), color = Color(0xFF111111))
                    Box(Modifier.padding(top = 20.dp).size(379.dp, 160.dp).background(Color.White, RoundedCornerShape(24.dp)))
                }
            }
            Scene.FilesDark -> Box(Modifier.fillMaxSize().background(Color(0xFF141518))) {
                repeat(6) { i ->
                    Row(Modifier.statusBarsPadding().padding(top = (130 + i * 64).dp, start = 8.dp)) {
                        Box(Modifier.size(40.dp).background(Color(0xFFF2A51D), RoundedCornerShape(4.dp)))
                        QeftoText("QEFTO-2.0.0-rc$i-arm64-v8a-optimized.apk", Modifier.padding(start = 12.dp),
                            style = TextStyle(fontSize = 18.sp), color = Color.White)
                    }
                }
            }
        }
    }

    /** The top bar under the card, recorded for its blur as the shell records its own ([backdropUpper]). */
    @Composable
    private fun TopBar(scene: Scene) {
        val light = scene == Scene.HubLight
        Box(Modifier.fillMaxSize().backdropUpper()) {
            Box(Modifier.fillMaxWidth().statusBarsPadding().height(72.dp).background(if (light) Color(0xFFF2F1EE) else Color(0xFF2B3346)))
            Row(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 12.dp, end = 16.dp)) {
                Box(Modifier.size(48.dp).background(if (light) Color(0xFFE2E0DA) else Color(0xFF3A4255), RoundedCornerShape(50)))
                Box(Modifier.padding(start = 10.dp).size(48.dp).background(Color(0xFFC0221E), RoundedCornerShape(50)))
            }
        }
    }

    private var scene by mutableStateOf(Scene.FilesDark)
    private var call by mutableStateOf(false)
    private var shown by mutableStateOf(true)
    /** N-351: the notice's key; a new one is a new message taking the card's place. */
    private var noticeKey by mutableStateOf("install")
    private var later = 0
    private var installs = 0

    private fun setUp() {
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("dark"), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                BackdropHost(Modifier.fillMaxSize(), content = { Page(scene) }) {
                    TopBar(scene)
                    Column(Modifier.statusBarsPadding().padding(start = NOTICE_SIDE, end = NOTICE_SIDE, top = NOTICE_UNDER_BAR)) {
                        if (call) TopBanner("call", R.drawable.ic_download, "Pixel 8", "Sends 2 files", onLater = { later++ }, framed = false,
                            actions = listOf(BannerAction(R.drawable.ic_close, "Decline", danger = true) {},
                                BannerAction(R.drawable.ic_download, "Accept", primary = true) {}))
                        else TopBanner(if (shown) noticeKey else null, R.drawable.ic_download, "QEFTO", "Are you sure you want to install?", onLater = { later++ }, framed = false,
                            actions = listOf(BannerAction(R.drawable.ic_download, "Install") { installs++ }, BannerAction(R.drawable.ic_close, "Cancel") {}))
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun card(): DpRect = compose.onNodeWithText("QEFTO").getBoundsInRoot()

    private fun lum(b: Bitmap, x: Int, y: Int): Float {
        val c = b.getPixel(x.coerceIn(0, b.width - 1), y.coerceIn(0, b.height - 1))
        return (0.2126f * ((c shr 16) and 255) + 0.7152f * ((c shr 8) and 255) + 0.0722f * (c and 255))
    }

    private fun px(v: androidx.compose.ui.unit.Dp) = (v.value * context.resources.displayMetrics.density).toInt()

    private fun pictures(mode: String) {
        setUp()
        for (s in Scene.entries) { scene = s; shoot("rc10-card-$mode-${s.name}") }
    }

    @Test fun lookAtTheCardInLightMode() = pictures("light")

    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    @Test fun lookAtTheCardInDarkMode() = pictures("dark")

    /** The owner's Hub shot: the phone in dark mode over QEFTO's light page made white words on light grey. */
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    @Test fun theDarkCardStaysDarkEnoughOverALightPage() {
        setUp()
        scene = Scene.HubLight
        val picture = shoot("rc10-dark-over-light")
        val title = card()
        // The glass just right of the title, where nothing of the card's own is drawn.
        val glass = lum(picture, px(title.right + 12.dp), px((title.top + title.bottom) / 2))
        assertTrue("the glass behind the white words is dark enough to read them (was $glass)", glass < 135f)
    }

    /** The owner's Hub shot: a sharp-cornered shadow while the card was swiped, from the fade's offscreen layer. */
    @Test fun theShadowStaysRoundWhileSwiped() {
        scene = Scene.HubLight
        setUp()
        val rest = card()
        compose.onNodeWithText("QEFTO").performTouchInput { down(center); repeat(12) { moveBy(Offset(px(10.dp).toFloat(), 0f)) } }
        compose.mainClock.advanceTimeBy(100)
        val moved = card()
        // One to one once the finger has gone past Android's touch slop (where a drag starts).
        val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop / context.resources.displayMetrics.density
        assertEquals("the card follows the finger", 120f - slop, (moved.left - rest.left).value, 2f)
        val picture = shoot("rc10-card-held-aside")
        val box = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.CustomActions))
            .onFirst().getBoundsInRoot()
        // Just under the card's bottom edge the soft shadow still shows (a layer cut to the card's box would hide it)…
        val x = px(box.left + 40.dp)
        val under = lum(picture, x, px(box.bottom + 3.dp))
        val far = lum(picture, x, px(box.bottom + 30.dp))
        // …and round its corner it fades as it does beside the card, with no step where the card's box ends.
        val corner = lum(picture, px(box.left + 3.dp), px(box.bottom - 3.dp))
        val beside = lum(picture, px(box.left - 3.dp), px(box.bottom - 3.dp))
        println("rc10 shadow: under $under far $far corner $corner beside $beside")
        assertTrue("the shadow under the swiped card isn't cut off (under $under, far $far)", under < far - 4f)
        assertTrue("no sharp corner where the card's box ends (corner $corner, beside $beside)", abs(corner - beside) < 12f)
        compose.onNodeWithText("QEFTO").performTouchInput { up() }
    }

    /**
     * The owner's recording: the card drops in whole from above (rc10 then settled about 10 dp past its place and back,
     * as ColorOS's does). N-351 (the owner after rc9: "remove the bounce from notifications too"): it never goes past it.
     */
    @Test fun theCardDropsInAndStopsInItsPlace() {
        shown = false
        setUp()
        compose.mainClock.autoAdvance = false
        shown = true
        val tops = ArrayList<Float>()
        repeat(50) {
            compose.mainClock.advanceTimeBy(16)
            tops += compose.onAllNodesWithText("QEFTO").fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.top?.div(context.resources.displayMetrics.density) ?: Float.NaN
        }
        val rest = tops.last()
        val first = tops.first { !it.isNaN() }
        val deepest = tops.filter { !it.isNaN() }.max()
        println("rc10 entrance: " + tops.joinToString { "%.0f".format(it) })
        assertTrue("it starts above the screen (first $first)", first < 0f)
        assertTrue("it never goes past its place (deepest ${"%.1f".format(deepest)}, rest ${"%.1f".format(rest)})", deepest - rest < 0.5f)
        // And it only ever moves down, slowing into its place.
        val seen = tops.filter { !it.isNaN() }
        assertTrue("it only moves down: $seen", seen.zipWithNext().all { (a, b) -> b >= a - 0.05f })
        compose.mainClock.autoAdvance = true
    }

    /** N-351: a new message takes the card's place without rc4's small shrink and grow (to 98 % and back). */
    @Test fun aNewMessageDoesntPopTheCard() {
        setUp()
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(1_500)
        fun width() = compose.onAllNodesWithText("QEFTO").fetchSemanticsNodes().first().boundsInRoot.let { it.right - it.left }
        val rest = width()
        noticeKey = "install-again"
        repeat(20) {
            compose.mainClock.advanceTimeBy(16)
            assertEquals("frame $it: the card keeps its size", rest, width(), 0.3f)
        }
        compose.mainClock.autoAdvance = true
    }

    /** N-351: the task pop-up grows in and stops at its size (its 0.72-damped spring went past it). */
    @Test fun theTaskPopUpGrowsInWithoutOvershooting() {
        var visible by mutableStateOf(false)
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("dark")) {
                Box(Modifier.fillMaxSize()) {
                    dev.nostafobic.qefto.design.PopCard(visible, null, {}, "Copying") { QeftoText("Copying 3 files") }
                }
            }
        }
        compose.mainClock.autoAdvance = false
        visible = true
        val widths = ArrayList<Float>()
        repeat(40) {
            compose.mainClock.advanceTimeBy(16)
            compose.onAllNodesWithText("Copying 3 files").fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.let { widths += it.right - it.left }
        }
        val rest = widths.last()
        assertTrue("never wider than at rest (${widths.max()} vs $rest)", widths.max() <= rest + 0.3f)
        compose.mainClock.autoAdvance = true
    }

    @Test fun aSlowShortSwipeEasesBackAndAFlickPutsItAway() {
        setUp()
        val rest = card()
        // A third of the way, slowly: back where it was.
        compose.onNodeWithText("QEFTO").performTouchInput { swipe(center, center + Offset(px(120.dp).toFloat(), 0f), durationMillis = 900) }
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        assertEquals("a slow short swipe eases back", rest.left.value, card().left.value, 1f)
        assertEquals(0, later)
        // A quick flick of only a quarter: away, as ColorOS's goes.
        compose.onNodeWithText("QEFTO").performTouchInput { swipe(center, center + Offset(px(-95.dp).toFloat(), 0f), durationMillis = 60) }
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        assertEquals("a flick puts it away", 1, later)
    }

    @Test fun aSlowSwipePastSixtyPercentPutsItAway() {
        setUp()
        compose.onNodeWithText("QEFTO").performTouchInput {
            down(Offset(px(40.dp).toFloat(), center.y))
            repeat(30) { moveBy(Offset(px(9.dp).toFloat(), 0f), delayMillis = 50) }
            up()
        }
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()
        assertEquals("let go past 60 % of its width, it goes", 1, later)
    }

    /**
     * 2.1.0 buttons (N-340, owner: "remove the bubble effect from buttons and notifications entirely"): rc10's glow round a
     * held notice button is gone. Held, the pill tints inside itself; just outside it nothing changes; the tap still counts.
     */
    @Test fun aHeldButtonTintsWithoutAGlowAndTheTapStillCounts() {
        setUp()
        val pill = compose.onNodeWithText("Install").getBoundsInRoot()
        val idle = shoot("rc10-pill-idle")
        val install = compose.onNode(androidx.compose.ui.test.SemanticsMatcher("Install button") {
            it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label == "Install"
        })
        install.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(600)
        val held = shoot("rc10-pill-held")
        // Just outside the pill's top edge, over its middle: no glow.
        val x = px((pill.left + pill.right) / 2)
        val y = px(pill.top - 6.dp) - 2
        val before = lum(idle, x, y)
        val during = lum(held, x, y)
        assertTrue("no glow round a held button (idle $before, held $during)", abs(during - before) <= 1f)
        // Inside, under the word's left, the press tints it.
        val inX = px(pill.left) + 6
        val inY = px((pill.top + pill.bottom) / 2)
        assertTrue("the held pill tints (idle ${lum(idle, inX, inY)}, held ${lum(held, inX, inY)})", abs(lum(held, inX, inY) - lum(idle, inX, inY)) > 1f)
        install.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()
        assertEquals("the tap still counts", 1, installs)
    }

    private fun button(label: String) = compose.onNode(androidx.compose.ui.test.SemanticsMatcher("$label button") {
        it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label == label
    })

    /** Pictures of a held pill and a held call button on the dark card, partway round and all the way round. */
    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    @Test fun lookAtHeldButtonsInDarkMode() {
        setUp()
        button("Install").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(160)
        shoot("rc10-pill-held-dark-partway")
        compose.mainClock.advanceTimeBy(500)
        shoot("rc10-pill-held-dark")
        button("Install").performTouchInput { cancel() }
        call = true
        compose.mainClock.advanceTimeBy(800)
        button("Accept").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(600)
        shoot("rc10-call-held-dark")
        button("Accept").performTouchInput { cancel() }
    }

    @Suppress("UNCHECKED_CAST")
    private fun fill(name: String, value: Any?) {
        val field = Sharing::class.java.getDeclaredField(name).apply { isAccessible = true }
        (field.get(null) as MutableStateFlow<Any?>).value = value
    }

    /** The owner's Share shot: the incoming card sat as wide as the page; now it sits further in, centred. */
    @Test fun theIncomingCardIsCentredAndItsLongNameWraps() {
        fill("roomFlow", object : ShareRoom {
            override val me = "me"
            override suspend fun look(): RoomState = kotlinx.coroutines.awaitCancellation()
            override suspend fun offer(to: String, file: ShareFile) = ""
            override suspend fun upload(id: String, file: ShareFile, progress: (Long) -> Unit) {}
            override suspend fun answer(id: String, yes: Boolean) {}
            override suspend fun withdraw(id: String) {}
            override suspend fun fetch(id: String, into: File, progress: (Long) -> Unit) {}
            override suspend fun collected(id: String) {}
            override suspend fun clip(text: String) {}
        })
        val name = "2612102018297611CQYYAPAAU9EW-a-much-longer-name-than-usual-from-the-camera.pdf"
        fill("incomingFlow", listOf(Sharing.Incoming("1", name, "application/pdf", 77_000, "a", "Android device", Sharing.InPhase.Asking)))
        ShareNav.receive.value = true
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("dark")) { Box(Modifier.statusBarsPadding()) { ShareTab(go = {}) } }
        }
        compose.waitForIdle()
        shoot("rc10-share-incoming")
        val decline = compose.onNodeWithText("Decline").getBoundsInRoot()
        val accept = compose.onNodeWithText("Accept").getBoundsInRoot()
        val file = compose.onNodeWithText(name, useUnmergedTree = true).getBoundsInRoot()
        println("rc10 share: decline $decline accept $accept file $file")
        val screen = 411f
        assertEquals("centred", decline.left.value, screen - accept.right.value, 4f)
        // The page's 16 dp and the card's own 16 dp: as wide as every card since 2.1.1 (N-407; from rc10 until then 16 dp narrower on each side).
        assertEquals("the card reaches the page's edges", 32f, decline.left.value, 2f)
        assertTrue("both buttons fit side by side", accept.left > decline.right && accept.right.value <= screen - 32f + 1f)
        assertTrue("a long name wraps onto more lines inside the card", file.right <= accept.right + 1.dp && (file.bottom - file.top).value > 30f)
    }
}
