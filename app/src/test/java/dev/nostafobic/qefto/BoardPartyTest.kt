package dev.nostafobic.qefto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream

/** Hub clipboard and broadcast watch party. */
class BoardPartyTest {
    private var time = 1_000_000L
    private val alice = HubPeer("a", "Alice", Long.MAX_VALUE)
    private val bob = HubPeer("b", "Bob", Long.MAX_VALUE)
    private fun status(run: () -> Unit) = (assertThrows(HubError::class.java, run)).status

    @Test fun boardKeepsNewestFirstCleansTextAndCapsSize() {
        val board = HubBoard { time }
        board.post(alice, "first")
        board.post(bob, "  second\u0007 line\r\nnext  ")
        assertEquals(listOf("second line\nnext", "first"), board.list().map { it.text })
        assertEquals(400, status { board.post(alice, "   ") })
        assertEquals(413, status { board.post(alice, "x".repeat(HubBoard.MAX_CHARS + 1)) })
        repeat(HubBoard.MAX_CLIPS + 5) { i -> time += 4_000; board.post(if (i % 2 == 0) alice else bob, "n$i") }
        assertEquals(HubBoard.MAX_CLIPS, board.list().size)
    }

    @Test fun boardRateLimitsAndOnlyAuthorOrHostRemoves() {
        val board = HubBoard { time }
        repeat(HubBoard.MAX_PER_MINUTE) { board.post(alice, "m$it") }
        assertEquals(429, status { board.post(alice, "too many") })
        time += 60_001
        val clip = board.post(alice, "later")
        assertEquals(403, status { board.remove(clip.id, bob.id) })
        board.remove(clip.id, "host")
        assertFalse(board.list().any { it.id == clip.id })
        val json = board.json(alice.id, time + 5_000).getJSONObject(0)
        assertTrue(json.getLong("ageMs") >= 5_000)
    }

    @Test fun partyPositionAdvancesOnlyWhilePlayingAndClampsToLength() {
        val access = HubAccess { time }
        val hub = BroadcastHub(access) { time }
        val file = File.createTempFile("party", ".mp4").apply { writeText("x"); deleteOnExit() }
        val item = BroadcastItem("film", "film.mp4", "video/mp4", 1, opener = { FileInputStream(file) }, durationMs = 60_000)
        val b = hub.start("Party", listOf(item), maxViewers = 4)
        val viewer = hub.viewer(b.id, hub.join(b.id, access.session(access.pair("V", access.issue("pair").code, "c")), "c")).second
        assertTrue(hub.state(b, viewer).isNull("party") || !hub.state(b, viewer).has("party"))
        hub.startParty("film")
        hub.controlParty(playing = true)
        time += 10_000
        assertEquals(10_000, hub.party!!.position(time))
        hub.controlParty(playing = false)
        time += 10_000
        assertEquals(10_000, hub.party!!.position(time))
        hub.controlParty(seekMs = 55_000); hub.controlParty(playing = true)
        time += 30_000
        assertEquals(60_000, hub.party!!.position(time))
        val json = hub.state(b, viewer).getJSONObject("party")
        assertEquals("film", json.getString("item")); assertTrue(json.getBoolean("playing"))
        assertEquals(404, status { hub.startParty("missing") })
        hub.stop()
        assertNull(hub.party)
    }
}
