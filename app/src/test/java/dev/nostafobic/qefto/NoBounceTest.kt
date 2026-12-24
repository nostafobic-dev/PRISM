package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.MotionStyle
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SentFx
import dev.nostafobic.qefto.design.rememberSentFx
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
 * N-354 (STATUS › Bucket list 7, the owner's "no bounce anywhere" before 2.1.0): every spring settles without
 * overshoot, Playful and Electric are retired, the grow-then-settle pops are gone, and send-like buttons answer with the
 * sweep and a check with "Sent". Pictures: app/build/screenshots/sent-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class NoBounceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun everyMotionStyleSettlesWithoutOvershoot() {
        assertEquals(listOf(MotionStyle.Classic, MotionStyle.Calm, MotionStyle.Crisp), MotionStyle.entries.toList())
        MotionStyle.entries.forEach { m ->
            listOf(m.releaseDamping, m.entranceDamping, m.popDamping, m.pageDamping, m.tabDamping).forEach {
                assertEquals("${m.label}'s springs are critically damped", 1f, it, 0f)
            }
        }
        // A saved retired style lands on the nearest one left.
        assertEquals(MotionStyle.Classic, MotionStyle.of("playful"))
        assertEquals(MotionStyle.Crisp, MotionStyle.of("electric"))
        assertEquals(MotionStyle.Classic, MotionStyle.of(null))
        assertEquals(MotionStyle.Calm, MotionStyle.of("calm"))
    }

    @Test fun noSpringInTheAppOvershoots() {
        // Like Rc8Test's px scan of the hub pages: a damping under 1, a Compose "Bouncy" preset or a snapTo(1.x) pop
        // anywhere in the app's code fails, with where it is.
        val root = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val bad = Regex("""dampingRatio\s*=\s*0\.|DampingRatio\w*Bouncy|snapTo\(1\.[0-9]""")
        val found = root.walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            file.readLines().mapIndexedNotNull { i, line ->
                if (bad.containsMatchIn(line)) "${file.relativeTo(root)}:${i + 1}: ${line.trim().take(120)}" else null
            }
        }.toList()
        assertTrue("springs that overshoot:\n" + found.joinToString("\n"), found.isEmpty())
    }

    @Test fun theRedMarkHoldsStillOnceItHasArrived() {
        val alerts = File(main, "design/Alerts.kt").readText()
        val badge = alerts.substringAfter("fun CriticalBadge(").substringBefore("\n}\n")
        assertTrue("no endless halo", "rememberInfiniteTransition" !in badge && "infiniteRepeatable" !in badge)
    }

    private val main get() = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }.resolve("dev/nostafobic/qefto")

    @Test fun theTabBarsGlideWithoutPopOrSplash() {
        val glass = File(main, "design/GlassTabBar.kt").readText()
        assertTrue("the Glass icon's pop is gone", "POP_GROW" !in glass && "bounce.animateTo" !in glass)
        val meniscus = File(main, "design/MeniscusTabBar.kt").readText()
        listOf("LAND_MS", "splash(", "ripple(", "drop.land").forEach { assertTrue("the Meniscus landing is gone ($it)", it !in meniscus) }
        assertTrue("the ball still trails its tail", "dropTail(" in meniscus && "drop.stretch(" in meniscus)
        assertTrue("the ball's icon no longer pops from 30 %", "initialScale = 0.3f" !in meniscus)
    }

    @Test fun onlySendLikeButtonsSweepAndTheSheetsWaitForIt() {
        // The card-wide success sweeps are gone (pairing, Broadcast, Download keep the buzz: fx.confirm()).
        val sweeps = main.walkTopDown().filter { it.extension == "kt" && it.name != "QeftoFx.kt" }
            .filter { "fx.success()" in it.readText() }.map { it.name }.toList()
        assertTrue("success sweeps outside a send-like button: $sweeps", sweeps.isEmpty())
        mapOf("HubSendActivity.kt" to "rememberSentFx(\"Sent\")", "ShareActivity.kt" to "rememberSentFx(\"Queued\")",
            "HubScreen.kt" to "rememberSentFx(\"Sent\")", "ShareScreen.kt" to "rememberSentFx(\"Sent\")").forEach { (file, made) ->
            val code = File(main, file).inEnglish()
            assertTrue("$file makes its button's SentFx", made in code && "sent = " in code)
        }
        // The share sheets stay open until the sweep and the check have played (rc11 closed them at once).
        listOf("HubSendActivity.kt", "ShareActivity.kt").forEach { file ->
            assertTrue("$file waits", "SENT_SHEET_MS" in File(main, file).readText())
        }
    }

    private fun shot(name: String?, advance: Long): Bitmap {
        compose.mainClock.advanceTimeBy(advance)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        if (name != null) {
            val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
            File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return bitmap
    }

    /** How far apart two colours are, the largest of their channels' differences. */
    private fun apart(a: Int, b: Int) = maxOf(abs(android.graphics.Color.red(a) - android.graphics.Color.red(b)),
        abs(android.graphics.Color.green(a) - android.graphics.Color.green(b)), abs(android.graphics.Color.blue(a) - android.graphics.Color.blue(b)))

    @Test fun aSentButtonSweepsAndShowsTheCheckInEveryTheme() {
        compose.mainClock.autoAdvance = false
        val buttons = mutableMapOf<String, SentFx>()
        compose.setContent {
            Column(Modifier.fillMaxSize()) {
                QeftoLooks.all.forEach { look ->
                    QeftoTheme(look = look) {
                        val sent = rememberSentFx("Sent")
                        buttons[look.key] = sent
                        Row(Modifier.fillMaxWidth().weight(1f).background(QeftoColors.Background).padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            QeftoText(look.name, Modifier.width(80.dp))
                            GlassButton("Send to devices", {}, Modifier.width(260.dp).testTag("send-${look.key}"), kind = ButtonKind.Primary, sent = sent)
                        }
                    }
                }
            }
        }
        val before = shot("sent-0-before", 400)
        compose.runOnIdle { buttons.values.forEach { it.sent() } }
        val sweep = shot("sent-1-sweep", 200)
        shot("sent-2-check", 600)
        // Both words stay laid out (the button keeps its width); only the one shown is read out, and it can't be sent twice.
        QeftoLooks.all.forEach { look ->
            compose.onNodeWithTag("send-${look.key}").assert(hasText("Sent")).assert(hasText("Send to devices").not())
        }
        compose.onNodeWithTag("send-light").assertIsNotEnabled()
        // Every theme's button shows the sweep clearly: somewhere inside the pill, mid-sweep, it moved well off its colour.
        val reads = QeftoLooks.all.associate { look ->
            val b = compose.onNodeWithTag("send-${look.key}").fetchSemanticsNode().boundsInRoot
            // 14 dp under the middle: inside the 40 dp pill, below the words.
            val y = b.center.y.toInt() + (14 * compose.activity.resources.displayMetrics.density).toInt()
            look.name to (b.left.toInt() + 20 until b.right.toInt() - 20 step 4).maxOf { x -> apart(before.getPixel(x, y), sweep.getPixel(x, y)) }
        }
        println("sweep: $reads")
        reads.forEach { (name, most) -> assertTrue("$name: the sweep reads ($reads)", most >= 24) }
        // And after its 1.5 s it's Send again, tappable.
        shot("sent-3-after", 1_200)
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onNodeWithTag("send-light").assert(hasText("Send to devices")).assert(hasText("Sent").not()).assertIsEnabled()
    }
}
