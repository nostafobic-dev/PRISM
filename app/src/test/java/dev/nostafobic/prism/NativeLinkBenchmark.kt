package dev.nostafobic.prism

import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Locale
import java.util.Random
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory

/**
 * Brief §10 "benchmark first": the browser download, the browser's 1 MiB chunked upload, and the native link, moving
 * the same file through the same TLS stack on this machine. Loopback has almost no latency and no radio, so this
 * measures each path's own overhead (HTTP framing, per-chunk requests, hashing, disk), not Wi-Fi Direct.
 *
 * Off by default. Run with: PRISM_BENCHMARK=1 [PRISM_BENCHMARK_MIB=256] ./gradlew :app:testDebugUnitTest --tests '*NativeLinkBenchmark*'
 */
class NativeLinkBenchmark {
    @get:Rule val temp = TemporaryFolder()

    @Test fun browserAndNativePathsOnLoopback() {
        assumeTrue("Set PRISM_BENCHMARK=1 to run the transfer benchmark", System.getenv("PRISM_BENCHMARK") == "1")
        val mib = System.getenv("PRISM_BENCHMARK_MIB")?.toIntOrNull() ?: 256
        val size = mib * 1024L * 1024
        val access = HubAccess()
        val library = HubLibrary(temp.newFolder("hub"), access)
        val hub = NativeLinkTest.Hub.create("127.0.0.1")
        val source = File(temp.root, "source.bin").apply {
            val block = ByteArray(1024 * 1024).also { Random(3).nextBytes(it) }
            outputStream().use { out -> repeat(mib) { i -> block[0] = i.toByte(); out.write(block) } }
        }
        val digest = sha(source)
        val item = source.inputStream().use { library.import("source.bin", "application/octet-stream", it, size, restricted = false) }
        val http = HubHttp("127.0.0.1", 0, hub.ssl, object : HubRoutes {
            override val access = access
            override val library = library
            override val broadcast = BroadcastHub(access)
            override fun state(peer: HubPeer) = peer.json()
            override fun action(peer: HubPeer, data: JSONObject): JSONObject = when (data.getString("op")) {
                "offer" -> library.offer(peer, data.getString("to"), data.optString("name"), data.optString("mime"), data.optLong("size"),
                    data.optString("sha256"), null).let { (offer, code) -> obj("id" to offer.id, "code" to code.code) }
                "finish" -> { library.finish(data.getString("id"), peer.id, data.getString("sha256")); obj("ok" to true) }
                else -> obj("ok" to true)
            }
            override fun asset(name: String): InputStream? = null
        })
        http.start(5_000, true)
        val link = LinkServer("127.0.0.1", 0, hub.ssl, hub.ca, access, library).start()
        val trusted = KeyStore.getInstance("PKCS12").apply { load(null); setCertificateEntry("prism", hub.ca) }
        val client = SSLContext.getInstance("TLS").apply {
            init(null, TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(trusted) }.trustManagers, null)
        }
        val origin = "https://127.0.0.1:${http.listeningPort}"
        val lines = mutableListOf<String>()
        try {
            val cookie = (URL("$origin/api/pair").openConnection() as HttpsURLConnection).run {
                sslSocketFactory = client.socketFactory; requestMethod = "POST"; doOutput = true
                setRequestProperty("Origin", origin); setRequestProperty("X-PRISM", "1"); setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write(obj("name" to "Browser", "code" to access.issue("pair").code).toString().toByteArray()) }
                check(responseCode == 200); getHeaderField("Set-Cookie").substringBefore(';').also { disconnect() }
            }
            val peer = LinkClient.pair("127.0.0.1", access.issue("pair").code, "Native", link.port)
            val entry = LinkClient.list(peer).single { it.id == item.id }

