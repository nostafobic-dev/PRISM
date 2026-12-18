package dev.nostafobic.qefto.cloud

import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException

/*
 * rc15 (N-281, Phase 1 of the upload investigation; owner: "ensure that interrupted uploads do not unnecessarily
 * retransmit already-uploaded data"): what decides whether an interrupted upload keeps the parts it already sent
 * (to carry on later from the next part) or deletes them, and how a part whose send failed is tried again.
 */

/**
 * The file isn't what the parts already sent were made from (a part's stored bytes no longer match the journal's hash).
 * The old parts are deleted and the upload starts over with a fresh key and nonce prefix, so no AES-GCM nonce is ever
 * used again with different plaintext under the same key.
 */
internal class SourceChangedException(message: String) : Exception(message)

/** The failure behind [error]: a cancellation that a failure caused (the part writer failing) gives that failure. */
internal fun failureOf(error: Throwable): Throwable {
    var e = error
    var depth = 0
    while (e is CancellationException && e.cause != null && e.cause !== e && depth++ < 8) e = e.cause!!
    return e
}

/**
 * The user stopped uploads: Stop all, folder backup turned off, the Safe reset. An upload that Android stops (a
 * background job's limits, Wi-Fi gone) or that ends with QEFTO keeps its parts to carry on; one the user stopped
 * deletes them and its journal. Each upload takes a [probe] when it starts.
 */
object UploadStops {
    private val count = AtomicLong()

    /** The user asked to stop the uploads going now. */
    fun byUser() { count.incrementAndGet() }

    /** True from the moment the user stops uploads after this call. */
    fun probe(): () -> Boolean {
        val at = count.get()
        return { count.get() != at }
    }
}

/**
 * Bounded retries for a part whose send failed for a reason that may pass: at most [attempts] sends of one part,
 * waiting [firstDelayMs], then twice that each time up to [maxDelayMs], and never less than Telegram asked.
 */
class UploadRetry(
    val attempts: Int = 5,
    val firstDelayMs: Long = 2_000,
    val maxDelayMs: Long = 60_000,
    val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    /** The wait before send number [next] (2 is the first retry) after [failure]. */
    fun delayBefore(next: Int, failure: Throwable): Long {
        val doubling = minOf(maxDelayMs, firstDelayMs shl (next - 2).coerceIn(0, 20))
        val asked = (failure as? TelegramException)?.retryAfter?.let { it * 1000L + 500 } ?: 0L
        return maxOf(doubling, asked)
    }

    companion object {
        val DEFAULT = UploadRetry()
        /** One send, no retry (the behaviour before rc15). */
        val NONE = UploadRetry(attempts = 1)
        /**
         * Telegram asked to wait longer than this (seconds): no retry now. The upload stops and keeps its parts; it
         * carries on later. (Short waits are already waited out inside [Telegram.patiently].)
         */
        const val MAX_ASKED_WAIT_S = 300

        /** Worth sending the same part again soon. */
        fun recoverable(failure: Throwable): Boolean = when (failure) {
            is java.io.IOException -> true
            is TelegramException -> failure.retryAfter?.let { it <= MAX_ASKED_WAIT_S } ?: (failure.code >= 500 || transient(failure))
            else -> false
        }

        /**
         * After [failure] (from [failureOf]), whether the parts already sent are still good to carry on from: Android
         * or QEFTO stopped the upload, the network or a temporary error did. Not when the file changed, not when
         * Telegram or QEFTO refused the upload for good (those delete them, as before).
         */
        fun keepsParts(failure: Throwable): Boolean = when (failure) {
            is SourceChangedException, is CloudTransferException -> false
            is CancellationException -> true
            is java.io.IOException -> true
            is TelegramException -> failure.retryAfter != null || failure.code >= 500 || transient(failure)
            else -> false
        }

        private fun transient(e: TelegramException): Boolean {
            val text = e.message.orEmpty()
            return (e.code == 400 && Regex("FILE_PART_\\d+_MISSING").containsMatchIn(text)) ||
                text.contains("aborted", ignoreCase = true) || text.contains("timeout", ignoreCase = true)
        }
    }
}
