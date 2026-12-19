package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.Textures
import dev.nostafobic.qefto.design.qeftoBackdrop
import dev.nostafobic.qefto.design.toneCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * 2.1.0 design, part 2 (the owner's answers of 2026-12-19, N-326: N2 "remove the glows and the sheen", N3 "the texture
 * off at night", finer and fainter by day). Every theme's page is its own colour and holds still; the home card has no
 * accent glow; a song without a cover shows the theme's own card, not a pink-to-green gradient; the night themes have
 * no texture and the day themes' weave is finer and half as strong. Pictures: app/build/screenshots/design2-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Design2Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val night = listOf("dark", "obsidian", "velvet", "tide", "aurora", "indigo", "cognac", "slate")
    private val day = listOf("light", "crema", "linen", "matcha", "zest", "murano", "pitlane", "gallery")

    private fun shot(name: String): Bitmap {
        // A theme set just before: let its change reach the recomposer before the clock moves, or the frame shows the old one.
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    private fun near(pixel: Int, color: Int, by: Int) =
        abs(android.graphics.Color.red(pixel) - android.graphics.Color.red(color)) <= by &&
            abs(android.graphics.Color.green(pixel) - android.graphics.Color.green(color)) <= by &&
            abs(android.graphics.Color.blue(pixel) - android.graphics.Color.blue(color)) <= by

    /** Mean of red + green + blue over a square of [r] px around ([x], [y]). */
    private fun mean(b: Bitmap, x: Int, y: Int, r: Int = 12): Double {
        var sum = 0.0; var n = 0
        for (yy in y - r..y + r) for (xx in x - r..x + r) {
            val c = b.getPixel(xx, yy)
            sum += android.graphics.Color.red(c) + android.graphics.Color.green(c) + android.graphics.Color.blue(c); n++
        }
        return sum / n
    }

    // ---- N2: no glows, no sheen, a still page -------------------------------------------------------------------

    /** Every night theme's page: its own colour from corner to corner (no glow, no sheen, no texture), and still. */
    @Test fun theNightPagesArePlainAndStill() {
        var name by mutableStateOf("dark")
        compose.mainClock.autoAdvance = false
        compose.setContent { key(name) { QeftoTheme(look = QeftoLooks.of(name)) { Box(Modifier.fillMaxSize().qeftoBackdrop()) } } }
        for (k in night) {
            compose.runOnIdle { name = k }
            val first = shot("design2-page-$k")
            val page = QeftoLooks.of(k).palette.background.toArgb()
            var off = 0
            for (y in 0 until first.height step 17) for (x in 0 until first.width step 13) if (!near(first.getPixel(x, y), page, 1)) off++
            assertEquals("$k: the page is one colour, ${Integer.toHexString(page)}", 0, off)
            // Half a minute on (the silk's loops were 41, 67 and 83 s): nothing has moved.
            compose.mainClock.advanceTimeBy(30_000)
            val later = shot("design2-page-$k-later")
            assertTrue("$k: still", first.sameAs(later))
        }
    }

    /** A day page keeps its weave and still holds still: nothing on it moves with time. */
    @Test fun aDayPageHoldsStill() {
        Textures.load(RuntimeEnvironment.getApplication(), "linen")
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoTheme(look = QeftoLooks.of("linen")) { Box(Modifier.fillMaxSize().qeftoBackdrop()) } }
        val first = shot("design2-page-linen")
        compose.mainClock.advanceTimeBy(30_000)
        assertTrue("Linen's page is still", first.sameAs(shot("design2-page-linen-later")))
        // Its weave is there: not one colour.
        val page = QeftoLooks.of("linen").palette.background.toArgb()
        var off = 0
        for (y in 0 until first.height step 17) for (x in 0 until first.width step 13) if (!near(first.getPixel(x, y), page, 1)) off++
        assertTrue("Linen keeps a weave ($off)", off > 100)
    }

    /** The home card is one tone: no glow of the accent behind its big number (it sat at 22 % across, 42 % down). */
    @Test fun theHomeCardHasNoGlow() {
        var name by mutableStateOf("tide")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            key(name) {
                QeftoTheme(look = QeftoLooks.of(name)) {
                    Box(Modifier.fillMaxSize().qeftoBackdrop().padding(top = 120.dp, start = 16.dp, end = 16.dp)) {
                        Box(Modifier.fillMaxWidth().height(240.dp).testTag("card").toneCard(RoundedCornerShape(QeftoRadius.card)))
                    }
                }
            }
        }
        for (k in listOf("tide", "cognac", "dark", "velvet", "light", "crema", "matcha")) {
            compose.runOnIdle { name = k }
            val b = shot("design2-homecard-$k")
            val box = compose.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot
            val y = (box.top + box.height * 0.42f).toInt()
            val glow = mean(b, (box.left + box.width * 0.22f).toInt(), y)
            val away = mean(b, (box.left + box.width * 0.85f).toInt(), y)
            // Night: exactly one fill; day: the same weave on both sides, so the means agree within a hair.
            val by = if (QeftoLooks.of(k).dark) 1.0 else 4.0
            assertTrue("$k: no glow at the number ($glow vs $away)", abs(glow - away) <= by)
        }
    }

    // ---- The player: a song without a cover ------------------------------------------------------------------------

    private val actions = object : PlayerActions {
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

    /**
     * No cover: the page stays the theme's colour (it lit up in a fixed violet) and the cover's place is the theme's own
     * card (it was a pink, violet, blue and green gradient).
     */
    @Test fun aSongWithoutACoverIsPlain() {
        val queue = listOf("Midnight drive.m4a", "Neon rain.opus").mapIndexed { i, n -> QueueEntry(Uri.parse("content://media/$i"), n) }
        val clock = PlayerClock().apply { position = 83_000; duration = 214_000 }
        var name by mutableStateOf("tide")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            key(name) {
                QeftoTheme(look = QeftoLooks.of(name)) {
                    PlayerUi(PlayerView("Neon rain", playing = false, index = 1, queue = queue), clock, actions, null, null, false, { null }) { m ->
                        Box(m.background(Color.Black))
                    }
                }
            }
        }
        for (k in listOf("tide", "light", "dark", "cognac")) {
            compose.runOnIdle { name = k }
            val b = shot("design2-player-nocover-$k")
            val p = QeftoLooks.of(k).palette
            // Where the cover's light was brightest (28 % across, 16 % down) and down the left margin: the page's colour.
            for ((fx, fy) in listOf(0.28f to 0.08f, 0.03f to 0.3f, 0.03f to 0.6f, 0.97f to 0.85f)) {
                val pixel = b.getPixel((b.width * fx).toInt(), (b.height * fy).toInt())
                assertTrue("$k: no glow at $fx, $fy (${Integer.toHexString(pixel)})", near(pixel, p.background.toArgb(), 2))
            }
            // The cover's place: a large patch of the theme's card colour in the middle of the screen.
            var card = 0; var all = 0
            for (y in (b.height * 0.2f).toInt() until (b.height * 0.55f).toInt() step 9) for (x in (b.width * 0.15f).toInt() until (b.width * 0.85f).toInt() step 9) {
                all++; if (near(b.getPixel(x, y), p.surface.toArgb(), 3)) card++
            }
            assertTrue("$k: the cover's place is the theme's card ($card of $all)", card > all / 3)
        }
    }

    // ---- N3: no texture at night, finer and fainter by day -----------------------------------------------------------

    @Test fun noTextureAtNightAFinerFainterOneByDay() {
        night.forEach { assertNull("$it has no texture", Textures.of(it)) }
        // rc22's strengths (N-290), halved.
        val rc22 = mapOf("light" to (0.71f to 0.11f), "crema" to (0.64f to 0.10f), "linen" to (0.70f to 0.11f), "matcha" to (0.67f to 0.11f),
            "zest" to (0.62f to 0.09f), "murano" to (0.44f to 0.07f), "pitlane" to (0.50f to 0.07f), "gallery" to (0.55f to 0.09f))
        assertEquals(day.toSet(), rc22.keys)
        day.forEach { k ->
            val t = assertNotNullAnd(Textures.of(k), k)
            val (light, shade) = rc22.getValue(k)
            assertEquals("$k light, half rc22's", light / 2, t.light, 0.006f)
            assertEquals("$k shade, half rc22's", shade / 2, t.shade, 0.006f)
            assertEquals("$k tile size", 360, t.tileDp)
        }
        // The weave is finer: the threads repeat every ~6.1 px of the 1024 px tile (168 threads), where rc22's every 9.1.
        val overlay = Textures.overlayBitmap(RuntimeEnvironment.getApplication(), "light")!!
        val w = overlay.width; val h = overlay.height
        val profile = DoubleArray(w)
        for (y in 0 until h step 2) for (x in 0 until w) {
            val c = overlay.getPixel(x, y)
            val a = (c ushr 24).toDouble()
            profile[x] += if ((c and 0xFFFFFF) == 0) -a else a
        }
        val m = profile.average()
        fun corr(lag: Int) = (0 until w).sumOf { (profile[it] - m) * (profile[(it + lag) % w] - m) }
        val best = (4..14).maxBy { corr(it) }
        assertTrue("a thread every $best px (168 threads: 6.1)", best in 5..7)
    }

    private fun <T> assertNotNullAnd(value: T?, what: String): T { assertNotNull(what, value); return value!! }

    /** The hub's pages follow: no glows behind a theme's page, and no texture on a night theme's. */
    @Test fun theHubPagesFollow() {
        val rules = File("src/main/assets/hub/themed.css").readText()
        assertTrue(rules.contains("body:before,.field{background:none}"))
        assertFalse("no colour glows behind the page", Regex("body:before,\\.field\\{background:\\s*radial-gradient").containsMatchIn(rules))
        assertFalse(WebThemes.css(QeftoLooks.of("cognac"), rules).contains("--texture:"))
        assertTrue(WebThemes.css(QeftoLooks.of("crema"), rules).contains("--texture:url(\"/texture/crema.webp\")"))
    }

    /** Before/after pictures: the Cloud home in every night theme and three day ones, as the app draws it. */
    @Test fun theCloudHomeAfterPartTwo() {
        var name by mutableStateOf("light")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            key(name) {
                QeftoTheme(look = QeftoLooks.of(name)) {
                    Box(Modifier.fillMaxSize().qeftoBackdrop()) {
                        CloudHomeContent("@you", 497, 12, "21.8 GB", mapOf("photos" to (339 to 327_000_000L), "videos" to (58 to 10_000_000_000L),
                            "audio" to (24 to 482_000_000L), "documents" to (76 to 11_000_000_000L)), emptyList(), {}, {}, {}, {})
                    }
                }
            }
        }
        for (k in night + listOf("light", "crema", "matcha")) {
            Textures.load(RuntimeEnvironment.getApplication(), k)
            compose.runOnIdle { name = k }
            compose.waitForIdle()
            shot("design2-cloud-$k")
        }
    }
}
