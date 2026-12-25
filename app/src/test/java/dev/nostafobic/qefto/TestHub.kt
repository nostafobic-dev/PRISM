package dev.nostafobic.qefto

import org.json.JSONObject
import java.net.URL
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory

/** A real HubHttp over TLS with a private CA, for end-to-end tests; [plainHttp] also serves browsers over plain HTTP (beta71). */
internal class TestHub(routes: HubRoutes, plainHttp: Boolean = false, aliases: () -> Set<String> = { emptySet() },
    browserTls: () -> Boolean = { true }, localNames: () -> Set<String> = { emptySet() },
    encryptedOnly: () -> Boolean = { false }, vpn: Boolean = false) : AutoCloseable {
    val client: SSLContext
    /** How a QEFTO app connects (beta82): [client]'s TLS after QEFTO's hello. */
    val app get() = HubHello.factory(client.socketFactory) { true }
    val http: HubHttp

    init {
        fun keys() = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val root = keys(); val serverKey = keys()
        val ca = HubTls.certificate(root, root, null, emptySet())
        val leaf = HubTls.certificate(serverKey, root, ca, setOf("127.0.0.1"))
        val serverKeys = KeyStore.getInstance("PKCS12").apply {
            load(null); setKeyEntry("server", serverKey.private, CharArray(0), arrayOf(leaf, ca))
        }
        val managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(serverKeys, CharArray(0)) }
        // The JDK provider: the hub uses its "consumed input" overload on desktop JVMs.
        val ssl = SSLContext.getInstance("TLS", "SunJSSE").apply { init(managers.keyManagers, null, null) }
        val trusted = KeyStore.getInstance("PKCS12").apply { load(null); setCertificateEntry("qefto", ca) }
        val tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(trusted) }
        client = SSLContext.getInstance("TLS").apply { init(null, tm.trustManagers, null) }
        http = HubHttp("127.0.0.1", 0, ssl, routes, aliases, plainHttp, browserTls, localNames, encryptedOnly, vpn)
        http.start(3000, true)
    }

    val origin get() = "https://127.0.0.1:${http.listeningPort}"

    fun open(path: String, cookie: String? = null) = (URL(origin + path).openConnection() as HttpsURLConnection).apply {
        sslSocketFactory = app; readTimeout = 4000; connectTimeout = 4000
        if (cookie != null) setRequestProperty("Cookie", cookie)
    }

    fun post(path: String, body: JSONObject, cookie: String? = null) = open(path, cookie).apply {
        requestMethod = "POST"; doOutput = true
        setRequestProperty("Origin", origin); setRequestProperty("X-QEFTO", "1")
        setRequestProperty("Content-Type", "application/json")
        outputStream.use { it.write(body.toString().toByteArray()) }
    }

    /** Pairs a browser and returns its `name=value` cookie. */
    fun pair(access: HubAccess, name: String): String {
        val response = post("/api/pair", obj("name" to name, "code" to access.issue("pair").code))
        check(response.responseCode == 200) { "pairing failed: ${response.responseCode}" }
        return response.getHeaderField("Set-Cookie").substringBefore(';').also { response.disconnect() }
    }

    fun status(path: String, cookie: String?): Int = open(path, cookie).run { responseCode.also { disconnect() } }

    override fun close() = http.stop()
}
