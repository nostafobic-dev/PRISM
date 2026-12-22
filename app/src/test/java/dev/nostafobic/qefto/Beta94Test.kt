package dev.nostafobic.qefto

import android.app.NotificationManager
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.GlassTabBar
import dev.nostafobic.qefto.design.MIN_LOOPS
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.PullToRefresh
import dev.nostafobic.qefto.design.QeftoLooks
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta94 (the owner's list before the stable release): taps right after a pull to refresh, the mark's two turns, the
 * web pages following the app's theme, sharper Files previews, the tab bar's icons, a finished backup's notice.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta94Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val context get() = compose.activity

    /**
     * beta94 let a tap through while the mark turned; 2.1.0 rc3 list, item 6 (owner: "the page greys but still takes
     * taps"; Q10) locks the page instead, the bar above it still usable, and the page answers once the mark has landed.
     */
    @Test fun thePageIsLockedWhileItRefreshesAndTheBarAboveItIsNot() {
        var taps = 0
        var barTaps = 0
        var refreshes = 0
        compose.setContent {
            QeftoTheme {
                androidx.compose.foundation.layout.Column {
                    Box(Modifier.fillMaxWidth().height(56.dp).semantics { contentDescription = "bar" }.clickable { barTaps++ })
                    PullToRefresh({ refreshes++; delay(3_000) }) {
                        LazyColumn(Modifier.fillMaxSize().testTag("list")) {
                            items(40) { i ->
                                Box(Modifier.fillMaxWidth().height(64.dp).semantics { contentDescription = "row $i" }.clickable { if (i == 3) taps++ })
                            }
                        }
                    }
                }
            }
        }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("list").performTouchInput { swipeDown(startY = top + 20f, endY = top + 1_100f, durationMillis = 500) }
        compose.mainClock.advanceTimeBy(1_500)
        assertEquals("the pull started a refresh", 1, refreshes)
        compose.onNodeWithContentDescription("row 3").performClick()
        compose.mainClock.advanceTimeBy(300)
        assertEquals("a tap on the greyed page does nothing", 0, taps)
        compose.onNodeWithContentDescription("bar").performClick()
        compose.mainClock.advanceTimeBy(300)
        assertEquals("the bar above the page still answers", 1, barTaps)
        // The refresh ends and the mark lands: the page answers again.
        compose.mainClock.advanceTimeBy(6_000)
        compose.onNodeWithContentDescription("row 3").performClick()
        compose.mainClock.advanceTimeBy(300)
        assertEquals("after the refresh the row answers", 1, taps)
        assertEquals("the mark turns twice (it was three times)", 2, MIN_LOOPS)
    }

    @Test fun theGlassTabBarNeverSqueezesAnIcon() {
        // Five tabs with a long lit label on a narrow phone: the quiet tabs keep their 22 dp icon and a tap's
        // room round it (44 dp at the least since the checkup's E20, N-367; 50 where the longest name fits).
        val tabs = listOf(GlassTab("hub", "Hub", R.drawable.ic_hub), GlassTab("share", "Share", R.drawable.ic_share),
            GlassTab("broadcast", "Broadcast to everyone", R.drawable.ic_cast), GlassTab("files", "Files", R.drawable.ic_folder),
            GlassTab("settings", "Settings", R.drawable.ic_settings))
        compose.setContent {
            QeftoTheme { Box(Modifier.width(320.dp).padding(8.dp)) { GlassTabBar(tabs, "broadcast", {}) } }
        }
        compose.waitForIdle()
        val density = context.resources.displayMetrics.density
        for (key in listOf("Hub", "Share", "Files", "Settings")) {
            val width = compose.onNodeWithContentDescription(key).fetchSemanticsNode().boundsInRoot.width / density
            assertTrue("$key is $width dp wide", width >= 43.5f)
        }
    }

    @Test fun aPicturesPreviewIsMadeFromThePictureItself() {
        val file = File(temp.root, "big.png")
        Bitmap.createBitmap(4_000, 3_000, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF3366AA.toInt()) }
            .let { b -> file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val preview = dev.nostafobic.qefto.files.PhoneFiles.picturePreview(file, dev.nostafobic.qefto.files.PhoneFiles.THUMB_PX)
        assertNotNull(preview)
        assertEquals("the short side fills a tile", 480, minOf(preview!!.width, preview.height))
        assertEquals(640, maxOf(preview.width, preview.height))
        // A small picture isn't blown up.
        val small = File(temp.root, "small.png")
        Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888).let { b -> small.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        assertEquals(300, dev.nostafobic.qefto.files.PhoneFiles.picturePreview(small, 480)!!.width)
    }

    @Test fun aFinishedBackupSaysSoAndThenStepsAside() {
        val manager = context.getSystemService(NotificationManager::class.java)
        dev.nostafobic.qefto.cloud.CameraBackup.finished(context, 3)
        val notice = shadowOf(manager).allNotifications.firstOrNull { it.channelId == "qefto_camera" }
        assertNotNull("a notice once the pass ends", notice)
        assertEquals("Backup complete", notice!!.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString())
        assertTrue(notice.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString().startsWith("Backed up 3 files"))
        assertEquals("it can be swiped away", 0, notice.flags and android.app.Notification.FLAG_ONGOING_EVENT)
        assertTrue("it goes by itself", notice.timeoutAfter > 0)
    }

    @Test fun theSleepTimerRemembersWhichTimeWasPicked() {
        val sleep = PlaybackService.Sleep(System.currentTimeMillis() + 30 * 60_000L, false, 30)
        assertTrue(sleep.active); assertEquals(30, sleep.minutes)
        assertEquals("off by default", 0, PlaybackService.Sleep().minutes)
    }
}

