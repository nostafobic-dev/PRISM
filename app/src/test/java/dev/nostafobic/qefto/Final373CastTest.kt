package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import dev.nostafobic.qefto.ui.shell.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * 2.1.0 (373), the owner's point 3: the screen share says Starting and Stopping from the tap, the page changes once, and
 * the closing is off the main thread. Pictures: app/build/screenshots/373-cast-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Final373CastTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var runtime: HubRuntime? = null

    @After fun forget() {
        ScreenCastService.turned.value = null
        HubService.current.value = null; runtime?.close()
        Sharing.hosting(null); Sharing.reset()
    }

    private fun hosting(): HubRuntime = HubRuntime(RuntimeEnvironment.getApplication(), port = 0).also {
        it.access.pair("Firefox", it.access.issue("pair").code, "192.168.1.41")
        it.access.pair("Galaxy Tab", it.access.issue("pair").code, "192.168.1.40", app = true)
        runtime = it
        HubService.current.value = it
        Sharing.hosting(HostRoom(it.access, it.library, it.board))
    }

    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { devicesAnswer(); Thread.sleep(50); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); compose.mainClock.advanceTimeBy(50) }
        compose.waitForIdle()
    }

    private fun page(tab: Destination) {
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoApp(GrabStore.get(compose.activity), Incoming(), {}, tab) }
        settle(2_000)
    }

    /** The page with the sheet's window over it, as on the phone. */
    private fun shoot(name: String) {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle {
            val canvas = Canvas(bitmap)
            root.draw(canvas)
            val windows = Class.forName("android.view.WindowManagerGlobal").let { c ->
                @Suppress("UNCHECKED_CAST")
                c.getDeclaredField("mViews").apply { isAccessible = true }.get(c.getMethod("getInstance").invoke(null)) as List<android.view.View>
            }
            windows.filter { it !== root && it.isShown && it is ViewGroup }.forEach { v ->
                val at = IntArray(2); v.getLocationOnScreen(at)
                canvas.save(); canvas.translate(at[0].toFloat(), at[1].toFloat()); v.draw(canvas); canvas.restore()
            }
        }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    private fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun turn(now: CastTurn?) { ScreenCastService.turned.value = now }

    @Test fun startingAndStoppingStayInPlaceAndThePageChangesOnce() {
        val hub = hosting(); page(Destination.HubBroadcast)
        compose.onNodeWithText("Screen").performClick(); settle(600)
        assertTrue(shows("New broadcast")); button("Share my screen").performScrollTo()
        shoot("373-cast-1-new")
        turn(CastTurn.Starting); settle(500)
        assertTrue(shows("Starting…")); assertTrue(shows("Getting your screen ready"))
        assertFalse("what can't be used is left out for TalkBack", shows("Share my screen"))
        shoot("373-cast-2-starting")
        // The broadcast is there before its first picture: the page waits for that.
        val feed = ScreenFeed(audio = false)
        hub.broadcast.startScreen("Holiday pictures", feed, 8); settle(1_500)
        feed.configureVideo(880, 1920, byteArrayOf(0, 0, 0, 1, 0x67, 0x42, 0, 0x1f, 0, 0, 0, 1, 0x68, 0x01))
        assertTrue(shows("Starting…")); assertFalse(shows("Holiday pictures"))
        turn(null); settle(1_200)
        assertTrue(shows("Holiday pictures")); assertTrue(shows("Nobody has joined yet.")); assertFalse(shows("Starting…"))
        shoot("373-cast-3-live")

        turn(CastTurn.Stopping); settle(400)
        assertTrue(shows("Stopping…")); assertTrue(shows("Closing the screen share"))
        // Ended underneath, and still the same page until it's done.
        hub.broadcast.stop(); settle(1_500)
        assertTrue(shows("Stopping…")); assertFalse(shows("New broadcast"))
        shoot("373-cast-4-stopping")
        turn(null); settle(1_200)
        assertTrue(shows("New broadcast")); assertFalse(shows("Stopping…"))
    }

    @Test fun stopEndsTheBroadcastAndSaysSo() {
        val hub = hosting()
        val feed = ScreenFeed(audio = false)
        hub.broadcast.startScreen("My screen", feed, 8)
        val service = Robolectric.buildService(ScreenCastService::class.java).create()
        ScreenCastService.stop(RuntimeEnvironment.getApplication())
        assertEquals(CastTurn.Stopping, ScreenCastService.turn.value)
        service.get().onStartCommand(shadowOf(RuntimeEnvironment.getApplication()).nextStartedService, 0, 1)
        settle(300)
        assertNull(hub.broadcast.current); assertTrue(feed.closed)
        assertEquals("Stopping is there long enough to be read", CastTurn.Stopping, ScreenCastService.turn.value)
        settle(1_000)
        assertNull(ScreenCastService.turn.value); assertNull(ScreenCastService.state.value)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
        assertNull(ScreenCastService.turn.value)
    }

    @Test fun aShareThatCantStartGoesBackAtOnce() {
        turn(CastTurn.Starting)
        val service = Robolectric.buildService(ScreenCastService::class.java).create()
        service.get().onStartCommand(android.content.Intent(), 0, 1)
        assertNull(ScreenCastService.turn.value)
        assertTrue(ScreenCaster.lastError.contains("Start the hub first"))
        ScreenCaster.lastError = ""
    }
}
