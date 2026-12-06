package dev.nostafobic.prism.photos

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/*
 * Photo albums (beta77, N-170). Owner: "sorts photos by many kinds, maybe we can add its feature to our cloud and files
 * side", after kairothq/claude-photo-sorter, but recognised on the phone: no AI service, no key, nothing leaves it.
 * This file is the plain logic (no Android), tested on its own: which album a photo goes to, its look-alike print, and
 * the book that remembers both. PhotoModel.kt does the seeing, PhotoAlbums.kt runs it over the phone and the cloud.
 */

/** The albums PRISM sorts photos and videos into. [key] is stored; the label can be renamed (AlbumSet). */
enum class Album(val key: String, val label: String) {
    Selfies("selfies", "Selfies & portraits"),
    People("people", "People"),
    Pets("pets", "Pets & animals"),
    Food("food", "Food & drinks"),
    Nature("nature", "Nature & travel"),
    City("city", "City & places"),
    Things("things", "Home & things"),
    Screenshots("screenshots", "Screenshots"),
    ;

    companion object {
        fun of(key: String): Album? = entries.firstOrNull { it.key == key }
    }
}

/** What the image model sees, its 1,000 labels summed into six groups (assets/photos/kinds.txt, tools/photos/kinds.py). */
enum class Kind { Animal, Food, Nature, City, Person, Thing }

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
        // Faces first: the image model knows clothes and things, not people.
        if (faces.count > 0 && kinds[Kind.Animal.ordinal] < ANIMAL_OVER_FACE) {
            return if (faces.count <= 2 && faces.biggest >= PORTRAIT_EYES) Album.Selfies else Album.People
        }
        if (kinds[Kind.Person.ordinal] >= PERSON_CLOTHES) return Album.People
        var best = Kind.Thing
        var top = kinds[Kind.Thing.ordinal] * THING_WEIGHT
        for (kind in Kind.entries) if (kind != Kind.Thing && kinds[kind.ordinal] > top) { best = kind; top = kinds[kind.ordinal] }
        return when (best) {
            Kind.Animal -> Album.Pets
            Kind.Food -> Album.Food
            Kind.Nature -> Album.Nature
            Kind.City -> Album.City
            Kind.Person -> Album.People
            Kind.Thing -> Album.Things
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
data class Sorted(val stamp: String, val album: Album, val hash: Long = 0L, val colour: Int = NO_PRINT) {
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

    /** The album key [id] shows in: where the user moved it, else where it was sorted. */
    fun albumOf(id: String): String? = moved[id] ?: sorted[id]?.album?.key

    fun move(id: String, album: String) { if (sorted[id]?.album?.key == album) moved.remove(id) else moved[id] = album }

    /** A removed album's pictures go back to where they were sorted. */
    fun unmoveAll(album: String) { moved.entries.removeIf { it.value == album } }

    fun movedCount() = moved.size

    /** Ids in [album], in no order. */
    fun members(album: String): List<String> = sorted.keys.filter { albumOf(it) == album } + moved.filter { it.value == album && !sorted.containsKey(it.key) }.keys

    /** How many pictures each album holds. */
    fun counts(): Map<String, Int> = sorted.keys.mapNotNull { albumOf(it) }.groupingBy { it }.eachCount()

    fun clear() { sorted.clear(); moved.clear() }

    /** Saved as lines of tab-separated text: "i id stamp album hash colour" and "m id album". */
    fun text(): String = buildString {
        append(HEADER).append('\n')
        sorted.forEach { (id, s) ->
            append("i\t").append(escape(id)).append('\t').append(escape(s.stamp)).append('\t').append(s.album.key).append('\t')
                .append(java.lang.Long.toHexString(s.hash)).append('\t').append(Integer.toHexString(s.colour)).append('\n')
        }
        moved.forEach { (id, album) -> append("m\t").append(escape(id)).append('\t').append(escape(album)).append('\n') }
    }

    companion object {
        /** The format and the sorting's version: a book from other rules is sorted again. */
        const val HEADER = "prism-albums\t1"

        fun read(text: String?): AlbumBook {
            val book = AlbumBook()
            val lines = text?.lines().orEmpty()
            if (lines.firstOrNull() != HEADER) return book
            for (line in lines.drop(1)) {
                val f = line.split('\t')
                runCatching {
                    when {
                        f[0] == "i" && f.size == 6 -> book.sorted[unescape(f[1])] = Sorted(unescape(f[2]), Album.of(f[3])!!,
                            java.lang.Long.parseUnsignedLong(f[4], 16), Integer.parseUnsignedInt(f[5], 16))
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
 * this phone with PRISM's settings.
 */
data class AlbumSet(val names: Map<String, String> = emptyMap(), val hidden: Set<String> = emptySet(), val custom: List<String> = emptyList()) {
    fun label(key: String): String = names[key]?.takeIf { it.isNotBlank() } ?: Album.of(key)?.label ?: "Album"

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

    fun remove(key: String) = if (!isCustom(key)) this else copy(custom = custom - key, names = names - key, hidden = hidden - key)

    fun json(): String = JSONObject()
        .put("names", JSONObject(names))
        .put("hidden", JSONArray(hidden.toList()))
        .put("custom", JSONArray(custom))
        .toString()

    companion object {
        const val MAX_NAME = 40

        fun read(text: String?): AlbumSet = runCatching {
            val o = JSONObject(text!!)
            val names = o.optJSONObject("names")?.let { n -> n.keys().asSequence().associateWith { n.getString(it) } }.orEmpty()
            val hidden = o.optJSONArray("hidden")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }.orEmpty()
            val custom = o.optJSONArray("custom")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
            AlbumSet(names, hidden, custom)
        }.getOrDefault(AlbumSet())
    }
}
