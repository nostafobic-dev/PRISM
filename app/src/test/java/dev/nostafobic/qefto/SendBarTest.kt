package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.SENT_HOLD_MS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * N-356 (the owner, 2026-12-21: "Keep Share's Send bar until delivered"): after Send, Share › Send's bar stays and says
 * what happens: Sending (or waiting for a yes), Sent with the sweep and the check once every device has the files, then
 * it goes; declined or failed, the reason and Retry until Retry or ×; × hides it. Pictures: app/build/screenshots/sendbar-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class SendBarTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val pixel = ShareDevice("p1", "Pixel", host = false, app = true)
    private val laptop = ShareDevice("b1", "Laptop", host = false, app = false)
    private val hub = ShareDevice("host", "", host = true, app = true)

    private fun row(batch: Long, to: ShareDevice, phase: Sharing.Phase, done: Long = 0, size: Long = 1_000, message: String = "") =
        Sharing.Outgoing(batch * 10 + to.id.hashCode().toLong() % 7, batch, "file$batch.mp4", size, to, phase, done, message)

    // -----------------------------------------------------------------------------------------------------------------
    // The state, as a pure function
    // -----------------------------------------------------------------------------------------------------------------

    @Test fun waitingForAYesUntilADeviceHasAcceptedAny() {
        // Before the offers are even made, and while they wait: "Waiting for Pixel to accept", not a flash of Sending.
        val waiting = sendState(listOf(row(1, pixel, Sharing.Phase.Waiting), row(2, pixel, Sharing.Phase.Waiting)))
        assertEquals(SendKind.Sending, waiting.kind)
        assertEquals("Waiting for Pixel to accept", waiting.line)
        assertEquals("Waiting for Pixel to accept", sendState(listOf(row(1, pixel, Sharing.Phase.Asking), row(2, pixel, Sharing.Phase.Waiting))).line)
        assertEquals("Waiting for 2 devices to accept", sendState(listOf(row(1, pixel, Sharing.Phase.Asking), row(1, laptop, Sharing.Phase.Asking))).line)
        // Accepted (waiting for its turn to upload) counts as going.
        val accepted = sendState(listOf(row(1, pixel, Sharing.Phase.Asking, message = Sharing.READY), row(2, pixel, Sharing.Phase.Asking, message = Sharing.READY)))
        assertEquals("Sending 2 files to Pixel", accepted.line)
        assertEquals(2, accepted.files)
        assertEquals(2_000L, accepted.bytes)
    }

    @Test fun sendingCountsTheUploadAndTheirDownloadAsHalves() {
        // Half uploaded = a quarter; 371: to a browser too, since it's sent once it's saved there.
        val phone = sendState(listOf(row(1, pixel, Sharing.Phase.Sending, done = 500)))
        assertEquals("Sending 1 file to Pixel", phone.line)
        assertEquals(0.25f, phone.progress, 0.001f)
        assertEquals(0.75f, sendState(listOf(row(1, pixel, Sharing.Phase.Delivering, done = 500))).progress, 0.001f)
        assertEquals(0.25f, sendState(listOf(row(1, laptop, Sharing.Phase.Sending, done = 500))).progress, 0.001f)
        // The hub phone's own file to a browser has no upload: the browser's download is all of it.
        assertEquals(0.5f, sendState(listOf(row(1, laptop, Sharing.Phase.Delivering, done = 500))).progress, 0.001f)
        assertEquals(0.75f, sendState(listOf(row(1, laptop, Sharing.Phase.Delivering, done = 500).copy(uploaded = true))).progress, 0.001f)
        // Weighed by size: a delivered 3 kB file and a 1 kB one not started yet are 75 %.
        val two = sendState(listOf(row(1, pixel, Sharing.Phase.Done, done = 3_000, size = 3_000), row(2, pixel, Sharing.Phase.Asking, message = Sharing.READY)))
        assertEquals(0.75f, two.progress, 0.001f)
        assertEquals("Sending 2 files to Pixel", two.line)
        // An app's APK has no size until it's made: then each file counts the same.
        assertEquals(0.5f, sendState(listOf(row(1, pixel, Sharing.Phase.Done, size = -1), row(2, pixel, Sharing.Phase.Waiting, size = -1))).progress, 0.001f)
        // Several devices, and this phone's own hub by its name.
        assertEquals("Sending 1 file to 2 devices", sendState(listOf(row(1, pixel, Sharing.Phase.Sending), row(1, laptop, Sharing.Phase.Done))).line)
        assertEquals("Sending 1 file to Hub phone", sendState(listOf(row(1, hub, Sharing.Phase.Sending))).line)
    }

    @Test fun sentOnlyWhenEveryDeviceHasEveryFile() {
        val one = sendState(listOf(row(1, pixel, Sharing.Phase.Done), row(2, pixel, Sharing.Phase.Done)))
        assertEquals(SendKind.Sent, one.kind)
        assertEquals("Sent to Pixel", one.line)
        assertEquals(1f, one.progress, 0f)
        assertEquals("Sent to 2 devices", sendState(listOf(row(1, pixel, Sharing.Phase.Done), row(1, laptop, Sharing.Phase.Done))).line)
        // 371 (point 10): a browser that said yes hasn't got it yet.
        assertEquals("Waiting for Laptop to save it", sendState(listOf(row(1, pixel, Sharing.Phase.Done), row(1, laptop, Sharing.Phase.Ready))).line)
        assertEquals("Waiting for Laptop to save them", sendState(listOf(row(1, laptop, Sharing.Phase.Ready), row(2, laptop, Sharing.Phase.Ready))).line)
        assertEquals("Sending 2 files to Laptop", sendState(listOf(row(1, laptop, Sharing.Phase.Ready), row(2, laptop, Sharing.Phase.Delivering))).line)
        // Still going to one of them: not Sent yet.
        assertEquals(SendKind.Sending, sendState(listOf(row(1, pixel, Sharing.Phase.Done), row(1, laptop, Sharing.Phase.Delivering))).kind)
    }

    @Test fun someDeliveredIsPartialWithTheFirstReason() {
        val oneOfTwo = sendState(listOf(row(1, pixel, Sharing.Phase.Done), row(1, laptop, Sharing.Phase.Declined)))
        assertEquals(SendKind.Partial, oneOfTwo.kind)
        assertEquals("Sent to 1 of 2", oneOfTwo.line)
        assertEquals("Laptop declined", oneOfTwo.reason)
        // One device, some files: counted in files.
        val files = sendState(listOf(row(1, pixel, Sharing.Phase.Done), row(2, pixel, Sharing.Phase.Done), row(3, pixel, Sharing.Phase.Failed, message = "Disconnected")))
        assertEquals("Sent 2 of 3 files", files.line)
        assertEquals("Didn't reach Pixel: Disconnected", files.reason)
        // Several devices, none got everything.
        assertEquals("Partly sent", sendState(listOf(row(1, pixel, Sharing.Phase.Done), row(2, pixel, Sharing.Phase.Declined),
            row(1, laptop, Sharing.Phase.Failed), row(2, laptop, Sharing.Phase.Done))).line)
    }

    @Test fun noneDeliveredSaysWhoAndWhy() {
        val declined = sendState(listOf(row(1, pixel, Sharing.Phase.Declined)))
        assertEquals(SendKind.Failed, declined.kind)
        assertEquals("Pixel declined", declined.line)
        assertEquals("", declined.reason)
        // The hub's words, without their closing full stop in the one-line note.
        val late = sendState(listOf(row(1, pixel, Sharing.Phase.Failed, message = "Not accepted within 5 minutes.")))
        assertEquals("Didn't reach Pixel", late.line)
        assertEquals("Not accepted within 5 minutes", late.reason)
        assertEquals("Didn't reach Hub phone", sendState(listOf(row(1, hub, Sharing.Phase.Failed))).line)
    }

    @Test fun stoppedFromTheListOrClearedTheBarJustGoes() {
        assertEquals(SendKind.Stopped, sendState(listOf(row(1, pixel, Sharing.Phase.Stopped), row(2, pixel, Sharing.Phase.Stopped))).kind)
        // You stopped the rest: it isn't a failure to tell you about.
        assertEquals(SendKind.Stopped, sendState(listOf(row(1, pixel, Sharing.Phase.Done), row(2, pixel, Sharing.Phase.Stopped))).kind)
        assertEquals(SendKind.Stopped, sendState(emptyList()).kind)
        // But declined beside stopped still says so.
        assertEquals(SendKind.Failed, sendState(listOf(row(1, pixel, Sharing.Phase.Stopped), row(2, pixel, Sharing.Phase.Declined))).kind)
    }

    @Test fun shareScreenFollowsWhatItSent() {
        val code = File(listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }, "dev/nostafobic/qefto/ShareScreen.kt").readText()
        // The bar says it now; no toast at the tap, and no buzz before it's delivered.
        assertFalse("no Sending toast", "toast.show(\"Sending" in code)
        val send = code.substringAfter("fun send() {").substringBefore("\n    }\n")
        assertFalse("no confirm buzz on the tap", "confirm(" in send)
        assertTrue("Send keeps the batches", "val batches = Sharing.send(" in send && "sent = batches" in send)
        // One bar for picking and following, so the shell doesn't swap bars at the tap.
        assertTrue("one bar lambda for both", "DisposableEffect(picking || following)" in code)
    }

    // -----------------------------------------------------------------------------------------------------------------
    // The bar
    // -----------------------------------------------------------------------------------------------------------------

    @Test fun sentShowsTheCheckThenTheBarGoes() {
        compose.mainClock.autoAdvance = false
        var shown by mutableStateOf(true)
        val sent = sendState(listOf(row(1, pixel, Sharing.Phase.Done), row(2, pixel, Sharing.Phase.Done)))
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Light) {
                if (shown) SendFollowBar(sent, retry = null, hide = { shown = false })
            }
        }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        compose.onNodeWithText("Sent to Pixel").assertExists()
        // The button's merged node: the check with "Sent", not Send, and it can't be tapped.
        compose.onNodeWithText("Sent").assert(hasText("Send").not()).assertIsNotEnabled()
        assertTrue(shown)
        compose.mainClock.advanceTimeBy(SENT_HOLD_MS)
        compose.waitForIdle()
        assertFalse("the bar went after the check", shown)
        compose.onNodeWithText("Sent to Pixel").assertDoesNotExist()
    }

    @Test fun failedShowsRetryAndHidesWithX() {
        compose.mainClock.autoAdvance = false
        var shown by mutableStateOf(true)
        var retried = 0
        val failed = sendState(listOf(row(1, pixel, Sharing.Phase.Failed, message = "Disconnected")))
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Light) {
                if (shown) SendFollowBar(failed, retry = { retried++ }, hide = { shown = false })
            }
        }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        compose.onNodeWithText("Didn't reach Pixel").assertExists()
        compose.onNodeWithText("Disconnected").assertExists()
        compose.onNodeWithText("Send").assertDoesNotExist()
        // It stays: long after the Sent bar would have gone.
        compose.mainClock.advanceTimeBy(SENT_HOLD_MS * 2)
        compose.waitForIdle()
        assertTrue(shown)
        compose.onNodeWithText("Retry").performClick()
        compose.waitForIdle()
        assertEquals(1, retried)
        compose.onNodeWithContentDescription("Hide").performClick()
        compose.waitForIdle()
        assertFalse("× hides it", shown)
    }

    @Test fun whileSendingXSaysItCarriesOn() {
        compose.mainClock.autoAdvance = false
        var shown by mutableStateOf(true)
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Light) {
                if (shown) SendFollowBar(sendState(listOf(row(1, pixel, Sharing.Phase.Sending, done = 900))), retry = null, hide = { shown = false })
            }
        }
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        compose.onNodeWithText("Send").assertIsNotEnabled()
        compose.onNodeWithText("45%", substring = true).assertExists()
        compose.onNodeWithContentDescription("Hide; sending carries on in the list").performClick()
        compose.waitForIdle()
        assertFalse(shown)
    }

    @Test fun picturesInLightAndDark() {
        compose.mainClock.autoAdvance = false
        val mb = 1_048_576L
        val states = listOf(
            "waiting" to sendState(listOf(row(1, pixel, Sharing.Phase.Asking, size = 40 * mb), row(2, pixel, Sharing.Phase.Asking, size = 8 * mb))),
            "sending" to sendState(listOf(row(1, pixel, Sharing.Phase.Delivering, done = 22 * mb, size = 40 * mb), row(2, pixel, Sharing.Phase.Asking, message = Sharing.READY, size = 8 * mb))),
            "sent" to sendState(listOf(row(1, pixel, Sharing.Phase.Done, size = 40 * mb), row(2, pixel, Sharing.Phase.Done, size = 8 * mb))),
            "partial" to sendState(listOf(row(1, pixel, Sharing.Phase.Done, size = 40 * mb), row(1, laptop, Sharing.Phase.Declined, size = 40 * mb))),
            "failed" to sendState(listOf(row(1, pixel, Sharing.Phase.Failed, size = 40 * mb, message = "Disconnected"))),
        )
        compose.setContent {
            Column(Modifier.fillMaxSize()) {
                listOf(QeftoLooks.Light, QeftoLooks.Dark).forEach { look ->
                    QeftoTheme(look = look) {
                        Column(Modifier.fillMaxWidth().weight(1f).background(QeftoColors.Background).padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.SpaceEvenly) {
                            states.forEach { (_, state) ->
                                val hidden = remember { mutableStateOf(false) }
                                if (!hidden.value) SendFollowBar(state, retry = if (state.kind == SendKind.Failed || state.kind == SendKind.Partial) ({}) else null, hide = { })
                            }
                        }
                    }
                }
            }
        }
        // The sweep mid-way, the failures' shimmer gone, then the check settled.
        shot("sendbar-1-sweep", 300)
        shot("sendbar-2-settled", 900)
    }

    /** A small phone with larger text (ColorOS's, as the hub pages are checked): one line each, cut with an ellipsis. */
    @Test @Config(qualifiers = "w328dp-h640dp-xxhdpi", fontScale = 1.3f)
    fun pictureOnASmallPhoneWithLargerText() {
        compose.mainClock.autoAdvance = false
        val mb = 1_048_576L
        compose.setContent {
            QeftoTheme(look = QeftoLooks.Light) {
                Column(Modifier.fillMaxSize().background(QeftoColors.Background).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SendFollowBar(sendState(listOf(row(1, pixel, Sharing.Phase.Asking, size = 40 * mb))), retry = null, hide = {})
                    SendFollowBar(sendState(listOf(row(1, pixel, Sharing.Phase.Sending, done = 9 * mb, size = 40 * mb), row(2, pixel, Sharing.Phase.Waiting, size = mb))), retry = null, hide = {})
                    SendFollowBar(sendState(listOf(row(1, pixel, Sharing.Phase.Done, size = 40 * mb))), retry = null, hide = {})
                    SendFollowBar(sendState(listOf(row(1, pixel, Sharing.Phase.Failed, size = 40 * mb, message = "Not accepted within 5 minutes."))), retry = {}, hide = {})
                }
            }
        }
        shot("sendbar-3-small-phone", 900)
        compose.onNodeWithText("Sent").assertExists()
        compose.onNodeWithText("Retry").assertExists()
        // The state line takes two lines here, whole, and the note gives way; the short ones keep theirs.
        compose.onNodeWithText("Waiting for Pixel to accept").assertExists()
        compose.onNodeWithText("1 file · 42 MB").assertExists()
    }

    private fun shot(name: String, advance: Long) {
        compose.mainClock.advanceTimeBy(advance)
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
