package dev.nostafobic.qefto

import java.io.InputStream
import java.net.InetAddress
import java.net.Socket
import javax.net.ssl.SSLSocketFactory

/**
 * beta82 (owner: typing the hub's address without http:// made Brave try https:// and show "Your connection is not
 * private"; chose a fixed hello, and to keep encrypted browsers as a switch, N-189). The hub answers plain HTTP and
 * TLS on one port. A QEFTO app now says [BYTES] before its TLS handshake, so the hub knows to speak TLS to it; a TLS
 * attempt without it comes from a browser and is turned away with a TLS alert (unless Browser setup › Encrypted in a
 * browser is on), so the browser falls back to http:// by itself, with no warning.
 *
 * The hello isn't a secret and doesn't need to be: it only says which of the two the hub should speak. What keeps the
 * hub private is unchanged: a device needs the pairing code shown on the hub's phone (8 characters, two minutes, six
 * wrong tries a minute), and the app accepts only the hub certificate whose fingerprint it was given or confirmed.
 */
internal object HubHello {
    /** Starts with '~', which no HTTP request (a method name) and no TLS record (0x16) starts with. */
    val BYTES: ByteArray = "~QEFTO/1\n".toByteArray(Charsets.US_ASCII)
    /**
     * 2.0.1 part 6 (the rename): what a PRISM phone says, the same length. The hub still takes it, so a phone still on
     * PRISM reaches the pairing step and is told to install QEFTO, instead of failing without a word.
     */
    val LEGACY: ByteArray = "~PRISM/1\n".toByteArray(Charsets.US_ASCII)
    const val FIRST = '~'.code

    /** A TLS alert record: fatal, handshake_failure. Browsers treat it as "no https here" and fall back to http://. */
    val REFUSAL: ByteArray = byteArrayOf(0x15, 0x03, 0x03, 0x00, 0x02, 0x02, 0x28)

    /** Reads the rest of the hello from [input] after its first byte; false if it isn't QEFTO's (or PRISM's). */
    fun readRest(input: InputStream): Boolean {
        val rest = ByteArray(BYTES.size - 1)
        var got = 0
        while (got < rest.size) {
            val n = input.read(rest, got, rest.size - got)
            if (n < 0) return false
            got += n
        }
        return rest.contentEquals(BYTES.copyOfRange(1, BYTES.size)) || rest.contentEquals(LEGACY.copyOfRange(1, LEGACY.size))
    }

    /**
     * [delegate], but a connection to a hub [isHub] knows ("host:port") begins with the hello, before TLS. Every other
     * connection is exactly [delegate]'s, so websites never see it.
     */
    fun factory(delegate: SSLSocketFactory, isHub: (String) -> Boolean): SSLSocketFactory = object : SSLSocketFactory() {
        override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
        override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

        override fun createSocket(s: Socket, host: String, port: Int, autoClose: Boolean): Socket {
            if (isHub("$host:$port") || isHub("[$host]:$port")) s.getOutputStream().apply { write(BYTES); flush() }
            return delegate.createSocket(s, host, port, autoClose)
        }

        override fun createSocket(host: String, port: Int): Socket = createSocket(Socket(host, port), host, port, true)
        override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
            createSocket(Socket(host, port, localHost, localPort), host, port, true)
        override fun createSocket(host: InetAddress, port: Int): Socket =
            createSocket(Socket(host, port), host.hostAddress ?: host.hostName, port, true)
        override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
            createSocket(Socket(address, port, localAddress, localPort), address.hostAddress ?: address.hostName, port, true)
    }
}
