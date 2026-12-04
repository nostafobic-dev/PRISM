package dev.nostafobic.prism

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dev.nostafobic.prism.watch.WatchLink
import dev.nostafobic.prism.watch.WatchTrust
import dev.nostafobic.prism.watch.watchName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.cancellation.CancellationException

/**
 * Another phone's Receive screen (beta11): "https://192.168.1.5:7743/#ca=…&pair=ABCD2345". Its QR code carries the
 * address, the fingerprint of that phone's own certificate authority, and its current pairing code. Typed by hand,
 * the address alone is enough; the fingerprint is then checked by eye and the code typed.
 */
internal data class PhoneLink(val base: String, val ca: String?, val code: String?) {
    val hostPort get() = base.removePrefix("https://")
    val watch get() = WatchLink(base, "", ca)

    companion object {
        private val pattern = Regex("""^(?:https://)?([A-Za-z0-9.\-]+|\[[0-9a-fA-F:]+])(?::(\d{1,5}))?/?(?:#(.*))?$""")

        fun parse(text: String): PhoneLink? {
            val clean = text.trim().substringBefore(' ').substringBefore('\n')
            if (clean.isEmpty() || "/b/" in clean) return null
            val (host, port, fragment) = pattern.find(clean)?.destructured ?: return null
            if (!host.any(Char::isLetterOrDigit)) return null
            val p = if (port.isEmpty()) Preferences.HUB_PORT else port.toIntOrNull() ?: return null
            if (p !in 1..65535) return null
            val params = fragment.split('&').mapNotNull { part -> part.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
            val ca = params["ca"]?.replace(":", "")?.lowercase()?.takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
            val code = params["pair"]?.uppercase()?.takeIf { it.length == 8 && it.all { c -> c in 'A'..'Z' || c in '0'..'9' } }
            return PhoneLink("https://$host:$p", ca, code)
        }

        /** What this phone's Receive screen shows as a QR code. */
        fun of(url: String, fingerprint: String, code: String): String =
            url.removeSuffix("/") + "/#ca=" + HubTrust.plainHex(fingerprint) + "&pair=" + code
    }
}

/**
 * Sends files from this phone to another PRISM phone's Receive screen on the same network (beta11, owner: Share =
 * Send + Receive). This phone talks to the other phone's hub like a paired browser does: it pairs with that phone's
 * code, offers each file, uploads it in 1 MiB chunks over HTTPS and asks the other phone to check its SHA-256. The
 * other phone's certificate is trusted only if its authority matches the fingerprint in the QR code, or the one the
 * user compared by eye. This phone's own hub doesn't need to run. Cancelling stops at once and withdraws the offer.
 */
internal object PhoneSend {
    sealed interface State {
        data object Idle : State
        data class Connecting(val link: PhoneLink) : State
        /** The address was typed, so its fingerprint must be compared with the other phone's before going on. */
        data class Confirm(val link: PhoneLink, val ca: String, val code: String) : State
        data class Connected(val link: PhoneLink) : State
        data class Failed(val message: String) : State
    }

    data class Item(val key: Long, val name: String, val size: Long, val sent: Long = 0, val status: Status = Status.Waiting,
        val code: String = "", val message: String = "") {
        val progress get() = if (size > 0) (sent.toFloat() / size).coerceIn(0f, 1f) else 0f
    }

    enum class Status { Waiting, NeedsCode, Sending, Checking, Done, Failed, Cancelled }

    private val stateFlow = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = stateFlow.asStateFlow()
    private val itemsFlow = MutableStateFlow<List<Item>>(emptyList())
    val items: StateFlow<List<Item>> = itemsFlow.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var job: Job? = null
    @Volatile private var current: String? = null
    private var next = 0L

    val sending get() = job?.isActive == true

    init {
        // The beta log: connection steps and errors, never the address's pairing code.
        scope.launch {
            stateFlow.collect { state ->
                PrismLog.i("send", when (state) {
                    is State.Failed -> "Sending to a phone: Failed · ${state.message}"
                    is State.Connecting -> "Sending to a phone: connecting to ${state.link.hostPort}"
                    is State.Connected -> "Sending to a phone: connected to ${state.link.hostPort}"
                    else -> "Sending to a phone: ${state.javaClass.simpleName}"
                })
            }
        }
    }

    /** A file to send: its name, its size (-1 when unknown), its type, and a way to read it from the start. */
    class Source(val name: String, val size: Long, val mime: String, val open: () -> InputStream)

    /** Checks the other phone, then pairs with [code] under this phone's name. */
    fun connect(context: Context, link: PhoneLink, code: String) = connect(watchName(context), link, code)

    /** The user compared the fingerprint and it matches. */
    fun confirm(context: Context, step: State.Confirm) = confirm(watchName(context), step)

