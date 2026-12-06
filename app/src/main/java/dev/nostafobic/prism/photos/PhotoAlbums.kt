package dev.nostafobic.prism.photos

import android.content.Context
import android.graphics.Bitmap
import android.util.Size
import dev.nostafobic.prism.cloud.Cloud
import dev.nostafobic.prism.cloud.CloudNode
import dev.nostafobic.prism.cloud.DeviceSecrets
import dev.nostafobic.prism.files.FileKind
import dev.nostafobic.prism.files.PhoneFile
import dev.nostafobic.prism.files.PhoneFiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * Photo albums on the phone and in the cloud (beta77, N-170). Sorting starts when the user asks (Sort photos) and then
 * keeps new pictures sorted whenever the Files or Cloud home opens. It looks at a small picture of each photo or video
 * (the phone's thumbnail, the cloud's stored preview) with [PhoneEyes], only once per file, and remembers the album and
 * the look-alike print. The phone's book is kept in PRISM's private storage; the cloud's is sealed with this phone's
 * key like the cloud's folder list. The Safe is never sorted. Stop ends the sorting at once; what was done is kept.
 */
object PhotoAlbums {
    enum class Side { Phone, Cloud }

    sealed interface Work {
        /** Albums aren't on for this side: nothing has been looked at. */
        data object Off : Work
        data class Sorting(val done: Int, val total: Int) : Work
        /** Sorted; [left] pictures aren't (no preview in the cloud, or sorting was stopped). */
        data class Ready(val left: Int) : Work
        data class Failed(val message: String) : Work
    }

    /** A picture to sort: its id (phone path, cloud file id), [stamp] (its version), [path] for the name rules. */
    class Item(val id: String, val stamp: String, val path: String, val picture: suspend () -> Bitmap?)

    class Shelf internal constructor(val side: Side) {
        @Volatile internal var book = AlbumBook()
        internal val workState = MutableStateFlow<Work>(Work.Off)
        val work: StateFlow<Work> = workState.asStateFlow()
        internal val versionState = MutableStateFlow(0)
        /** Changes whenever this side's albums do. */
        val version: StateFlow<Int> = versionState.asStateFlow()
        @Volatile internal var job: Job? = null
        @Volatile internal var lastRun = 0L
        internal val saving = Mutex()
        /** Sorting, or still saving after a stop. */
        val running get() = job?.isCompleted == false
        fun albumOf(id: String) = book.albumOf(id)
        fun members(album: String) = book.members(album)
        fun counts() = book.counts()
        fun sortedCount() = book.size
    }

    val phone = Shelf(Side.Phone)
    val cloud = Shelf(Side.Cloud)
    fun shelf(side: Side) = if (side == Side.Phone) phone else cloud

    private val setState = MutableStateFlow(AlbumSet())
    /** The album list both sides share: names, hidden ones, the user's own. */
    val albums: StateFlow<AlbumSet> = setState.asStateFlow()

    /** What looks at pictures; tests put in their own. */
    internal var eyes: (Context) -> PhotoEyes = { PhoneEyes(it) }

