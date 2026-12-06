package dev.nostafobic.prism

import android.content.Context
import dev.nostafobic.prism.watch.WatchLink
import dev.nostafobic.prism.watch.WatchTrust
import dev.nostafobic.prism.watch.watchName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.cancellation.CancellationException

/**
 * Another phone's Receive screen (beta11): "http://192.168.1.5:7743/#ca=…&pair=ABCD2345". Its QR code carries the
 * address, the fingerprint of that phone's own certificate authority, and its current pairing code. Typed by hand,
 * the address alone is enough; the fingerprint is then checked by eye and the code typed. Since beta71 the QR code
 * says http:// so a browser that scans it opens the hub without a certificate warning (N-161); PRISM itself always
 * connects with https:// and the pinned certificate, whatever the code says.
 */
internal data class PhoneLink(val base: String, val ca: String?, val code: String?) {
    val hostPort get() = base.removePrefix("https://")
    val watch get() = WatchLink(base, "", ca)

    companion object {
        private val pattern = Regex("""^(?:https?://)?([A-Za-z0-9.\-]+|\[[0-9a-fA-F:]+])(?::(\d{1,5}))?/?(?:#(.*))?$""")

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
 * This phone joined to another phone's hub (beta11; beta59, owner: pairing happens once, in Hub › Connect). It talks
 * to that hub like a paired browser does: it pairs with that phone's code, then [Sharing] sends and receives through
 * it. The other phone's certificate is trusted only if its authority matches the fingerprint in the QR code, or the
 * one the user compared by eye. This phone's own hub doesn't need to run.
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

    private val stateFlow = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = stateFlow.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        // The beta log: connection steps and errors, never the address's pairing code.
        scope.launch {
            stateFlow.collect { state ->
                PrismLog.i("send", when (state) {
                    is State.Failed -> "Joined hub: Failed · ${state.message}"
                    is State.Connecting -> "Joined hub: connecting to ${state.link.hostPort}"
                    is State.Connected -> "Joined hub: connected to ${state.link.hostPort}"
                    else -> "Joined hub: ${state.javaClass.simpleName}"
                })
            }
        }
    }

    /** Checks the other phone, then pairs with [code] under this phone's name. */
    fun connect(context: Context, link: PhoneLink, code: String) = connect(watchName(context), link, code)

    /** The user compared the fingerprint and it matches. */
    fun confirm(context: Context, step: State.Confirm) = confirm(watchName(context), step)

    /** Checks the other phone, then pairs as [name] with [code]. A link without a fingerprint stops at [State.Confirm]. */
    fun connect(name: String, link: PhoneLink, code: String) {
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
        // beta59: "app" tells the hub this is a PRISM phone, which takes files sent to it by itself.
        call(link, "POST", "/api/pair", JSONObject().put("name", name).put("code", code).put("app", true))
        return State.Connected(link.copy(ca = ca, code = null))
    }

    /** Forgets the other phone. Its session ends on its own after four hours, or when it disconnects this phone. */
    fun disconnect() { stateFlow.value = State.Idle }

    /** The other phone ended this phone's session (it answered 401). */
    fun ended() {
        if (stateFlow.value is State.Connected) stateFlow.value = State.Failed("The other phone ended this connection. Connect again with its new code.")
    }

    internal fun count(input: InputStream): Long {
        val buffer = ByteArray(256 * 1024)
        var total = 0L
        while (true) { val n = input.read(buffer); if (n < 0) return total; total += n }
    }

    internal fun fill(input: InputStream, buffer: ByteArray, want: Int): Int {
        var got = 0
        while (got < want) { val n = input.read(buffer, got, want - got); if (n < 0) break; got += n }
        return got
    }

    internal class HttpFailure(val status: Int, message: String) : IOException(message)

    internal fun friendly(e: Throwable): String = when (e) {
        is HttpFailure -> e.message.orEmpty()
        is java.net.SocketTimeoutException, is java.net.ConnectException, is java.net.NoRouteToHostException ->
            "Couldn't reach the other phone. Check that both are on the same network and its hub is on."
        is javax.net.ssl.SSLException -> "The other phone's connection couldn't be verified."
        else -> e.message?.takeIf { it.isNotBlank() } ?: "Sending failed."
    }

    internal suspend fun chunk(link: PhoneLink, id: String, offset: Long, data: ByteArray, count: Int): Long = withContext(Dispatchers.IO) {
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

    internal suspend fun call(link: PhoneLink, method: String, path: String, body: JSONObject? = null, readTimeout: Int = 20_000): JSONObject =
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
    internal fun read(connection: HttpsURLConnection): JSONObject {
        try {
            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
            if (code !in 200..299) throw HttpFailure(code, json.optString("error").ifBlank { "The other phone said no ($code)." })
            return json
        } catch (e: IOException) { connection.disconnect(); throw e }
    }
}
