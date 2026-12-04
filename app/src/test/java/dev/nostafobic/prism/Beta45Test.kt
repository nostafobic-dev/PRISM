package dev.nostafobic.prism

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * beta45: the owner's 156-minute MKV knew its length but the player couldn't use its index, and the fix (FFmpeg)
 * failed on the phone. The player now searches such MKVs by time. Sample: nocues.mkv (20 minutes, length written,
 * no index, made with mkvmerge --no-cues).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Beta45Test {
    private fun sample(name: String) = File(javaClass.getResource("/media/$name")!!.toURI())

    /** Reads [file] with [factory]'s MKV reader the way the player does: to its seek map, then jumps to [targetsUs]. */
    private class Drive(private val file: File, factory: ExtractorsFactory) {
        private val uri = Uri.fromFile(file)
        val extractor: Extractor = factory.createExtractors(uri, emptyMap()).first { e ->
            FileDataSource().let { s -> try { e.sniff(DefaultExtractorInput(s, 0, s.open(DataSpec(uri)))) } finally { s.close() } }
        }
        var map: SeekMap? = null
        val samples = ArrayList<Long>()
        private var position = 0L
        private val holder = PositionHolder()

        init {
            extractor.init(object : ExtractorOutput {
                override fun track(id: Int, type: Int): TrackOutput = object : TrackOutput {
                    private val scratch = ByteArray(64 * 1024)
                    override fun format(format: Format) {}
                    override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int) = input.read(scratch, 0, minOf(length, scratch.size))
                    override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) { data.skipBytes(length) }
                    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
                        if (type == C.TRACK_TYPE_VIDEO) samples += timeUs
                    }
                }
                override fun endTracks() {}
                override fun seekMap(seekMap: SeekMap) { map = seekMap }
            })
            readUntil { map != null }
        }

        /** Jumps like the player: to the seek map's point for [timeUs], then reads to the first video frame. */
        fun jump(timeUs: Long): Long {
            val point = map!!.getSeekPoints(timeUs).first
            extractor.seek(point.position, timeUs)
            position = point.position
            samples.clear()
            readUntil { samples.isNotEmpty() }
            return samples.first()
        }

        private fun readUntil(done: () -> Boolean) {
            var guard = 0
            while (!done() && guard++ < 10_000) {
                val s = FileDataSource()
                try {
                    val length = s.open(DataSpec.Builder().setUri(uri).setPosition(position).build())
                    val input = DefaultExtractorInput(s, position, position + length)
                    var result = Extractor.RESULT_CONTINUE
                    while (result == Extractor.RESULT_CONTINUE && !done()) result = extractor.read(input, holder)
                    if (result == Extractor.RESULT_SEEK) position = holder.position
                    else if (result == Extractor.RESULT_END_OF_INPUT) return
                } finally { s.close() }
            }
        }
    }

    @Test fun mediasOwnReaderCanNotJumpInIt() {
        // What the owner saw: the length is known, jumping is off.
        val plain = Drive(sample("nocues.mkv"), DefaultExtractorsFactory())
        assertFalse(plain.map!!.isSeekable)
        assertEquals(1200L, plain.map!!.durationUs / 1_000_000)
    }

    @Test(timeout = 60_000) fun prismsReaderJumpsToTheMomentAsked() {
        val drive = Drive(sample("nocues.mkv"), PrismExtractors())
        assertTrue(drive.map!!.isSeekable)
        assertTrue((drive.extractor as SeekingMatroskaExtractor).searching)
        for (seconds in listOf(10L, 300L, 721L, 1100L, 1195L)) {
            val landed = drive.jump(seconds * 1_000_000) / 1_000_000.0
            // Frames start at a keyframe (every 5 s here) at or a little before the moment; the player skips to it.
            assertTrue("asked ${seconds}s, landed ${landed}s", landed <= seconds + 0.5 && landed >= seconds - 8)
        }
        // And back to the start.
        assertTrue(drive.jump(0) < 1_000_000)
    }

    @Test(timeout = 60_000) fun mkvsWithAnIndexAreReadAsBefore() {
        val drive = Drive(sample("indexed.mkv"), PrismExtractors())
        assertTrue(drive.map!!.isSeekable)
        assertFalse("its own index is used", (drive.extractor as SeekingMatroskaExtractor).searching)
        assertNotNull(drive.jump(3_000_000))
    }

    @Test fun anMkvWithoutALengthStaysAsItWas() {
        // Nothing to search against: the player plays it, the note and Fix stay.
        val drive = Drive(sample("piped.mkv"), PrismExtractors())
        assertFalse(drive.map!!.isSeekable)
        assertEquals(false, MediaIndex.seekable(sample("piped.mkv")))
        assertEquals(true, MediaIndex.seekable(sample("nocues.mkv")))
    }

    @Test fun clusterMarksInsideVideoDataAreNotTakenForClusters() {
        // The four ID bytes alone, with no valid size and timestamp after them, aren't a cluster.
        val noise = ByteArray(200) { 0x55 }.also { it[40] = 0x1F; it[41] = 0x43; it[42] = 0xB6.toByte(); it[43] = 0x75; it[44] = 0x00 }
        assertEquals(null, SeekingMatroskaExtractor.findCluster(noise, noise.size))
        val real = ByteArray(200) { 0x55 }.also { b ->
            // Cluster ID, an 8-byte size (01 …), then the timestamp element: E7, size 2, value 300.
            listOf(0x1F, 0x43, 0xB6, 0x75, 0x01, 0, 0, 0, 0, 0, 0, 0x10, 0xE7, 0x82, 0x01, 0x2C).forEachIndexed { k, v -> b[60 + k] = v.toByte() }
        }
        val hit = SeekingMatroskaExtractor.findCluster(real, real.size)!!
        assertEquals(60, hit.offset)
        assertEquals(300L, hit.ticks)
    }

    @Test fun fixTriesThreeWaysAndLogsWithoutNames() {
        val input = File("/storage/emulated/0/Movies/My Film 2024.mkv")
        val attempts = MediaIndex.remuxAttempts(input.path, "/storage/emulated/0/Movies/.prism-index-1.mkv")
        assertEquals(3, attempts.size)
        assertTrue("every way only copies", attempts.all { it.containsAll(listOf("-c", "copy")) && it.none { a -> a.startsWith("libx") } })
        val text = MediaIndex.redact("${input.path}: Invalid data found when processing input\n[matroska @ 0x7f] My Film 2024: bad cluster", input)
        assertFalse(text, text.contains("My Film"))
        assertFalse(text, text.contains("/storage"))
        assertTrue(text, text.contains("Invalid data found when processing input"))
    }

    @Test fun eachWayOfFixingWorks() {
        val ffmpeg = listOf("/usr/bin/ffmpeg", "/usr/local/bin/ffmpeg").map(::File).firstOrNull { it.canExecute() }
        org.junit.Assume.assumeTrue("FFmpeg isn't installed here", ffmpeg != null)
        val dir = kotlin.io.path.createTempDirectory("prism-fix").toFile()
        try {
            for ((way, arguments) in MediaIndex.remuxAttempts(sample("piped.mkv").path, File(dir, "out.mkv").path).withIndex()) {
                File(dir, "out.mkv").delete()
                val process = ProcessBuilder(listOf(ffmpeg!!.path) + arguments).redirectErrorStream(true).start()
                process.inputStream.readBytes()
                assertEquals("way ${way + 1}", 0, process.waitFor())
                assertEquals("way ${way + 1}", true, MediaIndex.seekable(File(dir, "out.mkv")))
            }
        } finally { dir.deleteRecursively() }
    }
}
