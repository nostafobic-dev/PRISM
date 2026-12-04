package dev.nostafobic.prism

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** beta37: the in-process YouTube reader's rules and the files it hands to the Download screen and to yt-dlp. */
class FastYouTubeTest {
    @Test fun readsSingleVideosOnly() {
        for (url in listOf("https://www.youtube.com/watch?v=dQw4w9WgXcQ", "https://youtu.be/dQw4w9WgXcQ", "https://m.youtube.com/watch?v=abc&t=10",
            "https://www.youtube.com/shorts/abcDEF123", "https://music.youtube.com/watch?v=abc", "https://www.youtube.com/embed/abc"))
            assertTrue(url, FastYouTube.handles(url))
        for (url in listOf("https://www.youtube.com/playlist?list=PL123", "https://www.youtube.com/@channel", "https://www.youtube.com/watch?list=PL1",
            "https://vimeo.com/123", "https://youtu.be/", "https://evil.example/watch?v=abc", "not a link"))
            assertFalse(url, FastYouTube.handles(url))
    }

    @Test fun subtitlesBecomeWebVtt() {
        assertEquals("https://www.youtube.com/api/timedtext?v=x&lang=en&fmt=vtt", FastYouTube.asVtt("https://www.youtube.com/api/timedtext?v=x&lang=en&fmt=ttml", "ttml"))
        assertEquals("https://www.youtube.com/api/timedtext?v=x&lang=en&fmt=vtt", FastYouTube.asVtt("https://www.youtube.com/api/timedtext?v=x&lang=en", "ttml"))
        assertEquals("https://x.test/a.vtt", FastYouTube.asVtt("https://x.test/a.vtt", "vtt"))
        assertNull(FastYouTube.asVtt("https://x.test/a.ttml", "ttml"))
    }

    @Test fun knowsWhichAddressKindTheLinksAreTiedTo() {
        assertEquals(6, FastYouTube.ipVersion("https://rr1.googlevideo.com/videoplayback?expire=1&ip=2a01%3A4f8%3A%3A1&itag=18"))
        assertEquals(4, FastYouTube.ipVersion("https://rr1.googlevideo.com/videoplayback?ip=203.0.113.7&itag=18"))
        assertEquals(0, FastYouTube.ipVersion("https://rr1.googlevideo.com/videoplayback?itag=18"))
    }

    private val video = FastYouTube.Video("abc", "A song", "Someone", 213, "https://i.ytimg.com/hq.jpg",
        listOf(FastYouTube.Thumb("https://i.ytimg.com/hq.jpg", 480, 360)),
        listOf(
            FastYouTube.Track("137", "https://rr.googlevideo.com/v?c=WEB&itag=137", "mp4", "avc1.640028", "none", 1920, 1080, 30, 4200.0, 90_000_000),
            FastYouTube.Track("248", "https://rr.googlevideo.com/v?c=WEB&itag=248", "webm", "vp09.00.40.08", "none", 1920, 1080, 30, 2900.0),
            FastYouTube.Track("140", "https://rr.googlevideo.com/v?c=WEB&itag=140", "m4a", "none", "mp4a.40.2", kbps = 128.0, language = "en"),
            FastYouTube.Track("140-de", "https://rr.googlevideo.com/v?c=WEB&itag=140&xtags=de", "m4a", "none", "mp4a.40.2", kbps = 128.0, language = "de"),
        ),
        listOf(FastYouTube.Caption("en", "English", "https://www.youtube.com/api/timedtext?lang=en&fmt=vtt", "vtt", false),
            FastYouTube.Caption("en", "English (auto)", "https://www.youtube.com/api/timedtext?lang=en&kind=asr&fmt=vtt", "vtt", true)))

    @Test fun detailsMatchWhatYtDlpWouldGive() {
        val m = FastYouTube.details("https://youtu.be/abc", video)
        assertEquals("A song", m.title); assertEquals("Someone", m.creator); assertEquals(213L, m.duration)
        assertTrue(m.hasVideo); assertEquals(listOf(1080), m.heights); assertEquals(listOf("en", "de"), m.languages)
        assertEquals(listOf("manual:en", "auto:en"), m.captions.map { it.key })
        assertEquals("vtt", m.captions.first().ext)
    }

    @Test fun infoFileIsOneYtDlpCanDownloadFrom() {
        val j = JSONObject(FastYouTube.infoJson("https://youtu.be/abc", video))
        assertEquals("video", j.getString("_type")); assertEquals("abc", j.getString("id")); assertEquals("youtube", j.getString("extractor"))
        assertEquals("https://www.youtube.com/watch?v=abc", j.getString("webpage_url"))
        val formats = j.getJSONArray("formats")
        assertEquals(4, formats.length())
        val hd = formats.getJSONObject(0)
        assertEquals("137", hd.getString("format_id")); assertEquals("avc1.640028", hd.getString("vcodec")); assertEquals("none", hd.getString("acodec"))
        assertEquals(1080, hd.getInt("height")); assertEquals(90_000_000L, hd.getLong("filesize")); assertEquals("https", hd.getString("protocol"))
        assertEquals(10L shl 20, hd.getJSONObject("downloader_options").getLong("http_chunk_size"))
        // Web streams carry a browser's identity and YouTube as the referrer.
        assertEquals("https://www.youtube.com/", hd.getJSONObject("http_headers").getString("Referer"))
        val german = formats.getJSONObject(3)
        assertEquals("de", german.getString("language")); assertEquals(128.0, german.getDouble("abr"), 0.01); assertEquals("none", german.getString("vcodec"))
    }
}
