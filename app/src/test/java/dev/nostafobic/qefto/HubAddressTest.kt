package dev.nostafobic.qefto

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

/**
 * Brief §12: what the hub binds to and puts in its certificate, checked before the bring-your-own-tunnel guide
 * promises anything. A VPN app on the phone (Tailscale, ZeroTier, WireGuard: all `tun` on Android) is never used;
 * reaching the phone's ordinary LAN address through a router or subnet router is what works.
 */
class HubAddressTest {
    private fun up(name: String, pointToPoint: Boolean = false) = hubInterface(name, up = true, loopback = false, pointToPoint = pointToPoint)

    @Test fun wifiEthernetHotspotTetheringAndDirectAreServed() {
        for (name in listOf("wlan0", "wlan1", "swlan0", "eth0", "ap0", "softap0", "p2p-wlan0-0", "p2p0", "rndis0", "bridge0", "br-lan", "wl0"))
            assertTrue(name, up(name))
        assertFalse("down", hubInterface("wlan0", up = false, loopback = false, pointToPoint = false))
    }

    @Test fun vpnTunnelAndMobileInterfacesAreNot() {
        for (name in listOf("tun0", "tun1", "tailscale0", "wg0", "zt5u4y7abc", "ztabcdef12", "ppp0", "ipsec0", "rmnet_data0", "ccmni0", "lo", "dummy0"))
            assertFalse(name, up(name))
        assertFalse("a point-to-point link is never served, whatever its name", up("wlan0", pointToPoint = true))
    }

    @Test fun onlyPrivateIpv4AddressesGoIntoTheCertificate() {
        fun ip(text: String) = InetAddress.getByName(text)
        for (text in listOf("192.168.1.23", "192.168.49.1", "10.0.0.5", "172.16.4.2", "169.254.10.20")) assertTrue(text, hubAddress(ip(text)))
        // Tailscale's 100.64.0.0/10, public addresses and IPv6 are not.
        for (text in listOf("100.101.102.103", "100.64.0.1", "8.8.8.8", "203.0.113.9", "fd7a:115c:a1e0::1", "fe80::1")) assertFalse(text, hubAddress(ip(text)))
    }
}
