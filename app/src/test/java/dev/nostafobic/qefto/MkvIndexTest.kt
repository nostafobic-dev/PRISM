package dev.nostafobic.qefto

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** 2.1.1 (N-392): an MKV's own index, found where Media3 doesn't look; how many places in the file a jump needs ([FilmPlayerTest] plays them). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class MkvIndexTest {
    @Before fun fresh() = SeekingMatroskaExtractor.forget()
    private fun sample(name: String) = File(javaClass.getResource("/player/$name")!!.toURI())

    /** Reads [file] as the player does: to its map of jumps, then from where a jump begins. */
    private class Reading(private val file: File) {
        private val uri = Uri.fromFile(file)
        val extractor: Extractor = QeftoExtractors().createExtractors(uri, emptyMap()).first { e ->
            FileDataSource().let { s -> try { e.sniff(DefaultExtractorInput(s, 0, s.open(DataSpec(uri)))) } finally { s.close() } }
        }
        var map: SeekMap? = null
        /** Pictures read: the time, and whether it's a whole one. */
        val pictures = ArrayList<Pair<Long, Boolean>>()
        /** The places the file was opened at: each is a new request when it's in the cloud. */
        val places = ArrayList<Long>()

        init {
            extractor.init(object : ExtractorOutput {
                override fun track(id: Int, type: Int): TrackOutput = object : TrackOutput {
                    private val scratch = ByteArray(64 * 1024)
                    override fun format(format: Format) {}
                    override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int) = input.read(scratch, 0, minOf(length, scratch.size))
                    override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) { data.skipBytes(length) }
                    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
                        if (type == C.TRACK_TYPE_VIDEO) pictures += timeUs / 1000 to (flags and C.BUFFER_FLAG_KEY_FRAME != 0)
                    }
                }
                override fun endTracks() {}
                override fun seekMap(seekMap: SeekMap) { map = seekMap }
            })
            read(0) { map != null }
        }

        private fun read(from: Long, until: () -> Boolean) {
            var at = from; val holder = PositionHolder()
            while (!until()) {
                places += at
                val source = FileDataSource()
                try {
                    val rest = source.open(DataSpec.Builder().setUri(uri).setPosition(at).build())
                    val input = DefaultExtractorInput(source, at, at + rest)
                    var result = Extractor.RESULT_CONTINUE
                    while (result == Extractor.RESULT_CONTINUE && !until()) result = extractor.read(input, holder)
                    if (result == Extractor.RESULT_SEEK) at = holder.position
                    if (result == Extractor.RESULT_END_OF_INPUT) return
                } finally { source.close() }
            }
        }

        /** Jumps to [ms]; the first whole picture read there (a cluster can begin a few pictures before it). */
        fun jump(ms: Long): Long {
            pictures.clear(); places.clear()
            val place = map!!.getSeekPoints(ms * 1000).first.position
            extractor.seek(place, ms * 1000)
            read(place) { pictures.any { it.second } }
            return pictures.first { it.second }.first
        }
        val searching get() = (extractor as SeekingMatroskaExtractor).searching
    }

    private fun straight(name: String, looks: Int) {
        val film = Reading(sample(name))
        assertTrue(film.map!!.isSeekable); assertEquals(90_000_000L, film.map!!.durationUs)
        assertFalse("no searching by time", film.searching)
        assertEquals("$name: the head, then what was looked at", looks, film.places.size)
        for ((asked, whole) in listOf(47_000L to 40_000L, 9_900L to 0L, 80_000L to 80_000L, 31_000L to 30_000L)) {
            assertEquals("$name: $asked", whole, film.jump(asked))
            assertEquals("$name: one place each", 1, film.places.size)
        }
        // Opened again (Continue watching): what was found is known.
        assertEquals(1, Reading(sample(name)).places.size)
    }
    @Test fun throughTheSecondTable() = straight("film-second.mkv", 3)
    @Test fun atTheEndOfTheFile() = straight("film-unnamed.mkv", 2)

    @Test fun withoutAnIndexAJumpBeginsAtAWholePicture() {
        val film = Reading(sample("film-none.mkv"))
        assertTrue(film.searching)
        for ((asked, whole) in listOf(47_000L to 40_000L, 58_000L to 50_000L, 12_000L to 10_000L, 89_000L to 80_000L)) {
            assertEquals("$asked", whole, film.jump(asked))
        }
        assertEquals(0L, film.jump(4_000))
    }

    private fun number(value: Long, bytes: Int) = ByteArray(bytes) { (value shr (8 * (bytes - 1 - it))).toByte() }
    private fun element(id: Int, inside: ByteArray): ByteArray {
        val name = number(id.toLong() and 0xFFFFFFFFL, if (id ushr 24 != 0) 4 else if (id ushr 8 != 0) 2 else 1)
        return name + number(0x10000000L or inside.size.toLong(), 4) + inside
    }
    private fun point(ms: Long, vararg places: Pair<Int, Long>) = element(Ebml.CUE_POINT, element(Ebml.CUE_TIME, number(ms, 4)) +
        places.map { (track, at) -> element(Ebml.CUE_TRACK_POSITIONS, element(Ebml.CUE_TRACK, number(track.toLong(), 1)) + element(Ebml.CUE_CLUSTER, number(at, 8))) }.reduce { a, b -> a + b })
    private fun index(bytes: ByteArray, video: Int = 1) = MkvIndex.of(bytes, 0, bytes.size, 100, 1_000_000, 1_000_000, 60_000_000, video)

    @Test fun onlyAListThatFitsTheFilmIsUsed() {
        val good = point(0, 1 to 500, 2 to 500) + point(20_000, 2 to 300_000) + point(30_000, 1 to 400_000) + point(50_000, 1 to 800_000, 2 to 800_000)
        val film = index(good)!!
        assertEquals("the video's own places", listOf(0L, 30_000_000L, 50_000_000L), film.timesUs.toList())
        assertEquals("counted from the film's inside", listOf(600L, 400_100L, 800_100L), film.positions.toList())
        assertEquals("only sound: the track with the most", 3, index(good, video = 0)!!.timesUs.size)
        assertNull("over long before the film is", index(point(0, 1 to 500) + point(9_000, 1 to 9_000)))
        assertNull("outside the file", index(point(0, 1 to 500) + point(50_000, 1 to 2_000_000)))
        assertNull("out of order", index(point(0, 1 to 700_000) + point(50_000, 1 to 500)))
        assertNull(index(point(50_000, 1 to 500))); assertNull(index(ByteArray(0)))
        assertNull("cut off, or something else", index(ByteArray(300) { 0x5A }))
    }

    @Test fun numbersAndNamesAreReadAsWritten() {
        assertEquals(listOf(1, 2, 4, 8, 9), listOf(0x81, 0x40, 0x10, 0x01, 0x00).map { Ebml.width(it.toByte()) })
        val cluster = byteArrayOf(0x1F, 0x43, 0xB6.toByte(), 0x75, 0x01, -1, -1, -1, -1, -1, -1, -1)
        assertEquals("a live recording doesn't say how long a cluster is", -1L, Ebml.at(cluster, 0)!!.size)
        assertEquals(Ebml.CLUSTER, Ebml.at(cluster, 0)!!.id)
        assertNull(Ebml.at(cluster, 0, 6)); assertNull(Ebml.at(ByteArray(8), 0))
    }
}
