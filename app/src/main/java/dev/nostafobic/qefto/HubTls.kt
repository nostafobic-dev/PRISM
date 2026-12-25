package dev.nostafobic.qefto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.*
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.security.*
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

internal data class HubTls(val ca: X509Certificate, val leaf: X509Certificate, val ssl: SSLContext,
    /** 2.1.1 (N-404): signs a certificate for a broadcasting phone's key at one address; null where the hub's own key isn't at hand (tests). */
    val sign: ((PublicKey, String) -> X509Certificate)? = null) {
    val fingerprint: String get() = hex(MessageDigest.getInstance("SHA-256").digest(ca.encoded)).uppercase().chunked(2).joinToString(":")
    companion object {
        private const val alias = "qefto.local-hub.root.v1"
        private val random = SecureRandom()

        @Synchronized fun open(context: Context, hosts: Set<String>): HubTls {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (!ks.containsAlias(alias)) {
                KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore").apply {
                    initialize(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                        .setDigests(KeyProperties.DIGEST_SHA256).setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1")).build())
                }.generateKeyPair()
            }
            val pair = KeyPair(ks.getCertificate(alias).publicKey, ks.getKey(alias, null) as PrivateKey)
            val certFile = File(context.noBackupFilesDir, "qefto-ca.cer")
            val existing = runCatching { certFile.inputStream().use {
                CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate
            }.also { it.checkValidity(); require(MessageDigest.isEqual(it.publicKey.encoded, pair.public.encoded)) } }.getOrNull()
            val ca = existing ?: certificate(pair, pair, null, emptySet()).also { certFile.writeBytes(it.encoded) }
            val leafKey = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
            val leaf = certificate(leafKey, pair, ca, hosts)
            val store = KeyStore.getInstance("PKCS12").apply {
                load(null); setKeyEntry("hub", leafKey.private, CharArray(0), arrayOf(leaf, ca))
            }
            val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, CharArray(0)) }
            return HubTls(ca, leaf, SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, random) }) { key, address -> certificate(key, pair, ca, setOf(address), CAST_DAYS) }
        }

        /** How long a broadcasting phone's certificate is good for: longer than any broadcast, not longer than it needs. */
        private const val CAST_DAYS = 2L

        internal fun certificate(key: KeyPair, signer: KeyPair, ca: X509Certificate?, hosts: Set<String>) = certificate(key.public, signer, ca, hosts)
        /** A certificate for [key] signed by [signer]: an authority of its own when [ca] is null, else a server's for [hosts], good for [days]. */
        internal fun certificate(key: PublicKey, signer: KeyPair, ca: X509Certificate?, hosts: Set<String>, days: Long = 30L): X509Certificate {
            val now = System.currentTimeMillis()
            val subject = X500Name(if (ca == null) "CN=Qefto Local Hub Root" else "CN=Qefto Local Hub")
            val issuer = ca?.let { X500Name.getInstance(it.subjectX500Principal.encoded) } ?: subject
            val builder = JcaX509v3CertificateBuilder(issuer, BigInteger(155, random).add(BigInteger.ONE),
                Date(now - 86_400_000L), Date(now + (if (ca == null) 3650L else days) * 86_400_000), subject, key)
            builder.addExtension(Extension.basicConstraints, true, if (ca == null) BasicConstraints(0) else BasicConstraints(false))
            builder.addExtension(Extension.keyUsage, true, KeyUsage(if (ca == null) KeyUsage.keyCertSign or KeyUsage.cRLSign else KeyUsage.digitalSignature))
            if (ca != null) {
                // IP addresses for the local and VPN listeners; host names for tunnels the user set up (N-35).
                builder.addExtension(Extension.subjectAlternativeName, false, GeneralNames(hosts.map {
                    GeneralName(if (ipLiteral(it)) GeneralName.iPAddress else GeneralName.dNSName, it)
                }.toTypedArray()))
                builder.addExtension(Extension.extendedKeyUsage, false, ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth))
            }
            val signed = builder.build(JcaContentSignerBuilder("SHA256withECDSA").build(signer.private))
            return JcaX509CertificateConverter().getCertificate(signed).also { it.verify(signer.public) }
        }
    }
}

private val hubInterfaces = Regex("(?i)^(wlan|swlan|wifi|eth|en|ap|softap|p2p|aware|bridge|br-|rndis|tether|wl).*")

/**
 * Interfaces the hub listens on, and so the addresses in its certificate: Wi-Fi, Ethernet, hotspot, USB tethering
 * and Wi-Fi Direct. VPN and tunnel interfaces (Android's `tun`, WireGuard `wg`, `tailscale`, ZeroTier `zt`, `ppp`,
 * `ipsec`) and mobile data (`rmnet`) are not, so a VPN app on the phone never exposes the hub on its tunnel address.
 */
internal fun hubInterface(name: String, up: Boolean, loopback: Boolean, pointToPoint: Boolean) =
    up && !loopback && !pointToPoint && hubInterfaces.matches(name)

/** Only private IPv4 (10/8, 172.16/12, 192.168/16) and link-local; never public or carrier-grade NAT (100.64/10, Tailscale). */
internal fun hubAddress(address: InetAddress) = address is Inet4Address && (address.isSiteLocalAddress || address.isLinkLocalAddress)

internal fun ipLiteral(host: String) = Regex("""\d{1,3}(\.\d{1,3}){3}""").matches(host) || ':' in host

private val vpnInterfaces = Regex("(?i)^(tun|wg|tailscale|zt|utun|ts).*")

/**
 * Remote access through a VPN (N-35, opt-in): Tailscale, ZeroTier and WireGuard interfaces, and only their private
 * or carrier-grade NAT addresses (Tailscale uses 100.64/10). Mobile data and public addresses are never used.
 */
