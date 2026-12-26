package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.design.msg
import fi.iki.elonen.NanoHTTPD
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.net.Socket
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.io.PushbackInputStream
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

internal interface HubRoutes {
    val access: HubAccess
    val library: HubLibrary
    val broadcast: BroadcastHub
    /** beta53: prepares a broadcast video's other audio tracks and its subtitles for browsers (none in tests). */
    val tracks: BroadcastTracks? get() = null
    fun state(peer: HubPeer): JSONObject
    fun action(peer: HubPeer, data: JSONObject): JSONObject
    fun asset(name: String): InputStream?
    /** 2.1.1 (N-404): a joined phone's broadcast on this hub ("castCert", "cast"), with the [address] it asks from. */
    fun cast(peer: HubPeer, data: JSONObject, address: String): JSONObject = throw HubError(404, "Unknown action.")
    /** The small picture of broadcast [id] for the list; null without one. */
    fun castPicture(id: String): ByteArray? = null
    /** 2.1.1 (N-406): the broadcasts that run in browsers' pages, through this hub; none on a phone that only broadcasts. */
    val pageCasts: PageCasts? get() = null
    /** Set on a phone that only broadcasts ([CastServer]): takes a hub's ticket and gives a session. Nothing but its broadcast is served then. */
    val admit: ((ticket: String, address: String, plain: Boolean) -> String)? get() = null
    /** beta91: the pages in the phone's themes ([WebThemes]); "" keeps their own look. */
    fun theme(): String = ""
    /** beta91: one of the themes' font files, by name ([WebThemes.fonts]). */
    fun font(name: String): InputStream? = null
    /** rc18: a theme's texture for the pages, as WebP ([dev.nostafobic.qefto.design.Textures]); null without one. */
    fun texture(key: String): ByteArray? = null
    /** Changes whenever bundled web assets change, for ETag revalidation. */
    val assetVersion: String get() = "1"
}

/**
 * The hub's server. Paired browsers use the `/api/` routes with the `__Host-qefto` cookie; broadcast
 * viewers use only the `/api/b/<id>/` routes with the separate `__Host-qefto-b` cookie (audit F-11).
 * Media and static files keep connections alive and are cacheable so seeking stays smooth (F-07).
 *
 * beta71 (owner, N-161): on Wi-Fi, hotspot and VPN addresses ([plainHttp]) browsers may also use plain HTTP, so they
 * open the hub without a certificate warning; their cookies are `qefto` and `qefto-b` and their sessions only work
 * from the address that paired. HTTPS keeps working on the same port: QEFTO apps always use it (with the pinned
 * certificate), and so does anyone who comes through a public tunnel (the loopback listener, or a tunnel's host name).
 * beta82 (N-189): QEFTO apps say [HubHello] first; browsers get HTTPS only with [browserTls].
 * 2.1.1 (N-410): with [encryptedOnly] on, plain HTTP isn't served and leads to HTTPS, but for a [vpn]'s address.
 */
