package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.nostafobic.qefto.cloud.CloudLink
import dev.nostafobic.qefto.cloud.CloudNode
import dev.nostafobic.qefto.cloud.CloudPhase
import dev.nostafobic.qefto.cloud.CloudProblem
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.cloud.CloudTransfer
import dev.nostafobic.qefto.cloud.cloudProblem
import dev.nostafobic.qefto.cloud.linkQuiet
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

/**
 * beta51 (owner, HyperOS 4): the cloud's connection comes back on its own sooner and shows when it has ([linkQuiet],
 * [CloudProblem.Paused]), a Reconnect button, the phone maker's background switches ([PhoneMaker], [BackgroundSteps]),
 * full screen's swipe zones ([videoZone], [SwipeZones]) and a cloud file's progress while it opens ([Opening]).
 * Pictures: app/build/screenshots/beta51-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta51Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun fileDataMovingCountsAsConnected() {
        // Connecting since 0, nothing moved: stuck at 20 s.
        assertEquals(20_000L, linkQuiet(since = 0, heard = 0, now = 0))
        assertTrue(linkQuiet(since = 0, heard = 0, now = 25_000) < 0)
        // A download still moving 3 s ago: 17 s more before it counts as stuck.
        assertEquals(17_000L, linkQuiet(since = 0, heard = 22_000, now = 25_000))
        // Data from before it started connecting doesn't count.
        assertTrue(linkQuiet(since = 30_000, heard = 5_000, now = 52_000) < 0)
    }

    @Test fun aBlockedNetworkIsThePhonePausingQefto() {
        val ready = CloudPhase.Ready("me")
        assertEquals(CloudProblem.Paused, cloudProblem(ready, signedIn = true, ended = false, online = true, link = CloudLink.Fine, blocked = true))
        assertEquals(CloudProblem.Paused, cloudProblem(ready, signedIn = true, ended = false, online = true, link = CloudLink.Stuck, blocked = true))
        // Offline and signed out still say so first; nothing shows without an account.
        assertEquals(CloudProblem.Offline, cloudProblem(ready, signedIn = true, ended = false, online = false, link = CloudLink.Fine, blocked = true))
        assertEquals(CloudProblem.SignedOut, cloudProblem(ready, signedIn = true, ended = true, online = true, link = CloudLink.Fine, blocked = true))
        assertNull(cloudProblem(ready, signedIn = false, ended = false, online = true, link = CloudLink.Fine, blocked = true))
        assertNull(cloudProblem(ready, signedIn = true, ended = false, online = true, link = CloudLink.Fine, blocked = false))
        // Reconnect is offered where it can help.
        assertTrue(CloudProblem.Paused.reconnectable())
        assertTrue(CloudProblem.NoConnection.reconnectable())
        assertFalse(CloudProblem.Offline.reconnectable())
        assertFalse(CloudProblem.SignedOut.reconnectable())
    }

    @Test fun phoneMakersAreKnown() {
        assertEquals(PhoneMaker.Xiaomi, PhoneMaker.of("Xiaomi", "Redmi"))
        assertEquals(PhoneMaker.Xiaomi, PhoneMaker.of("Xiaomi", "POCO"))
        assertEquals(PhoneMaker.OnePlus, PhoneMaker.of("OnePlus", "OnePlus"))
        assertEquals(PhoneMaker.Oppo, PhoneMaker.of("OPPO", "OPPO"))
        assertEquals(PhoneMaker.Realme, PhoneMaker.of("realme", "realme"))
        assertEquals(PhoneMaker.Vivo, PhoneMaker.of("vivo", "iQOO"))
        assertEquals(PhoneMaker.Huawei, PhoneMaker.of("HUAWEI", "HUAWEI"))
        assertEquals(PhoneMaker.Honor, PhoneMaker.of("HONOR", "HONOR"))
        assertEquals(PhoneMaker.Samsung, PhoneMaker.of("samsung", "samsung"))
        assertEquals(PhoneMaker.Transsion, PhoneMaker.of("TECNO MOBILE LIMITED", "TECNO"))
        assertEquals(PhoneMaker.Transsion, PhoneMaker.of("INFINIX MOBILITY LIMITED", "Infinix"))
        assertEquals(PhoneMaker.Asus, PhoneMaker.of("asus", "asus"))
        assertEquals(PhoneMaker.Other, PhoneMaker.of("Google", "google"))
        assertFalse(PhoneMaker.Other.strict)
        assertTrue(PhoneMaker.Xiaomi.strict)
    }

    @Test fun eachMakerHasItsSteps() {
        val context = RuntimeEnvironment.getApplication()
        val xiaomi = BackgroundSteps.of(PhoneMaker.Xiaomi, context)
        assertEquals(listOf("autostart", "battery", "recents"), xiaomi.map { it.key })
        assertEquals("com.miui.securitycenter", xiaomi[0].screens.first().component?.packageName)
        assertEquals(context.packageName, xiaomi[1].screens.first().getStringExtra("package_name"))
        // A battery step ends with QEFTO's App info, which every phone has; locking in recents is by hand. 373: a list of
        // apps that may start on their own isn't in App info everywhere, so its step never ends there (Final373GuideTest).
        PhoneMaker.entries.forEach { maker ->
            BackgroundSteps.of(maker, context).forEach { step ->
                if (step.key == "recents") assertTrue(step.screens.isEmpty())
                else if (step.list != null) assertTrue(step.screens.none { it.action == android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS })
                else assertEquals(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, step.screens.last().action)
            }
        }
        assertEquals(listOf("battery"), BackgroundSteps.of(PhoneMaker.Other, context).map { it.key })
    }

    @Test fun fullScreenSwipeZonesAreQuarters() {
        // 2.1.0 rc3 list, part 3 (owner's item 16): brightness and volume take the outer quarters (they were thirds).
        assertEquals(VideoZone.Brightness, videoZone(10f, 900f))
        assertEquals(VideoZone.Brightness, videoZone(224f, 900f))
        assertEquals(VideoZone.Middle, videoZone(226f, 900f))
        assertEquals(VideoZone.Middle, videoZone(450f, 900f))
        assertEquals(VideoZone.Middle, videoZone(674f, 900f))
        assertEquals(VideoZone.Volume, videoZone(676f, 900f))
        assertEquals(VideoZone.Volume, videoZone(890f, 900f))
    }

    @Test fun aFileOpeningFollowsItsDownload() {
        val key = "Cloud:f1"
        val others = CloudTransfer("u", "x", upload = true, done = 5, total = 10, state = CloudTransfer.State.Running)
        assertEquals(Opening(), openingFrom(listOf(others), key))
        assertEquals(Opening(waiting = true), openingFrom(listOf(others, CloudTransfer("d", "a.pdf", false, total = 100, node = key)), key))
        assertEquals(Opening(0.42f), openingFrom(listOf(CloudTransfer("d", "a.pdf", false, done = 4_271, total = 10_000, state = CloudTransfer.State.Running, node = key)), key))
        // Finished or failed downloads are not this one.
        assertEquals(Opening(), openingFrom(listOf(CloudTransfer("d", "a.pdf", false, done = 1, total = 1, state = CloudTransfer.State.Done, node = key)), key))
        assertEquals("Downloading to open · 42%", Opening(0.42f).label())
        assertEquals("Opening…", Opening(done = true).label())
    }

    @Test fun connectionCards() {
        var reconnects = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(dark = true) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).verticalScroll(rememberScrollState()).padding(QeftoSpace.l),
                    verticalArrangement = Arrangement.spacedBy(QeftoSpace.l)) {
                    ConnectionCard(CloudProblem.NoConnection, PhoneMaker.Xiaomi, reconnecting = false, onReconnect = { reconnects++ }, onGuide = {})
                    ConnectionCard(CloudProblem.Paused, PhoneMaker.Xiaomi, reconnecting = true, onReconnect = {}, onGuide = {})
                    ConnectionCard(null, PhoneMaker.Xiaomi, reconnecting = false, onReconnect = {}, onGuide = {}, onLater = {})
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithText("Reconnect").performClick()
        compose.mainClock.advanceTimeBy(300)
        assertEquals(1, reconnects)
        compose.onNodeWithText("Reconnecting…").assertExists()
        compose.onNodeWithText("Keep Qefto Cloud connected").assertExists()
        shoot("beta51-connection-cards")
    }

    @Test fun xiaomiGuide() = guide(PhoneMaker.Xiaomi, dark = true, done = setOf("autostart"), name = "beta51-guide-xiaomi")
    @Test fun samsungGuideLight() = guide(PhoneMaker.Samsung, dark = false, done = emptySet(), name = "beta51-guide-samsung-light")

    private fun guide(maker: PhoneMaker, dark: Boolean, done: Set<String>, name: String) {
        val context = RuntimeEnvironment.getApplication()
        val opened = ArrayList<String>()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(dark = dark) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).verticalScroll(rememberScrollState()).padding(QeftoSpace.l)) {
                    GuideSteps(maker, BackgroundSteps.of(maker, context), done, unrestricted = false, open = { opened += it.key }, markDone = {}, openBattery = {})
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithText("Android battery optimization").assertExists()
        shoot(name)
    }

    @Test fun swipeZones() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(dark = true) {
                Box(Modifier.fillMaxSize().background(Color(0xFF1B2433))) { SwipeZones(VideoZone.Volume, Modifier.fillMaxSize(), intro = true) }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Jump\nswipe sideways").assertExists()
        shoot("beta51-swipe-zones")
    }

    @Test fun openingRows() {
        val doc = CloudNode("a", "root", "Contract scan.pdf", folder = false, encrypted = true, size = 18_400_000, mime = "application/pdf")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(dark = true) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(QeftoSpace.l), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                    CloudEntryRow(doc, 0, CloudSpace.Cloud, selecting = false, selected = false, onClick = {})
                    CloudEntryRow(doc.copy(id = "b", name = "Notes.docx"), 0, CloudSpace.Cloud, selecting = false, selected = false, onClick = {}, opening = Opening())
                    CloudEntryRow(doc.copy(id = "c", name = "Statement.xlsx"), 0, CloudSpace.Cloud, selecting = false, selected = false, onClick = {}, opening = Opening(0.42f))
                    CloudEntryRow(doc.copy(id = "d", name = "Big book.epub"), 0, CloudSpace.Cloud, selecting = false, selected = false, onClick = {}, opening = Opening(waiting = true))
                    CloudEntryRow(doc.copy(id = "e", name = "Slides.pptx"), 0, CloudSpace.Cloud, selecting = false, selected = false, onClick = {}, opening = Opening(done = true))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        compose.onNodeWithText("Downloading to open · 42%").assertExists()
        shoot("beta51-opening-rows")
    }

    private fun shoot(name: String) {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
