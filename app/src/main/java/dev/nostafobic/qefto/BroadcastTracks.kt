package dev.nostafobic.qefto

import android.content.Context
import dev.nostafobic.qefto.design.msg
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/*
 * beta53 (owner): viewers of a broadcast pick the video's audio language and its subtitles. Browsers play only a
 * video's default audio (and no subtitles inside it), so the host phone prepares what's asked for with FFmpeg:
 * a copy of the video with the chosen audio (remuxed; converted to AAC when browsers can't play it), and the
 * file's text subtitles as WebVTT. QEFTO's own player picks tracks itself and needs none of this.
 */

/** One audio or subtitle stream of a video. [n] counts streams of its kind from 0 (FFmpeg's `a:n` / `s:n`). */
internal data class MediaTrack(val n: Int, val codec: String, val language: String, val title: String, val channels: Int = 0,
    val isDefault: Boolean = false) {
    /** Subtitles a browser can show once they're WebVTT (not pictures such as PGS or DVD subtitles). */
    val text get() = codec in TEXT_SUBTITLES
    /** Audio a browser plays as it is (in the copy QEFTO makes). */
    val webAudio get() = codec in WEB_AUDIO

    /** "Hindi · 5.1 · AC-3", "English · Commentary", "Track 2". */
    fun label(kind: String): String {
        val name = languageName(language)
        val parts = listOfNotNull(
            name ?: title.takeIf { it.isNotBlank() } ?: if (kind == "Audio") msg("Audio {}", n + 1) else msg("Subtitles {}", n + 1),
            title.takeIf { name != null && it.isNotBlank() && !it.equals(name, true) }?.take(40),
            when (channels) { 0 -> null; 1 -> msg("Mono"); 2 -> msg("Stereo"); 6 -> "5.1"; 8 -> "7.1"; else -> "$channels ch" },
            CODEC_NAMES[codec],
        )
        return parts.joinToString(" · ")
    }

    fun json(kind: String) = obj("n" to n, "label" to label(kind), "language" to language, "codec" to codec, "default" to isDefault,
        "text" to text, "web" to webAudio)

    companion object {
        val TEXT_SUBTITLES = setOf("subrip", "srt", "ass", "ssa", "webvtt", "mov_text", "text")
        val WEB_AUDIO = setOf("aac", "mp3", "opus", "vorbis", "flac")
        private val CODEC_NAMES = mapOf("ac3" to "AC-3", "eac3" to "E-AC-3", "dts" to "DTS", "truehd" to "TrueHD", "aac" to "AAC",
            "mp3" to "MP3", "opus" to "Opus", "flac" to "FLAC", "vorbis" to "Vorbis", "pcm_s16le" to "PCM", "subrip" to "SRT",
            "ass" to "ASS", "ssa" to "SSA", "webvtt" to "WebVTT", "mov_text" to "Text", "hdmv_pgs_subtitle" to "PGS pictures",
            "dvd_subtitle" to "DVD pictures", "dvb_subtitle" to "DVB pictures")

        /** "hin" → "Hindi"; null for "und" or nothing. */
        fun languageName(code: String): String? {
            val c = code.trim().lowercase(Locale.ROOT)
            if (c.isEmpty() || c == "und" || c == "unk" || c == "mis" || c == "zxx") return null
            val locale = Locale.forLanguageTag(ALPHA3[c] ?: c)
            return locale.getDisplayLanguage(Locale.ENGLISH).takeIf { it.isNotBlank() && !it.equals(c, true) }
        }
        /** Bibliographic ISO 639-2 codes that Locale doesn't read as they are. */
        private val ALPHA3 = mapOf("ger" to "de", "fre" to "fr", "chi" to "zh", "dut" to "nl", "gre" to "el", "per" to "fa",
            "cze" to "cs", "rum" to "ro", "slo" to "sk", "alb" to "sq", "arm" to "hy", "baq" to "eu", "bur" to "my", "geo" to "ka",
            "ice" to "is", "mac" to "mk", "mao" to "mi", "may" to "ms", "tib" to "bo", "wel" to "cy")
    }
}

/** What's inside a video, from ffprobe. */
internal data class MediaTracks(val videoCodec: String, val audio: List<MediaTrack>, val subtitles: List<MediaTrack>, val durationMs: Long) {
    /** The audio a browser plays from the original file: the one marked default, else the first. */
    val playing get() = audio.firstOrNull { it.isDefault } ?: audio.firstOrNull()

    fun json() = obj("audio" to array(audio.map { it.json("Audio") }), "subtitles" to array(subtitles.map { it.json("Subtitles") }),
        "original" to (playing?.n ?: -1))