    /** Checks the other phone, then pairs as [name] with [code]. A link without a fingerprint stops at [State.Confirm]. */
    fun connect(name: String, link: PhoneLink, code: String) {
        if (sending) return
        stateFlow.value = State.Connecting(link)
        scope.launch {
            stateFlow.value = try {
                WatchTrust.install()
                val ca = WatchTrust.fingerprint(link.watch)
                when {
                    link.ca == null -> State.Confirm(link, ca, code)
                    link.ca != ca -> State.Failed("The phone at ${link.hostPort} isn't the one in this QR code. Scan it again on the other phone.")
                    else -> pair(name, link, ca, code)
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { State.Failed(friendly(e)) }
        }
    }

    fun confirm(name: String, step: State.Confirm) {
        stateFlow.value = State.Connecting(step.link)
        scope.launch {
            stateFlow.value = try { pair(name, step.link, step.ca, step.code) }
            catch (e: CancellationException) { throw e } catch (e: Exception) { State.Failed(friendly(e)) }
        }
    }

    private suspend fun pair(name: String, link: PhoneLink, ca: String, code: String): State {
        WatchTrust.trust(link.watch, ca)
        call(link, "POST", "/api/pair", JSONObject().put("name", name).put("code", code))
        return State.Connected(link.copy(ca = ca, code = null))
    }

    /** Sends the files at [uris] one after another to the connected phone. */
    fun send(context: Context, uris: List<Uri>) {
        val resolver = context.applicationContext.contentResolver
        send(uris.map { uri ->
            val (name, size) = runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
                    if (it.moveToFirst()) (it.getString(0) ?: "file") to (if (it.isNull(1)) -1L else it.getLong(1)) else null
                }
            }.getOrNull() ?: ((uri.lastPathSegment ?: "file") to -1L)
            Source(name, size, resolver.getType(uri) ?: GrabFiles.mimeType(name)) {
                requireNotNull(resolver.openInputStream(uri)) { "This file can't be opened." }
            }
        })
    }

    /** Sends [sources] one after another to the connected phone, after anything already queued. */
    fun send(sources: List<Source>) {
        val link = (stateFlow.value as? State.Connected)?.link ?: return
        val queued = sources.map { source -> source to Item(next++, sanitizeName(source.name), source.size) }
        itemsFlow.update { it.filter { i -> i.status !in setOf(Status.Done, Status.Cancelled) } + queued.map { q -> q.second } }
        val previous = job
        job = scope.launch {
            previous?.join()
            for ((source, item) in queued) {
                if (itemsFlow.value.none { it.key == item.key && it.status == Status.Waiting }) continue
                try { upload(link, source, item) }
                catch (e: CancellationException) {
                    withdraw(link)
                    mark(item.key) { it.copy(status = Status.Cancelled, message = "Stopped") }
                    itemsFlow.update { all -> all.map { if (it.status == Status.Waiting) it.copy(status = Status.Cancelled, message = "Stopped") else it } }
                    throw e
                } catch (e: Exception) {
                    PrismLog.w("send", "Sending a file (${item.size} bytes) failed: ${friendly(e)}", e)
                    withdraw(link)
                    mark(item.key) { it.copy(status = Status.Failed, message = friendly(e)) }
                    if (e is HttpFailure && e.status == 401) {
                        stateFlow.value = State.Failed("The other phone ended this connection. Pair again with its new code.")
                        break
                    }
                }
            }
        }
    }

    private suspend fun upload(link: PhoneLink, source: Source, item: Item) {
        // The real size when the provider didn't say: count it once.
        val size = item.size.takeIf { it >= 0 } ?: withContext(Dispatchers.IO) { source.open().use { input -> count(input) } }
        mark(item.key) { it.copy(size = size) }
        val offer = call(link, "POST", "/api/action", JSONObject().put("op", "offer").put("to", "host").put("name", item.name)
            .put("size", size).put("mime", source.mime).put("sha256", ""))
        val id = offer.getString("id")
        current = id
        // The other phone takes it at once while its Receive screen is open; otherwise it accepts with the code.
        var status = offerStatus(link, id)
        if (status == "pending") mark(item.key) { it.copy(status = Status.NeedsCode, code = offer.optString("code")) }
        while (status == "pending") { delay(1000); status = offerStatus(link, id) }
        if (status !in setOf("accepted", "transferring")) throw IOException(when (status) {
            "declined" -> "The other phone declined it."
            "expired" -> "Not accepted in time."
            else -> "The other phone can't take it now."
        })
        mark(item.key) { it.copy(status = Status.Sending, code = "") }
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(1024 * 1024)
        var offset = 0L
        withContext(Dispatchers.IO) {
            source.open().use { input ->
                while (offset < size) {
                    ensureActive()
                    val count = fill(input, buffer, minOf(buffer.size.toLong(), size - offset).toInt())
                    if (count <= 0) throw IOException("The file got shorter while sending.")
                    hash.update(buffer, 0, count)
                    offset = chunk(link, id, offset, buffer, count)
                    mark(item.key) { it.copy(sent = offset) }
                }
            }
        }
        mark(item.key) { it.copy(status = Status.Checking) }
        call(link, "POST", "/api/action", JSONObject().put("op", "finish").put("id", id).put("sha256", hex(hash.digest())), readTimeout = 600_000)
        current = null
        PrismLog.i("send", "Sent a file ($size bytes)")
        mark(item.key) { it.copy(status = Status.Done, sent = size) }
    }

