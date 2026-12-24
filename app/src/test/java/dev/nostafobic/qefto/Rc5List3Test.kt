package dev.nostafobic.qefto

import dev.nostafobic.qefto.cloud.ChannelMessage
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudBackend
import dev.nostafobic.qefto.cloud.CloudEngine
import dev.nostafobic.qefto.cloud.CloudMessages
import dev.nostafobic.qefto.cloud.relabelChannel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/**
 * 2.1.0 rc5 list, part 3, item 10 (owner, N-342 Q1 A): the name is the word "Qefto", "like the app name". The lettering
 * keeps the capitals as the logo (the opening, the small mark above the side's name, the hub page's heading): the Inlay
 * face has only those five letters. Unchanged on purpose: the hub's hello and `X-QEFTO` header, log tags, the theme
 * fonts' CSS names. The download folder followed in rc7 (the owner, N-348): Download/Qefto, the old one renamed once.
 */
class Rc5List3Test {
    @get:Rule val temp = TemporaryFolder()
    private fun file(path: String) = File(path).takeIf { it.exists() } ?: File("app/$path")

    @Test fun theNameIsAWordAndTheLogoKeepsItsCapitals() {
        assertTrue(file("src/main/res/values/strings.xml").readText().contains("<string name=\"app_name\">Qefto</string>"))
        assertEquals("QEFTO", QEFTO_LOGO)
        val intro = file("src/main/java/dev/nostafobic/qefto/QeftoIntro.kt").readText()
        assertFalse("the lettering never draws app_name (its face has only the five capitals)", intro.contains("stringResource(R.string.app_name)"))
        assertTrue(intro.contains("text = QEFTO_LOGO") && intro.contains("val name = QEFTO_LOGO"))
        val manifest = file("src/main/AndroidManifest.xml").readText()
        assertFalse(Regex("android:label=\"[^\"@]*QEFTO").containsMatchIn(manifest))
        assertTrue(manifest.contains("android:label=\"@string/label_cloud_upload\""))
        assertTrue(file("src/main/res/values/strings.xml").readText().contains(">Upload to Qefto Cloud<"))
    }

