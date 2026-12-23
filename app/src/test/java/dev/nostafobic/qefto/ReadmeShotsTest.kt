package dev.nostafobic.qefto

import android.app.KeyguardManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import dev.nostafobic.qefto.cloud.CameraBackup
import dev.nostafobic.qefto.cloud.ChannelMessage
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudCrypto
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudNode
import dev.nostafobic.qefto.cloud.CloudOp
import dev.nostafobic.qefto.cloud.CloudPhase
import dev.nostafobic.qefto.cloud.CloudProfile
import dev.nostafobic.qefto.cloud.PhoneSpace
import dev.nostafobic.qefto.cloud.SafePhase
import dev.nostafobic.qefto.cloud.close
import dev.nostafobic.qefto.cloud.openForTest
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.Textures
import dev.nostafobic.qefto.design.qeftoBackdrop
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.photos.Faces
import dev.nostafobic.qefto.photos.Kind
import dev.nostafobic.qefto.photos.PhotoAlbums
import dev.nostafobic.qefto.photos.PhotoEyes
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowStatFs
import java.io.File
import java.io.RandomAccessFile
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.time.Duration
import javax.net.ssl.SSLContext
import dev.nostafobic.qefto.ui.shell.Destination as Page

/**
 * The README's pictures: the app's real screens with made-up data. Skipped in the normal suite; to draw them:
 * QEFTO_README_SHOTS=1 ./gradlew :app:testDebugUnitTest --tests '*ReadmeShotsTest*' --rerun
 * Pictures: app/build/screenshots/readme-*.png; tools/readme/shots.py makes the small ones in docs/screenshots.
 * The readme-store-* ones leave room for a status bar; tools/readme/store.mjs puts them in the store listing's pictures.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ReadmeShotsTest {
    // As a phone draws it, with the blur behind the bars and the sides menu.
    init { System.setProperty("robolectric.pixelCopyRenderMode", "hardware") }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val temp = TemporaryFolder()
    private var hub: HubRuntime? = null
    private val context get() = compose.activity.applicationContext
    private val store get() = GrabStore.get(compose.activity)
    private val root get() = Environment.getExternalStorageDirectory()

    @Before fun start() {
        assumeTrue(System.getenv("QEFTO_README_SHOTS") == "1")
        noAccounts()
        FakeMedia.rows.clear()
        Robolectric.buildContentProvider(FakeMedia::class.java).create("media")
        PhoneFiles.accessCheck = { true }
        warmPictureDecoding(context.cacheDir)
        Tips.setOn(context, false)
        runCatching { androidx.work.WorkManager.initialize(context, androidx.work.Configuration.Builder().build()) }
        shadowOf(context.getSystemService(android.os.PowerManager::class.java)).setIgnoringBatteryOptimizations(context.packageName, true)
        val net = context.getSystemService(ConnectivityManager::class.java)
        val wifi = ShadowNetworkCapabilities.newInstance().also { shadowOf(it).addTransportType(NetworkCapabilities.TRANSPORT_WIFI) }
        shadowOf(net).setNetworkCapabilities(net.activeNetwork, wifi)
    }

    @After fun tidy() {
        if (System.getenv("QEFTO_README_SHOTS") != "1") return
        // The queue is shared by the whole class: an unfinished download would open its pop-up over the next picture.
        store.downloads.value.forEach { store.drop(it.id) }
        HubService.current.value = null
        hub?.close(); Sharing.hosting(null); Sharing.reset()
        CameraBackup.save(context, CameraBackup.Settings()); CameraBackup.stop(context)
        AppLock.set(context, false); AppLock.unlock()
        PhotoAlbums.reset()
        FakeMedia.rows.clear()
        noAccounts()
    }

    private fun noAccounts() { Cloud.live().forEach { Cloud.forget(it.accountId)?.close() }; CloudAccounts.resetForTest(context) }

    // --- Drawing -----------------------------------------------------------------------------------------------------

    private fun settle(ms: Long = 2_500) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            Thread.sleep(40); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(80)); compose.mainClock.advanceTimeBy(80)
        }
    }

    /** The app's window, with its pop-ups over it where Android puts them. */
    private fun save(name: String) {
        val base = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
        var copied = -1
        PixelCopy.request(compose.activity.window, bitmap, { copied = it }, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        compose.runOnUiThread {
            val canvas = Canvas(bitmap)
            if (copied != PixelCopy.SUCCESS) base.draw(canvas)
            val global = Class.forName("android.view.WindowManagerGlobal")
            @Suppress("UNCHECKED_CAST")
            val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(global.getMethod("getInstance").invoke(null)) as List<View>
            views.filter { it !== base && it.isShown && it.width > 0 }.forEach { v ->
                val at = IntArray(2); v.getLocationOnScreen(at)
                canvas.save(); canvas.translate(at[0].toFloat(), at[1].toFloat()); v.draw(canvas); canvas.restore()
            }
        }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "readme-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun wear(look: String) {
        val day = look in setOf("light", "linen", "matcha", "zest", "murano", "pitlane")
        store.setPreferences { p ->
            val worn = p.copy(toured = true, sideHint = true, bar = "glass")
            if (day) worn.copy(theme = "light", dayLook = look) else worn.copy(theme = "dark", nightLook = look)
        }
        Textures.load(RuntimeEnvironment.getApplication(), look)
        compose.mainClock.autoAdvance = false
    }

    /** The whole app on [page], in the theme [look]: top bar, page and tab bar. */
    private fun app(page: Page, look: String, link: String? = null, over: @Composable () -> Unit = {}) {
        wear(look)
        val incoming = if (link == null) Incoming() else Incoming(link)
        compose.setContent {
            AppLockGate { QeftoApp(store, incoming, {}, page) }
            QeftoTheme(look = QeftoLooks.of(look)) { over() }
        }
        settle()
    }

    private fun tap(what: SemanticsMatcher) { compose.onAllNodes(what and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle(1_200) }
    private fun tap(text: String) = tap(hasText(text))
    private fun until(text: String, seconds: Int = 15) {
        val end = System.currentTimeMillis() + seconds * 1_000
        while (compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isEmpty()) {
            check(System.currentTimeMillis() < end) { "$text never came" }
            settle(150)
        }
    }

    // --- Media -------------------------------------------------------------------------------------------------------

    private val link = "https://www.youtube.com/watch?v=timelapse"

    @Test fun mediaQueue() {
        fun add(title: String, audio: Boolean, change: (DownloadJob) -> DownloadJob) {
            val plan = DownloadPlan("https://example.com/$title", title, "", audio, if (audio) "mp3" else "mp4", if (audio) 0 else 1080, "", "",
                emptyList(), Destination().forMedia(audio))
            store.enqueue(plan).also { store.update(it.id, change) }
        }
        add("Rain sounds for sleeping", true) { it }
        add("How to repair a bike tyre", false) { it }
        add("Evening podcast, episode 112", true) { it }
        add("Mountain timelapse in 4K", false) { it.copy(state = JobState.DOWNLOADING, percent = 64f, status = "8.4 MB/s · 0:21 left") }
        app(Page.Queue, "light"); save("media-queue")
    }

    @Test fun downloadPageAndSidesMenu() {
        app(Page.Download, "light", link); save("media-download")
        compose.onNodeWithContentDescription("Qefto, Media side", substring = true).performTouchInput { down(center) }
        repeat(100) { compose.mainClock.advanceTimeByFrame(); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); Thread.sleep(5) }
        save("sides")
    }

    @Test fun mediaQuality() {
        app(Page.Download, "light", link)
        val model = ViewModelProvider(compose.activity)[DownloadModel::class.java]
        compose.runOnUiThread {
            model.info = MediaDetails(link, "Mountain timelapse in 4K", "Quiet Hills", 252, "", true, listOf(2160, 1440, 1080, 720, 480, 360),
                emptyList(), emptyList())
        }
        settle(2_000); save("media-quality")
    }

    // --- Cloud -------------------------------------------------------------------------------------------------------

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

    /** A signed-in account with 497 made-up files in 12 folders. */
    private fun signedIn(name: String = "You") {
        val then = 1_784_500_000_000L
        val index = CloudIndex().apply {
            var n = 1L
            repeat(12) { apply(CloudOp.MakeFolder("d$it", CloudIndex.ROOT, "Folder ${it + 1}", true, then), n++) }
            fun files(count: Int, bytes: Long, ext: String, mime: String) = repeat(count) {
                apply(CloudOp.AddFile("$ext$it", "d${it % 12}", "$ext $it.$ext", bytes / count, mime, then + it, "%064x".format(n), true, ByteArray(32), listOf(n), at = then + it), n++)
            }
            files(339, 1_900_000_000, "jpg", "image/jpeg"); files(58, 14_200_000_000, "mp4", "video/mp4")
            files(24, 182_000_000, "m4a", "audio/mp4"); files(76, 640_000_000, "pdf", "application/pdf")
        }
        val cloud = Cloud.of(context, CloudAccounts.FIRST)
        cloud.profileState.value = CloudProfile(name, name.lowercase())
        cloud.phaseState.value = CloudPhase.Ready(name)
        cloud.safeState.value = SafePhase.Locked()
        cloud.openForTest(CloudEngine(NoChannel(), CloudCrypto.randomKey(), temp.newFolder(), index = index), null, null)
    }

    private fun cloudHome(look: String) { signedIn(); app(Page.Cloud, look); save("cloud-home-$look") }
    @Test fun cloudJade() = cloudHome("jade")
    @Test fun cloudLight() = cloudHome("light")
    @Test fun cloudMatcha() = cloudHome("matcha")
    @Test fun cloudZest() = cloudHome("zest")
    @Test fun cloudOrchid() = cloudHome("orchid")
    @Test fun cloudEspresso() = cloudHome("espresso")

    @Test fun cloudConnect() { app(Page.Cloud, "jade"); save("cloud-connect") }

    @Test fun cloudBackup() {
        signedIn()
        val folders = listOf("DCIM/Camera", "Pictures/Screenshots", "Download").map { File(PhoneFiles.root, it).apply { mkdirs() }.path }
        CameraBackup.save(context, folders.fold(CameraBackup.Settings()) { s, f -> if (f.endsWith("Download")) s else s.withFolder(f, CloudAccounts.FIRST) })
        app(Page.CloudSettings, "jade"); save("cloud-backup")
    }

    // --- Files -------------------------------------------------------------------------------------------------------

    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)

    /** A drawn picture: a soft sky from [top] to [low], and what [scene] puts in front of it. */
    private fun photo(path: String, top: Int, low: Int, age: Int, scene: (Canvas) -> Unit) {
        val b = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        c.drawRect(0f, 0f, 640f, 480f, Paint().apply { shader = LinearGradient(0f, 60f, 0f, 420f, top, low, Shader.TileMode.CLAMP) })
        scene(c)
        val file = File(root, path).apply { parentFile!!.mkdirs() }
        file.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        // As big as a camera's photo: what follows a JPEG's end isn't read.
        RandomAccessFile(file, "rw").use { it.setLength(3_200_000L + age * 140_000L) }
        FakeMedia.rows += FakeMedia.Row(file, "image/jpeg", System.currentTimeMillis() - age * 3_600_000L)
    }

    private fun hills(c: Canvas, seed: Int, colours: List<Int>) = colours.forEachIndexed { layer, colour ->
        val base = 230f + layer * 75f
        val p = Path().apply {
            moveTo(0f, 480f); lineTo(0f, base)
            for (x in 0..640 step 8) lineTo(x.toFloat(), base + (kotlin.math.sin((x + seed * 97) / (70.0 + 18 * layer)) * 34 + kotlin.math.sin((x + seed * 31) / 31.0) * 9).toFloat())
            lineTo(640f, 480f); close()
        }
        c.drawPath(p, ink.apply { color = colour })
    }

    private fun skyline(c: Canvas, seed: Int, colour: Int, windows: Int) {
        val r = kotlin.random.Random(seed); var x = -10f
        while (x < 640f) {
            val w = 46f + r.nextFloat() * 50f; val h = 120f + r.nextFloat() * 210f
            c.drawRect(x, 480f - h, x + w, 480f, ink.apply { color = colour })
            var y = 480f - h + 16f
            while (y < 465f) { var wx = x + 9f; while (wx < x + w - 14f) { if (r.nextFloat() < 0.42f) c.drawRect(wx, y, wx + 7f, y + 10f, ink.apply { color = windows }); wx += 15f }; y += 22f }
            x += w + 5f
        }
    }

    private fun dot(c: Canvas, x: Float, y: Float, r: Float, colour: Int) = c.drawCircle(x, y, r, ink.apply { color = colour })

    private fun plate(c: Canvas, food: List<Int>) {
        dot(c, 320f, 250f, 196f, Color.argb(40, 0, 0, 0)); dot(c, 320f, 240f, 190f, 0xFFF7F3EC.toInt()); dot(c, 320f, 240f, 148f, 0xFFEDE6DA.toInt())
        val r = kotlin.random.Random(food.size)
        repeat(26) { val a = r.nextDouble() * 6.28; val d = r.nextFloat() * 100f; dot(c, 320f + (kotlin.math.cos(a) * d).toFloat(), 240f + (kotlin.math.sin(a) * d).toFloat(), 22f + r.nextFloat() * 14f, food[it % food.size]) }
    }

    /** The scenes' skies tell the stand-in for the image model what each picture is. */
    private class SceneEyes : PhotoEyes {
        override fun kinds(picture: Bitmap): FloatArray {
            val c = picture.getPixel(3, 3)
            val near = SKIES.minBy { (s, _) -> kotlin.math.abs(Color.red(s) - Color.red(c)) + kotlin.math.abs(Color.green(s) - Color.green(c)) + kotlin.math.abs(Color.blue(s) - Color.blue(c)) }
            return FloatArray(Kind.entries.size).also { it[near.second.ordinal] = 0.95f }
        }
        override fun faces(picture: Bitmap) = Faces.None
        override fun close() = Unit
    }

    private fun photos() {
        PhotoAlbums.reset()
        PhotoAlbums.eyes = { SceneEyes() }
        PhotoAlbums.sealer = { _ -> { bytes: ByteArray -> String(bytes) } to { text: String -> text.toByteArray() } }
        File(context.filesDir, "photos").deleteRecursively()
        context.getSharedPreferences(PhotoAlbums.PREFS, 0).edit().clear().commit()
        photo("DCIM/Camera/IMG_0412.jpg", DAWN, 0xFFF6D9B8.toInt(), 1) { dot(it, 450f, 170f, 38f, 0xFFFFF1D6.toInt()); hills(it, 1, listOf(0xFF8FA6BF.toInt(), 0xFF5E7C94.toInt(), 0xFF2F4B5C.toInt())) }
        photo("DCIM/Camera/IMG_0398.jpg", DAWN, 0xFFE8EDF2.toInt(), 5) { hills(it, 4, listOf(0xFF9DBE9B.toInt(), 0xFF5F8F6B.toInt(), 0xFF2E5B45.toInt())) }
        photo("DCIM/Camera/IMG_0391.jpg", DAWN, 0xFFFBE3C4.toInt(), 7) { hills(it, 9, listOf(0xFFD7A98C.toInt(), 0xFFA66F5B.toInt(), 0xFF5B3A3A.toInt())) }
        photo("DCIM/Camera/IMG_0377.jpg", DUSK, 0xFFE59A7B.toInt(), 9) { skyline(it, 3, 0xFF2A2744.toInt(), 0xFFFFD98A.toInt()) }
        photo("DCIM/Camera/IMG_0371.jpg", DUSK, 0xFFB8799A.toInt(), 11) { skyline(it, 8, 0xFF1F2038.toInt(), 0xFFFFE7B0.toInt()) }
        photo("DCIM/Camera/IMG_0360.jpg", TABLE, 0xFF8A5A3C.toInt(), 13) { plate(it, listOf(0xFFD8452E.toInt(), 0xFF6FA34A.toInt(), 0xFFF2C14E.toInt())) }
        photo("DCIM/Camera/IMG_0355.jpg", TABLE, 0xFF93624A.toInt(), 15) { plate(it, listOf(0xFFF2C14E.toInt(), 0xFFE58B3A.toInt(), 0xFFB23A2E.toInt(), 0xFF7BAA55.toInt())) }
        photo("DCIM/Camera/IMG_0349.jpg", WALL, 0xFFDCD3C6.toInt(), 17) { c ->
            c.drawRect(0f, 380f, 640f, 480f, ink.apply { color = 0xFFB89878.toInt() }); c.drawRoundRect(120f, 250f, 520f, 420f, 34f, 34f, ink.apply { color = 0xFF6E8A86.toInt() })
            c.drawRoundRect(150f, 230f, 490f, 330f, 26f, 26f, ink.apply { color = 0xFF84A09B.toInt() }); dot(c, 560f, 150f, 46f, 0xFFFFE9B8.toInt())
        }
    }

    /** Sizes only: the files are empty inside. */
    private fun others() {
        ShadowStatFs.registerStats(root, 31_250_000, 9_800_000, 9_800_000)
        fun add(path: String, size: Long, mime: String) {
            val f = File(root, path).apply { parentFile!!.mkdirs() }
            RandomAccessFile(f, "rw").use { it.setLength(size) }
            FakeMedia.rows += FakeMedia.Row(f, mime, System.currentTimeMillis() - 86_400_000L)
        }
        add("Movies/Mountain timelapse.mp4", 184_300_000, "video/mp4"); add("Movies/Garden in spring.mp4", 96_000_000, "video/mp4")
        add("Music/Evening podcast 112.mp3", 41_400_000, "audio/mpeg"); add("Music/Rain sounds.mp3", 7_400_000, "audio/mpeg")
        add("Documents/Bus timetable.pdf", 412_000, "application/pdf"); add("Documents/Recipes.pdf", 1_800_000, "application/pdf")
        add("Download/Holiday photos.zip", 88_000_000, "application/zip"); add("Download/Notes app.apk", 12_000_000, "application/vnd.android.package-archive")
    }

    @Test fun filesBrowseAndAlbums() {
        photos(); others()
        app(Page.Files, "linen"); until("Images"); settle(1_500); save("files-browse")
        tap("Images"); until("Albums"); tap("Albums"); until("Sort photos"); tap("Sort photos")
        until("Nature & travel"); settle(2_500); save("files-albums")
    }

    @Test fun filesFreeUp() {
        signedIn(); photos(); others()
        fun copy(path: String, size: Long) = CloudAccounts.FIRST to PhoneSpace.Copy(File(PhoneFiles.root, path),
            CloudNode("n-$path", CloudIndex.ROOT, path.substringAfterLast('/'), folder = false, encrypted = true, size = size))
        val free = FreeUp(listOf(copy("Movies/Mountain timelapse.mp4", 2_100_000_000), copy("Movies/Garden in spring.mp4", 640_000_000), copy("Download/Holiday photos.zip", 88_000_000),
            copy("DCIM/Camera/IMG_0412.jpg", 9_300_000), copy("DCIM/Camera/IMG_0377.jpg", 7_100_000), copy("DCIM/Camera/IMG_0360.jpg", 6_400_000)))
        app(Page.CloudSettings, "linen") { FreeUpSheet(free, many = false, close = {}, delete = {}) }
        save("files-freeup")
    }

    // --- Hub ---------------------------------------------------------------------------------------------------------

    private fun startHub() {
        val lan = HubLan(InetAddress.getByName("192.168.1.23") as Inet4Address, 24, null)
        val port = DatagramSocket(0).use { it.localPort }
        hub = HubRuntime(RuntimeEnvironment.getApplication(), port = 31125, names = NameResponder(null, port) { listOf(lan) }).also { h ->
            val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
            val ca = HubTls.certificate(pair, pair, null, emptySet())
            h.tls = HubTls(ca, ca, SSLContext.getDefault())
            h.urls = listOf("http://192.168.1.23:31125")
            h.access.pair("Tablet", h.access.issue("pair").code, "192.168.1.40", app = true)
            h.access.pair("Laptop", h.access.issue("pair").code, "192.168.1.41")
            for (i in 0 until 200) { if (h.nameSettled.value) break; Thread.sleep(50) }
        }
        HubService.current.value = hub
        Sharing.hosting(HostRoom(hub!!.access, hub!!.library, hub!!.board))
    }

    @Test fun hubRunning() { startHub(); app(Page.Hub, "cobalt"); settle(1_500); save("hub-running") }

    @Test fun hubShare() {
        startHub(); photos(); others()
        app(Page.HubShare, "cobalt")
        val laptop = Sharing.devices.value.first { it.name == "Laptop" }; val mb = 1_048_576L
        @Suppress("UNCHECKED_CAST")
        val flow = Sharing::class.java.getDeclaredField("outgoingFlow").apply { isAccessible = true }.get(Sharing) as MutableStateFlow<List<Sharing.Outgoing>>
        flow.value = listOf(Sharing.Outgoing(1, 1, "Mountain timelapse.mp4", 176 * mb, laptop, Sharing.Phase.Delivering, done = 118 * mb),
            Sharing.Outgoing(2, 2, "Holiday photos.zip", 84 * mb, laptop, Sharing.Phase.Asking, message = Sharing.READY))
        settle(1_500); save("hub-share")
    }

    // --- Privacy and help ----------------------------------------------------------------------------------------------

    @Test fun safePin() {
        signedIn(); app(Page.Cloud, "dark")
        val opens = SemanticsMatcher("opens the Safe") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Open the Safe" ||
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { d -> d.contains("Open the Safe") } == true }
        tap(opens)
        if (compose.onAllNodes(hasText("Use PIN instead")).fetchSemanticsNodes().isNotEmpty()) tap("Use PIN instead")
        save("safe-pin")
    }

    @Test fun appLock() {
        shadowOf(context.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(true)
        AppLock.set(context, true); AppLock.processStarted(context, false)
        app(Page.Download, "dark"); save("app-lock")
    }

    @Test fun privacyPage() {
        wear("dark")
        compose.setContent { QeftoTheme(look = QeftoLooks.of("dark")) { Box(Modifier.fillMaxSize().qeftoBackdrop()) { PrivacyAgreement({}, {}) } } }
        settle(); save("privacy")
    }

    @Test fun you() {
        signedIn(); app(Page.Download, "light")
        tap(SemanticsMatcher("You's button") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "App settings" })
        settle(1_200); save("you")
        fun down(to: String) { repeat(60) {
            if (compose.onAllNodes(hasText(to)).fetchSemanticsNodes().any { n -> n.boundsInWindow.let { b -> b.height > 0 && b.top in 200f..1_100f } }) return
            compose.onAllNodes(hasScrollAction()).onLast().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 150f) }; settle(150)
        } }
        down("Troubleshooting log"); settle(500); save("you-log")
    }

    /** The walk through a side the first time it's opened. */
    @Test fun walk() {
        photos(); others()
        context.getSharedPreferences("qefto.tips", 0).edit().clear().commit(); Tips.forget()
        app(Page.Files, "light"); settle(1_500); save("tips-walk")
        context.getSharedPreferences("qefto.tips", 0).edit().clear().commit(); Tips.forget()
    }

    @Test fun tour() {
        wear("light")
        compose.setContent { QeftoTheme(look = QeftoLooks.Light) { WelcomeTour {} } }
        settle(); save("tour-1"); tap("Next"); settle(1_500); save("tour-2"); tap("Next"); settle(1_500); save("tour-3")
    }

    // --- The store listing -------------------------------------------------------------------------------------------

    /** Room for a phone's status bar (36 dp), as the app leaves it on a phone; tools/readme/store.mjs draws the bar itself. */
    private fun statusBar() {
        val bar = Insets.of(0, 108, 0, 0); val type = WindowInsetsCompat.Type.statusBars()
        compose.runOnUiThread {
            ViewCompat.dispatchApplyWindowInsets(compose.activity.window.decorView, WindowInsetsCompat.Builder()
                .setInsets(type, bar).setInsetsIgnoringVisibility(type, bar).setVisible(type, true).build())
        }
        settle(1_500)
    }

    private fun lake(c: Canvas) {
        dot(c, 430f, 188f, 44f, 0xFFFFF1D6.toInt())
        hills(c, 1, listOf(0xFFC98A7A.toInt(), 0xFF8E5058.toInt(), 0xFF4E2B3E.toInt()))
    }

    private fun cat(c: Canvas) {
        c.drawOval(-80f, 380f, 720f, 620f, ink.apply { color = 0xFF6FA765.toInt() })
        val fur = 0xFFE39A4F.toInt(); val dark = 0xFF3A2A22.toInt()
        c.drawOval(205f, 270f, 435f, 520f, ink.apply { color = fur })
        for (side in listOf(-1, 1)) c.drawPath(Path().apply { moveTo(320f + side * 98, 200f); lineTo(320f + side * 92, 78f); lineTo(320f + side * 18, 130f); close() }, ink.apply { color = fur })
        c.drawOval(215f, 110f, 425f, 300f, ink.apply { color = fur })
        c.drawOval(275f, 215f, 365f, 285f, ink.apply { color = 0xFFFBE9D2.toInt() })
        dot(c, 278f, 200f, 13f, dark); dot(c, 362f, 200f, 13f, dark); dot(c, 320f, 236f, 9f, 0xFFB5574A.toInt())
    }

    private fun picture(width: Int, height: Int, scene: (Canvas) -> Unit): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); val k = maxOf(width / 640f, height / 480f)
        c.translate((width - 640f * k) / 2, 0f); c.scale(k, k)
        c.drawRect(0f, 0f, 640f, 480f, Paint().apply { shader = LinearGradient(0f, 60f, 0f, 420f, 0xFFF0B58F.toInt(), 0xFFFBE3C4.toInt(), Shader.TileMode.CLAMP) })
        scene(c)
    }

    /** The found video's picture comes from the web in the app, so a small server here gives it. */
    @Test fun storeMedia() {
        val bytes = java.io.ByteArrayOutputStream().also { picture(640, 360, ::lake).compress(Bitmap.CompressFormat.JPEG, 92, it) }.toByteArray()
        val server = java.net.ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        kotlin.concurrent.thread(isDaemon = true) {
            while (!server.isClosed) runCatching {
                server.accept().use { s ->
                    s.getInputStream().bufferedReader().run { while (!readLine().isNullOrEmpty()) Unit }
                    s.getOutputStream().apply { write("HTTP/1.1 200 OK\r\nContent-Type: image/jpeg\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(bytes); flush() }
                }
            }
        }
        try {
            app(Page.Download, "zest", link)
            val model = ViewModelProvider(compose.activity)[DownloadModel::class.java]
            compose.runOnUiThread {
                model.info = MediaDetails(link, "Mountain timelapse in 4K", "Quiet Hills", 252, "http://127.0.0.1:${server.localPort}/lake.jpg", true,
                    listOf(2160, 1440, 1080, 720, 480, 360), emptyList(), emptyList())
            }
            statusBar(); settle(3_000)
            // The page follows to the found video; back up, so its title shows.
            compose.onAllNodes(hasScrollAction()).onFirst().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -5_000f) }
            settle(1_500); save("store-media")
        } finally { server.close() }
    }

    @Test fun storePlayer() {
        wear("murano")
        val art = picture(900, 900, ::lake)
        val queue = listOf("Mountain timelapse.mp4", "Evening podcast 112.mp3", "Rain sounds.mp3").mapIndexed { i, n -> QueueEntry(android.net.Uri.parse("content://media/$i"), n) }
        val clock = PlayerClock().apply { position = 83_000; duration = 252_000; buffered = 150_000 }
        val still = object : PlayerActions {
            override fun playPause() {}
            override fun seekTo(ms: Long) {}
            override fun skip(ms: Long) {}
            override fun next() {}
            override fun previous() {}
            override fun jump(index: Int) {}
            override fun cycleRepeat() {}
            override fun toggleShuffle() {}
            override fun setSpeed(speed: Float) {}
            override fun setSleep(minutes: Int) {}
            override fun pip() {}
            override fun close() {}
            override fun fullscreen(on: Boolean) {}
        }
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of("murano")) {
                PlayerUi(PlayerView("Mountain timelapse", playing = true, index = 0, queue = queue, speed = 1f), clock, still, art.asImageBitmap(), PlayerArt.tint(art), false) { Box(it) }
            }
        }
        settle(); statusBar(); save("store-player")
    }

    private fun storeCloud(look: String) { signedIn("Mila"); app(Page.Cloud, look); statusBar(); save("store-cloud-$look") }
    @Test fun storeCloudJade() = storeCloud("jade")
    @Test fun storeCloudLight() = storeCloud("light")
    @Test fun storeCloudMatcha() = storeCloud("matcha")
    @Test fun storeCloudZest() = storeCloud("zest")
    @Test fun storeCloudOrchid() = storeCloud("orchid")
    @Test fun storeCloudEspresso() = storeCloud("espresso")
    @Test fun storeCloudDark() = storeCloud("dark")
    @Test fun storeCloudLinen() = storeCloud("linen")
    @Test fun storeCloudMurano() = storeCloud("murano")
    @Test fun storeCloudPitlane() = storeCloud("pitlane")
    @Test fun storeCloudCobalt() = storeCloud("cobalt")
    @Test fun storeCloudRadar() = storeCloud("radar")

    @Test fun storeSafe() {
        signedIn("Mila"); app(Page.Cloud, "orchid"); statusBar()
        tap(SemanticsMatcher("opens the Safe") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Open the Safe" ||
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { d -> d.contains("Open the Safe") } == true })
        if (compose.onAllNodes(hasText("Use PIN instead")).fetchSemanticsNodes().isNotEmpty()) tap("Use PIN instead")
        for (digit in listOf("4", "0", "7", "2")) {
            compose.onAllNodes(hasText(digit)).onFirst().performTouchInput { down(center); up() }; settle(400)
        }
        save("store-safe")
    }

    @Test fun storeFiles() {
        photos(); others()
        photo("DCIM/Camera/IMG_0342.jpg", DAWN, 0xFFF9E7C8.toInt(), 19) { dot(it, 180f, 150f, 30f, 0xFFFFF6E0.toInt()); hills(it, 14, listOf(0xFF86B3B0.toInt(), 0xFF4D8583.toInt(), 0xFF22504F.toInt())) }
        photo("DCIM/Camera/IMG_0338.jpg", TABLE, 0xFF7E5238.toInt(), 21) { plate(it, listOf(0xFF7BAA55.toInt(), 0xFFF7F3EC.toInt(), 0xFFD8452E.toInt())) }
        photo("DCIM/Camera/IMG_0329.jpg", LAWN, 0xFF9CCB86.toInt(), 23, ::cat)
        photo("DCIM/Camera/IMG_0321.jpg", LAWN, 0xFF9CCB86.toInt(), 25, ::cat)
        photo("DCIM/Camera/IMG_0317.jpg", DESK, 0xFFAEB9C6.toInt(), 27) { c ->
            c.drawRoundRect(200f, 70f, 440f, 420f, 12f, 12f, ink.apply { color = 0xFFFFFFFF.toInt() })
            c.drawRoundRect(230f, 105f, 330f, 125f, 8f, 8f, ink.apply { color = 0xFF2F4B5C.toInt() })
            for (y in 150..330 step 26) c.drawRoundRect(230f, y.toFloat(), if (y % 4 == 0) 410f else 380f, y + 10f, 5f, 5f, ink.apply { color = 0xFFC3CCD6.toInt() })
            c.drawRoundRect(230f, 365f, 410f, 392f, 8f, 8f, ink.apply { color = 0xFFE58B3A.toInt() })
        }
        app(Page.Files, "linen"); until("Images"); statusBar()
        tap("Images"); until("Albums"); tap("Albums"); until("Sort photos"); tap("Sort photos")
        until("Nature & travel"); settle(2_500); save("store-albums")
    }

    @Test fun storeHub() {
        startHub(); app(Page.Hub, "cobalt"); statusBar(); settle(1_000); save("store-hub")
        tap("Pairing code"); settle(1_500); save("store-hub-code")
        // The same code goes into the browser's page beside the phone (tools/readme/hub-page.mjs).
        @Suppress("UNCHECKED_CAST")
        val tickets = HubAccess::class.java.getDeclaredField("tickets").apply { isAccessible = true }.get(hub!!.access) as Map<String, Ticket>
        File(System.getProperty("qefto.screenshots") ?: "build/screenshots", "readme-store-hub-code.txt").writeText(tickets.getValue("pair").code)
    }

    private companion object {
        val DAWN = 0xFF9CC4E4.toInt(); val DUSK = 0xFF4A3F73.toInt(); val TABLE = 0xFF6B4028.toInt(); val WALL = 0xFFEFE8DC.toInt()
        val LAWN = 0xFFCDE8F0.toInt(); val DESK = 0xFF8FA0B3.toInt()
        val SKIES = listOf(DAWN to Kind.Nature, DUSK to Kind.City, TABLE to Kind.Food, WALL to Kind.Thing,
            LAWN to Kind.Animal, DESK to Kind.Document)
    }
}
