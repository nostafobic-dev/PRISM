package dev.nostafobic.qefto

import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.Textures
import dev.nostafobic.qefto.design.rememberLook
import dev.nostafobic.qefto.ui.shell.Side
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import kotlin.math.abs

/**
 * 2.1.0 rc3 list, part 6 (the owner's item 13's grow, Q8's "remove the day themes Crema and Gallery entirely, icons too",
 * and "yes, add Show the walks again"; N-338). Crema and Gallery are gone: a phone that wore one opens in Light, with
 * Light's icon. You → Tips → Show the walks again brings back each side's first-visit walk. Picking a theme in You → Themes
 * lifts its card to the middle of the screen and opens it into the new theme over a picture of the old one, then You
 * comes back where it was. Pictures: rc3list6-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc3List6Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val context get() = compose.activity

    @Before fun fresh() {
        context.getSharedPreferences("qefto.tips", 0).edit().clear().commit()
        Tips.forget()
    }

    @After fun back() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        GrabStore.get(context).setPreferences { it.copy(theme = "system", dayLook = "light", nightLook = "dark") }
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shot(): Bitmap {
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun near(a: Int, b: Int, by: Int = 6) =
        listOf(16, 8, 0).all { s -> abs(((a shr s) and 255) - ((b shr s) and 255)) <= by }

    // ---- Crema and Gallery ----------------------------------------------------------------------------------------

    @Test fun cremaAndGalleryAreGoneAndOpenAsLightWithLightsIcon() {
        assertEquals(listOf("light", "linen", "matcha", "zest", "murano", "pitlane"), QeftoLooks.light.map { it.key })
        val pm = context.packageManager
        listOf("crema" to "Crema", "gallery" to "Gallery").forEach { (key, name) ->
            assertEquals(key, QeftoLooks.Light, QeftoLooks.of(key))
            assertEquals(key, "light", QeftoLooks.kept(key, "dark"))
            assertFalse("$key has no icon", key in AppIcons.keys || key in AppIcons.tiles || key in AppIcons.marks)
            assertNull("$key has no texture", Textures.of(key))
            assertEquals("$key's opening is Light's", IntroStyle.Light, IntroStyle.of(QeftoLooks.of(key)))
            assertEquals("its icon is gone", 0, context.resources.getIdentifier("ic_qefto_$key", "mipmap", context.packageName))
            // Its launcher entry stays in the manifest, off, with Light's icon, so a phone wearing it keeps QEFTO.
            val alias = ComponentName(context, "dev.nostafobic.qefto.Icon$name")
            val info = pm.getActivityInfo(alias, PackageManager.MATCH_DISABLED_COMPONENTS)
            assertFalse("$name's entry is off", info.enabled)
            assertEquals("$name's entry shows Light's icon", R.mipmap.ic_qefto, info.icon)
        }
        // A phone that wore the Crema icon: the next start shows Light's and turns Crema's entry off.
        val crema = ComponentName(context, "dev.nostafobic.qefto.IconCrema")
        pm.setComponentEnabledSetting(ComponentName(context, AppIcons.alias(AppIcons.DEFAULT)), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        pm.setComponentEnabledSetting(crema, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        AppIcons.moveOffRetired(context)
        assertEquals("light", AppIcons.current(context))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, pm.getComponentEnabledSetting(crema))
        AppIcons.apply(context, AppIcons.DEFAULT)
    }

    // ---- Show the walks again -------------------------------------------------------------------------------------

    @Test fun showTheWalksAgainForgetsOnlyTheWalks() {
        listOf("walk:Media", "walk:Cloud", "page:upload", "moment:backup").forEach { Tips.markSeen(context, it) }
        assertTrue(Tips.walked(Tips.seen(context).value))
        Tips.walkAgain(context)
        assertEquals(setOf("page:upload", "moment:backup"), Tips.seen(context).value)
        assertFalse(Tips.walked(Tips.seen(context).value))
        // Kept on disk too.
        Tips.forget()
        assertEquals(setOf("page:upload", "moment:backup"), Tips.seen(context).value)
    }

    @Test fun theRowUnderTipsBringsTheWalksBackAndTurnsTipsOn() {
        Tips.markSeen(context, "walk:Media")
        Tips.setOn(context, false)
        val store = GrabStore.get(context)
        compose.setContent {
            val prefs by store.settings.collectAsState()
            QeftoTheme(look = QeftoLooks.Light) {
                Column(Modifier.fillMaxSize().background(Qefto.palette.background).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    YouCards(store, prefs, null, null, Side.Media, {}, {}, {}, {}, {})
                }
            }
        }
        compose.onNodeWithText("Show the walks again").performScrollTo()
        compose.waitForIdle()
        save(shot(), "rc3list6-walks-row")
        compose.onNodeWithText("Show the walks again").performClick()
        compose.waitForIdle()
        assertFalse(Tips.walked(Tips.seen(context).value))
        assertEquals(true, Tips.on(context).value)
        // It says what happens next, and can't be pressed again until a side has walked.
        compose.onNodeWithText("Walks show again on each side").performScrollTo()
        save(shot(), "rc3list6-walks-row-done")
    }

    // ---- The theme grow -------------------------------------------------------------------------------------------

    @Test fun theCardLiftsToTheMiddleThenOpensOverTheScreen() {
        val from = Rect(Offset(100f, 1500f), Size(220f, 157f))
        val screen = Size(1233f, 2673f)
        assertEquals(from, themeGrowRect(from, screen, 0f, 0f))
        val middle = themeGrowRect(from, screen, 1f, 0f)
        assertEquals(screen.width / 2f, middle.center.x, 0.5f)
        assertEquals(screen.height / 2f, middle.center.y, 0.5f)
        assertEquals(from.width * THEME_GROW_LIFT, middle.width, 0.5f)
        assertEquals(from.height * THEME_GROW_LIFT, middle.height, 0.5f)
        // The spring carries it a little past the middle (away from where it came from) and back.
        assertTrue(themeGrowRect(from, screen, 1.08f, 0f).center.y < middle.center.y)
        assertEquals(Rect(Offset.Zero, screen), themeGrowRect(from, screen, 1f, 1f))
        // Corners: the preview's, grown with the card, square once it fills the screen.
        assertEquals(12f, themeGrowCorner(from, from, 0f, 12f), 0.01f)
        assertEquals(12f * THEME_GROW_LIFT, themeGrowCorner(from, middle, 0f, 12f), 0.01f)
        assertEquals(0f, themeGrowCorner(from, Rect(Offset.Zero, screen), 1f, 12f), 0.01f)
        // The card's face shows until it opens and is gone by a third of the way.
        assertEquals(1f, themeGrowFace(0f), 0f)
        assertEquals(0f, themeGrowFace(THEME_GROW_FACE_GONE), 0f)
        assertTrue(themeGrowFace(0.15f) in 0.1f..0.9f)
    }

    private var lift by mutableStateOf(0f)
    private var open by mutableStateOf(0f)

    /** The grow drawn alone: Matcha's page live under it, and a picture of Light's page as the old theme. */
    @Test fun lookAtTheGrow() {
        val density = context.resources.displayMetrics.density
        val w = context.window.decorView.width.takeIf { it > 0 } ?: (411 * density).toInt()
        val h = (891 * density).toInt()
        val light = QeftoLooks.Light.palette
        val old = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            Canvas(this).apply {
                drawColor(light.background.toArgb())
                val paint = android.graphics.Paint().apply { color = light.surface.toArgb() }
                repeat(6) { i -> drawRoundRect(48f, 300f + i * 330f, w - 48f, 560f + i * 330f, 60f, 60f, paint) }
            }
        }.asImageBitmap()
        val look = QeftoLooks.of("matcha")
        val from = Rect(Offset(80f * density, 560f * density), Size(84f * density, 60f * density))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = look) {
                Box(Modifier.fillMaxSize().background(Qefto.palette.background)) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        repeat(14) { QeftoText("Matcha's page, live under the card $it", style = Qefto.type.headline) }
                    }
                    ThemeGrowScene(look, from, if (open > 0f) old else null, Offset.Zero, { lift }, { open })
                }
            }
        }
        val page = look.palette.background.toArgb()
        listOf(0f to 0f, 0.5f to 0f, 1.08f to 0f, 1f to 0f, 1f to 0.15f, 1f to 0.5f, 1f to 1f).forEachIndexed { i, (l, o) ->
            compose.runOnIdle { lift = l; open = o }
            repeat(2) { compose.mainClock.advanceTimeByFrame() }
            compose.waitForIdle()
            val b = shot()
            save(b, "rc3list6-grow-$i")
            when {
                o == 0f -> {
                    // Before it opens: the live page all round, the card's face (Matcha's colour) where the card is.
                    val r = themeGrowRect(from, Size(b.width.toFloat(), b.height.toFloat()), l, 0f)
                    assertTrue("frame $i: the card's face", near(b.getPixel((r.left + r.width * 0.9f).toInt(), (r.top + r.height * 0.45f).toInt()), page))
                }
                o >= 0.5f -> {
                    // Open: Matcha live in the middle; outside the card, the picture of Light's page.
                    assertTrue("frame $i: the new theme inside", near(b.getPixel(b.width / 2, (b.height * 0.47f).toInt()), page))
                    if (o < 1f) assertTrue("frame $i: the old theme outside", near(b.getPixel(8, 8), light.background.toArgb()))
                    else assertTrue("frame $i: all new", near(b.getPixel(8, 8), page))
                }
            }
        }
    }

    /** Lets the windows attach or go (on Robolectric's looper) and the moves run (on the compose clock). */
    private fun settle(ms: Long, steps: Int = 4) = repeat(steps) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16))
        compose.mainClock.advanceTimeBy(ms / steps)
    }

    private var you by mutableStateOf(true)
    private val grow = ThemeGrow()

    /** You over a page, as AppChrome has it: the frame drawn for the grow's picture, the grow's window over everything. */
    private fun youOverAPage() {
        val store = GrabStore.get(context)
        store.setPreferences { it.copy(theme = "light", dayLook = "light", nightLook = "dark") }
        AppIcons.apply(context, AppIcons.DEFAULT)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val prefs by store.settings.collectAsState()
            QeftoTheme(look = rememberLook(prefs.dark, prefs.dayLook, prefs.nightLook)) {
                Box(Modifier.fillMaxSize().themeGrowFrame(grow).background(Qefto.palette.background)) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        repeat(14) { QeftoText("Holiday photos $it", style = Qefto.type.headline) }
                    }
                }
                CompositionLocalProvider(LocalThemeGrow provides grow) {
                    if (you) YouSheet(store, prefs, null, null, Side.Media, { you = false }, {}, {}, {})
                }
                if (grow.running) ThemeGrowWindow(grow) { you = true }
            }
        }
        settle(1_500)
    }

    @Test fun pickingAThemeGrowsItAndYouComesBackWhereItWas() {
        youOverAPage()
        val store = GrabStore.get(context)
        val linen = compose.onNode(hasContentDescription("Linen.", substring = true))
        linen.performScrollTo()
        // A little further down, so You has somewhere to come back to (the themes may be on screen from the start).
        compose.runOnIdle { grow.youScroll!!.dispatchRawDelta(150f) }
        settle(600)
        val scrolled = grow.youScroll!!.value
        assertTrue("You is scrolled down to the themes ($scrolled)", scrolled > 0)
        linen.performClick()
        settle(48, steps = 3)
        // Lifting: the card is up, You is leaving, the theme isn't on yet.
        assertTrue(grow.running)
        assertEquals("light", store.settings.value.dayLook)
        settle(1_200, steps = 12)
        // Opened: Linen is on (under the old picture first), then You is back where it was, and Linen's icon is offered.
        settle(1_500, steps = 12)
        assertEquals("linen", store.settings.value.dayLook)
        assertFalse(grow.running)
        assertTrue("You is back", you)
        assertEquals("at the same place", scrolled, grow.youScroll!!.value)
        compose.onNodeWithText("Keep current").assertExists()
    }

    @Test fun withAnimationsOffOrForTheOtherHalfTheThemeIsJustSet() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        youOverAPage()
        val store = GrabStore.get(context)
        compose.onNode(hasContentDescription("Matcha.", substring = true)).apply { performScrollTo(); performClick() }
        settle(100, steps = 2)
        assertFalse("no grow with animations off", grow.running)
        assertEquals("matcha", store.settings.value.dayLook)
        assertTrue("You stays", you)
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        settle(100, steps = 2)
        // A night theme picked by day doesn't show now: nothing to grow into (the toast says when it will).
        compose.onNode(hasContentDescription("Cobalt.", substring = true)).apply { performScrollTo(); performClick() }
        settle(100, steps = 2)
        assertFalse(grow.running)
        assertEquals("cobalt", store.settings.value.nightLook)
        assertTrue(you)
    }
}
