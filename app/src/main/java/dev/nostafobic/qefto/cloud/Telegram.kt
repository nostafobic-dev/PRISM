package dev.nostafobic.qefto.cloud

import dev.nostafobic.qefto.design.msg
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Telegram's flood limit (beta11): when Telegram asks QEFTO to slow down ("retry after N"), QEFTO waits the full time
 * and carries on; [until] is when sending may resume, for the transfers list's countdown (0 when not waiting).
 */
object TelegramLimits {
    val until = MutableStateFlow(0L)
    /**
     * beta96 (owner: large uploads went "10 MB/s for 1–2 s, then almost nothing for 1–2 s, repeating"): when Telegram
     * last told TDLib it slows this account's uploads (`updateSpeedLimitNotification`: Telegram caps the upload speed of
     * accounts without Premium once they have uploaded tens of GB; Premium lifts it, N-289). QEFTO can't lift it; it says
     * so instead of looking stuck.
     */
    val slowed = MutableStateFlow(0L)
    /** Whether Telegram slowed uploads within the last minute and a half. */
    fun slowedNow(now: Long = System.currentTimeMillis()) = now - slowed.value < 90_000
    /** The gap QEFTO starts with between two messages it sends to its channel (beta14; was a fixed 2.5 s). */
    const val START_GAP_MS = 1_500L
    /** The gap after Telegram asked QEFTO to wait: at least this, doubling each time up to [MAX_GAP_MS]. */
    const val SLOW_GAP_MS = 2_500L
    const val MAX_GAP_MS = 10_000L
    /** After this many messages in a row without a wait, the gap shrinks a little again. */
    const val CALM_RUN = 40

    /** The current gap between messages: short at first, longer once Telegram asks QEFTO to slow down. */
    @Volatile var gapMs = START_GAP_MS
        private set
    private var calm = 0

    /** Telegram said "retry after N": send more slowly from now on. */
    @Synchronized fun slowDown() {
        gapMs = minOf(MAX_GAP_MS, maxOf(SLOW_GAP_MS, gapMs * 2)); calm = 0
        dev.nostafobic.qefto.QeftoLog.w("limits", "Telegram asked Qefto to wait; gap between messages now ${gapMs} ms")
    }

    /** A message went through: after a long calm run, speed up a little (never below the start). */
    @Synchronized fun sent() {
        if (++calm < CALM_RUN) return
        calm = 0
        val before = gapMs
        gapMs = maxOf(START_GAP_MS, gapMs * 4 / 5)
        if (gapMs != before) dev.nostafobic.qefto.QeftoLog.i("limits", "$CALM_RUN messages without a wait; gap now ${gapMs} ms")
    }

    /** Back to the start (tests). */
    @Synchronized fun reset() { gapMs = START_GAP_MS; calm = 0 }
    /** The longest QEFTO waits out a single limit before reporting the upload as failed. */
    const val PATIENCE_S = 1_800
    /** While opening the cloud, a limit is waited out this long before QEFTO says what's wrong (beta13). */
    const val READ_PATIENCE_S = 20
}

/**
 * Whether [id] belongs to a message that isn't on Telegram's servers yet (still sending, failed, or local). TDLib
 * gives sent messages ids that are multiples of 2^20; a message still on its way has a temporary id with low bits set,
 * and gets a new one once sent (beta17: QEFTO once saved such temporary ids as files' locations).
 */
internal fun unsentMessageId(id: Long): Boolean = id and 0xFFFFFL != 0L

/** An error Telegram returned. [retryAfter] is set for flood limits ("Too Many Requests: retry after N"). */
class TelegramException(val code: Int, message: String) : Exception(message) {
    val retryAfter: Int? get() = Regex("retry after (\\d+)").find(message.orEmpty())?.groupValues?.get(1)?.toIntOrNull()
}

/**
 * Whether TDLib lists a downloaded copy (all of it, or a start) at [path] that isn't on disk (beta50). An upload's
 * message points at the temporary file QEFTO sent, which is deleted once it's sent.
 */
