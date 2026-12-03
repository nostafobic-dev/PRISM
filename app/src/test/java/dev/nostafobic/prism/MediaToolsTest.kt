package dev.nostafobic.prism

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tools tab: command building, naming, compression math, subtitle text edits. */
class MediaToolsTest {
    private val video = MediaProbe(true, true, 120_000, sampleRate = 44_100, width = 1920, height = 1080, audioCodec = "aac", videoCodec = "h264")
    private val song = MediaProbe(false, true, 200_000, coverStream = 1, sampleRate = 48_000, audioCodec = "mp3")
    private val silent = MediaProbe(true, false, 30_000, width = 1280, height = 720)
    private fun args(spec: ToolSpec, probe: MediaProbe = video, ext: String = MediaTools.extension(spec, probe, "mp4"), extra: String? = null) =
        MediaTools.args(spec, probe, "mov", "in", "out.$ext", ext, extra, "/fonts")
    private fun after(list: List<String>, flag: String) = list[list.indexOf(flag) + 1]

    @Test fun fastTrimCopiesStreamsAndSeeksBeforeInput() {
        val a = args(ToolSpec.Trim(5_000, 12_500, exact = false))
        assertTrue(a.indexOf("-ss") < a.indexOf("-i"))
        assertEquals("5.000", after(a, "-ss")); assertEquals("7.500", after(a, "-t"))
        assertEquals("copy", after(a, "-c"))
        assertEquals("mp4", MediaTools.extension(ToolSpec.Trim(0, 1, false), video, "mov"))
    }

    @Test fun exactTrimReencodesVideo() {
        val a = args(ToolSpec.Trim(5_000, 6_000, exact = true))
        assertEquals("libx264", after(a, "-c:v"))
    }

    @Test fun trimRejectsBadRanges() {
        assertThrows(ConvertProblem.Failed::class.java) { args(ToolSpec.Trim(5_000, 5_000, false)) }
        assertThrows(ConvertProblem.Failed::class.java) { args(ToolSpec.Trim(200_000, 300_000, false)) }
    }

    @Test fun cutJoinsBothSidesWithConcat() {
        val a = args(ToolSpec.Cut(10_000, 20_000))
        val graph = after(a, "-filter_complex")
        assertTrue("trim=end=10.000" in graph && "trim=start=20.000" in graph && "concat=n=2:v=1:a=1[v][a]" in graph)
        val audio = args(ToolSpec.Cut(10_000, 20_000), song, "mp3")
        assertTrue("concat=n=2:v=0:a=1[a]" in after(audio, "-filter_complex"))
        assertEquals("libmp3lame", after(audio, "-c:a"))
    }

    @Test fun cutAtTheEdgesBecomesATrim() {
        val start = args(ToolSpec.Cut(0, 20_000))
        assertEquals("20.000", after(start, "-ss"))
        val end = args(ToolSpec.Cut(100_000, 120_000))
        assertEquals("100.000", after(end, "-t"))
    }

    @Test fun extractAudioCopiesIntoMatchingContainer() {
        assertEquals("m4a", MediaTools.extension(ToolSpec.ExtractAudio("copy"), video, "mp4"))
        assertEquals("mp3", MediaTools.extension(ToolSpec.ExtractAudio("copy"), song, "mp3"))
        assertEquals("copy", after(args(ToolSpec.ExtractAudio("copy")), "-c:a"))
        assertThrows(ConvertProblem.NoAudio::class.java) { args(ToolSpec.ExtractAudio("mp3"), silent) }
    }

    @Test fun frameAndGif() {
        val frame = args(ToolSpec.Frame(3_000, png = false))
        assertEquals("1", after(frame, "-frames:v")); assertEquals("jpg", MediaTools.extension(ToolSpec.Frame(0, false), video, "mp4"))
        val gif = args(ToolSpec.Gif(1_000, 60_000, 2000, 60))
        assertEquals("20.000", after(gif, "-t"))
        assertTrue("fps=30,scale=960:-2" in after(gif, "-filter_complex"))
        assertTrue("palettegen" in after(gif, "-filter_complex"))
        assertThrows(ConvertProblem.NeedsVideo::class.java) { args(ToolSpec.Gif(0, 1000, 480, 12), song, "gif") }
    }

    @Test fun compressionFitsTheTarget() {
        val plan = MediaTools.compressPlan(25, video)
        val totalBytes = (plan.videoKbps + plan.audioKbps) * 1000L / 8 * 120
        assertTrue(totalBytes <= 25L * 1024 * 1024)
        assertTrue(totalBytes > 20L * 1024 * 1024)
        assertEquals(720, plan.maxHeight)
        assertThrows(ConvertProblem.Failed::class.java) { MediaTools.compressPlan(1, video) }
        val a = args(ToolSpec.Compress(25))
        assertEquals("${plan.videoKbps}k", after(a, "-b:v"))
        assertTrue(after(a, "-vf").startsWith("scale=-2:min(ih\\,720)"))
    }

