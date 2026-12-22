package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.LocalTipAnchors
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLook
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ThemeType
import dev.nostafobic.qefto.design.TipAnchors
import dev.nostafobic.qefto.design.TipInline
import dev.nostafobic.qefto.design.TipKind
import dev.nostafobic.qefto.design.qeftoField
import dev.nostafobic.qefto.design.tipAnchor
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 2.0.1 part 5b (N-322): the owner's tip designs (floating glass tips, inline cards, spotlight walks, info/success/
 * warning marks; colours by theme), more tips, and modern fonts for the six serif themes. Pictures: part5b-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Part5bTest {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before fun fresh() {
        compose.activity.getSharedPreferences("qefto.tips", 0).edit().clear().commit()
        Tips.forget()
    }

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

    // ---- Fonts ----------------------------------------------------------------------------------------------------

    private val modern = mapOf(
        ThemeType.MatchaType to "theme_outfit_700", ThemeType.MuranoType to "theme_sora_600",
        // 2.1.0 rc3 list part 7 (N-339): the night sets that took over Obsidian's, Indigo's and Cognac's faces.
        ThemeType.CobaltType to "theme_unbounded_600", ThemeType.JadeType to "theme_lexend_700", ThemeType.EspressoType to "theme_epilogue_800")

    @Test fun theSerifThemesHaveModernFaces() {
        modern.forEach { (type, face) -> assertEquals(type.name, listOf(face), WebThemes.faces.getValue(type).first.map { it.name }) }
        // Murano's text was a serif too; since 2.1.0 part 4 (N9) it is Host Grotesk, as in every theme.
        assertEquals(listOf("theme_host_grotesk_400", "theme_host_grotesk_500", "theme_host_grotesk_600"), WebThemes.faces.getValue(ThemeType.MuranoType).second.map { it.name })
        // No italic face anywhere any more.
        assertTrue(WebThemes.faces.values.flatMap { it.first + it.second }.none { it.italic })
        val context = compose.activity
        WebThemes.faces.values.flatMap { it.first + it.second }.forEach { face ->
            context.resources.openRawResource(face.res).use { assertTrue(face.name, it.read() >= 0) }
        }
        // The old faces are out of the app, kept in removed_features/fonts-2.0.1 with a README.
        listOf("theme_fraunces_600", "theme_fraunces_700", "theme_bodoni_moda_400", "theme_newsreader_400", "theme_newsreader_600",
            "theme_newsreader_700", "theme_instrument_serif_400", "theme_instrument_serif_400_italic", "theme_cinzel_600",
            "theme_zilla_slab_700", "theme_young_serif_400").forEach {
            assertFalse(it, File("src/main/res/font/$it.ttf").exists())
            assertTrue(it, File("../removed_features/fonts-2.0.1/app/res/font/$it.ttf").exists())
        }
        assertTrue(File("../removed_features/fonts-2.0.1/README.md").exists())
        val licence = File("../licenses/ThemeFonts-OFL.txt").readText()
        listOf("outfit", "sora", "space-grotesk", "unbounded", "lexend", "epilogue").forEach { assertTrue(it, licence.contains("- $it:")) }
    }

    @Test fun theFiveThemesTitles() {  // 2.1.0: Gallery went (N-338)
        val looks = listOf(QeftoLooks.of("matcha"), QeftoLooks.of("murano"), QeftoLooks.of("cobalt"),
            QeftoLooks.of("jade"), QeftoLooks.of("espresso"))
        assertEquals(modern.keys.toList(), looks.map { it.type })
        compose.setContent {
            Column(Modifier.fillMaxSize()) {
                looks.forEach { look ->
                    QeftoTheme(look = look) {
                        Box(Modifier.fillMaxWidth().weight(1f).background(QeftoColors.Background)) { LargeTitle("Cloud photos", "Everything on this phone, by kind.") }
                    }
                }
            }
        }
        compose.waitForIdle()
        save(shot(), "part5b-fonts")
    }

    // ---- The tips -------------------------------------------------------------------------------------------------

    @Test fun moreTipsEachWithATitleAndItsMark() {
        val ids = Tips.all.map { it.id } + Tips.moments.map { it.id } + Tips.pages.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue("more tips: ${Tips.all.size}", Tips.all.size >= 28)
        (Tips.all + Tips.moments).forEach { assertTrue(it.id, it.title.isNotBlank() && it.text.isNotBlank()) }
        // A knack has the bulb; the moments are a success; a tip that guides "here" rings its spot.
        listOf("zones", "seek", "minimize", "sleep", "dragSelect").forEach { assertEquals(it, TipKind.Simple, Tips.of(it)!!.kind) }
        assertEquals(TipKind.Success, Tips.moments.single { it.id == "backupOn" }.kind)
        Tips.all.filter { it.guide == TipGuide.Here }.forEach { assertNotNull(it.id, it.spot) }
        // Every side has a first-visit walk of two or three steps.
        assertEquals(Side.entries.toSet(), Tips.walks.keys)
        Tips.walks.values.forEach { assertTrue(it.size in 2..3) }
        // Moments are never picked at random.
        val pick = Tips.choose(Tips.all, TipFacts(), TipBook(), 3, 0L)
        assertTrue(pick != null && Tips.moments.none { it.id == pick.id })
    }

    @Test fun walksFloatingTipsMomentsAndInlineCardsKeepTheirWord() {
        val context = compose.activity
        assertTrue(Tips.seen(context).value!!.isEmpty())
        Tips.markSeen(context, "walk:Files")
        Tips.forget()
        assertTrue("remembered on disk", "walk:Files" in Tips.seen(context).value!!)
        // A moment is said once, ever, and never with tips off.
        Tips.say(context, "backupOn")
        assertEquals("backupOn", Tips.saying.value?.id)
        Tips.saying.value = null
        Tips.markSeen(context, "backupOn")
        Tips.say(context, "backupOn")
        assertNull(Tips.saying.value)
        Tips.setOn(context, false)
        Tips.say(context, "nothing")
        assertNull(Tips.saying.value)
        Tips.setOn(context, true)
        // An inline card stays closed; a warning comes back a week on.
        assertTrue(Tips.inlineOpen(context, "clean"))
        Tips.closeInline(context, "clean", now = 1_000L)
        assertFalse(Tips.inlineOpen(context, "clean", now = 9_000_000_000L))
        Tips.closeInline(context, "lowSpace", now = 1_000L)
        assertFalse(Tips.inlineOpen(context, "lowSpace", days = 7, now = 1_000L + 6 * 86_400_000L))
        assertTrue(Tips.inlineOpen(context, "lowSpace", days = 7, now = 1_000L + 8 * 86_400_000L))
    }

    private fun kit(look: QeftoLook, name: String) {
        compose.setContent {
            QeftoTheme(look = look) {
                Column(Modifier.fillMaxSize().qeftoField().padding(QeftoSpace.l).padding(top = 40.dp), verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                    TipCard(Tips.of("backup")!!, Tips.of("backup")!!.text, {}, {}, {})
                    TipCard(Tips.of("seek")!!, Tips.of("seek")!!.text, {}, {}, {})
                    TipCard(Tips.moments.single { it.id == "backupOn" }, Tips.moments.single { it.id == "backupOn" }.text, {}, {}, {})
                    TipInline(TipKind.Info, "Nothing goes without asking", "Clean only lists files. Nothing is deleted until you pick it and confirm.", {})
                    TipInline(TipKind.Warning, "Running low on space", "Only 9 GB left on this phone. Clean can find big files and duplicates to remove.", {},
                        action = "Clean", onAction = {})
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Backup is on").assertExists()
        compose.onNodeWithText("Clean").assertExists()
        save(shot(), name)
    }

    @Test fun theKitInLinen() = kit(QeftoLooks.Linen, "part5b-kit-linen")

    @Test fun theKitInOrchid() = kit(QeftoLooks.Orchid, "part5b-kit-orchid")

    /** 2.1.0 (371): a floating tip is a walk of one step on the same spotlight, with no ✕ and no dots. */
    @Test fun aFloatingTipPointsAtItsSpotAndGoes() {
        val anchors = TipAnchors()
        var walk by mutableStateOf<TipWalk?>(TipWalk("p", listOf(TipStep("spot", "Storage at a glance", "How much of this phone is used and free.", TipKind.Info))))
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Linen) {
                CompositionLocalProvider(LocalTipAnchors provides anchors) {
                    Box(Modifier.fillMaxSize().qeftoField()) {
                        Box(Modifier.offset(32.dp, 160.dp).size(240.dp, 96.dp).tipAnchor("spot").background(QeftoColors.Surface, RoundedCornerShape(24.dp)))
                        TipLayer(anchors, walk, onWalk = { walk = it })
                    }
                }
            }
        }
        compose.waitForIdle()
        assertNotNull(anchors.of("spot"))
        compose.onNodeWithText("Storage at a glance").assertExists()
        compose.onNodeWithContentDescription("Close tip").assertDoesNotExist()
        save(shot(), "part5b-bubble")
        compose.onNodeWithText("Got it").performClick()
        compose.waitForIdle()
        assertNull(walk)
        compose.onNodeWithText("Storage at a glance").assertDoesNotExist()
    }

    @Test fun aSpotlightWalksItsStepsPassesOverAMissingSpotAndSkips() {
        val anchors = TipAnchors()
        var walk by mutableStateOf<TipWalk?>(TipWalk("walk:Files", listOf(TipStep("a", "Storage at a glance", "How much is used and free."),
            TipStep("missing", "Nowhere", "Not on screen."), TipStep("c", "Search", "Find any file by its name."))))
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Linen) {
                CompositionLocalProvider(LocalTipAnchors provides anchors) {
                    Box(Modifier.fillMaxSize().qeftoField()) {
                        Box(Modifier.offset(24.dp, 120.dp).size(300.dp, 110.dp).tipAnchor("a").background(QeftoColors.Surface, RoundedCornerShape(28.dp)))
                        Box(Modifier.align(Alignment.BottomEnd).padding(24.dp).size(64.dp).tipAnchor("c").background(QeftoColors.Surface, RoundedCornerShape(32.dp)))
                        TipLayer(anchors, walk, onWalk = { walk = it })
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Step 1 of 3").assertExists()
        save(shot(), "part5b-spotlight")
        compose.onNodeWithText("Next").performClick()
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        assertEquals(2, walk?.at)
        compose.onNodeWithText("Search").assertExists()
        save(shot(), "part5b-spotlight-last")
        compose.onNodeWithText("Got it").performClick()
        compose.waitForIdle()
        assertNull(walk)
    }
}