internal fun missingCopy(path: String?, complete: Boolean, prefix: Long, exists: (String) -> Boolean): Boolean =
    !path.isNullOrEmpty() && (complete || prefix > 0) && !exists(path)

/**
 * A thin coroutine wrapper over TDLib, Telegram's official client library (decision N-31). It signs in with the
 * user's own account; QEFTO has no server and no bot. TDLib's own log is turned off so nothing about the account
 * (codes, numbers, messages) is written to the phone's log.
 */
internal class Telegram(private val parameters: () -> TdApi.SetTdlibParameters) {
    private val ready = CompletableDeferred<Client>()
    private val listeners = CopyOnWriteArrayList<(TdApi.Object) -> Unit>()
    private val authState = MutableStateFlow<TdApi.AuthorizationState?>(null)
    val auth: StateFlow<TdApi.AuthorizationState?> = authState.asStateFlow()
    private val connectionState = MutableStateFlow<TdApi.ConnectionState?>(null)
    /** Whether TDLib is connected and caught up (Ready), still connecting or updating, or waiting for a network. */
    val connection: StateFlow<TdApi.ConnectionState?> = connectionState.asStateFlow()
    private val trafficState = MutableStateFlow(0L)
    /**
     * When file data last moved to or from Telegram (beta51, elapsed realtime, at most every 2 s). Downloads can keep
     * going while the main connection still says Connecting; the owner saw the cloud load under "No connection".
     */
    val traffic: StateFlow<Long> = trafficState.asStateFlow()
    private val moved = ConcurrentHashMap<Int, Long>()
    @Volatile var closed = false
        private set
    /** Telegram signed this client out (beta28): the session was ended, from another device or by Telegram. */
    @Volatile var loggedOut = false
        private set

    private val lock = Any()
    private var client: Client? = null
    private var parametersPending = false

    fun start() {
        // TDLib's own log stays off, except its warnings (level 2: no message contents, codes or queries) into the
        // beta log on test builds (beta15).
        val betaLog = dev.nostafobic.qefto.QeftoLog.tdlibLog()
        if (betaLog != null) runCatching {
            Client.execute(TdApi.SetLogStream(TdApi.LogStreamFile(betaLog, 2L shl 20, false)))
            Client.execute(TdApi.SetLogVerbosityLevel(2))
        } else runCatching { Client.execute(TdApi.SetLogVerbosityLevel(0)) }
        val created = Client.create({ update ->
            if (update is TdApi.UpdateFile) heard(update.file)
            if (update is TdApi.UpdateConnectionState) {
                connectionState.value = update.state
                dev.nostafobic.qefto.QeftoLog.i("tdlib", "connection: ${update.state.javaClass.simpleName.removePrefix("ConnectionState")}")
            }
            if (update is TdApi.UpdateAuthorizationState) {
                val state = update.authorizationState
                if (state is TdApi.AuthorizationStateWaitTdlibParameters) {
                    // The first update can arrive before Client.create returns.
                    val ready = synchronized(lock) { client ?: run { parametersPending = true; null } }
                    ready?.send(parameters()) {}
                }
                if (state is TdApi.AuthorizationStateLoggingOut) loggedOut = true
                if (state is TdApi.AuthorizationStateClosed) closed = true
                dev.nostafobic.qefto.QeftoLog.i("tdlib", "auth: ${state.javaClass.simpleName.removePrefix("AuthorizationState")}")
                authState.value = state
            }
            listeners.forEach { runCatching { it(update) } }
        }, null, null)
        val pending = synchronized(lock) { client = created; parametersPending.also { parametersPending = false } }
        if (pending) created.send(parameters()) {}
        ready.complete(created)
    }

