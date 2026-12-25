package dev.nostafobic.qefto.watch

import android.content.Context
import dev.nostafobic.qefto.design.msg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.CookieHandler
import java.net.Socket
import java.net.URI
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager
import javax.net.ssl.X509TrustManager

/**
 * A broadcast on a hub this phone joined: the hub's address, the broadcast's id, and the hub's certificate authority
 * fingerprint. beta69: there are no broadcast links to read any more; this comes from the hub connection itself.
 */
data class WatchLink(val base: String, val id: String, val ca: String?) {
    val hostPort get() = base.removePrefix("https://")
}

/**
 * The trust and cookies QEFTO uses to watch another phone's broadcast (N-44). A friend's hub has its own
 * certificate authority, so QEFTO accepts a server only if its certificate chains to a normal trusted root (as
 * always) or ends in a QEFTO authority whose SHA-256 the user confirmed or got from the friend's link. Nothing else
 * is accepted, so HTTPS stays strict. The viewer cookie is kept only for those hosts, in memory.
 */
object WatchTrust {
    /**
     * The QEFTO authorities the user confirmed, each for the hub address it was confirmed for ("host:port").
     * rc28 (security check before stable): they were one list trusted for every https connection QEFTO makes, so a hub
     * you had watched could stand in for any other site QEFTO reaches (thumbnails, subtitles, YouTube's pages) from the
     * same network. An authority now counts only for its own hub's address.
     */
    private val pins = ConcurrentHashMap<String, MutableSet<String>>()
    private val hosts = ConcurrentHashMap.newKeySet<String>()
    /** 2.1.1 (N-404): addresses where only one certificate will do: a broadcasting phone's, by its SHA-256. */
    private val leaves = ConcurrentHashMap<String, String>()
    @Volatile private var installed = false

    private val system: X509TrustManager by lazy {
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(null as KeyStore?) }
            .trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    fun sha256(cert: X509Certificate): String = MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString("") { "%02x".format(it) }

    /**
     * The QEFTO authority at the end of [chain] is one the user confirmed for [hostPort] (the address being reached),
     * and it really signed the server's certificate.
     */
    internal fun pinned(chain: Array<out X509Certificate>, hostPort: String?): Boolean {
        if (chain.size < 2 || hostPort == null) return false
        val ca = chain.last()
        if (sha256(ca) !in pins[hostPort].orEmpty()) return false
        // The hub's authority could sign another one for that address; this phone holds it to the one it was told.
        if (leaves[hostPort]?.let { it != sha256(chain[0]) } == true) return false
        return runCatching { chain[0].checkValidity(); chain[0].verify(ca.publicKey); true }.getOrDefault(false)
    }

    /** "host:port" of the connection being checked, as [trust] and [HubHello] spell it; IPv6 in brackets. */
    private fun reached(session: SSLSession?): String? {
        val host = session?.peerHost ?: return null
        val port = session.peerPort.takeIf { it > 0 } ?: return null
        return if (':' in host && !host.startsWith("[")) "[$host]:$port" else "$host:$port"
    }

