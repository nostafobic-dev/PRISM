package dev.nostafobic.prism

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

internal data class HubTls(val ca: X509Certificate, val leaf: X509Certificate, val ssl: SSLContext) {
    val fingerprint: String get() = hex(MessageDigest.getInstance("SHA-256").digest(ca.encoded)).uppercase().chunked(2).joinToString(":")
    companion object {
        private const val alias = "prism.local-hub.root.v1"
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
            val certFile = File(context.noBackupFilesDir, "prism-ca.cer")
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
            return HubTls(ca, leaf, SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, random) })
        }

        internal fun certificate(key: KeyPair, signer: KeyPair, ca: X509Certificate?, hosts: Set<String>): X509Certificate {
            val now = System.currentTimeMillis()
            val subject = X500Name(if (ca == null) "CN=PRISM Local Hub Root" else "CN=PRISM Local Hub")
            val issuer = ca?.let { X500Name.getInstance(it.subjectX500Principal.encoded) } ?: subject
            val builder = JcaX509v3CertificateBuilder(issuer, BigInteger(155, random).add(BigInteger.ONE),
                Date(now - 86_400_000L), Date(now + (if (ca == null) 3650L else 30L) * 86_400_000), subject, key.public)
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

/** The phone's current VPN addresses (shown on the Remote access page). */
internal fun vpnAddresses(): Set<String> = vpnLinks().mapTo(linkedSetOf()) { it.address }

/** A VPN this phone is connected to: which one, if its address or interface says so, and its address there. */
internal data class VpnLink(val name: String, val address: String)

/**
 * The VPNs on this phone right now (beta60, owner: Remote access only saw them while the hub was on). Read straight
 * from the phone's network interfaces, so it works with the hub off. Tailscale is known by its 100.64/10 address;
 * ZeroTier (`zt`) and WireGuard (`wg`) by their interface where it's named; on Android most VPN apps share `tun`.
 */
internal fun vpnLinks(): List<VpnLink> = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
    .filter { vpnInterface(it.name, it.isUp, it.isLoopback) }
    .flatMap { d -> d.inetAddresses.toList().filter(::vpnAddress).mapNotNull { a -> a.hostAddress?.let { VpnLink(vpnName(d.name, a), it) } } }
    .distinctBy { it.address }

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
