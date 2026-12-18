package dev.nostafobic.qefto

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/** One item of a playlist or channel, as listed by yt-dlp's flat playlist mode. */
data class PlaylistEntry(val url: String, val title: String, val durationSec: Long, val thumbnail: String)

data class PlaylistDetails(val url: String, val title: String, val owner: String, val entries: List<PlaylistEntry>, val truncated: Boolean)

/** Pure helpers for playlist and channel links (unit-tested). */
object Playlists {
    /** Most items QEFTO lists from one link, so huge channels stay quick. */
    const val LIMIT = 300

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
                val link = listOf(e.optString("url"), e.optString("webpage_url")).firstOrNull { it.startsWith("http") }
                    ?: e.optString("id").takeIf { it.isNotBlank() && e.optString("ie_key").equals("Youtube", true) }
                        ?.let { "https://www.youtube.com/watch?v=$it" }
                    ?: continue
                val clean = normalizedLink(link) ?: continue
                val thumbs = e.optJSONArray("thumbnails")
                val thumb = e.optString("thumbnail").ifBlank { thumbs?.optJSONObject((thumbs.length() - 1).coerceAtLeast(0))?.optString("url").orEmpty() }
                entries += PlaylistEntry(clean, e.optString("title").ifBlank { "Untitled" }, e.optDouble("duration", 0.0).toLong(), thumb)
            }
        }
        add(json.optJSONArray("entries"))
        val distinct = entries.distinctBy { it.url }
        return PlaylistDetails(source, json.optString("title").ifBlank { "Playlist" },
            json.optString("uploader").ifBlank { json.optString("channel") }, distinct.take(LIMIT), distinct.size > LIMIT)
    }
}