    /** Calls [block] for every update until the returned function is called. */
    /** Notes file bytes that came or went since the last update for [file] (beta51). */
    private fun heard(file: TdApi.File) {
        val bytes = file.local.downloadedSize + file.remote.uploadedSize
        val before = moved.put(file.id, bytes)
        if (!file.local.isDownloadingActive && !file.remote.isUploadingActive) moved.remove(file.id)
        if (before == null || bytes <= before) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - trafficState.value >= 2_000) trafficState.value = now
    }

    fun listen(block: (TdApi.Object) -> Unit): () -> Unit {
        listeners += block
        return { listeners -= block }
    }

    /** Sends [function] without waiting for the answer (safe on TDLib's callback thread). */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun fire(function: TdApi.Function<*>) {
        if (ready.isCompleted) runCatching { ready.getCompleted().send(function) {} }
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun <T : TdApi.Object> send(function: TdApi.Function<T>): T {
        val client = ready.await()
        return suspendCancellableCoroutine { continuation ->
            client.send(function) { result ->
                if (result is TdApi.Error) {
                    // The request's name and Telegram's answer only, never its parameters (codes, numbers, text).
                    dev.nostafobic.qefto.QeftoLog.w("tdlib", "${function.javaClass.simpleName} failed: ${result.code} ${result.message}")
                    continuation.resumeWithException(TelegramException(result.code, result.message))
                } else continuation.resume(result as T)
            }
        }
    }

    /**
     * rc26 (owner's 8.37 GB): trims TDLib's own cache (pieces of files streamed or fetched, upload parts it kept) to
     * [keepBytes], the most recently used kept, and drops what wasn't used for [ttlS] seconds; nothing touched in the
     * last [immunityS] seconds goes. Every cloud file is in Telegram, so nothing here is the only copy. Returns the
     * cache's size after.
     */
    suspend fun trimCache(keepBytes: Long, ttlS: Int, immunityS: Int): Long =
        send(TdApi.OptimizeStorage(keepBytes, ttlS, -1, immunityS, null, null, null, false, 0)).size

    /** [send], waiting out Telegram's flood limits up to [patience] seconds in total (shown as a countdown). */
    suspend fun <T : TdApi.Object> sendPatiently(function: TdApi.Function<T>, patience: Int = TelegramLimits.PATIENCE_S): T =
        patiently(patience) { send(function) }

    /**
     * Runs [block], waiting and retrying while Telegram answers "retry after N" (cancelling stops the wait at once).
     * [onWait] hears each such answer's seconds (rc14-a: an upload part's timing for the beta log; it changes nothing).
     */
    suspend fun <T> patiently(patience: Int = TelegramLimits.PATIENCE_S, onWait: (Int) -> Unit = {}, block: suspend () -> T): T {
        var waited = 0
        while (true) {
            try { return block() } catch (e: TelegramException) {
                val wait = e.retryAfter ?: throw e
                runCatching { onWait(wait) }
                TelegramLimits.slowDown()
                if (waited + wait > patience) throw e
                waited += wait
                dev.nostafobic.qefto.QeftoLog.w("limits", "Waiting ${wait}s as Telegram asked (${waited}s of $patience waited so far)")
                TelegramLimits.until.value = System.currentTimeMillis() + wait * 1000L
                try { kotlinx.coroutines.delay(wait * 1000L + 500) } finally { TelegramLimits.until.value = 0 }
            }
        }
    }
}

/**
 * The cloud's bytes in the user's private "QEFTO Cloud" channel: log entries are text messages or the captions of
 * documents (beta14), and every file part and preview pack is a document. Telegram only ever receives ciphertext for
 * encrypted folders.
 */
internal class TelegramCloud(private val telegram: Telegram, val chatId: Long, premium: Boolean) : CloudBackend {
    override val maxPart: Long = if (premium) 3_990L shl 20 else 1_990L shl 20
    private val fetched = ConcurrentHashMap<Long, Int>()

    private val gate = kotlinx.coroutines.sync.Mutex()
    private var lastSend = 0L

    /** Keeps messages at least [TelegramLimits.gapMs] apart, so a batch of uploads doesn't hit Telegram's limit. */
    private suspend fun pace() = gate.withLock {
        val wait = lastSend + TelegramLimits.gapMs - System.currentTimeMillis()
        if (wait > 0) kotlinx.coroutines.delay(wait)
        lastSend = System.currentTimeMillis()
    }

