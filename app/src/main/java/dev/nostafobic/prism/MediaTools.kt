package dev.nostafobic.prism

import org.json.JSONObject
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * One editing job for the Tools tab. Each spec turns into a single FFmpeg command (see [MediaTools.args]),
 * except [ShiftSubtitles], which is plain text work.
 */
sealed class ToolSpec(val kind: String) {
    /** Keep only [startMs]..[endMs]. Fast mode copies streams (cuts on keyframes); exact mode re-encodes video. */
    data class Trim(val startMs: Long, val endMs: Long, val exact: Boolean) : ToolSpec("trim")
    /** Remove [startMs]..[endMs] and join what's left. */
    data class Cut(val startMs: Long, val endMs: Long) : ToolSpec("cut")
    /** Save the audio track. "copy" keeps the original codec in a matching container. */
    data class ExtractAudio(val format: String) : ToolSpec("audio")
    data class Frame(val atMs: Long, val png: Boolean) : ToolSpec("frame")
    data class Gif(val startMs: Long, val durationMs: Long, val width: Int, val fps: Int) : ToolSpec("gif")
    /** Re-encode so the file fits in [targetMb] megabytes. */
    data class Compress(val targetMb: Int) : ToolSpec("compress")
    data class AudioFx(val normalize: Boolean, val speed: Float, val semitones: Int, val gainDb: Float, val trimSilence: Boolean) :
        ToolSpec("fx")
    /** Tags; a null field is left as it is, an empty one is cleared. */
    data class Metadata(val title: String?, val artist: String?, val album: String?, val year: String?, val genre: String?,
        val replaceCover: Boolean, val removeCover: Boolean) : ToolSpec("tags")
    /** Adds a subtitle file: soft track (switchable) or burned into the picture. */
    data class AddSubtitles(val burn: Boolean, val language: String) : ToolSpec("subs")
    data class ShiftSubtitles(val offsetMs: Long) : ToolSpec("shift")

    fun json(): JSONObject = when (this) {
        is Trim -> obj("kind" to kind, "start" to startMs, "end" to endMs, "exact" to exact)
        is Cut -> obj("kind" to kind, "start" to startMs, "end" to endMs)
        is ExtractAudio -> obj("kind" to kind, "format" to format)
        is Frame -> obj("kind" to kind, "at" to atMs, "png" to png)
        is Gif -> obj("kind" to kind, "start" to startMs, "duration" to durationMs, "width" to width, "fps" to fps)
        is Compress -> obj("kind" to kind, "mb" to targetMb)
        is AudioFx -> obj("kind" to kind, "normalize" to normalize, "speed" to speed.toDouble(), "semitones" to semitones,
            "gain" to gainDb.toDouble(), "silence" to trimSilence)
        is Metadata -> obj("kind" to kind, "title" to title, "artist" to artist, "album" to album, "year" to year,
            "genre" to genre, "replaceCover" to replaceCover, "removeCover" to removeCover)
        is AddSubtitles -> obj("kind" to kind, "burn" to burn, "language" to language)
        is ShiftSubtitles -> obj("kind" to kind, "offset" to offsetMs)
    }

    companion object {
        fun read(j: JSONObject): ToolSpec {
            fun text(key: String) = if (j.has(key) && !j.isNull(key)) j.getString(key) else null
            return when (j.getString("kind")) {
                "trim" -> Trim(j.getLong("start"), j.getLong("end"), j.optBoolean("exact"))
                "cut" -> Cut(j.getLong("start"), j.getLong("end"))
                "audio" -> ExtractAudio(j.getString("format"))
                "frame" -> Frame(j.getLong("at"), j.optBoolean("png"))
                "gif" -> Gif(j.getLong("start"), j.getLong("duration"), j.optInt("width", 480), j.optInt("fps", 12))
                "compress" -> Compress(j.getInt("mb"))
                "fx" -> AudioFx(j.optBoolean("normalize"), j.optDouble("speed", 1.0).toFloat(), j.optInt("semitones"),
                    j.optDouble("gain", 0.0).toFloat(), j.optBoolean("silence"))
                "tags" -> Metadata(text("title"), text("artist"), text("album"), text("year"), text("genre"),
                    j.optBoolean("replaceCover"), j.optBoolean("removeCover"))
                "subs" -> AddSubtitles(j.optBoolean("burn"), j.optString("language"))
                "shift" -> ShiftSubtitles(j.getLong("offset"))
                else -> throw IllegalArgumentException("Unknown tool.")
            }
        }
    }
}