/** beta94: the hub tells open pages which theme the phone shows, so they restyle without a reload (plain JVM). */
class Beta94HubTest {
    @get:Rule val temp = TemporaryFolder()
    private var time = 5_000_000L
    private val access = HubAccess { time }

    @Test fun everyAnswerCarriesThePhonesThemeAndThePagesCanFollowIt() {
        val library = HubLibrary(temp.newFolder(), access) { time }
        var css = WebThemes.css(QeftoLooks.Zest, "body{}")
        val routes = object : HubRoutes by transferRoutes(access, library, { time }) {
            override fun theme() = css
            override fun asset(name: String) = if (name == "theme.js") java.io.ByteArrayInputStream("export function followTheme(){}".toByteArray()) else null
        }
        TestHub(routes).use { server ->
            val before = server.open("/api/state").run { getHeaderField("X-Qefto-Theme").also { disconnect() } }
            assertEquals("\"theme-${css.hashCode().toUInt().toString(16)}\"", before)
            // The theme changes in the app: the next answer says so.
            css = WebThemes.css(QeftoLooks.Espresso, "body{}")
            val after = server.open("/api/state").run { getHeaderField("X-Qefto-Theme").also { disconnect() } }
            assertTrue("a new tag", after != null && after != before)
            // Pages aren't tagged; theme.js is served as a script.
            assertNull(server.open("/brand.png").run { getHeaderField("X-Qefto-Theme").also { disconnect() } })
            server.open("/theme.js").run { assertEquals(200, responseCode); assertTrue(contentType.startsWith("text/javascript")); disconnect() }
        }
        // The page's own script and both pages use it.
        val js = File("src/main/assets/hub/theme.js").readText()
        assertTrue(js.contains("X-Qefto-Theme"))
        assertTrue(File("src/main/assets/hub/hub.js").readText().contains("followTheme(response)"))
        assertTrue(File("src/main/assets/hub/watch.js").readText().contains("followTheme(response)"))
    }

    @Test fun thePagesTakeTheThemeThePhoneShowsNotTheBrowsersMode() {
        val day = WebThemes.css(QeftoLooks.Jade, "body{}")
        assertTrue(day.contains(":root{")); assertTrue(!day.contains("@media"))
    }
}
