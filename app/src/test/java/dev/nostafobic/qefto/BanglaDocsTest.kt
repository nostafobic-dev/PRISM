package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.QeftoLang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 2.1.1 part 7: the documents in Bangla (README.bn.md, INSTALL.bn.md, GUIDE.bn.md, PRIVACY.bn.md). They name the app's menus
 * as the app does, their links lead somewhere, and each page and its English twin point to one another.
 */
class BanglaDocsTest {
    private val root = File("../README.md").takeIf { it.isFile }?.parentFile ?: File(".")
    private val pages = listOf("README", "INSTALL", "GUIDE", "PRIVACY")
    private fun text(name: String) = File(root, name).readText()

    @Test fun eachPageLinksToItsTwin() {
        for (page in pages) {
            assertTrue(page, text("$page.md").contains("**English** · [বাংলা]($page.bn.md)"))
            assertTrue(page, text("$page.bn.md").contains("[English]($page.md) · **বাংলা**"))
        }
    }

    /** As GitHub makes a heading's anchor: letters with their signs, digits, hyphens; spaces become hyphens. */
    private fun anchors(file: String) = Regex("<a id=\"([^\"]+)\"").findAll(text(file)).map { it.groupValues[1] }.toSet() +
        Regex("(?m)^#+ (.+)$").findAll(text(file)).map { it.groupValues[1].trim().lowercase().replace(Regex("[^\\p{L}\\p{M}\\p{N}_\\- ]"), "").replace(' ', '-') }

    @Test fun everyLinkLeadsSomewhere() {
        val lost = pages.flatMap { page ->
            val here = "$page.bn.md"
            Regex("]\\(([^)]+)\\)|(?:href|src)=\"([^\"]+)\"").findAll(text(here)).map { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } }
                .filter { !it.startsWith("http") }.filter { link ->
                    val file = link.substringBefore('#').ifEmpty { here }; val at = link.substringAfter('#', "")
                    !File(root, file).exists() || at.isNotEmpty() && at !in anchors(file)
                }.map { "$here: $it" }
        }
        assertEquals(emptyList<String>(), lost)
    }

    /** A path like "প্রোফাইল → সেটিংস → ক্লাউড" is one a reader follows in the app, so each step is a text of the app. */
    @Test fun thePathsAreTheAppsOwnWords() {
        val app = QeftoLang.read(File(root, "app/src/main/res/raw/lang_bn.tsv").readText()).values.map { it.trimEnd('…') }.toSet()
        // Android's and Telegram's own, and two sides of the app at once.
        val others = setOf("⋯", "More details", "Install anyway", "App info", "Uninstall", "Settings", "About phone", "Devices", "Link Desktop Device", "ফাইল বা ক্লাউড")
        val wrong = pages.flatMap { page ->
            text("$page.bn.md").lines().flatMap { line -> line.split("**").filterIndexed { i, _ -> i % 2 == 1 } }.filter { '→' in it }.flatMap { it.split("→") }
                .map { it.substringAfter('(').trim().trimEnd('…', '।', ':', ')') }.filter { it.isNotEmpty() && it !in app && it !in others }.map { "$page: $it" }
        }.distinct()
        assertEquals(emptyList<String>(), wrong)
    }
}