    override suspend fun sendText(text: String): Long = telegram.patiently {
        pace(); awaitSent(TdApi.InputMessageText(TdApi.FormattedText(text, emptyArray()), TdApi.LinkPreviewOptions().apply { isDisabled = true }, false)) {}
    }.also { TelegramLimits.sent() }

    override suspend fun sendFile(file: File, caption: String?, progress: (Long) -> Unit): Long {
        // rc14-a (N-280): when this file is an upload part being timed, its timing for the beta log (UploadTrace).
        val part = UploadTrace.partFor(file)
        return telegram.patiently(onWait = { part?.flood(it) }) {
            pace(); part?.sending()
            awaitSent(TdApi.InputMessageDocument(TdApi.InputFileLocal(file.absolutePath), null, true, TdApi.FormattedText(caption.orEmpty(), emptyArray())), part, progress)
        }.also { TelegramLimits.sent() }
    }

    @Volatile private var captionMax = 0

    /** Telegram's caption limit for this account (1024 characters, more with Premium), asked once. */
    override suspend fun captionLimit(): Int {
        if (captionMax > 0) return captionMax
        val value = runCatching { (telegram.send(TdApi.GetOption("message_caption_length_max")) as? TdApi.OptionValueInteger)?.value?.toInt() }.getOrNull()
        return (value?.takeIf { it > 0 } ?: 1024).also { captionMax = it }
    }

    /** Sends [content] and waits until Telegram has stored it (uploads finish first). Cancelling stops the upload. */
    private suspend fun awaitSent(content: TdApi.InputMessageContent, part: UploadTrace.Part? = null, progress: (Long) -> Unit): Long {
        val done = CompletableDeferred<Long>()
        val temp = AtomicLong(0)
        val fileId = AtomicLong(0)
        val early = ConcurrentHashMap<Long, Any>()
        val stop = telegram.listen { update ->
            when (update) {
                is TdApi.UpdateMessageSendSucceeded -> if (update.message.chatId == chatId) {
                    if (temp.get() == update.oldMessageId) done.complete(update.message.id) else early[update.oldMessageId] = update.message.id
                }
                is TdApi.UpdateMessageSendFailed -> if (update.message.chatId == chatId) {
                    val error = TelegramException(update.error.code, update.error.message)
                    dev.nostafobic.qefto.QeftoLog.w("tdlib", "Sending to the cloud channel failed: ${update.error.code} ${update.error.message}")
                    if (temp.get() == update.oldMessageId) part?.sendFailed()
                    // Fire and forget: this runs on TDLib's own thread, which must never wait for an answer.
                    if (error.retryAfter != null) telegram.fire(TdApi.DeleteMessages(chatId, longArrayOf(update.message.id), true))
                    if (temp.get() == update.oldMessageId) done.completeExceptionally(error) else early[update.oldMessageId] = error
                }
                is TdApi.UpdateFile -> if (fileId.get() != 0L && update.file.id.toLong() == fileId.get()) {
                    progress(update.file.remote.uploadedSize)
                    part?.uploading(update.file.remote.uploadedSize, update.file.size, update.file.remote.isUploadingCompleted)
                }
            }
        }
        try {
            val message = telegram.sendPatiently(TdApi.SendMessage().apply {
                chatId = this@TelegramCloud.chatId
                options = TdApi.MessageSendOptions().apply { disableNotification = true }
                inputMessageContent = content
            })
            if (message.sendingState == null) return message.id
            (message.content as? TdApi.MessageDocument)?.document?.document?.id?.let { fileId.set(it.toLong()) }
            temp.set(message.id)
            when (val result = early.remove(message.id)) {
                is Long -> return result
                is Throwable -> throw result
            }
            return done.await()
        } catch (e: CancellationException) {
            val pending = temp.get()
            if (pending != 0L) withContext(NonCancellable) { runCatching { telegram.send(TdApi.DeleteMessages(chatId, longArrayOf(pending), true)) } }
            throw e
        } finally { stop() }
    }