    /** How the cloud's book is sealed on this phone; tests put in their own (Robolectric has no Keystore). */
    internal var sealer: (Context) -> Pair<(ByteArray) -> String, (String) -> ByteArray?> = { context ->
        val secrets = DeviceSecrets(context)
        secrets::seal to secrets::open
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var loaded = false

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun folder(context: Context) = File(context.filesDir, "photos").apply { mkdirs() }
    private fun file(context: Context, side: Side) = File(folder(context), if (side == Side.Phone) "phone.tsv" else "cloud.sealed")

    /** Reads the albums from this phone's storage, once. */
    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val p = prefs(context)
            setState.value = AlbumSet.read(p.getString(SET, null))
            for (side in Side.entries) {
                val shelf = shelf(side)
                val text = runCatching {
                    val f = file(context, side)
                    if (!f.isFile) null
                    else if (side == Side.Phone) f.readText()
                    else sealer(context).second(f.readText())?.let { String(it) }
                }.getOrNull()
                shelf.book = AlbumBook.read(text)
                shelf.workState.value = if (p.getBoolean(onKey(side), false)) Work.Ready(0) else Work.Off
                shelf.versionState.value++
            }
            loaded = true
        }
    }

    private fun onKey(side: Side) = if (side == Side.Phone) "phoneOn" else "cloudOn"

    fun isOn(context: Context, side: Side) = prefs(context).getBoolean(onKey(side), false)

    /** Turns albums on for [side] and sorts what isn't sorted yet. */
    fun sort(context: Context, side: Side, items: suspend () -> List<Item>) {
        load(context)
        prefs(context).edit().putBoolean(onKey(side), true).apply()
        val shelf = shelf(side)
        if (shelf.running) return
        shelf.lastRun = System.currentTimeMillis()
        shelf.job = scope.launch {
            try { run(context, shelf, items()) }
            catch (e: CancellationException) { throw e }
            catch (e: Throwable) {
                dev.nostafobic.prism.PrismLog.w("photos", "sorting stopped: ${e.javaClass.simpleName}")
                shelf.workState.value = Work.Failed("PRISM couldn't sort these photos on this phone.")
            }
        }
    }

    /** While albums are on: sorts new pictures, at most every [REFRESH_MS]. */
    fun refresh(context: Context, side: Side, items: suspend () -> List<Item>) {
        load(context)
        val shelf = shelf(side)
        if (!isOn(context, side) || shelf.running || System.currentTimeMillis() - shelf.lastRun < REFRESH_MS) return
        sort(context, side, items)
    }

    /** Stops sorting [side] now; what was sorted is kept. */
    fun stop(side: Side) { shelf(side).job?.cancel() }

    /** Turns albums off for [side] and forgets everything sorted there (Files or Cloud settings, and cloud sign-out). */
    fun forget(context: Context, side: Side) {
        val shelf = shelf(side)
        shelf.job?.cancel()
        shelf.book = AlbumBook()
        file(context, side).delete()
        prefs(context).edit().putBoolean(onKey(side), false).apply()
        shelf.workState.value = Work.Off
        shelf.versionState.value++
    }

    private suspend fun run(context: Context, shelf: Shelf, list: List<Item>) {
        val book = shelf.book
        // An empty list may be a phone that can't be read just now: nothing is forgotten for it.
        if (list.isNotEmpty()) book.keepOnly(list.mapTo(HashSet()) { it.id })
        val todo = list.filter { book.needs(it.id, it.stamp) }
        fun left() = list.count { book.get(it.id) == null }
        if (todo.isEmpty()) {
            save(context, shelf)
            shelf.workState.value = Work.Ready(left())
            shelf.versionState.value++
            return
        }
        shelf.workState.value = Work.Sorting(0, todo.size)
        val eyes = try { withContext(Dispatchers.Default) { eyes(context) } }
            catch (e: Throwable) {
                if (e is CancellationException) throw e
                dev.nostafobic.prism.PrismLog.w("photos", "image model unavailable: ${e.javaClass.simpleName}")
                shelf.workState.value = Work.Failed("This phone can't run PRISM's image model.")
                return
            }
        var done = 0
        try {
            for ((n, chunk) in todo.chunked(CHUNK).withIndex()) {
                // A few pictures are read at once (the cloud's come over the network), then looked at one by one.
                val pictures = coroutineScope { chunk.map { item -> async(Dispatchers.IO) { runCatching { item.picture() }.getOrNull() } }.awaitAll() }
                for ((item, picture) in chunk.zip(pictures)) {
                    coroutineContext.ensureActive()
                    val named = AlbumRules.byName(item.path)
                    if (picture == null) {
                        if (named != null) book.put(item.id, Sorted(item.stamp, named))
                        continue
                    }
                    val (hash, colour) = PhotoPictures.print(picture)
                    val album = named ?: AlbumRules.decide(eyes.kinds(picture), eyes.faces(picture))
                    book.put(item.id, Sorted(item.stamp, album, hash, colour))
                }
                done += chunk.size
                shelf.workState.value = Work.Sorting(done, todo.size)
                if (n % 4 == 3) shelf.versionState.value++
                if (n % 40 == 39) save(context, shelf)
            }
        } finally {
            eyes.close()
            withContext(NonCancellable) {
                save(context, shelf)
                shelf.workState.value = Work.Ready(left())
                shelf.versionState.value++
            }
        }
    }

    private suspend fun save(context: Context, shelf: Shelf) = withContext(Dispatchers.IO) {
        shelf.saving.withLock {
            runCatching {
                val text = shelf.book.text()
                val target = file(context, shelf.side)
                val temp = File(target.path + ".new")
                temp.writeText(if (shelf.side == Side.Phone) text else sealer(context).first(text.toByteArray()))
                if (!temp.renameTo(target)) { target.delete(); temp.renameTo(target) }
            }.onFailure { dev.nostafobic.prism.PrismLog.w("photos", "albums not saved: ${it.javaClass.simpleName}") }
        }
    }

    /** Moves pictures into [album] (Move to album); moving one back where it was sorted undoes the move. */
    fun move(context: Context, side: Side, ids: Collection<String>, album: String) {
        val shelf = shelf(side)
        ids.forEach { shelf.book.move(it, album) }
        shelf.versionState.value++
        scope.launch { save(context, shelf) }
    }

    /** Changes the album list (rename, hide, add). */
    fun edit(context: Context, change: (AlbumSet) -> AlbumSet) {
        load(context)
        val next = change(setState.value)
        setState.value = next
        prefs(context).edit().putString(SET, next.json()).apply()
    }

    /** Adds an album of the user's own and returns its key. */
    fun add(context: Context, name: String): String {
        var key = ""
        edit(context) { set -> set.add(name).let { (next, k) -> key = k; next } }
        return key
    }

    /** Removes one of the user's albums; its pictures go back to where they were sorted, on both sides. */
    fun remove(context: Context, key: String) {
        if (!setState.value.isCustom(key)) return
        edit(context) { it.remove(key) }
        for (shelf in listOf(phone, cloud)) {
            shelf.book.unmoveAll(key)
            shelf.versionState.value++
            scope.launch { save(context, shelf) }
        }
    }

    /**
     * Groups of look-alike pictures among [ids] on [side], biggest first. Two screenshots also have their pixels
     * compared, read with [picture]. Cancellable.
     */
    suspend fun lookAlikes(side: Side, ids: Collection<String>, picture: suspend (String) -> Bitmap?): List<List<String>> = withContext(Dispatchers.Default) {
        val prints = shelf(side).book.prints(ids)
        // Screenshots that hash alike to another need their pixels compared: those are read first (rarely many).
        val shots = prints.filter { it.shot }
        val needed = HashSet<String>()
        for (i in shots.indices) {
            ensureActive()
            for (j in i + 1 until shots.size) if (LookAlikes.close(shots[i], shots[j])) { needed += shots[i].id; needed += shots[j].id }
        }
        val greys = needed.associateWith { id -> withContext(Dispatchers.IO) { runCatching { picture(id)?.let(PhotoPictures::greyForCompare) }.getOrNull() } }
        LookAlikes.groups(prints, checkpoint = { ensureActive() }) { a, b ->
            val x = greys[a.id]
            val y = greys[b.id]
            x != null && y != null && PhotoPrint.samePixels(x, y)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // The two sides' pictures
    // ---------------------------------------------------------------------------------------------

    /** Every photo and video on this phone, as pictures to sort. */
    suspend fun phoneItems(context: Context, hidden: Boolean): List<Item> = PhoneFiles.media(context, hidden).map { f ->
        Item(f.path, "${f.size}|${f.modified}", f.path) { phonePicture(f) }
    }

    /** A phone photo's or video's small picture: Android's thumbnail, or the picture read at a small size. */
    fun phonePicture(f: PhoneFile): Bitmap? {
        val size = Size(PhotoPictures.SORT_SIDE, PhotoPictures.SORT_SIDE)
        return runCatching {
            when (f.kind) {
                FileKind.Image -> android.media.ThumbnailUtils.createImageThumbnail(f.file, size, null)
                FileKind.Video -> android.media.ThumbnailUtils.createVideoThumbnail(f.file, size, null)
                else -> null
            }
        }.getOrNull() ?: if (f.kind == FileKind.Image) runCatching { smallPicture(f.file, PhotoPictures.SORT_SIDE) }.getOrNull() else null
    }

    /** [file] decoded at about [side] px (a power-of-two step down), for pictures Android makes no thumbnail of. */
    internal fun smallPicture(file: File, side: Int): Bitmap? {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= side) sample *= 2
        return android.graphics.BitmapFactory.decodeFile(file.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Every photo and video in PRISM Cloud (never the Safe's), sorted from its stored preview. */
    fun cloudItems(cloud: Cloud): List<Item> = cloudItems(cloud.engine?.index) { cloud.thumbnail(it) }

    /** [index]'s photos and videos; [preview] reads a file's stored preview (only asked for files that have one). */
    internal fun cloudItems(index: dev.nostafobic.prism.cloud.CloudIndex?, preview: suspend (CloudNode) -> Bitmap?): List<Item> {
        index ?: return emptyList()
        return index.all().filter { !it.folder && (it.kind == CloudNode.Kind.Image || it.kind == CloudNode.Kind.Video) }.map { n ->
            val path = (index.path(n.parent).map { it.name } + n.name).joinToString("/")
            Item(n.id, n.sha256.ifBlank { n.size.toString() }, path) { if (n.thumb != null) preview(n) else null }
        }
    }

    /** Whether the cloud is open, so its pictures can be listed (an empty list then means an empty cloud). */
    fun cloudOpen(cloud: Cloud) = cloud.engine != null

    /** Tests: back to a fresh start. */
    internal fun reset() {
        phone.job?.cancel(); cloud.job?.cancel()
        phone.book = AlbumBook(); cloud.book = AlbumBook()
        phone.workState.value = Work.Off; cloud.workState.value = Work.Off
        phone.lastRun = 0; cloud.lastRun = 0
        setState.value = AlbumSet()
        loaded = false
    }

    const val PREFS = "prism.photos"
    private const val SET = "albums"
    private const val CHUNK = 6
    /** New pictures are looked for at most this often while albums are on. */
    const val REFRESH_MS = 20_000L
}
