package dev.nostafobic.qefto

import fi.iki.elonen.NanoHTTPD
import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.File
import java.net.URL
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalHubTest {
    @get:Rule val temp = TemporaryFolder()
    private val access = HubAccess()
    private fun peer(name: String): HubPeer {
        val ticket = access.issue("pair")
        return access.session(access.pair(name, ticket.code, name))
    }
    private fun codeError(status: Int, run: () -> Unit) {
        assertEquals(status, assertThrows(HubError::class.java, run).status)
    }

    @Test fun scopedOneTimeCodesExpireRateLimitAndDisconnectPeers() {
        var time = 1000L
        val gate = HubAccess { time }
        repeat(250) {
            val code = gate.issue("pair").code
            assertTrue(code.matches(Regex("[A-Z0-9]{8}")) && code.any(Char::isDigit) && code.any(Char::isLetter))
        }
        val old = gate.issue("pair")
        time += 120_001
        codeError(403) { gate.pair("Desktop", old.code, "a") }
        val fresh = gate.issue("pair")
        repeat(6) { codeError(403) { gate.consume("live",fresh.code,"b") } }
        codeError(429) { gate.pair("Desktop",fresh.code,"b") }
        val token = gate.pair("Desktop",fresh.code,"a")
        codeError(403) { gate.pair("Other",fresh.code,"other") }
        val device = gate.session(token)
        var closed = false
        gate.tie(device.id, Closeable { closed = true })
        gate.revoke(device.id)
        assertTrue(closed)
        codeError(401) { gate.session(token) }
    }

    @Test fun offersBindRecipientsRequireApprovalResumeAndCheckEveryByte() {
        val library = HubLibrary(temp.newFolder(), access)
        val sender = peer("Laptop"); val receiver = peer("Tablet"); val other = peer("Phone")
        val data = "transfer one, then two".toByteArray()
        val digest = hex(MessageDigest.getInstance("SHA-256").digest(data))
        val o = library.offer(sender, receiver.id, "sample.txt","text/plain",data.size.toLong(),digest,null)
        codeError(403) { library.chunk(o.id,sender.id,0,data) }
        // beta55: only the recipient can say yes, once; no transfer code.
        codeError(403) { library.accept(o.id,other.id) }
        codeError(403) { library.accept(o.id,sender.id) }
        library.accept(o.id,receiver.id)
        codeError(403) { library.accept(o.id,receiver.id) }
        assertEquals(4L,library.chunk(o.id,sender.id,0,data.copyOfRange(0,4)))
        codeError(409) { library.chunk(o.id,sender.id,0,data) }
        assertEquals(data.size.toLong(),library.chunk(o.id,sender.id,4,data.copyOfRange(4,data.size)))
        codeError(403) { library.received(o.id,receiver.id) }
        library.finish(o.id,sender.id,digest)
        library.finish(o.id,sender.id,digest)
        assertArrayEquals(data,library.received(o.id,receiver.id).file.readBytes())
        codeError(403) { library.received(o.id,other.id) }
        assertTrue(library.list(other.id).isEmpty())
        val damaged = library.offer(sender,receiver.id,"test.txt","text/plain",data.size.toLong(),digest,null)
        library.accept(damaged.id,receiver.id)
        library.chunk(damaged.id,sender.id,0,ByteArray(data.size))
        codeError(409) { library.finish(damaged.id,sender.id,digest) }
        assertFalse(damaged.file.exists())
    }

    @Test fun privateFileCodesAreScopedToOneFileAndOneViewer() {
        val alice = peer("Alice"); val bob = peer("Bob")
        val library = HubLibrary(temp.newFolder(),access)
        val f = library.import("audio.mp3","audio/mpeg",ByteArrayInputStream(ByteArray(2)),2,true)
        val g = library.import("other.mp3","audio/mpeg",ByteArrayInputStream(ByteArray(2)),2,true)
        access.removed = { library.revoke(it) }
        val key = library.fileCode(f.id)
        codeError(403) { library.get(f.id,alice.id) }
        codeError(403) { library.unlock(g.id,alice.id,key.code) }
        library.unlock(f.id,alice.id,key.code)
        assertEquals(f,library.get(f.id,alice.id))
        codeError(403) { library.unlock(f.id,bob.id,key.code) }
        access.revoke(alice.id)
        codeError(403) { library.get(f.id,alice.id) }
    }

    @Test fun httpsPairingAndSeekUseRealServerCookieAndPrivateCa() {
        fun keys() = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val root = keys(); val serverKey = keys()
        val ca = HubTls.certificate(root,root,null,emptySet())
        val leaf = HubTls.certificate(serverKey,root,ca,setOf("127.0.0.1"))
        assertEquals(listOf("1.3.6.1.5.5.7.3.1"),leaf.extendedKeyUsage)
        val serverKeys = KeyStore.getInstance("PKCS12").apply {
            load(null); setKeyEntry("server",serverKey.private,CharArray(0),arrayOf(leaf,ca))
        }
        val managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(serverKeys,CharArray(0)) }
        val ssl = SSLContext.getInstance("TLS", "SunJSSE").apply { init(managers.keyManagers,null,null) }
        val trusted = KeyStore.getInstance("PKCS12").apply { load(null); setCertificateEntry("qefto",ca) }
        val tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(trusted) }
        val client = SSLContext.getInstance("TLS").apply { init(null,tm.trustManagers,null) }
        val lib = HubLibrary(temp.newFolder(),access)
        val file = lib.import("demo.mp4","video/mp4",ByteArrayInputStream("0123456789".toByteArray()),10,false)
        val gate = access
        val http = HubHttp("127.0.0.1",0,ssl,object : HubRoutes {
            override val access = gate
            override val library = lib
            override val broadcast = BroadcastHub(gate)
            override fun state(peer: HubPeer) = peer.json()
            override fun action(peer: HubPeer,data: JSONObject) = obj("ok" to true)
            override fun asset(name: String) = ByteArrayInputStream("local".toByteArray())
        })
        http.start(3000,true)
        try {
            val host = "https://127.0.0.1:${http.listeningPort}"
            fun open(path: String) = (URL(host+path).openConnection() as HttpsURLConnection).apply {
                sslSocketFactory = client.socketFactory; readTimeout=4000; connectTimeout=4000
            }
            val pre = open("/api/file/"+file.id)
            assertEquals(401,pre.responseCode); pre.disconnect()
            val pair = open("/api/pair").apply {
                requestMethod="POST"; doOutput=true
                setRequestProperty("Origin",host); setRequestProperty("X-QEFTO","1"); setRequestProperty("Content-Type","application/json")
                outputStream.use { it.write(obj("name" to "Browser","code" to access.issue("pair").code).toString().toByteArray()) }
            }
            assertEquals(200,pair.responseCode)
            val cookie = pair.getHeaderField("Set-Cookie")
            assertTrue(cookie.contains("HttpOnly") && cookie.contains("Secure") && cookie.contains("SameSite=Strict"))
            val credential = cookie.substringBefore(';')
            pair.disconnect()
            fun get(range: String) = open("/api/file/"+file.id).apply {
                setRequestProperty("Cookie",credential); setRequestProperty("Range",range)
            }
            val media = get("bytes=2-5")
            assertEquals(206,media.responseCode); assertEquals("bytes 2-5/10",media.getHeaderField("Content-Range"))
            assertEquals("2345",media.inputStream.bufferedReader().use { it.readText() }); media.disconnect()
            val tail = get("bytes=-2")
            assertEquals("89",tail.inputStream.bufferedReader().use { it.readText() }); tail.disconnect()
            val invalid = get("bytes=100-105")
            assertEquals(416,invalid.responseCode); assertEquals("bytes */10",invalid.getHeaderField("Content-Range")); invalid.disconnect()
            val cross = open("/api/action").apply {
                requestMethod="POST"; doOutput=true; setRequestProperty("Cookie",credential); setRequestProperty("Origin","https://other.invalid")
                setRequestProperty("X-QEFTO","1"); outputStream.use { it.write("{}".toByteArray()) }
            }
            assertEquals(403,cross.responseCode); cross.disconnect()
            gate.revoke(gate.session(credential.substringAfter('=')).id)
            val revoked = get("bytes=2-3"); assertEquals(401,revoked.responseCode); revoked.disconnect()
        } finally { http.stop(); access.close() }
    }
    @Test fun missingSectionInOlderPlansRetainsTheOriginalDestination() {
        val dest = Destination.read(obj("kind" to "downloads","path" to "","label" to "Downloads / Grab"))
        assertEquals("",dest.section)
        assertEquals("Downloads / Grab / Audio",dest.forMedia(true).display)
        assertEquals("Downloads / Qefto / Video",Destination().forMedia(false).display)
    }
}
