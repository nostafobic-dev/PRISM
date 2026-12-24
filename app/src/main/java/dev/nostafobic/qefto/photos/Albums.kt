package dev.nostafobic.qefto.photos

import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/*
 * Photo albums (beta77, N-170). Owner: "sorts photos by many kinds, maybe we can add its feature to our cloud and files
 * side", after kairothq/claude-photo-sorter, but recognised on the phone: no AI service, no key, nothing leaves it.
 * This file is the plain logic (no Android), tested on its own: which album a photo goes to and the book that remembers
 * it. PhotoModel.kt does the seeing, PhotoAlbums.kt runs it over the phone and the cloud. beta79: photos only (no
 * videos), a Documents & cards album, and albums of your own filled from folders.
 */

/** The albums QEFTO sorts photos into. [key] is stored; the label can be renamed (AlbumSet). */
enum class Album(val key: String, val label: String) {
    Selfies("selfies", msg("Selfies & portraits")),
    People("people", msg("People")),
    Pets("pets", msg("Pets & animals")),
    Food("food", msg("Food & drinks")),
    Nature("nature", msg("Nature & travel")),
    City("city", msg("City & places")),
    Things("things", msg("Home & things")),
    Screenshots("screenshots", msg("Screenshots")),
    /** beta79 (owner: an admit card went into Food): printed and written pages, cards, receipts, notes. */
    Documents("documents", msg("Documents & cards")),
    ;

    companion object {
        fun of(key: String): Album? = entries.firstOrNull { it.key == key }
    }
}

/** What the image model sees, its 1,000 labels summed into groups (assets/photos/kinds.txt, tools/photos/kinds.py). */
enum class Kind { Animal, Food, Nature, City, Person, Thing, Document }

/** The faces Android's face finder saw: how many, and the biggest one's eye distance as a share of the picture's short side. */
data class Faces(val count: Int, val biggest: Float) {
    companion object { val None = Faces(0, 0f) }
}

object AlbumRules {
    /** A face whose eyes are this far apart (share of the short side) fills the picture: a selfie or a portrait. */
    const val PORTRAIT_EYES = 0.12f
    /** "Thing" is the biggest group (323 labels), so it counts for less; tuned on the test photos (tools/photos). */
    const val THING_WEIGHT = 0.6f
    /** Clothes and accessories add up to a person even when the face finder sees no face (from behind, far away). */
    const val PERSON_CLOTHES = 0.35f
    /** A face on an animal-looking picture is usually the animal's. */
    const val ANIMAL_OVER_FACE = 0.5f
    /**
     * beta79: this much "page" (web site, menu, book jacket, binder, envelope…) is a document even with a small portrait on
     * it (an admit card, an ID). Test documents scored 0.65 and up; ordinary photos 0.46 at most.
     */
    const val DOCUMENT_PAGE = 0.55f

    private val SHOT_FOLDERS = listOf("/screenshots/", "/screen recordings/", "/screenrecorder/", "/screenrecords/", "/screen_recordings/")
    private val SHOT_NAMES = listOf("screenshot", "screen_shot", "screen shot", "screen_recording", "screen recording", "screen-recording",
        "screenrecord", "screencast")

    /** Screenshots and screen recordings are known by their folder or file name, before the model looks. */
    fun byName(path: String): Album? {
        val lower = path.lowercase(Locale.ROOT)
        val name = lower.substringAfterLast('/')
        return if (SHOT_FOLDERS.any { it in "/$lower" } || SHOT_NAMES.any { name.startsWith(it) }) Album.Screenshots else null
    }

    /** The album for a picture from the model's [kinds] (shares of 1, by [Kind]) and the [faces] in it. */
    fun decide(kinds: FloatArray, faces: Faces): Album {
        if (kinds.size > Kind.Document.ordinal && kinds[Kind.Document.ordinal] >= DOCUMENT_PAGE) return Album.Documents
        // Faces first: the image model knows clothes and things, not people.
        if (faces.count > 0 && kinds[Kind.Animal.ordinal] < ANIMAL_OVER_FACE) {
            return if (faces.count <= 2 && faces.biggest >= PORTRAIT_EYES) Album.Selfies else Album.People
        }
        if (kinds[Kind.Person.ordinal] >= PERSON_CLOTHES) return Album.People
        var best = Kind.Thing
        var top = kinds[Kind.Thing.ordinal] * THING_WEIGHT
        for (kind in Kind.entries) if (kind != Kind.Thing && kind.ordinal < kinds.size && kinds[kind.ordinal] > top) { best = kind; top = kinds[kind.ordinal] }
        return when (best) {
            Kind.Animal -> Album.Pets
            Kind.Food -> Album.Food
            Kind.Nature -> Album.Nature
            Kind.City -> Album.City
            Kind.Person -> Album.People
            Kind.Thing -> Album.Things
            Kind.Document -> Album.Documents
        }
    }

