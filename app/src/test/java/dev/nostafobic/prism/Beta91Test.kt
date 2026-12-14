package dev.nostafobic.prism

import android.app.Notification
import android.app.NotificationManager
import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.ui.shell.LocalPagePadding
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * beta91 (owner's last test before the stable release): Continue watching as a tinted band that runs to the screen's
 * edges, sharper previews, and sharing that keeps you posted: a ring in the top bar while files move, texts and
 * broadcasts announced like files (no accept step), "Saved to Received · Open", Retry, PRISM in Android's share sheet,
 * and the web pages in the phone's own day and night themes. Pictures: app/build/screenshots/beta91-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta91Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val context get() = compose.activity
    private var time = 5_000_000L
    private val access = HubAccess { time }

    @Before fun clean() { Sharing.reset(); RoomNotices.reset(); ReceivedNotice.reset() }
    @After fun forget() { Sharing.hosting(null); Sharing.reset(); RoomNotices.reset(); IncomingAlert.onScreen(false) }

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

    private fun idle(max: Int = 100, until: () -> Boolean = { false }) {
        var n = 0
        while (n++ < max) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50)); Thread.sleep(5); if (until()) return }
    }

    private fun video(n: Int) = LibraryItem(Uri.parse("content://media/external/video/media/$n"), "Dark S01E0$n.mkv", "video/x-matroska",
        700_000_000, 1_700_000_000_000 + n, "Video", 1920, 1080, 3_000_000)

    // -----------------------------------------------------------------------------------------------------------------
    // Media and files
    // -----------------------------------------------------------------------------------------------------------------

    @Test fun continueWatchingHasBigCardsThatRunToTheEdge() {
        // beta92 (owner chose "Just bigger cards" over beta91's tinted band): no background, bigger cards with how much is left.
        PlaybackMemory.forgetAll(context)
        PlaybackMemory.savePosition(context, PlaybackMemory.key("Dark S01E01.mkv"), "Dark S01E01.mkv", video(1).uri.toString(), 1_620_000, 3_000_000, true)
        compose.setContent {
            PrismTheme(dark = true) {
                CompositionLocalProvider(LocalPagePadding provides PaddingValues(horizontal = 20.dp)) {
                    Column(Modifier.fillMaxSize().background(PrismColors.Background).padding(horizontal = 20.dp, vertical = 40.dp)) {
                        ContinueWatching(listOf(video(1), video(2), video(3))) {}
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        assertTrue(compose.onAllNodesWithText("Continue watching").fetchSemanticsNodes().isNotEmpty())
        assertTrue("how much is left", compose.onAllNodesWithText("23 min left").fetchSemanticsNodes().isNotEmpty())
        val shot = frame()
        save(shot, "beta92-continue-cards")
        val density = context.resources.displayMetrics.density
        val offset = IntArray(2).also { context.findViewById<android.view.View>(android.R.id.content).getLocationInWindow(it) }[1]
        val title = compose.onNodeWithText("Continue watching").fetchSemanticsNode().boundsInRoot
        val page = shot.getPixel(shot.width / 2, offset + (20 * density).toInt())
        // No band: beside the title, the page's own colour right to the edges.
        assertEquals(page, shot.getPixel(2, offset + title.center.y.toInt()))
        assertEquals(page, shot.getPixel(shot.width - 3, offset + title.center.y.toInt()))
        assertTrue(title.left >= 20 * density)
        // Bigger cards (280 dp), the first lined up with the page, the second running past the right edge.
        val first = compose.onNodeWithText("Dark S01E01").fetchSemanticsNode().boundsInRoot
        assertTrue(first.left >= 20 * density - 1)
        val card = compose.onAllNodesWithContentDescriptionText("Continue Dark S01E01")
        assertTrue(card.isNotEmpty())
        assertEquals(280f * density, card.first().boundsInRoot.width, 2f)
        val width = context.window.decorView.width
        val second = compose.onAllNodesWithText("Dark S01E02").fetchSemanticsNodes().first().boundsInRoot
        assertTrue("the second card runs past the right edge", second.left + 280 * density > width)
        PlaybackMemory.forgetAll(context)
    }

    @Test fun previewsAreSharper() {
        assertEquals(480, dev.nostafobic.prism.files.PhoneFiles.THUMB_PX) // beta94: the short side, from the picture itself
        assertEquals(720, dev.nostafobic.prism.cloud.Cloud.PREVIEW_PX)
        val big = Bitmap.createBitmap(4000, 3000, Bitmap.Config.ARGB_8888)
        val jpeg = dev.nostafobic.prism.cloud.Cloud.previewJpeg(big)
        val back = android.graphics.BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
        assertEquals(720, back.width); assertEquals(540, back.height)
        // A small picture isn't blown up.
        val small = dev.nostafobic.prism.cloud.Cloud.previewJpeg(Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888))
        assertEquals(300, android.graphics.BitmapFactory.decodeByteArray(small, 0, small.size).width)
    }

    // -----------------------------------------------------------------------------------------------------------------
    // The top ring
    // -----------------------------------------------------------------------------------------------------------------

    private val laptop = ShareDevice("d1", "Laptop", false, false)
    private val tablet = ShareDevice("d2", "Tablet", false, true)

    @Test fun theRingAddsUpWhatsMovingBothWays() {
        assertNull(transferTotals(emptyList(), emptyList()))
        // Waiting for a yes isn't moving yet.
        assertNull(transferTotals(listOf(Sharing.Outgoing(1, 1, "a.mp4", 100, laptop, Sharing.Phase.Asking)), emptyList()))
        val receiving = Sharing.Incoming("x", "b.jpg", "image/jpeg", 400, "host", "PRISM phone", Sharing.InPhase.Receiving, done = 100)
        val one = transferTotals(emptyList(), listOf(receiving))!!
        assertEquals(1, one.count); assertTrue(one.receiving); assertEquals(0.25f, one.progress, 0.001f)
        // A joined phone sending to another PRISM phone: its upload is the first half, the other phone taking it the second.
        val up = Sharing.Outgoing(2, 2, "c.mkv", 1000, tablet, Sharing.Phase.Sending, done = 500)
        assertEquals(0.25f, transferTotals(listOf(up), emptyList())!!.progress, 0.001f)
        val taking = up.copy(phase = Sharing.Phase.Delivering, done = 500)
        assertEquals(0.75f, transferTotals(listOf(taking), emptyList())!!.progress, 0.001f)
        // To a browser it's done once uploaded: the whole bar is the upload.
        val browser = Sharing.Outgoing(3, 3, "d.pdf", 1000, laptop, Sharing.Phase.Sending, done = 500)
        assertEquals(0.5f, transferTotals(listOf(browser), emptyList())!!.progress, 0.001f)
        // Both ways at once: one total, three files, and it opens on Receive.
        val all = transferTotals(listOf(taking, browser), listOf(receiving))!!
        assertEquals(3, all.count); assertTrue(all.receiving)
        assertEquals((750 + 500 + 100) / 2400f, all.progress, 0.001f)
    }

    @Test fun theRingSitsInTheTopBarAndOpensShare() {
        val outgoing = MutableStateFlow(listOf(Sharing.Outgoing(1, 1, "Holiday.mp4", 1000, laptop, Sharing.Phase.Sending, done = 300)))
        val incoming = MutableStateFlow(emptyList<Sharing.Incoming>())
        var opened: Boolean? = null
        compose.mainClock.autoAdvance = false
        compose.setContent {
            PrismTheme(dark = true) {
                Box(Modifier.fillMaxSize().background(PrismColors.Background)) {
                    Row(Modifier.align(Alignment.TopEnd).padding(PrismSpace.l), horizontalArrangement = Arrangement.spacedBy(PrismSpace.s),
                        verticalAlignment = Alignment.CenterVertically) {
                        TransferRing(outgoing, incoming) { opened = it }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        assertTrue(compose.onAllNodesWithText("2").fetchSemanticsNodes().isEmpty())
        save(frame(), "beta91-ring-one")
        incoming.value = listOf(Sharing.Incoming("x", "b.jpg", "image/jpeg", 1000, "host", "PRISM phone", Sharing.InPhase.Receiving, done = 700))
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(1_500)
        assertTrue("two files: the number shows", compose.onAllNodesWithText("2").fetchSemanticsNodes().isNotEmpty())
        save(frame(), "beta91-ring-two")
        compose.onNodeWithContentDescription("Receiving 2 files", substring = true).performClick()
        assertEquals(true, opened)
        // Done: it shows a tick for a moment, then goes.
        outgoing.value = emptyList(); incoming.value = emptyList()
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(400)
        assertTrue(compose.onAllNodesWithContentDescriptionText("Transfers done").isNotEmpty())
        compose.mainClock.advanceTimeBy(2_000)
        assertTrue(compose.onAllNodesWithContentDescriptionText("Transfers done").isEmpty())
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithContentDescriptionText(text: String) =
        onAllNodes(androidx.compose.ui.test.hasContentDescription(text, substring = true)).fetchSemanticsNodes()

    // -----------------------------------------------------------------------------------------------------------------
    // Texts and broadcasts
    // -----------------------------------------------------------------------------------------------------------------

    /** A room that only looks: what the hub says is set by the test. */
    private class Looking : ShareRoom {
        override val me = "me"
        override suspend fun look() = RoomState(me, emptyList(), emptyList())
        override suspend fun offer(to: String, file: ShareFile) = ""
        override suspend fun upload(id: String, file: ShareFile, progress: (Long) -> Unit) = Unit
        override suspend fun answer(id: String, yes: Boolean) = Unit
        override suspend fun withdraw(id: String) = Unit
        override suspend fun fetch(id: String, into: File, progress: (Long) -> Unit) = Unit
        override suspend fun collected(id: String) = Unit
        override suspend fun clip(text: String) = Unit
    }

    private val hub = ShareDevice("host", "Rahim's Pixel", true, true)
    private fun state(clips: List<RoomClip>, broadcast: RoomBroadcast? = null) = RoomState("me", listOf(hub, laptop), emptyList(), broadcast, clips)

    @Test fun textsAndBroadcastsComeAsNoticesInPrism() {
        IncomingAlert.onScreen(true)
        val room = Looking()
        val old = RoomClip("c1", "d1", "Laptop", "from before")
        RoomNotices.look(context, room, state(listOf(old)))
        assertTrue("what was there when it joined isn't news", RoomNotices.shown.value.isEmpty())
        val mine = RoomClip("c2", "me", "This phone", "my own")
        val link = RoomClip("c3", "d1", "Laptop", "https://example.com/watch?v=1")
        RoomNotices.look(context, room, state(listOf(link, mine, old)))
        val text = RoomNotices.shown.value.single() as RoomNotices.Text
        assertEquals("Laptop", text.fromName); assertEquals("https://example.com/watch?v=1", text.text)
        RoomNotices.look(context, room, state(listOf(link, mine, old), RoomBroadcast("b1", "Movie night", 3, false, false)))
        val live = RoomNotices.shown.value.last() as RoomNotices.Live
        assertEquals("Rahim's Pixel", live.who); assertEquals("Movie night", live.title); assertEquals("3 videos to watch", live.detail)
        // The same broadcast isn't announced twice.
        RoomNotices.look(context, room, state(listOf(link, mine, old), RoomBroadcast("b1", "Movie night", 3, false, false)))
        assertEquals(2, RoomNotices.shown.value.size)

        val toast = ToastState()
        compose.setContent {
            PrismTheme(dark = true) {
                CompositionLocalProvider(LocalToast provides toast) {
                    Box(Modifier.fillMaxSize().background(PrismColors.Background)) { IncomingFiles() }
                }
            }
        }
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithText("Text from Laptop").fetchSemanticsNodes().isNotEmpty())
        save(frame(), "beta91-text-notice")
        compose.onNodeWithText("Copy").performClick()
        val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
        assertEquals("https://example.com/watch?v=1", clip?.getItemAt(0)?.text?.toString())
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithText("Rahim's Pixel is live").fetchSemanticsNodes().isNotEmpty())
        save(frame(), "beta91-live-notice")
        // The broadcast ended: its notice goes with it.
        RoomNotices.look(context, room, state(listOf(link, mine, old)))
        assertTrue(RoomNotices.shown.value.isEmpty())
    }

    @Test fun outsidePrismTheyAreNotificationsWithCopyAndWatch() {
        val manager = context.getSystemService(NotificationManager::class.java)
        val room = Looking()
        RoomNotices.look(context, room, state(emptyList()))
        assertFalse(IncomingAlert.visible)
        RoomNotices.look(context, room, state(listOf(RoomClip("c9", "d1", "Laptop", "The wifi password is on the fridge")),
            RoomBroadcast("b2", "Screen", 0, true, false)))
        assertTrue("nothing in PRISM's own banner", RoomNotices.shown.value.isEmpty())
        val posted = shadowOf(manager).allNotifications
        val text = posted.first { it.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == "Text from Laptop" }
        assertEquals("The wifi password is on the fridge", text.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(listOf("Copy"), text.actions.map { it.title.toString() })
        // On the lock screen, only who sent it.
        assertEquals(Notification.VISIBILITY_PRIVATE, text.visibility)
        assertNull(text.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT))
        val live = posted.first { it.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == "Rahim's Pixel is live" }
        assertEquals(listOf("Watch"), live.actions.map { it.title.toString() })
        // Copy, from the notification: on the clipboard, and the notification goes.
        val copy = shadowOf(text.actions.first().actionIntent).savedIntent
        ShareActionReceiver().onReceive(context, copy)
        assertEquals("The wifi password is on the fridge", context.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString())
        assertTrue(shadowOf(manager).allNotifications.none { it.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == "Text from Laptop" })
        // A link also gets Open.
        RoomNotices.look(context, room, state(listOf(RoomClip("c10", "d1", "Laptop", "https://example.com")), RoomBroadcast("b2", "Screen", 0, true, false)))
        val linkNote = shadowOf(manager).allNotifications.first { it.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == "Text from Laptop" }
        assertEquals(listOf("Copy", "Open"), linkNote.actions.map { it.title.toString() })
    }

    @Test fun theHubPhoneHearsTextsFromItsDevicesAndShowsThemOnReceive() = runBlocking<Unit> {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val board = HubBoard { time }
        val peer = access.session(access.pair("Laptop", access.issue("pair").code, "10.0.0.8"))
        Sharing.hosting(HostRoom(access, library, board))
        withTimeout(10_000) { Sharing.devices.first { list -> list.any { it.id == peer.id } } }
        board.post(peer, "meeting at 6")
        val clips = withTimeout(10_000) { Sharing.clips.first { it.isNotEmpty() } }
        assertEquals("meeting at 6", clips.single().text)
        assertEquals("host", Sharing.me)
        // The hub phone's own texts aren't announced to itself, and it can post from Android's share sheet.
        Sharing.postText("sent from the share sheet")
        assertEquals("sent from the share sheet", board.list().first().text)
        assertEquals("host", board.list().first().fromId)
    }

    // -----------------------------------------------------------------------------------------------------------------
    // Saved, retry and the share sheet
    // -----------------------------------------------------------------------------------------------------------------

    @Test fun aSavedFileSaysSoWithOpen() {
        val manager = context.getSystemService(NotificationManager::class.java)
        ReceivedNotice.saved(context, SavedFile(Uri.parse("content://media/external/downloads/7"), "Holiday.jpg"))
        val one = shadowOf(manager).allNotifications.single()
        assertEquals("Received a file", one.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals("Saved to Received", one.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString())
        assertEquals("Holiday.jpg", one.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(listOf("Open"), one.actions.map { it.title.toString() })
        val open = shadowOf(one.contentIntent).savedIntent
        assertEquals(Intent.ACTION_VIEW, open.action)
        assertEquals("image/jpeg", open.type)
        assertTrue(open.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertNull("no names on the lock screen", one.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT))
        ReceivedNotice.saved(context, SavedFile(Uri.parse("content://media/external/downloads/8"), "Notes.pdf"))
        val two = shadowOf(manager).allNotifications.single()
        assertEquals("Received 2 files", two.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals("Notes.pdf, Holiday.jpg", two.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
    }

    @Test fun aStoppedOrFailedSendCanGoAgain() = runBlocking<Unit> {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val phone = access.session(access.pair("Pixel", access.issue("pair").code, "10.0.0.2", app = true))
        Sharing.hosting(HostRoom(access, library))
        val device = withTimeout(10_000) { Sharing.devices.first { list -> list.any { it.id == phone.id } } }.first { it.id == phone.id }
        val file = temp.newFile("app.apk").apply { writeBytes(ByteArray(5_000) { 7 }) }
        Sharing.send(listOf(ShareFile("app.apk", file.length(), "application/vnd.android.package-archive", temp = true) { file }), listOf(device))
        val asking = withTimeout(10_000) { Sharing.outgoing.first { list -> list.any { it.phase == Sharing.Phase.Asking } } }.single()
        Sharing.stop(asking.batch)
        assertEquals(Sharing.Phase.Stopped, Sharing.outgoing.value.single().phase)
        assertTrue("kept to send again", file.exists())
        assertTrue(Sharing.canRetry(Sharing.outgoing.value))
        assertTrue(Sharing.retry(asking.batch))
        val again = withTimeout(10_000) { Sharing.outgoing.first { list -> list.single().phase == Sharing.Phase.Asking && list.single().offer != asking.offer } }.single()
        assertEquals(phone.id, again.to.id)
        withTimeout(10_000) { while (library.offered(phone.id).size < 2) delay(50) }
        // Stopped and cleared: the copy goes, and there's nothing to send again.
        Sharing.stop(again.batch)
        Sharing.clearFinished()
        withTimeout(5_000) { while (file.exists()) delay(20) }
        assertFalse(Sharing.retry(again.batch))
    }

    // -----------------------------------------------------------------------------------------------------------------
    // The web pages in the phone's themes
    // -----------------------------------------------------------------------------------------------------------------

    @Test fun theWebPagesShowThePhonesThemeOfNow() {
        val rules = File("src/main/assets/hub/themed.css").readText()
        // beta94: one theme, the one the phone shows, whatever mode the browser is in (it was a light and a dark block).
        // rc18: plain Light and Dark keep the pages' own colours and fonts; only their textures come (Rc18Test).
        listOf(PrismLooks.Light, PrismLooks.Dark).forEach { plain ->
            val css = WebThemes.css(plain, rules)
            assertFalse("${plain.name} keeps the pages' colours", css.contains("--ground") || css.contains("@font-face") || css.contains(rules.trim()))
        }
        val day = WebThemes.css(PrismLooks.Zest, rules)
        val night = WebThemes.css(PrismLooks.Cognac, rules)
        assertFalse(day.contains("prefers-color-scheme")); assertFalse(night.contains("prefers-color-scheme"))
        // rc25 (N-295): Zest's page is the generated #F8F4DF (docs/redesign/theme-roles.json), no longer its lemon yellow.
        assertTrue(day.contains("--accent:#954bf6")); assertTrue(day.contains("--ground:#f8f4df")); assertTrue(day.contains("--caps:uppercase"))
        assertTrue(night.contains("--accent:#d8304a")); assertTrue(night.contains("--ground:#1a110c")); assertTrue(night.contains("color-scheme:dark"))
        assertTrue(day.contains("font-family:\"PRISM Day Display\";src:url(\"/font/theme_rubik_900.ttf\")"))
        assertTrue(night.contains("font-family:\"PRISM Night Text\";src:url(\"/font/theme_karla_400.ttf\")"))
        val css = day
        // Every theme's fonts are there to serve.
        PrismLooks.all.filter { it.themed }.forEach { look ->
            val (display, text) = WebThemes.faces.getValue(look.type)
            (display + text).forEach { face -> context.resources.openRawResource(face.res).use { assertTrue(it.read() >= 0) } }
        }
        File("build/web").mkdirs()
        File("build/web/theme.css").writeText(css)
    }

}

/** beta91 (owner: "Send from any app"): PRISM in Android's share sheet, in an activity of its own. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Beta91ShareSheetTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createEmptyComposeRule()
    @get:Rule val temp = TemporaryFolder()
    private val context get() = org.robolectric.RuntimeEnvironment.getApplication()
    private var time = 5_000_000L
    private val access = HubAccess { time }

    @After fun forget() { Sharing.hosting(null); Sharing.reset() }

    private fun save(bitmap: Bitmap, name: String) {
        val folder = File(System.getProperty("prism.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun idle(max: Int = 100, until: () -> Boolean = { false }) {
        var n = 0
        while (n++ < max) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(50)); Thread.sleep(5); if (until()) return }
    }

    /** Another app's files, lent through its own content provider, as the share sheet hands them over. */
    class LentFiles : ContentProvider() {
        override fun onCreate() = true
        override fun getType(uri: Uri) = "text/plain"
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor =
            MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).apply { addRow(arrayOf<Any>(uri.lastPathSegment!!, file(uri).length())) }
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY)
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
        private fun file(uri: Uri) = File(folder, uri.lastPathSegment!!)
        companion object { lateinit var folder: File }
    }

    @Test fun androidsShareSheetSendsFilesFromOtherAppsToTheHub() = runBlocking<Unit> {
        LentFiles.folder = temp.newFolder()
        File(LentFiles.folder, "notes.txt").writeText("lent by another app")
        Robolectric.setupContentProvider(LentFiles::class.java, "test.lent")
        val library = HubLibrary(temp.newFolder(), access) { time }
        val phone = access.session(access.pair("Pixel", access.issue("pair").code, "10.0.0.2", app = true))
        Sharing.hosting(HostRoom(access, library))
        withTimeout(10_000) { Sharing.devices.first { list -> list.any { it.id == phone.id } } }
        // rc28: the share sheet's windows wait for the privacy policy to be agreed to (Rc28Test checks that).
        PrivacyPolicy.accept(context)
        // PRISM's own files and raw paths are refused; only the other app's file goes.
        val intent = Intent(context, HubSendActivity::class.java).setAction(Intent.ACTION_SEND_MULTIPLE).setType("*/*")
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(Uri.parse("content://test.lent/notes.txt"),
                Uri.parse("file:///data/data/dev.nostafobic.prism/files/secret"), Uri.parse("content://${context.packageName}.files/cache/x")))
        val scenario = androidx.test.core.app.ActivityScenario.launch<HubSendActivity>(intent)
        compose.waitForIdle()
        assertTrue("one file, named", compose.onAllNodesWithText("notes.txt").fetchSemanticsNodes().isNotEmpty())
        scenario.onActivity { activity ->
            val root = activity.window.decorView
            val shot = Bitmap.createBitmap(root.width.coerceAtLeast(1), root.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            root.draw(Canvas(shot)); save(shot, "beta91-share-sheet")
        }
        // One device in the hub: it's chosen; Send copies the file in and sends it.
        compose.onNodeWithText("Send").performClick()
        idle(200) { Sharing.outgoing.value.isNotEmpty() }
        val row = withTimeout(10_000) { Sharing.outgoing.first { it.isNotEmpty() } }.single()
        assertEquals("notes.txt", row.name)
        withTimeout(10_000) { while (library.offered(phone.id).isEmpty()) delay(50) }
        assertEquals("lent by another app", library.offered(phone.id).single().file.readText())
    }
}

/** The hub serving the theme over its own HTTPS, as the other hub tests do (plain JVM). */
class Beta91HubTest {
    @get:Rule val temp = TemporaryFolder()
    private var time = 5_000_000L
    private val access = HubAccess { time }

    @Test fun theHubServesTheThemeAndOnlyItsFonts() {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val css = WebThemes.css(PrismLooks.Matcha, "body{}")
        val routes = object : HubRoutes by transferRoutes(access, library, { time }) {
            override fun theme() = css
            override fun font(name: String) = WebThemes.fonts[name]?.let { java.io.ByteArrayInputStream(ByteArray(4_000) { 1 }) }
        }
        TestHub(routes).use { server ->
            server.open("/theme.css").run {
                assertEquals(200, responseCode); assertTrue(contentType.startsWith("text/css"))
                assertEquals(css, inputStream.bufferedReader().readText()); disconnect()
            }
            server.open("/font/theme_fraunces_700.ttf").run {
                assertEquals(200, responseCode); assertEquals("font/ttf", contentType); assertTrue(inputStream.readBytes().size > 1000); disconnect()
            }
            assertEquals(404, server.status("/font/hub.css.ttf", null))
            assertEquals(404, server.status("/font/../index.html", null))
        }
    }
}