/** Pure builders for the Tools tab; nothing here touches Android, so it is all unit-tested. */
object MediaTools {
    private const val MB = 1024L * 1024
    const val MAX_GIF_MS = 20_000L

    private val videoContainers = setOf("mp4", "m4v", "mov", "mkv", "webm", "3gp", "avi", "ts", "mpg", "flv")
    private val audioContainers = setOf("mp3", "m4a", "aac", "opus", "ogg", "flac", "wav", "aiff", "amr")

    /** Output extension for [spec], keeping the source's container where that is safe. */
    fun extension(spec: ToolSpec, probe: MediaProbe, sourceExt: String): String {
        val ext = sourceExt.lowercase()
        val videoExt = when (ext) {
            "mkv", "webm" -> "mkv"
            else -> "mp4"
        }
        val audioExt = if (ext in audioContainers && ext != "aac" && ext != "amr" && ext != "aiff") ext else "m4a"
        return when (spec) {
            is ToolSpec.Trim -> when {
                !probe.hasVideo -> audioExt
                spec.exact -> videoExt
                ext in videoContainers -> if (ext in setOf("mov", "m4v", "3gp")) "mp4" else if (ext in setOf("avi", "ts", "mpg", "flv")) "mkv" else ext
                else -> "mkv"
            }
            is ToolSpec.Cut -> if (probe.hasVideo) videoExt else audioExt
            is ToolSpec.ExtractAudio -> if (spec.format == "copy") copyAudioExtension(probe.audioCodec) else spec.format
            is ToolSpec.Frame -> if (spec.png) "png" else "jpg"
            is ToolSpec.Gif -> "gif"
            is ToolSpec.Compress -> if (probe.hasVideo) "mp4" else "m4a"
            is ToolSpec.AudioFx -> if (probe.hasVideo) videoExt else audioExt
            is ToolSpec.Metadata -> if (ext in videoContainers || ext in audioContainers) (if (ext in setOf("aac", "amr", "aiff")) "m4a" else ext) else "mkv"
            is ToolSpec.AddSubtitles -> if (spec.burn) "mp4" else videoExt
            is ToolSpec.ShiftSubtitles -> if (ext == "vtt") "vtt" else "srt"
        }
    }

    /** A container that can hold [codec] without re-encoding. */
    fun copyAudioExtension(codec: String) = when (codec.lowercase()) {
        "aac", "alac" -> "m4a"
        "mp3" -> "mp3"
        "opus" -> "opus"
        "vorbis" -> "ogg"
        "flac" -> "flac"
        "pcm_s16le", "pcm_s24le", "pcm_f32le" -> "wav"
        else -> "mka"
    }

    /** Name suffix shown in the saved file, e.g. "Song · trimmed.mp3". */
    fun suffix(spec: ToolSpec) = when (spec) {
        is ToolSpec.Trim -> "trimmed"
        is ToolSpec.Cut -> "cut"
        is ToolSpec.ExtractAudio -> "audio"
        is ToolSpec.Frame -> "frame"
        is ToolSpec.Gif -> "clip"
        is ToolSpec.Compress -> "compressed"
        is ToolSpec.AudioFx -> "edited"
        is ToolSpec.Metadata -> "tagged"
        is ToolSpec.AddSubtitles -> if (spec.burn) "subtitled" else "with subtitles"
        is ToolSpec.ShiftSubtitles -> "shifted"
    }

    /** Length of the output, used for the progress bar. */
    fun outputDuration(spec: ToolSpec, probe: MediaProbe): Long = when (spec) {
        is ToolSpec.Trim -> spec.endMs - spec.startMs
        is ToolSpec.Cut -> probe.durationMs - (spec.endMs - spec.startMs)
        is ToolSpec.Gif -> spec.durationMs
        is ToolSpec.Frame -> 0
        is ToolSpec.AudioFx -> (probe.durationMs / spec.speed).toLong()
        else -> probe.durationMs
    }.coerceAtLeast(0)

    private fun encoder(ext: String) = when (ext) {
        "mp3" -> listOf("-c:a", "libmp3lame", "-b:a", "192k")
        "opus", "ogg" -> listOf("-c:a", "libopus", "-b:a", "160k")
        "flac" -> listOf("-c:a", "flac")
        "wav" -> listOf("-c:a", "pcm_s16le")
        else -> listOf("-c:a", "aac", "-b:a", "192k")
    }

    private val x264 = listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-pix_fmt", "yuv420p")
    private fun seconds(ms: Long) = "%.3f".format(java.util.Locale.ROOT, ms / 1000.0)