    /** Every string a person reads says "Qefto"; the capitals stay only where something other than a person reads them. */
    @Test fun nothingShownSaysQeftoInCapitals() {
        val kept = listOf("X-QEFTO", "~QEFTO/", "QEFTO/\$tag", "QEFTO-Frames", "QEFTO \$name Display", "QEFTO \$name Text",
            "Download/QEFTO", // the old folder, named in the beta log when it's renamed
        )
        val literal = Regex("\"((?:[^\"\\\\\\n]|\\\\.)*)\"")
        val found = mutableListOf<String>()
        file("src/main/java").walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { source ->
            source.readLines().forEachIndexed { i, line ->
                if (line.trimStart().let { it.startsWith("*") || it.startsWith("//") || it.startsWith("/*") }) return@forEachIndexed
                if (source.name == "Cloud.kt" && (line.contains("CAPS_") || line.contains("RENAMED_DESCRIPTION = "))) return@forEachIndexed // the old words, to find and rename
                if (source.name == "QeftoIntro.kt" && line.contains("QEFTO_LOGO = ")) return@forEachIndexed
                literal.findAll(line.substringBefore(" // ")).map { it.groupValues[1] }
                    .filter { Regex("QEFTO(?![_A-Za-z0-9])").containsMatchIn(it) && kept.none(it::contains) }
                    .filter { !(source.name == "Storage.kt" && line.contains("OLD_FOLDER = ")) } // the old folder, to rename
                    .filter { !(source.name == "Models.kt" && it == "Downloads / QEFTO") } // a choice saved up to rc6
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
        val rest = policy.replace("\"QEFTO\" hello", "").replace("\"QEFTO Cloud\" channel the app made", "")
        assertFalse(rest.contains("QEFTO"))
        assertTrue(policy.contains("renames it \"Qefto Cloud\""))
        assertEquals("PRIVACY.md is the same text", policy, (File("../PRIVACY.md").takeIf { it.exists() } ?: File("PRIVACY.md")).readText())
    }

    /** The channel QEFTO made up to rc5, or renamed from PRISM's, gets "Qefto" once; the user's own words stay. */
    @Test fun theCloudInCapitalsIsRenamedOnce() {
        assertEquals("Qefto Cloud", Cloud.CHANNEL_TITLE)
        assertEquals("Qefto Cloud" to Cloud.DESCRIPTION, Cloud.renaming("QEFTO Cloud", Cloud.CAPS_DESCRIPTION))
        assertEquals("Qefto Cloud" to Cloud.DESCRIPTION, Cloud.renaming("QEFTO Cloud", Cloud.RENAMED_DESCRIPTION))
        assertEquals("Qefto Cloud" to null, Cloud.renaming("QEFTO Cloud", "My own words [qefto-cloud:v1]"))
        assertEquals(null to Cloud.DESCRIPTION, Cloud.renaming("My backups", Cloud.CAPS_DESCRIPTION))
        assertEquals(null to null, Cloud.renaming("Qefto Cloud", Cloud.DESCRIPTION))
        assertEquals(null to null, Cloud.renaming("QEFTO Cloud (old)", "An old QEFTO Cloud, replaced on 2026-12-19. QEFTO no longer opens it."))
        assertTrue(Cloud.DESCRIPTION.startsWith("Private storage for the Qefto app.") && Cloud.DESCRIPTION.endsWith(Cloud.MARKER))
        assertTrue(Cloud.marked(Cloud.CAPS_DESCRIPTION) && Cloud.marked(Cloud.RENAMED_DESCRIPTION))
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

    // Item 9 (owner, N-342 Q2 C): the cloud's labels. New entries and keychains carry Qefto's labels, PRISM's are read
    // forever, and the ones in the channel are relabelled in the background, the key message first.

    /** A channel in memory: texts, documents with captions, and what Telegram lets be edited. */
    private class Channel : CloudBackend {
        override val maxPart: Long = 1L shl 30
        val texts = sortedMapOf<Long, String>()
        val captions = sortedMapOf<Long, String>()
        val files = sortedSetOf<Long>()
        val locked = HashSet<Long>()
        val edits = mutableListOf<Long>()
        private var next = 100L
        override suspend fun sendText(text: String) = (++next).also { texts[it] = text }
        override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit) = (++next).also { files += it; caption?.let { c -> captions[it] = c } }
        override suspend fun captionLimit() = 1024
        override suspend fun fetch(id: Long, progress: (Long) -> Unit): File = error("not here")
        override suspend fun release(id: Long) {}
        override suspend fun delete(ids: List<Long>) { ids.forEach { texts.remove(it); captions.remove(it); files.remove(it) } }
        override suspend fun texts(after: Long) = (texts + captions).toSortedMap().filterKeys { it > after }.toList()
        override suspend fun pinned(): Pair<Long, String>? = null
        override suspend fun pin(id: Long) {}
        override suspend fun messages() = (texts.keys + files).sorted().map { ChannelMessage(it, texts[it] ?: captions[it], it in files, 0) }
        override suspend fun relabel(id: Long, text: String): Boolean {
            if (id in locked) return false
            edits += id
            if (id in texts) texts[id] = text else if (id in files) captions[id] = text else return false
            return true
        }
        /** Message [id] as PRISM or QEFTO up to rc5 wrote it. */
        fun old(id: Long) { val map = if (id in texts) texts else captions; map[id] = legacy(map[id]!!) }
    }

    @Test fun newEntriesCarryQeftosLabelsAndPrismsAreReadForever() {
        assertEquals(listOf("qefto:op1:", "qefto:sop1:", "qefto:key1:", "qefto:skey1:"),
            listOf(CloudMessages.OP, CloudMessages.SAFE_OP, CloudMessages.KEYCHAIN, CloudMessages.SAFE_KEYCHAIN))
        val master = ByteArray(32) { it.toByte() }
        val op = dev.nostafobic.qefto.cloud.CloudOp.Rename("abc", "Holiday", at = 5)
        val text = CloudMessages.op(master, op)
        assertTrue(text.startsWith("qefto:op1:"))
        assertEquals(op, CloudMessages.readOp(master, text))
        assertEquals("PRISM's label reads the same entry", op, CloudMessages.readOp(master, legacy(text)))
        assertEquals("the Safe's log doesn't read the main one's", null, CloudMessages.readOp(master, legacy(text), safe = true))
        val safeText = CloudMessages.op(master, op, safe = true)
        assertTrue(safeText.startsWith("qefto:sop1:") && CloudMessages.isOp(legacy(safeText), safe = true) && !CloudMessages.isOp(legacy(safeText)))
        assertEquals(op, CloudMessages.readOp(master, legacy(safeText), safe = true))

        val keychain = dev.nostafobic.qefto.cloud.Keychain(dev.nostafobic.qefto.cloud.CloudCrypto.Kdf(), ByteArray(60) { 1 }, ByteArray(60) { 2 })
        val key = CloudMessages.keychain(keychain)
        assertTrue(key.startsWith("qefto:key1:"))
        assertEquals(keychain.json(), CloudMessages.readKeychain(legacy(key))!!.json())
        assertTrue(CloudMessages.isKeychain(legacy(key)) && !CloudMessages.isKeychain(legacy(key), safe = true))
        assertTrue(CloudMessages.keychain(keychain, safe = true).startsWith("qefto:skey1:"))

        // Relabelling changes only the label: the sealed part stays to the letter.
        assertEquals(text, CloudMessages.relabelled(legacy(text)))
        assertEquals(key, CloudMessages.relabelled(legacy(key)))
        assertEquals(null, CloudMessages.relabelled(text))
        assertEquals(null, CloudMessages.relabelled("Hello prism:op1: there"))
        assertEquals("prism:op1:".length, "qefto:op1:".length)

        // New encrypted documents are named .qefto; nothing reads the name.
        assertEquals(".qefto", CloudEngine.ENCRYPTED_EXTENSION)
    }

    /** An old phone's log, labelled PRISM's way, still builds the tree; the Safe's delete still tells the two apart. */
    @Test fun anOldLogIsReadAndTheSafesMessagesAreStillFound() = runBlocking {
        val master = ByteArray(32) { (it * 3).toByte() }
        val channel = Channel()
        val writer = CloudEngine(channel, master, temp.newFolder("w"))
        writer.makeFolder("", "Holiday photos", encrypted = true)
        writer.makeFolder("", "Shared", encrypted = false)
        channel.texts.keys.toList().forEach(channel::old)
        assertTrue(channel.texts.values.all { it.startsWith("prism:op1:") })
        val reader = CloudEngine(channel, master, temp.newFolder("r"))
        assertTrue(reader.sync())
        assertEquals(setOf("Holiday photos", "Shared"), reader.index.children("").map { it.name }.toSet())

        val keychain = channel.sendText("prism:key1:e30=")
        val safeOld = channel.sendText("prism:sop1:anything")
        val safeNew = channel.sendText("qefto:sop1:anything")
        val safeKey = channel.sendText("prism:skey1:e30=")
        val stray = channel.sendFile(File("x"), null) {}
        val chosen = reader.safeMessages(channel.messages(), now = 60 * 60_000L)
        assertEquals(setOf(safeOld, safeNew, safeKey, stray), chosen.toSet())
        assertFalse("the cloud's own keychain is never the Safe's", keychain in chosen)
        assertTrue(channel.texts.keys.filter { channel.texts[it]!!.startsWith("prism:op1:") }.none { it in chosen })
    }

    /** The walk: the key message first, then oldest first, a gap between edits; what Telegram refuses stays; resumable. */
    @Test fun theChannelIsRelabelledKeyFirstSlowlyAndResumably() = runBlocking {
        val channel = Channel()
        val op1 = channel.sendText("prism:op1:AAAA")
        val file = channel.sendFile(File("x"), "prism:op1:BBBB") {}
        val other = channel.sendText("A message the user posted")
        val key = channel.sendText("prism:key1:CCCC")
        val already = channel.sendText("qefto:op1:DDDD")
        val stuck = channel.sendText("prism:sop1:EEEE").also { channel.locked += it }
        val pauses = mutableListOf<Long>()
        val (done, refused) = relabelChannel(channel, key, 3_000L) { pauses += it }
        assertEquals(listOf(key, op1, file), channel.edits)
        assertEquals(3 to 1, done to refused)
        assertEquals("a gap between edits, none before the first", listOf(3_000L, 3_000L, 3_000L), pauses)
        assertEquals("qefto:key1:CCCC", channel.texts[key])
        assertEquals("qefto:op1:AAAA", channel.texts[op1])
        assertEquals("the file stays; only its caption's label changes", "qefto:op1:BBBB", channel.captions[file])
        assertTrue(file in channel.files)
        assertEquals("A message the user posted", channel.texts[other])
        assertEquals("qefto:op1:DDDD", channel.texts[already])
        assertEquals("refused: kept as it was, and still read", "prism:sop1:EEEE", channel.texts[stuck])
        // Cut off and opened again: only what's left is tried.
        channel.locked.clear(); channel.edits.clear(); pauses.clear()
        assertEquals(1 to 0, relabelChannel(channel, key, 3_000L) { pauses += it })
        assertEquals(listOf(stuck), channel.edits)
        assertEquals(emptyList<Long>(), pauses)
    }

    @Test fun theMarkerIsSwitchedOnceAndTheWorkIsWired() {
        assertEquals("Qefto Cloud" to Cloud.DESCRIPTION, Cloud.renaming("PRISM Cloud", Cloud.LEGACY_DESCRIPTION))
        assertEquals(null to "Mine [qefto-cloud:v1]", Cloud.renaming("Mine", "Mine [prism-cloud:v1]"))
        assertEquals(null to null, Cloud.renaming("Mine", "Mine [prism-cloud:v1] [qefto-cloud:v1]"))
        assertTrue("both markers are still found", Cloud.marked("[prism-cloud:v1]") && Cloud.marked(Cloud.DESCRIPTION))
        val channel = file("src/main/java/dev/nostafobic/qefto/cloud/CloudChannel.kt").readText()
        assertTrue("relabelled after the name and photo, once the cloud is open",
            channel.contains("nameChannel(backend.chatId); giveChannelPhoto(backend.chatId); relabel(backend, backend.chatId)"))
        assertTrue("the new words are read back before they count", channel.contains("Channel renamed, but Telegram doesn't show it yet"))
        assertEquals(3_000L, Cloud.RELABEL_GAP_MS)
        val telegram = file("src/main/java/dev/nostafobic/qefto/cloud/Telegram.kt").readText()
        assertTrue(telegram.contains("TdApi.EditMessageCaption(chatId, id, null, words, false)") && telegram.contains("content.caption?.text == text"))
    }

    /** 2.1.0-rc7 (owner: "rename the download folder to Qefto too", N-348). */
    @Test fun theDownloadFolderIsQeftoAndTheOldOneIsRenamedOnce() {
        assertEquals("Qefto", GrabFiles.FOLDER)
        assertEquals("Qefto", GrabFiles.folderOf(Destination()))
        assertEquals("Grab", GrabFiles.folderOf(Destination(label = "Downloads / Grab")))
        assertEquals("Downloads / Qefto / Video", Destination().forMedia(false).display)
        assertEquals("a choice saved up to rc6 shows the new name", "Downloads / Qefto",
            Destination.read(org.json.JSONObject().put("kind", "downloads").put("label", "Downloads / QEFTO")).label)

        val downloads = temp.newFolder("Download")
        File(downloads, "QEFTO/Video").mkdirs(); File(downloads, "QEFTO/Video/song.mp4").writeText("x")
        assertTrue(GrabFiles.renameOldFolder(downloads))
        assertEquals(setOf("Qefto"), downloads.list()!!.toSet())
        assertEquals("x", File(downloads, "Qefto/Video/song.mp4").readText())
        assertFalse("once", GrabFiles.renameOldFolder(downloads))
        // Both there (storage that minds case): neither is touched.
        File(downloads, "QEFTO").mkdirs()
        assertFalse(GrabFiles.renameOldFolder(downloads))
        assertEquals(setOf("Qefto", "QEFTO"), downloads.list()!!.toSet())

        // MediaStore keeps a folder's case as it was: the lookups ignore it, and match nothing but the path itself.
        assertEquals("Download/Qefto/a\\_b\\%/", GrabFiles.likeExactly("Download/Qefto/a_b%/"))
        val storage = file("src/main/java/dev/nostafobic/qefto/Storage.kt").readText()
        assertTrue(storage.contains("RELATIVE_PATH} LIKE ? ESCAPE") && !storage.contains("RELATIVE_PATH} = ?"))
        val library = file("src/main/java/dev/nostafobic/qefto/LibraryScreen.kt").readText()
        assertTrue(library.contains("startsWith(base, ignoreCase = true)"))
        assertTrue(file("src/main/java/dev/nostafobic/qefto/CrashLog.kt").readText().contains("GrabFiles.renameOldFolder(downloads)"))
    }
}

/** [text] with PRISM's label in place of today's, as the channels made up to rc5 hold it. */
private fun legacy(text: String) = text.replaceFirst(Regex("^qefto:"), "prism:")
