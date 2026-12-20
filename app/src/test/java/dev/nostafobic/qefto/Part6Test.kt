package dev.nostafobic.qefto

import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudMessages
import dev.nostafobic.qefto.cloud.Keychain
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.net.Socket
import javax.net.ssl.SSLSocket

/**
 * 2.0.1 part 6 (item 14, owner: "Rename every single thing, it's as simple as that, PRISM→Qefto"; N-323): the app is
 * QEFTO, package `dev.nostafobic.qefto`. What stays on purpose: the cloud's data labels (every cloud already made uses
 * them), the clouds PRISM made ("PRISM Cloud" and its marker are still found), and a PRISM phone's hello and header,
 * so it hears to install QEFTO.
 */
class Part6Test {
    @get:Rule val temp = TemporaryFolder()
    private var time = 5_000_000L
    private val access = HubAccess { time }

    private fun file(path: String) = File(path).takeIf { it.exists() } ?: File("app/$path")

    @Test fun theAppIsQefto() {
        assertTrue(BuildConfig.APPLICATION_ID, BuildConfig.APPLICATION_ID.startsWith("dev.nostafobic.qefto"))
        val build = file("build.gradle.kts").readText()
        assertTrue(build.contains("namespace = \"dev.nostafobic.qefto\""))
        assertTrue(build.contains("applicationId = \"dev.nostafobic.qefto\""))
        assertTrue(file("src/main/res/values/strings.xml").readText().contains("<string name=\"app_name\">Qefto</string>"))
        assertEquals("https://github.com/nostafobic-dev/qefto", About.REPO)
        assertTrue(file("src/main/java/dev/nostafobic/qefto").isDirectory)
        assertFalse(file("src/main/java/dev/nostafobic/prism").exists())
    }

    /**
     * Nothing a person or another device reads says PRISM, except where it has to: the kept labels, the old cloud's
     * name and marker, the old hello and header, and sentences that explain the rename (they name Qefto too).
     */
    @Test fun nothingShownStillSaysPrism() {
        val kept = setOf(
            "prism-cloud-master-v1", "prism-safe-master-v1", "prism-cloud-recovery-v1", "prism-cloud-op-v1", "prism-safe-op-v1",
            "prism:op1:", "prism:sop1:", "prism:key1:", "prism:skey1:", "prism-cloud-checkpoint-v1", "prism-safe-checkpoint-v1",
            "prism-safe-index-v1", "PRISM Cloud", "[prism-cloud:v1]", "~PRISM/1\\n", "x-prism",
            "Private storage for the PRISM app. Encrypted files and PRISM's folder list live here. Please don't post or delete messages here. \$LEGACY_MARKER",
        )
        val literal = Regex("\"((?:[^\"\\\\\\n]|\\\\.)*)\"")
        val found = mutableListOf<String>()
        file("src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { source ->
            source.readLines().forEachIndexed { i, line ->
                if (line.trimStart().let { it.startsWith("*") || it.startsWith("//") || it.startsWith("/*") }) return@forEachIndexed
                literal.findAll(line).map { it.groupValues[1] }
                    .filter { it.contains("prism", ignoreCase = true) && it !in kept && !it.contains("QEFTO", ignoreCase = true) }
                    .forEach { found += "${source.name}:${i + 1}: $it" }
            }
        }
        listOf("src/main/res", "src/main/assets").forEach { root ->
            file(root).walkTopDown().filter { it.isFile && it.extension in setOf("xml", "html", "js", "css", "md", "json", "txt") }.forEach { f ->
                f.readLines().forEachIndexed { i, line ->
                    if (line.contains("prism", ignoreCase = true) && !line.contains("QEFTO", ignoreCase = true)) found += "${f.name}:${i + 1}: ${line.trim().take(120)}"
                }
            }
        }
        assertTrue(file("src/main/AndroidManifest.xml").readText().contains("prism", ignoreCase = true).not())
        assertEquals("still says PRISM", emptyList<String>(), found)
    }

