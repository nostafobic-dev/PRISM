package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.close
import dev.nostafobic.qefto.design.EffectLevel
import dev.nostafobic.qefto.design.Effects
import dev.nostafobic.qefto.design.SHEET_GAP
import dev.nostafobic.qefto.design.Textures
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.ui.shell.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowStatFs
import java.io.File
import kotlin.math.abs

/**
 * The owner's picks from the checkup's part 3 and their three notes (N-367): one Settings page opened from You, the
 * shorter bar on sides with three tabs, the sort choices at the bottom of the screen, the join form's icons and opening,
 * and no weave at Basic effects. Pictures: app/build/screenshots/picks-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class CheckupPicksTest {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity.applicationContext
    private val store get() = GrabStore.get(compose.activity)
    private val dp get() = compose.activity.resources.displayMetrics.density
    private var tab by mutableStateOf(Destination.Download)

    private fun noAccounts() { Cloud.live().forEach { Cloud.forget(it.accountId)?.close() }; CloudAccounts.resetForTest(context) }

    @Before fun start() {
        noAccounts()
        FakeMedia.rows.clear()
        Robolectric.buildContentProvider(FakeMedia::class.java).create("media")
        PhoneFiles.accessCheck = { true }
        Tips.setOn(context, false)
        store.setPreferences { it.copy(theme = "light", dayLook = "light", bar = "glass") }
    }

    @After fun done() {
        noAccounts()
        FakeMedia.rows.clear()
        PhoneFiles.accessCheck = { Environment.isExternalStorageManager() }
        Tips.setOn(context, true)
        store.setPreferences { it.copy(theme = "system", dayLook = "light", bar = "glass", effects = "auto", toured = false, sideHint = false) }
    }

    private fun app(at: Destination, bar: String = "glass", theme: String = "light") {
        store.setPreferences { it.copy(bar = bar, theme = if (theme == "light") "light" else "dark", nightLook = if (theme == "light") "dark" else theme, toured = true, sideHint = true) }
        tab = at
        compose.mainClock.autoAdvance = false
        compose.setContent { key(tab) { QeftoApp(store, Incoming(), {}, tab) } }
        pass()
    }

    private fun pass() = repeat(3) {
        compose.mainClock.advanceTimeBy(500)
        Thread.sleep(60)
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    // Not performClick: with the clock held, scrolling to it first would never end.
    private fun tap(nodes: SemanticsNodeInteractionCollection) { nodes.onFirst().performSemanticsAction(SemanticsActions.OnClick); pass() }
    private fun tap(text: String) = tap(compose.onAllNodes(hasText(text)))
    private fun back() { compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }; pass() }

    private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
    /** The tab bar's tabs (Settings' switch is made of tabs too, higher up), each with its place. */
    private fun bar(): List<Pair<String, Rect>> = compose.onAllNodes(isTab).fetchSemanticsNodes()
        .filter { it.positionInRoot.y > compose.activity.window.decorView.height * 0.75f }
        .map { n -> n.config[SemanticsProperties.ContentDescription].joinToString() to Rect(n.positionInRoot.x, n.positionInRoot.y, n.positionInRoot.x + n.size.width, n.positionInRoot.y + n.size.height) }
        .sortedBy { it.second.left }
    private fun lit(): String? = compose.onAllNodes(isTab).fetchSemanticsNodes()
        .firstOrNull { it.positionInRoot.y > compose.activity.window.decorView.height * 0.75f && it.config[SemanticsProperties.Selected] }
        ?.config?.get(SemanticsProperties.ContentDescription)?.joinToString()

    private fun picture(): Bitmap {
        val window = compose.activity.window; val root = window.decorView
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, picture, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        if (result != PixelCopy.SUCCESS) compose.runOnIdle { root.draw(Canvas(picture)) }
        // Pop-ups are windows of their own: over the page, where Android puts them.
        compose.runOnIdle {
            val global = Class.forName("android.view.WindowManagerGlobal")
            @Suppress("UNCHECKED_CAST")
            val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(global.getMethod("getInstance").invoke(null)) as List<android.view.View>
            views.filter { it !== root && it.isShown && it.width > 0 }.forEach { it.draw(Canvas(picture)) }
        }
        return picture
    }

    private fun save(name: String, picture: Bitmap = picture()) {
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "picks-$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // -- E11: one Settings page ----------------------------------------------------------------------------------------

    @Test fun settingsOpensFromYouOverTheTabYouWereOn() {
        app(Destination.Queue)
        assertEquals(listOf("Download", "Queue", "Library"), bar().map { it.first })
        tap(compose.onAllNodes(SemanticsMatcher("You's button") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "App settings" }))
        assertTrue("You has the way in", shows("For Media, Hub, Cloud and Files"))
        save("you")
        tap("Settings")
        assertTrue("Media's settings, the side you're on", shows("Download presets"))
        assertEquals("the tab it's over stays lit", "Queue", lit())
        save("settings-media")
        // Another side's settings: the app doesn't turn to it.
        tap(compose.onAllNodes(hasText("Files") and isTab))
        assertTrue(shows("Showing files"))
        assertEquals(listOf("Download", "Queue", "Library"), bar().map { it.first })
        save("settings-files")
        tap(compose.onAllNodes(hasText("Hub") and isTab)); assertTrue(shows("Port")); save("settings-hub")
        tap(compose.onAllNodes(hasText("Cloud") and isTab)); assertTrue("not signed in: how to connect", shows("Connect Qefto Cloud first")); save("settings-cloud")
        back()
        assertTrue("Back: the tab it was opened over", shows("Analyze a link in Download to add your first item"))
        assertEquals("Queue", lit())
    }

    /** A place saved while Settings was a tab: Back would have led from Settings to Settings. */
    @Test fun aSideNeverComesBackToSettings() {
        assertEquals(Destination.Queue, recall("media:queue|hub:hub-share", dev.nostafobic.qefto.ui.shell.Side.Media))
        assertNull(recall("media:media-settings", dev.nostafobic.qefto.ui.shell.Side.Media))
    }

    @Test fun theLitTabAndTheBackButtonLeaveSettings() {
        app(Destination.FilesSettings)
        assertTrue("opened at its own side", shows("Showing files"))
        assertEquals("no tab before it: the side's first", "Browse", lit())
        tap(compose.onAllNodes(hasContentDescription("Back")))
        assertFalse(shows("Showing files"))
        assertEquals("Browse", lit())
    }

    // -- The bar with three tabs ----------------------------------------------------------------------------------------

    private fun barWidths(style: String) {
        app(Destination.Download, bar = style)
        val screen = compose.activity.window.decorView.width
        fun room(tabs: List<Pair<String, Rect>>) = tabs.last().second.right - tabs.first().second.left
        val three = bar(); save("bar-$style-3")
        compose.runOnIdle { tab = Destination.Files }; pass()
        val four = bar(); save("bar-$style-4")
        assertEquals(3, three.size); assertEquals(4, four.size)
        assertTrue("$style: three tabs ${room(three)} narrower than four ${room(four)}", room(three) < room(four) * 0.88f)
        val middle = (three.first().second.left + three.last().second.right) / 2f
        assertTrue("$style: in the middle, $middle of $screen", abs(middle - screen / 2f) <= 2f * dp)
        (three + four).forEach { (name, at) -> assertTrue("$style $name: ${at.width / dp} × ${at.height / dp} dp", at.width >= 44f * dp && at.height >= 44f * dp) }
    }

    @Test fun threeTabsStandCloserInTheGlassBar() = barWidths("glass")
    @Test fun threeTabsStandCloserInTheMeniscusBar() = barWidths("meniscus")

    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
    @Test fun theShortBarKeepsWholeNamesWithLargerText() {
        for (to in listOf(Destination.Download, Destination.HubBroadcast, Destination.CloudBackup)) {
            if (to == Destination.Download) app(to) else { compose.runOnIdle { tab = to }; pass() }
            assertEquals(to.label, lit())
            assertTrue("${to.label} said whole", compose.onAllNodes(hasText(to.label)).fetchSemanticsNodes().any { it.positionInRoot.y > compose.activity.window.decorView.height * 0.75f })
            save("bar-small-${to.route}")
        }
    }

    // -- E3: the sort choices -------------------------------------------------------------------------------------------

    @Test fun theSortChoicesOpenAtTheBottomOfTheScreen() {
        val root = Environment.getExternalStorageDirectory()
        ShadowStatFs.registerStats(root, 31_250_000, 9_800_000, 9_800_000)
        val folder = File(root, "Download").apply { mkdirs() }
        listOf("Boat tickets.pdf", "Packing list.txt", "Trip budget.txt").forEach { File(folder, it).writeText(it) }
        app(Destination.Files); tap("Download")
        val chip = compose.onAllNodes(hasContentDescription("Sorted by", substring = true))
        chip.onFirst().performSemanticsAction(SemanticsActions.OnClick)
        // On its way up: lower than where it rests.
        val pane = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Sort by"))
        val tops = mutableListOf<Float>()
        repeat(12) { compose.mainClock.advanceTimeBy(32); compose.waitForIdle(); pane.fetchSemanticsNodes().firstOrNull()?.let { if (it.boundsInWindow.top > 0f) tops += it.boundsInWindow.top } }
        pass(); save("sort")
        val at = pane.fetchSemanticsNodes().single().boundsInWindow
        val screen = compose.activity.window.decorView.height
        assertTrue("it rises: $tops then ${at.top}", tops.first() > at.top + 40 * dp && tops.zipWithNext().all { (a, b) -> b <= a + 1f })
        assertTrue("its foot ${at.bottom} at the screen's $screen", abs(screen - SHEET_GAP.value * dp - at.bottom) <= 2 * dp)
        tap("Largest first")
        assertTrue("sorted by size now", compose.onAllNodes(hasContentDescription("Sorted by size", substring = true)).fetchSemanticsNodes().isNotEmpty())
    }

    // -- E7: joining a hub ----------------------------------------------------------------------------------------------

    /** The card's height is where what's under it starts. */
    private fun remote() = compose.onAllNodesWithText("Remote access").onFirst().fetchSemanticsNode().positionInRoot.y

    @Test fun typingItInsteadUnfoldsTheForm() {
        app(Destination.Hub)
        assertTrue(shows("Screenshot") && shows("Type it instead"))
        assertFalse("closed at first", shows("Pairing code"))
        save("join")
        val closed = remote()
        compose.onAllNodesWithText("Type it instead").onFirst().performSemanticsAction(SemanticsActions.OnClick)
        val under = mutableListOf(closed); val frames = mutableListOf<Bitmap>()
        repeat(30) { i -> compose.mainClock.advanceTimeBy(16); compose.waitForIdle(); under += remote(); if (i % 5 == 1) frames += picture() }
        pass()
        val open = remote(); under += open
        save("join-open")
        val strip = Bitmap.createBitmap(frames.sumOf { it.width }, frames[0].height, Bitmap.Config.ARGB_8888)
        var x = 0f; Canvas(strip).let { c -> frames.forEach { c.drawBitmap(it, x, 0f, null); x += it.width } }
        save("join-opening", strip)
        assertTrue("the form is open", shows("Pairing code") && shows("Name or address") && !shows("Type it instead"))
        val total = open - closed
        val steps = under.zipWithNext { a, b -> b - a }
        assertTrue("it only grows, no bounce: $under", steps.all { it >= -1f } && under.max() <= open + 1f)
        assertTrue("no jump: the largest step ${steps.max()} of $total", steps.max() <= total * 0.2f)
        assertTrue("it takes several frames", steps.count { it > 1f } >= 8)
    }

    @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
    @Test fun onASmallPhoneTheTwoButtonsStandOneUnderTheOther() {
        app(Destination.Hub)
        fun place(text: String) = compose.onAllNodesWithText(text).onFirst().fetchSemanticsNode().positionInRoot
        save("join-small")
        assertTrue("one under the other", place("Type it instead").y > place("Screenshot").y + 30 * dp)
    }

    // -- Q1: no weave at Basic ------------------------------------------------------------------------------------------

    /** How many different colours an empty strip of the page has. */
    private fun colours(b: Bitmap): Int = buildSet { for (y in b.height * 60 / 100 until b.height * 70 / 100) for (x in 4 until 24) add(b.getPixel(x, y)) }.size

    @Test fun thePageIsPlainAtBasicEffects() {
        assertTrue(Effects.of(EffectLevel.Balanced).weave && Effects.of(EffectLevel.High).weave && !Effects.of(EffectLevel.Basic).weave)
        store.setPreferences { it.copy(effects = "balanced") }
        app(Destination.Queue, theme = "cobalt")
        for (i in 0 until 40) { if (Textures.cached("cobalt") != null) break; pass() }
        pass()
        assertNotNull(Textures.cached("cobalt"))
        val woven = picture(); save("weave-balanced", woven)
        store.setPreferences { it.copy(effects = "basic") }; pass()
        val plain = picture(); save("weave-basic", plain)
        assertNull("its memory is given back", Textures.cached("cobalt"))
        assertTrue("woven ${colours(woven)}, plain ${colours(plain)}", colours(woven) > 8 && colours(plain) == 1)
        store.setPreferences { it.copy(effects = "balanced") }
        for (i in 0 until 40) { pass(); if (Textures.cached("cobalt") != null) break }
        pass()
        assertTrue("back at Balanced, so is the weave", colours(picture()) > 8)
    }
}
