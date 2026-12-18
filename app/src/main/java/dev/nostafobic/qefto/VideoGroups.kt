package dev.nostafobic.qefto

import java.util.Locale

/**
 * beta47 (owner): videos with similar names are grouped, so a series or a run of movies shows as one card
 * ("Dark · 2 videos", "John Wick · 3 videos") and plays in order. Names are read the way people name downloads:
 * an episode mark (S01E02, 1x02, Episode 2, Ep 2, Part 2, Chapter 2) or a number after the title ends the title;
 * release tags (1080p, HEVC, WEB-DL, Hindi, ESub…), a year, and bracketed parts are dropped. Two or more videos
 * with the same title make a group; everything else stays on its own.
 */
internal object VideoGroups {
    /** What a name says: the title it belongs under, and its place in the run. */
    data class Parsed(val title: String, val key: String, val season: Int, val episode: Int)

    sealed class Entry<T> {
        data class Single<T>(val item: T) : Entry<T>()
        /** [items] in watching order. */
        data class Group<T>(val title: String, val items: List<T>) : Entry<T>()
    }

    private val seasonEpisode = Regex("""(?i)\bS(\d{1,2})[\s.]*E(\d{1,3})\b""")
    private val crossEpisode = Regex("""(?i)\b(\d{1,2})x(\d{2,3})\b""")
    private val namedEpisode = Regex("""(?i)\b(?:episode|ep|part|pt|chapter|ch|vol|volume)[\s.#]*(\d{1,3})\b""")
    private val year = Regex("""\b(19[3-9]\d|20[0-4]\d)\b""")
    private val trailingNumber = Regex("""^(.*\D)\s+(\d{1,3})$""")
    // beta48: every brace and bracket escaped. Android's regex engine (ICU) rejects a bare "}" that the JVM accepts,
    // so this object failed to load and the Library crashed on the phone while the tests passed.
    private val brackets = Regex("""\[[^\]]*\]|\{[^}]*\}|\([^)]*\)""")
    private val tags = Regex(
        """(?i)\b(2160p|1440p|1080p|1080i|720p|576p|480p|360p|4k|8k|uhd|fhd|hd|x264|x265|h\.?264|h\.?265|hevc|avc|av1|10bit|8bit|hdr|hdr10|dv|""" +
            """web[\s-]?dl|webrip|web|bluray|blu[\s-]?ray|brrip|bdrip|hdrip|dvdrip|dvd|hdtv|hdcam|camrip|ds4k|remux|proper|repack|extended|unrated|""" +
            """dual[\s-]?audio|multi|hindi|english|eng|tamil|telugu|bangla|bengali|dubbed|dub|studio|esub|esubs|subs?|aac|ac3|dd5\.?1|ddp5\.?1|atmos|yts|yify|rarbg)\b""")

    fun parse(fileName: String): Parsed {
        var name = fileName
        val dot = name.lastIndexOf('.')
        if (dot > 0 && name.length - dot in 2..5) name = name.substring(0, dot)
        name = name.replace(brackets, " ").replace(Regex("[._]+"), " ").replace(Regex("\\s+"), " ").trim()
        var season = 0
        var episode = 0
        var title = name
        val mark = seasonEpisode.find(name)?.also { season = it.groupValues[1].toInt(); episode = it.groupValues[2].toInt() }
            ?: crossEpisode.find(name)?.also { season = it.groupValues[1].toInt(); episode = it.groupValues[2].toInt() }
            ?: namedEpisode.find(name)?.also { episode = it.groupValues[1].toInt() }
        if (mark != null && mark.range.first > 0) title = name.substring(0, mark.range.first)
        else {
            tags.find(title)?.let { if (it.range.first > 0) title = title.substring(0, it.range.first) }
            year.find(title)?.let { if (it.range.first > 0) title = title.substring(0, it.range.first) }
            trailingNumber.find(title.trim().trimEnd('-', ':', ' '))?.let { title = it.groupValues[1]; episode = it.groupValues[2].toInt() }
        }
        title = title.trim().trimEnd('-', ':', '–', '—', ',', ' ').trim()
        return Parsed(title.ifBlank { name }, title.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim(), season, episode)
    }

    /** [items] (newest first) with similar names folded into groups, each where its newest video was. */
    fun <T> group(items: List<T>, name: (T) -> String): List<Entry<T>> {
        val parsed = items.map { it to parse(name(it)) }
        val buckets = parsed.groupBy { it.second.key }.filterKeys { it.length >= 2 }.filterValues { it.size >= 2 }
        val placed = HashSet<String>()
        val out = ArrayList<Entry<T>>()
        for ((item, p) in parsed) {
            val bucket = buckets[p.key]
            if (bucket == null) { out += Entry.Single(item); continue }
            if (!placed.add(p.key)) continue
            val ordered = bucket.sortedWith(compareBy({ it.second.season }, { it.second.episode }, { name(it.first).lowercase(Locale.ROOT) })).map { it.first }
            out += Entry.Group(bucket.first().second.title, ordered)
        }
        return out
    }
}