    companion object {

        /** Parses `ffprobe -of json -show_streams -show_format`. */
        fun parse(json: String): MediaTracks {
            val root = JSONObject(json)
            val streams = root.optJSONArray("streams")
            var video = ""
            val audio = mutableListOf<MediaTrack>(); val subs = mutableListOf<MediaTrack>()
            for (i in 0 until (streams?.length() ?: 0)) {
                val s = streams!!.getJSONObject(i)
                val tags = s.optJSONObject("tags")
                val disposition = s.optJSONObject("disposition")
                val language = tags?.optString("language").orEmpty()
                val title = tags?.optString("title").orEmpty().filter { !it.isISOControl() }.trim()
                val isDefault = disposition?.optInt("default") == 1
                when (s.optString("codec_type")) {
                    "video" -> if (video.isEmpty() && disposition?.optInt("attached_pic") != 1) video = s.optString("codec_name")
                    "audio" -> audio += MediaTrack(audio.size, s.optString("codec_name"), language, title, s.optInt("channels"), isDefault)
                    "subtitle" -> subs += MediaTrack(subs.size, s.optString("codec_name"), language, title, 0, isDefault)
                }
            }
            val seconds = root.optJSONObject("format")?.optString("duration")?.toDoubleOrNull() ?: 0.0
            return MediaTracks(video, audio, subs, (seconds * 1000).toLong().coerceAtLeast(0))
        }

        /** MP4 for the video codecs browsers play in it; Matroska for the rest. */
        fun container(videoCodec: String) = if (videoCodec in setOf("h264", "hevc", "av1", "mpeg4")) "mp4" else "matroska"

        /** FFmpeg's arguments for a copy of the video with audio track [audio], read from [input] (a path or `pipe:0`). */
        fun audioArguments(tracks: MediaTracks, audio: MediaTrack, input: String, output: String): List<String> {
            val format = container(tracks.videoCodec)
            val copy = if (format == "mp4") audio.codec in setOf("aac", "mp3") else audio.webAudio
            return listOf("-hide_banner", "-v", "error", "-nostats", "-y", "-i", input,
                "-map", "0:v:0", "-map", "0:a:${audio.n}", "-c:v", "copy") +
                (if (copy) listOf("-c:a", "copy") else listOf("-c:a", "aac", "-b:a", "192k", "-ac", "2")) +
                (if (format == "mp4" && tracks.videoCodec == "hevc") listOf("-tag:v", "hvc1") else emptyList()) +
                listOf("-sn", "-dn", "-f", format, "-progress", "pipe:1", output)
        }

        /** FFmpeg's arguments to write every text subtitle in [subtitles] as WebVTT, one file each from [output]. */
        fun subtitleArguments(subtitles: List<MediaTrack>, input: String, output: (MediaTrack) -> String): List<String> =
            listOf("-hide_banner", "-v", "error", "-nostats", "-y", "-i", input) +
                subtitles.filter { it.text }.flatMap { listOf("-map", "0:s:${it.n}", "-c:s", "webvtt", "-f", "webvtt", output(it)) }
    }
}

/** Where a prepared audio track stands, for the viewer's progress. */
internal data class Preparing(val state: String, val progress: Float = 0f, val error: String = "") {
    fun json() = obj("state" to state, "progress" to progress, "error" to error)
}

/**
 * The host side of track choice. One copy is made at a time (each reads the whole video); results stay until the
 * broadcast ends ([forget]), up to [KEEP] copies per broadcast. Long work is cancellable and destroys its FFmpeg.
 */
internal class BroadcastTracks(private val context: Context) {
    private class Job(val key: String) {
        @Volatile var progress = 0f
        @Volatile var state = "waiting"
        @Volatile var error = ""
        @Volatile var process: Process? = null
        @Volatile var cancelled = false
        @Volatile var file: File? = null
        @Volatile var used = System.currentTimeMillis()
    }

    private val probes = ConcurrentHashMap<String, MediaTracks>()
    private val jobs = ConcurrentHashMap<String, Job>()
    private val subtitles = ConcurrentHashMap<String, Any>()
    private val work = Executors.newSingleThreadExecutor { r -> Thread(r, "broadcast-tracks").apply { isDaemon = true } }
    private val root get() = File(context.cacheDir, "broadcast-tracks")

    init { thread(isDaemon = true, name = "broadcast-tracks-clean") { root.deleteRecursively() } }

    private fun folder(b: Broadcast) = File(root, b.id).apply { mkdirs() }
    private fun key(b: Broadcast, item: BroadcastItem, n: Int) = "${b.id}/${item.id}/a$n"

