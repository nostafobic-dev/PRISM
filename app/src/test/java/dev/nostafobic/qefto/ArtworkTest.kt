package dev.nostafobic.qefto

import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.util.Base64
import java.util.concurrent.TimeUnit

/** Cover art: command rules, the Opus picture block, the companion store, and real FFmpeg runs when it is installed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArtworkTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun opusPictureBlockFollowsTheFlacLayout() {
        val jpeg = byteArrayOf(-1, -40, -1, -32, 1, 2, 3)
        val block = ByteBuffer.wrap(Base64.getDecoder().decode(Artwork.pictureBlock(jpeg, 800, 450)))
        assertEquals(3, block.int) // front cover
        val mime = ByteArray(block.int).also(block::get)
        assertEquals("image/jpeg", String(mime))
        val description = ByteArray(block.int).also(block::get)
        assertEquals("Cover (front)", String(description))
        assertEquals(listOf(800, 450, 24, 0), List(4) { block.int })
        assertArrayEquals(jpeg, ByteArray(block.int).also(block::get))
        assertFalse(block.hasRemaining())
        // Base64 padding is escaped so FFmpeg's metadata reader keeps the whole value.
        assertEquals("""a\=b\;c\#d\\e\
f""", Artwork.escape("a=b;c#d\\e\nf"))
        assertTrue(Artwork.opusMetadata(jpeg, 800, 450).startsWith(";FFMETADATA1\nMETADATA_BLOCK_PICTURE="))
    }

    @Test fun eachFormatUsesItsOwnCoverRoute() {
        for (format in listOf("mp3", "m4a", "flac")) {
            val args = Artwork.embedArguments(format, "in.$format", "cover.jpg", "out.$format")
            assertTrue(format, args.containsAll(listOf("-map", "0:a", "1:v", "attached_pic")))
            assertTrue(format, args.windowed(2).contains(listOf("-c", "copy")))
            assertEquals(format, "out.$format", args.last())
        }
        assertTrue(Artwork.embedArguments("mp3", "a", "c", "o").windowed(2).contains(listOf("-id3v2_version", "3")))
        val opus = Artwork.embedArguments("opus", "in.opus", "cover.jpg", "out.opus", "cover.ffmeta")
        assertTrue(opus.windowed(4).contains(listOf("-f", "ffmetadata", "-i", "cover.ffmeta")))
        assertFalse("Opus has no picture stream to map", opus.contains("attached_pic"))
        assertEquals(setOf("mp3", "m4a", "flac", "opus"), Artwork.embeddable)
        assertFalse(runCatching { Artwork.embedArguments("wav", "a", "c", "o") }.isSuccess)
    }

    @Test fun companionCoversAreStableAndBounded() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val uri = "content://media/external/downloads/42"
        assertEquals(Artwork.companion(context, uri), Artwork.companion(context, uri))
        assertNotEquals(Artwork.companion(context, uri), Artwork.companion(context, "content://media/external/downloads/43"))
        val image = temp.newFile("cover.jpg").apply { writeBytes(ByteArray(1000) { 1 }) }
        val kept = Artwork.keep(context, uri, image)!!
        assertEquals(Artwork.companion(context, uri), kept)
        assertEquals(1000L, kept.length())

        val folder = temp.newFolder("store")
        val files = (1..5).map { i -> File(folder, "$i.jpg").apply { writeBytes(ByteArray(100)); setLastModified(i * 1000L) } }
        Artwork.prune(folder, limit = 250, keep = files[0])
        assertTrue("the kept file stays even though it is oldest", files[0].exists())
        // Oldest go first until the folder fits: 5 × 100 bytes → the kept file and the newest one remain.
        assertEquals(listOf(true, false, false, false, true), files.map { it.exists() })
    }

    @Test fun jobKeepsItsCoverThroughRestart() {
        val plan = DownloadPlan("https://example.com/a", "Song", "https://i.example.com/a.jpg", true, "mp3", 0, "", "", emptyList(), Destination())
        val job = DownloadJob(plan = plan, state = JobState.DONE, cover = "/data/qefto/artwork/abc.jpg")
        val restored = DownloadJob.read(JSONObject(job.json().toString()))
        assertEquals(job.cover, restored.cover)
        assertEquals(File("/data/qefto/artwork/abc.jpg"), restored.artwork)
        assertEquals("https://i.example.com/a.jpg", DownloadJob(plan = plan).artwork)
        assertEquals("https://i.example.com/a.jpg", DownloadJob.read(JSONObject(DownloadJob(plan = plan).json().toString())).plan.image)
    }

    /** Runs the exact argument lists through a desktop FFmpeg, then checks with ffprobe that the cover is there. */
    @Test fun ffmpegEmbedsACoverInEverySupportedFormat() {
        val ffmpeg = listOf("/usr/bin/ffmpeg", "/usr/local/bin/ffmpeg").map(::File).firstOrNull { it.canExecute() }
        val ffprobe = listOf("/usr/bin/ffprobe", "/usr/local/bin/ffprobe").map(::File).firstOrNull { it.canExecute() }
        assumeTrue("FFmpeg isn't installed on this machine", ffmpeg != null && ffprobe != null)
        fun run(vararg args: String) {
            val process = ProcessBuilder(listOf(ffmpeg!!.path) + args).redirectErrorStream(true).start()
            val out = process.inputStream.bufferedReader().readText()
            assertTrue("ffmpeg ${args.joinToString(" ")}\n$out", process.waitFor(60, TimeUnit.SECONDS) && process.exitValue() == 0)
        }
        fun probe(file: File): MediaProbe {
            val process = ProcessBuilder(ffprobe!!.path, "-v", "error", "-of", "json", "-show_streams", "-show_format", file.path).start()
            return MediaProbe.fromFfprobe(process.inputStream.bufferedReader().readText().also { process.waitFor() })
        }
        val dir = temp.newFolder("ffmpeg")
        val thumbnail = File(dir, "thumb.webp")
        run("-hide_banner", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "testsrc2=size=1280x720:duration=1", "-frames:v", "1", thumbnail.path)
        val cover = File(dir, "cover.jpg")
        run(*Artwork.jpegArguments(thumbnail.path, cover.path, Artwork.COVER_PX).toTypedArray())
        assertEquals(800 to 450, probe(cover).let { it.width to it.height })

        val codecs = mapOf("mp3" to "libmp3lame", "m4a" to "aac", "flac" to "flac", "opus" to "libopus")
        for ((format, codec) in codecs) {
            val song = File(dir, "song.$format")
            run("-hide_banner", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "sine=frequency=440:duration=2", "-c:a", codec,
                "-metadata", "title=Test song", "-metadata", "artist=QEFTO", song.path)
            assertEquals(format, -1, probe(song).coverStream)
            val metadata = if (format == "opus") File(dir, "cover.ffmeta").apply { writeText(Artwork.opusMetadata(cover.readBytes(), 800, 450)) } else null
            val covered = File(dir, "covered.$format")
            run(*Artwork.embedArguments(format, song.path, cover.path, covered.path, metadata?.path).toTypedArray())
            val result = probe(covered)
            assertTrue("$format has a cover", result.coverStream >= 0)
            assertTrue("$format still has its audio", result.hasAudio)
            assertFalse("$format cover isn't counted as video", result.hasVideo)
            // The song's own tags survive the copy.
            val tags = ProcessBuilder(ffprobe!!.path, "-v", "error", "-show_entries", "format_tags=title:stream_tags=title", "-of", "default=nw=1",
                covered.path).start().inputStream.bufferedReader().readText()
            assertTrue("$format keeps its title: $tags", tags.contains("Test song"))
            val companion = File(dir, "companion-$format.jpg")
            run(*Artwork.extractArguments(covered.path, result.coverStream, companion.path).toTypedArray())
            assertEquals(format, 320 to 180, probe(companion).let { it.width to it.height })
        }
    }
}