internal fun vpnInterface(name: String, up: Boolean, loopback: Boolean) = up && !loopback && vpnInterfaces.matches(name)
internal fun vpnAddress(address: InetAddress): Boolean {
    if (address !is Inet4Address) return false
    val b = address.address.map { it.toInt() and 0xFF }
    return address.isSiteLocalAddress || (b[0] == 100 && (b[1] and 0xC0) == 64)
}

/**
 * A VPN this phone is connected to: which one, if its address or interface says so, and its address there.
 * [internet] (beta81): it looks like a VPN for the internet (1.1.1.1, Proton, Nord…), not a private network of your
 * devices, so other devices most likely can't reach this phone through it.
 */
internal data class VpnLink(val name: String, val address: String, val internet: Boolean = false)

/** What 1.1.1.1's VPN (Cloudflare WARP) is called on the Remote access page. */
internal const val WARP_NAME = "1.1.1.1 (WARP)"

/**
 * The VPNs on this phone right now (beta60, owner: Remote access only saw them while the hub was on). Read straight
 * from the phone's network interfaces, so it works with the hub off. Tailscale is known by its 100.64/10 address;
 * ZeroTier (`zt`) and WireGuard (`wg`) by their interface where it's named; on Android most VPN apps share `tun`.
 */
internal fun vpnLinks(carryingEverything: Set<String> = emptySet()): List<VpnLink> = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
    .filter { vpnInterface(it.name, it.isUp, it.isLoopback) }
    .flatMap { d ->
        val all = d.inetAddresses.toList()
        // beta81 (owner: "show a note for non-private VPNs"): 1.1.1.1 is known for sure by its Cloudflare address; other
        // VPNs that send all the phone's traffic through them look like Proton, Nord and the like. Tailscale, ZeroTier
        // and WireGuard, when named, are private networks whatever their routes (Tailscale with an exit node too).
        val warp = all.any(::cloudflareAddress)
        all.filter(::vpnAddress).mapNotNull { a ->
            a.hostAddress?.let { address ->
                val name = if (warp) WARP_NAME else vpnName(d.name, a)
                VpnLink(name, address, internet = warp || (name == "A VPN" && d.name in carryingEverything))
            }
        }
    }
    .distinctBy { it.address }

/** An address in Cloudflare's 2606:4700::/32, which 1.1.1.1's VPN (WARP) gives the phone. */
internal fun cloudflareAddress(address: InetAddress): Boolean {
    val b = address.address
    return address is java.net.Inet6Address && b[0] == 0x26.toByte() && b[1] == 0x06.toByte() && b[2] == 0x47.toByte() && b[3] == 0x00.toByte()
}

/**
 * The VPNs (by interface) that send all of this phone's traffic through them (beta81), from the routes Android
 * reports: a default route, or OpenVPN's two halves 0.0.0.0/1 and 128.0.0.0/1. Private networks route only their own
 * addresses (Tailscale 100.64.0.0/10, a ZeroTier or WireGuard subnet).
 */
@Suppress("DEPRECATION") // allNetworks: a one-off look, no callback needed
internal fun vpnsCarryingEverything(context: Context): Set<String> {
    val connectivity = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return emptySet()
    return runCatching {
        connectivity.allNetworks.mapNotNull { network ->
            val caps = connectivity.getNetworkCapabilities(network) ?: return@mapNotNull null
            if (!caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) return@mapNotNull null
            val link = connectivity.getLinkProperties(network) ?: return@mapNotNull null
            // Android 13+ also lists routes a VPN excludes (THROW); before that every route it reports is a real one.
            val routes = link.routes.filter { android.os.Build.VERSION.SDK_INT < 33 || it.type == android.net.RouteInfo.RTN_UNICAST }
                .mapNotNull { r -> r.destination?.let { (it.address.hostAddress ?: return@let null) to it.prefixLength } }
            link.interfaceName?.takeIf { carriesEverything(routes) }
        }.toSet()
    }.getOrDefault(emptySet())
}

/** Whether these routes (address, prefix length) send all traffic: a default route, or both halves of IPv4. */
internal fun carriesEverything(routes: List<Pair<String, Int>>): Boolean =
    routes.any { (address, length) -> length == 0 } ||
        (("0.0.0.0" to 1) in routes && ("128.0.0.0" to 1) in routes)

internal fun vpnName(interfaceName: String, address: InetAddress): String {
    val b = address.address.map { it.toInt() and 0xFF }
    return when {
        address is Inet4Address && b[0] == 100 && (b[1] and 0xC0) == 64 -> "Tailscale"
        interfaceName.startsWith("tailscale", ignoreCase = true) -> "Tailscale"
        interfaceName.startsWith("zt", ignoreCase = true) -> "ZeroTier"
        interfaceName.startsWith("wg", ignoreCase = true) -> "WireGuard"
        else -> "A VPN"
    }
}

/** This phone's addresses that are on a VPN and on nothing else. */
internal fun vpnAddresses(): Set<String> = lanAddresses(true) - lanAddresses()

internal fun lanAddresses(vpn: Boolean = false): Set<String> {
    val found = linkedSetOf("127.0.0.1")
    val devices = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
    devices.filter { hubInterface(it.name, it.isUp, it.isLoopback, it.isPointToPoint) }.forEach { device ->
        device.inetAddresses.toList().filter(::hubAddress).mapNotNullTo(found) { it.hostAddress }
    }
    if (vpn) devices.filter { vpnInterface(it.name, it.isUp, it.isLoopback) }.forEach { device ->
        device.inetAddresses.toList().filter(::vpnAddress).mapNotNullTo(found) { it.hostAddress }
    }
    return found
}
