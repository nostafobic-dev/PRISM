package dev.nostafobic.qefto

import android.content.Context
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.watch.WatchLink
import dev.nostafobic.qefto.watch.WatchTrust
import dev.nostafobic.qefto.watch.watchName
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
 * Another phone's Receive screen (beta11): "http://192.168.1.5:31125/#ca=…&pair=ABCD2345". Its QR code carries the
 * address, the fingerprint of that phone's own certificate authority, and its current pairing code. Typed by hand,
 * the address (or the hub's name, `qefto.local`) and the code are enough: since 2.0.1 part 4 the code itself proves the
 * other phone ([HubPake]), so there's no fingerprint to compare by eye. Since beta71 the QR code says http:// so a
 * browser that scans it opens the hub without a certificate warning (N-161), or https:// with "Encrypted browsers only" on
 * (N-410); QEFTO itself always connects with https://
 * and the pinned certificate, whatever the code says.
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
 * to that hub like a paired browser does, then [Sharing] sends and receives through it. 2.0.1 part 4 (N-320): it pairs
 * by proving the code with EC J-PAKE ([HubPake]), and trusts the other phone's certificate authority only once that
 * phone has proved the code too, on the very connection that served it (and, from a QR code, only if it's the one the
 * code names). This phone's own hub doesn't need to run.
 */
internal object PhoneSend {
    sealed interface State {
        data object Idle : State
        data class Connecting(val link: PhoneLink) : State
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
                QeftoLog.i("send", when (state) {
                    is State.Failed -> "Joined hub: Failed · ${state.message}"
                    is State.Connecting -> "Joined hub: connecting to ${state.link.hostPort}"
                    is State.Connected -> "Joined hub: connected to ${state.link.hostPort}"
                    else -> "Joined hub: ${state.javaClass.simpleName}"
                })
            }
        }
    }

    /** Finds the other phone, then pairs with [code] under this phone's name. */
    fun connect(context: Context, link: PhoneLink, code: String) = connect(watchName(context), link, code)

    /**
     * Finds the other phone (a `.local` name becomes its address, [HubName.reach]), then pairs as [name] by proving
     * [code] ([HubPake]). A QR code's fingerprint ([PhoneLink.ca]) must also match the authority that phone serves.
     */
    fun connect(name: String, link: PhoneLink, code: String) {
        stateFlow.value = State.Connecting(link)
        scope.launch {
            stateFlow.value = try {
                WatchTrust.install()
                val target = HubName.reach(link)
                val paired = withContext(Dispatchers.IO) { pake(target, name, code) }
                WatchTrust.trust(target.watch, paired.ca)
                WatchTrust.keep(target.hostPort, SESSION_COOKIE, paired.session)
                State.Connected(target.copy(ca = paired.ca, code = null))
            } catch (e: CancellationException) { throw e } catch (e: Exception) { State.Failed(friendly(e)) }
        }
    }

    /** The cookie a hub's encrypted sessions use ([HubHttp]); a PAKE pairing hands its key over sealed instead. */
    internal const val SESSION_COOKIE = "__Host-qefto"

    internal class Paired(val ca: String, val session: String)

    /**
     * The phone's side of [HubPake] against the hub at [link]: three steps over HTTPS, each answer read with the chain
     * its connection served. The certificate is accepted for these steps only if it's signed by the authority it comes
     * with; it's trusted for good ([WatchTrust.trust]) only once the hub has proved the code on that chain. This phone
     * proves the code first, so a stranger posing as the hub learns only whether one guess was right.
     */
    internal fun pake(link: PhoneLink, name: String, code: String): Paired {
        val me = HubPake.participant(HubPake.PHONE, code)
        val first = pakeStep(link, JSONObject().put("step", 1).put("name", name).put("round1", HubPake.round1(me.createRound1PayloadToSend())), first = true)
        val ca = WatchTrust.sha256(first.chain.last() as java.security.cert.X509Certificate)
        if (link.ca != null && link.ca != ca)
            throw HttpFailure(403, msg("The phone at {} isn't the one in this QR code. Scan it again on the other phone.", link.hostPort))
        val run = first.json.getString("id")
        val second = try {
            me.validateRound1PayloadReceived(HubPake.round1(first.json.getJSONObject("round1")))
            pakeStep(link, JSONObject().put("step", 2).put("id", run).put("round2", HubPake.round2(me.createRound2PayloadToSend())))
                .also { me.validateRound2PayloadReceived(HubPake.round2(it.json.getJSONObject("round2"))) }
        } catch (e: HttpFailure) { throw e } catch (e: IOException) { throw e } catch (e: Exception) {
            throw HttpFailure(403, msg("The other phone's answer isn't valid. Connect again."))
        }
        val keying = me.calculateKeyingMaterial()
        val binding = HubPake.binding(second.chain)
        if (!HubPake.binding(first.chain).contentEquals(binding)) throw HttpFailure(403, NOT_PROVED)
        // This phone proves the code first; the hub counts a wrong proof and shows a new code (owner), and proves
        // the code back only to a phone that knew it.
        val third = try {
            pakeStep(link, JSONObject().put("step", 3).put("id", run).put("confirm", HubPake.confirmation(keying, HubPake.PHONE, binding)))
        } catch (e: HttpFailure) { throw if (e.status == 403) HttpFailure(403, WRONG_CODE) else e }
        if (!HubPake.binding(third.chain).contentEquals(binding) || !HubPake.confirms(keying, HubPake.HUB, binding, third.json.optString("confirm")))
            throw HttpFailure(403, NOT_PROVED)
        return Paired(ca, HubPake.open(keying, binding, third.json.getJSONObject("session")))
    }

    val WRONG_CODE = msg("That code didn't work. The other phone now shows a new code: type that one.")
    val NOT_PROVED = msg("The other phone couldn't prove it shows this code. Check both phones are on the same network and connect again.")
    val OLD_HUB = msg("Install Qefto on the other phone. It runs PRISM, Qefto's old name, which doesn't know the safer way phones pair now.")

    private class Step(val json: JSONObject, val chain: Array<out java.security.cert.Certificate>)

    /** Accepts a chain for the pairing steps only when its certificate is signed by the authority it came with. */
    private val pakeSockets: javax.net.ssl.SSLSocketFactory by lazy {
        val signedOnly = object : javax.net.ssl.X509TrustManager {
            override fun checkClientTrusted(chain: Array<out java.security.cert.X509Certificate>, authType: String) =
                throw java.security.cert.CertificateException("Not a client.")
            override fun checkServerTrusted(chain: Array<out java.security.cert.X509Certificate>, authType: String) {
                if (!HubPake.signed(chain)) throw java.security.cert.CertificateException("Not a Qefto hub's certificate.")
            }
            override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
        }
        HubHello.factory(javax.net.ssl.SSLContext.getInstance("TLS").apply { init(null, arrayOf(signedOnly), null) }.socketFactory) { true }
    }

    private fun pakeStep(link: PhoneLink, body: JSONObject, first: Boolean = false): Step {
        val connection = URL(link.base + "/api/pake").openConnection() as HttpsURLConnection
        connection.sslSocketFactory = pakeSockets
        connection.requestMethod = "POST"
        connection.connectTimeout = 8000; connection.readTimeout = 20_000
        connection.useCaches = false
        val bytes = body.toString().toByteArray()
        connection.doOutput = true
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("X-QEFTO", "1")
        connection.setRequestProperty("Origin", link.base)
        connection.setFixedLengthStreamingMode(bytes.size)
        try {
            connection.outputStream.use { it.write(bytes) }
            // The chain before the answer is read to its end: the connection may then go back to the pool.
            val status = connection.responseCode
            val chain = if (status in 200..299) connection.serverCertificates else emptyArray()
            val json = try { read(connection) } catch (e: HttpFailure) {
                // A hub on PRISM 2.0.0 or older has no /api/pake: it asks this phone to pair first (401) (owner).
                throw if (first && (e.status == 401 || e.status == 404)) HttpFailure(e.status, OLD_HUB) else e
            }
            return Step(json, chain)
        } finally { connection.disconnect() }
    }

    /**
     * Forgets the other phone, and tells it (2.1.1, N-399: it showed this phone as connected for the rest of its four
     * hours). One that can't be told sees this phone stop answering.
     */
    fun disconnect() {
        val link = (stateFlow.value as? State.Connected)?.link
        stateFlow.value = State.Idle
        if (link != null) scope.launch { runCatching { call(link, "POST", "/api/action", JSONObject().put("op", "leave"), readTimeout = 5_000) } }
    }

    /** The other phone ended this phone's session (it answered 401). */
    fun ended() {
        if (stateFlow.value is State.Connected) stateFlow.value = State.Failed(msg("The other phone ended this connection. Connect again with its new code."))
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
            msg("Couldn't reach the other phone. Check that both are on the same network and its hub is on.")
        is javax.net.ssl.SSLException -> msg("The other phone's connection couldn't be verified.")
        else -> e.message?.takeIf { it.isNotBlank() } ?: msg("Sending failed.")
    }

    internal suspend fun chunk(link: PhoneLink, id: String, offset: Long, data: ByteArray, count: Int): Long = withContext(Dispatchers.IO) {
        val connection = URL("${link.base}/api/chunk/$id?offset=$offset").openConnection() as HttpsURLConnection
        connection.requestMethod = "POST"
        connection.connectTimeout = 8000; connection.readTimeout = 60_000
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/octet-stream")
        connection.setRequestProperty("X-QEFTO", "1")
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
                connection.setRequestProperty("X-QEFTO", "1")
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
            if (code !in 200..299) throw HttpFailure(code, json.optString("error").ifBlank { msg("The other phone said no ({}).", code) })
            return json
        } catch (e: IOException) { connection.disconnect(); throw e }
    }
}
