package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import dev.nostafobic.qefto.cloud.CloudTransfer
import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLang
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.ui.shell.Destination
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 2.1.1 part 3 (N-407): Transfers and an opened send, drawn: light and dark, Bangla, a narrow phone with large text. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi")
class TransfersScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @After fun forget() { QeftoLang.set(RuntimeEnvironment.getApplication(), Lang.English); Sharing.reset(); Transfers.reset() }

    private val mb = 1_000_000L
    private val tablet = ShareDevice("t", "Tablet", host = false, app = true)
    private val laptop = ShareDevice("l", "Laptop", host = false, app = false)
    private fun out(key: Long, name: String, size: Long, phase: Sharing.Phase, to: ShareDevice, send: Long, done: Long = 0, message: String = "", over: Long = 0) =
        Sharing.Outgoing(key, key, name, size, to, phase, done, message, uploaded = true, send = send, at = key.toInt(), over = over)

    private val sizes = listOf(3, 4, 3, 180, 5, 3, 90, 2, 6, 4, 3, 4, 60, 3, 2, 5).map { it * mb }
    private fun name(i: Int) = if (sizes[i] > 50 * mb) "VID_20261${i}.mp4" else "IMG_20261${i}.jpg"

    private fun cards(): List<SendCard> {
        val going = sizes.flatMapIndexed { i, size -> listOf(
            out(i.toLong(), name(i), size, if (i < 3) Sharing.Phase.Done else if (i == 5) Sharing.Phase.Failed else if (i == 3) Sharing.Phase.Delivering else Sharing.Phase.Waiting, tablet, 1, if (i == 3) 70 * mb else 0, if (i == 5) "The file didn't check out. Send it again." else ""),
            out(100L + i, name(i), size, Sharing.Phase.Asking, laptop, 1)) }
        val failed = List(8) { out(200L + it, "Scan $it.pdf", (it + 1) * mb, if (it == 2 || it == 6) Sharing.Phase.Failed else Sharing.Phase.Done, tablet, 2, message = if (it == 2 || it == 6) "Stopped by Tablet" else "", over = 1_700_000_000_000) }
        val done = listOf(out(300, "Rent agreement 2026.pdf", 2 * mb, Sharing.Phase.Done, laptop, 3, over = 1_700_000_000_000))
        val tag = SendTag("s", 0, 5)
        val came = List(5) { Sharing.Incoming("c$it", "Holiday $it.jpg", "image/jpeg", (it + 2) * mb, "k", "Kitchen tablet", Sharing.InPhase.Asking, send = tag.copy(at = it)) }
        val cloud = List(30) { CloudTransfer("b$it", "IMG_$it.jpg", upload = true, done = if (it < 12) 4 * mb else if (it == 12) 2 * mb else 0, total = 4 * mb,
            state = if (it < 12) CloudTransfer.State.Done else if (it == 12) CloudTransfer.State.Running else CloudTransfer.State.Waiting, backup = true, batch = "b", title = "Camera") }
        val titles = CardTitles()
        return ordered(sentCards(going + failed + done, titles, canRetry = { true }) + cameCards(came, titles) + cloudCards(cloud.map { "1" to it }, emptyList(), titles))
    }

    private var look by mutableStateOf("light")
    private var scale by mutableStateOf(1f)
    private var list by mutableStateOf<List<SendCard>?>(null)
    private var shown by mutableStateOf(0)

    private fun page() {
        list = cards()
        compose.setContent {
            CompositionLocalProvider(LocalToast provides remember { ToastState() }, LocalDensity provides Density(LocalDensity.current.density, scale)) {
                QeftoTheme(look = QeftoLooks.of(look)) { Box(Modifier.fillMaxSize().background(QeftoColors.Background)) { key(shown) { TransfersPage(list, {}, {}) } } }
            }
        }
        compose.waitForIdle()
    }

    private fun save(name: String) {
        compose.waitForIdle()
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun scrollTo(text: String) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text, substring = true))

    @Test fun theListAndAnOpenedSend() {
        page()
        assertTrue(shows("Kitchen tablet wants to send you this")); assertTrue(shows("Accept"))
        for (one in listOf("light", "dark", "zest", "cobalt")) { compose.runOnUiThread { look = one }; save("n407-transfers-$one") }
        compose.runOnUiThread { look = "light" }
        scrollTo("Rent agreement 2026.pdf"); save("n407-transfers-end")
        assertTrue(shows("Finished")); assertTrue(shows("2 files didn't go. Stopped by Tablet"))
        scrollTo("16 photos and videos")
        compose.onNodeWithText("16 photos and videos").performClick()
        for (one in listOf("light", "dark")) { compose.runOnUiThread { look = one }; save("n407-opened-$one") }
        for (group in listOf("Didn't go", "Now", "Next")) assertTrue(group, shows(group))
        assertTrue("each device has its own", shows("Laptop"))
        compose.onNodeWithText("Laptop").performClick(); compose.waitForIdle()
        assertTrue(shows("Waiting for Laptop to accept"))
    }

    @Test fun someOfWhatIsAskedCanBeLeftOut() {
        page()
        compose.onNodeWithText("5 photos").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Accept").assertIsEnabled()
        compose.onNodeWithText("Holiday 1.jpg").performClick(); compose.waitForIdle()
        assertTrue(shows("4 of 5 picked"))
        compose.onNodeWithText("Accept 4").assertIsEnabled()
        save("n407-asks")
    }

    @Test fun viewsShowTheirOwnSide() {
        page()
        compose.onNodeWithText("Backup").performClick(); compose.waitForIdle()
        assertTrue(shows("Camera")); assertEquals(0, compose.onAllNodesWithText("5 photos").fetchSemanticsNodes().size)
        compose.onNodeWithText("Receiving").performClick(); compose.waitForIdle()
        assertTrue(shows("5 photos")); assertEquals(0, compose.onAllNodesWithText("Camera").fetchSemanticsNodes().size)
        compose.runOnUiThread { list = emptyList() }; compose.waitForIdle()
        assertTrue(shows("Nothing here")); save("n407-empty")
        // Read at the start, nothing's known yet: it doesn't say that nothing is there.
        compose.runOnUiThread { list = null; shown++ }; compose.waitForIdle()
        assertTrue(!shows("Nothing here"))
    }

    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi") fun narrowWithLargeText() {
        scale = 1.6f
        page(); save("n407-narrow")
        compose.onNodeWithText("5 photos").performClick(); save("n407-narrow-asks")
    }

    @Test fun inBangla() {
        QeftoLang.set(RuntimeEnvironment.getApplication(), Lang.Bangla)
        page(); save("n407-bangla")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Rent agreement", substring = true)); save("n407-bangla-end")
        assertTrue("no English left", listOf("Finished", "To ", "Sent", "Clear", "didn't go").none { shows(it) })
    }

    @Test fun theMarkOpensTransfersOnEverySide() {
        assertEquals(setOf(Destination.MediaTransfers, Destination.HubTransfers, Destination.CloudTransfers, Destination.FilesTransfers), Destination.entries.filter { it.transfers }.toSet())
        assertTrue(Destination.entries.filter { it.transfers }.none { it.tab })
    }
}