    @Test fun audioEffectsChainInOrder() {
        val chain = MediaTools.audioFilters(ToolSpec.AudioFx(normalize = true, speed = 1.25f, semitones = 12, gainDb = 3f, trimSilence = true), 44_100)
        val parts = chain.split(",")
        assertTrue(parts[0].startsWith("silenceremove"))
        assertEquals("asetrate=88200", parts[1])
        assertTrue(chain.indexOf("atempo=1.250") < chain.indexOf("volume=3.0dB"))
        assertTrue(chain.endsWith("loudnorm=I=-16:TP=-1.5:LRA=11"))
        val withVideo = args(ToolSpec.AudioFx(false, 1f, 0, 2f, false))
        assertEquals("copy", after(withVideo, "-c:v"))
        val faster = args(ToolSpec.AudioFx(false, 2f, 0, 0f, false))
        assertEquals("setpts=PTS/2.0", after(faster, "-filter:v"))
        assertEquals(60_000, MediaTools.outputDuration(ToolSpec.AudioFx(false, 2f, 0, 0f, false), video))
    }

    @Test fun metadataTagsAndCoverOnlyForAudio() {
        val a = args(ToolSpec.Metadata("Song", "Artist", null, "2026", "", replaceCover = true, removeCover = false), song, "mp3", "cover.jpg")
        assertTrue(a.containsAll(listOf("title=Song", "artist=Artist", "date=2026", "genre=")))
        assertFalse(a.any { it.startsWith("album=") })
        assertTrue("attached_pic" in a && "cover.jpg" in a)
        val v = args(ToolSpec.Metadata("Clip", null, null, null, null, replaceCover = true, removeCover = false), video, "mp4", "cover.jpg")
        assertFalse("cover.jpg" in v)
        val removed = args(ToolSpec.Metadata(null, null, null, null, null, false, removeCover = true), song, "mp3")
        assertEquals("0:a", after(removed, "-map"))
    }

    @Test fun softSubtitlesAddATrackBurnUsesLibass() {
        val soft = args(ToolSpec.AddSubtitles(false, "eng"), video.copy(subtitleStreams = 1), "mp4", "extra.srt")
        assertEquals("mov_text", after(soft, "-c:s:1"))
        assertEquals("language=eng", after(soft, "-metadata:s:s:1"))
        val burn = args(ToolSpec.AddSubtitles(true, ""), video, "mp4", "extra.srt")
        assertTrue(after(burn, "-vf").startsWith("subtitles=filename=extra.srt:fontsdir=/fonts:force_style="))
        assertThrows(ConvertProblem.NeedsVideo::class.java) { args(ToolSpec.AddSubtitles(false, ""), song, "mp3", "x.srt") }
    }

    @Test fun specsSurviveTheIntent() {
        listOf(ToolSpec.Trim(1, 2, true), ToolSpec.Cut(3, 4), ToolSpec.ExtractAudio("copy"), ToolSpec.Frame(5, true),
            ToolSpec.Gif(1, 2, 480, 12), ToolSpec.Compress(50), ToolSpec.AudioFx(true, 1.5f, -2, -3f, true),
            ToolSpec.Metadata("a", null, "", null, null, true, false), ToolSpec.AddSubtitles(true, "ben"), ToolSpec.ShiftSubtitles(-1500))
            .forEach { assertEquals(it, ToolSpec.read(it.json())) }
    }

    @Test fun subtitlesShiftAndConvert() {
        val srt = "1\n00:00:01,000 --> 00:00:02,500\nHi\n"
        assertEquals("1\n00:00:02,500 --> 00:00:04,000\nHi\n", SubtitleText.shift(srt, 1_500))
        assertEquals("1\n00:00:00,000 --> 00:00:00,500\nHi\n", SubtitleText.shift(srt, -2_000))
        assertTrue("00:00:01.500 --> 00:00:03.000" in SubtitleText.shift("WEBVTT\n\n00:00:01.000 --> 00:00:02.500\nHi", 500))
        val back = SubtitleText.toSrt("WEBVTT\n\n00:01.000 --> 00:02.500 align:start\nHello\n\n00:00:03.000 --> 00:00:04.000\nAgain\n")
        assertEquals("1\n00:00:01,000 --> 00:00:02,500\nHello\n\n2\n00:00:03,000 --> 00:00:04,000\nAgain\n", back)
    }
}
