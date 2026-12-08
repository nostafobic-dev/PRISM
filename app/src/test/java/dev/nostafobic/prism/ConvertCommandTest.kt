package dev.nostafobic.prism

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Audit F-04: what's left of the converter (the browser converter went in beta10): file-type detection, FFmpeg progress and errors, and ffprobe. */
class ConvertCommandTest {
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
}
