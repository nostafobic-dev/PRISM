package dev.nostafobic.prism.cloud

import dev.nostafobic.prism.PrismLog
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random

/**
 * rc14-a (N-280, Phase 0 of the upload performance investigation): how long each part of a cloud upload takes, written
 * to the beta log (tag `upload`) so slow uploads can be measured. Logging only: nothing here changes how, when or what
 * is uploaded, and nothing here can make an upload fail.
 *
 * A line never holds a file's name or path, its content, a key or nonce, or anything about the user. An upload is known
 * by a short random tag ("u3fa2"); lines carry sizes, times, counts and Telegram's error codes (paths taken out).
 *
 * Each part's line splits its time into:
 * - **wait**: from the previous part being stored (or the upload starting) until this part was ready (reading and
 *   encrypting it, and the part before still going out);
 * - **pace**: PRISM's gap between two messages to the channel ([TelegramLimits.gapMs]);
 * - **start**: from SendMessage until TDLib reported the first bytes up;
 * - **send**: first to last byte up, which gives the part's throughput;
 * - **finish**: last byte up until Telegram stored the message.
 * "Idle" in the summary is everything but send: the time no bytes of this upload were moving.
 */
internal class UploadTrace(
    private val total: Long,
    private val encrypted: Boolean,
    private val partSize: Long,
    private val resumed: Int,
) {
    val tag: String = "u%04x".format(Random.nextInt(0x10000))
    private val began = clock()
    /** When the previous part was stored, or the upload began. */
    private var lastEnd = began
    private val expectedParts: Int? = if (total < 0) null else maxOf(1L, (total + partSize - 1) / partSize).toInt()
    private var bytes = 0L
    private var parts = 0
    private var waitMs = 0L
    private var paceMs = 0L
    private var startMs = 0L
    private var sendMs = 0L
    private var finishMs = 0L
    private var floods = 0
    private var floodSeconds = 0
    private var failures = 0
    private val noticesAtStart = notices.get()
    private val firstNotice = AtomicLong(-1)
    private val lastNotice = AtomicLong(-1)

    /** One part on its way: TDLib's progress lands here from its own thread. */
    inner class Part internal constructor(val number: Int, val length: Long, val file: File) {
        internal val ready = clock()
        internal val waited = ready - lastEnd
        internal val noticesBefore = notices.get()
        private val firstSending = AtomicLong(0)
        private val sending = AtomicLong(0)
        private val firstByte = AtomicLong(0)
        private val lastByte = AtomicLong(0)
        internal val attempts = AtomicInteger(0)
        internal val floodWaits = AtomicInteger(0)
        internal val floodSecs = AtomicInteger(0)
        internal val failed = AtomicInteger(0)
        internal val trace get() = this@UploadTrace

        /** SendMessage is about to go (after PRISM's pace). A send again after a flood wait starts the clock again. */
        fun sending() {
            val now = clock()
            attempts.incrementAndGet()
            firstSending.compareAndSet(0, now)
            sending.set(now); firstByte.set(0); lastByte.set(0)
        }

        /** TDLib's upload progress for this part. */
        fun uploading(uploaded: Long, size: Long, completed: Boolean) {
            val now = clock()
            if (uploaded > 0) firstByte.compareAndSet(0, now)
            if (completed || (size > 0 && uploaded >= size)) { firstByte.compareAndSet(0, now); lastByte.compareAndSet(0, now) }
        }

        /** Telegram answered "retry after [seconds]" while this part was going out. */
        fun flood(seconds: Int) { floodWaits.incrementAndGet(); floodSecs.addAndGet(seconds) }

        /** TDLib reported this part's message as failed (the reason is logged where it's heard). */
        fun sendFailed() { failed.incrementAndGet() }

        internal fun pace() = firstSending.get().takeIf { it > 0 }?.let { it - ready }
        internal fun start() = sending.get().takeIf { it > 0 }?.let { s -> firstByte.get().takeIf { it > 0 }?.let { it - s } }
        internal fun send() = firstByte.get().takeIf { it > 0 }?.let { f -> lastByte.get().takeIf { it > 0 }?.let { it - f } }
        internal fun finish(end: Long) = lastByte.get().takeIf { it > 0 }?.let { end - it }
    }

    /** The upload begins. */
    fun started() = guard {
        val size = if (total < 0) "unknown size" else mb(total)
        val split = if (encrypted) "encrypted, parts of ${mib(partSize)}" else "not encrypted, parts of up to ${mib(partSize)}"
        active.set(this)
        write(false, "$tag: start · $size · $split · ${expectedParts ?: "?"} part(s)" +
            if (resumed > 0) " · carrying on after $resumed part(s) already sent" else "")
    }

    /** Part [number] (from 1) of [length] bytes, in [file], is handed to the channel now. */
    fun part(number: Int, length: Long, file: File): Part = Part(number, length, file).also { current.set(it) }

    /** [part] is stored in the channel. */
    fun sent(part: Part) = guard {
        val end = clock()
        current.compareAndSet(part, null)
        val pace = part.pace(); val start = part.start(); val send = part.send(); val finish = part.finish(end)
        val partNotices = notices.get() - part.noticesBefore
        bytes += part.length; parts++
        waitMs += part.waited; paceMs += pace ?: 0; startMs += start ?: 0; sendMs += send ?: 0; finishMs += finish ?: 0
        floods += part.floodWaits.get(); floodSeconds += part.floodSecs.get(); failures += part.failed.get()
        lastEnd = end
        write(false, buildString {
            append("$tag: part ${part.number}/${expectedParts ?: "?"} · ${mb(part.length)} · wait ${secs(part.waited)} · pace ${secs(pace)}")
            append(" · start ${secs(start)} · send ${secs(send)} (${rate(part.length, send)}) · finish ${secs(finish)}")
            append(" · whole part ${secs(end - part.ready)} (${rate(part.length, end - part.ready)})")
            append(" · speed-limit notices $partNotices")
            if (part.floodWaits.get() > 0) append(" · flood waits ${part.floodWaits.get()} (${part.floodSecs.get()} s)")
            if (part.attempts.get() > 1) append(" · sent ${part.attempts.get()} times")
            if (part.failed.get() > 0) append(" · failed sends ${part.failed.get()}")
        })
    }

    /** The upload is recorded in the cloud: the summary. */
    fun done() = guard {
        val elapsed = clock() - began
        active.compareAndSet(this, null)
        write(false, buildString {
            append("$tag: done · ${mb(bytes)} in $parts part(s)")
            if (resumed > 0) append(" (+$resumed sent before)")
            append(" · ${secs(elapsed)} (${rate(bytes, elapsed)} overall) · sending ${secs(sendMs)} (${rate(bytes, sendMs)})")
            append(" · idle ${secs(elapsed - sendMs)}: wait ${secs(waitMs)}, pace ${secs(paceMs)}, start ${secs(startMs)}, finish ${secs(finishMs)}")
            append(" · ${notices()}")
            append(" · flood waits $floods ($floodSeconds s)")
            if (failures > 0) append(" · failed sends $failures")
        })
    }

    /**
     * The upload stopped or failed with [error] after [sentParts] parts (resumed ones included). Today PRISM then
     * deletes the parts already sent, so they count as bytes to send again.
     */
    fun failed(error: Throwable, sentParts: Int, kept: Boolean = false) = guard {
        val elapsed = clock() - began
        val inFlight = current.get()?.takeIf { it.trace === this }
        current.compareAndSet(inFlight, null)
        active.compareAndSet(this, null)
        // rc15: a cancellation caused by a failure (the part writer failing, a changed file) is told as that failure.
        val cause = failureOf(error)
        write(true, buildString {
            append("$tag: ${if (cause is CancellationException) "stopped" else "failed"}")
            if (inFlight != null) append(" during part ${inFlight.number}/${expectedParts ?: "?"}")
            append(" after ${secs(elapsed)} · ${reason(cause)}")
            append(" · ${mb(bytes)} sent in $parts part(s) this time")
            if (sentParts > 0) append(if (kept) " · its $sentParts sent part(s) are kept to carry on from" else " · its $sentParts sent part(s) are deleted")
            if (inFlight != null && inFlight.floodWaits.get() > 0) append(" · flood waits on that part ${inFlight.floodWaits.get()} (${inFlight.floodSecs.get()} s)")
            append(" · ${notices()}")
        })
    }

    /** rc15 (N-281): part [part]'s send failed with [error]; it goes again (send [attempt] of at most [max]) after [waitMs]. */
    fun retrying(part: Part, attempt: Int, max: Int, waitMs: Long, error: Throwable) = guard {
        write(true, "$tag: part ${part.number}/${expectedParts ?: "?"} failed (${reason(error)}) · sending it again in ${secs(waitMs)} (try $attempt of $max)")
    }

    /** rc15: a step of carrying on (parts checked, an earlier attempt deleted), for the log. */
    fun note(text: String) = guard { write(false, "$tag: $text") }

    private fun notices(): String {
        val n = notices.get() - noticesAtStart
        if (n <= 0) return "speed-limit notices 0"
        val first = firstNotice.get().takeIf { it >= 0 }; val last = lastNotice.get().takeIf { it >= 0 }
        return "speed-limit notices $n (first at ${secs(first?.minus(began))}, last at ${secs(last?.minus(began))})"
    }

    private fun noticed(at: Long) { firstNotice.compareAndSet(-1, at); lastNotice.set(at) }

    internal companion object {
        const val TAG = "upload"
        /** Where lines go: the beta log (tests listen here). The flag is "warning". */
        @Volatile var output: (Boolean, String) -> Unit = { warn, line -> if (warn) PrismLog.w(TAG, line) else PrismLog.i(TAG, line) }
        /** Milliseconds on a clock that only moves forward (tests set their own). */
        @Volatile var clock: () -> Long = { System.nanoTime() / 1_000_000 }

        private val current = AtomicReference<Part?>(null)
        private val active = AtomicReference<UploadTrace?>(null)
        private val notices = AtomicInteger()
        private val lastNoticeLine = AtomicLong(Long.MIN_VALUE)
        private val unlogged = AtomicInteger()
        /** Speed-limit notices closer together than this share one line (the count says how many there were). */
        const val NOTICE_LINE_MS = 10_000L

        private fun write(warn: Boolean, line: String) { runCatching { output(warn, line) } }
        /** Logging never gets in an upload's way: anything that goes wrong here is dropped. */
        private inline fun guard(block: () -> Unit) { runCatching(block) }

        /** The part being sent from [file], when it's one being traced (preview packs and texts aren't). */
        fun partFor(file: File): Part? = current.get()?.takeIf { it.file == file }

        /**
         * TDLib's updateSpeedLimitNotification for uploads: counted for the part and the upload going now, and logged
         * with its time (lines at most every [NOTICE_LINE_MS], saying how many came in between).
         */
        fun speedLimited() = guard {
            val now = clock()
            val n = notices.incrementAndGet()
            active.get()?.noticed(now)
            val last = lastNoticeLine.get()
            if (last != Long.MIN_VALUE && now - last < NOTICE_LINE_MS) { unlogged.incrementAndGet(); return@guard }
            if (!lastNoticeLine.compareAndSet(last, now)) { unlogged.incrementAndGet(); return@guard }
            val between = unlogged.getAndSet(0)
            val during = active.get()?.let { t -> " · during ${t.tag}" + (current.get()?.takeIf { it.trace === t }?.let { " part ${it.number}" } ?: "") } ?: ""
            write(false, "speed-limit notice $n from Telegram (upload speed limited)" +
                (if (between > 0) " · $between more since the last line" else "") + during)
        }

        /** Forgets the notice count (tests). */
        fun reset() { notices.set(0); lastNoticeLine.set(Long.MIN_VALUE); unlogged.set(0); current.set(null); active.set(null) }

        /** A reason fit for the log: the kind of error, and Telegram's code and text with any path taken out. */
        fun reason(error: Throwable): String {
            val cause = if (error is CloudTransferException && error.cause != null) error.cause!! else error
            return when (cause) {
                is CancellationException -> "stopped (${cause.javaClass.simpleName})"
                is TelegramException -> "Telegram ${cause.code} ${scrub(cause.message)}"
                else -> cause.javaClass.simpleName
            }
        }

        /** Telegram's or TDLib's error text without file paths, short. */
        fun scrub(text: String?): String = text.orEmpty().replace(Regex("""(?:[A-Za-z]:)?(?:[\\/][^\s"'\\/]+)+[\\/]?"""), "<path>").take(120)

        fun secs(ms: Long?): String = if (ms == null) "?" else String.format(Locale.US, "%.1f s", ms / 1000.0)
        fun mb(bytes: Long): String = String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
        fun mib(bytes: Long): String = String.format(Locale.US, "%d MiB", bytes shr 20)
        /** Decimal MB/s, as the app shows speeds. */
        fun rate(bytes: Long, ms: Long?): String = if (ms == null || ms <= 0) "? MB/s" else String.format(Locale.US, "%.2f MB/s", bytes / 1000.0 / ms)
    }
}
