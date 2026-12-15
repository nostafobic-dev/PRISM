package dev.nostafobic.prism.cloud

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * beta96 (owner, item 14): the phone's space and the cloud. **Free up space** removes phone files whose exact copy is in
 * the cloud (any file, the owner chose; same size, then the same SHA-256 PRISM stored with the upload), remembering each
 * so **Bring back** can download it to where it was. **This phone's backups** are the cloud files this phone's folder
 * backup put there, which Cloud → Settings can delete (folder backup turning off with it). The Safe isn't touched.
 */
internal object PhoneSpace {
    /** A phone file and its copy in the cloud. */
    data class Copy(val file: File, val node: CloudNode)

    /** A phone file Free up space removed: where it was, which cloud file has it, how big it is. */
    data class Freed(val path: String, val node: String, val size: Long)

    /**
     * Phone files under [root] (shared storage, hidden files and Android/ left out) whose exact copy is in [index]: a
     * file is read only when its size is one a cloud file has. [progress] gets (files read, files to read).
     */
    suspend fun copies(index: CloudIndex, root: File, progress: (Int, Int) -> Unit = { _, _ -> }): List<Copy> =
        copiesIn(listOf("" to index), root, progress).map { it.second }

    /**
     * rc34 (N-308): [copies] in every account's file list ([indexes]: account id → list). A phone file is found once,
     * with the first account that has it; each file is still read only once.
     */
    suspend fun copiesIn(indexes: List<Pair<String, CloudIndex>>, root: File, progress: (Int, Int) -> Unit = { _, _ -> }): List<Pair<String, Copy>> = withContext(Dispatchers.IO) {
        val bySize = indexes.flatMap { (id, index) -> index.all().filter { !it.folder && it.size > 0 && it.sha256.isNotBlank() }.map { id to it } }.groupBy { it.second.size }
        if (bySize.isEmpty()) return@withContext emptyList()
        val android = File(root, "Android")
        val candidates = root.walkTopDown()
            .onEnter { it == root || (!it.name.startsWith(".") && it != android) }
            .filter { it.isFile && !it.name.startsWith(".") && it.length() in bySize }
            .toList()
        val found = ArrayList<Pair<String, Copy>>()
        candidates.forEachIndexed { i, file ->
            coroutineContext.ensureActive()
            progress(i, candidates.size)
            val sha = runCatching { sha256(file) }.getOrNull() ?: return@forEachIndexed
            bySize[file.length()]?.firstOrNull { it.second.sha256.equals(sha, ignoreCase = true) }?.let { (id, node) -> found += id to Copy(file, node) }
        }
        progress(candidates.size, candidates.size)
        found
    }

    private fun sha256(file: File): String {
        val digest = CloudCrypto.sha256()
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    // rc32 (N-305): kept per account ([AccountPlace]); the first account's where they always were.
    private fun store(context: Context, place: AccountPlace) = File(context.filesDir, place.file(AccountPlace.FREED, ".json"))

    /** What Free up space removed and Bring back hasn't brought back yet. */
    fun freed(context: Context, place: AccountPlace): List<Freed> = synchronized(this) {
        runCatching {
            val array = JSONArray(store(context, place).readText())
            (0 until array.length()).map { array.getJSONObject(it) }.map { Freed(it.getString("path"), it.getString("node"), it.getLong("size")) }
        }.getOrDefault(emptyList())
    }

    private fun save(context: Context, place: AccountPlace, list: List<Freed>) = synchronized(this) {
        val array = JSONArray()
        list.distinctBy { it.path }.forEach { array.put(JSONObject().put("path", it.path).put("node", it.node).put("size", it.size)) }
        store(context, place).writeText(array.toString())
    }

    /** Deletes [copies] from the phone (each checked once more first), remembering them for Bring back. Returns those removed. */
    fun free(context: Context, place: AccountPlace, copies: List<Copy>): List<Freed> {
        val removed = copies.filter { c -> c.file.isFile && c.file.length() == c.node.size && dev.nostafobic.prism.files.PhoneFiles.delete(context, c.file) }
            .map { Freed(it.file.path, it.node.id, it.node.size) }
        if (removed.isNotEmpty()) save(context, place, freed(context, place) + removed)
        return removed
    }

    /** [paths] are back on the phone (or can't come back): they leave the list. */
    fun forget(context: Context, place: AccountPlace, paths: Set<String>) = save(context, place, freed(context, place).filter { it.path !in paths })

    private fun mine(context: Context, place: AccountPlace) = context.getSharedPreferences(place.name("prism.cloud.mine"), Context.MODE_PRIVATE)

    /** A backup upload from this phone went in under [key] (its backup key); kept so it's known as this phone's later. */
    fun rememberMine(context: Context, place: AccountPlace, key: String) = synchronized(this) {
        val prefs = mine(context, place)
        prefs.edit().putStringSet("keys", prefs.getStringSet("keys", emptySet()).orEmpty() + key).apply()
    }

    /**
     * The cloud files this phone's backup put in [index]: by the backup key each was uploaded with, as this phone
     * remembers them, as its backed-up folders' files make them now, and those Free up space removed from here.
     */
    fun phoneBackups(context: Context, place: AccountPlace, index: CloudIndex): List<CloudNode> {
        val keys = HashSet(mine(context, place).getStringSet("keys", emptySet()).orEmpty())
        val settings = CameraBackup.settings(context)
        if (dev.nostafobic.prism.files.PhoneFiles.granted) settings.folders.map(::File).filter { it.isDirectory }.forEach { folder ->
            CameraBackup.walk(folder).forEach { keys += CameraBackup.folderKey(folder, it) }
        }
        runCatching { CameraBackup.scan(context, settings.copy(photos = true, videos = true, scope = CameraBackup.Scope.Everything)).forEach { keys += it.key } }
        val freedIds = freed(context, place).map { it.node }.toSet()
        return index.all().filter { !it.folder && it.source != null && (it.source in keys || it.id in freedIds) }
    }
}