    /** Renamed, no passphrase, recovery key, file or folder list of a cloud made before 2.0.1 would open. */
    @Test fun theCloudsLabelsKeepTheirNames() {
        assertEquals("prism-cloud-master-v1", Keychain.PURPOSE)
        assertEquals("prism-safe-master-v1", Keychain.SAFE_PURPOSE)
        assertEquals("prism:op1:", CloudMessages.LEGACY_OP)
        assertEquals("prism:sop1:", CloudMessages.LEGACY_SAFE_OP)
        assertEquals("prism:key1:", CloudMessages.LEGACY_KEYCHAIN)
        assertEquals("prism:skey1:", CloudMessages.LEGACY_SAFE_KEYCHAIN)
        assertEquals("prism-safe-index-v1", Cloud.SAFE_INDEX_PURPOSE)
        val crypto = file("src/main/java/dev/nostafobic/qefto/cloud/CloudCrypto.kt").readText()
        assertTrue(crypto.contains("byteArrayOf('P'.code.toByte(), 'R'.code.toByte(), 'S'.code.toByte(), 'M'.code.toByte())"))
        assertTrue(crypto.contains("\"prism-cloud-recovery-v1\""))
        val engine = file("src/main/java/dev/nostafobic/qefto/cloud/CloudEngine.kt").readText()
        assertTrue(engine.contains("\"prism-safe-checkpoint-v1\" else \"prism-cloud-checkpoint-v1\""))
        val index = file("src/main/java/dev/nostafobic/qefto/cloud/CloudIndex.kt").readText()
        assertTrue(index.contains("\"prism-cloud-op-v1\"") && index.contains("\"prism-safe-op-v1\""))
    }

    @Test fun theCloudPrismMadeIsStillFound() {
        assertEquals(listOf("Qefto Cloud", "QEFTO Cloud", "PRISM Cloud"), Cloud.CHANNEL_TITLES)
        assertEquals("Qefto Cloud (old)", Cloud.OLD_CHANNEL_TITLE)
        assertTrue(Cloud.marked("Private storage for the QEFTO app. … [qefto-cloud:v1]"))
        assertTrue(Cloud.marked("Private storage for the PRISM app. Encrypted files and PRISM's folder list live here. [prism-cloud:v1]"))
        // A cloud put aside by Start over loses its marker and is never opened again, whichever app put it aside.
        assertFalse(Cloud.marked("An old PRISM Cloud, replaced on 2026-12-01. PRISM no longer opens it."))
        assertFalse(Cloud.marked(null))
        assertFalse(Cloud.marked("[qefto-cloud:v2]"))
    }

    /** Owner, after rc2: "rename the old PRISM Cloud channel to QEFTO Cloud too". Only PRISM's own words change. */
    @Test fun theCloudPrismMadeIsRenamed() {
        assertEquals("Qefto Cloud" to Cloud.DESCRIPTION, Cloud.renaming("PRISM Cloud", Cloud.LEGACY_DESCRIPTION))
        assertEquals("Private storage for the PRISM app. Encrypted files and PRISM's folder list live here. " +
            "Please don't post or delete messages here. [prism-cloud:v1]", Cloud.LEGACY_DESCRIPTION)
        // The new words keep PRISM's marker: a phone still on PRISM finds the renamed channel, and so does QEFTO.
        assertTrue(Cloud.RENAMED_DESCRIPTION.startsWith("Private storage for the QEFTO app."))
        assertTrue(Cloud.RENAMED_DESCRIPTION.endsWith("[prism-cloud:v1]"))
        assertTrue(Cloud.marked(Cloud.RENAMED_DESCRIPTION))
        // Renamed already, or named by the user: left as it is.
        assertEquals(null to Cloud.DESCRIPTION, Cloud.renaming("Qefto Cloud", Cloud.RENAMED_DESCRIPTION))
        assertEquals(null to "My own words [qefto-cloud:v1]", Cloud.renaming("My backups", "My own words [prism-cloud:v1]"))
        assertEquals(null to Cloud.DESCRIPTION, Cloud.renaming("My backups", Cloud.LEGACY_DESCRIPTION))
        assertEquals("Qefto Cloud" to "My own words [qefto-cloud:v1]", Cloud.renaming("PRISM Cloud", "My own words [prism-cloud:v1]"))
        // A cloud put aside by Start over is never opened, so never renamed; its title wouldn't match anyway.
        assertEquals(null to null, Cloud.renaming("PRISM Cloud (old)", "An old PRISM Cloud, replaced on 2026-12-01. PRISM no longer opens it."))
        // QEFTO's own new channels need nothing.
        assertEquals(null to null, Cloud.renaming(Cloud.CHANNEL_TITLE, null))
    }

    @Test fun theHubTakesBothHellos() {
        fun rest(text: String) = HubHello.readRest(ByteArrayInputStream(text.drop(1).toByteArray()))
        assertTrue(rest("~QEFTO/1\n"))
        assertTrue(rest("~PRISM/1\n"))
        assertFalse(rest("~OTHER/1\n"))
        assertFalse(rest("~PRISM/2\n"))
        assertEquals("~QEFTO/1\n", String(HubHello.BYTES))
    }

