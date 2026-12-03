package dev.nostafobic.prism

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL

/** Audit F-03: outbound requests reach only public addresses, on every hop. */
class OutboundPolicyTest {
    private fun ip(text: String) = InetAddress.getByName(text)

    @Test fun blocksPrivateAndSpecialIpv4() {
        listOf("0.0.0.0", "0.1.2.3", "10.0.0.1", "100.64.0.1", "100.127.255.254", "127.0.0.1", "169.254.169.254",
            "172.16.0.1", "172.31.255.255", "192.0.0.8", "192.168.1.1", "198.18.0.1", "198.19.255.1",
            "224.0.0.1", "239.255.255.250", "240.0.0.1", "255.255.255.255").forEach {
            assertFalse(it, OutboundPolicy.isPublic(ip(it)))
        }
    }

    @Test fun allowsPublicIpv4() {
        listOf("1.1.1.1", "8.8.8.8", "100.63.255.255", "100.128.0.1", "172.15.0.1", "172.32.0.1", "142.250.72.14").forEach {
            assertTrue(it, OutboundPolicy.isPublic(ip(it)))
        }
    }

    @Test fun blocksSpecialIpv6IncludingEmbeddedIpv4() {
        listOf("::", "::1", "fc00::1", "fd12:3456::1", "fe80::1", "fec0::1", "ff02::1", "2001:db8::1",
            "::127.0.0.1", "64:ff9b::a00:1", "2002:c0a8:0101::1").forEach {
            assertFalse(it, OutboundPolicy.isPublic(ip(it)))
        }
        // An IPv4-mapped address built as raw bytes, so Java cannot normalise it away.
        val mapped = InetAddress.getByAddress(ByteArray(16).also { it[10] = -1; it[11] = -1; it[12] = 10; it[15] = 1 })
        assertFalse(OutboundPolicy.isPublic(mapped))
    }

    @Test fun allowsPublicIpv6() {
        listOf("2606:4700:4700::1111", "2a00:1450:4001:80b::200e", "64:ff9b::808:808").forEach {
            assertTrue(it, OutboundPolicy.isPublic(ip(it)))
        }
    }

    @Test fun hostIsRejectedIfAnyResolvedAddressIsPrivate() {
        val resolver: (String) -> Array<InetAddress> = { arrayOf(ip("93.184.216.34"), ip("10.0.0.5")) }
        assertThrows(OutboundPolicy.Blocked::class.java) { OutboundPolicy.resolvePublic("mixed.example", resolver) }
    }

    @Test fun urlRulesCoverSchemePortCredentialsAndDots() {
        val public: (String) -> Array<InetAddress> = { arrayOf(ip("93.184.216.34")) }
        OutboundPolicy.check(URI("https://media.example/v"), public)
        listOf("ftp://media.example/", "https://media.example:8443/", "https://user:pw@media.example/", "http://intranet/")
            .forEach { assertThrows(it, OutboundPolicy.Blocked::class.java) { OutboundPolicy.check(URI(it), public) } }
    }

    /** A connection that answers with a fixed status and headers, without any network. */
    private class Canned(url: URL, private val status: Int, private val headers: Map<String, String> = emptyMap()) :
        HttpURLConnection(url) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = status
        override fun getHeaderField(name: String?) = headers[name]
        override fun getInputStream() = ByteArrayInputStream("WEBVTT".toByteArray())
    }

    private val dns: (String) -> Array<InetAddress> = { host ->
        when (host) {
            "cdn.example", "mirror.example" -> arrayOf(ip("93.184.216.34"))
            "rebind.example" -> arrayOf(ip("192.168.0.10"))
            else -> InetAddress.getAllByName(host)
        }
    }

    @Test fun redirectToLoopbackOrPrivateHostIsRejected() {
        val visited = mutableListOf<String>()
        fun site(target: String): (URL) -> HttpURLConnection = { url ->
            visited += url.host
            if (url.host == "cdn.example") Canned(url, 302, mapOf("Location" to target)) else Canned(url, 200)
        }
        assertThrows(OutboundPolicy.Blocked::class.java) {
            OutboundPolicy.open("https://cdn.example/a.vtt", dns, site("http://127.0.0.1/admin"))
        }
        assertThrows(OutboundPolicy.Blocked::class.java) {
            OutboundPolicy.open("https://cdn.example/a.vtt", dns, site("https://rebind.example/x"))
        }
        assertEquals(listOf("cdn.example", "cdn.example"), visited)
    }

    @Test fun publicToPublicRedirectIsFollowedAndLoopsAreCapped() {
        val ok = OutboundPolicy.open("https://cdn.example/a.vtt", dns, { url ->
            if (url.host == "cdn.example") Canned(url, 301, mapOf("Location" to "https://mirror.example/a.vtt")) else Canned(url, 200)
        })
        assertEquals(200, ok.responseCode)
        assertEquals("mirror.example", ok.url.host)
        assertThrows(OutboundPolicy.Blocked::class.java) {
            OutboundPolicy.open("https://cdn.example/loop", dns, { url -> Canned(url, 302, mapOf("Location" to "/loop")) })
        }
    }
}
