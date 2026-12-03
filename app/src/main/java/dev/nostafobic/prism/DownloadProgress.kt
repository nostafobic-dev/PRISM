package dev.nostafobic.prism

import java.util.Locale

/** What one line of yt-dlp output says about a running download. */
internal sealed interface DownloadEvent {
    /** [percent] covers the whole job (all parts); [speed] is blank and [eta] is -1 when the source didn't report them. */
    data class Progress(val percent: Float, val speed: String, val eta: Long) : DownloadEvent {
        val detail get() = listOfNotNull(speed.ifBlank { null }, eta.takeIf { it >= 0 }?.let { "${durationText(it)} left" }).joinToString(" · ")
    }

    /** A post-processing step after the media has arrived: merging, converting, adding the cover or details. */
    data class Phase(val status: String) : DownloadEvent
}

/**
 * Reads yt-dlp's `--newline` output for one job. A video download is usually two parts (video, then audio), each
 * counting 0–100 %; the tracker turns them into one percentage that only moves forward.
 */
internal class DownloadTracker(private val format: String) {
    private var parts = 1
    private var part = 0
    private var best = 0f

    fun read(line: String): DownloadEvent? {
        val text = line.trim()
        FORMATS.find(text)?.let { match ->
            parts = match.groupValues[1].split('+').count { it.isNotBlank() }.coerceAtLeast(1)
            return null
        }
        if (text.startsWith("[download] Destination:") || text.endsWith("has already been downloaded")) {
            part = (part + 1).coerceAtMost(parts)
            return null
        }
        PERCENT.find(text)?.let { match ->
            val current = match.groupValues[1].toFloatOrNull()?.coerceIn(0f, 100f) ?: return null
            val rest = match.groupValues[2]
            val overall = ((part.coerceAtLeast(1) - 1) * 100f + current) / parts
            best = maxOf(best, overall.coerceIn(0f, 100f))
            val finished = current >= 100f
            val speed = if (finished) "" else SPEED.find(rest)?.let { speedText(it.groupValues[1], it.groupValues[2]) }.orEmpty()
            val eta = if (finished) -1 else ETA.find(rest)?.groupValues?.get(1)?.let(::seconds) ?: -1
            return DownloadEvent.Progress(best, speed, eta)
        }
        val tag = TAG.find(text)?.groupValues?.get(1) ?: return null
        return when {
            tag == "Merger" -> DownloadEvent.Phase("Merging video and audio")
            tag == "ExtractAudio" -> DownloadEvent.Phase("Converting to ${format.uppercase(Locale.ROOT)}")
            tag == "VideoRemuxer" || tag == "VideoConvertor" -> DownloadEvent.Phase("Converting to ${format.uppercase(Locale.ROOT)}")
            tag == "ThumbnailsConvertor" || tag == "EmbedThumbnail" -> DownloadEvent.Phase(COVER)
            tag == "Metadata" -> DownloadEvent.Phase(DETAILS)
            tag.startsWith("Fixup") -> DownloadEvent.Phase("Finishing file")
            else -> null
        }
    }

    companion object {
        const val COVER = "Adding cover art"
        const val DETAILS = "Adding title and details"
        private val FORMATS = Regex("""^\[info] .*Downloading \d+ format\(s\): (\S+)""")
        private val PERCENT = Regex("""^\[download]\s+(\d+(?:\.\d+)?)%(.*)$""")
        private val SPEED = Regex("""\bat\s+(\d+(?:\.\d+)?)\s*([KMGT]?i?B)/s""")
        private val ETA = Regex("""\bETA\s+(\d+(?::\d+){1,2})""")
        private val TAG = Regex("""^\[([A-Za-z0-9]+)]""")

        /** "3.10MiB/s" style numbers as "3.1 MB/s". */
        fun speedText(number: String, unit: String): String? {
            val value = number.toDoubleOrNull() ?: return null
            val scale = when (unit.uppercase(Locale.ROOT).replace("I", "")) {
                "B" -> 1.0; "KB" -> 1024.0; "MB" -> 1024.0 * 1024; "GB" -> 1024.0 * 1024 * 1024; "TB" -> 1024.0 * 1024 * 1024 * 1024
                else -> return null
            }
            return speedText(value * scale)
        }

        fun speedText(bytesPerSecond: Double): String {
            val mib = 1024.0 * 1024
            return when {
                bytesPerSecond >= 1024 * mib -> String.format(Locale.US, "%.1f GB/s", bytesPerSecond / (1024 * mib))
                bytesPerSecond >= 100 * mib -> String.format(Locale.US, "%.0f MB/s", bytesPerSecond / mib)
                bytesPerSecond >= mib -> String.format(Locale.US, "%.1f MB/s", bytesPerSecond / mib)
                bytesPerSecond >= 1024 -> String.format(Locale.US, "%.0f KB/s", bytesPerSecond / 1024)
                else -> String.format(Locale.US, "%.0f B/s", bytesPerSecond)
            }
        }

        /** "01:02:03" or "02:03" as seconds. */
        fun seconds(clock: String): Long? = clock.split(':').fold(0L) { total, part -> total * 60 + (part.toLongOrNull() ?: return null) }
    }
}

