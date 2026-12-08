package dev.nostafobic.prism

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Audit F-01: Send and Receive are exclusive and every switch tears down first. */
class NearbyLinksTest {
    private class FakeDriver : P2pDriver {
        override val supported = true
        val calls = mutableListOf<String>()
        val pending = mutableListOf<Pair<String, (Int?) -> Unit>>()
        var events: P2pEvents? = null
        override fun listen(events: P2pEvents) { this.events = events }
        private fun record(name: String, done: (Int?) -> Unit) { calls += name; pending += name to done }
        override fun createGroup(done: (Int?) -> Unit) = record("create", done)
        override fun removeGroup(done: (Int?) -> Unit) = record("remove", done)
        override fun discoverPeers(done: (Int?) -> Unit) = record("discover", done)
        override fun stopPeerDiscovery(done: (Int?) -> Unit) = record("stopDiscovery", done)
        override fun cancelConnect(done: (Int?) -> Unit) = record("cancelConnect", done)
        override fun connect(address: String, done: (Int?) -> Unit) = record("connect", done)
        override fun groupInfo(done: (String, String, Int, Int) -> Unit) { calls += "info"; done("DIRECT-ab-PRISM", "secret12", 0, 5180) }
        override fun close() { calls += "close" }
        /** Completes every queued callback with [reason]. */
        fun answer(reason: Int? = null) { val now = pending.toList(); pending.clear(); now.forEach { it.second(reason) } }
    }

    private val timeouts = mutableListOf<() -> Unit>()
    private val driver = FakeDriver()
    private val links = NearbyLinks(driver) { _, action -> timeouts += action; ({ timeouts.remove(action) }) }

    @Test fun hostingTearsDownFirstThenCreatesGroupAndShowsGroupInfo() {
        links.startHosting()
        assertEquals(LinkMode.Stopping, links.state.mode)
        assertEquals(listOf("stopDiscovery", "cancelConnect", "remove"), driver.calls)
        driver.answer()
        assertEquals(LinkMode.Hosting, links.state.mode)
        assertEquals("create", driver.calls.last())
        driver.answer()
        assertEquals("DIRECT-ab-PRISM", links.state.groupName)
        assertEquals("secret12", links.state.passphrase)
        assertEquals("5 GHz", links.state.band)
    }

    @Test fun switchingToReceiveWaitsForTeardown() {
        links.startHosting(); driver.answer(); driver.answer()
        driver.calls.clear()
        links.startFinding()
        assertEquals(LinkMode.Stopping, links.state.mode)
        assertTrue("discover" !in driver.calls)
        driver.answer()
        assertEquals(LinkMode.Finding, links.state.mode)
        assertEquals("discover", driver.calls.last())
    }

    @Test fun teardownTimesOutAfterThreeSecondsIfTheFrameworkIsSilent() {
        links.startFinding()
        assertEquals(LinkMode.Stopping, links.state.mode)
        timeouts.toList().forEach { it() }
        assertEquals(LinkMode.Finding, links.state.mode)
    }

    @Test fun doubleTapIsIdempotent() {
        links.startHosting(); driver.answer(); driver.answer()
        val before = driver.calls.size
        links.startHosting()
        assertEquals(before, driver.calls.size)
    }

    @Test fun stopClearsEverything() {
        links.startHosting(); driver.answer(); driver.answer()
        links.stop(); driver.answer()
        assertEquals(LinkMode.Idle, links.state.mode)
        assertEquals("", links.state.groupName)
        assertEquals("Stopped.", links.state.message)
    }

    @Test fun failureIsPlainLanguageAndReturnsToIdle() {
        links.startHosting(); driver.answer(); driver.answer(2)
        assertEquals(LinkMode.Idle, links.state.mode)
        assertTrue(links.state.message.contains("busy"))
    }

    @Test fun receiverJoinsAndLosesConnection() {
        links.startFinding(); driver.answer(); driver.answer()
        driver.events!!.peers(listOf(NearbyPeer("Pixel", "aa:bb")))
        links.connect(links.state.peers.single())
        assertEquals(LinkMode.Joining, links.state.mode)
        driver.events!!.connection(formed = true, owner = false, ownerAddress = "192.168.49.1")
        assertEquals(LinkMode.Joined, links.state.mode)
        assertEquals("192.168.49.1", links.state.owner)
        driver.events!!.connection(formed = false, owner = false, ownerAddress = "")
        assertEquals(LinkMode.Idle, links.state.mode)
    }

    @Test fun directTurnedOffReturnsToIdle() {
        links.startHosting(); driver.answer(); driver.answer()
        driver.events!!.enabled(false)
        assertEquals(LinkMode.Idle, links.state.mode)
    }
}
