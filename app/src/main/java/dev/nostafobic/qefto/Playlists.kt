package dev.nostafobic.qefto

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/** One item of a playlist or channel, as listed by yt-dlp's flat playlist mode. [preview]: a picture big enough for a row. */
@androidx.compose.runtime.Immutable
data class PlaylistEntry(val url: String, val title: String, val durationSec: Long, val thumbnail: String, val preview: String = thumbnail)

/** [stopped]: the list ends early, because the user stopped it or the site did ([trouble] says what happened). */
data class PlaylistDetails(val url: String, val title: String, val owner: String, val entries: List<PlaylistEntry>, val truncated: Boolean,
    val stopped: Boolean = false, val trouble: String = "")

/** Pure helpers for playlist and channel links (unit-tested). */
object Playlists {
    /** Most items QEFTO lists from one link, so huge channels stay quick. */
    const val LIMIT = 300

    /** 374 (the owner: "load first 50 first, and add a show more button"): how many rows the page shows, and adds at a time. */
    const val STEP = 50

    /**
     * 374: what yt-dlp prints for each item as it finds it: a mark, then the fields [entry] reads, as JSON. (youtubedl-android
     * hands over every line; the mark tells these from the rest.)
     */
    const val MARK = "[qefto] "
    const val LINE = MARK + "%(.{url,webpage_url,id,ie_key,title,duration,thumbnail,thumbnails,playlist_title,playlist_uploader,playlist_channel})j"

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
        return PlaylistDetails(source, json.optString("title").ifBlank { "Playlist" },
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
     */
    internal class Reading(private val source: String) {
        private val entries = LinkedHashMap<String, PlaylistEntry>()
        private var title = ""
        private var owner = ""

        /** Whether [line] brought a new item. */
        @Synchronized fun take(line: String): Boolean {
            if (!line.startsWith(MARK)) return false
            val e = runCatching { JSONObject(line.substring(MARK.length)) }.getOrNull() ?: return false
            if (title.isEmpty()) title = e.text("playlist_title")
            if (owner.isEmpty()) owner = e.text("playlist_uploader").ifBlank { e.text("playlist_channel") }
            val entry = entry(e) ?: return false
            return entries.putIfAbsent(entry.url, entry) == null
        }

        val size: Int @Synchronized get() = entries.size

        @Synchronized fun details(stopped: Boolean = false, trouble: String = "") = PlaylistDetails(source, title.ifBlank { "Playlist" }, owner,
            entries.values.take(LIMIT), entries.size > LIMIT, stopped, trouble)
    }
}