internal class HubHttp(private val address: String, port: Int, private val tls: SSLContext, private val routes: HubRoutes,
    /** Extra Host values the user set up for remote access (N-35); everything else is refused, as before. */
    private val aliases: () -> Set<String> = { emptySet() },
    /** Browsers may use plain HTTP on this listener's own address (Wi-Fi, hotspot, VPN; never loopback or a tunnel). */
    private val plainHttp: Boolean = false,
    /**
     * beta82 (N-189): whether a TLS connection without QEFTO's hello ([HubHello]), that is a browser's, is served
     * (Browser setup › Encrypted in a browser). Off on phones by default: the browser is turned away and falls back to http://.
     */
    private val browserTls: () -> Boolean = { true },
    /**
     * 2.0.1 part 4 (item 18): the hub's name with its port ("qefto.local:31125", [NameResponder]), served like this
     * listener's own address where browsers may use plain HTTP.
     */
    private val localNames: () -> Set<String> = { emptySet() },
    /** 2.1.1 (N-410): Browser setup › Encrypted browsers only. Asked at every request, so it works from the tap. */
    private val encryptedOnly: () -> Boolean = { false },
    /** This address is on a VPN, which encrypts the way here: plain HTTP stays there with [encryptedOnly] on. */
    private val vpn: Boolean = false) :
    NanoHTTPD(address, port) {
    private val socket = ThreadLocal<Socket>()
    /** True while this thread serves a plain-HTTP connection. */
    private val plainWire = ThreadLocal<Boolean>()
    /** Untie callbacks for every session this connection served; run when the connection ends. */
    private val ties = ThreadLocal<MutableList<() -> Unit>>()
    /** Whether the body of the request this thread serves has been read ([body]). */
    private val bodyRead = ThreadLocal<Boolean>()
    private val connections = ConcurrentHashMap.newKeySet<Socket>()

    /**
     * The listening socket is plain TCP. Each connection is sniffed: a TLS handshake (first byte 0x16)
     * is upgraded to HTTPS; anything else is served as plain HTTP, where [handle] decides whether this
     * address allows it or the browser is sent to the https:// address.
     */
    override fun createClientHandler(connection: Socket, stream: InputStream): ClientHandler {
        // 2.1.1 (N-409): and one address can't take them all, whoever it is: what it opens past its share is turned away.
        if (connections.size >= MAX_CONNECTIONS || connections.count { it.inetAddress == connection.inetAddress } >= MOST_EACH) return busy(connection, stream)
        connections.add(connection)
        return object : ClientHandler(stream, connection) {
            override fun run() {
                try {
                    connection.soTimeout = HANDSHAKE_TIMEOUT_MS
                    // Responses are written in pieces (headers, then body). With Nagle's algorithm on, each later
                    // piece waits for the browser's delayed ACK (~40 ms), once per 1 MiB upload chunk.
                    connection.tcpNoDelay = true
                    ties.set(mutableListOf())
                    // Serve the connection on this thread; this outer handler owns cleanup.
                    when (val wire = wire(connection, stream) ?: return) {
                        is Wire.Tls -> { socket.set(wire.socket); object : ClientHandler(wire.socket.inputStream, wire.socket) {}.run() }
                        is Wire.Plain -> { socket.set(connection); plainWire.set(true); object : ClientHandler(wire.input, connection) {}.run() }
                    }
                } catch (_: Exception) {
                } finally {
                    ties.get()?.forEach { runCatching(it) }; ties.remove()
                    socket.remove(); plainWire.remove()
                    connections.remove(connection)
                    runCatching { connection.close() }
                    asyncRunner.closed(this)
                }
            }
        }
    }

    private sealed interface Wire {
        class Tls(val socket: SSLSocket) : Wire
        class Plain(val input: InputStream) : Wire
    }

    /**
     * What this connection speaks: TLS (the socket layered over it) or plain HTTP. Null when it closed, stayed silent or
     * was turned away. beta82 (N-189): QEFTO apps begin with [HubHello]; TLS without it is a browser's, served only
     * when [browserTls] allows, else refused so the browser falls back to http://.
     */
    private fun wire(connection: Socket, stream: InputStream): Wire? {
        if (ON_ANDROID) {
            // Peek at the first byte without consuming it, then layer TLS over the untouched socket
            // (the same server-side pattern OkHttp's MockWebServer uses on Android). The hello is read off the raw,
            // unbuffered socket stream, so TLS starts right after it.
            val first = peekFirstByte(connection) ?: return null
            return when {
                first == HubHello.FIRST -> {
                    if (connection.getInputStream().read() != HubHello.FIRST || !HubHello.readRest(connection.getInputStream())) return null
                    Wire.Tls(configure(tls.socketFactory.createSocket(connection, connection.inetAddress.hostAddress, connection.port, true) as SSLSocket))
                }
                first != TLS_HANDSHAKE -> Wire.Plain(stream)
                browserTls() -> Wire.Tls(configure(tls.socketFactory.createSocket(connection, connection.inetAddress.hostAddress, connection.port, true) as SSLSocket))
                else -> { refuse(connection, connection.getInputStream()); null }
            }
        }
        // Desktop JVM (tests): read the byte and give it back through the JDK's "consumed input" overload.
        val buffered = PushbackInputStream(stream, 1)
        var first = buffered.read()
        if (first < 0) return null
        val hello = first == HubHello.FIRST
        if (hello) {
            if (!HubHello.readRest(buffered)) return null
            first = buffered.read()
            if (first != TLS_HANDSHAKE) return null
        }
        buffered.unread(first)
        if (first != TLS_HANDSHAKE) return Wire.Plain(buffered)
        if (!hello && !browserTls()) { refuse(connection, buffered); return null }
        val layered = javax.net.ssl.SSLSocketFactory::class.java.getMethod("createSocket", Socket::class.java, InputStream::class.java,
            Boolean::class.javaPrimitiveType).invoke(tls.socketFactory, connection, buffered, true)
        return Wire.Tls(configure(layered as SSLSocket))
    }

    /**
     * Turns a browser's TLS attempt away (beta82): reads the hello it sent (so closing doesn't reset the connection
     * first), answers a TLS alert and closes. Brave and Chrome then load the same address over http://.
     */
    private fun refuse(connection: Socket, input: InputStream) {
        runCatching {
            connection.soTimeout = 500
            val sink = ByteArray(4096)
            input.read(sink)
            connection.getOutputStream().apply { write(HubHello.REFUSAL); flush() }
            connection.shutdownOutput()
        }
    }

    private fun configure(ssl: SSLSocket) = ssl.apply {
        useClientMode = false
        enabledProtocols = supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }.toTypedArray()
        soTimeout = HANDSHAKE_TIMEOUT_MS
    }

    /** Looks at the first byte without consuming it (Android). Null on timeout, close or error. */
    private fun peekFirstByte(connection: Socket): Int? = try {
        android.os.ParcelFileDescriptor.fromSocket(connection).use { pfd ->
            runCatching {
                android.system.Os.setsockoptTimeval(pfd.fileDescriptor, android.system.OsConstants.SOL_SOCKET,
                    android.system.OsConstants.SO_RCVTIMEO, android.system.StructTimeval.fromMillis(HANDSHAKE_TIMEOUT_MS.toLong()))
            }
            val one = ByteArray(1)
            val read = android.system.Os.recvfrom(pfd.fileDescriptor, one, 0, 1, android.system.OsConstants.MSG_PEEK, null)
            if (read <= 0) null else one[0].toInt() and 0xFF
        }
    } catch (_: Throwable) { null }

    /**
     * A plain-HTTP request this listener doesn't serve (loopback, where tunnels arrive, or a tunnel's host name): the same
     * path over HTTPS at the address the browser used. Temporary (307), so browsers don't remember it: before beta71 this
     * was a permanent 301, which browsers may still follow from their cache until it's cleared.
     */
    private fun upgrade(host: String, path: String): Response {
        val target = "https://$host" + (path.takeIf { it.startsWith("/") && SAFE_PATH.matches(it) } ?: "/")
        return newFixedLengthResponse(Response.Status.TEMPORARY_REDIRECT, "text/html; charset=utf-8",
            "<!doctype html><meta charset=utf-8><title>Qefto</title><p>" + tr("This address uses a secure connection.") +
                " <a href=\"$target\">" + tr("Continue to {}", target) + "</a></p>").also {
            it.addHeader("Location", target); it.closeConnection(true)
        }
    }

    /** Answers a clean 503 instead of resetting the socket when the hub is saturated. */
    private fun busy(connection: Socket, stream: InputStream) = object : ClientHandler(stream, connection) {
        override fun run() {
            try {
                connection.getOutputStream().write(BUSY_RESPONSE)
                connection.getOutputStream().flush()
            } catch (_: IOException) {
            } finally {
                runCatching { connection.close() }
                asyncRunner.closed(this)
            }
        }
    }

    /**
     * 376: "not modified" has no body, but NanoHTTPD zipped its empty text and sent those 44 bytes to every browser. When
     * they came after the browser had put its next request on that connection, they were read as the start of its answer,
     * and a page came without its stylesheet or couldn't join.
     */
    override fun useGzipWhenAccepted(r: Response): Boolean = r.status != Response.Status.NOT_MODIFIED && super.useGzipWhenAccepted(r)

    override fun serve(req: IHTTPSession): Response {
        bodyRead.set(false)
        val response = try { handle(req) }
        catch (e: HubError) { json(e.status, obj("error" to e.message)) }
        catch (_: org.json.JSONException) { json(400, obj("error" to "Invalid request.")) }
        catch (e: Exception) { json(400, obj("error" to userError(e))) }
        if (response.getHeader("Cache-Control") == null) response.addHeader("Cache-Control", "no-store")
        // beta94 (owner: a theme changed in the app didn't reach the open pages): the pages compare this with the
        // stylesheet they have and fetch the new one when it differs.
        if (req.uri.startsWith("/api/")) runCatching { themeTag(routes.theme()) }.getOrNull()?.let { response.addHeader("X-Qefto-Theme", it) }
        response.addHeader("X-Content-Type-Options", "nosniff")
        response.addHeader("Referrer-Policy", "no-referrer")
        response.addHeader("X-Frame-Options", "DENY")
        response.addHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=()")
        response.addHeader("Content-Security-Policy", "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; " +
            "img-src 'self' data: blob:; font-src 'self'; connect-src 'self'; media-src 'self' blob:; worker-src 'self' blob:; " +
            "frame-ancestors 'none'; object-src 'none'; base-uri 'none'; form-action 'none'")
        // NanoHTTPD sends a HEAD's body too: nothing may come after it on this connection.
        if (!emptied(req) || req.method == Method.HEAD) response.closeConnection(true)
        return response
    }

    /**
     * 376 (the owner: "I need to press the try again button twice", "the web structure collapsed"): a request that was
     * refused, or didn't need its body, left that body on the connection, and it was taken for the start of the next
     * request there ("{}POST"), which failed whatever it was: joining again, or a page's stylesheet. What's left is read
     * away before the answer; false when it can't be, so the connection ends with this answer.
     */
    private fun emptied(req: IHTTPSession): Boolean {
        if (bodyRead.get() == true) return true
        if (req.headers["transfer-encoding"] != null) return false
        var left = (req.headers["content-length"] ?: return true).toLongOrNull() ?: return false
        if (left !in 0..HubLibrary.MAX_CHUNK.toLong()) return false
        return runCatching {
            val sink = ByteArray(16 * 1024)
            while (left > 0) {
                val n = req.inputStream.read(sink, 0, minOf(left, sink.size.toLong()).toInt())
                if (n < 0) return false
                left -= n
            }
        }.isSuccess
    }

    private fun handle(req: IHTTPSession): Response {
        val path = req.uri
        val own = "$address:$listeningPort"
        val claimed = req.headers["host"]
        val local = claimed == own || (plainHttp && claimed != null && claimed.lowercase() in localNames())
        insist(local || (claimed != null && claimed in aliases()), 403, msg("Use the local address shown on the phone."))
        val host = claimed!!
        val plain = plainWire.get() == true
        val shut = encryptedOnly() && !vpn
        // beta82: with browsers' https turned off there's nothing to send them to on loopback or an alias.
        if (plain && !(plainHttp && local && !shut)) {
            // N-410: a page that was open can't follow its own questions to https:// (another origin), so it's told where to go.
            if (plainHttp && shut && path.startsWith("/api/")) {
                if (path.startsWith("/api/b/") || routes.admit != null) throw HubError(401, msg("Open the broadcast again from the hub."))
                val there = "https://$host"
                return json(401, obj("error" to msg("The hub now takes only encrypted browsers. Open {} and pair again.", there), "secure" to there))
            }
            insist(browserTls(), 403, msg("Open the address shown on the phone, http://{}.", own))
            return upgrade(host, path)
        }
        val reading = req.method == Method.GET || req.method == Method.HEAD
        if (!reading) {
            val scheme = if (plain) "http://" else "https://"
            // X-PRISM: a phone still on PRISM (2.0.1 part 6), so it reaches /api/pair and is told to install QEFTO.
            insist((req.headers["x-qefto"] == "1" || req.headers["x-prism"] == "1") && req.headers["origin"] == scheme + host, 403, msg("Open Qefto on its local address."))
            insist(req.headers["transfer-encoding"] == null, 400, "A fixed request length is required.")
        }
        // N-404: a phone that only broadcasts has no hub's page, no pairing and no files to share.
        val admit = routes.admit
        if (admit != null) {
            if (path == "/api/ticket") {
                insist(req.method == Method.POST, 405, "Use POST.")
                val key = admit(bodyJson(req).optString("ticket"), req.remoteIpAddress, plain)
                return json(200, obj("ok" to true)).also { it.addHeader("Set-Cookie", "${sessionCookie(plain)}=$key; ${cookieRules(plain)}; Max-Age=14400") }
            }
            insist(path.startsWith("/api/b/") || !path.startsWith("/api/") && path != "/" && path != "/index.html", 404, "Page unavailable.")
        }
        if (!path.startsWith("/api/")) {
            insist(reading, 405, "Method unavailable.")
            return static(req, path)
        }
        if (path.startsWith("/api/b/")) return broadcast(req, path, plain)
        if (path == "/api/pake") {
            // 2.0.1 part 4 (N-320): a QEFTO phone pairs by proving the code ([HubPake]), only over TLS, where the chain
            // this connection served is what both sides confirm.
            insist(req.method == Method.POST, 405, "Use POST.")
            insist(!plain, 403, msg("Pair over an encrypted connection."))
            val served = (socket.get() as? javax.net.ssl.SSLSocket)?.session?.localCertificates
            val answer = routes.access.pake.step(bodyJson(req), req.remoteIpAddress, HubPake.binding(served))
            return json(200, answer.json)
        }
        if (path == "/api/pair") {
            insist(req.method == Method.POST, 405, "Use POST.")
            val data = bodyJson(req)
            // 2.0.1 part 4 (owner): PRISM 2.0.0 and older phones send the code itself; phones now prove it instead. The
            // old phone shows this message, and the hub's pairing window says to update it.
            if (data.optBoolean("app")) {
                routes.access.oldPhoneAt = System.currentTimeMillis()
                throw HubError(409, msg("Install Qefto on this phone to connect: the other phone runs Qefto, PRISM's new name, which pairs phones a safer way."))
            }
            // beta59: a QEFTO phone says so ("app"), so senders know it takes their files itself.
            val key = routes.access.pair(data.optString("name"), data.optString("code"), req.remoteIpAddress, app = false, plain = plain, vpn = vpn)
            return json(200, obj("ok" to true)).also {
                it.addHeader("Set-Cookie", "${sessionCookie(plain)}=$key; ${cookieRules(plain)}; Max-Age=14400")
            }
        }
        val peer = session(req, plain)
        socket.get()?.let { s -> routes.access.tie(peer.id, s); ties.get()?.add { routes.access.untie(peer.id, s) } }
        return when {
            path == "/api/state" && req.method == Method.GET -> {
                if (hidden(req)) routes.access.saw(peer.id, hidden = true)
                json(200, routes.state(peer))
            }
            path == "/api/action" && req.method == Method.POST -> {
                // N-407: a paired device's list of a whole send's files ([HubLibrary.MOST_WAITING] of them).
                val data = bodyJson(req, 512 * 1024)
                when (data.optString("op")) {
                    // 2.1.1 (N-399): the device says it's going, so nobody waits to find out.
                    "leave" -> { routes.access.revoke(peer.id, socket.get()); json(200, obj("ok" to true)) }
                    "closing" -> { routes.access.closing(peer.id); json(200, obj("ok" to true)) }
                    in PageCasts.OPS -> json(200, (routes.pageCasts ?: throw HubError(404, "Unknown action.")).action(peer, data))
                    "castCert", "cast" -> { insist(!plain, 403, msg("Pair over an encrypted connection.")); json(200, routes.cast(peer, data, req.remoteIpAddress)) }
                    else -> json(200, routes.action(peer, data))
                }
            }
            path.startsWith("/api/page/") && (req.method == Method.POST || req.method == Method.GET) -> page(req, path, peer)
            // PATCH from browsers; POST too, for the QEFTO app sending to another phone (beta11).
            path.startsWith("/api/chunk/") && (req.method == Method.PATCH || req.method == Method.POST) -> {
                insist(req.headers["content-type"]?.substringBefore(';') == "application/octet-stream", 415, "Expected a file chunk.")
                val offset = req.parameters["offset"]?.singleOrNull()?.toLongOrNull() ?: throw HubError(400, "Missing byte offset.")
                json(200, obj("offset" to routes.library.chunk(path.substringAfterLast('/'), peer.id, offset, body(req, HubLibrary.MAX_CHUNK))))
            }
            reading && path.startsWith("/api/cast/") -> {
                val image = routes.castPicture(path.substringAfterLast('/')) ?: throw HubError(404, "No picture.")
                newFixedLengthResponse(Response.Status.OK, "image/jpeg", ByteArrayInputStream(image), image.size.toLong()).also { it.addHeader("Cache-Control", "private, max-age=3600") }
            }
            reading && path.startsWith("/api/file/") -> {
                val f = routes.library.get(path.substringAfterLast('/'), peer.id)
                stream(req, { FileInputStream(f.file).at(it) }, f.file.length(), f.name, f.mime, "\"" + f.digest + "\"", cache = false)
            }
            reading && path.startsWith("/api/received/") -> {
                val f = routes.library.received(path.substringAfterLast('/'), peer.id)
                val wire = socket.get()
                // 371: stopped, or the hub is closing: the connection ends, so the other side doesn't take a part for the whole.
                val check = { if (f.status != "complete") { runCatching { wire?.close() }; throw IOException(msg("The transfer ended.")) } }
                // beta59: what the recipient has read, so the sender sees it arrive. 371: only of a download (Save file, or a
                // QEFTO phone): playing it in the page doesn't save it.
                val saving = req.parameters.containsKey("download")
                stream(req, { at -> Fetched(f.file, check) { from, to -> if (saving) f.fetched(from, to) }.at(at) }, f.file.length(), f.name, f.mime,
                    "\"" + f.digest + "\"", cache = false)
            }
            else -> throw HubError(404, "Action unavailable.")
        }
    }

    private fun static(req: IHTTPSession, path: String): Response {
        val name = when {
            path == "/" -> "index.html"
            Regex("/b/[A-Za-z0-9_-]{8,40}/?").matches(path) -> "watch.html"
            else -> path.removePrefix("/")
        }
        // beta91: the phone's themes for the pages, and their fonts.
        if (name == "theme.css") {
            val css = routes.theme()
            val tag = themeTag(css)
            if (req.headers["if-none-match"] == tag) return notModified(tag, "no-cache")
            return newFixedLengthResponse(Response.Status.OK, "text/css; charset=utf-8", css).also {
                it.addHeader("ETag", tag); it.addHeader("Cache-Control", "no-cache")
            }
        }
        if (name.startsWith("font/") && name.endsWith(".ttf")) {
            val file = name.removePrefix("font/").removeSuffix(".ttf")
            val tag = "\"${routes.assetVersion}-$file\""
            if (req.headers["if-none-match"] == tag) return notModified(tag, "max-age=86400")
            val input = (WebThemes.fonts[file] ?: WebWords.fonts[file])?.let { routes.font(file) } ?: throw HubError(404, "Font unavailable.")
            return newChunkedResponse(Response.Status.OK, "font/ttf", input).also {
                it.addHeader("ETag", tag); it.addHeader("Cache-Control", "max-age=86400")
            }
        }
        // rc18: the themes' textures behind the pages.
        if (name.startsWith("texture/") && name.endsWith(".webp")) {
            val key = name.removePrefix("texture/").removeSuffix(".webp")
            val tag = "\"${routes.assetVersion}-texture-$key\""
            if (req.headers["if-none-match"] == tag) return notModified(tag, "max-age=86400")
            val image = dev.nostafobic.qefto.design.Textures.of(key)?.let { routes.texture(key) } ?: throw HubError(404, "Texture unavailable.")
            return newFixedLengthResponse(Response.Status.OK, "image/webp", java.io.ByteArrayInputStream(image), image.size.toLong()).also {
                it.addHeader("ETag", tag); it.addHeader("Cache-Control", "max-age=86400")
            }
        }
        val mime = STATIC[name] ?: throw HubError(404, "Page unavailable.")
        // 2.1.1 (N-393): the pages and what their scripts say, in this phone's language ([WebWords]).
        val worded = mime.startsWith("text/html") || name == "words.js"
        val tag = "\"${routes.assetVersion}-$name${if (worded) "-" + WebWords.tag else ""}\""
        if (req.headers["if-none-match"] == tag) return notModified(tag, "no-cache")
        val input = routes.asset(if (name == "words.js") WebWords.KEYS else name) ?: throw HubError(404, "Asset unavailable.")
        if (worded) {
            val text = input.use { it.readBytes().toString(Charsets.UTF_8) }
            return newFixedLengthResponse(Response.Status.OK, mime, if (name == "words.js") WebWords.script(text) else WebWords.page(text)).also {
                it.addHeader("ETag", tag); it.addHeader("Cache-Control", "no-cache")
            }
        }
        return newChunkedResponse(Response.Status.OK, mime, input).also {
            it.addHeader("ETag", tag); it.addHeader("Cache-Control", "no-cache")
        }
    }

    /**
     * Broadcast viewer API: `/api/b/<id>/(info|join|state|leave|live|file/<item>|thumb/<item>|sub/<item>)`; beta53 adds
     * `tracks/<item>` (its audio and subtitles), `audio/<item>` (prepare an audio track), `file/<item>?audio=n` and
     * `sub/<item>?track=n`.
     */
    private fun broadcast(req: IHTTPSession, path: String, plain: Boolean): Response {
        val parts = path.removePrefix("/api/b/").split('/')
        val id = parts.getOrNull(0).orEmpty()
        val op = parts.getOrNull(1).orEmpty()
        val itemId = parts.getOrNull(2).orEmpty()
        // N-406: a browser's broadcast has its own place and its own cookie, so one can watch it and the phone's at once.
        val pages = routes.pageCasts?.hub(id)
        val hub = pages ?: routes.broadcast
        val seat = viewerCookie(plain) + if (pages != null) "-$id" else ""
        when {
            // beta69: only devices paired with this hub see or join its broadcast (no links, no viewer codes).
            op == "info" && req.method == Method.GET -> {
                session(req, plain)
                return json(200, hub.info(id))
            }
            op == "join" && req.method == Method.POST -> {
                val data = bodyJson(req)
                val peer = session(req, plain)
                // N-404: a browser types the password here; a phone proves it first ("pake") and brings its pass.
                val typed = data.optString("password")
                // 2.2.1: typed just as the password was taken away, it isn't needed any more.
                val pass = if (typed.isNotEmpty() && hub.current?.locked != false) hub.door(id, peer).type(peer.id, typed) else data.optString("pass")
                val key = hub.join(id, peer, req.remoteIpAddress, socket.get(), pass)
                val (b, v) = hub.viewer(id, key)
                return json(200, hub.state(b, v).put("pass", pass)).also {
                    it.addHeader("Set-Cookie", "$seat=$key; ${cookieRules(plain)}; Max-Age=14400")
                }
            }
        }
        if (op == "pake" && req.method == Method.POST) {
            // N-404: a phone proves the password, as it proves a hub's code when it pairs, on the very certificate it sees.
            insist(!plain, 403, msg("Pair over an encrypted connection."))
            val peer = session(req, plain)
            return json(200, hub.door(id, peer).pake.step(bodyJson(req), peer.id, HubPake.binding((socket.get() as? SSLSocket)?.session?.localCertificates)).json)
        }
        val key = cookie(req, seat)
        val (b, viewer) = hub.viewer(id, key, hidden(req))
        // A viewer cookie sent in the clear only works from the address that joined (N-161).
        insist(!plain || viewer.client == req.remoteIpAddress, 401, msg("Open the broadcast again from the hub."))
        socket.get()?.let { s -> hub.tie(viewer.id, s); ties.get()?.add { hub.untie(viewer.id, s) } }
        return when {
            op == "state" && req.method == Method.GET -> {
                req.parameters["watching"]?.singleOrNull()?.take(64)?.let { viewer.watching = it }
                json(200, hub.state(b, viewer))
            }
            op == "leave" && req.method == Method.POST -> {
                hub.leave(key, socket.get())
                json(200, obj("ok" to true)).also { it.addHeader("Set-Cookie", "$seat=; ${cookieRules(plain)}; Max-Age=0") }
            }
            op == "file" && (req.method == Method.GET || req.method == Method.HEAD) -> {
                val item = b.item(itemId)
                viewer.watching = item.id
                val wire = socket.get()
                // 2.1.1 (N-400): taken out of the broadcast while it's playing, it stops here.
                val still = { if (!b.has(item.id)) { runCatching { wire?.close() }; throw IOException(msg("This file is not in the broadcast.")) } }
                val audio = req.parameters["audio"]?.singleOrNull()?.toIntOrNull()
                // A browser's video isn't fetched for a question about it (NanoHTTPD would read it all).
                val open: (Long) -> InputStream = if (req.method == Method.HEAD && item.far != null) { _ -> ByteArrayInputStream(ByteArray(0)) } else item::open
                if (audio == null) stream(req, open, item.size, item.name, item.mime, item.etag, cache = true, still = still)
                else {
                    // beta53: the copy with the audio track this viewer picked, once the host phone has made it.
                    val file = routes.tracks?.audioFile(b, item, audio) ?: throw HubError(409, msg("This audio track isn't ready yet."))
                    val mime = if (file.extension == "mp4") "video/mp4" else "video/x-matroska"
                    stream(req, { FileInputStream(file).at(it) }, file.length(), item.name, mime, "\"" + item.etag.trim('"') + "-a$audio\"", cache = true, still = still)
                }
            }
            op == "tracks" && req.method == Method.GET -> {
                val item = b.item(itemId)
                val tracks = routes.tracks ?: throw HubError(404, msg("Track choice isn't available."))
                json(200, runCatching { tracks.probe(b, item).json() }.getOrElse { e ->
                    obj("audio" to array(emptyList<Any>()), "subtitles" to array(emptyList<Any>()), "original" to -1,
                        "error" to ((e as? HubError)?.message ?: msg("The host phone couldn't read the tracks of this video.")))
                })
            }
            op == "audio" && req.method == Method.POST -> {
                val item = b.item(itemId)
                val tracks = routes.tracks ?: throw HubError(404, msg("Track choice isn't available."))
                val data = bodyJson(req)
                val n = data.optInt("track", -1)
                if (data.optBoolean("cancel")) { tracks.cancelAudio(b, item, n); json(200, obj("state" to "cancelled")) }
                else json(200, tracks.prepareAudio(b, item, n).json())
            }
            op == "live" && req.method == Method.GET -> {
                // One long response per viewer: the screen cast's frames as they're encoded (ScreenFeed's wire format).
                val feed = b.screen ?: throw HubError(404, msg("This broadcast isn't a live screen."))
                viewer.watching = LIVE_WATCHING
                newChunkedResponse(Response.Status.OK, "application/octet-stream", feed.open()).also {
                    it.addHeader("Cache-Control", "no-store")
                }
            }
            op == "thumb" && req.method == Method.GET -> jpeg(b.item(itemId).thumbnail())
            op == "sub" && req.method == Method.GET -> {
                val item = b.item(itemId)
                val track = req.parameters["track"]?.singleOrNull()?.toIntOrNull()
                val text = if (track != null) (routes.tracks ?: throw HubError(404, "No subtitles.")).subtitle(b, item, track)
                    else item.subtitlesVtt() ?: throw HubError(404, "No subtitles.")
                newFixedLengthResponse(Response.Status.OK, "text/vtt; charset=utf-8", text).also {
                    it.addHeader("Cache-Control", "private, max-age=3600")
                }
            }
            else -> throw HubError(404, "Action unavailable.")
        }
    }

    /** 2.1.1 (N-406): `/api/page/<id>/(ask|piece/<ask>|frames|thumb/<item>)`: the page a browser's broadcast runs in ([PageCast]). */
    private fun page(req: IHTTPSession, path: String, peer: HubPeer): Response {
        val parts = path.removePrefix("/api/page/").split('/')
        val cast = (routes.pageCasts ?: throw HubError(404, "Action unavailable.")).of(peer, parts[0])
        if (hidden(req)) routes.access.saw(peer.id, hidden = true)
        val op = parts.getOrNull(1)
        if (op == "thumb" && req.method == Method.GET) return jpeg(cast.picture(parts.getOrNull(2).orEmpty()))
        if (op != "ask") insist(req.headers["content-type"]?.substringBefore(';') == "application/octet-stream", 415, "Expected bytes.")
        return json(200, when (op) {
            "ask" -> cast.ask(bodyJson(req))
            "piece" -> cast.deliver(parts.getOrNull(2).orEmpty()) { size -> body(req, size) }
            "frames" -> cast.frames(body(req, MAX_FRAMES))
            else -> throw HubError(404, "Action unavailable.")
        })
    }

    private fun jpeg(image: ByteArray?): Response {
        if (image == null) throw HubError(404, "No thumbnail.")
        return newFixedLengthResponse(Response.Status.OK, "image/jpeg", ByteArrayInputStream(image), image.size.toLong()).also { it.addHeader("Cache-Control", "private, max-age=3600") }
    }

    /** The paired device behind this request's session cookie; a plain-HTTP session only from the address that paired. */
    private fun session(req: IHTTPSession, plain: Boolean) =
        routes.access.session(cookie(req, sessionCookie(plain)), req.remoteIpAddress, plain)

    /** The page says its tab is hidden, where browsers slow its questions down. */
    private fun hidden(req: IHTTPSession) = req.parameters["hidden"]?.singleOrNull() == "1"

    private fun sessionCookie(plain: Boolean) = if (plain) PLAIN_COOKIE else "__Host-qefto"
    private fun viewerCookie(plain: Boolean) = if (plain) PLAIN_VIEWER_COOKIE else BroadcastHub.COOKIE
    /** `__Host-` cookies must be Secure, which browsers refuse over plain HTTP; both kinds stay HttpOnly and SameSite=Strict. */
    private fun cookieRules(plain: Boolean) = if (plain) "Path=/; HttpOnly; SameSite=Strict" else "Path=/; Secure; HttpOnly; SameSite=Strict"

    private fun cookie(req: IHTTPSession, name: String) = req.headers["cookie"].orEmpty().split(';').map(String::trim)
        .firstOrNull { it.startsWith("$name=") }?.substringAfter('=').orEmpty()

    private fun bodyJson(req: IHTTPSession, limit: Int = 128 * 1024): JSONObject {
        insist(req.headers["content-type"]?.substringBefore(';') == "application/json", 415, "Expected JSON.")
        return JSONObject(body(req, limit).toString(Charsets.UTF_8))
    }

    private fun body(req: IHTTPSession, limit: Int): ByteArray {
        val length = req.headers["content-length"]?.toLongOrNull() ?: throw HubError(411, "Missing content length.")
        insist(length in 0..limit.toLong(), 413, "Request is too large.")
        return ByteArray(length.toInt()).also { DataInputStream(req.inputStream).readFully(it); bodyRead.set(true) }
    }

    /** beta94: the tag of a theme's stylesheet, as /theme.css's ETag and every API answer's X-Qefto-Theme. */
    internal fun themeTag(css: String) = "\"theme-${css.hashCode().toUInt().toString(16)}\""

    private fun json(code: Int, data: JSONObject) =
        newFixedLengthResponse(Response.Status.lookup(code), "application/json; charset=utf-8", data.toString())

    private fun notModified(tag: String, cache: String) =
        newFixedLengthResponse(Response.Status.NOT_MODIFIED, "text/plain", "").also {
            it.addHeader("ETag", tag); it.addHeader("Cache-Control", cache)
        }

    /**
     * Serves bytes with Range support, [open]ed at the first one asked for. [cache] allows private caching with ETag revalidation. [still] is asked before
     * every piece and throws once this may not go on.
     */
    private fun stream(req: IHTTPSession, open: (Long) -> InputStream, length: Long, name: String, type: String,
        etag: String, cache: Boolean, still: (() -> Unit)? = null): Response {
        val range = req.headers["range"]
        val cacheControl = if (cache) "private, max-age=3600" else "no-store"
        if (range == null && cache && req.headers["if-none-match"] == etag) return notModified(etag, cacheControl)
        val span = try { rangeOf(range, length) } catch (e: HubError) {
            return json(416, obj("error" to e.message)).also { it.addHeader("Content-Range", "bytes */$length") }
        }
        val mime = type.substringBefore(';').lowercase()
        val inline = mime in INLINE
        val input = open(span.start)
        val response = newFixedLengthResponse(if (range == null) Response.Status.OK else Response.Status.PARTIAL_CONTENT,
            if (inline) mime else "application/octet-stream", still?.let { Watched(input, it) } ?: input, span.length)
        response.addHeader("Accept-Ranges", "bytes")
        response.addHeader("ETag", etag)
        response.addHeader("Cache-Control", cacheControl)
        if (range != null) response.addHeader("Content-Range", "bytes ${span.start}-${span.start + span.length - 1}/$length")
        val encoded = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
        val disposition = if (inline && !req.parameters.containsKey("download")) "inline" else "attachment"
        response.addHeader("Content-Disposition", "$disposition; filename*=UTF-8''$encoded")
        return response
    }

    private class Watched(input: InputStream, private val still: () -> Unit) : java.io.FilterInputStream(input) {
        override fun read(): Int { still(); return super.read() }
        override fun read(b: ByteArray, off: Int, len: Int): Int { still(); return super.read(b, off, len) }
    }

    companion object {
        /** What a viewer's "watching" reads while they watch a live screen. */
        const val LIVE_WATCHING = "screen"
        /** Cookies for browsers on plain HTTP (beta71, N-161). */
        const val PLAIN_COOKIE = "qefto"
        const val PLAIN_VIEWER_COOKIE = "qefto-b"
        internal const val MAX_CONNECTIONS = 64
        /**
         * The most from one address: half, so there's always room for the others. A browser opens 6 whatever it does (counted
         * in Chromium: 40 files going up, a film playing, a third tab), 12 with a private window beside it; a Qefto phone about
         * a dozen. The rest is for devices that share an address, behind one router or VPN.
         */
        internal const val MOST_EACH = 32
        /** What a page sends of its screen at a time. */
        private const val MAX_FRAMES = 4 * 1024 * 1024
        private const val HANDSHAKE_TIMEOUT_MS = 20_000
        private const val TLS_HANDSHAKE = 0x16
        private val ON_ANDROID = runCatching { Class.forName("dalvik.system.VMRuntime") }.isSuccess
        private val SAFE_PATH = Regex("[A-Za-z0-9/_.~%?=&-]{1,512}")
        private val BUSY_RESPONSE = ("HTTP/1.1 503 Service Unavailable\r\nContent-Type: text/plain; charset=utf-8\r\n" +
            "Content-Length: 12\r\nRetry-After: 2\r\nConnection: close\r\n\r\nHub is busy.").toByteArray()
        private val STATIC = mapOf(
            "index.html" to "text/html; charset=utf-8",
            "watch.html" to "text/html; charset=utf-8",
            "hub.css" to "text/css; charset=utf-8",
            "watch.css" to "text/css; charset=utf-8",
            "hub.js" to "text/javascript; charset=utf-8",
            "transfer.js" to "text/javascript; charset=utf-8",
            "digest.js" to "text/javascript; charset=utf-8",
            "ui.js" to "text/javascript; charset=utf-8",
            "watch.js" to "text/javascript; charset=utf-8",
            "live.js" to "text/javascript; charset=utf-8",
            "golive.js" to "text/javascript; charset=utf-8",
            "onair.js" to "text/javascript; charset=utf-8",
            "sends.js" to "text/javascript; charset=utf-8",
            "screen.js" to "text/javascript; charset=utf-8",
            "tick.js" to "text/javascript; charset=utf-8",
            "theme.js" to "text/javascript; charset=utf-8",
            "lang.js" to "text/javascript; charset=utf-8",
            "words.js" to "text/javascript; charset=utf-8",
            "host-grotesk.woff2" to "font/woff2",
            "wordmark.woff" to "font/woff",
            "brand.png" to "image/png",
        )
        private val INLINE = setOf("video/mp4", "video/webm", "video/quicktime", "video/x-matroska", "video/ogg", "video/3gpp",
            "audio/mpeg", "audio/mp4", "audio/aac", "audio/ogg", "audio/opus", "audio/flac", "audio/wav", "audio/x-wav",
            "audio/webm", "audio/x-m4a")
    }
}