/** The live download notification's content, worked out from the queue so it can be tested without Android. */
internal data class DownloadNotice(
    val job: String?,
    val title: String,
    val text: String,
    /** Queued jobs that will run after this one. */
    val waiting: Int,
    /** 0–100, or null for an indeterminate bar. */
    val percent: Int?,
    val cancellable: Boolean,
) {
    /** Changes of job or state are shown at once; progress within one state is throttled. */
    val stage get() = if (percent != null) "$job/progress" else "$job/$text"

    val subText get() = if (waiting > 0) "$waiting more queued" else null

    companion object {
        fun of(jobs: List<DownloadJob>, now: Long = System.currentTimeMillis()): DownloadNotice {
            val current = jobs.firstOrNull { it.state == JobState.DOWNLOADING || it.state == JobState.PROCESSING }
                ?: jobs.firstOrNull { it.addingCaptions }
            val waiting = jobs.count { it.id != current?.id && it.state == JobState.QUEUED && it.plan.notBefore <= now }
            if (current == null) return DownloadNotice(null, "PRISM", if (waiting > 0) "Starting the next download" else "Preparing downloads",
                (waiting - 1).coerceAtLeast(0), null, false)
            val title = current.plan.title.ifBlank { "Shared link" }
            return when {
                current.addingCaptions -> DownloadNotice(current.id, title, "Adding subtitles", waiting, null, false)
                current.state == JobState.DOWNLOADING && current.percent > 0f -> {
                    val percent = current.percent.toInt().coerceIn(0, 100)
                    val detail = listOfNotNull(current.speed.ifBlank { null }, current.eta.takeIf { it >= 0 }?.let { "${durationText(it)} left" })
                    DownloadNotice(current.id, title, (listOf("Downloading", "$percent%") + detail).joinToString(" · "), waiting, percent, true)
                }
                else -> DownloadNotice(current.id, title, current.status.ifBlank { current.state.label }, waiting, null, true)
            }
        }

        /** The short summary left behind when the queue is finished, or null when nothing worth reporting ended. */
        fun result(finished: List<DownloadJob>): DownloadResult? {
            val saved = finished.filter { it.state == JobState.DONE }
            val failed = finished.filter { it.state == JobState.FAILED }
            return when {
                saved.isEmpty() && failed.isEmpty() -> null
                saved.size == 1 && failed.isEmpty() -> DownloadResult(saved[0].id, "Saved", saved[0].plan.title.ifBlank { saved[0].fileName })
                failed.size == 1 && saved.isEmpty() -> DownloadResult(failed[0].id, "Download failed",
                    "${failed[0].plan.title.ifBlank { "Shared link" }} · ${failed[0].status}")
                else -> DownloadResult(null, listOfNotNull(saved.size.takeIf { it > 0 }?.let { "$it saved" },
                    failed.size.takeIf { it > 0 }?.let { "$it failed" }).joinToString(" · ").replaceFirstChar { it.uppercase() },
                    "Open the Queue to see them.")
            }
        }
    }
}

internal data class DownloadResult(val job: String?, val title: String, val text: String)
