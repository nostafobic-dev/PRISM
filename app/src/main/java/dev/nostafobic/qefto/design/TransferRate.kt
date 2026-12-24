package dev.nostafobic.qefto.design

import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

/*
 * beta84 (owner: "there is no speed and time left meter in the send/receive section while sending/receiving the file.
 * It exists in the web only. Add them in the app too."): a transfer's speed over the last few seconds and the time
 * left at that speed, under its progress bar.
 */

/** A transfer's speed from its last few seconds of progress; [add] each time the byte count changes. */
internal class TransferMeter(private val window: Long = 5_000) {
    private val samples = ArrayDeque<LongArray>()

    /** Bytes per second, or null until there's a second of progress to tell from. */
    var rate: Float? = null
        private set

    fun add(timeMs: Long, bytes: Long) {
        // Started again (a new phase, or a resume from zero): forget the old pace.
        if (samples.lastOrNull()?.let { bytes < it[1] } == true) { samples.clear(); rate = null }
        samples.addLast(longArrayOf(timeMs, bytes))
        while (samples.size > 2 && timeMs - samples.first()[0] > window) samples.removeFirst()
        val first = samples.first()
        val span = timeMs - first[0]
        if (span >= 1_000) rate = (bytes - first[1]) * 1000f / span
    }

    companion object {
        /** "9.8 MB/s · about 2 min left", or null without a speed yet. */
        fun line(rate: Float?, done: Long, size: Long, format: (Long) -> String): String? {
            if (rate == null || rate <= 0f) return null
            val speed = format(rate.toLong()) + "/s"
            if (size <= 0 || done >= size) return speed
            return "$speed · ${timeLeft(((size - done) / rate).toLong())}"
        }

        /** "40 s left", "about 3 min left", "about 1 h 20 min left". */
        fun timeLeft(seconds: Long): String = when {
            seconds < 60 -> tr("{} s left", seconds.coerceAtLeast(1))
            seconds < 3600 -> tr("about {} min left", (seconds + 30) / 60)
            else -> tr("about {} h {} min left", seconds / 3600, (seconds % 3600 + 30) / 60)
        }
    }
}

/**
 * The speed and time left of a transfer [key] that has [done] of [size] bytes, as a muted line; nothing until there's
 * a second of progress. [clock] is for tests.
 */
@Composable
fun TransferRateNote(key: Any, done: Long, size: Long, modifier: Modifier = Modifier, clock: () -> Long = { android.os.SystemClock.elapsedRealtime() }) {
    val context = LocalContext.current
    val meter = remember(key) { TransferMeter() }
    var rate by remember(key) { mutableStateOf<Float?>(null) }
    LaunchedEffect(key, done) { meter.add(clock(), done); rate = meter.rate }
    TransferMeter.line(rate, done, size) { num(Formatter.formatShortFileSize(context, it)) }?.let { Note(it, modifier = modifier) }
}
