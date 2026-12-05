package dev.nostafobic.prism

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream

/** Audit F-02: private file codes. */
class PrivateCodeTest {
    @get:Rule val temp = TemporaryFolder()
    private var time = 1_000_000L
    private val access = HubAccess { time }

    private fun rejected(run: () -> Unit) = assertEquals(403, assertThrows(HubError::class.java, run).status)
    private fun privateItem(library: HubLibrary) =
        library.import("clip.mp4", "video/mp4", ByteArrayInputStream("0123456789".toByteArray()), 10, true)

    @Test fun lifetimesArePerScope() {
        assertEquals(30_000L, access.issue("file:x", CodeLifetime.VIEWER).ttlMs)
        assertEquals(120_000L, access.issue("pair").ttlMs)
    }

    @Test fun offerLifetimeIsFixed() {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val sender = access.session(access.pair("A", access.issue("pair").code, "a"))
        val receiver = access.session(access.pair("B", access.issue("pair").code, "b"))
        val offer = library.offer(sender, receiver.id, "f.txt", "text/plain", 1, "", null)
        // beta55: five minutes for a person to answer the pop-up; no transfer code.
        assertEquals(time + HubLibrary.OFFER_LIFETIME, offer.expires)
        assertEquals(300_000L, offer.json(time).getLong("ttlMs"))
    }

    @Test fun reopeningShowsTheSameCodeAndNewCodeReplacesIt() {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val item = privateItem(library)
        val first = library.fileCode(item.id)
        assertEquals(first, library.fileCode(item.id))
        val second = library.fileCode(item.id, replace = true)
        assertNotEquals(first.code, second.code)
        assertEquals(CodeStatus.Replaced, access.status(fileScope(item.id), first.code))
        assertEquals(CodeStatus.Active, access.status(fileScope(item.id), second.code))
    }

    @Test fun rotationKeepsThePreviousCodeBrieflyButExplicitReplaceDoesNot() {
        val scope = "b:room"
        val old = access.issue(scope, CodeLifetime.VIEWER)
        access.issue(scope, CodeLifetime.VIEWER, CodeLifetime.ROTATION_GRACE)
        time += 2_000
        access.consume(scope, old.code, "viewer")
        val older = access.issue(scope, CodeLifetime.VIEWER)
        access.issue(scope, CodeLifetime.VIEWER)
        rejected { access.consume(scope, older.code, "viewer") }
    }

    @Test fun statusAndDiagnosticsComeFromTheServer() {
        val scope = "file:a"
        val code = access.issue(scope, CodeLifetime.VIEWER)
        rejected { access.consume(scope, "AAAA2222", "x") }
        assertEquals(CodeFailure.Wrong, access.lastFailure(scope))
        access.consume(scope, code.code, "x")
        assertEquals(CodeStatus.Used, access.status(scope, code.code))
        assertNull(access.lastFailure(scope))
        rejected { access.consume(scope, code.code, "y") }
        assertEquals(CodeFailure.Used, access.lastFailure(scope))
        val late = access.issue(scope, CodeLifetime.VIEWER)
        time += 30_001
        assertEquals(CodeStatus.Expired, access.status(scope, late.code))
        rejected { access.consume(scope, late.code, "z") }
        assertEquals(CodeFailure.Expired, access.lastFailure(scope))
        val cancelled = access.issue(scope, CodeLifetime.VIEWER)
        access.cancel(scope)
        assertEquals(CodeStatus.Cancelled, access.status(scope, cancelled.code))
    }

    /** Real HTTPS: pair a browser, unlock a private item with its code, then stream it. */
    @Test fun browserUnlocksPrivateFileOverHttps() {
        val library = HubLibrary(temp.newFolder(), access) { time }
        val item = privateItem(library)
        val other = privateItem(library)
        val routes = object : HubRoutes {
            override val access = this@PrivateCodeTest.access
            override val library = library
            override val broadcast = BroadcastHub(access)
            override fun state(peer: HubPeer) = peer.json()
            override fun action(peer: HubPeer, data: JSONObject): JSONObject {
                check(data.getString("op") == "unlockFile")
                library.unlock(data.getString("id"), peer.id, data.getString("code"))
                return obj("ok" to true)
            }
            override fun asset(name: String) = null
        }
        TestHub(routes).use { hub ->
            val viewer = hub.pair(access, "Viewer")
            val second = hub.pair(access, "Second")
            fun unlock(cookie: String, id: String, code: String) =
                hub.post("/api/action", obj("op" to "unlockFile", "id" to id, "code" to code), cookie).run { responseCode.also { disconnect() } }

            assertEquals(403, hub.status("/api/file/${item.id}", viewer))
            val code = library.fileCode(item.id)
            // The host closing its code sheet is UI only: nothing server-side happens, so the code stays valid.
            assertEquals(403, unlock(viewer, item.id, "ZZZZ9999"))
            assertEquals(403, unlock(viewer, other.id, code.code))
            assertEquals(200, unlock(viewer, item.id, code.code))
            assertEquals(200, hub.status("/api/file/${item.id}", viewer))
            assertEquals(403, unlock(second, item.id, code.code))
            assertEquals(403, hub.status("/api/file/${item.id}", second))

            val expiring = library.fileCode(item.id, replace = true)
            time += 30_001
            assertEquals(403, unlock(second, item.id, expiring.code))
        }
        access.close()
    }
}
