package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.View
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.SafePhase
import dev.nostafobic.qefto.cloud.startOver
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.ErrorNote
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassToastHost
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.ui.shell.QeftoPage
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.WarningNote
import dev.nostafobic.qefto.design.qeftoField
import dev.nostafobic.qefto.design.NoticeLight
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
import kotlin.math.sqrt

/**
 * beta80, from the owner's screenshots of beta79: buttons told apart by action without borders, toasts and error lines
 * in each theme's colours, Use PIN instead on the Safe, Forgot it? for the cloud, and Previous right after the time.
 * Pictures: app/build/screenshots/beta80-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta80Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** The window and any dialog windows over it, drawn into one picture (decorView.draw leaves dialogs out). */
    private fun shot(name: String): Bitmap {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle {
            val canvas = Canvas(bitmap)
            root.draw(canvas)
            val global = Class.forName("android.view.WindowManagerGlobal")
            val instance = global.getMethod("getInstance").invoke(null)
            @Suppress("UNCHECKED_CAST")
            val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(instance) as List<View>
            views.filter { it !== root && it.isShown && it.width > 0 }.forEach { view ->
                canvas.drawColor(android.graphics.Color.argb(90, 0, 0, 0))
                canvas.save()
                canvas.translate((root.width - view.width) / 2f, (root.height - view.height) / 2f)
                view.draw(canvas)
                canvas.restore()
            }
        }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun click(text: String) = compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick)

    private fun distance(a: Color, b: Color) =
        sqrt((a.red - b.red) * (a.red - b.red) + (a.green - b.green) * (a.green - b.green) + (a.blue - b.blue) * (a.blue - b.blue))

    @Test fun buttonsAreToldApartByWhatTheyDo() {
        var looks by mutableStateOf(listOf("light", "indigo"))
        compose.setContent {
            Row(Modifier.fillMaxSize()) {
                looks.forEach { key ->
                    QeftoTheme(look = QeftoLooks.of(key)) {
                        Column(Modifier.weight(1f).fillMaxHeight().background(QeftoColors.Background).padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            QeftoText(QeftoLooks.of(key).name, style = Qefto.type.headline)
                            GlassPanel {
                                GlassButton("Unlock", {}, Modifier.fillMaxWidth(), kind = ButtonKind.Primary)
                                GlassButton("Unlock", {}, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = false)
                                GlassButton("Copy", {}, icon = R.drawable.ic_copy)
                                GlassButton("Sign out", {}, icon = R.drawable.ic_close, kind = ButtonKind.Danger)
                                GlassButton("Phone keyboard", {}, icon = R.drawable.ic_edit, kind = ButtonKind.Chip)
                                GlassButton("Use PIN instead", {}, icon = R.drawable.ic_keypad, kind = ButtonKind.Chip)
                                GlassButton("Recovery key", {}, icon = R.drawable.ic_key, kind = ButtonKind.Link)
                                GlassButton("Read the full policy", {}, icon = R.drawable.ic_doc, kind = ButtonKind.Link)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    GlassButton("Cancel", {}, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
                                    GlassButton("Delete", {}, kind = ButtonKind.Danger)
                                }
                            }
                        }
                    }
                }
            }
        }
        shot("beta80-buttons-light-indigo")
        looks = listOf("dark", "cognac")
        shot("beta80-buttons-dark-cognac")
        assertEquals(4, compose.onAllNodesWithText("Unlock").fetchSemanticsNodes().size)
    }

    @Test fun toastsWearTheThemesCardColours() {
        val toast = ToastState()
        var key by mutableStateOf("indigo")
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(key)) {
                Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                    QeftoPage { GlassPanel { Note("A card, for comparison.") } }
                    GlassToastHost(toast, Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp))
                }
            }
        }
        val density = compose.activity.resources.displayMetrics.density
        for (look in listOf("indigo", "cognac", "light", "slate")) {
            key = look
            for ((error, text) in listOf(false to "No duplicates in your cloud", true to "That passphrase doesn't open the cloud")) {
                toast.show(text, error = error)
                compose.mainClock.advanceTimeBy(600)
                val bounds = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
                val picture = shot("beta80-toast-$look-${if (error) "error" else "done"}")
                val p = QeftoLooks.of(look).palette
                val pixel = Color(picture.getPixel((bounds.right + 5 * density).toInt(), bounds.center.y.toInt()))
                // rc7 (owner: "100% identical for every theme"): ColorOS 17's card colour, not the theme's.
                assertTrue("$look toast $pixel vs ${NoticeLight.card}", distance(pixel, NoticeLight.card) < 0.06f)
                toast.dismiss()
                compose.mainClock.advanceTimeBy(600)
            }
        }
    }

    @Test fun errorLinesCatchTheEyeInEveryTheme() {
        val looks = QeftoLooks.all
        compose.setContent {
            Column(Modifier.fillMaxSize()) {
                looks.chunked(2).forEach { pair ->
                    Row(Modifier.weight(1f)) {
                        pair.forEach { look ->
                            QeftoTheme(look = look) {
                                Column(Modifier.weight(1f).fillMaxHeight().background(QeftoColors.Background).padding(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    QeftoText(look.name, style = Qefto.type.caption, color = QeftoColors.Muted)
                                    ErrorNote("That phone number isn't valid.")
                                    WarningNote("Not encrypted: stored as it is.")
                                    Note("A normal note.")
                                }
                            }
                        }
                        if (pair.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        }
        shot("beta80-errors-every-theme")
        looks.forEach { look ->
            val p = look.palette
            // Apart from the theme's own text, so an error never reads as an ordinary line (Kiln's was near its bone ink).
            assertTrue("${look.name} fault vs ink", distance(p.fault, p.ink) > 0.3f)
        }
        assertEquals(looks.size, compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription,
            listOf("Error: That phone number isn't valid."))).fetchSemanticsNodes().size)
    }

    @Test fun theSafeOffersThePinPadOnAPhoneThatDoesntKnowIt() {
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("indigo")) {
                Box(Modifier.fillMaxSize().qeftoField(true)) { QeftoPage { SafeGate(Cloud.get(compose.activity), SafePhase.Locked()) } }
            }
        }
        compose.waitUntil(5_000) { shows("Enter the Safe's password") }
        shot("beta80-safe-password")
        click("Use PIN instead")
        compose.waitUntil(5_000) { shows("Enter the Safe's PIN") }
        assertTrue("the pad's keys", compose.onAllNodesWithText("5").fetchSemanticsNodes().isNotEmpty())
        shot("beta80-safe-pin")
        click("Use password instead")
        compose.waitUntil(5_000) { shows("Enter the Safe's password") }
    }

    @Test fun theCloudsForgotItWarnsTwiceAndWantsDelete() {
        val toast = ToastState()
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("indigo")) {
                CompositionLocalProvider(LocalToast provides toast) {
                    Box(Modifier.fillMaxSize().qeftoField(true)) { QeftoPage { UnlockStep(Cloud.get(compose.activity), "That passphrase doesn't open the cloud.") } }
                }
            }
        }
        shot("beta80-cloud-unlock")
        click("Forgot it?")
        compose.waitUntil(5_000) { shows("Forgot the passphrase?") }
        shot("beta80-cloud-forgot")
        click("Start over…")
        compose.waitUntil(5_000) { shows("Start over with a new cloud?") }
        val start = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Button)
            and SemanticsMatcher("Start over") { node ->
                node.config.contains(SemanticsProperties.Text) && node.config[SemanticsProperties.Text].any { text -> text.text == "Start over" }
            })
        start.assertIsNotEnabled()
        assertTrue(shows("Off: the QEFTO Cloud channel and everything in it is deleted"))
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ToggleableState)).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) { shows("renamed \"QEFTO Cloud (old)\"") }
        compose.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).onLast().performTextInput("DELET")
        start.assertIsNotEnabled()
        compose.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).onLast().performTextInput("E")
        start.assertIsEnabled()
        shot("beta80-cloud-start-over")
        // Not from anywhere but the unlock page: nothing is deleted.
        var answer: String? = null
        Cloud.get(compose.activity).startOver(keepOld = false) { answer = it }
        assertEquals("Open the cloud's unlock page first.", answer)
    }

    /** 2.1.0 rc3 list, part 2 (owner's item 12): Previous and Next took the ±10 s buttons' place, beside play/pause. */
    @Test fun previousAndNextSitBesidePlay() {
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
        compose.setContent {
            QeftoTheme(dark = true) {
                PlayerUi(PlayerView("Lecture 04", playing = false, video = true, index = 1, queue = queue), clock, actions, null, null, false, { null }) { modifier ->
                    Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF1B3B6F), Color(0xFF6A2C70)))))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        fun bounds(label: String) = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf(label)))
            .fetchSemanticsNodes().maxBy { it.boundsInRoot.top }.boundsInRoot
        val time = compose.onNodeWithText("3:34").fetchSemanticsNode().boundsInRoot
        val previous = bounds("Previous")
        val next = bounds("Next")
        val play = bounds("Play")
        val density = compose.activity.resources.displayMetrics.density
        assertTrue("previous ${previous.right} left of play ${play.left}", previous.right <= play.left && play.left - previous.right < 48 * density)
        assertTrue("next ${next.left} right of play ${play.right}", next.left >= play.right && next.left - play.right < 48 * density)
        assertTrue(abs(previous.center.y - play.center.y) < 2 * density && abs(next.center.y - play.center.y) < 2 * density)
        assertEquals("play/pause in the middle", (previous.center.x + next.center.x) / 2, play.center.x, 2 * density)
        // The time's row no longer has them, nor the speed button.
        assertTrue("well above the time", previous.bottom < time.top)
        assertTrue(compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription))
            .fetchSemanticsNodes().none { it.config[SemanticsProperties.ContentDescription].any { d -> d.startsWith("Playback speed") } })
        shot("beta80-player-previous")
    }
}
