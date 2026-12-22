package dev.nostafobic.qefto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.nostafobic.qefto.cloud.AccountPlace
import dev.nostafobic.qefto.cloud.ChannelMessage
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudNode
import dev.nostafobic.qefto.cloud.CloudSource
import dev.nostafobic.qefto.cloud.PhoneSpace
import dev.nostafobic.qefto.cloud.openForTest
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.files.PhoneFiles
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.random.Random

/**
 * 2.1.0 (371), part 4, point 4 (the owner's pick A): Free up space is one list, largest first, every file with a round tick;
 * an unticked file never leaves the phone. Pictures: app/build/screenshots/371-freeup-*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class Final371FreeUpTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val first = AccountPlace(CloudAccounts.FIRST)

    @Before fun before() { PhoneFiles.accessCheck = { true }; clear() }
    @After fun after() { Cloud.get(context).openForTest(null, null, null); clear() }

    private fun clear() {
        PhoneFiles.root.listFiles()?.forEach { it.deleteRecursively() }
        PhoneSpace.forget(context, first, PhoneSpace.freed(context, first).map { it.path }.toSet())
    }

    // --- Which files go ------------------------------------------------------------------------------------------------

    private fun copy(path: String, size: Long) = CloudAccounts.FIRST to PhoneSpace.Copy(File(PhoneFiles.root, path),
        CloudNode("n-$path", CloudIndex.ROOT, path.substringAfterLast('/'), folder = false, encrypted = true, size = size))

    @Test fun largestFirstAndOnlyTheTickedOnesGo() {
        val free = FreeUp(listOf(copy("a/small.jpg", 10), copy("b/Twin.jpg", 500), copy("a/big.mp4", 9_000), copy("a/twin.jpg", 500), copy("a/alpha.jpg", 500)))
        assertEquals(listOf("big.mp4", "alpha.jpg", "twin.jpg", "Twin.jpg", "small.jpg"), free.rows.map { it.second.file.name })
        assertEquals("all of them to begin with", free.rows, free.going); assertEquals(ToggleableState.On, free.all); assertEquals(10_510L, free.bytes)
        val big = free.rows[0].second; val twin = free.rows[2].second
        free.toggle(big)
        assertEquals(free.rows.drop(1), free.going); assertEquals(ToggleableState.Indeterminate, free.all); assertEquals(1_510L, free.bytes)
        // The other file of the same name in another folder isn't it.
        free.toggle(twin)
        assertEquals(listOf("alpha.jpg", "Twin.jpg", "small.jpg"), free.going.map { it.second.file.name })
        free.toggle(big); free.toggle(twin); assertEquals(free.rows, free.going)
        // All files: off with everything ticked, on again from some or none.
        free.toggleAll(); assertTrue(free.going.isEmpty()); assertEquals(ToggleableState.Off, free.all); assertEquals(0L, free.bytes)
        free.toggle(big); assertEquals(listOf(big), free.going.map { it.second })
        free.toggleAll(); assertEquals(free.rows, free.going)
    }

    // --- The list ------------------------------------------------------------------------------------------------------

    private fun settle(ms: Long) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { Thread.sleep(50); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); compose.mainClock.advanceTimeBy(100) }
        compose.waitForIdle()
    }

    /** Runs everything until [check] holds. */
    private fun until(seconds: Int = 20, check: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000L
        while (!check()) { if (System.currentTimeMillis() > end) fail("timed out"); settle(100) }
    }

    @Suppress("UNCHECKED_CAST")
    private fun windows() = Class.forName("android.view.WindowManagerGlobal").let { c ->
        c.getDeclaredField("mViews").apply { isAccessible = true }.get(c.getMethod("getInstance").invoke(null)) as List<View>
    }

    /** The page with the sheet's window over it, as on the phone. */
    private fun shoot(name: String) {
        val root = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle {
            val canvas = Canvas(bitmap)
            root.draw(canvas)
            windows().filter { it !== root && it.isShown && it is ViewGroup }.forEach { v ->
                val at = IntArray(2); v.getLocationOnScreen(at)
                canvas.save(); canvas.translate(at[0].toFloat(), at[1].toFloat()); v.draw(canvas); canvas.restore()
            }
        }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val box = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)
    private fun row(name: String): SemanticsNodeInteraction = compose.onNode(hasText(name) and box)
    private fun rows() = compose.onAllNodes(box).fetchSemanticsNodes().size
    private fun SemanticsNodeInteraction.is_(state: ToggleableState) = assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, state))
    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    private fun shows(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun picture(file: File, from: Int, to: Int) {
        file.parentFile!!.mkdirs()
        val bitmap = Bitmap.createBitmap(160, 120, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 160f, 120f, from, to, Shader.TileMode.CLAMP) })
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** As many files as the owner's phone had: videos, photos (some with a real picture), a document and an app. */
    private fun many(): FreeUp {
        val shots = (0 until 78).map { copy("Pictures/Screenshots/Screenshot_2026-12-${"%02d".format(21 - it / 8)}-10-${"%02d".format(it % 60)}-12_4c81e07ab95fd2c61e3470b1.png", 900_000L - it * 9_000) }
        val top = listOf(copy("DCIM/Camera/VID_20261212_184210.mp4", 2_100_000_000), copy("DCIM/Camera/IMG_20261212_104502.jpg", 9_300_000), copy("Download/Lecture 07, the whole recording with questions.mp4", 640_000_000),
            copy("Bus timetable.pdf", 2_400_000), copy("Download/IMG_20261130_101010.jpg", 7_100_000), copy("Download/Notes.apk", 5_000_000), copy("Music/Evening.mp3", 6_200_000))
        picture(File(PhoneFiles.root, "DCIM/Camera/IMG_20261212_104502.jpg"), 0xFF24506B.toInt(), 0xFFE9A15B.toInt())
        picture(File(PhoneFiles.root, "Download/IMG_20261130_101010.jpg"), 0xFF2E5B3C.toInt(), 0xFFCFE3B0.toInt())
        return FreeUp((shots + top).shuffled(Random(3)))
    }

    private fun sheet(free: FreeUp, dark: Boolean, delete: (List<Pair<String, PhoneSpace.Copy>>) -> Unit = {}) {
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoTheme(dark = dark) { FreeUpSheet(free, many = false, close = {}, delete = delete) } }
        settle(1_200)
    }

    @Test fun everyFileCanBeReachedAndLeftOut() {
        val free = many()
        var deleted: List<Pair<String, PhoneSpace.Copy>>? = null
        sheet(free, dark = true) { deleted = it }
        assertTrue("the title says how much", shows("Free up 2.8 GB?"))
        row("All files").is_(ToggleableState.On)
        assertEquals("All files and the five largest", 6, rows())
        val tops = free.rows.take(5).map { row(it.second.file.name).getBoundsInRoot().top }
        assertEquals("largest first", tops.sorted(), tops)
        compose.onNode(hasText("Camera", substring = true) and hasText("VID_20261212_184210.mp4")).assertExists()
        shoot("371-freeup-1-list")

        // The biggest stays: the title, the count and the red button follow.
        row("VID_20261212_184210.mp4").performClick(); settle(500)
        row("VID_20261212_184210.mp4").is_(ToggleableState.Off); row("All files").is_(ToggleableState.Indeterminate)
        assertTrue(shows("Free up 713 MB?")); button("Delete 84 files").assertIsEnabled()
        shoot("371-freeup-2-one-stays")

        // All of them: the pop-up's top moves up without a jump, and only the rows in view are made.
        val title = { compose.onNodeWithText("Free up 713 MB?").getBoundsInRoot().top.value }
        val before = title()
        button("Show all 85 files").performClick()
        val path = listOf(before) + List(60) { compose.mainClock.advanceTimeByFrame(); title() }
        val way = abs(path.last() - before)
        assertTrue("the list opens: $path", way > 60f)
        assertTrue("and doesn't jump: $path", path.zipWithNext { a, b -> abs(b - a) }.max() <= way * 0.25f)
        settle(400)
        assertTrue("only what's in view is there: ${rows()}", rows() in 7..30)
        shoot("371-freeup-3-all")
        val list = compose.onNode(hasScrollToIndexAction())
        val titleAt = title(); val deleteAt = button("Delete 84 files").getBoundsInRoot().top
        list.performScrollToIndex(86); settle(300)
        val last = free.rows.last().second
        assertTrue("the last one is a long scroll away", rows() < 30); row(last.file.name).is_(ToggleableState.On)
        assertEquals("the title stays", titleAt, title(), 0.5f); assertEquals("and the buttons", deleteAt, button("Delete 84 files").getBoundsInRoot().top)
        row(last.file.name).performClick(); settle(400)
        shoot("371-freeup-4-end")
        // Short again, from the top.
        button("Show fewer").performClick(); settle(900)
        assertEquals(6, rows()); row("VID_20261212_184210.mp4").is_(ToggleableState.Off)

        button("Delete 83 files").performClick(); settle(200)
        val stays = setOf("VID_20261212_184210.mp4", last.file.name)
        assertEquals("just the ticked ones", free.rows.filter { it.second.file.name !in stays }, deleted)
    }

    @Test fun withNothingTickedThereIsNothingToDelete() {
        val free = many()
        var deleted = false
        sheet(free, dark = false) { deleted = true }
        shoot("371-freeup-5-light")
        row("All files").performClick(); settle(600)
        assertTrue(shows("Nothing to free up")); row("All files").is_(ToggleableState.Off)
        button("Delete").assertIsNotEnabled()
        button("Delete").performClick(); settle(200)
        assertFalse(deleted)
        shoot("371-freeup-6-none")
        row("All files").performClick(); settle(400)
        assertTrue(shows("Free up 2.8 GB?")); button("Delete 85 files").assertIsEnabled()
    }

    @Test fun aFewFilesHaveNoShowAll() {
        sheet(FreeUp(listOf(copy("DCIM/Camera/a.jpg", 3_000_000), copy("b.pdf", 1_000_000))), dark = true)
        assertEquals(3, rows())
        assertTrue(compose.onAllNodes(hasText("Show all", substring = true)).fetchSemanticsNodes().isEmpty())
        compose.onNode(hasText("b.pdf") and hasText("Internal storage", substring = true)).assertExists()
        row("b.pdf").performClick(); settle(300)
        button("Delete 1 file").assertIsEnabled()
    }

    @Test @Config(qualifiers = "w328dp-h640dp-xxhdpi", fontScale = 1.3f)
    fun aSmallPhoneWithLargeText() {
        sheet(many(), dark = true)
        button("Delete 85 files").getBoundsInRoot().let { assertTrue("$it", it.right <= 328.dp && it.bottom <= 640.dp && it.bottom - it.top >= 44.dp) }
        shoot("371-freeup-7-small")
        button("Show all 85 files").performClick(); settle(900)
        shoot("371-freeup-8-small-all")
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun sideways() {
        sheet(many(), dark = true)
        button("Delete 85 files").getBoundsInRoot().let { assertTrue("$it", it.bottom <= 411.dp) }
        assertTrue("some of the list shows", row("All files").getBoundsInRoot().let { it.bottom - it.top } > 40.dp)
        shoot("371-freeup-9-sideways")
    }

    // --- The whole way: Cloud's settings, the phone and Bring back -------------------------------------------------------

    private class Memory : CloudBackend {
        override val maxPart: Long = 1L shl 30
        val ids = AtomicLong(100)
        val texts = sortedMapOf<Long, String>()
        val documents = sortedMapOf<Long, ByteArray>()
        val captioned = sortedMapOf<Long, String>()
        override suspend fun sendText(text: String) = ids.incrementAndGet().also { synchronized(this) { texts[it] = text } }
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit): Long =
            ids.incrementAndGet().also { synchronized(this) { documents[it] = file.readBytes(); caption?.let { c -> captioned[it] = c } } }
        override suspend fun captionLimit() = 1024
        override suspend fun messages() = synchronized(this) { (texts.keys + documents.keys).sorted().map { ChannelMessage(it, texts[it] ?: captioned[it], it in documents, 0) } }
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File = error("not here")
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) {}
        override suspend fun texts(after: Long) = synchronized(this) { (texts + captioned).toSortedMap().filterKeys { it > after }.toList() }
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) {}
    }

    @Test fun anUntickedFileStaysOnThePhone() {
        val engine = CloudEngine(Memory(), CloudCrypto.randomKey(), temp.newFolder())
        val camera = File(PhoneFiles.root, "DCIM/Camera").apply { mkdirs() }
        val files = (1..7).map { File(camera, "IMG_$it.jpg").apply { writeBytes(Random(it).nextBytes(20_000 - it * 1_000)) } }
        // The one that stays has the same content once more under another name: that one goes, as it's ticked.
        val twin = File(PhoneFiles.root, "Download/IMG_2 copy.jpg").apply { parentFile!!.mkdirs(); writeBytes(files[1].readBytes()) }
        val own = File(camera, "only here.jpg").apply { writeBytes(Random(99).nextBytes(19_000)) }
        runBlocking { files.forEach { f -> engine.upload(CloudSource(f.name, f.length(), "image/jpeg", 1, { f.inputStream() }), CloudIndex.ROOT) } }
        val cloud = Cloud.get(context)
        cloud.openForTest(engine, null, null)
        val shown = mutableStateOf(true)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalToast provides remember { ToastState() }) {
                QeftoTheme(dark = true) { Box(Modifier.fillMaxSize().background(QeftoColors.Background).verticalScroll(rememberScrollState()).padding(16.dp)) { if (shown.value) PhoneSpacePanel(cloud) } }
            }
        }
        settle(500)
        button("Free up space").performClick()
        until { shows("All files") }
        settle(600)
        button("Show all 8 files").performClick(); settle(700)
        row("IMG_2.jpg").performClick(); row("IMG_7.jpg").performClick(); settle(400)
        // Cancel deletes nothing.
        button("Cancel").performClick(); settle(600)
        assertTrue((files + twin + own).all { it.isFile })

        button("Free up space").performClick()
        until { shows("All files") }
        settle(600)
        button("Delete 8 files").assertIsEnabled()
        button("Show all 8 files").performClick(); settle(700)
        row("IMG_2.jpg").performClick(); row("IMG_7.jpg").performClick(); settle(400)
        button("Delete 6 files").performClick()
        val stay = listOf(files[1], files[6], own)
        until { (files + twin - stay.toSet()).none { it.exists() } }
        settle(500)
        stay.forEach { assertTrue("${it.name} stays", it.isFile) }
        assertEquals("Bring back knows the ones that went", (files + twin - stay.toSet()).map { it.path }.toSet(), PhoneSpace.freed(context, first).map { it.path }.toSet())
        assertTrue(shows("Bring back"))
    }
}