    /** The streams inside [item] (asked of ffprobe once). */
    fun probe(b: Broadcast, item: BroadcastItem): MediaTracks = probes.getOrPut("${b.id}/${item.id}") {
        val input = item.path ?: "pipe:0"
        val process = MediaEngine.toolProcess(context, "libffprobe.so", listOf("-v", "error", "-of", "json", "-show_streams", "-show_format",
            "-probesize", "20000000", "-i", input)).start()
        val feeder = if (item.path == null) feed({ if (item.far == null) item.open() else FirstBytes(item.open(), FAR_LOOK) }, process) else null
        try {
            val text = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor()
            if (text.isBlank()) throw HubError(409, msg("The host phone couldn't read the tracks of this video."))
            MediaTracks.parse(text)
        } finally { process.destroy(); feeder?.interrupt() }
    }

    /** Starts (or reports) the copy of [item] with audio track [n]. */
    fun prepareAudio(b: Broadcast, item: BroadcastItem, n: Int): Preparing {
        val tracks = probe(b, item)
        val audio = tracks.audio.getOrNull(n) ?: throw HubError(404, msg("This video has no such audio track."))
        val key = key(b, item, n)
        val job = jobs[key]?.takeIf { it.state != "failed" && !it.cancelled } ?: Job(key).also { job ->
            jobs[key] = job
            val format = MediaTracks.container(tracks.videoCodec)
            val target = File(folder(b), "${item.id}-a$n.${if (format == "mp4") "mp4" else "mkv"}")
            work.execute { runAudio(job, item, tracks, audio, target, b) }
        }
        job.used = System.currentTimeMillis()
        return Preparing(job.state, job.progress, job.error)
    }

    /** Stops the copy of [item] with audio track [n], if it's still being made. */
    fun cancelAudio(b: Broadcast, item: BroadcastItem, n: Int) {
        val job = jobs[key(b, item, n)] ?: return
        if (job.state == "ready") return
        job.cancelled = true
        job.process?.destroy()
        jobs.remove(job.key, job)
    }

    /** The finished copy of [item] with audio track [n], or null. */
    fun audioFile(b: Broadcast, item: BroadcastItem, n: Int): File? =
        jobs[key(b, item, n)]?.takeIf { it.state == "ready" }?.also { it.used = System.currentTimeMillis() }?.file?.takeIf { it.isFile }

    private fun runAudio(job: Job, item: BroadcastItem, tracks: MediaTracks, audio: MediaTrack, target: File, b: Broadcast) {
        if (job.cancelled) return
        try {
            val free = context.cacheDir.usableSpace
            if (free < item.size + SPARE_BYTES) throw HubError(409, msg("The host phone doesn't have enough free space to prepare this audio track."))
            trim(b)
            job.state = "working"
            val part = File(target.path + ".part")
            val args = MediaTracks.audioArguments(tracks, audio, item.path ?: "pipe:0", part.path)
            val process = MediaEngine.toolProcess(context, "libffmpeg.so", args).redirectErrorStream(false).start()
            job.process = process
            if (job.cancelled) process.destroy()
            val feeder = if (item.path == null) feed({ item.open() }, process) else null
            val drain = thread(isDaemon = true, name = "broadcast-tracks-err") { runCatching { process.errorStream.bufferedReader().use { it.readText() } } }
            process.inputStream.bufferedReader().forEachLine { line ->
                ConvertCommand.progress(line, tracks.durationMs)?.let { job.progress = it }
            }
            val exit = process.waitFor()
            feeder?.interrupt(); drain.join(1_000)
            if (job.cancelled) { part.delete(); return }
            if (exit != 0 || !part.isFile || part.length() == 0L) {
                part.delete()
                QeftoLog.w("broadcast", "Audio track ${audio.n} of ${item.id} couldn't be prepared (FFmpeg exit $exit)")
                throw HubError(409, if (item.path == null) msg("The host phone couldn't prepare this audio track. Giving Qefto access to all files on the host phone can help.")
                    else msg("The host phone couldn't prepare this audio track."))
            }
            part.renameTo(target)
            job.file = target; job.progress = 1f; job.state = "ready"
            QeftoLog.i("broadcast", "Audio track ${audio.n} of ${item.id} ready (${target.length() / 1_000_000} MB)")
        } catch (e: Exception) {
            job.error = (e as? HubError)?.message ?: msg("The host phone couldn't prepare this audio track.")
            job.state = "failed"
        } finally { job.process = null }
    }

