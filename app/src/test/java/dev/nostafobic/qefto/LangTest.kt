package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.QeftoLang
import dev.nostafobic.qefto.design.ToastGlyph
import dev.nostafobic.qefto.design.ToastMessage
import dev.nostafobic.qefto.design.agoText
import dev.nostafobic.qefto.design.languageName
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.Side
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** A source file with its texts as they were before [tr] (2.1.1), for the tests that find a button in the code by its English words. */
internal fun File.inEnglish(): String = readText().replace(Regex("\\b(?:tr|msg${if (extension == "js") "|t|say" else ""})\\((\"(?:[^\"\\\\]|\\\\.)*\")\\)"), "\$1")

/** 2.1.1 (N-387): Qefto in Bangla: every text in the code has its line, and the words, digits and names come out right. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LangTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val code = File("src/main/java/dev/nostafobic/qefto")
    private val place = Regex("\\{=?\\d*\\}")

    @After fun english() = QeftoLang.set(app, Lang.English)

    /** The texts in tr("…") and msg("…") of [src], pieces joined by + as one. */
    private fun texts(src: String): List<String> = Regex("\\b(?:tr|msg)\\(\\s*((?:\"(?:[^\"\\\\]|\\\\.)*\"(?:\\s*\\+\\s*(?=\"))?)+)").findAll(src).map { call ->
        Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(call.groupValues[1]).joinToString("") { it.groupValues[1] }
            .replace("\\n", "\n").replace("\\\"", "\"").replace("\\$", "$").replace("\\\\", "\\")
    }.toList()

    /** 2.1.1 part 6: the texts of the hub's pages in a browser: in the HTML (as WebWords.kt finds them) and in t("…") and say("…") of the scripts. */
    private fun web(): Set<String> {
        val hub = File("src/main/assets/hub")
        val pages = listOf("index.html", "watch.html").flatMap { name ->
            val html = File(hub, name).readText().replace(Regex("<svg.*?</svg>|<kbd>.*?</kbd>|<!--.*?-->|<script.*?</script>", RegexOption.DOT_MATCHES_ALL), "")
            Regex("(?<=>)[^<>]*[A-Za-z][^<>]*(?=<)").findAll(html).map { it.value.trim() } +
                Regex("\\b(?:aria-label|placeholder|title|alt)=\"([^\"]*[A-Za-z][^\"]*)\"").findAll(html).map { it.groupValues[1] }
        }.map { it.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&") } - setOf("QEFTO", "Qefto")
        val scripts = hub.listFiles()!!.filter { it.extension == "js" }.flatMap { f ->
            Regex("(?<![\\w.])(?:t|say)\\(\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(f.readText()).map { it.groupValues[1].replace("\\\"", "\"") }
        }
        return (pages + scripts).toSet()
    }

    @Test fun `every text has its Bangla, with the same places, and no line is left over`() {
        val lines = QeftoLang.read(File("src/main/res/raw/lang_bn.tsv").readText())
        val used = code.walk().filter { it.extension == "kt" && it.name != "Lang.kt" }.flatMap { texts(it.readText()) }.toSet() +
            PrivacyPolicy.summary(File("../PRIVACY.md").readText()) + web()
        assertTrue("found ${used.size} texts", used.size > 300)
        assertEquals("texts without Bangla (docs/redesign/bangla/tools/lang.py)", emptyList<String>(), used.filter { it !in lines })
        assertEquals("lines nothing uses", emptyList<String>(), lines.keys.filter { it !in used })
        // What's kept in English with its parts filled in (msg with parts) is known by its words, so its line says so.
        val kept = code.walk().filter { it.extension == "kt" && it.name != "Lang.kt" }.flatMap { file -> Regex("\\bmsg\\(\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(file.readText()).map { it.groupValues[1] } }.filter { place.containsMatchIn(it) }.toSet()
        assertEquals(kept, File("src/main/res/raw/lang_bn.tsv").readLines().filter { it.endsWith("\tkept") }.map { it.substringBefore('\t') }.toSet())
        lines.forEach { (en, bn) ->
            assertEquals(en, place.findAll(en).count(), place.findAll(bn).count())
            assertFalse("a unit in Bangla letters: $bn", Regex("এমবি|জিবি|কেবি").containsMatchIn(bn))
        }
    }

    @Test fun `numbers turn Bangla, names and version numbers don't`() {
        assertEquals("3 on this phone", tr("{} on this phone", 3))
        QeftoLang.set(app, Lang.Bangla)
        assertEquals("এই ফোনে ৩টি", tr("{} on this phone", 3))
        assertEquals("cat 12.mp4 এই ফোনে আগে থেকেই আছে", tr("{} is already on this phone", "cat 12.mp4"))
        assertTrue(tr("Version {} ({})", "2.1.1", 377).endsWith("2.1.1 (377)"))
        assertEquals("৩.২ GB", num("3.2 GB"))
        assertEquals("৫১২ KB", num("512 kB"))
        assertEquals("Never translated", tr("Never translated"))
        assertEquals("মিডিয়া", Side.Media.title)
        assertEquals("সারি", Destination.Queue.label)
        QeftoLang.set(app, Lang.English)
        assertEquals("Media", Side.Media.title)
        assertEquals("3.2 GB", num("3.2 GB"))
    }

    @Test fun `a status or an error kept in English is told in Bangla, its names as they are`() {
        val job = DownloadJob(plan = DownloadPlan("https://example.com", "Trail", "", false, "mp4", 1080, "", "", emptyList(), Destination()), state = JobState.FAILED,
            status = userError(java.io.IOException(dev.nostafobic.qefto.design.msg("Cannot create the folder {}.", "2024"))))
        assertEquals("Cannot create the folder 2024.", job.said)
        QeftoLang.set(app, Lang.Bangla)
        assertEquals("kept in English", "Cannot create the folder 2024.", DownloadJob.read(job.json()).status)
        assertEquals("2024 ফোল্ডারটি তৈরি করা গেল না।", job.said)
        assertEquals("৩.১ MB/s · বাকি ০:৪৮", told(DownloadEvent.Progress(42f, "3.1 MB/s", 48).detail))
        assertEquals("MP3 ফরম্যাটে কনভার্ট হচ্ছে", told((DownloadTracker("mp3").read("[ExtractAudio] Destination: x.mp3") as DownloadEvent.Phase).status))
        assertEquals("সেভ হয়েছে · সাবটাইটেল পাওয়া যায়নি", told("Saved · Subtitles unavailable"))
        val own = "ERROR: [youtube] x: Video unavailable · Saved by nobody"
        assertEquals("a site's own words stay", own, told(own))
        assertEquals(ToastGlyph.of("Removed from queue", false), ToastMessage(tr("Removed from queue")).mark)
    }

    @Test fun `a scheduled download says its day in Bangla`() {
        val at = java.util.Calendar.getInstance().apply { set(2030, java.util.Calendar.DECEMBER, 24, 3, 0, 0) }.timeInMillis
        val plan = DownloadPlan("https://example.com", "Trail", "", false, "mp4", 1080, "", "", emptyList(), Destination(), notBefore = at, wifiOnly = true)
        val job = DownloadJob(plan = plan, status = DownloadScheduler.waitingText(plan))
        assertTrue(job.said, job.said.startsWith("Starts ") && job.said == job.status)
        QeftoLang.set(app, Lang.Bangla)
        assertTrue(job.said, job.said.startsWith("শুরু হবে ২৪ ডিসেম্বর, ৩:০০") && job.said.endsWith(" · শুধু ওয়াই-ফাইয়ে"))
        assertTrue("still English on disk", job.status.startsWith("Starts "))
        assertEquals("১৭ ঘণ্টা ২০ মিনিট পর", DownloadScheduler.fromNow(1_000_000L + (17 * 60 + 20) * 60_000L, 1_000_000L))
    }

    @Test fun `the download notification in Bangla`() {
        QeftoLang.set(app, Lang.Bangla)
        fun job(title: String, state: JobState, status: String = "Waiting for a download slot") = DownloadJob(plan = DownloadPlan("https://example.com/$title", title, "", false, "mp4", 1080, "", "", emptyList(), Destination()), state = state, status = status)
        val running = job("Trail", JobState.DOWNLOADING).copy(percent = 45f, done = 18_000_000, size = 40_000_000, speed = "3.1 MB/s", eta = 200)
        val notice = DownloadNotice.of(listOf(running, job("Tide", JobState.QUEUED)))
        assertEquals("Trail", notice.title); assertEquals("১৮ MB / ৪০ MB", notice.text)
        assertEquals("৩.১ MB/s · আর ৩ মিনিট · সারিতে আরও ১টি", notice.subText); assertEquals("৪৫%", notice.chip)
        assertEquals("ভিডিও ও অডিও জোড়া হচ্ছে", DownloadNotice.of(listOf(job("Trail", JobState.PROCESSING, "Merging video and audio"))).text)
        val done = DownloadNotice.result(listOf(job("Trail", JobState.DONE), job("Tide", JobState.DONE), job("Rain", JobState.FAILED, "x")))!!
        assertEquals("২টি সেভ হয়েছে · ১টি ব্যর্থ", done.title)
    }

    @Test fun `how long ago, and languages by name`() {
        QeftoLang.set(app, Lang.Bangla)
        val now = java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.DECEMBER, 24, 20, 0, 0) }.timeInMillis
        val hour = 3_600_000L
        assertEquals(listOf("এইমাত্র", "৫ মিনিট আগে", "৩ ঘণ্টা আগে", "গতকাল", "৩ দিন আগে", "১৪ ডিসেম্বর"),
            listOf(20_000L, 5 * 60_000L, 3 * hour, 26 * hour, 72 * hour, 240 * hour).map { agoText(now - it, now) })
        assertEquals("ইংরেজি", languageName("en", "English")); assertEquals("a site's own name for it", "English - Commentary", languageName("en", "English - Commentary"))
        QeftoLang.set(app, Lang.English)
        assertEquals("English", languageName("en")); assertEquals("English", languageName("en", "English"))
    }

    @Test fun `a first start follows the phone, an update keeps English`() {
        assertEquals(Lang.Bangla, Lang.first("bn", fresh = true))
        assertEquals(Lang.English, Lang.first("bn", fresh = false))
        assertEquals(Lang.English, Lang.first("de", fresh = true))
        assertEquals(Lang.English, Lang.first(null, fresh = true))
        // The store is one per app, so an earlier test's would save to that test's phone.
        GrabStore::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        val store = GrabStore.get(app)
        store.setPreferences { it.copy(language = "bn") }
        assertEquals(Lang.Bangla, QeftoLang.current)
        QeftoLang.set(app, Lang.English)
        QeftoLang.start(app)
        assertEquals("kept over a restart", Lang.Bangla, QeftoLang.current)
        store.setPreferences { it.copy(language = "en") }
        assertEquals(Lang.English, QeftoLang.current)
    }

    @Test fun `a rolling count keeps a Bangla word whole`() {
        assertEquals(listOf("৪২", "টি"), dev.nostafobic.qefto.design.rollingParts("৪২টি"))
        assertEquals(listOf("১২", " / ", "৩০"), dev.nostafobic.qefto.design.rollingParts("১২ / ৩০"))
        assertEquals(listOf("3", " of ", "12"), dev.nostafobic.qefto.design.rollingParts("3 of 12"))
        assertEquals("a Bangla number is one, to know which way it rolls", 42L, "৪২".toLongOrNull())
    }

    @Test fun `a message in Bangla keeps its picture and its two lines`() {
        QeftoLang.set(app, Lang.Bangla)
        val copied = ToastMessage(tr("Copied the newest part of the log"))
        assertEquals(ToastGlyph.Copy, copied.mark)
        assertEquals(ToastGlyph.Copy, ToastMessage(tr("Copied link from {}", "youtube.com")).mark)
        val (title, more) = ToastMessage(tr("That tip won't show again. You › Tips turns them all off.")).parts
        assertTrue(title, title.endsWith("দেখানো হবে না")); assertTrue(more!!.startsWith("সব"))
    }

    @Test fun `the tip about Bangla comes first, once, only to a phone that speaks it`() {
        val tip = Tips.of(Tips.LANGUAGE)!!
        assertEquals(tip, Tips.choose(Tips.all, TipFacts(banglaPhone = true), TipBook(), 2, 1_000L))
        assertFalse(tip.fits(TipFacts()))
        Tips.shown(app, tip, 1_000L)
        val book = Tips.book(app)
        assertTrue(Tips.LANGUAGE in book.used)
        assertFalse(tip == Tips.choose(Tips.all, TipFacts(banglaPhone = true), book, 3, 1_000L + Tips.GAP_MS + 1))
    }
}
