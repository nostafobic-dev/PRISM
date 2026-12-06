package dev.nostafobic.prism

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

/**
 * Remote access (N-35): VPN addresses, host names in the certificate, and the pairing cap. The bore tunnel's tests moved
 * to removed_features/remote-tunnels/ with it (beta75, N-167).
 */
class RemoteAccessTest {

    @Test fun vpnAddressesAreOptInAndPrivateOnly() {
        assertFalse("the normal hub never listens on a VPN", hubInterface("tun0", up = true, loopback = false, pointToPoint = true))
        assertTrue(vpnInterface("tun0", up = true, loopback = false))
        assertTrue(vpnInterface("tailscale0", up = true, loopback = false))
        assertFalse(vpnInterface("rmnet_data0", up = true, loopback = false))
        assertFalse(vpnInterface("wlan0", up = true, loopback = false))
        assertTrue(vpnAddress(InetAddress.getByName("100.101.102.103")))   // Tailscale
        assertTrue(vpnAddress(InetAddress.getByName("10.147.17.5")))       // ZeroTier
        assertFalse(vpnAddress(InetAddress.getByName("8.8.8.8")))
        assertFalse(vpnAddress(InetAddress.getByName("100.128.0.1")))      // outside 100.64/10
    }

    @Test fun certificatesCoverTunnelHostNames() {
        val keys = java.security.KeyPairGenerator.getInstance("EC").apply { initialize(java.security.spec.ECGenParameterSpec("secp256r1")) }
        val root = keys.generateKeyPair()
        val ca = HubTls.certificate(root, root, null, emptySet())
        val leaf = HubTls.certificate(keys.generateKeyPair(), root, ca, setOf("192.168.1.20", "bore.pub"))
        val names = leaf.subjectAlternativeNames.map { (it[0] as Int) to it[1].toString() }.toSet()
        assertTrue(7 to "192.168.1.20" in names)   // iPAddress
        assertTrue(2 to "bore.pub" in names)       // dNSName
    }

    @Test fun wrongCodesFromManyAddressesPausePairingForEveryone() {
        val access = HubAccess()
        access.issue("pair")
        repeat(GLOBAL_FAILURES) { i ->
            val error = runCatching { access.consume("pair", "WRONGCDE", "10.0.0.$i") }.exceptionOrNull() as HubError
            assertEquals(403, error.status)
        }
        val paused = runCatching { access.consume("pair", "WRONGCDE", "10.0.1.1") }.exceptionOrNull() as HubError
        assertEquals("a new address is paused too", 429, paused.status)
    }
}