    override suspend fun fetch(id: Long, progress: (Long) -> Unit): File {
        val message = try { telegram.send(TdApi.GetMessage(chatId, id)) } catch (e: TelegramException) {
            if (e.code != 404) throw e
            // TDLib can say "not found" before it has loaded that part of the channel: look around the message before
            // calling it missing (beta16).
            telegram.send(TdApi.GetChatHistory(chatId, id, -1, 3, false)).messages.firstOrNull { it.id == id }
                ?: throw CloudPartMissingException(id).also { dev.nostafobic.qefto.QeftoLog.w("cloud", "Message $id isn't in the channel any more") }
        }
        val document = (message.content as? TdApi.MessageDocument)?.document?.document ?: throw CloudTransferException(msg("A part of this file is missing from the channel."))
        fetched[id] = document.id
        val stop = telegram.listen { if (it is TdApi.UpdateFile && it.file.id == document.id) progress(it.file.local.downloadedSize) }
        try {
            val file = telegram.send(TdApi.DownloadFile(document.id, 16, 0, 0, true))
            if (!file.local.isDownloadingCompleted) throw CloudTransferException(msg("The download stopped before it finished."))
            return File(file.local.path)
        } catch (e: CancellationException) {
            withContext(NonCancellable) { runCatching { telegram.send(TdApi.CancelDownloadFile(document.id, false)) } }
            throw e
        } finally { stop() }
    }

    override suspend fun release(id: Long) {
        documents.remove(id)
        val file = fetched.remove(id) ?: return
        runCatching { telegram.send(TdApi.DeleteFile(file)) }
    }

    /** The document in message [id], looked up once (beta32, for streaming). */
    private val documents = ConcurrentHashMap<Long, TdApi.File>()
    private val gates = ConcurrentHashMap<Int, kotlinx.coroutines.sync.Mutex>()

    private suspend fun document(id: Long): TdApi.File = documents[id] ?: run {
        val message = try { telegram.send(TdApi.GetMessage(chatId, id)) } catch (e: TelegramException) {
            if (e.code != 404) throw e
            telegram.send(TdApi.GetChatHistory(chatId, id, -1, 3, false)).messages.firstOrNull { it.id == id }
                ?: throw CloudPartMissingException(id)
        }
        val file = (message.content as? TdApi.MessageDocument)?.document?.document ?: throw CloudTransferException(msg("A part of this file is missing from the channel."))
        documents[id] = file
        fetched[id] = file.id
        file
    }

    override suspend fun partSize(id: Long): Long = document(id).let { if (it.size > 0) it.size else it.expectedSize }

    /**
     * Downloads only [offset]..[offset]+[length] of the document, then reads those bytes from TDLib's copy (beta32).
     * beta35: what the player waits for is asked for alone (nothing else competes for the connection), and only once
     * it's here are the next [ahead] bytes asked for, in the background. It wakes as soon as TDLib reports progress
     * instead of checking on a timer. One request at a time per document: TDLib keeps one download range per file.
     * If nothing arrives for a while the request is sent again; after two minutes it gives up.
     */
    override suspend fun readRange(id: Long, offset: Long, length: Int, ahead: Long): ByteArray {
        val file = document(id)
        val gate = gates.getOrPut(file.id) { kotlinx.coroutines.sync.Mutex() }
        return gate.withLock {
            // beta50 (owner: a song couldn't be played right after its upload, later it could). An upload's message keeps
            // QEFTO's temporary copy as its downloaded file, and that copy is deleted once sent, so the check below said
            // "all here" and reading failed until TDLib noticed. A copy that isn't on disk is forgotten first.
            if (checked.add(file.id)) forgetMissingCopy(file.id)
            try { range(file, offset, length, ahead) } catch (e: TelegramException) {
                // Read failed though TDLib said the bytes were here: forget its copy and download this part again, once.
                dev.nostafobic.qefto.QeftoLog.w("cloud", "Reading message $id from TDLib's copy failed (${e.code}); downloading it again")
                runCatching { telegram.send(TdApi.DeleteFile(file.id)) }
                range(file, offset, length, ahead)
            }
        }
    }

