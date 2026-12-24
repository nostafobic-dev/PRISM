package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.tr
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/** One item of a playlist or channel, as listed by yt-dlp's flat playlist mode. [preview]: a picture big enough for a row. */
@androidx.compose.runtime.Immutable
data class PlaylistEntry(val url: String, val title: String, val durationSec: Long, val thumbnail: String, val preview: String = thumbnail)

/**
 * [stopped]: the list ends early, because the user stopped it or the site did ([trouble] says what happened). [next]
 * (375): the place in the site's list, from 1, where the reading goes on; 0 when the list is all here.
 */
data class PlaylistDetails(val url: String, val title: String, val owner: String, val entries: List<PlaylistEntry>, val truncated: Boolean,
    val stopped: Boolean = false, val trouble: String = "", val next: Int = if (truncated || stopped) entries.size + 1 else 0) {
    /** This list with [part], read from [next] on, at its end. An item in both (the site's list moved meanwhile) stays where it was. */
    fun followedBy(part: PlaylistDetails) = copy(entries = (entries + part.entries).distinctBy { it.url }, truncated = part.truncated,
        stopped = part.stopped, trouble = "", next = part.next)
}

/** Pure helpers for playlist and channel links (unit-tested). */
object Playlists {
    /** Most items Qefto reads from one link at a time; the next as many come when they're asked for (375). */
    const val LIMIT = 300

    /** 374 (the owner: "load first 50 first, and add a show more button"): how many rows the page shows, and adds at a time. */
    const val STEP = 50

    /**
     * 374: what yt-dlp prints for each item as it finds it: a mark, then the fields [entry] reads, as JSON. (youtubedl-android
     * hands over every line; the mark tells these from the rest.)
     */
    const val MARK = "[qefto] "
    const val LINE = MARK + "%(.{url,webpage_url,id,ie_key,title,duration,thumbnail,thumbnails,playlist_title,playlist_uploader,playlist_channel,playlist_index})j"

    private val channelRoot = Regex("^/(@[^/]+|channel/[^/]+|c/[^/]+|user/[^/]+)/?$")

    /** A bare YouTube channel link lists tabs, not videos; point it at the Videos tab. */
    fun normalize(url: String): String {
        val uri = runCatching { URI(url) }.getOrNull() ?: return url
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return url
        if (host == "youtube.com" && channelRoot.matches(uri.path.orEmpty())) return url.substringBefore('?').trimEnd('/') + "/videos"
        return url
    }

    /** True when a link is clearly a playlist or channel, so the Video tab can suggest the Playlist tab. */
    fun looksLikeList(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.").orEmpty()
        val path = uri.path.orEmpty()
        return host == "youtube.com" && (path == "/playlist" || channelRoot.matches(path) ||
            Regex("^/(@[^/]+|channel/[^/]+|c/[^/]+|user/[^/]+)/(videos|shorts|streams|playlists)/?$").matches(path))
    }

    /** Parses `yt-dlp --flat-playlist --dump-single-json`. Nested playlists (channel tabs) are flattened one level. */
    fun parse(source: String, json: JSONObject): PlaylistDetails {
        val entries = mutableListOf<PlaylistEntry>()
        fun add(array: JSONArray?) {
            for (i in 0 until (array?.length() ?: 0)) {
                val e = array!!.optJSONObject(i) ?: continue
                if (e.optString("_type") == "playlist" && e.has("entries")) { add(e.optJSONArray("entries")); continue }
                entries += entry(e) ?: continue
            }
        }
        add(json.optJSONArray("entries"))
        val distinct = entries.distinctBy { it.url }
        return PlaylistDetails(source, json.optString("title").ifBlank { tr("Playlist") },
            json.optString("uploader").ifBlank { json.optString("channel") }, distinct.take(LIMIT), distinct.size > LIMIT)
    }

    private fun entry(e: JSONObject): PlaylistEntry? {
        val link = listOf(e.text("url"), e.text("webpage_url")).firstOrNull { it.startsWith("http") }
            ?: e.text("id").takeIf { it.isNotBlank() && e.text("ie_key").equals("Youtube", true) }
                ?.let { "https://www.youtube.com/watch?v=$it" }
            ?: return null
        val clean = normalizedLink(link) ?: return null
        val thumbs = e.optJSONArray("thumbnails")
        val pictures = (0 until (thumbs?.length() ?: 0)).mapNotNull { thumbs!!.optJSONObject(it) }
        val thumb = e.text("thumbnail").ifBlank { pictures.lastOrNull()?.text("url").orEmpty() }
        // A row's picture is 72 dp wide: the smallest one that fills it on a sharp screen, not the largest there is.
        val row = pictures.filter { it.optInt("width") >= ROW_PIXELS }.minByOrNull { it.optInt("width") }?.text("url").orEmpty()
        return PlaylistEntry(clean, e.text("title").ifBlank { "Untitled" }, e.optDouble("duration", 0.0).takeIf { it.isFinite() }?.toLong() ?: 0L,
            thumb, row.ifBlank { thumb })
    }

    /** [key] as text; "" where it's missing or null (Android's own would say "null"). */
    private fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key)

    private const val ROW_PIXELS = 240

    /**
     * 374: a list being read, a [LINE] at a time as yt-dlp finds each item (about 30 to a page), so the first ones show
     * after a second or two and not after all [LIMIT]. Lines come on one thread, [details] may be asked for from another.
     * 375: it starts [from] a place in the site's list, and one place more than [LIMIT] is asked for ([places]), so it's
     * known whether the list goes on. Places are the site's own: a video that's in the list twice takes two.
     */
    internal class Reading(private val source: String, private val from: Int = 1) {
        private val entries = LinkedHashMap<String, PlaylistEntry>()
        /** The last place read. */
        private var last = from - 1
        private var title = ""
        private var owner = ""

        /** Whether [line] brought a new item. */
        @Synchronized fun take(line: String): Boolean {
            if (!line.startsWith(MARK)) return false
            val e = runCatching { JSONObject(line.substring(MARK.length)) }.getOrNull() ?: return false
            if (title.isEmpty()) title = e.text("playlist_title")
            if (owner.isEmpty()) owner = e.text("playlist_uploader").ifBlank { e.text("playlist_channel") }
            last = maxOf(last, e.optInt("playlist_index").takeIf { it > 0 } ?: (last + 1))
            val entry = entry(e) ?: return false
            return entries.putIfAbsent(entry.url, entry) == null
        }

        val size: Int @Synchronized get() = entries.size

        @Synchronized fun details(stopped: Boolean = false, trouble: String = ""): PlaylistDetails {
            val goesOn = last >= from + LIMIT
            return PlaylistDetails(source, title.ifBlank { tr("Playlist") }, owner, if (goesOn) entries.values.take(LIMIT) else entries.values.toList(), goesOn, stopped, trouble,
                next = if (goesOn) from + LIMIT else if (stopped) last + 1 else 0)
        }
    }

    /** The places to ask yt-dlp for (`--playlist-items`): [LIMIT] of them [from] one on, and one more ([Reading]). */
    fun places(from: Int) = "$from:${from + LIMIT}"
}