    /** The model's 1,000 outputs (0–255 each) summed by group ([groups]: each label's Kind ordinal), as shares of 1. */
    fun kinds(scores: ByteArray, groups: IntArray): FloatArray {
        val sums = FloatArray(Kind.entries.size)
        var total = 0f
        for (i in groups.indices) {
            val s = (scores[i].toInt() and 0xFF).toFloat()
            sums[groups[i]] += s
            total += s
        }
        if (total > 0f) for (k in sums.indices) sums[k] /= total
        return sums
    }
}

/**
 * A sorted picture: [stamp] says which version of the file (re-sorted when it changes), [album] as sorted. [hash] and
 * [colour] held beta77's look-alike print; beta79 removed look-alikes (owner: inaccurate) and keeps the fields only so
 * books written before still read.
 */
data class Sorted(val stamp: String, val album: Album, val hash: Long = 0L, val colour: Int = NO_PRINT, val path: String = "") {
    companion object { const val NO_PRINT = -1 }
}

/**
 * One side's albums (the phone's or the cloud's): what each picture was sorted into, and where the user moved some
 * (Move to album). Pictures are known by id: a phone file's path, a cloud file's id. Safe to use from any thread.
 */
class AlbumBook {
    private val sorted = ConcurrentHashMap<String, Sorted>()
    private val moved = ConcurrentHashMap<String, String>()

    val size get() = sorted.size
    fun get(id: String): Sorted? = sorted[id]
    fun ids(): Set<String> = sorted.keys.toSet()
    fun needs(id: String, stamp: String) = sorted[id]?.stamp != stamp
    fun put(id: String, entry: Sorted) { sorted[id] = entry }

    /** Forgets pictures that are gone, and moves of them. */
    fun keepOnly(ids: Set<String>) {
        sorted.keys.retainAll(ids)
        moved.keys.retainAll(ids)
    }

    /**
     * The album key [id] shows in: where the user moved it, else an album of the user's own fed by its folder ([rule],
     * beta79, from the picture's path), else where it was sorted.
     */
    fun albumOf(id: String, rule: ((String) -> String?)? = null): String? =
        moved[id] ?: sorted[id]?.let { s -> rule?.invoke(s.path.ifEmpty { id }) ?: s.album.key }

    fun move(id: String, album: String) { if (sorted[id]?.album?.key == album) moved.remove(id) else moved[id] = album }

    /**
     * rc2 (owner's item-1 loophole B: in an album, Delete was the only way out, and it deleted the photo): the picture
     * shows in no album ([NONE]) but stays where it is; Move to album puts it in one again.
     */
    fun remove(id: String) { moved[id] = NONE }

    /** A removed album's pictures go back to where they were sorted. */
    fun unmoveAll(album: String) { moved.entries.removeIf { it.value == album } }

    fun movedCount() = moved.size

    /** Ids in [album], in no order. */
    fun members(album: String, rule: ((String) -> String?)? = null): List<String> =
        sorted.keys.filter { albumOf(it, rule) == album } + moved.filter { it.value == album && !sorted.containsKey(it.key) }.keys

    /** How many pictures each album holds. */
    fun counts(rule: ((String) -> String?)? = null): Map<String, Int> = sorted.keys.mapNotNull { albumOf(it, rule) }.groupingBy { it }.eachCount()

    fun clear() { sorted.clear(); moved.clear() }

    /** beta79 (Sort again, new rules): forgets what was sorted, keeping where the user moved pictures. */
    fun clearSorted() { sorted.clear() }

    /** Saved as lines of tab-separated text: "i id stamp album hash colour [path]" and "m id album". */
    fun text(): String = buildString {
        append(HEADER).append('\n')
        sorted.forEach { (id, s) ->
            append("i\t").append(escape(id)).append('\t').append(escape(s.stamp)).append('\t').append(s.album.key).append('\t')
                .append(java.lang.Long.toHexString(s.hash)).append('\t').append(Integer.toHexString(s.colour))
            if (s.path.isNotEmpty()) append('\t').append(escape(s.path))
            append('\n')
        }
        moved.forEach { (id, album) -> append("m\t").append(escape(id)).append('\t').append(escape(album)).append('\n') }
    }

