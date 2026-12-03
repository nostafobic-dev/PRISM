package dev.nostafobic.prism

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Audit F-04: converter command building, detection, storage and state. */
class ConvertCommandTest {
    private val video = MediaProbe(hasVideo = true, hasAudio = true, durationMs = 60_000, audioStreams = 2, subtitleStreams = 1)
    private val audioOnly = MediaProbe(hasVideo = false, hasAudio = true, durationMs = 60_000, coverStream = 1)
    private val silent = MediaProbe(hasVideo = true, hasAudio = false, durationMs = 60_000)
    private fun args(probe: MediaProbe, format: String, input: String = "mov", bitrate: String = "", height: Int = 0) =
        ConvertCommand.args(probe, input, "in", "out.$format", format, bitrate, height)

    @Test fun audioOnlySourceCannotBecomeVideo() {
        assertThrows(ConvertProblem.NeedsVideo::class.java) { args(audioOnly, "mp4") }
        assertThrows(ConvertProblem.NeedsVideo::class.java) { args(audioOnly, "mkv") }
    }

    @Test fun silentSourceCannotBecomeAudio() {
        assertThrows(ConvertProblem.NoAudio::class.java) { args(silent, "mp3") }
    }

    @Test fun silentVideoStillConvertsToVideo() {
        val a = args(silent, "mp4")
        assertTrue(a.containsAll(listOf("0:v:0", "0:a?")))
    }

    @Test fun mkvKeepsEveryAudioAndSubtitleTrackMp4DropsSubtitles() {
        val mkv = args(video, "mkv", input = "matroska")
        assertTrue(mkv.joinToString(" ").contains("-map 0:a? -map 0:s? -c:s copy"))
        val mp4 = args(video, "mp4")
        assertTrue("0:a?" in mp4)
        assertFalse("0:s?" in mp4)
        assertTrue("+faststart" in mp4)
    }

    @Test fun qualitySettingsAreApplied() {
        val mp3 = args(audioOnly, "mp3", bitrate = "320")
        assertEquals("320k", mp3[mp3.indexOf("-b:a") + 1])
        val mp4 = args(video, "mp4", height = 720)
        assertEquals("20", mp4[mp4.indexOf("-crf") + 1])
        assertTrue(mp4[mp4.indexOf("-vf") + 1].startsWith("scale=-2:min(ih\\,720),"))
        val opus = args(audioOnly, "opus", bitrate = "320")
        assertEquals("256k", opus[opus.indexOf("-b:a") + 1])
    }

    @Test fun coverArtIsKeptWhereTheContainerSupportsIt() {
        assertTrue("attached_pic" in args(audioOnly, "mp3"))
        assertTrue("-vn" in args(audioOnly, "wav"))
        assertTrue("-vn" in args(video, "m4a"))
    }

    @Test fun inputIsForcedAndRestrictedToLocalFiles() {
        val a = args(video, "mp4", input = "mpegts")
        assertEquals("mpegts", a[a.indexOf("-f") + 1])
        assertEquals("file,pipe", a[a.indexOf("-protocol_whitelist") + 1])
        assertTrue(a.containsAll(listOf("-progress", "pipe:1")))
    }

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
    private fun ascii(text: String, size: Int = 16) = text.toByteArray().copyOf(size)

    @Test fun detectsWiderContainerSet() {
        assertEquals("mov", ConvertCommand.detectInputFormat(bytes(0, 0, 0, 0x20) + ascii("ftypisom")))
        assertEquals("matroska", ConvertCommand.detectInputFormat(bytes(0x1A, 0x45, 0xDF, 0xA3, 1)))
        assertEquals("wav", ConvertCommand.detectInputFormat(ascii("RIFF\u0000\u0000\u0000\u0000WAVE")))
        assertEquals("avi", ConvertCommand.detectInputFormat(ascii("RIFF\u0000\u0000\u0000\u0000AVI ")))
        assertEquals("aiff", ConvertCommand.detectInputFormat(ascii("FORM\u0000\u0000\u0000\u0000AIFF")))
        assertEquals("flv", ConvertCommand.detectInputFormat(ascii("FLV\u0001")))
        assertEquals("amr", ConvertCommand.detectInputFormat(ascii("#!AMR\n")))
        assertEquals("asf", ConvertCommand.detectInputFormat(bytes(0x30, 0x26, 0xB2, 0x75, 0x8E, 0x66, 0xCF, 0x11, 0)))
        val ts = ByteArray(376).also { it[0] = 0x47; it[188] = 0x47 }
        assertEquals("mpegts", ConvertCommand.detectInputFormat(ts))
        assertEquals("mpeg", ConvertCommand.detectInputFormat(bytes(0, 0, 1, 0xBA, 0x44)))
        assertEquals("mp3", ConvertCommand.detectInputFormat(ascii("ID3\u0004")))
        assertEquals("mp3", ConvertCommand.detectInputFormat(bytes(0, 0, 0, 0, 0xFF, 0xFB, 0x90, 0x64)))
        assertEquals("aac", ConvertCommand.detectInputFormat(bytes(0xFF, 0xF1, 0x50, 0x80)))
        assertEquals("ogg", ConvertCommand.detectInputFormat(ascii("OggS")))
        assertEquals("flac", ConvertCommand.detectInputFormat(ascii("fLaC")))
        assertNull(ConvertCommand.detectInputFormat(ascii("%PDF-1.7")))
        assertNull(ConvertCommand.detectInputFormat(ByteArray(0)))
    }

    @Test fun freeSpaceCheckNeedsTwiceTheSourcePlusHeadroom() {
        val source = 500L * 1024 * 1024
        ConvertCommand.checkSpace(source, ConvertCommand.requiredSpace(source))
        assertThrows(ConvertProblem.LowStorage::class.java) { ConvertCommand.checkSpace(source, source) }
    }

    @Test fun progressIsReadFromMicroseconds() {
        assertEquals(0.5f, ConvertCommand.progress("out_time_us=30000000", 60_000)!!, 0.001f)
        assertNull(ConvertCommand.progress("frame=10", 60_000))
        assertNull(ConvertCommand.progress("out_time_us=1", 0))
    }

    @Test fun ffprobeCoverArtIsNotVideo() {
        val probe = MediaProbe.fromFfprobe("""{"streams":[{"index":0,"codec_type":"audio"},
            {"index":1,"codec_type":"video","disposition":{"attached_pic":1}}],"format":{"duration":"12.5"}}""")
        assertFalse(probe.hasVideo); assertTrue(probe.hasAudio); assertEquals(1, probe.coverStream); assertEquals(12_500, probe.durationMs)
    }

    @Test fun failureKeepsLastEightLines() {
        assertEquals((3..10).joinToString("\n") { "line $it" }, ConvertCommand.failureText((1..10).map { "line $it" } + ""))
    }

    @Test fun batchStateRecordsEveryResultAndCancelResetsBusy() {
        var state = ConvertState(true, "mp3", listOf(ConvertItem("a"), ConvertItem("b"), ConvertItem("c")))
        state = state.update(0) { it.copy(result = ConvertResult.Done) }
        state = state.update(1) { it.copy(result = ConvertResult.Failed, message = "No audio") }
        state = state.update(2) { it.copy(result = ConvertResult.Converting) }
        val stopped = state.stopped()
        assertFalse(stopped.running)
        assertEquals(listOf(ConvertResult.Done, ConvertResult.Failed, ConvertResult.Cancelled), stopped.items.map { it.result })
        assertEquals(stopped, stopped.stopped())
        assertEquals("Cancelled · 1 of 3 converted", stopped.summary)
    }
}
