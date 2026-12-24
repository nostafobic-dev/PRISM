package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.msg
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL

/**
 * One rule for every request the phone makes on someone else's behalf (audit F-03): only public
 * unicast addresses on http/https ports 80/443, re-checked on every redirect hop.
 *
 * Remaining gap: the HTTP stack resolves the host again after this check, so a DNS-rebinding
 * window of a few milliseconds remains, and yt-dlp follows its own redirects. Closing both needs
 * a local filtering proxy (ROADMAP stretch, audit C24).
 */
internal object OutboundPolicy {
    class Blocked(message: String) : IOException(message)

    private val redirects = setOf(301, 302, 303, 307, 308)
    const val MAX_REDIRECTS = 3

    fun isPublic(address: InetAddress): Boolean {
        val b = address.address.map { it.toInt() and 0xFF }
        return when (b.size) {
            4 -> publicV4(b)
            16 -> publicV6(b)
            else -> false
        }
    }

    private fun publicV4(b: List<Int>): Boolean = !(
        b[0] == 0 ||                                   // 0.0.0.0/8 "this network"
            b[0] == 10 ||                              // 10/8 private
            (b[0] == 100 && (b[1] and 0xC0) == 64) ||  // 100.64/10 carrier-grade NAT
            b[0] == 127 ||                             // loopback
            (b[0] == 169 && b[1] == 254) ||            // link-local
            (b[0] == 172 && (b[1] and 0xF0) == 16) ||  // 172.16/12 private
            (b[0] == 192 && b[1] == 0 && b[2] == 0) || // 192.0.0/24 protocol assignments
            (b[0] == 192 && b[1] == 0 && b[2] == 2) || // TEST-NET-1
            (b[0] == 192 && b[1] == 168) ||            // 192.168/16 private
            (b[0] == 198 && (b[1] and 0xFE) == 18) ||  // 198.18/15 benchmarking
            (b[0] == 198 && b[1] == 51 && b[2] == 100) || // TEST-NET-2
            (b[0] == 203 && b[1] == 0 && b[2] == 113) ||  // TEST-NET-3
            b[0] >= 224                                // multicast, reserved, broadcast
        )

    private fun publicV6(b: List<Int>): Boolean {
        val zeroPrefix = (0 until 10).all { b[it] == 0 }
        return when {
            (0 until 16).all { b[it] == 0 } -> false                                  // ::
            (0 until 15).all { b[it] == 0 } && b[15] == 1 -> false                    // ::1
            zeroPrefix && b[10] == 0xFF && b[11] == 0xFF -> publicV4(b.subList(12, 16)) // ::ffff:a.b.c.d
            zeroPrefix && b[10] == 0 && b[11] == 0 -> publicV4(b.subList(12, 16))      // ::a.b.c.d (compatible)
            b[0] == 0x00 && b[1] == 0x64 && b[2] == 0xFF && b[3] == 0x9B &&
                (4 until 12).all { b[it] == 0 } -> publicV4(b.subList(12, 16))      // 64:ff9b::/96 NAT64
            b[0] == 0x20 && b[1] == 0x02 -> publicV4(b.subList(2, 6))                  // 2002::/16 6to4
            (b[0] and 0xFE) == 0xFC -> false                                           // fc00::/7 unique local
            b[0] == 0xFE && (b[1] and 0xC0) == 0x80 -> false                           // fe80::/10 link-local
            b[0] == 0xFE && (b[1] and 0xC0) == 0xC0 -> false                           // fec0::/10 old site-local
            b[0] == 0xFF -> false                                                      // multicast
            b[0] == 0x20 && b[1] == 0x01 && b[2] == 0x0D && b[3] == 0xB8 -> false      // 2001:db8::/32 docs
            else -> true
        }
    }

    /** Resolves [host] and returns its addresses only if every one of them is public. */
    fun resolvePublic(host: String, resolver: (String) -> Array<InetAddress> = InetAddress::getAllByName): List<InetAddress> {
        val addresses = try { resolver(host).toList() } catch (e: Exception) { throw Blocked(msg("This site could not be found.")) }
        if (addresses.isEmpty() || !addresses.all(::isPublic)) throw Blocked(msg("Only public internet addresses are allowed."))
        return addresses
    }

    /** Validates a full URL: scheme, port, a dotted host name, and public addresses. */
    fun check(uri: URI, resolver: (String) -> Array<InetAddress> = InetAddress::getAllByName) {
        val host = uri.host ?: throw Blocked(msg("This link has no host."))
        if (uri.scheme?.lowercase() !in setOf("http", "https")) throw Blocked(msg("Only http and https links are allowed."))
        if (uri.port !in setOf(-1, 80, 443)) throw Blocked(msg("Only standard web ports are allowed."))
        if (uri.userInfo != null) throw Blocked(msg("Links with embedded credentials are not allowed."))
        if (!host.trim('[', ']').contains('.') && !host.contains(':')) throw Blocked(msg("Enter a public site address."))
        resolvePublic(host.trim('[', ']'), resolver)
    }

    /**
     * Opens [url] following at most [MAX_REDIRECTS] redirects by hand, validating every hop before
     * connecting. Returns a connection whose response is not a redirect.
     */
    fun open(
        url: String,
        resolver: (String) -> Array<InetAddress> = InetAddress::getAllByName,
        connect: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
        configure: (HttpURLConnection) -> Unit = {},
    ): HttpURLConnection {
        var current = URI(url)
        repeat(MAX_REDIRECTS + 1) {
            check(current, resolver)
            val connection = connect(current.toURL())
            connection.instanceFollowRedirects = false
            configure(connection)
            val status = connection.responseCode
            if (status !in redirects) return connection
            val location = connection.getHeaderField("Location")
            connection.disconnect()
            if (location.isNullOrBlank()) throw Blocked(msg("The site sent an empty redirect."))
            current = current.resolve(location.trim())
        }
        throw Blocked(msg("The site redirected too many times."))
    }
}
