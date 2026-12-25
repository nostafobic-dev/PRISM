package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.qeftoField
import dev.nostafobic.qefto.files.Category
import dev.nostafobic.qefto.files.FileSort
import dev.nostafobic.qefto.files.PhoneFiles
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.RandomAccessFile
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.time.Duration
import javax.net.ssl.SSLContext
import dev.nostafobic.qefto.ui.shell.Destination as Page

/**
 * 2.1.1, the owner's list after rc1: a phone with photos, videos and a running hub, and pictures of its pages
 * (app/build/screenshots/list211-*.png).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
abstract class List211Pages {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    internal var hub: HubRuntime? = null
    protected val context get() = compose.activity.applicationContext
    protected val store get() = GrabStore.get(compose.activity)

    @Before fun phone() {
        GrabStore::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        runCatching { androidx.work.WorkManager.initialize(compose.activity, androidx.work.Configuration.Builder().build()) }
        Tips.setOn(compose.activity, false)
        store.setPreferences { it.copy(language = "en", toured = true, sideHint = true) }
        // Set up by a background decode, Robolectric's picture library ends the whole test process (as in Final371TipsTest).
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).copyPixelsToBuffer(java.nio.ByteBuffer.allocate(4))
        warmPictureDecoding(compose.activity.cacheDir)
        FakeMedia.rows.clear()
        Robolectric.buildContentProvider(FakeMedia::class.java).create("media")
        PhoneFiles.accessCheck = { true }
        PhoneFiles.root.listFiles().orEmpty().forEach { it.deleteRecursively() }
    }

    @After fun off() {
        HubService.current.value = null; hub?.close()
        Sharing.hosting(null); Sharing.reset()
        FakeMedia.rows.clear()
        PhoneFiles.accessCheck = { android.os.Environment.isExternalStorageManager() }
    }

    protected fun settle(ms: Long = 1_000) {
        val end = System.currentTimeMillis() + ms / 2
        while (System.currentTimeMillis() < end) step(40)
    }
    protected fun step(ms: Long) { Thread.sleep(8); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms)); compose.mainClock.advanceTimeBy(ms) }

    protected fun app(at: Page, look: String = "jade") {
        store.setPreferences { it.copy(theme = if (look == "light") "light" else "dark", nightLook = look.takeIf { l -> l != "light" } ?: "dark") }
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoApp(store, Incoming(), {}, at) }
        settle(2_000)
    }

    protected fun page(look: String = "jade", scroll: Boolean = true, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(look)) {
                CompositionLocalProvider(LocalToast provides ToastState()) {
                    val state = rememberScrollState()
                    Box(Modifier.fillMaxSize().qeftoField().then(if (scroll) Modifier.verticalScroll(state) else Modifier).padding(16.dp)) { content() }
                }
            }
        }
        settle(1_600)
    }

    protected fun change(what: () -> Unit) { compose.runOnUiThread { what(); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }; settle(1_200) }
    protected fun tap(what: SemanticsMatcher, wait: Long = 1_400) { compose.onAllNodes(what and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle(wait) }
    /** Taps what says [label] to TalkBack: its description or what a tap on it does. */
    protected fun press(label: String) = tap(SemanticsMatcher("says $label") { node ->
        node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription).orEmpty().any { it.startsWith(label) } ||
            node.config.getOrNull(SemanticsActions.OnClick)?.label?.startsWith(label) == true })
    protected fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    /** The newest window's picture, or every window's, one over another ([all]). */
    protected fun shoot(name: String, all: Boolean = false) {
        val bitmap = drawn(all)
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "list211-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Draws the windows, as a phone does for every frame and Robolectric only when asked. */
    protected fun drawn(all: Boolean = true): Bitmap {
        @Suppress("UNCHECKED_CAST")
        val windows = Class.forName("android.view.WindowManagerGlobal").let { it.getMethod("getWindowViews").invoke(it.getMethod("getInstance").invoke(null)) as List<View> }
        val shown = windows.filter { it.width > 0 && it.height > 0 }
        val bitmap = Bitmap.createBitmap(shown.first().width, shown.first().height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { val canvas = Canvas(bitmap); if (all) shown.forEach { it.draw(canvas) } else shown.last().draw(canvas) }
        return bitmap
    }

    // --- The phone's photos and videos ---------------------------------------------------------------------------------

    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)

    /** A made-up landscape, a little different for each [seed]. */
    protected fun scene(seed: Int, width: Int = 640, height: Int = 480): Bitmap {
        val skies = listOf(0xFF8FB8DE to 0xFFF6D9B8, 0xFFE8A87C to 0xFFC38D9E, 0xFF3D5A80 to 0xFFE0FBFC, 0xFFB5C99A to 0xFFE9F5DB, 0xFF41436A to 0xFFF64668, 0xFFCDE7F0 to 0xFFF7F3E3)
        val hills = listOf(listOf(0xFF8FA6BF, 0xFF5E7C94, 0xFF2F4B5C), listOf(0xFF9DBE9B, 0xFF5F8F6B, 0xFF2E5B45), listOf(0xFFD7A98C, 0xFFA66F5B, 0xFF5B3A3A), listOf(0xFF7D6B91, 0xFF544B6B, 0xFF2D2A44))
        val b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        val (top, low) = skies[seed % skies.size]
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, 0f, height * 0.8f, top.toInt(), low.toInt(), Shader.TileMode.CLAMP) })
        c.drawCircle(width * (0.2f + 0.12f * (seed % 6)), height * 0.3f, height * 0.08f, ink.apply { color = 0xFFFFF4DC.toInt() })
        hills[seed % hills.size].forEachIndexed { layer, colour ->
            val base = height * (0.5f + layer * 0.15f)
            c.drawPath(Path().apply {
                moveTo(0f, height.toFloat()); lineTo(0f, base)
                for (x in 0..width step 8) lineTo(x.toFloat(), base + (kotlin.math.sin((x + seed * 97) / (70.0 + 18 * layer)) * height * 0.07).toFloat())
                lineTo(width.toFloat(), height.toFloat()); close()
            }, ink.apply { color = colour.toInt() })
        }
        return b
    }

    /** Last night at nine: the newest few are always of one day, whatever the time it is now (they stand under their day). */
    private val evening = java.time.LocalDate.now().minusDays(1).atTime(21, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

    protected fun photo(name: String, seed: Int, hours: Int, size: Long) {
        val file = File(PhoneFiles.root, "DCIM/Camera/$name").apply { parentFile!!.mkdirs() }
        file.outputStream().use { scene(seed).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        RandomAccessFile(file, "rw").use { it.setLength(size) }
        FakeMedia.rows += FakeMedia.Row(file, "image/jpeg", evening - hours * 3_600_000L)
    }

    private val cards = mutableListOf<Pair<String, Int>>()
    /** Gives the videos' cards their pictures and lengths, as the phone would after a moment. */
    @Suppress("UNCHECKED_CAST")
    private fun fillCards() {
        fun <T> own(field: String) = Thumbnails::class.java.getDeclaredField(field).apply { isAccessible = true }.get(Thumbnails) as T
        val listed = kotlinx.coroutines.runBlocking { PhoneFiles.category(context, Category.Videos, FileSort(), false) }
        for (file in listed) {
            val seed = cards.firstOrNull { it.first == file.name }?.second ?: continue
            own<android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>>("cache").put(Thumbnails.key(file.asLibraryItem(), 480), scene(seed, 640, 360).asImageBitmap())
            own<android.util.LruCache<String, Thumbnails.Info>>("infos").put(Thumbnails.key(file.asLibraryItem()), Thumbnails.Info(95_000L + seed * 211_000L, 1920, 1080))
        }
    }

    /** An empty video as big as asked, its picture already in the cache (Robolectric can't read one). */
    protected fun video(name: String, seed: Int, hours: Int, size: Long) {
        val file = File(PhoneFiles.root, "Movies/$name").apply { parentFile!!.mkdirs() }
        RandomAccessFile(file, "rw").use { it.setLength(size) }
        FakeMedia.rows += FakeMedia.Row(file, "video/mp4", evening - hours * 3_600_000L)
        val cache = PhoneFiles::class.java.getDeclaredMethod("thumbs", android.content.Context::class.java).apply { isAccessible = true }.invoke(PhoneFiles, context) as PreviewCache
        cache.put(file.path, scene(seed, 640, 360), Int.MAX_VALUE)
        cards += name to seed
    }

    protected fun media() {
        repeat(14) { photo("IMG_%04d.jpg".format(4120 - it * 7), it, 2 + it * 5, 2_400_000L + (it * 7 % 5) * 900_000L) }
        listOf("Mountain timelapse" to 184_300_000L, "Garden in spring" to 96_000_000L, "Birthday" to 412_000_000L, "Night train" to 58_000_000L, "River walk" to 233_000_000L, "First snow" to 77_000_000L)
            .forEachIndexed { i, (name, size) -> video("$name.mp4", i + 3, 3 + i * 20, size) }
        fillCards()
    }

    internal fun items(n: Int = 6) = listOf("Mountain timelapse.mp4", "Garden in spring.mp4", "Birthday.mp4", "Night train.mp4", "River walk.mp4", "First snow.mp4").take(n)
        .mapIndexed { i, name -> BroadcastItem("v$i", name, "video/mp4", 96_000_000L + i * 40_000_000L, opener = { throw java.io.IOException() }, thumbnailer = { java.io.ByteArrayOutputStream().also { out -> scene(i + 3, 480, 270).compress(Bitmap.CompressFormat.JPEG, 85, out) }.toByteArray() }, durationMs = 95_000L + i * 312_000L) }

    protected fun startHub() {
        hub = HubRuntime(RuntimeEnvironment.getApplication(), port = 31125).also { h ->
            val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
            val ca = HubTls.certificate(pair, pair, null, emptySet())
            h.tls = HubTls(ca, ca, SSLContext.getDefault())
            h.urls = listOf("http://192.168.1.23:31125")
            h.access.pair("Tablet", h.access.issue("pair").code, "192.168.1.40", app = true)
            h.access.pair("Laptop", h.access.issue("pair").code, "192.168.1.41")
        }
        HubService.current.value = hub
        Sharing.hosting(HostRoom(hub!!.access, hub!!.library, hub!!.board))
    }
}

class List211ShotsTest : List211Pages() {
    @org.junit.Test fun sendImages() { media(); startHub(); app(Page.HubShare); tap(hasText("Images")); settle(3_000); shoot("send-images") }
    @org.junit.Test fun sendVideos() { media(); startHub(); app(Page.HubShare); tap(hasText("Videos")); settle(2_000); shoot("send-videos") }
    @org.junit.Test fun sendSearch() { media(); startHub(); app(Page.HubShare); tap(hasText("Videos")); press("Search")
        compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performSemanticsAction(SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString("in")) }
        settle(1_500); shoot("send-search") }

    @org.junit.Test @Config(sdk = [36], qualifiers = "w411dp-h1500dp-xhdpi") fun studio() {
        startHub(); app(Page.HubBroadcast)
        change { hub!!.broadcast.start("Movie night", items(4), 8) }
        settle(1_500); shoot("studio")
    }

    @org.junit.Test fun watch() {
        page(scroll = false) { dev.nostafobic.qefto.watch.WatchFiles("Movie night", "Hub phone", items().map { it.json() }, thumb = { id -> scene(id.removePrefix("v").toInt() + 3, 480, 270) }) { _, _ -> } }
        shoot("watch")
    }

    @org.junit.Test @Config(sdk = [36], qualifiers = "w411dp-h1300dp-xhdpi") fun devices() {
        startHub(); app(Page.Hub); shoot("devices")
        // The laptop's page is closed; the tablet still asks.
        hub!!.access.closing(hub!!.access.peers().first { it.name == "Laptop" }.id)
        settle(8_000); shoot("devices-away")
        // Its dot is grey by then; the tablet's still green.
        val picture = drawn(all = false)
        fun green(name: String): Int {
            val node = compose.onNode(hasText(name)).fetchSemanticsNode()
            val x = node.positionInWindow.x.toInt() - 36; val y = (node.positionInWindow.y + node.boundsInRoot.height).toInt()
            return (x - 6..x + 6).maxOf { px -> (y - 24..y + 24).maxOf { py -> picture.getPixel(px, py).let { android.graphics.Color.green(it) - android.graphics.Color.red(it) } } }
        }
        org.junit.Assert.assertTrue("the tablet's dot is green", green("Tablet") > 90)
        org.junit.Assert.assertTrue("the laptop's isn't", green("Laptop") < 60)
    }

    @org.junit.Test fun you() {
        page(scroll = false) { YouSheet(store, store.settings.value, null, null, dev.nostafobic.qefto.ui.shell.Side.Media, {}, {}, {}, {}) }
        shoot("you")
    }

    /** The change of language from You, a picture every 40 ms: as it is now, and all at once as it was in rc1. */
    @org.junit.Test fun language() {
        app(Page.Files)
        press("App settings")
        shoot("language-00", all = true)
        compose.onAllNodes(hasText("বাংলা") and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        // The first frames are drawn too, or there is no picture of the old words.
        repeat(5) { step(16); drawn() }
        for (i in 1..20) { step(40); shoot("language-%02d".format(i), all = true) }
        store.setPreferences { it.copy(language = "en") }; settle(1_500)
        store.setPreferences { it.copy(language = "bn") }
        for (i in 1..2) { step(40); shoot("language-rc1-%02d".format(i), all = true) }
        store.setPreferences { it.copy(language = "en") }; settle(1_500)
    }
}
