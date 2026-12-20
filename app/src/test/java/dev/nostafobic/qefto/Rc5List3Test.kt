package dev.nostafobic.qefto

import dev.nostafobic.qefto.cloud.Cloud
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/**
 * 2.1.0 rc5 list, part 3, item 10 (owner, N-342 Q1 A): the name is the word "Qefto", "like the app name". The lettering
 * keeps the capitals as the logo (the opening, the small mark above the side's name, the hub page's heading): the Inlay
 * face has only those five letters. Unchanged on purpose: the hub's hello and `X-QEFTO` header, log tags, the theme
 * fonts' CSS names, and the download folder (MediaStore matches `Download/QEFTO/` by case, so renaming it would hide
 * every download already there; N-346).
 */
class Rc5List3Test {
    private fun file(path: String) = File(path).takeIf { it.exists() } ?: File("app/$path")

    @Test fun theNameIsAWordAndTheLogoKeepsItsCapitals() {
        assertTrue(file("src/main/res/values/strings.xml").readText().contains("<string name=\"app_name\">Qefto</string>"))
        assertEquals("QEFTO", QEFTO_LOGO)
        val intro = file("src/main/java/dev/nostafobic/qefto/QeftoIntro.kt").readText()
        assertFalse("the lettering never draws app_name (its face has only the five capitals)", intro.contains("stringResource(R.string.app_name)"))
        assertTrue(intro.contains("text = QEFTO_LOGO") && intro.contains("val name = QEFTO_LOGO"))
        val manifest = file("src/main/AndroidManifest.xml").readText()
        assertFalse(Regex("android:label=\"[^\"@]*QEFTO").containsMatchIn(manifest))
        assertTrue(manifest.contains("android:label=\"Upload to Qefto Cloud\""))
    }

    /** Every string a person reads says "Qefto"; the capitals stay only where something other than a person reads them. */
    @Test fun nothingShownSaysQeftoInCapitals() {
        val kept = listOf("X-QEFTO", "~QEFTO/", "QEFTO/\$tag", "QEFTO-Frames", "QEFTO \$name Display", "QEFTO \$name Text",
            "Downloads / QEFTO", "Movies/QEFTO")
        val folderFiles = setOf("Storage.kt", "LibraryScreen.kt")
        val literal = Regex("\"((?:[^\"\\\\\\n]|\\\\.)*)\"")
        val found = mutableListOf<String>()
        file("src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { source ->
            source.readLines().forEachIndexed { i, line ->
                if (line.trimStart().let { it.startsWith("*") || it.startsWith("//") || it.startsWith("/*") }) return@forEachIndexed
                if (source.name == "Cloud.kt" && line.contains("CAPS_")) return@forEachIndexed // the old words, to find and rename
                if (source.name == "QeftoIntro.kt" && line.contains("QEFTO_LOGO = ")) return@forEachIndexed
                literal.findAll(line.substringBefore(" // ")).map { it.groupValues[1] }
                    .filter { Regex("QEFTO(?![_A-Za-z0-9])").containsMatchIn(it) && kept.none(it::contains) }
                    .filter { !(it == "QEFTO" && source.name in folderFiles) } // the folder in Download
                    .forEach { found += "${source.name}:${i + 1}: $it" }
            }
        }
        assertEquals(emptyList<String>(), found)
    }

    @Test fun theHubPagesSayQefto() {
        val hub = file("src/main/assets/hub")
        val index = File(hub, "index.html").readText()
        val watch = File(hub, "watch.html").readText()
        assertTrue(index.contains("<title>Qefto · Local Hub</title>") && index.contains(">Connect to Qefto</button>"))
        assertTrue(watch.contains("<title>Qefto · Broadcast</title>") && watch.contains("aria-label=\"Qefto\""))
        // The headings in the Inlay lettering keep the logo's capitals.
        assertTrue(index.contains("<strong>QEFTO</strong>") && watch.contains("<span class=\"wordmark\">QEFTO</span>"))
        val shown = mutableListOf<String>()
        hub.listFiles()!!.filter { it.extension in setOf("html", "js") }.forEach { f ->
            f.readLines().forEachIndexed { i, line ->
                val text = line.trim()
                if (text.startsWith("//") || text.startsWith("<!--") || text.startsWith("/*") || text.startsWith("*")) return@forEachIndexed
                val rest = text.replace("X-QEFTO", "").replace("<strong>QEFTO</strong>", "").replace("<span class=\"wordmark\">QEFTO</span>", "")
                if (rest.contains("QEFTO")) shown += "${f.name}:${i + 1}: ${text.take(120)}"
            }
        }
        assertEquals(emptyList<String>(), shown)
    }