    private fun validRange(start: Long, end: Long, probe: MediaProbe) {
        if (start < 0 || end <= start) throw ConvertProblem.Failed("Choose an end point after the start point.")
        if (probe.durationMs > 0 && start >= probe.durationMs) throw ConvertProblem.Failed("The start point is past the end of the file.")
    }

    /**
     * FFmpeg arguments for [spec]. [extra] is the second input when the tool needs one (cover image,
     * subtitle file). [fontsDir] holds fonts for burned-in subtitles.
     */
    fun args(spec: ToolSpec, probe: MediaProbe, inputFormat: String, input: String, output: String, outputExt: String,
        extra: String? = null, fontsDir: String = ""): List<String> {
        val head = listOf("-hide_banner", "-loglevel", "error", "-nostdin", "-y", "-progress", "pipe:1", "-nostats",
            "-protocol_whitelist", "file,pipe")
        fun inputArgs(vararg before: String) = listOf(*before, "-f", inputFormat, "-i", input)
        val out = head.toMutableList()
        when (spec) {
            is ToolSpec.Trim -> {
                validRange(spec.startMs, spec.endMs, probe)
                val length = seconds(spec.endMs - spec.startMs)
                if (probe.hasVideo && spec.exact) {
                    out += inputArgs("-ss", seconds(spec.startMs))
                    out += listOf("-t", length, "-map", "0:v:0", "-map", "0:a?") + x264 + listOf("-c:a", "aac", "-b:a", "192k", "-movflags", "+faststart")
                } else {
                    out += inputArgs("-ss", seconds(spec.startMs))
                    out += listOf("-t", length, "-map", "0", "-c", "copy", "-avoid_negative_ts", "make_zero", "-map_metadata", "0")
                }
            }
            is ToolSpec.Cut -> {
                validRange(spec.startMs, spec.endMs, probe)
                if (spec.startMs <= 0) return args(ToolSpec.Trim(spec.endMs, if (probe.durationMs > 0) probe.durationMs else 359_999_000,
                    probe.hasVideo), probe, inputFormat, input, output, outputExt)
                if (probe.durationMs > 0 && spec.endMs >= probe.durationMs) return args(ToolSpec.Trim(0, spec.startMs, probe.hasVideo), probe, inputFormat, input, output, outputExt)
                val s = seconds(spec.startMs); val e = seconds(spec.endMs)
                val graph = buildList {
                    if (probe.hasVideo) { add("[0:v]trim=end=$s,setpts=PTS-STARTPTS[v0]"); add("[0:v]trim=start=$e,setpts=PTS-STARTPTS[v1]") }
                    if (probe.hasAudio) { add("[0:a]atrim=end=$s,asetpts=PTS-STARTPTS[a0]"); add("[0:a]atrim=start=$e,asetpts=PTS-STARTPTS[a1]") }
                    val v = if (probe.hasVideo) 1 else 0; val a = if (probe.hasAudio) 1 else 0
                    val pads = (if (v == 1) "[v0]" else "") + (if (a == 1) "[a0]" else "") + (if (v == 1) "[v1]" else "") + (if (a == 1) "[a1]" else "")
                    add("${pads}concat=n=2:v=$v:a=$a" + (if (v == 1) "[v]" else "") + (if (a == 1) "[a]" else ""))
                }.joinToString(";")
                out += inputArgs() + listOf("-filter_complex", graph)
                if (probe.hasVideo) out += listOf("-map", "[v]") + x264
                if (probe.hasAudio) out += listOf("-map", "[a]") + if (probe.hasVideo) listOf("-c:a", "aac", "-b:a", "192k") else encoder(outputExt)
                if (outputExt == "mp4") out += listOf("-movflags", "+faststart")
            }
            is ToolSpec.ExtractAudio -> {
                if (!probe.hasAudio) throw ConvertProblem.NoAudio()
                out += inputArgs() + listOf("-map", "0:a:0", "-vn", "-map_metadata", "0")
                out += if (spec.format == "copy") listOf("-c:a", "copy") else encoder(outputExt)
            }
            is ToolSpec.Frame -> {
                if (!probe.hasVideo) throw ConvertProblem.NeedsVideo()
                out += inputArgs("-ss", seconds(spec.atMs.coerceAtLeast(0))) + listOf("-map", "0:v:0", "-frames:v", "1")
                if (!spec.png) out += listOf("-q:v", "2")
            }
            is ToolSpec.Gif -> {
                if (!probe.hasVideo) throw ConvertProblem.NeedsVideo()
                val length = spec.durationMs.coerceIn(500, MAX_GIF_MS)
                val width = spec.width.coerceIn(120, 960); val fps = spec.fps.coerceIn(5, 30)
                out += inputArgs("-ss", seconds(spec.startMs.coerceAtLeast(0))) + listOf("-t", seconds(length),
                    "-filter_complex", "[0:v]fps=$fps,scale=$width:-2:flags=lanczos,split[a][b];[a]palettegen=stats_mode=diff[p];[b][p]paletteuse=dither=bayer:bayer_scale=4",
                    "-loop", "0")
            }
            is ToolSpec.Compress -> {
                val plan = compressPlan(spec.targetMb, probe)
                out += inputArgs()
                if (probe.hasVideo) {
                    val scale = if (plan.maxHeight > 0) "scale=-2:min(ih\\,${plan.maxHeight})," else ""
                    out += listOf("-map", "0:v:0", "-map", "0:a:0?", "-c:v", "libx264", "-preset", "veryfast",
                        "-b:v", "${plan.videoKbps}k", "-maxrate", "${(plan.videoKbps * 1.25).roundToInt()}k",
                        "-bufsize", "${plan.videoKbps * 2}k", "-pix_fmt", "yuv420p", "-vf", "${scale}pad=ceil(iw/2)*2:ceil(ih/2)*2",
                        "-c:a", "aac", "-b:a", "${plan.audioKbps}k", "-movflags", "+faststart")
                } else out += listOf("-map", "0:a:0", "-vn", "-c:a", "aac", "-b:a", "${plan.audioKbps}k")
            }
            is ToolSpec.AudioFx -> {
                if (!probe.hasAudio) throw ConvertProblem.NoAudio()
                val filters = audioFilters(spec, probe.sampleRate)
                out += inputArgs()
                if (probe.hasVideo) {
                    out += listOf("-map", "0:v:0", "-map", "0:a:0")
                    out += if (spec.speed != 1f) listOf("-filter:v", "setpts=PTS/${spec.speed}") + x264 else listOf("-c:v", "copy")
                    if (filters.isNotEmpty()) out += listOf("-filter:a", filters)
                    out += listOf("-c:a", "aac", "-b:a", "192k")
                } else {
                    out += listOf("-map", "0:a:0", "-vn", "-map_metadata", "0")
                    if (filters.isNotEmpty()) out += listOf("-filter:a", filters)
                    out += encoder(outputExt)
                }
            }
            is ToolSpec.Metadata -> {
                // Cover art applies to audio files (MP3, M4A, FLAC); video files only get tags.
                val cover = spec.replaceCover && extra != null && !probe.hasVideo && outputExt in setOf("mp3", "m4a", "flac")
                out += inputArgs()
                if (cover) out += listOf("-protocol_whitelist", "file,pipe", "-i", extra!!)
                out += when {
                    cover -> listOf("-map", "0:a", "-map", "1:v:0", "-c:a", "copy", "-c:v", "mjpeg", "-q:v", "3",
                        "-disposition:v:0", "attached_pic")
                    spec.removeCover && !probe.hasVideo -> listOf("-map", "0:a", "-c", "copy")
                    else -> listOf("-map", "0", "-c", "copy")
                }
                out += listOf("-map_metadata", "0")
                listOf("title" to spec.title, "artist" to spec.artist, "album" to spec.album, "date" to spec.year, "genre" to spec.genre)
                    .forEach { (key, value) -> if (value != null) out += listOf("-metadata", "$key=${value.trim()}") }
                if (outputExt == "mp3") out += listOf("-id3v2_version", "3")
            }
            is ToolSpec.AddSubtitles -> {
                if (!probe.hasVideo) throw ConvertProblem.NeedsVideo()
                val subtitle = extra ?: throw ConvertProblem.Failed("Choose a subtitle file.")
                if (spec.burn) {
                    val style = "FontName=Geist,FontSize=20,Outline=1.2,Shadow=0.6,MarginV=24"
                    val font = if (fontsDir.isNotBlank()) ":fontsdir=$fontsDir" else ""
                    out += inputArgs() + listOf("-map", "0:v:0", "-map", "0:a?", "-vf", "subtitles=filename=$subtitle$font:force_style='$style'") +
                        x264 + listOf("-c:a", "copy", "-movflags", "+faststart")
                } else {
                    val language = spec.language.filter { it.isLetter() }.take(3).ifBlank { "und" }
                    out += inputArgs() + listOf("-protocol_whitelist", "file,pipe", "-i", subtitle, "-map", "0", "-map", "1:0", "-c", "copy",
                        "-c:s:${probe.subtitleStreams}", if (outputExt == "mp4") "mov_text" else "srt",
                        "-metadata:s:s:${probe.subtitleStreams}", "language=$language")
                }
            }
            is ToolSpec.ShiftSubtitles -> throw IllegalStateException("Subtitle shifting runs without FFmpeg.")
        }
        out += output
        return out
    }

