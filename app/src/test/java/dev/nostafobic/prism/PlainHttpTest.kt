package dev.nostafobic.prism

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.HttpURLConnection
import java.net.URL

/**
 * Plain HTTP on a listener that doesn't serve it (loopback, where tunnels arrive) is sent to HTTPS, not dropped. beta71:
 * a temporary 307, so browsers don't remember it; Wi-Fi and VPN listeners serve plain HTTP itself (Beta71Test).
 */
class PlainHttpTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun plainHttpOnLoopbackIsRedirectedToHttpsAndTlsStillWorks() {
        val access = HubAccess()
        val routes = object : HubRoutes {
            override val access = access
            override val library = HubLibrary(temp.newFolder(), access)
            override val broadcast = BroadcastHub(access)
            override fun state(peer: HubPeer) = peer.json()
            override fun action(peer: HubPeer, data: JSONObject) = obj("ok" to true)
            override fun asset(name: String) = "<!doctype html>$name".byteInputStream()
        }
        TestHub(routes).use { hub ->
            val port = hub.http.listeningPort
            fun plain(path: String) = (URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false; connectTimeout = 4000; readTimeout = 4000
            }
            val root = plain("/")
            assertEquals(307, root.responseCode)
            assertEquals("https://127.0.0.1:$port/", root.getHeaderField("Location"))
            root.disconnect()
            val deep = plain("/b/abcdefgh1234")
            assertEquals("https://127.0.0.1:$port/b/abcdefgh1234", deep.getHeaderField("Location"))
            deep.disconnect()
            val odd = plain("/%3Cscript%3E%22x(1)")
            assertEquals("https://127.0.0.1:$port/", odd.getHeaderField("Location"))
            odd.disconnect()
            assertEquals(200, hub.status("/", null))
        }
        access.close()
    }
}
