package dev.nostafobic.prism

import androidx.metrics.performance.FrameData

/**
 * Per-screen frame counts from JankStats, so tab switching and scrolling can be compared before and
 * after a change on a real phone. Kept deliberately small: counts, janky frames and the slowest frame
 * for this app session. Shown in Settings → Diagnostics and written to logcat (tag `PrismFrames`).
 */
object FrameStats {
    /** JankStats state key that names the current section (Download, Queue, …). */
    const val SECTION = "Section"

    data class Section(val frames: Int = 0, val janky: Int = 0, val slowestMs: Long = 0) {
        val jankPercent get() = if (frames == 0) 0.0 else janky * 100.0 / frames
    }

    private val sections = linkedMapOf<String, Section>()

    /** Called by JankStats for every frame, possibly off the main thread. */
    fun record(frame: FrameData) {
        val name = frame.states.lastOrNull { it.key == SECTION }?.value ?: "Other"
        record(name, frame.frameDurationUiNanos / 1_000_000, frame.isJank)
    }

    @Synchronized
    fun record(section: String, durationMs: Long, jank: Boolean) {
        val old = sections[section] ?: Section()
        sections[section] = Section(old.frames + 1, old.janky + if (jank) 1 else 0, maxOf(old.slowestMs, durationMs))
    }

    @Synchronized
    fun snapshot(): Map<String, Section> = LinkedHashMap(sections)

    @Synchronized
    fun reset() = sections.clear()

    /** One line per section, e.g. `Library: 812 frames · 1.4 % janky · slowest 48 ms`. */
    fun text(): String = snapshot().entries.joinToString("\n") { (name, s) ->
        "${name.replaceFirstChar(Char::titlecase)}: ${s.frames} frames · ${"%.1f".format(java.util.Locale.ROOT, s.jankPercent)} % janky · slowest ${s.slowestMs} ms"
    }.ifEmpty { "No frames recorded yet." }
}