    /** Filter chain for [ToolSpec.AudioFx]; order: silence, pitch, speed, gain, loudness. */
    fun audioFilters(spec: ToolSpec.AudioFx, sampleRate: Int): String = buildList {
        if (spec.trimSilence) add("silenceremove=start_periods=1:start_threshold=-50dB:start_silence=0.2:stop_periods=-1:stop_threshold=-50dB:stop_duration=1.5")
        if (spec.semitones != 0) {
            val rate = if (sampleRate > 0) sampleRate else 48_000
            val factor = 2.0.pow(spec.semitones.coerceIn(-12, 12) / 12.0)
            add("asetrate=${(rate * factor).roundToInt()},aresample=$rate,atempo=${"%.5f".format(java.util.Locale.ROOT, 1 / factor)}")
        }
        if (spec.speed != 1f) add("atempo=${"%.3f".format(java.util.Locale.ROOT, spec.speed.coerceIn(0.5f, 2f))}")
        if (spec.gainDb != 0f) add("volume=${"%.1f".format(java.util.Locale.ROOT, spec.gainDb.coerceIn(-20f, 20f))}dB")
        if (spec.normalize) add("loudnorm=I=-16:TP=-1.5:LRA=11")
    }.joinToString(",")

    data class CompressPlan(val videoKbps: Int, val audioKbps: Int, val maxHeight: Int)