    // rc28: an extended trust manager, so the check knows which address it's for ([reached]); without one, only the system's.
    private val manager = object : X509ExtendedTrustManager() {
        override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) = system.checkClientTrusted(chain, authType)
        override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String, socket: Socket?) = system.checkClientTrusted(chain, authType)
        override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String, engine: SSLEngine?) = system.checkClientTrusted(chain, authType)
        override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) = system.checkServerTrusted(chain, authType)
        override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String, socket: Socket?) =
            check(chain, authType, reached((socket as? SSLSocket)?.handshakeSession))
        override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String, engine: SSLEngine?) =
            check(chain, authType, reached(engine?.handshakeSession))
        override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers

        private fun check(chain: Array<out X509Certificate>, authType: String, hostPort: String?) {
            try { system.checkServerTrusted(chain, authType) } catch (e: CertificateException) { if (!pinned(chain, hostPort)) throw e }
        }
    }

    /** The viewer cookies, per watched host ("host:port" → name → value), in memory only. */
    private val jar = ConcurrentHashMap<String, MutableMap<String, String>>()

    private fun hostOf(uri: URI) = "${uri.host}:${if (uri.port == -1) 443 else uri.port}"

    /**
     * Cookies only for the broadcasts being watched; for every other address QEFTO's connections behave exactly as
     * before (the previous handler, if any, answers).
     */
    private fun cookies(previous: CookieHandler?) = object : CookieHandler() {
        private fun watched(uri: URI) = uri.scheme == "https" && hostOf(uri) in hosts
        override fun get(uri: URI, headers: MutableMap<String, MutableList<String>>): MutableMap<String, MutableList<String>> {
            if (!watched(uri)) return previous?.get(uri, headers) ?: mutableMapOf()
            val values = jar[hostOf(uri)].orEmpty()
            return if (values.isEmpty()) mutableMapOf() else mutableMapOf("Cookie" to mutableListOf(values.entries.joinToString("; ") { "${it.key}=${it.value}" }))
        }
        override fun put(uri: URI, headers: MutableMap<String, MutableList<String>>) {
            if (!watched(uri)) { previous?.put(uri, headers); return }
            val values = jar.getOrPut(hostOf(uri)) { ConcurrentHashMap() }
            headers.entries.filter { it.key.equals("Set-Cookie", ignoreCase = true) }.flatMap { it.value }.forEach { line ->
                val parts = line.split(';').map(String::trim)
                val (name, value) = parts.first().split('=', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                if (name.isBlank()) return@forEach
                val gone = value.isEmpty() || parts.any { it.equals("Max-Age=0", ignoreCase = true) }
                if (gone) values.remove(name) else values[name] = value
            }
        }
    }

    /** Sets QEFTO's connections up for watching (once per process). The player streams through the same connections. */
    fun install() {
        if (installed) return
        synchronized(this) {
            if (installed) return
            // beta82 (N-189): connections to hubs this phone trusts begin with QEFTO's hello, so the hub speaks TLS to
            // them; every other site gets exactly the normal TLS connection.
            HttpsURLConnection.setDefaultSSLSocketFactory(dev.nostafobic.qefto.HubHello.factory(
                SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(manager), null) }.socketFactory) { it in hosts })
            CookieHandler.setDefault(cookies(CookieHandler.getDefault()))
            installed = true
        }
    }

    fun trust(link: WatchLink, ca: String) {
        pins.getOrPut(link.hostPort) { ConcurrentHashMap.newKeySet() } += ca.lowercase()
        hosts += link.hostPort
    }

    /**
     * N-404: at [hostPort] only the certificate [leaf] counts from now on. With another one than before, what this phone
     * kept for that address goes, so it's never sent to someone else.
     */
    fun only(hostPort: String, leaf: String) { if (leaves.put(hostPort, leaf.lowercase()) != leaf.lowercase()) jar.remove(hostPort) }

    /**
     * 2.0.1 part 4: a session a hub handed this phone sealed ([dev.nostafobic.qefto.HubPake]), kept as if it had come
     * in a Set-Cookie from [hostPort] ("host:port", as [trust] spells it).
     */
    fun keep(hostPort: String, name: String, value: String) {
        jar.getOrPut(hostPort) { ConcurrentHashMap() }[name] = value
    }

    /**
     * Connects once only to read the server's certificate chain and returns its authority's SHA-256, so the user can
     * compare it with the one on the friend's phone. No request is sent on this connection.
     */
    suspend fun fingerprint(link: WatchLink): String = withContext(Dispatchers.IO) {
        var seen: Array<out X509Certificate>? = null
        val capture = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) { seen = chain; throw CertificateException("read only") }
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val factory = dev.nostafobic.qefto.HubHello.factory(SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(capture), null) }.socketFactory) { true }
        val url = URL(link.base + "/api/b/${link.id}/info")
        runCatching {
            (url.openConnection() as HttpsURLConnection).run {
                sslSocketFactory = factory; connectTimeout = 6000; readTimeout = 6000
                try { connect() } finally { disconnect() }
            }
        }
        val chain = seen ?: throw IOException(msg("Couldn't reach {}. Check that both phones are on the same Wi-Fi.", link.hostPort))
        sha256(chain.last())
    }
}