    private suspend fun offerStatus(link: PhoneLink, id: String): String {
        val offers = call(link, "GET", "/api/state").optJSONArray("offers") ?: return "expired"
        for (i in 0 until offers.length()) offers.getJSONObject(i).takeIf { it.optString("id") == id }?.let { return it.optString("status") }
        return "expired"
    }

    /** Takes back an unfinished offer so the other phone frees its space at once. */
    private fun withdraw(link: PhoneLink) {
        val id = current ?: return
        current = null
        scope.launch { runCatching { call(link, "POST", "/api/action", JSONObject().put("op", "decline").put("id", id)) } }
    }

    /** Stops the file being sent and everything after it. */
    fun cancel() { job?.cancel() }

    /** Forgets the other phone. Its session ends on its own after four hours, or when it disconnects this phone. */
    fun disconnect() {
        cancel()
        stateFlow.value = State.Idle
    }

    fun clearFinished() = itemsFlow.update { all -> all.filter { it.status in setOf(Status.Waiting, Status.NeedsCode, Status.Sending, Status.Checking) } }

    private fun mark(key: Long, change: (Item) -> Item) = itemsFlow.update { all -> all.map { if (it.key == key) change(it) else it } }

    private fun count(input: InputStream): Long {
        val buffer = ByteArray(256 * 1024)
        var total = 0L
        while (true) { val n = input.read(buffer); if (n < 0) return total; total += n }
    }

    private fun fill(input: InputStream, buffer: ByteArray, want: Int): Int {
        var got = 0
        while (got < want) { val n = input.read(buffer, got, want - got); if (n < 0) break; got += n }
        return got
    }

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    private class HttpFailure(val status: Int, message: String) : IOException(message)

    private fun friendly(e: Throwable): String = when (e) {
        is HttpFailure -> e.message.orEmpty()
        is java.net.SocketTimeoutException, is java.net.ConnectException, is java.net.NoRouteToHostException ->
            "Couldn't reach the other phone. Check that both are on the same Wi-Fi and its Receive screen is open."
        is javax.net.ssl.SSLException -> "The other phone's connection couldn't be verified."
        else -> e.message?.takeIf { it.isNotBlank() } ?: "Sending failed."
    }

    private suspend fun chunk(link: PhoneLink, id: String, offset: Long, data: ByteArray, count: Int): Long = withContext(Dispatchers.IO) {
        val connection = URL("${link.base}/api/chunk/$id?offset=$offset").openConnection() as HttpsURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 8000; connection.readTimeout = 60_000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/octet-stream")
        connection.setRequestProperty("X-PRISM", "1")
        connection.setRequestProperty("Origin", link.base)
        connection.setFixedLengthStreamingMode(count)
        connection.outputStream.use { it.write(data, 0, count) }
        read(connection).getLong("offset")
    }

    private suspend fun call(link: PhoneLink, method: String, path: String, body: JSONObject? = null, readTimeout: Int = 20_000): JSONObject =
        withContext(Dispatchers.IO) {
            val connection = URL(link.base + path).openConnection() as HttpsURLConnection
            connection.requestMethod = method
            connection.connectTimeout = 8000; connection.readTimeout = readTimeout
            connection.setRequestProperty("Accept", "application/json")
            if (body != null) {
                val bytes = body.toString().toByteArray()
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                // The hub takes changes only from its own origin, as a browser on its page would send them.
                connection.setRequestProperty("X-PRISM", "1")
                connection.setRequestProperty("Origin", link.base)
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            read(connection)
        }

    /** Reads the answer whole, so the connection can be used again for the next chunk. */
    private fun read(connection: HttpsURLConnection): JSONObject {
        try {
            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
            if (code !in 200..299) throw HttpFailure(code, json.optString("error").ifBlank { "The other phone said no ($code)." })
            return json
        } catch (e: IOException) { connection.disconnect(); throw e }
    }
}