    /** Bitrates (and a height cap) that make the output fit [targetMb], with 4 % container headroom. */
    fun compressPlan(targetMb: Int, probe: MediaProbe): CompressPlan {
        if (probe.durationMs <= 0) throw ConvertProblem.Failed("PRISM couldn't read this file's length.")
        val seconds = probe.durationMs / 1000.0
        val totalKbps = (targetMb * MB * 8 * 0.96 / seconds / 1000).toInt()
        if (!probe.hasVideo) return CompressPlan(0, totalKbps.coerceIn(32, 320).also {
            if (totalKbps < 32) throw ConvertProblem.Failed("That size is too small for this length. Choose a larger size.")
        }, 0)
        val audio = if (probe.hasAudio) (totalKbps * 0.12).roundToInt().coerceIn(48, 128) else 0
        val video = totalKbps - audio
        if (video < 120) throw ConvertProblem.Failed("That size is too small for this length. Choose a larger size or trim the video first.")
        val height = when {
            video < 400 -> 360
            video < 800 -> 480
            video < 1_600 -> 720
            video < 3_500 -> 1080
            else -> 0
        }
        return CompressPlan(video, audio.coerceAtLeast(32), if (probe.height in 1..height) 0 else height)
    }
}

/** Plain-text subtitle edits. */
internal object SubtitleText {
    private val stamp = Regex("""(\d{1,2}):(\d{2}):(\d{2})[,.](\d{3})""")

    /** Moves every cue by [offsetMs] (negative = earlier), clamping at zero. Works for SRT and VTT. */
    fun shift(text: String, offsetMs: Long): String = text.lines().joinToString("\n") { line ->
        if ("-->" !in line) line else stamp.replace(line) { m ->
            val (h, mnt, s, ms) = m.destructured
            val total = (h.toLong() * 3_600_000 + mnt.toLong() * 60_000 + s.toLong() * 1000 + ms.toLong() + offsetMs).coerceAtLeast(0)
            val sep = m.value[m.value.length - 4]
            "%02d:%02d:%02d%c%03d".format(total / 3_600_000, total / 60_000 % 60, total / 1000 % 60, sep, total % 1000)
        }
    }

    /** WebVTT to SRT (numbered cues, comma milliseconds). */
    fun toSrt(vtt: String): String {
        val cues = vtt.removePrefix("﻿").replace("\r\n", "\n").split(Regex("\n\\s*\n"))
            .filter { "-->" in it }
        return cues.mapIndexed { i, cue ->
            val lines = cue.lines().dropWhile { "-->" !in it }
            val timing = lines.first().substringBefore(" align").substringBefore(" position").substringBefore(" line")
                .replace(Regex("""(\d{2}:\d{2})\.(\d{3})""")) { m -> m.groupValues[1] + "," + m.groupValues[2] }
                .let { t -> t.split("-->").joinToString(" --> ") { part -> part.trim().let { if (it.count { c -> c == ':' } == 1) "00:$it" else it } } }
            "${i + 1}\n$timing\n${lines.drop(1).joinToString("\n").trimEnd()}"
        }.joinToString("\n\n") + "\n"
    }
}
