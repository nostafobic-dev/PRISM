package dev.nostafobic.qefto.cloud

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Collections

/**
 * rc15 (N-281): the journals of uploads that can carry on ([UploadResume] on disk, one small file each in [dir]).
 * Version 2 adds the hash of each sent part, the hash of the part that was going out, and when it was last saved.
 * The file's own key is sealed by the phone's Keystore ([seal], [open]); everything else is plain JSON. Apart from the
 * sealing this is plain JVM code, so it's unit-tested.
 *
 * A journal is only ever used by one upload at a time ([claim]): the uploads that start find their own by where the
 * file is read from ([find]), and what's left when the cloud opens is sorted by [plan].
 */
internal class UploadJournals(
    private val dir: File,
    private val seal: (ByteArray) -> String?,
    private val open: (String) -> ByteArray?,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** A journal QEFTO can carry on from. [space] is "cloud" or "safe"; [from] where the file is read ("file:", "uri:", "backup:"). */
    class Entry(val file: File, val transfer: String, val space: String, val from: String, val state: UploadResume, val updated: Long) {
        val backup get() = from.startsWith("backup:")
    }

    /** What reading a journal file gave. */
    sealed interface Read {
        val file: File
        /** A version 2 journal. */
        class Good(val entry: Entry) : Read { override val file get() = entry.file }
        /** A journal from before rc15 (no part hashes): its parts can't be checked, so they're deleted. */
        class Old(override val file: File, val space: String, val state: UploadResume?) : Read
        /** From a newer QEFTO: left exactly as it is. */
        class Newer(override val file: File) : Read
        /** Not a journal QEFTO can read: the file goes (the parts it might name can't be known). */
        class Broken(override val file: File) : Read
    }

    /** What to do with a journal when the cloud opens. */
    sealed interface Step {
        /** Carry it on now (an upload the user started: its file is checked before). */
        class CarryOn(val entry: Entry) : Step
        /** Leave it for the next backup run, which carries it on. */
        class LeaveForBackup(val entry: Entry) : Step
        /** Delete its parts from the channel (unless its file is in the cloud) and the journal. */
        class Abandon(val file: File, val space: String, val state: UploadResume?, val why: String) : Step
        /** Delete the journal file only. */
        class Remove(val file: File, val why: String) : Step
        /** Leave it alone (in use, or from a newer QEFTO). */
        class Leave(val file: File, val why: String) : Step
    }

    /** The journal [transfer] of an upload into [space] reading from [from], saved after each part. */
    fun journal(transfer: String, space: String, from: String): UploadJournal = object : UploadJournal {
        val file = File(dir, "$transfer.json")
        override fun save(state: UploadResume) {
            val temp = File(dir, "$transfer.tmp")
            temp.writeText(encode(transfer, space, from, state).toString())
            if (!temp.renameTo(file)) { file.delete(); temp.renameTo(file) }
        }
        override fun clear() { file.delete() }
    }

    fun encode(transfer: String, space: String, from: String, state: UploadResume): JSONObject {
        val json = JSONObject().put("v", VERSION).put("transfer", transfer).put("space", space).put("from", from)
            .put("id", state.id).put("parent", state.parent).put("name", state.name).put("encrypted", state.encrypted)
            .put("size", state.size).put("part", state.part).put("sent", JSONArray(state.sent)).put("hashes", JSONArray(state.hashes))
            .put("updated", now())
        state.pending?.let { json.put("pending", it) }
        state.key?.let { k -> runCatching { seal(k) }.getOrNull()?.let { json.put("key", it) } }
        state.prefix?.let { json.put("prefix", CloudCrypto.b64(it)) }
        return json
    }

    fun read(file: File): Read {
        val json = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return Read.Broken(file)
        val space = json.optString("space").ifBlank { "cloud" }
        val version = json.optInt("v", 1)
        return when {
            version > VERSION -> Read.Newer(file)
            version < VERSION -> Read.Old(file, space, runCatching { state(json, hashes = emptyList()) }.getOrNull())
            else -> runCatching {
                val hashes = json.getJSONArray("hashes").let { a -> (0 until a.length()).map { a.getString(it) } }
                val state = state(json, hashes)
                require(state.hashes.size == state.sent.size) { "hashes" }
                Read.Good(Entry(file, json.getString("transfer"), space, json.getString("from"), state, json.optLong("updated", 0)))
            }.getOrElse {
                // A version 2 journal that doesn't hold together: abandon what it names, if it names anything.
                Read.Old(file, space, runCatching { state(json, hashes = emptyList()) }.getOrNull())
            }
        }
    }

    private fun state(json: JSONObject, hashes: List<String>): UploadResume {
        val sent = json.getJSONArray("sent").let { a -> (0 until a.length()).map { a.getLong(it) } }
        return UploadResume(json.getString("id"), json.getString("parent"), json.getString("name"), json.getBoolean("encrypted"),
            json.optString("key").takeIf { it.isNotBlank() }?.let { runCatching { open(it) }.getOrNull() },
            json.optString("prefix").takeIf { it.isNotBlank() }?.let { CloudCrypto.unb64(it) },
            json.getLong("size"), json.getLong("part"), sent, hashes, json.optString("pending").takeIf { it.isNotBlank() })
    }

    fun all(): List<Read> = dir.listFiles().orEmpty().filter { it.name.endsWith(".json") }.sortedBy { it.name }.map(::read)

    /** The journal of an earlier upload of the same file into the same place, not in use by another upload. */
    fun find(space: String, from: String, parent: String): Entry? =
        all().filterIsInstance<Read.Good>().map { it.entry }
            .filter { it.space == space && it.from == from && it.state.parent == parent && !claimed(it.transfer) }
            .maxByOrNull { it.updated }

    /**
     * rc15: journals of backups of the same file in an older version (the backup key ends in its size and time, so a
     * changed file has a new key): their parts can't be carried on and go.
     */
    fun olderVersions(from: String): List<Entry> {
        val path = backupPath(from) ?: return emptyList()
        return all().filterIsInstance<Read.Good>().map { it.entry }
            .filter { it.from != from && backupPath(it.from) == path && !claimed(it.transfer) }
    }

    /** What to do with each journal when the cloud opens. */
    fun plan(): List<Step> {
        val time = now()
        return all().map { read ->
            when (read) {
                is Read.Broken -> Step.Remove(read.file, "unreadable")
                is Read.Newer -> Step.Leave(read.file, "from a newer Qefto")
                is Read.Old -> if (read.state != null) Step.Abandon(read.file, read.space, read.state, "from before part hashes")
                    else Step.Remove(read.file, "unreadable")
                is Read.Good -> {
                    val e = read.entry
                    when {
                        claimed(e.transfer) -> Step.Leave(e.file, "in use")
                        time - e.updated > RETENTION_MS -> Step.Abandon(e.file, e.space, e.state, "not carried on for ${RETENTION_MS / DAY_MS} days")
                        e.backup -> Step.LeaveForBackup(e)
                        else -> Step.CarryOn(e)
                    }
                }
            }
        }
    }

    /** Takes [transfer]'s journal for one upload; false when another upload has it. */
    fun claim(transfer: String): Boolean = claims.add(transfer)
    fun release(transfer: String) { claims.remove(transfer) }
    fun claimed(transfer: String) = transfer in claims

    companion object {
        const val VERSION = 2
        const val DAY_MS = 24L * 60 * 60 * 1000
        /** A journal not carried on for this long is abandoned (its parts deleted) when the cloud opens. */
        const val RETENTION_MS = 7 * DAY_MS
        /** The journals in use by an upload now, for the whole process. */
        private val claims: MutableSet<String> = Collections.synchronizedSet(HashSet())

        /** "backup:dir:Camera/a.jpg:123:456" → "dir:Camera/a.jpg" (the key without its size and time). */
        internal fun backupPath(from: String): String? {
            if (!from.startsWith("backup:")) return null
            val key = from.removePrefix("backup:")
            val time = key.lastIndexOf(':').takeIf { it > 0 } ?: return null
            val size = key.lastIndexOf(':', time - 1).takeIf { it > 0 } ?: return null
            return key.substring(0, size)
        }

        /** Forgets every claim (tests). */
        internal fun forgetClaims() = claims.clear()
    }
}