    /** Files whose local copy was checked this session (beta50). */
    private val checked: MutableSet<Int> = ConcurrentHashMap.newKeySet()

    /** Tells TDLib to forget its copy of [fileId] when [missingCopy] says it isn't really there (beta50). */
    private suspend fun forgetMissingCopy(fileId: Int) {
        val now = runCatching { telegram.send(TdApi.GetFile(fileId)) }.getOrNull() ?: return
        val local = now.local ?: return
        if (missingCopy(local.path, local.isDownloadingCompleted, local.downloadedPrefixSize) { File(it).exists() }) {
            dev.nostafobic.qefto.QeftoLog.i("cloud", "TDLib listed a copy that's gone (file $fileId); fetching from Telegram")
            runCatching { telegram.send(TdApi.DeleteFile(fileId)) }
        }
    }

    /** [length] bytes at [offset], downloaded first when TDLib's copy doesn't have them yet. */
    private suspend fun range(file: TdApi.File, offset: Long, length: Int, ahead: Long): ByteArray {
        suspend fun have() = runCatching { telegram.send(TdApi.GetFileDownloadedPrefixSize(file.id, offset)).size }.getOrDefault(0L)
        var got = have()
        if (got < length) {
            val wake = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
            val stop = telegram.listen { if (it is TdApi.UpdateFile && it.file.id == file.id) wake.trySend(Unit) }
            try {
                telegram.send(TdApi.DownloadFile(file.id, 32, offset, length.toLong(), false))
                val started = System.currentTimeMillis()
                var moved = started
                while (got < length) {
                    kotlinx.coroutines.withTimeoutOrNull(250) { wake.receive() }
                    val now = have()
                    val time = System.currentTimeMillis()
                    if (now > got) moved = time
                    got = now
                    if (got >= length) break
                    if (time - started > 120_000) throw CloudTransferException(msg("Telegram didn't send this part of the file in time."))
                    // Stalled (another range took over, or the connection dropped): ask again.
                    if (time - moved > 4_000) { moved = time; runCatching { telegram.send(TdApi.DownloadFile(file.id, 32, offset, length.toLong(), false)) } }
                }
            } finally { stop() }
        }
        val data = telegram.send(TdApi.ReadFilePart(file.id, offset, length.toLong())).data
        // Keep what comes next arriving while this is played.
        if (ahead > 0 && offset + length < file.size.coerceAtLeast(file.expectedSize))
            runCatching { telegram.send(TdApi.DownloadFile(file.id, 16, offset + length, ahead, false)) }
        return data
    }

    override suspend fun delete(ids: List<Long>) {
        ids.distinct().chunked(100).forEach { telegram.sendPatiently(TdApi.DeleteMessages(chatId, it.toLongArray(), true)) }
    }

    override suspend fun texts(after: Long): List<Pair<Long, String>> {
        val out = ArrayList<Pair<Long, String>>()
        val seen = HashSet<Long>()
        var from = 0L
        var empty = 0
        while (true) {
            val raw = telegram.sendPatiently(TdApi.GetChatHistory(chatId, from, 0, 100, false)).messages
            val batch = raw.filter { seen.add(it.id) }
            if (batch.isEmpty()) {
                // Right after it starts, TDLib may answer with only the message it already has (the one asked from)
                // while it loads older ones; ask again a few times before deciding this is the start of the channel.
                if (raw.isEmpty() || ++empty > 3) break
                kotlinx.coroutines.delay(400L * empty)
                continue
            }
            empty = 0
            var reached = false
            for (m in batch) {
                if (m.id <= after) { reached = true; break }
                // A message still sending (QEFTO's own upload, with its entry in the caption) shows in the history under a
                // temporary id; reading it then saved that id as the file's location. Only sent messages count (beta17).
                if (m.sendingState != null || unsentMessageId(m.id)) continue
                when (val content = m.content) {
                    is TdApi.MessageText -> out += m.id to content.text.text
                    // An upload's log entry rides in its file's caption, and a preview pack's in its own (beta14).
                    is TdApi.MessageDocument -> content.caption?.text?.takeIf { it.isNotEmpty() }?.let { out += m.id to it }
                }
            }
            if (reached) break
            from = batch.last().id
        }
        return out.asReversed()
    }

