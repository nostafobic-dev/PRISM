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

    @Test fun versionAndSummaryAreInStep() {
        val text = shipped.readText()
        assertTrue("bump PrivacyPolicy.VERSION with the policy", text.contains("Version ${PrivacyPolicy.VERSION}"))
        val summary = PrivacyPolicy.summary(text)
        assertTrue(summary.size >= 4)
        assertTrue(summary.none { "**" in it })
        assertEquals("a link here", PrivacyPolicy.clean("a [link](https://x.y) here"))
    }
}
