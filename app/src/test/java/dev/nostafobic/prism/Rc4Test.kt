package dev.nostafobic.prism

import android.app.Notification
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.cloud.CloudTransfer
import dev.nostafobic.prism.cloud.cloudNotice
import dev.nostafobic.prism.design.BannerAction
import dev.nostafobic.prism.design.GlassToastHost
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.ToastGlyph
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.design.TopBanner
import dev.nostafobic.prism.design.contrastRatio
import dev.nostafobic.prism.design.glyphInk
import dev.nostafobic.prism.design.toastParts
import dev.nostafobic.prism.design.toastSurface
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
 * rc4: the owner's rc2 test list, batch B: one toast at a time as a ColorOS 17-style floating card (a glyph that says
 * what happened, a title and a softer line), PRISM's own notices on the same card, notifications that read like
 * Brave's with Live Updates, and sending and receiving in the notification shade.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Rc4Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = compose.activity

    private fun frame(): Bitmap {
        compose.waitForIdle()
        val root = context.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        return bitmap
    }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // -----------------------------------------------------------------------------------------------------------------
    // Toasts (item 4)
    // -----------------------------------------------------------------------------------------------------------------

    @Test fun oneToastAtATimeTheNewestTakesItsPlace() {
        val toast = ToastState()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(look = PrismLooks.of("polar")) {
                Box(Modifier.fillMaxSize().background(PrismColors.Background)) {
                    GlassToastHost(toast, Modifier.align(Alignment.TopCenter).padding(PrismSpace.l))
                }
            }
        }
        for (text in listOf("Copied", "Removed from queue", "Starred: it's on Browse")) {
            toast.show(text)
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            compose.mainClock.advanceTimeBy(150)
        }
        compose.mainClock.advanceTimeBy(800)
        assertTrue(compose.onAllNodesWithText("Copied").fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodesWithText("Removed from queue").fetchSemanticsNodes().isEmpty())
        // Its title and its softer line.
        compose.onNodeWithText("Starred").assertExists()
        compose.onNodeWithText("It's on Browse").assertExists()
        assertEquals(ToastGlyph.Star, toast.current?.mark)
    }

    @Test fun aMessageIsATitleAndASofterLine() {
        assertEquals("Nothing to share" to "The folders are empty.", toastParts("Nothing to share: the folders are empty.", null))
        assertEquals("Receiving 3 files" to "They're saved in Received.", toastParts("Receiving 3 files. They're saved in Received.", null))
        assertEquals("Copied" to null, toastParts("Copied", null))
        assertEquals("Couldn't open Report.pdf." to null, toastParts("Couldn't open Report.pdf.", null))
        assertEquals("Saved" to "Report.zip", toastParts("Saved", "Report.zip"))
        // A time isn't a colon to split at, and nor is a long first sentence.
        assertEquals("Starts at 12:30" to null, toastParts("Starts at 12:30", null))
        val long = "This is a sentence that runs on much longer than any title should ever run on. Then more."
        assertEquals(long to null, toastParts(long, null))
    }

    @Test fun theGlyphSaysWhatHappened() {
        assertEquals(ToastGlyph.Copy, ToastGlyph.of("Copied", false))
        assertEquals(ToastGlyph.Delete, ToastGlyph.of("Removed from queue", false))
        assertEquals(ToastGlyph.Delete, ToastGlyph.of("Deleted 3 items", false))
        assertEquals(ToastGlyph.Unstar, ToastGlyph.of("Star removed", false))
        assertEquals(ToastGlyph.Star, ToastGlyph.of("Starred: it's on the Cloud's home", false))
        assertEquals(ToastGlyph.Upload, ToastGlyph.of("Uploading 3 apps", false))
        assertEquals(ToastGlyph.Download, ToastGlyph.of("Receiving 2 files. They're saved in Received.", false))
        assertEquals(ToastGlyph.Share, ToastGlyph.of("Shared with paired devices", false))
        assertEquals(ToastGlyph.Lock, ToastGlyph.of("The Safe now opens with the new PIN", false))
        assertEquals(ToastGlyph.Info, ToastGlyph.of("Pick files or folders to upload.", false))
        assertEquals(ToastGlyph.Done, ToastGlyph.of("Saved Report.zip", false))
        assertEquals(ToastGlyph.Error, ToastGlyph.of("Couldn't create that folder.", true))
    }

    @Test fun theGlyphReadsOnTheCardInEveryTheme() {
        for (look in PrismLooks.all) {
            val p = look.palette
            for (error in listOf(false, true)) {
                val ink = glyphInk(p, error)
                assertTrue("${look.key} error=$error ${contrastRatio(ink, toastSurface(p))}",
                    contrastRatio(ink, toastSurface(p)) >= 3f || ink == p.ink || ink == p.fault)
            }
        }
    }

    /** Each theme's card, with an action and without, an error, and a notice with a toast under it. */
    @Test fun lookAtTheCardsInFourThemes() {
        val toast = ToastState()
        var key by mutableStateOf("light")
        compose.setContent {
            PrismTheme(look = PrismLooks.of(key)) {
                Box(Modifier.fillMaxSize().background(PrismColors.Background)) {
                    // As in the frame: the notice, then the toast under it.
                    Column(Modifier.fillMaxWidth().padding(start = PrismSpace.l, end = PrismSpace.l, top = 40.dp)) {
                        TopBanner("p1", R.drawable.ic_download, "Pixel 8 sends 2 files", "IMG_1.jpg, IMG_2.jpg · 4.1 MB", onLater = {},
                            framed = false,
                            actions = listOf(BannerAction(R.drawable.ic_close, "Decline", danger = true) {},
                                BannerAction(R.drawable.ic_download, "Accept", primary = true) {}))
                        GlassToastHost(toast)
                    }
                }
            }
        }
        for (look in listOf("light", "voltage", "dark", "sorbet")) {
            key = look
            toast.show("Removed from queue", "Undo") {}
            compose.mainClock.advanceTimeBy(900)
            val notice = compose.onNodeWithText("Pixel 8 sends 2 files").fetchSemanticsNode().boundsInRoot
            val card = compose.onNodeWithText("Removed from queue").fetchSemanticsNode().boundsInRoot
            assertTrue("$look: the toast sits under the notice", card.top > notice.bottom)
            save(frame(), "rc4-cards-$look")
            toast.show("Couldn't open Report.pdf.", error = true)
            compose.mainClock.advanceTimeBy(900)
            save(frame(), "rc4-cards-$look-error")
        }
    }

    // -----------------------------------------------------------------------------------------------------------------
    // Notifications (items 5 and 11)
    // -----------------------------------------------------------------------------------------------------------------

    @Test fun sizesAndTimesReadLikeBrave() {
        assertEquals("18 MB", shortBytes(18_000_000))
        assertEquals("2.98 GB", shortBytes(2_980_000_000))
        assertEquals("3.5 MB", shortBytes(3_500_000))
        assertEquals("850 B", shortBytes(850))
        assertEquals("18 MB / 2.98 GB", bytesLine(18_000_000, 2_980_000_000))
        assertNull(bytesLine(10, -1))
        assertEquals("40 s left", shortLeft(40))
        assertEquals("5 min left", shortLeft(300))
        assertEquals("9.8 MB/s · 5 min left", paceLine(9_800_000f, 0, 2_940_000_000))
    }

    @Test fun cloudTransfersReadLikeBrave() {
        val moving = CloudTransfer("t1", "Holiday.mp4", upload = true, done = 18_000_000, total = 2_980_000_000, state = CloudTransfer.State.Running)
        val notice = cloudNotice(moving, more = 2, rate = 9_800_000f, slowed = false)
        assertEquals("Holiday.mp4", notice.title)
        assertEquals("18 MB / 2.98 GB · 2 more", notice.text)
        assertTrue(notice.sub!!.startsWith("9.8 MB/s · "))
        assertEquals(0, notice.percent)
        val slowed = cloudNotice(moving, more = 0, rate = null, slowed = true)
        assertEquals("Telegram is slowing uploads", slowed.sub)
        val waiting = cloudNotice(moving.copy(state = CloudTransfer.State.Waiting), more = 0, rate = null, slowed = false)
        assertEquals("Waiting", waiting.text)
        assertNull(waiting.percent)
    }

    @Test fun hubSendingAndReceivingHaveOneNotificationEach() {
        val pixel = ShareDevice("d1", "Pixel", host = false, app = false)
        val rows = listOf(
            Sharing.Outgoing(1, 1, "IMG_1.jpg", 1_000_000_000, pixel, Sharing.Phase.Done, done = 1_000_000_000),
            Sharing.Outgoing(2, 2, "IMG_2.jpg", 1_000_000_000, pixel, Sharing.Phase.Sending, done = 500_000_000),
            Sharing.Outgoing(3, 3, "IMG_3.jpg", 1_000_000_000, pixel, Sharing.Phase.Waiting),
        )
        val sending = HubTransferNotices.sending(rows, rate = 10_000_000f)!!
        assertEquals("Sending 2 files to Pixel", sending.title)
        assertEquals("IMG_2.jpg · 500 MB / 2.00 GB", sending.text)
        assertEquals("10 MB/s · 3 min left", sending.sub)
        assertEquals(25, sending.percent)
        val done = rows.map { it.copy(phase = Sharing.Phase.Done, done = it.size) }
        assertNull(HubTransferNotices.sending(done, null))
        assertEquals("Sent 3 files to Pixel", HubTransferNotices.sent(done)!!.first)

        val incoming = listOf(
            Sharing.Incoming("a", "Song.mp3", "audio/mpeg", 8_000_000, "host", "", Sharing.InPhase.Receiving, done = 2_000_000),
            Sharing.Incoming("b", "Asked.jpg", "image/jpeg", 1_000, "host", "", Sharing.InPhase.Asking),
        )
        val receiving = HubTransferNotices.receiving(incoming, null)!!
        assertEquals("Receiving a file from Hub phone", receiving.title)
        assertEquals("Song.mp3 · 2.0 MB / 8.0 MB", receiving.text)
        assertEquals("25%", receiving.chip)
    }

    @Test fun downloadsAskToBeLiveUpdates() {
        DownloadNotifications.channels(context)
        val notice = DownloadNotice("j1", "Mountain timelapse", "18 MB / 2.98 GB", 0, 42, true, "3.1 MB/s · 48 s left")
        val n = DownloadNotifications.live(context, notice)
        assertTrue(n.extras.getBoolean(LiveUpdate.REQUEST))
        assertEquals("Mountain timelapse", n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals("18 MB / 2.98 GB", n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        assertEquals("3.1 MB/s · 48 s left", n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString())
        assertTrue("the manifest asks for Live Updates",
            File("src/main/AndroidManifest.xml").readText().contains("android.permission.POST_PROMOTED_NOTIFICATIONS"))
    }
}