    @Test fun thePrivacyPolicySaysQeftoWithoutANewVersion() {
        val policy = file("src/main/assets/privacy.md").readText()
        assertTrue(policy.startsWith("# Qefto privacy policy"))
        assertEquals("nothing about data changed, so nobody is asked to agree again", "2026-12-18.3", PrivacyPolicy.VERSION)
        val rest = policy.replace("\"QEFTO\" hello", "").replace("Downloads / QEFTO", "").replace("\"QEFTO Cloud\" channel the app made", "")
        assertFalse(rest.contains("QEFTO"))
        assertTrue(policy.contains("renames it \"Qefto Cloud\""))
        assertEquals("PRIVACY.md is the same text", policy, (File("../PRIVACY.md").takeIf { it.exists() } ?: File("PRIVACY.md")).readText())
    }

    /** The channel QEFTO made up to rc5, or renamed from PRISM's, gets "Qefto" once; the user's own words stay. */
    @Test fun theCloudInCapitalsIsRenamedOnce() {
        assertEquals("Qefto Cloud", Cloud.CHANNEL_TITLE)
        assertEquals("Qefto Cloud" to Cloud.DESCRIPTION, Cloud.renaming("QEFTO Cloud", Cloud.CAPS_DESCRIPTION))
        assertEquals("Qefto Cloud" to Cloud.RENAMED_DESCRIPTION, Cloud.renaming("QEFTO Cloud", Cloud.CAPS_RENAMED_DESCRIPTION))
        assertEquals("Qefto Cloud" to null, Cloud.renaming("QEFTO Cloud", "My own words [qefto-cloud:v1]"))
        assertEquals(null to Cloud.DESCRIPTION, Cloud.renaming("My backups", Cloud.CAPS_DESCRIPTION))
        assertEquals(null to null, Cloud.renaming("Qefto Cloud", Cloud.DESCRIPTION))
        assertEquals(null to null, Cloud.renaming("QEFTO Cloud (old)", "An old QEFTO Cloud, replaced on 2026-12-19. QEFTO no longer opens it."))
        assertTrue(Cloud.DESCRIPTION.startsWith("Private storage for the Qefto app.") && Cloud.DESCRIPTION.endsWith(Cloud.MARKER))
        assertTrue(Cloud.marked(Cloud.CAPS_DESCRIPTION) && Cloud.marked(Cloud.CAPS_RENAMED_DESCRIPTION))
        assertTrue("found by its old title too", "QEFTO Cloud" in Cloud.CHANNEL_TITLES)
        // Phones that renamed PRISM's channel in 2.0.1 kept "done" under the old key: a new key, so they rename once more.
        assertNotEquals("channelNamed", Cloud.CHANNEL_NAMED)
        val channel = file("src/main/java/dev/nostafobic/qefto/cloud/CloudChannel.kt").readText()
        assertTrue("a new channel gets today's words", channel.contains("description = Cloud.DESCRIPTION"))
    }

    @Test fun theHubCertificateSaysQefto() {
        assertEquals("Qefto-Local-Hub.cer", HubTrust.FILE)
        val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
        val root = keys.generateKeyPair()
        val ca = HubTls.certificate(root, root, null, emptySet())
        assertEquals("CN=Qefto Local Hub Root", ca.subjectX500Principal.name)
        val leaf = HubTls.certificate(keys.generateKeyPair(), root, ca, setOf("192.168.1.2"))
        assertEquals("CN=Qefto Local Hub", leaf.subjectX500Principal.name)
        assertEquals("the leaf names its root as the root names itself", ca.subjectX500Principal, leaf.issuerX500Principal)
    }
}