    /** A phone still on PRISM (its hello, its X-PRISM header, "app") reaches the pairing step and hears what to do. */
    @Test fun aPrismPhoneIsToldToInstallQefto() {
        TestHub(transferRoutes(access, HubLibrary(temp.newFolder(), access) { time }) { time }).use { server ->
            val port = server.http.listeningPort
            val body = JSONObject().put("name", "Old phone").put("code", access.issue("pair").code).put("app", true).toString().toByteArray()
            val raw = Socket("127.0.0.1", port).apply { soTimeout = 4000 }
            raw.getOutputStream().apply { write(HubHello.LEGACY); flush() }
            (server.client.socketFactory.createSocket(raw, "127.0.0.1", port, true) as SSLSocket).use { tls ->
                tls.startHandshake()
                tls.outputStream.write(("POST /api/pair HTTP/1.1\r\nHost: 127.0.0.1:$port\r\nOrigin: https://127.0.0.1:$port\r\n" +
                    "X-PRISM: 1\r\nContent-Type: application/json\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n").toByteArray() + body)
                tls.outputStream.flush()
                val answer = tls.inputStream.bufferedReader().readText()
                assertTrue(answer.lineSequence().first(), answer.startsWith("HTTP/1.1 409"))
                assertTrue(answer, answer.contains("Install Qefto on this phone"))
            }
            assertTrue(access.oldPhoneAt > 0)
        }
    }

    /** The lettering was cut for P, R, I, S, M only; Q, E, F, T and O now follow it, in the app and on the hub's pages. */
    @Test fun theWordmarkHasItsLetters() {
        val inlay = file("src/main/res/font/qefto_inlay.ttf").readBytes()
        assertTrue("QEFTO".all { glyph(inlay, it) != 0 })
        assertTrue("PRISM".all { glyph(inlay, it) != 0 })
        assertTrue(inlay.contains("QEFTO Inlay") && !inlay.contains("PRISM"))
        val vector = file("src/main/res/font/qefto_vector.ttf").readBytes()
        assertTrue("QEFTO".all { glyph(vector, it) != 0 })
        assertTrue(vector.contains("QEFTO Vector") && !vector.contains("PRISM"))
        assertTrue(file("src/main/assets/hub/hub.css").readText().contains("font-family:\"QEFTO Inlay\""))
        // The hub's copy of the lettering is the same face as WOFF 1 (the TrueType tables, zipped one by one).
        assertEquals("wOFF", file("src/main/assets/hub/wordmark.woff").readBytes().copyOf(4).decodeToString())
    }

    /** A name in the font's name table, as Windows (UTF-16) or Mac (ASCII) names are stored. */
    private fun ByteArray.contains(text: String): Boolean =
        listOf(text.toByteArray(Charsets.UTF_16BE), text.toByteArray(Charsets.US_ASCII)).any { needle ->
            (0..size - needle.size).any { at -> needle.indices.all { this[at + it] == needle[it] } }
        }

    /** The glyph a TrueType font's Unicode cmap (format 4) gives [c]; 0 when it has none. */
    private fun glyph(font: ByteArray, c: Char): Int {
        fun u16(at: Int) = ((font[at].toInt() and 0xff) shl 8) or (font[at + 1].toInt() and 0xff)
        fun u32(at: Int) = (u16(at).toLong() shl 16) or u16(at + 2).toLong()
        val tables = (0 until u16(4)).map { 12 + it * 16 }
        val cmap = tables.first { String(font, it, 4, Charsets.US_ASCII) == "cmap" }.let { u32(it + 8).toInt() }
        val sub = (0 until u16(cmap + 2)).map { cmap + 4 + it * 8 }
            .first { u16(it) == 3 && u16(it + 2) == 1 }.let { cmap + u32(it + 4).toInt() }
        check(u16(sub) == 4)
        val segments = u16(sub + 6) / 2
        val ends = sub + 14; val starts = ends + segments * 2 + 2; val deltas = starts + segments * 2; val ranges = deltas + segments * 2
        for (i in 0 until segments) {
            if (u16(ends + i * 2) < c.code) continue
            if (u16(starts + i * 2) > c.code) return 0
            val range = u16(ranges + i * 2)
            val raw = if (range == 0) c.code else u16(ranges + i * 2 + range + (c.code - u16(starts + i * 2)) * 2)
            return if (raw == 0) 0 else (raw + u16(deltas + i * 2)) and 0xffff
        }
        return 0
    }
}
