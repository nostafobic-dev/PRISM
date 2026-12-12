package dev.nostafobic.prism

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nostafobic.prism.design.BackdropHost
import dev.nostafobic.prism.design.BannerAction
import dev.nostafobic.prism.design.GlassQuality
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.GlassToastHost
import dev.nostafobic.prism.design.NOTICE_SIDE
import dev.nostafobic.prism.design.NOTICE_UNDER_BAR
import dev.nostafobic.prism.design.NoticeDark
import dev.nostafobic.prism.design.NoticeLight
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.design.TopBanner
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

/**
 * rc9 (owner: "recreate the ColorOS 17 notification UI … as faithfully as technically possible", with three
 * screenshots): the notice card measured from them. Its sizes, its pills, its arrow, and pictures of it over a dark
 * page (like the Telegram shot), a black page with teal type (WhatsApp) and a light photo (the call), with live blur
 * where the test machine can draw it, in the phone's light and dark modes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc9Test {
    // Pictures drawn by Android's hardware renderer where Robolectric has it, so live blur (a render effect) shows.
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private enum class Scene { DarkPage, BlackTeal, LightPhoto }

    /** Stand-ins for what lay behind the card in the owner's shots. */
    @Composable
    private fun Behind(scene: Scene) {
        when (scene) {
            Scene.DarkPage -> Box(Modifier.fillMaxSize().background(Color(0xFF18191A))) {
                Column(Modifier.statusBarsPadding().padding(start = 24.dp, top = 22.dp)) {
                    PrismText("Agent Hunter", style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold), color = Color.White)
                    PrismText("2 Dec · Public", style = TextStyle(fontSize = 14.sp), color = Color(0xFFB0B3B8))
                }
                Box(Modifier.statusBarsPadding().padding(top = 108.dp).offset(x = 60.dp).size(260.dp, 44.dp)
                    .background(Color(0xFF8FE36A), RoundedCornerShape(50)))
                Box(Modifier.statusBarsPadding().padding(top = 176.dp).offset(x = 40.dp).size(110.dp)
                    .background(Color(0xFF1F2A1F), RoundedCornerShape(26.dp)))
            }
            Scene.BlackTeal -> Box(Modifier.fillMaxSize().background(Color.Black)) {
                Column(Modifier.statusBarsPadding().padding(start = 8.dp, top = 6.dp)) {
                    PrismText("All New Lock Screen", style = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Bold), color = Color(0xFF7FB3BB))
                    PrismText("of ColorOS 16", style = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Bold), color = Color(0xFF7FB3BB),
                        modifier = Modifier.padding(start = 40.dp, top = 40.dp))
                }
            }
            Scene.LightPhoto -> Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(70.dp).background(Color.Black))
                Row(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFD9D6CE), Color(0xFFC4C0B6))))) {
                    repeat(14) { i -> Box(Modifier.width(29.4.dp).fillMaxHeight().background(if (i % 2 == 0) Color(0x14000000) else Color(0x18FFFFFF))) }
                }
            }
        }
    }

    private var scene by mutableStateOf(Scene.DarkPage)
    private var which by mutableStateOf(0)

    private fun setUp() {
        compose.setContent {
            PrismTheme(look = PrismLooks.of("dark"), glass = GlassStyle(quality = GlassQuality.Backdrop)) {
                BackdropHost(Modifier.fillMaxSize(), content = { Behind(scene) }) {
                    Column(Modifier.statusBarsPadding().padding(start = NOTICE_SIDE, end = NOTICE_SIDE, top = NOTICE_UNDER_BAR)) {
                        when (which) {
                            0 -> TopBanner("tg", R.drawable.ic_share, "Evolution X - Updates", "#EvolutionX 12.5 | 2026/12/11 · builds for 40 phones",
                                onLater = {}, framed = false, actions = listOf(BannerAction(R.drawable.ic_check, "Mark as read") {}))
                            1 -> TopBanner("wa", R.drawable.ic_share, "ChatGPT, Claude, Cursor and the team", "IT Mart: 5 jon hole paben sir",
                                onLater = {}, framed = false, actions = listOf(BannerAction(R.drawable.ic_share, "Reply") {},
                                    BannerAction(R.drawable.ic_check, "Mark as read") {}, BannerAction(R.drawable.ic_close, "Mute") {}))
                            else -> TopBanner("call", R.drawable.ic_download, "Pixel 8", "Sends 2 files", onLater = {}, framed = false,
                                actions = listOf(BannerAction(R.drawable.ic_close, "Decline", danger = true) {},
                                    BannerAction(R.drawable.ic_download, "Accept", primary = true) {}))
                        }
                    }
                }
            }
        }
    }

    private fun shoot(name: String): Bitmap {
        compose.waitForIdle()
        // Android's PixelCopy (drawn by the hardware renderer under Robolectric's hardware mode, render effects
        // included); the view's own software drawing if that fails.
        val window = context.window
        val root = window.decorView
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, picture, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        println("rc9 $name: hardware accelerated ${root.isHardwareAccelerated}, PixelCopy $result")
        if (result != PixelCopy.SUCCESS) compose.runOnIdle { root.draw(Canvas(picture)) }
        save(picture, name)
        return picture
    }

    private fun pictures(mode: String) {
        setUp()
        for ((s, w) in listOf(Scene.DarkPage to 0, Scene.BlackTeal to 1, Scene.LightPhoto to 2, Scene.LightPhoto to 1, Scene.DarkPage to 2)) {
            scene = s; which = w
            shoot("rc9-card-$mode-${s.name}-$w")
        }
    }

    @Test fun lookAtTheCardInLightMode() = pictures("light")

    @Config(qualifiers = "w411dp-h891dp-night-xxhdpi")
    @Test fun lookAtTheCardInDarkMode() = pictures("dark")

    @Test fun theCardKeepsColorOssProportions() {
        setUp()
        compose.waitForIdle()
        val title = compose.onNodeWithText("Evolution X - Updates").getBoundsInRoot()
        val text = compose.onNodeWithText("#EvolutionX", substring = true).getBoundsInRoot()
        val pill = compose.onNodeWithText("Mark as read").getBoundsInRoot()
        val time = compose.onNodeWithText("Just now").getBoundsInRoot()
        assertEquals("one line of title", 19f, (title.bottom - title.top).value, 1.5f)
        assertEquals("one line of message, cut short", 18f, (text.bottom - text.top).value, 1.5f)
        assertEquals("the pill is ColorOS's height", 31f, (pill.bottom - pill.top).value, 1f)
        assertTrue("the pill is as wide as its word", (pill.right - pill.left).value < 140f)
        assertTrue("the time sits on the title's line", time.top >= title.top && time.bottom <= title.bottom + 1.dp)
        compose.onNode(clickLabel("Show more")).assertExists()
        compose.onNode(clickLabel("Show more")).performClick()
        compose.waitForIdle()
        assertTrue("the arrow opens the whole message", compose.onNodeWithText("#EvolutionX", substring = true).getBoundsInRoot().let { it.bottom - it.top } > 30.dp)
        compose.onNode(clickLabel("Show less")).assertExists()

        which = 1
        compose.waitForIdle()
        val reply = compose.onNodeWithText("Reply").getBoundsInRoot()
        val read = compose.onNodeWithText("Mark as read").getBoundsInRoot()
        val mute = compose.onNodeWithText("Mute").getBoundsInRoot()
        compose.onNode(clickLabel("Show more")).assertExists() // the long title is cut short
        assertTrue("pills fit their words", (reply.right - reply.left) < (read.right - read.left))
        assertEquals("the same gap between pills", (read.left - reply.right).value, (mute.left - read.right).value, 0.5f)
        assertEquals("pills on one line", reply.top.value, mute.top.value, 0.5f)
    }

    private fun clickLabel(label: String) = SemanticsMatcher("tap to $label") { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }

    @Test fun theGlassIsSeeThroughNotAFlatGrey() {
        // ColorOS's wash: 58 % white (50 % grey in dark mode) over the blurred app (the owner's shots: a mid grey over a dark page in light
        // mode); the solid card is only for phones without live blur.
        assertEquals(0.58f, NoticeLight.glass.alpha, 0.01f)
        assertEquals(0.5f, NoticeDark.glass.alpha, 0.01f)
        assertEquals(1f, NoticeLight.card.alpha, 0f)
    }
}
