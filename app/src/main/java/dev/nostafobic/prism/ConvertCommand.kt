package dev.nostafobic.prism

import org.json.JSONObject
import java.io.IOException

/** What a source file contains, from ffprobe. Cover art (attached pictures) does not count as video. */
data class MediaProbe(
    val hasVideo: Boolean,
    val hasAudio: Boolean,
    val durationMs: Long,
    val audioStreams: Int = if (hasAudio) 1 else 0,
    val subtitleStreams: Int = 0,
    /** Stream index of embedded cover art, or -1. */
    val coverStream: Int = -1,
    val sampleRate: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
    val audioCodec: String = "",
    val videoCodec: String = "",
) {
    companion object {
        /** Parses `ffprobe -of json -show_streams -show_format`. */
        fun fromFfprobe(json: String): MediaProbe {
            val root = JSONObject(json)
            val streams = root.optJSONArray("streams")
            var video = false; var audio = 0; var subtitles = 0; var cover = -1
            var rate = 0; var w = 0; var h = 0; var aCodec = ""; var vCodec = ""
            for (i in 0 until (streams?.length() ?: 0)) {
                val stream = streams!!.getJSONObject(i)
                val attached = stream.optJSONObject("disposition")?.optInt("attached_pic") == 1
                when (stream.optString("codec_type")) {
                    "video" -> if (attached) { if (cover < 0) cover = stream.optInt("index", i) } else if (!video) {
                        video = true; w = stream.optInt("width"); h = stream.optInt("height"); vCodec = stream.optString("codec_name")
                    }
                    "audio" -> { if (audio == 0) { rate = stream.optString("sample_rate").toIntOrNull() ?: 0; aCodec = stream.optString("codec_name") }; audio++ }
                    "subtitle" -> subtitles++
                }
            }
            val seconds = root.optJSONObject("format")?.optString("duration")?.toDoubleOrNull() ?: 0.0
            return MediaProbe(video, audio > 0, (seconds * 1000).toLong().coerceAtLeast(0), audio, subtitles, cover,
                rate, w, h, aCodec, vCodec)
        }
    }
}

/** Problems that are known before FFmpeg runs, each with a message a person can act on (audit F-04). */
sealed class ConvertProblem(message: String) : IOException(message) {
    class Unsupported : ConvertProblem("PRISM can't read this file type. ${ConvertCommand.ACCEPTED_TEXT}")
    class Failed(detail: String) : ConvertProblem(detail.ifBlank { "FFmpeg couldn't convert this file." })
}

object ConvertCommand {
    const val ACCEPTED_TEXT = "Accepted: MP4, MOV, M4V, 3GP, MKV, WebM, AVI, MPEG-TS, MPEG, FLV, WMV, " +
        "MP3, AAC, M4A, Ogg, Opus, FLAC, WAV, AIFF and AMR."

    /** Recognises a container from its first bytes. Returns the FFmpeg demuxer name, or null. */
    fun detectInputFormat(head: ByteArray): String? {
        if (head.isEmpty()) return null
        fun at(i: Int) = if (i < head.size) head[i].toInt() and 0xFF else -1
        fun text(start: Int, value: String) = value.indices.all { at(start + it) == value[it].code }
        return when {
            text(4, "ftyp") || text(4, "moov") || text(4, "mdat") || text(4, "free") || text(4, "wide") -> "mov"
            text(0, "RIFF") && text(8, "WAVE") -> "wav"
            text(0, "RIFF") && text(8, "AVI ") -> "avi"
            text(0, "FORM") && (text(8, "AIFF") || text(8, "AIFC")) -> "aiff"
            text(0, "OggS") -> "ogg"
            text(0, "fLaC") -> "flac"
            text(0, "FLV") -> "flv"
            text(0, "#!AMR") -> "amr"
            listOf(0x1A, 0x45, 0xDF, 0xA3).withIndex().all { at(it.index) == it.value } -> "matroska"
            listOf(0x30, 0x26, 0xB2, 0x75, 0x8E, 0x66, 0xCF, 0x11).withIndex().all { at(it.index) == it.value } -> "asf"
            at(0) == 0x47 && (head.size < 189 || at(188) == 0x47) -> "mpegts"
            at(0) == 0 && at(1) == 0 && at(2) == 1 && (at(3) == 0xBA || at(3) == 0xB3) -> "mpeg"
            text(0, "ID3") -> "mp3"
            at(0) == 0xFF && (at(1) and 0xF6) == 0xF0 -> "aac"
            at(0) == 0xFF && (at(1) and 0xE0) == 0xE0 -> "mp3"
            else -> {
                // Tolerate zero padding before an MP3/AAC frame (seen in some ripped files).
                val first = head.indexOfFirst { it.toInt() != 0 }
                if (first in 1 until head.size - 1) detectInputFormat(head.copyOfRange(first, head.size))
                    ?.takeIf { it == "mp3" || it == "aac" } else null
            }
        }
    }

    /** Reads one `-progress` line; returns 0..1 when it carries a timestamp, else null. */
    fun progress(line: String, durationMs: Long): Float? {
        if (durationMs <= 0) return null
        val micros = when {
            line.startsWith("out_time_us=") -> line.substringAfter('=').toLongOrNull()
            line.startsWith("out_time_ms=") -> line.substringAfter('=').toLongOrNull() // FFmpeg reports µs here too
            else -> null
        } ?: return null
        return (micros / 1000f / durationMs).coerceIn(0f, 1f)
    }

    /** The last few stderr lines are the useful part of an FFmpeg failure. */
    fun failureText(lines: List<String>): String =
        lines.map { it.trim() }.filter { it.isNotEmpty() }.takeLast(8).joinToString("\n")
}