    /** Keeps at most [KEEP] finished copies of [b]: the least recently watched go first. */
    private fun trim(b: Broadcast) {
        val done = jobs.values.filter { it.key.startsWith(b.id + "/") && it.state == "ready" }.sortedBy { it.used }
        done.dropLast(KEEP - 1).forEach { job -> jobs.remove(job.key, job); job.file?.delete() }
    }

    /** WebVTT for text subtitle [n] of [item]. The first ask writes all of the file's text subtitles in one pass. */
    fun subtitle(b: Broadcast, item: BroadcastItem, n: Int): String {
        val tracks = probe(b, item)
        val track = tracks.subtitles.getOrNull(n) ?: throw HubError(404, msg("This video has no such subtitles."))
        insist(track.text, 415, msg("These subtitles are pictures, which a browser can't show. Qefto's own player can."))
        val dir = File(folder(b), "${item.id}-subs").apply { mkdirs() }
        fun out(t: MediaTrack) = File(dir, "s${t.n}.vtt")
        val lock = subtitles.getOrPut("${b.id}/${item.id}") { Any() }
        synchronized(lock) {
            if (!out(track).isFile) {
                val args = MediaTracks.subtitleArguments(tracks.subtitles, item.path ?: "pipe:0") { File(dir, "s${it.n}.vtt.part").path }
                val process = MediaEngine.toolProcess(context, "libffmpeg.so", args).start()
                val feeder = if (item.path == null) feed({ item.open() }, process) else null
                val exit = try {
                    thread(isDaemon = true) { runCatching { process.inputStream.readBytes() } }
                    process.errorStream.bufferedReader().use { it.readText() }
                    process.waitFor()
                } finally { feeder?.interrupt(); process.destroy() }
                tracks.subtitles.filter { it.text }.forEach { t -> File(dir, "s${t.n}.vtt.part").takeIf { it.isFile }?.renameTo(out(t)) }
                if (!out(track).isFile) {
                    QeftoLog.w("broadcast", "Subtitles of ${item.id} couldn't be read (FFmpeg exit $exit)")
                    throw HubError(409, msg("The host phone couldn't read these subtitles."))
                }
            }
        }
        return out(track).readText()
    }

    /** The broadcast [id] ended: stop its work and delete what was prepared for it. */
    fun forget(id: String) {
        jobs.values.filter { it.key.startsWith("$id/") }.forEach { job -> job.cancelled = true; job.process?.destroy(); jobs.remove(job.key, job) }
        probes.keys.removeAll { it.startsWith("$id/") }
        subtitles.keys.removeAll { it.startsWith("$id/") }
        thread(isDaemon = true, name = "broadcast-tracks-clean") { File(root, id).deleteRecursively() }
    }

    /** 2.1.1: file [itemId] was taken out of broadcast [id]: the same for what was prepared for it. */
    fun forget(id: String, itemId: String) {
        jobs.values.filter { it.key.startsWith("$id/$itemId/") }.forEach { job ->
            job.cancelled = true; job.process?.destroy(); jobs.remove(job.key, job); job.file?.delete()
        }
        probes.remove("$id/$itemId"); subtitles.remove("$id/$itemId")
        File(File(root, id), "$itemId-subs").deleteRecursively()
    }

    /** The hub stopped: no more work, and the worker thread ends. */
    fun close() {
        jobs.values.forEach { job -> job.cancelled = true; job.process?.destroy() }
        jobs.clear()
        work.shutdownNow()
    }

    /** Copies the file into FFmpeg's input when it has no path; FFmpeg stopping early ends the copy. */
    private fun feed(open: () -> InputStream, process: Process) = thread(isDaemon = true, name = "broadcast-tracks-feed") {
        runCatching { open().use { input -> process.outputStream.use { out -> input.copyTo(out, 256 * 1024) } } }
    }

    /** The first [left] bytes of [input]: enough to see the tracks, without fetching a browser's whole video for it (N-406). */
    private class FirstBytes(input: InputStream, private var left: Long) : java.io.FilterInputStream(input) {
        override fun read(): Int = if (left <= 0) -1 else super.read().also { if (it >= 0) left-- }
        override fun read(b: ByteArray, off: Int, len: Int): Int =
            if (left <= 0) -1 else super.read(b, off, minOf(len.toLong(), left).toInt()).also { if (it > 0) left -= it }
    }

    companion object {
        private const val FAR_LOOK = 8L shl 20
        /** Finished audio copies kept per broadcast. */
        const val KEEP = 3
        /** Free space left over after a copy, so the phone never fills up. */
        const val SPARE_BYTES = 400L shl 20
    }
}
