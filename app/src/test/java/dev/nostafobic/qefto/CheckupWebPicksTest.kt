package dev.nostafobic.qefto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Checkup part 4, the owner's picks for the hub's web pages (N-368): A2, E14a, E14b, E15, E16a, E16b, E17, E18, E19a (with
 * the owner's order on a computer), E19b and E24. What the pages look like is checked in Chromium by
 * `tools/hub/theme-check.mjs`; these keep the rules that make it so.
 */
class CheckupWebPicksTest {
    private val hub = File("src/main/assets/hub").takeIf { it.isDirectory } ?: File("app/src/main/assets/hub")
    private val index = File(hub, "index.html").readText()
    private val css = File(hub, "hub.css").readText()
    private val themed = File(hub, "themed.css").readText()
    private val watch = File(hub, "watch.css").readText()

    @Test fun aMessageStandsAboveTheNoteAndGlidesDownWhenItGoes() {
        assertTrue(Regex("\\.dock\\{[^}]*flex-direction:column-reverse").containsMatchIn(css))
        assertEquals("one message box", 1, Regex("id=\"toast\"").findAll(index).count())
        assertTrue(File(hub, "hub.js").readText().contains("if (toast.hidden || matchMedia(\"(prefers-reduced-motion:reduce)\").matches) return;"))
    }

    @Test fun plainDarkIsFlatWithSolidCardsAndButtons() {
        assertTrue(css.contains("--ground:#0b0b0d"))
        assertTrue(index.contains("content=\"#0b0b0d\" media=\"(prefers-color-scheme: dark)\""))
        assertTrue(watch.contains("html,body{margin:0;min-height:100%;background:#0b0b0d"))
        assertTrue(css.contains(".silver{background:#f4f4f7;color:#0e0e10"))
        assertTrue(watch.contains(".button.primary{color:#0e0e10;background:#f4f4f7}"))
        assertTrue(css.contains(".glass,dialog{background:#17171a;border:1px solid #2a2a2f;box-shadow:none"))
        assertTrue(css.contains(".rail button[aria-current=page]{background:#f4f4f7"))
    }

    @Test fun theClipboardsFirstItemHasRoomAboveIt() {
        assertTrue(css.contains("#clips{margin-top:1rem}"))
    }

    @Test fun theWordsArePlain() {
        assertTrue(Regex("<button type=\"submit\" class=\"silver\">Send</button>").containsMatchIn(index))
        val transfer = File(hub, "transfer.js").inEnglish()
        // 371: "Saved" once it's saved here and the phone's copy is gone.
        assertTrue(transfer.contains("if (done(status)) return !mine && item.gone ? \"Saved\" : \"Checked\";"))
        assertTrue(transfer.contains("button(\"Check again\""))
        for (old in listOf("Create offer", "Verified by host", "Verify bytes", "SHA-256 verified")) {
            assertFalse(old, index.contains(old) || transfer.contains(old))
        }
    }

    @Test fun everythingYouTapIsAFingersSizeOnTouchScreens() {
        // The root is 4.07 vw on an upright phone: 16 px at 393 px wide, so 2.8 rem is 44.8 px there; elsewhere at least 12 px.
        assertTrue(css.contains("@media (pointer:coarse){\n  :root{--tap:3.6rem}"))
        assertTrue(css.contains("@media (orientation:portrait) and (pointer:coarse){:root{--tap:2.8rem}}"))
        assertTrue(2.8f * 0.0407f * 393f >= 44f)
        // The size comes after the compact fields' and buttons' own, or it would lose to them.
        assertTrue(css.indexOf("min-height:var(--tap)") > css.indexOf("button.silver,button.neutral,a.neutral{min-height:2.55rem}"))
    }

    @Test fun theTitlesLettersHaveRoom() {
        for ((name, text) in listOf("hub.css" to css, "watch.css" to watch)) {
            val tight = Regex("(?<![\\w-])(h1|h2)[^{}]*\\{[^}]*letter-spacing:-(\\.\\d+)em").findAll(text)
                .filter { it.groupValues[2].toFloat() > .03f }.map { it.value }.toList()
            assertTrue("$name: $tight", tight.isEmpty())
        }
    }

    @Test fun theMarkComesFirstThenTheTitleThenTheWords() {
        val intro = index.substringAfter("<div class=\"intro\">").substringBefore("<div class=\"glass pairing\">")
        assertTrue(intro.indexOf("class=\"art\"") < intro.indexOf("<h1>Your local hub</h1>"))
        assertTrue(intro.indexOf("<h1>") < intro.indexOf("<p>Pair this browser"))
        // A computer: one under the other on a middle line. A phone: as before, the mark at the right.
        assertTrue(Regex("\\.intro\\{[^}]*flex-direction:column;justify-content:center;align-items:center;text-align:center\\}").containsMatchIn(css))
        assertTrue(css.contains("  .intro{align-items:stretch;text-align:start;"))
        assertTrue(Regex("  \\.art\\{position:absolute;right:0;[^}]*margin:0\\}").containsMatchIn(css))
        for (old in listOf("orbit", "light-line")) assertFalse(old, index.contains(old) || css.contains(old) || themed.contains(old))
    }

    @Test fun theBroadcastDotIsOneColour() {
        assertTrue(css.contains(".broadcast-glyph.on i{background:#ff4d6d;border-color:#ff4d6d}"))
        assertTrue(themed.contains(".broadcast-glyph.on i{background:var(--accent);border-color:var(--accent)}"))
    }

    @Test fun theRecipientListKeepsItsArrow() {
        // After the rule that draws the arrow, a whole `background` on a select would take it away.
        val arrow = "select{appearance:none;background-image:"
        assertTrue(css.contains(arrow))
        for ((name, text) in listOf("hub.css" to css.substringAfter(arrow), "themed.css" to themed)) {
            val rules = Regex("([^{}]*)\\{([^}]*)\\}").findAll(text).filter { Regex("(^|,)\\s*select(,|$)").containsMatchIn(it.groupValues[1].trim()) }.toList()
            assertTrue(name, rules.isNotEmpty())
            for (rule in rules) assertFalse("$name: ${rule.value.trim()}", Regex("(^|;)\\s*background:").containsMatchIn(rule.groupValues[2]))
        }
    }
}
