package dev.nostafobic.qefto

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.QeftoLang
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config
import dev.nostafobic.qefto.ui.shell.Destination as Page

/**
 * 2.2.1: a page's views as a slim switch beside its title, or in a slim row under it where the two don't fit. The same on
 * every page that has one. Pictures: list211-tabs-*.png.
 */
class Patch221TabsTest : List211Pages() {
    @After fun english() { QeftoLang.set(context, Lang.English) }

    /** The switch by the title, not one further down the page nor the tab bar. */
    private val tab = SemanticsMatcher("a view") { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab && it.config.contains(SemanticsProperties.Selected) &&
        it.config.getOrNull(SemanticsProperties.Text)?.isNotEmpty() == true && it.boundsInRoot.center.y < 215 * dp }
    private fun tabs(): List<Rect> = compose.onAllNodes(tab).fetchSemanticsNodes().map { it.boundsInRoot }
    private fun title() = compose.onAllNodes(isHeading()).fetchSemanticsNodes().first().boundsInRoot
    private val dp get() = compose.activity.resources.displayMetrics.density

    /** Its views stand beside the title ([beside]) or under it, whole, and a finger has 48 dp of each. */
    private fun look(at: Page, name: String, count: Int, beside: Boolean, hub: Boolean = true) {
        if (hub) startHub()
        app(at); shoot("tabs-$name")
        val all = tabs(); val title = title(); assertEquals("$name's views", count, all.size)
        assertEquals("$name: beside its title", beside, all.all { it.left >= title.right && it.center.y in title.top..title.bottom })
        if (!beside) assertTrue("$name: a row under its title", all.all { it.center.y > title.bottom })
        assertTrue("$name: on the screen", all.all { it.left >= 0 && it.right <= compose.activity.window.decorView.width })
        all.forEach { assertTrue("$name: 48 dp for a finger, ${it.height / dp} × ${it.width / dp}", it.height >= 47.5f * dp && it.width >= 40 * dp) }
        whole(name)
    }
    /** No view's word is cut. */
    private fun whole(name: String) = compose.onAllNodes(tab, useUnmergedTree = false).fetchSemanticsNodes().forEach { n ->
        val found = ArrayList<TextLayoutResult>(); compose.runOnUiThread { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(found) }
        found.forEach { assertFalse("$name: \"${it.layoutInput.text}\" is cut", it.isLineEllipsized(0) || it.lineCount > 1 || it.getLineRight(0) > it.layoutInput.constraints.maxWidth) }
    }
    private fun bangla() { store.setPreferences { it.copy(language = "bn") }; QeftoLang.set(context, Lang.Bangla) }

    @Test fun `Broadcast`() = look(Page.HubBroadcast, "broadcast", 2, true)
    @Test fun `Share`() = look(Page.HubShare, "share", 3, true)
    @Test fun `Clean`() = look(Page.FilesClean, "clean", 2, true, hub = false)
    @Test fun `Library`() = look(Page.Library, "library", 2, true, hub = false)
    @Test fun `Queue`() = look(Page.Queue, "queue", 3, true, hub = false)
    @Test fun `Transfers`() = look(Page.HubTransfers, "transfers", 4, false)
    @Test fun `Settings`() = look(Page.HubSettings, "settings", 4, false)

    @Test @Config(sdk = [36], qualifiers = "w360dp-h780dp-xxhdpi") fun `Share in Bangla on a small phone`() { bangla(); look(Page.HubShare, "share-bn", 3, true) }
    @Test @Config(sdk = [36], qualifiers = "w360dp-h780dp-xxhdpi") fun `Transfers in Bangla on a small phone`() { bangla(); look(Page.HubTransfers, "transfers-bn", 4, false) }
    @Test @Config(sdk = [36], qualifiers = "w320dp-h700dp-xhdpi", fontScale = 1.3f) fun `Share with large text on a narrow phone goes under its title`() = look(Page.HubShare, "share-large", 3, false)

    /** The password's row while live, on a small phone, in Bangla: shown whole, and all its buttons there. */
    @Test @Config(sdk = [36], qualifiers = "w360dp-h780dp-xxhdpi") fun `the password's row in Bangla on a small phone`() {
        bangla(); startHub(); app(Page.HubBroadcast); change { hub!!.broadcast.start("ছুটির ভিডিও", items(), 8, "popcorn-and-lemonade-42") }; settle(1_500); shoot("tabs-password-bn")
        press("পাসওয়ার্ড দেখান"); assertTrue(shows("popcorn-and-lemonade-42")); shoot("tabs-password-bn-shown")
        for (says in listOf("পাসওয়ার্ড লুকান", "পাসওয়ার্ড কপি করুন", "পাসওয়ার্ড বদলান")) {
            val at = compose.onAllNodes(SemanticsMatcher(says) { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().contains(says) }).fetchSemanticsNodes().single().boundsInRoot
            assertTrue(says, at.width >= 47.5f * dp && at.height >= 47.5f * dp && at.right <= 360 * dp)
        }
        press("পাসওয়ার্ড বদলান"); shoot("tabs-password-bn-ask", all = true); assertTrue(shows("নতুন পাসওয়ার্ড"))
    }

    @Test fun `a tap near the slim switch and a drag along it change the view`() {
        startHub(); app(Page.HubShare)
        fun on() = compose.onAllNodes(tab).fetchSemanticsNodes().single { it.config[SemanticsProperties.Selected] }.config[SemanticsProperties.Text].first().text
        assertEquals("Send", on())
        // 5 dp under what's drawn: still the finger's 48 dp.
        val receive = tabs()[1]
        compose.onAllNodes(androidx.compose.ui.test.isRoot())[0].performTouchInput { down(androidx.compose.ui.geometry.Offset(receive.center.x, receive.bottom - 2 * dp)); up() }
        settle(1_200); assertEquals("Receive", on())
        val from = tabs()[1]; val to = tabs()[2]
        compose.onAllNodes(androidx.compose.ui.test.isRoot())[0].performTouchInput {
            down(from.center); repeat(12) { moveBy(androidx.compose.ui.geometry.Offset((to.center.x - from.center.x) / 12f + 2f, 0f)) }; up()
        }
        settle(1_200); assertEquals("Clipboard", on())
    }
}