            fun rate(seconds: Double) = size / seconds / (1024 * 1024)
            val hashing = (1..2).minOf { time { sha(source) } }
            lines += String.format(Locale.US, "SHA-256 alone on this CPU: %.0f MB/s", rate(hashing))
            repeat(3) { round ->
                // 1. Browser download: GET /api/file/<id>, written to disk as a browser would (no hash check).
                val downloaded = File(temp.root, "download-$round.bin")
                val download = time {
                    (URL("$origin/api/file/${item.id}").openConnection() as HttpsURLConnection).run {
                        sslSocketFactory = client.socketFactory; setRequestProperty("Cookie", cookie)
                        check(responseCode == 200)
                        inputStream.use { input -> downloaded.outputStream().use { input.copyTo(it, LinkWire.BUFFER) } }
                        disconnect()
                    }
                }
                check(downloaded.length() == size); downloaded.delete()

                // 2. Browser upload, as transfer.js does it: offer, approval, 1 MiB PATCH requests on one kept-alive
                //    connection, then finish (the hub re-hashes the whole file).
                val upload = time { upload(client, http.listeningPort, cookie, access, library, source, digest) }

                // 3. Native link: one TLS stream, hashed while it arrives, verified at the end.
                val part = File(temp.root, "native-$round.part")
                val native = time { LinkClient.download(peer, entry, part) }
                check(part.length() == size); part.delete()

                // 4. Native link the other way: offer, approval on the host, one TLS stream into the hub's 1 MiB pieces,
                //    hashed as it is written (no second read of the whole file).
                val push = time {
                    val offer = LinkClient.offer(peer, "push.bin", "application/octet-stream", size)
                    library.accept(offer.id, "host", offer.code)
                    LinkClient.upload(peer, offer.id, size, { source.inputStream() })
                }

                lines += String.format(Locale.US, "round %d · %d MiB · browser download %.0f MB/s · browser upload (1 MiB chunks) %.0f MB/s · " +
                    "native download %.0f MB/s · native upload %.0f MB/s", round + 1, mib, rate(download), rate(upload), rate(native), rate(push))
            }
        } finally { link.close(); http.stop(); access.close() }
        val report = (listOf("PRISM transfer benchmark, loopback on ${Runtime.getRuntime().availableProcessors()} CPUs, " +
            "${System.getProperty("java.vm.name")} ${System.getProperty("java.version")}, TLS ${hub.ssl.provider.name}") + lines).joinToString("\n")
        println(report)
        File("build/benchmark").apply { mkdirs() }.resolve("native-link.txt").writeText(report + "\n")
    }

    private fun upload(context: SSLContext, port: Int, cookie: String, access: HubAccess, library: HubLibrary, source: File, digest: String) {
        val host = "127.0.0.1:$port"
        (context.socketFactory.createSocket("127.0.0.1", port) as SSLSocket).use { socket ->
            socket.tcpNoDelay = true // browsers always do
            val out = socket.outputStream.buffered(64 * 1024)
            val input = BufferedInputStream(socket.inputStream)
            fun request(method: String, path: String, type: String, body: ByteArray, length: Int = body.size): JSONObject {
                out.write(("$method $path HTTP/1.1\r\nHost: $host\r\nOrigin: https://$host\r\nX-PRISM: 1\r\nCookie: $cookie\r\n" +
                    "Content-Type: $type\r\nContent-Length: $length\r\nConnection: keep-alive\r\n\r\n").toByteArray())
                out.write(body, 0, length); out.flush()
                val head = generateSequence { line(input) }.takeWhile { it.isNotEmpty() }.toList()
                check(head.first().contains(" 200 ")) { head.first() }
                val bytes = head.first { it.startsWith("Content-Length:", true) }.substringAfter(':').trim().toInt()
                return JSONObject(String(ByteArray(bytes).also { var read = 0; while (read < bytes) read += input.read(it, read, bytes - read) }))
            }
            val offer = request("POST", "/api/action", "application/json",
                obj("op" to "offer", "to" to "host", "name" to "upload.bin", "mime" to "application/octet-stream",
                    "size" to source.length(), "sha256" to digest).toString().toByteArray())
            library.accept(offer.getString("id"), "host", offer.getString("code"))
            val chunk = ByteArray(1024 * 1024)
            source.inputStream().use { file ->
                var offset = 0L
                while (true) {
                    val count = file.readNBytes(chunk, 0, chunk.size)
                    if (count <= 0) break
                    request("PATCH", "/api/chunk/${offer.getString("id")}?offset=$offset", "application/octet-stream", chunk, count)
                    offset += count
                }
            }
            request("POST", "/api/action", "application/json", obj("op" to "finish", "id" to offer.getString("id"), "sha256" to digest).toString().toByteArray())
        }
    }

    private fun line(input: InputStream): String {
        val text = StringBuilder()
        while (true) {
            val c = input.read()
            if (c < 0 || c == '\n'.code) break
            if (c != '\r'.code) text.append(c.toChar())
        }
        return text.toString()
    }

    private fun time(block: () -> Unit): Double { val start = System.nanoTime(); block(); return (System.nanoTime() - start) / 1e9 }

    private fun sha(file: File) = file.inputStream().use { input ->
        val hash = MessageDigest.getInstance("SHA-256"); val buffer = ByteArray(1 shl 20)
        while (true) { val n = input.read(buffer); if (n < 0) break; hash.update(buffer, 0, n) }
        hex(hash.digest())
    }
}
