package dev.nostafobic.qefto

import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.QeftoLang
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.files.FileJobs
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.files.fileJobNotice
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.RandomAccessFile
import dev.nostafobic.qefto.ui.shell.Destination as Page

/** 2.1.1 part 5: the Files side in Bangla, with pictures (app/build/screenshots/bangla-files-*.png). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class BanglaFilesScreensTest : BanglaPages() {
    private val wrong = ArrayList<String>()
    private val context get() = compose.activity.applicationContext
    private fun pic(name: String, vararg names: String) { runCatching { shoot("files-$name", *names, *GIVEN) }.onFailure { wrong += it.message.orEmpty() } }

    @Before fun phone() {
        FakeMedia.rows.clear()
        Robolectric.buildContentProvider(FakeMedia::class.java).create("media")
        PhoneFiles.accessCheck = { true }
        PhoneFiles.root.listFiles().orEmpty().forEach { it.deleteRecursively() }
    }
    @After fun done() {
        FakeMedia.rows.clear()
        PhoneFiles.accessCheck = { android.os.Environment.isExternalStorageManager() }
        assertEquals("", wrong.joinToString("\n"))
    }

    /** A file on the phone, as long as asked (it takes no room), and in Android's index. */
    private fun file(path: String, mime: String, size: Long, text: String? = null): File = File(PhoneFiles.root, path).apply {
        parentFile!!.mkdirs()
        if (text != null) writeText(text.repeat(50_000)) else RandomAccessFile(this, "rw").use { it.setLength(size) }
        FakeMedia.rows += FakeMedia.Row(this, mime, System.currentTimeMillis() - 3_600_000L * (FakeMedia.rows.size + 1))
    }

    private fun some() {
        file("Download/report.pdf", "application/pdf", 2_400_000)
        file("Download/holiday.zip", "application/zip", 48_000_000)
        file("Download/map.jpg", "image/jpeg", 900_000)
        File(PhoneFiles.root, "Download/Trip").mkdirs()
        file("Movies/film.mkv", "video/x-matroska", 2_600_000_000)
        file("Movies/clip.mp4", "video/mp4", 180_000_000)
        file("Music/song.mp3", "audio/mpeg", 6_000_000)
    }

    private fun long(what: SemanticsMatcher) { compose.onAllNodes(what).onFirst().performSemanticsAction(SemanticsActions.OnLongClick); settle(1_200) }
    private fun type(text: String) { compose.onAllNodes(hasSetTextAction()).onFirst().performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(text)) }; settle(3_000) }
    /** A pop-up's own button: the page under it may have one with the same word. */
    private fun tapLast(word: String) { compose.onAllNodes(hasText(word) and hasClickAction()).let { it[it.fetchSemanticsNodes().size - 1] }.performSemanticsAction(SemanticsActions.OnClick); settle(1_200) }
    private val key = SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)

    private fun browse(name: String, look: String = "light") {
        some()
        app(Page.Files, look)
        pic("home-$name")
        tap(hasText("ফোনের মেমোরি"))
        tap(hasText("Download"))
        assertTrue(shows("report.pdf"))
        pic("folder-$name")
        long(hasText("report.pdf") and key)
        tap(hasText("Trip") and key)
        assertTrue(shows("২টি নির্বাচিত"))
        pic("picked-$name")
        tap(hasText("আরও") or hasContentDescription("আরও"))
        pic("more-$name")
        tap(hasText("বিস্তারিত"))
        pic("details-$name")
        tapLast("ঠিক আছে")
        tap(hasText("কপি করুন") or hasContentDescription("কপি করুন"))
        pic("copy-$name")
        tapLast("বাতিল")
        tap(hasText("মুছুন") or hasContentDescription("মুছুন"))
        pic("delete-$name")
    }
    @Test fun `Browse`() = browse("day")
    @Test fun `Browse, night`() = browse("night", "jade")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h1100dp-xhdpi", fontScale = 1.3f) fun `Browse, narrow`() = browse("narrow")

    private fun kinds(name: String) {
        some()
        app(Page.Files)
        tap(hasText("ভিডিও")); pic("videos-$name")
        change { compose.activity.onBackPressedDispatcher.onBackPressed() }
        tap(hasText("ছবি")); pic("photos-$name")
        change { compose.activity.onBackPressedDispatcher.onBackPressed() }
        // Nothing of the kind.
        tap(hasText("APK")); pic("none-$name")
    }
    @Test fun `Kinds`() = kinds("day")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h1100dp-xhdpi", fontScale = 1.3f) fun `Kinds, narrow`() = kinds("narrow")

    @Test fun `The kinds, empty`() {
        app(Page.Files)
        tap(hasText("ছবি")); assertTrue(shows("এই ফোনের ছবি এখানে দেখা যাবে।")); pic("photos-empty")
        change { compose.activity.onBackPressedDispatcher.onBackPressed() }
        tap(hasText("ভিডিও")); assertTrue(shows("এই ফোনের ভিডিও এখানে দেখা যাবে।"))
        change { compose.activity.onBackPressedDispatcher.onBackPressed() }
        tap(hasText("অডিও")); assertTrue(shows("এখানে কোনো ফাইল নেই।"))
    }

    private fun search(name: String) {
        some()
        app(Page.FilesSearch); pic("search-$name")
        type("film"); assertTrue(shows("১টি পাওয়া গেছে")); pic("search-found-$name", "film")
        type("zzz"); assertTrue(shows("“zzz”")); pic("search-none-$name", "zzz")
    }
    @Test fun `Search`() = search("day")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h1100dp-xhdpi", fontScale = 1.3f) fun `Search, narrow`() = search("narrow")

    private fun clean(name: String, look: String = "light") {
        some()
        listOf("Download/a.txt", "Documents/a.txt", "Documents/b.txt").forEach { file(it, "text/plain", 0, "the same words ") }
        Tips.setOn(compose.activity, true)
        app(Page.FilesClean, look)
        assertTrue(shows("১০০ MB-এর বেশি"))
        pic("clean-$name")
        tap(hasText("film.mkv")); pic("clean-picked-$name")
        tap(hasText("ডুপ্লিকেট")); pic("duplicates-$name")
        tap(hasText("ডুপ্লিকেট খুঁজুন")); settle(2_000)
        assertTrue(shows("৩টি কপি")); pic("duplicates-found-$name")
    }
    @Test fun `Clean`() = clean("day")
    @Test fun `Clean, night`() = clean("night", "orchid")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h1100dp-xhdpi", fontScale = 1.3f) fun `Clean, narrow`() = clean("narrow")
    @Test fun `Clean, nothing large`() { app(Page.FilesClean); assertTrue(shows("এই ফোনে ১০০ MB-এর বেশি কিছু নেই।")); pic("clean-none") }

    private fun apps(name: String) {
        val source = File.createTempFile("app", ".apk").apply { RandomAccessFile(this, "rw").use { it.setLength(24_000_000) } }
        listOf("Notes", "Weather").forEach { label ->
            val pkg = "com.example.${label.lowercase()}"
            val pm = shadowOf(compose.activity.packageManager)
            pm.installPackage(PackageInfo().apply {
                packageName = pkg; versionName = "2.4"
                applicationInfo = ApplicationInfo().apply { packageName = pkg; sourceDir = source.path; publicSourceDir = source.path; nonLocalizedLabel = label }
            })
            val main = android.content.ComponentName(pkg, "$pkg.Main")
            pm.addActivityIfNotPresent(main)
            pm.addIntentFilterForActivity(main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        }
        app(Page.FilesApps); pic("apps-$name", "Notes", "Weather")
        assertTrue(shows("Notes"))
        tap(hasText("Notes")); assertTrue(shows("১টি ফোনে সেভ করুন")); pic("apps-picked-$name", "Notes", "Weather")
    }
    @Test fun `Apps`() = apps("day")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h1100dp-xhdpi", fontScale = 1.3f) fun `Apps, narrow`() = apps("narrow")

    private fun settings(name: String, look: String = "light") {
        app(Page.FilesSettings, look); pic("settings-$name")
        PhoneFiles.accessCheck = { false }
    }
    @Test @Config(sdk = [36], qualifiers = "w411dp-h1700dp-xhdpi") fun `Settings`() = settings("day")
    @Test @Config(sdk = [36], qualifiers = "w320dp-h2300dp-xhdpi", fontScale = 1.3f) fun `Settings, narrow`() = settings("narrow", "jade")
    @Test fun `Before Files may look`() { PhoneFiles.accessCheck = { false }; app(Page.Files); pic("access") }

    /** What the notification of a file job says, and an install that didn't go through: written in English, told in Bangla. */
    @Test fun `The words of jobs and installs`() {
        fun title(kind: FileJobs.Kind, count: Int, into: String = "Trip") = fileJobNotice(FileJobs.Running(kind, count, into, "a.mp4", 1_200, 3_400, 2), null).title
        assertEquals("৩টি কপি হচ্ছে Trip-এ", title(FileJobs.Kind.Copy, 3))
        assertEquals("১টি মুভ হচ্ছে Trip-এ", title(FileJobs.Kind.Move, 1))
        assertEquals("২টি দিয়ে Trip.zip তৈরি হচ্ছে", title(FileJobs.Kind.Zip, 2, "Trip.zip"))
        assertEquals("১২টি মোছা হচ্ছে", title(FileJobs.Kind.Delete, 12))
        assertEquals("ইনস্টল বাতিল হয়েছে।", told(msg("Install cancelled.")))
        assertEquals("Android's own words stay as they come", "INSTALL_FAILED_X", told("INSTALL_FAILED_X"))
        QeftoLang.set(RuntimeEnvironment.getApplication(), Lang.English)
        assertEquals("Copying 3 items to Trip", title(FileJobs.Kind.Copy, 3))
        assertEquals("Moving an item to Trip", title(FileJobs.Kind.Move, 1))
        assertEquals("Compressing 2 items into Trip.zip", title(FileJobs.Kind.Zip, 2, "Trip.zip"))
        assertEquals("Deleting an item", title(FileJobs.Kind.Delete, 1))
    }

    private companion object {
        val GIVEN = arrayOf("report.pdf", "holiday.zip", "map.jpg", "Trip", "film.mkv", "film", "clip.mp4", "clip", "song.mp3", "a.txt", "b.txt", "Download", "Movies", "Music", "Documents", "DCIM", "ZIP",
            "APK", ".apks", " / Apps", "App backups", "application/pdf", "Camera", "All files access")
    }
}
