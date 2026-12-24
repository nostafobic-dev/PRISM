package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.Lang
import dev.nostafobic.qefto.design.QeftoLang
import dev.nostafobic.qefto.design.ToastGlyph
import dev.nostafobic.qefto.design.ToastMessage
import dev.nostafobic.qefto.design.num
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

    @Test fun `every text has its Bangla, with the same places, and no line is left over`() {
        val lines = QeftoLang.read(File("src/main/res/raw/lang_bn.tsv").readText())
        val used = code.walk().filter { it.extension == "kt" && it.name != "Lang.kt" }.flatMap { texts(it.readText()) }.toSet() +
            PrivacyPolicy.summary(File("../PRIVACY.md").readText())
        assertTrue("found ${used.size} texts", used.size > 300)
        assertEquals("texts without Bangla (docs/redesign/bangla/tools/lang.py)", emptyList<String>(), used.filter { it !in lines })
        assertEquals("lines nothing uses", emptyList<String>(), lines.keys.filter { it !in used })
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
