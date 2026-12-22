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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import dev.nostafobic.qefto.cloud.ChannelMessage
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudOp
import dev.nostafobic.qefto.cloud.CloudPhase
import dev.nostafobic.qefto.cloud.CloudProfile
import dev.nostafobic.qefto.cloud.close
import dev.nostafobic.qefto.cloud.openForTest
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.Side
import org.junit.After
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
import org.robolectric.shadows.ShadowStatFs
import java.io.File
import java.io.RandomAccessFile

/**
 * The checkup's E23 (docs/redesign/CHECKUP-2.1.0.md): every tab of the four sides, and a folder on the phone and in the
 * cloud, on a small phone with larger text (360 × 640 dp, text 1.3), drawn by the real app. Each page has its heading,
 * and nothing that can be tapped reaches past the screen's sides. Pictures: app/build/screenshots/small-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
class CheckupPart3Test {
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val context get() = compose.activity.applicationContext
    private val store get() = GrabStore.get(compose.activity)
    private val july = 1_784_500_000_000L
    private var tab by mutableStateOf(Destination.Download)

    private fun noAccounts() { Cloud.live().forEach { Cloud.forget(it.accountId)?.close() }; CloudAccounts.resetForTest(context) }

    @Before fun start() {
        noAccounts()
        FakeMedia.rows.clear()
        Robolectric.buildContentProvider(FakeMedia::class.java).create("media")
        PhoneFiles.accessCheck = { true }
        Tips.setOn(context, false)
        store.setPreferences { it.copy(theme = "light", dayLook = "light") }
    }

    @After fun done() {
        noAccounts()
        FakeMedia.rows.clear()
        PhoneFiles.accessCheck = { Environment.isExternalStorageManager() }
        Tips.setOn(context, true)
        store.setPreferences { it.copy(theme = "system", dayLook = "light") }
    }

    @Test fun media() = side(Side.Media)

    @Test fun hub() = side(Side.Hub)

    @Test fun files() {
        val root = Environment.getExternalStorageDirectory()
        ShadowStatFs.registerStats(root, 31_250_000, 9_800_000, 9_800_000)
        val folder = File(root, "Download").apply { mkdirs() }
        FILES.forEachIndexed { i, (name, size, mime) ->
            val f = File(folder, name)
            RandomAccessFile(f, "rw").use { it.setLength(size) }
            FakeMedia.rows += FakeMedia.Row(f, mime, july + i)
        }
        side(Side.Files) { open("Download"); check("files-folder", "Download") }
    }

    @Test fun cloud() {
        val index = CloudIndex().apply {
            apply(CloudOp.MakeFolder("h", CloudIndex.ROOT, "Holiday 2026", true, july), 1)
            FILES.forEachIndexed { i, (name, size, mime) ->
                apply(CloudOp.AddFile("f$i", "h", name, size, mime, july + i, "%064x".format(i), true, ByteArray(32), listOf(9L), at = july + i), 2L + i)
            }
        }
        val cloud = Cloud.of(context, CloudAccounts.FIRST)
        // Not marked as connected: the pages would start Telegram's library, which can't run here.
        cloud.profileState.value = CloudProfile("Ratri", "ratri")
        cloud.phaseState.value = CloudPhase.Ready("Ratri")
        cloud.openForTest(CloudEngine(NoChannel(), CloudCrypto.randomKey(), temp.newFolder(), index = index), null, null)
        side(Side.Cloud) { open("Cloud Explorer"); open("Holiday 2026"); check("cloud-folder", "Holiday 2026") }
    }

    /** Every tab of [side], then [more] from its first one. */
    private fun side(side: Side, more: () -> Unit = {}) {
        val tabs = Destination.entries.filter { it.side == side }
        tab = tabs.first()
        compose.mainClock.autoAdvance = false
        compose.setContent { key(tab) { QeftoApp(store, Incoming(), {}, tab) } }
        tabs.forEach { compose.runOnIdle { tab = it }; pass(); check(it.route) }
        compose.runOnIdle { tab = tabs.first() }; pass()
        more()
    }

    /** Takes the page's picture; it has a heading ([title] when given) and no button, row or field reaches past the sides. */
    private fun check(name: String, title: String? = null) {
        save("small-$name")
        val headings = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNodes()
            .mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") }
        assertTrue("$name: headings $headings", if (title == null) headings.isNotEmpty() else title in headings)
        val width = compose.activity.window.decorView.width
        val outside = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            .filter { it.positionInRoot.x < -1f || it.positionInRoot.x + it.size.width > width + 1f }
            .map { n -> (n.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()) to n.positionInRoot.x }
        assertTrue("$name: past the sides $outside", outside.isEmpty())
    }

    private fun open(text: String) {
        for (i in 0 until 40) { if (compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()) break; pass() }
        // Not performClick: with the clock held, scrolling to it first would never end.
        compose.onAllNodesWithText(text).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        pass()
    }

    /** Lets the page settle. */
    private fun pass() = repeat(3) {
        compose.mainClock.advanceTimeBy(500)
        Thread.sleep(100)
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    private fun save(name: String) {
        val window = compose.activity.window; val root = window.decorView
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        var result = -1
        PixelCopy.request(window, picture, { result = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        if (result != PixelCopy.SUCCESS) compose.runOnIdle { root.draw(Canvas(picture)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private class NoChannel : CloudBackend {
        override val maxPart: Long = 1L shl 30
        override suspend fun sendText(text: String) = 1L
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit) = 1L
        override suspend fun messages() = emptyList<ChannelMessage>()
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File = error("no files here")
        override suspend fun delete(ids: List<Long>) = Unit
        override suspend fun release(id: Long) = Unit
        override suspend fun texts(after: Long) = emptyList<Pair<Long, String>>()
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) = Unit
    }

    private companion object {
        val FILES = listOf(Triple("Boat tickets.pdf", 412_000L, "application/pdf"), Triple("Cox's Bazar sunrise at the beach.mp4", 184_300_000L, "video/mp4"),
            Triple("Group photo.jpg", 3_800_000L, "image/jpeg"), Triple("Road playlist.m4a", 7_400_000L, "audio/mp4"), Triple("Trip budget.txt", 2_100L, "text/plain"))
    }
}
