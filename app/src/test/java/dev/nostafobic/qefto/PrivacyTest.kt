package dev.nostafobic.qefto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The privacy policy shipped in the app is exactly the repository's PRIVACY.md, at the version the app asks about. */
class PrivacyTest {
    private val repo = File("../PRIVACY.md").takeIf { it.isFile } ?: File("PRIVACY.md")
    private val shipped = File("src/main/assets/privacy.md").takeIf { it.isFile } ?: File("app/src/main/assets/privacy.md")

    @Test fun shippedPolicyMatchesTheRepository() {
        assertEquals("copy PRIVACY.md to app/src/main/assets/privacy.md", repo.readText(), shipped.readText())
    }

    /** 2.1.1: the Bangla policy says what the English one does, point by point: a change to one needs the other. */
    @Test fun theBanglaPolicyIsTheSameOne() {
        val bangla = File(repo.path.replace("PRIVACY.md", "PRIVACY.bn.md")).readText()
        assertEquals("copy PRIVACY.bn.md to app/src/main/assets/privacy.bn.md", bangla, File(shipped.path.replace("privacy.md", "privacy.bn.md")).readText())
        assertTrue(bangla.contains("সংস্করণ ${PrivacyPolicy.VERSION}"))
        assertTrue("it says the English text counts", bangla.contains("[ইংরেজি লেখাটিই](PRIVACY.md) গণ্য হবে"))
        fun points(text: String) = text.split("\n## ").drop(1).map { part -> part.lines().filter { it.startsWith("- ") } }
        fun latin(text: String) = text.map { if (it in '০'..'৯') '0' + (it - '০') else it }.joinToString("")
        val english = points(repo.readText()); val own = points(bangla)
        assertEquals(english.map { it.size }, own.map { it.size })
        val numbers = Regex("\\d+(?:\\.\\d+)*"); val names = Regex("\\b[A-Z]+(?:_[A-Z]+)+\\b|https?://\\w*|\\.apks?|qefto\\.local")
        english.flatten().zip(own.flatten()).forEach { (en, bn) ->
            assertEquals(en, numbers.findAll(en).map { it.value }.sorted().toList(), numbers.findAll(latin(bn)).map { it.value }.sorted().toList())
            assertEquals(en, names.findAll(en).map { it.value }.toSet(), names.findAll(bn).map { it.value }.toSet())
        }
    }

    @Test fun versionAndSummaryAreInStep() {
        val text = shipped.readText()
        assertTrue("bump PrivacyPolicy.VERSION with the policy", text.contains("Version ${PrivacyPolicy.VERSION}"))
        val summary = PrivacyPolicy.summary(text)
        assertTrue(summary.size >= 4)
        assertTrue(summary.none { "**" in it })
        assertEquals("a link here", PrivacyPolicy.clean("a [link](https://x.y) here"))
    }
}

/** 2.1.1 part 7: the policy as the app shows it in Bangla, before the first start and from You; nobody agrees twice. */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@org.robolectric.annotation.Config(sdk = [36], qualifiers = "w411dp-h891dp-xhdpi")
class BanglaPolicyTest : BanglaPages() {
    private fun reads(name: String) {
        PrivacyPolicy.accept(compose.activity)
        page { PrivacyAgreement({}, {}) }
        assertTrue(shows("শুরুর আগে")); assertTrue(shows("Qefto-র কোনো সার্ভার নেই"))
        tap(androidx.compose.ui.test.hasText("পুরো গোপনীয়তা নীতি পড়ুন")); settle(1_500)
        for (line in listOf("Qefto কোথায়, কখন যুক্ত হয়", "কোন অনুমতি কেন লাগে", "এই নীতিতে গুরুত্বপূর্ণ কিছু বদলালে")) assertTrue(line, shows(line))
        assertTrue("the links to the other language stay on GitHub", !shows("English ·"))
        shoot("policy-$name", "yt-dlp", "NewPipe Extractor")
        assertTrue("a translation asks nobody again", PrivacyPolicy.accepted(compose.activity))
    }
    @Test fun `the policy`() = reads("day")
    @Test @org.robolectric.annotation.Config(sdk = [36], qualifiers = "w320dp-h700dp-xhdpi", fontScale = 1.3f) fun `the policy, narrow`() = reads("narrow")
}
