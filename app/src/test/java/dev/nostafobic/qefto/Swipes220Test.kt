package dev.nostafobic.qefto

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import dev.nostafobic.qefto.ui.shell.Destination as Page

/**
 * 2.2.0, the owner's points after rc3: a sideways swipe changes the view on Settings and Transfers, Transfers has an icon of
 * its own, and the app's bar doesn't show a video that floats. Pictures: list211-220-*.png.
 */
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class Swipes220Test : List211Pages() {
    @After fun quiet() { flow("activeState", PlaybackService::class.java).value = false; flow("floatingState", PlayerActivity::class.java).value = false }

    @Suppress("UNCHECKED_CAST")
    private fun flow(name: String, of: Class<*>) = of.getDeclaredField(name).apply { isAccessible = true }.get(null) as MutableStateFlow<Boolean>

    /** A finger across the lower half of the page; [by]: how far, in widths (below 0: to the left, the next view). */
    private fun finger(by: Float, slow: Boolean = false) {
        compose.onRoot().performTouchInput {
            val y = height * 0.62f; val from = if (by < 0) width * 0.9f else width * 0.1f
            swipe(Offset(from, y), Offset(from + width * by, y), if (slow) 900 else 160)
        }
        settle(2_000)
    }
    private fun picked() = compose.onAllNodes(SemanticsMatcher("the picked view") { it.config.getOrNull(SemanticsProperties.Selected) == true }).fetchSemanticsNodes()
        .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }

    @Test fun `Settings, from one side to the next and back`() {
        app(Page.FilesSettings, "jade"); assertTrue("Files' own at first", "Files" in picked())
        finger(0.6f); assertTrue(picked().toString(), "Cloud" in picked())
        finger(0.6f); assertTrue(picked().toString(), "Hub" in picked()); assertTrue(shows("Browsers open http://this-phone")); shoot("220-settings")
        finger(0.6f); assertTrue(picked().toString(), "Media" in picked()); assertTrue(shows("Offer copied links"))
        finger(0.6f); assertTrue("the first one gives a little and stays", "Media" in picked())
        finger(-0.6f); assertTrue(picked().toString(), "Hub" in picked())
        finger(-0.06f, slow = true); assertTrue("too short", "Hub" in picked())
        assertTrue("still over the tab it was opened from", shows("Settings"))
    }

    @Test fun `Transfers too`() {
        app(Page.HubTransfers)
        assertTrue("All" in picked()); assertTrue(shows("Nothing here")); shoot("220-transfers")
        for (next in listOf("Sending", "Receiving", "Backup", "Backup")) { finger(-0.6f); assertTrue("$next: ${picked()}", next in picked()) }
        finger(0.6f); assertTrue("Receiving" in picked())
        assertTrue(shows("Transfers"))
    }

    @Test fun `the tabs' own views keep going to the next tab`() {
        startHub(); app(Page.HubShare)
        assertTrue("Send" in picked())
        finger(-0.6f)
        assertTrue("Broadcast's tab, as chosen in beta78: ${picked()}", shows("Go live"))
    }

    @Test fun `a page opened inside a view stays`() {
        // As Settings › Cloud › Choose a folder is.
        val view = androidx.compose.runtime.mutableStateOf(1); val inner = androidx.compose.runtime.mutableStateOf(true)
        page(scroll = false) {
            dev.nostafobic.qefto.ui.shell.SubTabs(listOf(0 to "One", 1 to "Two", 2 to "Three"), view.value, { view.value = it }, swipe = true) { of ->
                if (inner.value) dev.nostafobic.qefto.ui.shell.InnerPage { dev.nostafobic.qefto.ui.shell.QeftoPage { dev.nostafobic.qefto.ui.shell.LargeTitle("Folder $of") } }
                else dev.nostafobic.qefto.ui.shell.QeftoPage { dev.nostafobic.qefto.ui.shell.LargeTitle("View $of") }
            }
        }
        finger(-0.6f); assertEquals(1, view.value); assertFalse("without the switch", shows("Three"))
        change { inner.value = false }
        finger(-0.6f); assertEquals(2, view.value); assertTrue(shows("View 2"))
    }

    @Test fun `the bar leaves a floating video to its window`() {
        val bar = hasContentDescription("Stop and close the player")
        fun there() = compose.onAllNodes(bar).fetchSemanticsNodes().isNotEmpty()
        // Its line to the player, which there's none of here; held by the player's own screen all along.
        val line = PlayerLink::class.java.getDeclaredField("future").apply { isAccessible = true }
        val users = PlayerLink::class.java.getDeclaredField("users").apply { isAccessible = true }; users.set(PlayerLink, 1)
        line.set(PlayerLink, com.google.common.util.concurrent.SettableFuture.create<androidx.media3.session.MediaController>())
        app(Page.Library)
        change { flow("activeState", PlaybackService::class.java).value = true }
        assertTrue("a song plays: its bar", there())
        change { flow("floatingState", PlayerActivity::class.java).value = true }; settle(1_500)
        assertFalse(there())
        change { flow("floatingState", PlayerActivity::class.java).value = false }
        assertTrue(there())
        change { flow("activeState", PlaybackService::class.java).value = false }; settle(1_500); line.set(PlayerLink, null); users.set(PlayerLink, 0)
    }
}
