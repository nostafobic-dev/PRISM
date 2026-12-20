package dev.nostafobic.qefto

import android.app.Activity
import android.util.Log
import android.view.View
import androidx.metrics.performance.FrameData
import androidx.metrics.performance.FrameDataApi24
import androidx.metrics.performance.FrameDataApi31
import androidx.metrics.performance.JankStats
import androidx.metrics.performance.PerformanceMetricsState

/**
 * Minimal frame-time measurement (JankStats), so tab switching and scrolling can be compared on a real
 * phone before and after a change. Counts are per section; nothing leaves the device. Settings shows the
 * numbers, and `adb logcat -s QEFTO-Frames` prints a summary for every section that saw a janky frame.
 */
internal object FrameStats {
    private const val TAG = "QEFTO-Frames"
    /** Frame durations kept per section for percentiles. */
    private const val WINDOW = 600

    data class Summary(val section: String, val frames: Int, val janky: Int, val p50Ms: Float, val p95Ms: Float, val worstMs: Float) {
        val jankPercent get() = if (frames == 0) 0f else janky * 100f / frames
        fun text() = "$section · $frames frames · ${"%.1f".format(jankPercent)}% janky · p50 ${"%.1f".format(p50Ms)} ms · " +
            "p95 ${"%.1f".format(p95Ms)} ms · worst ${"%.0f".format(worstMs)} ms"
    }

    private class Counter {
        var frames = 0
        var janky = 0
        var worst = 0L
        val recent = LongArray(WINDOW)
        var next = 0
        fun add(durationNs: Long, jank: Boolean) {
            frames++
            if (jank) janky++
            if (durationNs > worst) worst = durationNs
            recent[next % WINDOW] = durationNs
            next++
        }
        fun summary(section: String): Summary {
            val kept = recent.copyOf(minOf(next, WINDOW)).sorted()
            fun pct(p: Float) = if (kept.isEmpty()) 0f else kept[((kept.size - 1) * p).toInt()] / 1e6f
            return Summary(section, frames, janky, pct(0.5f), pct(0.95f), worst / 1e6f)
        }
    }

    private val counters = linkedMapOf<String, Counter>()
    @Volatile private var section = "start"
    private var tracker: JankStats? = null
    private var holder: PerformanceMetricsState.Holder? = null

    /** Starts measuring [activity]'s window. Safe to call again after recreation. */
    fun attach(activity: Activity) {
        runCatching {
            holder = PerformanceMetricsState.getHolderForHierarchy(activity.window.decorView)
            tracker = JankStats.createAndTrack(activity.window) { frame ->
                synchronized(this) { counters.getOrPut(section) { Counter() }.add(duration(frame), frame.isJank) }
                // 2.1.0 (N-341): the same frames tell Auto effects whether QEFTO keeps up.
                EffectQuality.frame(frame)
            }
        }
    }

    /**
     * The whole frame where Android reports it: main thread, render thread and GPU on Android 12+, main and render
     * thread before that. The main thread alone would hide drawing costs such as the live blur.
     */
    private fun duration(frame: FrameData): Long = when (frame) {
        is FrameDataApi31 -> frame.frameDurationTotalNanos
        is FrameDataApi24 -> frame.frameDurationCpuNanos
        else -> frame.frameDurationUiNanos
    }

    fun detach() { tracker?.isTrackingEnabled = false; tracker = null; holder = null }

    /** Marks the section on screen; frames are counted against it from now on. */
    fun section(name: String, view: View? = null) {
        synchronized(this) {
            counters[section]?.takeIf { it.janky > 0 }?.let { Log.i(TAG, it.summary(section).text()) }
            section = name
        }
        (holder ?: view?.let { PerformanceMetricsState.getHolderForHierarchy(it) })?.state?.putState("section", name)
    }

    fun summaries(): List<Summary> = synchronized(this) { counters.map { (name, counter) -> counter.summary(name) } }

    fun reset() = synchronized(this) { counters.clear() }
}
