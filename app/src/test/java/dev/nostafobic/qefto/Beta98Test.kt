package dev.nostafobic.qefto

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.BannerAction
import dev.nostafobic.qefto.design.GlassToastHost
import dev.nostafobic.qefto.design.MotionStyle
import dev.nostafobic.qefto.design.PillEdges
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.TopBanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta98 (the owner's list, batch 5: design): toasts as banners from the top, compact notices, the day and night icon
 * as one tile, and tab bars that move with the Motion style.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta98Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    private fun save(name: String) {
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(android.graphics.Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun toastsDropFromTheTopAndStack() {
        val toast = ToastState()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("jade")) {
                Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                    GlassToastHost(toast, Modifier.align(Alignment.TopCenter).padding(QeftoSpace.l))
                }
            }
        }
        toast.show("Saved to Downloads / QEFTO / Cloud")
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(600)
        toast.show("Couldn't open Report.pdf.", error = true)
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(800)
        // rc4 (owner: "make it one"): the newest takes the older one's place.
        assertEquals("the newest is current", "Couldn't open Report.pdf.", toast.current?.text)
        assertTrue("one card", compose.onAllNodesWithText("Saved to Downloads / QEFTO / Cloud").fetchSemanticsNodes().isEmpty())
        val newer = compose.onNodeWithText("Couldn't open Report.pdf.").fetchSemanticsNode().boundsInRoot
        assertTrue("at the top of the screen", newer.top < 400f)
        save("beta98-toasts")
        // It goes by itself.
        compose.mainClock.advanceTimeBy(5_000)
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(500)
        assertNull(toast.current)
    }

    @Test fun aFileRequestIsACompactBannerWithItsAnswers() {
        var answered = ""
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("zest")) {
                Box(Modifier.fillMaxSize().background(QeftoColors.Background)) {
                    TopBanner("p1", R.drawable.ic_download, "Pixel 8 sends 2 files", "IMG_1.jpg, IMG_2.jpg · 4.1 MB", onLater = {},
                        actions = listOf(BannerAction(R.drawable.ic_close, "Decline", danger = true) { answered = "no" },
                            BannerAction(R.drawable.ic_download, "Accept", primary = true) { answered = "yes" }))
                }
            }
        }
        compose.waitForIdle()
        val banner = compose.onNodeWithText("Pixel 8 sends 2 files").fetchSemanticsNode().boundsInRoot
        val density = context.resources.displayMetrics.density
        // rc7: the card's green and red round buttons, named for TalkBack.
        compose.onNodeWithContentDescription("Accept").performClick()
        assertEquals("yes", answered)
        compose.onNodeWithContentDescription("Decline").performClick()
        assertEquals("no", answered)
        save("beta98-compact-notice")
        // Compact: the title is one line, and the whole card is short (it had a file list and two wide buttons).
        assertTrue("one line title (${banner.height / density} dp)", banner.height / density < 30f)
    }

    @Test fun theDayAndNightIconIsOneTileWithoutEmoji() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("light")) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    // The dialog draws in its own window; the tile beside it is what the screenshot shows.
                    DayNightTile("zest", "jade", 96.dp, Modifier.fillMaxWidth())
                    AppIconFollowDialog("zest", "jade") {}
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_700)
        assertTrue(compose.onAllNodesWithText("☀", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("☾", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("Day").fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithText("Night").fetchSemanticsNodes().isNotEmpty())
        save("beta98-day-night-tile")
    }

    @Test fun theTabBarsMoveWithTheMotionStyle() {
        // Classic keeps the beta78 speeds; the others take their own. N-354: no style's edges overshoot.
        assertEquals(PillEdges.LEAD.first, PillEdges.lead(MotionStyle.Classic).first, 1f)
        assertEquals(PillEdges.LEAD.second, PillEdges.lead(MotionStyle.Classic).second, 0.001f)
        assertEquals(PillEdges.TRAIL.first, PillEdges.trail(MotionStyle.Classic).first, 1f)
        MotionStyle.entries.forEach { m ->
            assertEquals("${m.label}'s lead doesn't bounce", 1f, PillEdges.lead(m).second, 0.001f)
            assertEquals("${m.label}'s trail doesn't bounce", 1f, PillEdges.trail(m).second, 0.001f)
        }
        assertTrue("Calm glides", PillEdges.lead(MotionStyle.Calm).first < PillEdges.lead(MotionStyle.Classic).first)
        assertTrue("Crisp is quicker", PillEdges.lead(MotionStyle.Crisp).first > PillEdges.lead(MotionStyle.Classic).first)
    }
}