    companion object {
        /** The format and the sorting's version: a book from other rules is sorted again. */
        const val HEADER = "qefto-albums\t1"

        /** rc2: the album key of pictures taken out of every album (never shown as an album). */
        const val NONE = "-"

        fun read(text: String?): AlbumBook {
            val book = AlbumBook()
            val lines = text?.lines().orEmpty()
            if (lines.firstOrNull() != HEADER) return book
            for (line in lines.drop(1)) {
                val f = line.split('\t')
                runCatching {
                    when {
                        f[0] == "i" && (f.size == 6 || f.size == 7) -> book.sorted[unescape(f[1])] = Sorted(unescape(f[2]), Album.of(f[3])!!,
                            java.lang.Long.parseUnsignedLong(f[4], 16), Integer.parseUnsignedInt(f[5], 16), if (f.size == 7) unescape(f[6]) else "")
                        f[0] == "m" && f.size == 3 -> book.moved[unescape(f[1])] = unescape(f[2])
                    }
                }
            }
            return book
        }

        private fun escape(s: String) = s.replace("%", "%25").replace("\t", "%09").replace("\n", "%0A").replace("\r", "%0D")
        private fun unescape(s: String) = s.replace("%0D", "\r").replace("%0A", "\n").replace("%09", "\t").replace("%25", "%")
    }
}

/**
 * The album list both sides share (Edit albums): new names, hidden albums and the user's own albums, in order. Kept on
 * this phone with QEFTO's settings.
 */
data class AlbumSet(val names: Map<String, String> = emptyMap(), val hidden: Set<String> = emptySet(), val custom: List<String> = emptyList(),
    /**
     * beta79 (owner: "fill my own albums", by folder): the folders feeding each of the user's albums, as "phone:" and an
     * absolute path, or "cloud:" and a folder path in the cloud ("Holiday/Day 1").
     */
    val folders: Map<String, List<String>> = emptyMap()) {
    fun label(key: String): String = names[key]?.takeIf { it.isNotBlank() } ?: tr(Album.of(key)?.label ?: "Album")

    /** Every album, sorted ones first, then the user's own. */
    fun all(): List<String> = Album.entries.map { it.key } + custom

    fun shown(): List<String> = all().filter { it !in hidden }

    fun isCustom(key: String) = key in custom

    fun rename(key: String, name: String) = copy(names = names + (key to name.trim().take(MAX_NAME)))

    fun show(key: String, on: Boolean) = copy(hidden = if (on) hidden - key else hidden + key)

    /** A new album of the user's own; its key is returned with the new set. */
    fun add(name: String, now: Long = System.currentTimeMillis()): Pair<AlbumSet, String> {
        var key = "c" + java.lang.Long.toString(now, 36)
        while (key in custom) key += "x"
        return copy(custom = custom + key, names = names + (key to name.trim().take(MAX_NAME))) to key
    }

    fun remove(key: String) = if (!isCustom(key)) this else copy(custom = custom - key, names = names - key, hidden = hidden - key, folders = folders - key)

    /** Adds or (if it's there) takes away [folder] ("phone:…" or "cloud:…") from album [key]'s feeding folders. */
    fun toggleFolder(key: String, folder: String): AlbumSet {
        if (!isCustom(key)) return this
        val now = folders[key].orEmpty()
        val next = if (folder in now) now - folder else now + folder
        return copy(folders = if (next.isEmpty()) folders - key else folders + (key to next))
    }

    /**
     * The user's album fed by the folder [path] is in, on [side] ("phone" or "cloud"): the deepest matching folder wins.
     * Hidden albums still collect.
     */
    fun folderAlbum(side: String, path: String): String? {
        var best: String? = null
        var depth = -1
        for (key in custom) for (f in folders[key].orEmpty()) {
            val folder = f.removePrefix("$side:").takeIf { f.startsWith("$side:") }?.trimEnd('/') ?: continue
            if (folder.isNotEmpty() && path.startsWith("$folder/") && folder.length > depth) { best = key; depth = folder.length }
        }
        return best
    }

    fun json(): String = JSONObject()
        .put("names", JSONObject(names))
        .put("hidden", JSONArray(hidden.toList()))
        .put("custom", JSONArray(custom))
        .put("folders", JSONObject(folders.mapValues { JSONArray(it.value) }))
        .toString()

    companion object {
        const val MAX_NAME = 40

        fun read(text: String?): AlbumSet = runCatching {
            val o = JSONObject(text!!)
            val names = o.optJSONObject("names")?.let { n -> n.keys().asSequence().associateWith { n.getString(it) } }.orEmpty()
            val hidden = o.optJSONArray("hidden")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }.orEmpty()
            val custom = o.optJSONArray("custom")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
            val folders = o.optJSONObject("folders")?.let { f ->
                f.keys().asSequence().associateWith { k -> f.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) } } }
            }.orEmpty()
            AlbumSet(names, hidden, custom, folders)
        }.getOrDefault(AlbumSet())
    }
}
