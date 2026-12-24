package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.media3.common.Player
import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.QeftoLang
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.hasBangla
import dev.nostafobic.qefto.design.qeftoField
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowEnvironment
import org.robolectric.shadows.StorageVolumeBuilder
import java.io.File
import java.time.Duration
import dev.nostafobic.qefto.ui.shell.Destination as Page

/**
 * 2.1.1 part 3 (N-387): Media and the player in Bangla, with pictures (app/build/screenshots/bangla-*.png). Every page is
 * read through too: no word on it, or read out by TalkBack, is left in English but the names the test itself gave.
 */
abstract class BanglaPages {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before fun bangla() {
        GrabStore::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        runCatching { androidx.work.WorkManager.initialize(compose.activity, androidx.work.Configuration.Builder().build()) }
        Tips.setOn(compose.activity, false)
        store.setPreferences { it.copy(language = "bn", toured = true, sideHint = true) }
        assertEquals(Lang.Bangla, QeftoLang.current)
    }
    @After fun english() = QeftoLang.set(RuntimeEnvironment.getApplication(), Lang.English)

    protected val store get() = GrabStore.get(compose.activity)

    protected fun settle(ms: Long = 1_000) {
        val end = System.currentTimeMillis() + ms / 2
        while (System.currentTimeMillis() < end) { Thread.sleep(10); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(40)); compose.mainClock.advanceTimeBy(40) }
    }

    protected fun page(look: String = "light", content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            QeftoTheme(look = QeftoLooks.of(look)) {
                CompositionLocalProvider(LocalToast provides ToastState()) { Box(Modifier.fillMaxSize().qeftoField()) { content() } }
            }
        }
        settle(1_600)
    }

    protected fun app(at: Page, look: String = "light", incoming: Incoming = Incoming()) {
        store.setPreferences { it.copy(theme = if (look == "light") "light" else "dark", nightLook = look.takeIf { l -> l != "light" } ?: "dark") }
        compose.mainClock.autoAdvance = false
        compose.setContent { QeftoApp(store, incoming, {}, at) }
        settle(2_000)
    }

    protected fun change(what: () -> Unit) { compose.runOnUiThread { what(); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }; settle(1_200) }
    protected fun tap(what: SemanticsMatcher) { compose.onAllNodes(what and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle(1_200) }
    protected fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    protected fun to(item: Int) { compose.onNode(hasScrollToIndexAction()).performSemanticsAction(SemanticsActions.ScrollToIndex) { it(item) }; settle(700) }

    /** Words that end in "…" on purpose on the page [shoot] draws next: a bar's, which give way to its buttons. */
    protected var giving: Set<String> = emptySet()

    /** The newest window's picture (a pop-up is one of its own), and what's on it ([names]: what the test gave, kept as it is). */
    protected fun shoot(name: String, vararg names: String) {
        @Suppress("UNCHECKED_CAST")
        val windows = Class.forName("android.view.WindowManagerGlobal").let { it.getMethod("getWindowViews").invoke(it.getMethod("getInstance").invoke(null)) as List<View> }
        val root = windows.last { it.width > 0 && it.height > 0 }
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { root.draw(Canvas(bitmap)) }
        val folder = File(System.getProperty("qefto.screenshots") ?: "build/screenshots").apply { mkdirs() }
        File(folder, "bangla-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val kept = names.toList() + KEPT
        val left = compose.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap(::words).distinct().filter { text ->
            val own = kept.sortedByDescending { it.length }.fold(text) { t, k -> t.replace(k, "") }
            !hasBangla(own) && Regex("[A-Za-z]{2,}").containsMatchIn(own)
        }
        assertEquals("$name: still in English", emptyList<String>(), left)
        assertEquals("$name: cut words", giving.toList(), compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes().mapNotNull(::cut).distinct())
    }

    /** A text of Qefto's own that ends in "…" or breaks inside a word, where it does. */
    private fun cut(node: SemanticsNode): String? {
        val layout = ArrayList<TextLayoutResult>().also { found -> compose.runOnUiThread { node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(found) } }.firstOrNull() ?: return null
        val text = layout.layoutInput.text.text
        fun bangla(at: Int) = hasBangla(text.substring(at, at + 1))
        for (line in 0 until layout.lineCount) {
            val end = layout.getLineEnd(line)
            if (layout.isLineEllipsized(line) && hasBangla(text))
                return text + if (line == 0 && layout.getLineEnd(0, visibleEnd = true) < text.substringBefore(' ').length) " (not even its first word)" else " (…)"
            if (line < layout.lineCount - 1 && end in 1 until text.length && bangla(end - 1) && bangla(end)) return text.substring(0, end) + "|" + text.substring(end)
        }
        return null
    }

    private fun words(node: SemanticsNode): List<String> = node.config.let { c ->
        c.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + c.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            listOfNotNull(c.getOrNull(SemanticsProperties.StateDescription), c.getOrNull(SemanticsProperties.PaneTitle),
                c.getOrNull(SemanticsActions.OnClick)?.label, c.getOrNull(SemanticsActions.OnLongClick)?.label)
    }

    private companion object {
        /** Kinds of file, units, folders and names that are the same in Bangla. */
        val KEPT = listOf("Downloads / Qefto", "Downloads", "Qefto", "QEFTO", "Video", "Audio", "MP4", "MKV", "MP3", "M4A", "OPUS", "FLAC", "WAV", "H.264", "AAC", "KB/s", "MB/s", "kbps", "KB", "MB", "GB", "fps", "AM", "PM")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class BanglaMediaScreensTest : BanglaPages() {
    private val link = "https://www.youtube.com/watch?v=timelapse"
    private val found = MediaDetails(link, "Mountain timelapse in 4K", "Himal Films", 754, "", true, listOf(2160, 1440, 1080, 720), listOf("en", "bn", "hi"),
        listOf(CaptionTrack("manual:en", "en", "English", "eng", "https://x/1", "vtt", false, emptyMap()), CaptionTrack("auto:bn", "bn", "Bangla", "ben", "https://x/2", "vtt", true, emptyMap())))
    private val names = arrayOf(link, found.title, found.creator)

    private fun download(look: String, name: String) {
        app(Page.Download, look)
        shoot("download-$name")
    }
    @Test fun `Download, empty`() = download("light", "empty")
    @Test fun `Download, empty, night`() = download("orchid", "empty-night")

    /** What a link holds: quality, languages by their Bangla names, subtitles, when. */
    private fun media(name: String, look: String = "light") {
        page(look) { DownloadScreen(link, {}, Preferences(), {}, {}) }
        val model = ViewModelProvider(compose.activity)[DownloadModel::class.java]
        change { model.info = found }
        shoot("download-found-$name", *names)
        change { model.selectedCaptions = setOf("manual:en") }
        to(2)
        shoot("download-found-$name-2", *names)
        assertTrue(shows("ইংরেজি")); assertTrue("a language's name in Bangla, generated", shows("বাংলা · অটো"))
    }
    @Test fun `Download, a video found`() = media("day")
    @Test fun `Download, a video found, night`() = media("night", "jade")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h1100dp-xhdpi", fontScale = 1.3f) fun `Download, a video found, narrow`() = media("narrow")

    private val channel = "https://youtube.com/@himal"
    private fun list(n: Int, next: Int = 0, stopped: Boolean = false) = PlaylistDetails(Playlists.normalize(channel), "Himal Films - Videos", "Himal Films",
        List(n) { PlaylistEntry("https://www.youtube.com/watch?v=v$it", "Trail ${it + 1}", 400L + it, "") }, next > 0, stopped, next = next)
    private val listNames = arrayOf(channel, "Himal Films - Videos", "Himal Films", "Trail")

    private fun playlist(name: String, look: String, bar: Set<String> = emptySet()) {
        giving = bar
        app(Page.Download, look, Incoming(channel))
        tap(hasText("প্লেলিস্ট"))
        val model = ViewModelProvider(compose.activity)[DownloadModel::class.java]
        change { model.arrive(list(300, 301)) }
        to(2)
        assertTrue(shows("প্রথম ৩০০টি")); assertTrue(shows("৩০০টি নির্বাচিত")); assertTrue(shows("MP4, সেরা কোয়ালিটি"))
        shoot("download-list-$name", *listNames)
        to(3 + 51)
        shoot("download-list-$name-end", *listNames)
        tap(hasContentDescription("ফরম্যাট ও কোয়ালিটি নির্বাচন করুন") or hasText("৩০০টি নির্বাচিত", substring = true) and hasText("MP4", substring = true))
        shoot("download-list-$name-choices", *listNames)
    }
    @Test fun `Download, a channel`() = playlist("day", "light")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f) fun `Download, a channel, narrow`() = playlist("narrow", "light", setOf("৩০০টি নির্বাচিত (…)", "MP4, সেরা কোয়ালিটি (…)"))

    /** Every state a list's head and end can be in. */
    @Test fun `Download, a channel's other words`() = page {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ListHead(list(40), 40, true, {}, {}, {})
            ListHead(list(45, 46, stopped = true).copy(trouble = "The operation couldn't finish. Try again."), 3, false, {}, {}, {})
            ShowMore(300, 50, 250) {}
            ShowMore(300, 50, 12) {}
            ReadOn(true, 30, "", {}, {})
            ReadOn(false, 0, "This site could not be found.", {}, {})
        }
    }.also { shoot("download-list-words", *listNames) }

    /** Pick a time…: the days by name, and how far off it is. */
    private fun time(name: String) {
        page { DownloadScreen(link, {}, Preferences(), {}, {}) }
        val model = ViewModelProvider(compose.activity)[DownloadModel::class.java]
        change { model.info = found.copy(captions = emptyList(), languages = emptyList()) }
        to(2)
        tap(hasText("এখনই", substring = true) or hasContentDescription("এখনই", substring = true))
        shoot("download-when-$name", *names)
        tap(hasText("সময় নির্বাচন করুন…"))
        shoot("download-time-$name", *names)
        assertTrue(shows("আগামীকাল"))
    }
    @Test fun `Download, pick a time`() = time("day")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f) fun `Download, pick a time, narrow`() = time("narrow")

    private fun queue(filter: QueueFilter, name: String, look: String = "light") {
        fun add(title: String, audio: Boolean = false, at: Long = 0, change: (DownloadJob) -> DownloadJob) {
            val plan = DownloadPlan("https://example.com/$title", title, "", audio, if (audio) "mp3" else "mp4", if (audio) 0 else 1080, "", "", emptyList(), Destination().forMedia(audio), notBefore = at)
            store.enqueue(listOf(plan)) { p -> if (p.scheduled) DownloadScheduler.waitingText(p) else null }.forEach { store.update(it.id, change) }
        }
        add("Wild one") { it.copy(state = JobState.FAILED, status = "This site could not be found.") }
        add("Wild two") { it.copy(state = JobState.FAILED, status = "Cannot create the folder 2024.") }
        add("Tide", audio = true) { it.copy(state = JobState.DONE, status = "Saved · Cover shown in Qefto only", uri = "content://media/2", fileName = "Tide.mp3") }
        add("Studio") { it.copy(state = JobState.DONE, status = "Saved · Subtitles delayed", uri = "content://media/1", fileName = "Studio.mp4", missingCaptions = true, retryAt = System.currentTimeMillis() + 65_000) }
        add("Later", at = System.currentTimeMillis() + 90_000_000) { it }
        add("Rain", audio = true) { it }
        add("Trail") { it.copy(state = JobState.DOWNLOADING, percent = 42f, status = "3.1 MB/s · 0:48 left") }
        val jobs = store.downloads.value
        page(look) { QueueScreen(jobs, store, {}, { _, _ -> }, start = filter) }
        shoot("queue-$name", "Wild one", "Wild two", "Tide", "Studio", "Later", "Rain", "Trail")
        jobs.forEach { store.drop(it.id) }
    }
    @Test fun `Queue, running`() {
        queue(QueueFilter.ACTIVE, "active")
        assertTrue(shows("৩.১ MB/s · বাকি ০:৪৮")); assertTrue(shows("১০৮০p MP4")); assertTrue(shows("শুরু হবে"))
    }
    @Test fun `Queue, done, night`() { queue(QueueFilter.DONE, "done-night", "jade"); assertTrue(shows("সেভ হয়েছে · কভার শুধু Qefto-তে দেখা যাবে")) }
    @Test fun `Queue, failed`() { queue(QueueFilter.FAILED, "failed"); assertTrue("a folder's name keeps its digits", shows("2024 ফোল্ডারটি তৈরি করা গেল না।")) }
    @Test @Config(sdk = [36], qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f) fun `Queue, done, narrow`() = queue(QueueFilter.DONE, "done-narrow")

    private fun library(name: String, look: String = "light", more: () -> Unit = {}) {
        val hour = 3_600_000L; val now = System.currentTimeMillis()
        fun video(n: Int, file: String, ago: Long) = LibraryItem(Uri.parse("content://media/external/video/$n"), file, "video/mp4", 700_000_000L + n, now - ago, "Video", 1920, 1080, 6_000_000)
        val items = listOf(video(1, "Trail.mp4", 5 * 60_000L), video(2, "Dark S01E01.mkv", 3 * hour), video(3, "Dark S01E02.mkv", 30 * hour), video(4, "Studio.mp4", 100 * hour), video(5, "Tide.mp4", 900 * hour),
            LibraryItem(Uri.parse("content://media/external/audio/9"), "Rain.mp3", "audio/mpeg", 4_200_000, now - 50 * hour, "Audio"))
        PlaybackMemory.savePosition(compose.activity, PlaybackMemory.key("Studio.mp4"), "Studio.mp4", items[3].uri.toString(), 1_500_000, 6_000_000, true)
        app(Page.Library, look)
        val model = ViewModelProvider(compose.activity)[LibraryModel::class.java]
        @Suppress("UNCHECKED_CAST")
        change { (LibraryModel::class.java.getDeclaredField("items\$delegate").apply { isAccessible = true }.get(model) as MutableState<List<LibraryItem>?>).value = items }
        shoot("library-$name", *files)
        more()
    }
    private val files = arrayOf("Dark S01E01", "Dark S01E02", "Trail", "Studio", "Tide", "Dark", "Rain", ".mp3", ".mkv", ".mp4")
    @Test fun `Library, videos and songs`() = library("day") {
        tap(hasText("অডিও"))
        shoot("library-songs", *files)
        assertTrue(shows("২ দিন আগে"))
    }
    @Test fun `Library, night`() = library("night", "orchid")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h900dp-xhdpi", fontScale = 1.3f) fun `Library, narrow`() = library("narrow")
    @Test fun `Library, empty`() { app(Page.Library); shoot("library-empty") }

    /** A phone with these folders and All files access. */
    private fun phone(vararg folders: String) {
        ShadowEnvironment.addExternalDir("phone")
        val phone = android.os.Environment.getExternalStorageDirectory().apply { mkdirs() }.canonicalFile
        shadowOf(compose.activity.getSystemService(android.os.storage.StorageManager::class.java)).addStorageVolume(
            StorageVolumeBuilder("primary", phone, "Internal", android.os.Process.myUserHandle(), "mounted").setIsPrimary(true).build())
        shadowOf(compose.activity.getSystemService(android.app.AppOpsManager::class.java))
            .setMode("android:manage_external_storage", android.os.Process.myUid(), compose.activity.packageName, android.app.AppOpsManager.MODE_ALLOWED)
        folders.forEach { File(phone, it).mkdirs() }
    }

    private fun settings(name: String, look: String = "light") {
        phone()
        page(look) { MediaSettingsScreen(store, Preferences()) }
        shoot("media-settings-$name", "Netscape")
        tap(hasText("সমস্যা খোঁজা ও ক্লিনআপ"))
        shoot("media-diagnostics-$name", "Android", "API", "yt-dlp", "FFmpeg", "QuickJS", android.os.Build.VERSION.RELEASE, *android.os.Build.SUPPORTED_ABIS)
    }
    @Test @Config(sdk = [36], qualifiers = "w411dp-h1500dp-xhdpi") fun `Media's settings`() = settings("day")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h2000dp-xhdpi", fontScale = 1.3f) fun `Media's settings, narrow`() = settings("narrow")

    private fun folder(name: String) {
        phone("Movies", "Music")
        page { DestinationDialog(Destination(), {}, {}) }
        shoot("save-location-$name", "All files access")
        tap(hasText("নিজের পছন্দের ফোল্ডার")); settle(1_500)
        tap(hasText("ফোনের স্টোরেজ") and hasClickAction()); settle(1_500)
        val phone = android.os.Environment.getExternalStorageDirectory().canonicalPath
        shoot("save-location-$name-folders", phone, "Movies", "Music", "dev.nostafobic.qefto.debug-cache")
        to(2)
        tap(hasText("Movies")); settle(1_500)
        to(1)
        shoot("save-location-$name-inside", phone, "Movies", "dev.nostafobic.qefto.debug-cache")
        assertTrue(shows("এখানে কোনো ফোল্ডার নেই"))
    }
    @Test fun `Save location`() = folder("day")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f) fun `Save location, narrow`() = folder("narrow")
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class BanglaPlayerScreensTest : BanglaPages() {
    private val queue = listOf("Midnight drive.m4a", "Golden hour.mp3", "Lecture 04.mp4").mapIndexed { i, name -> QueueEntry(Uri.parse("content://media/$i"), name) }
    private val names = arrayOf("Midnight drive", "Golden hour", "Lecture 04", ".mp4", "Movies", "Commentary", "lecture")
    private val clock = PlayerClock().apply { position = 3_083_000; duration = 6_214_000; buffered = 3_120_000 }
    private val actions = object : PlayerActions {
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
        override val openElsewhere: (() -> Unit)? = {}
        override val fixSeeking: (() -> Unit)? = {}
    }
    private val video by lazy { PlayerView("Lecture 04", playing = false, video = true, wide = true, index = 2, queue = queue, hasPrevious = true,
        audioTracks = listOf(TrackOption("0:0", dev.nostafobic.qefto.design.languageName("en"), true), TrackOption("1:0", "Commentary", false)),
        textTracks = listOf(TrackOption("2:0", trackLabel("lecture · file"), true)), sleep = PlaybackService.Sleep(until = System.currentTimeMillis() + 900_000, minutes = 15),
        details = VideoDetails(1920, 1080, 23.976f, "H.264", "AAC", 2)) }
    private val where = PlayingFile(PlayingFile.Source.Phone, 734_003_200, 1_766_600_000_000, "Movies")

    private fun player(view: PlayerView, look: String = "light", full: Boolean = false) = page(look) {
        PlayerUi(view, clock, actions, null, null, full, where) { modifier ->
            Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF1B3B6F), Color(0xFF6A2C70), Color(0xFFE07A5F)))))
        }
    }

    private fun song(name: String, look: String = "light") {
        player(PlayerView("Golden hour", playing = true, index = 1, queue = queue, repeat = Player.REPEAT_MODE_ALL, speed = 1.25f, sleep = PlaybackService.Sleep(endOfItem = true), audioTracks = video.audioTracks), look)
        assertTrue(shows("১.২৫×")); assertTrue(shows("২ / ৩"))
        shoot("player-song-$name", *names)
    }
    @Test fun `a song`() = song("day")
    @Test fun `a song, night`() = song("night", "orchid")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f) fun `a song, narrow`() = song("narrow")

    @Test fun `a video, upright, resumed`() { player(video.copy(resumedAt = 1_011_000)); shoot("player-video", *names); assertTrue(shows("১৬:৫১ থেকে চলছে")); assertTrue(shows("৫১:২৩")) }
    @Test @Config(sdk = [36], qualifiers = "w320dp-h640dp-xhdpi", fontScale = 1.3f) fun `a video, narrow, resumed`() { player(video.copy(resumedAt = 1_011_000)); shoot("player-video-narrow", *names) }
    @Test @Config(sdk = [36], qualifiers = "w891dp-h411dp-land-xxhdpi") fun `a video in full screen, its zones first, then what can't jump`() {
        player(video, full = true)
        shoot("player-zones", *names)
        settle(8_000)
        compose.runOnUiThread { }
        shoot("player-full", *names)
    }
    @Test fun `a video without an index`() { player(video.copy(unseekable = true)); shoot("player-index", *names) }
    @Test fun `a video being fixed`() { player(video.copy(unseekable = true, fixing = 0.42f)); shoot("player-fixing", *names); assertTrue(shows("ইনডেক্স যোগ হচ্ছে… ৪২%")) }
    @Test fun `Up next`() { player(video.copy(upNext = UpNext.Card("Golden hour", android.os.SystemClock.uptimeMillis() + 900_000))); shoot("player-next", *names) }
    @Test fun `a file that can't be played`() {
        player(PlayerView("Golden hour", index = 1, queue = queue, error = dev.nostafobic.qefto.design.tr("This file can't be played here. It may be damaged or use an unsupported codec.")))
        shoot("player-error", *names)
    }

    private fun options(name: String, look: String = "light") {
        player(video, look)
        tap(hasContentDescription("প্লেয়ারের অপশন"))
        shoot("player-options-$name", *names)
    }
    @Test @Config(sdk = [36], qualifiers = "w411dp-h1500dp-xhdpi") fun `Playback options`() = options("day")
    @Test @Config(sdk = [36], qualifiers = "w411dp-h1500dp-xhdpi") fun `Playback options, night`() = options("night", "jade")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h2000dp-xhdpi", fontScale = 1.3f) fun `Playback options, narrow`() = options("narrow")
    @Test fun `audio and subtitles`() {
        player(video)
        tap(hasContentDescription("অডিও ও সাবটাইটেল"))
        shoot("player-tracks", *names)
        assertTrue(shows("lecture · ফাইল"))
    }
}