/**
 * Talks to the hub's broadcast: `/api/b/<id>/(info|join|state|leave)`. beta69: it joins as the paired device this
 * phone already is (its hub session cookie), with no code.
 */
class WatchClient(val link: WatchLink) {
    private val api get() = "${link.base}/api/b/${link.id}"
    fun file(item: String) = "$api/file/${item.encode()}"
    fun thumb(item: String) = "$api/thumb/${item.encode()}"
    fun sub(item: String) = "$api/sub/${item.encode()}"
    fun live() = "$api/live"
    private fun String.encode() = java.net.URLEncoder.encode(this, "UTF-8").replace("+", "%20")

    /** [pass]: what a broadcast with a password gave this phone for it (N-404). */
    suspend fun join(pass: String = ""): JSONObject = call("POST", "$api/join", JSONObject().also { if (pass.isNotEmpty()) it.put("pass", pass) })
    /** Lets this phone in at another device's broadcast with the hub's ticket (N-404). */
    suspend fun ticket(ticket: String) { call("POST", "${link.base}/api/ticket", JSONObject().put("ticket", ticket)) }
    internal class Step(val json: JSONObject, val chain: Array<out java.security.cert.Certificate>)
    /** One step of proving the password, with the certificates the answer came on. */
    internal suspend fun step(body: JSONObject): Step { var chain: Array<out java.security.cert.Certificate> = emptyArray(); return Step(call("POST", "$api/pake", body) { chain = it.serverCertificates }, chain) }
    /** The broadcast now; [watching] tells the host which file this viewer plays. */
    suspend fun state(watching: String = ""): JSONObject = call("GET", "$api/state" + if (watching.isBlank()) "" else "?watching=${watching.encode()}")
    suspend fun leave() { runCatching { call("POST", "$api/leave", JSONObject()) } }
    private val pictures = Semaphore(PICTURES)
    /**
     * [item]'s small picture; null without one. 2.1.1 (N-409): a few at a time, as the other phone gives each device only so
     * many connections ([dev.nostafobic.qefto.HubHttp]): a long list let fly opened one for every picture it passed. One
     * that left the screen before its turn isn't asked for.
     */
    internal suspend fun picture(item: String): ByteArray? = pictures.withPermit { withContext(Dispatchers.IO) {
        runCatching {
            (URL(thumb(item)).openConnection() as HttpsURLConnection).run {
                connectTimeout = 6000; readTimeout = 8000
                try { if (responseCode == 200) inputStream.use { it.readBytes() } else null } finally { disconnect() }
            }
        }.getOrNull()
    } }

    private suspend fun call(method: String, url: String, body: JSONObject? = null, seen: (HttpsURLConnection) -> Unit = {}): JSONObject = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 8000; connection.readTimeout = 15000
            connection.setRequestProperty("Accept", "application/json")
            if (body != null) {
                val bytes = body.toString().toByteArray()
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty("X-QEFTO", "1")
                // The hub accepts changes only from its own origin, as a browser on its page would send.
                connection.setRequestProperty("Origin", link.base)
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val code = connection.responseCode
            // The certificates, before the answer is read to its end and the connection goes back to the pool.
            if (code in 200..299) seen(connection)
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
            if (code !in 200..299) throw WatchException(code, json.optString("error").ifBlank { msg("The other phone said no ({}).", code) })
            json
        } finally { connection.disconnect() }
    }

    internal companion object { const val PICTURES = 4 }
}

class WatchException(val status: Int, message: String) : IOException(message)

/** Remembers the last name a viewer used. */
internal fun watchName(context: Context): String =
    context.getSharedPreferences("qefto.watch", Context.MODE_PRIVATE).getString("name", null) ?: android.os.Build.MODEL.take(40)