    /** The pinned text message, or null when nothing is pinned. Limits are waited out briefly; other errors are thrown. */
    override suspend fun messages(): List<ChannelMessage> {
        val out = ArrayList<ChannelMessage>()
        val seen = HashSet<Long>()
        var from = 0L
        var empty = 0
        while (true) {
            val raw = telegram.sendPatiently(TdApi.GetChatHistory(chatId, from, 0, 100, false)).messages
            val batch = raw.filter { seen.add(it.id) }
            if (batch.isEmpty()) {
                if (raw.isEmpty() || ++empty > 3) break
                kotlinx.coroutines.delay(400L * empty); continue
            }
            empty = 0
            for (m in batch) {
                if (m.sendingState != null || unsentMessageId(m.id)) continue
                when (val content = m.content) {
                    is TdApi.MessageText -> out += ChannelMessage(m.id, content.text.text, false, m.date * 1000L)
                    is TdApi.MessageDocument -> out += ChannelMessage(m.id, content.caption?.text?.takeIf { it.isNotEmpty() }, true, m.date * 1000L)
                    else -> out += ChannelMessage(m.id, null, false, m.date * 1000L)
                }
            }
            from = batch.last().id
        }
        return out.asReversed()
    }

    override suspend fun pinned(): Pair<Long, String>? = message(TdApi.GetChatPinnedMessage(chatId))

    /** Message [id] if it's text, or null when it's gone or isn't text. Other errors (limits, network) are thrown. */
    suspend fun text(id: Long): Pair<Long, String>? = message(TdApi.GetMessage(chatId, id))

    private suspend fun message(function: TdApi.Function<TdApi.Message>): Pair<Long, String>? {
        val m = try { telegram.sendPatiently(function, TelegramLimits.READ_PATIENCE_S) }
        catch (e: TelegramException) { if (e.code == 404 || e.code == 400) return null else throw e }
        return (m.content as? TdApi.MessageText)?.let { m.id to it.text.text }
    }

    override suspend fun pin(id: Long) { telegram.send(TdApi.PinChatMessage(chatId, id, true, false)) }

    /**
     * 2.1.0-rc6 (N-342 Q2 C): a text message's text, or a document's caption, replaced by [text]. Telegram answers an
     * edit with the message as it now is on its side: that answer is read back before it counts.
     */
    override suspend fun relabel(id: Long, text: String): Boolean {
        val m = try { telegram.sendPatiently(TdApi.GetMessage(chatId, id), TelegramLimits.READ_PATIENCE_S) }
            catch (e: TelegramException) { if (e.code == 404 || e.code == 400) return false else throw e }
        val words = TdApi.FormattedText(text, emptyArray())
        val edited = try {
            when (m.content) {
                is TdApi.MessageText -> telegram.sendPatiently(TdApi.EditMessageText(chatId, id, null,
                    TdApi.InputMessageText(words, TdApi.LinkPreviewOptions().apply { isDisabled = true }, false)))
                is TdApi.MessageDocument -> telegram.sendPatiently(TdApi.EditMessageCaption(chatId, id, null, words, false))
                else -> return false
            }
        } catch (e: TelegramException) { if (e.code == 400 || e.code == 403 || e.code == 404) return false else throw e }
        return when (val content = edited.content) {
            is TdApi.MessageText -> content.text.text == text
            is TdApi.MessageDocument -> content.caption?.text == text
            else -> false
        }
    }
}
