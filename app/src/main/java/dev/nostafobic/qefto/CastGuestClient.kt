package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.watch.WatchClient
import dev.nostafobic.qefto.watch.WatchException
import dev.nostafobic.qefto.watch.WatchLink
import dev.nostafobic.qefto.watch.WatchTrust
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/** One broadcast on the hub, as it tells every device (2.1.1, N-404). [address] is empty for the hub's own phone. */
internal data class RoomCast(val id: String, val by: String, val byName: String, val title: String, val files: Int, val screen: Boolean, val party: Boolean,
    val locked: Boolean, val watching: Int, val address: String, val leaf: String, val picture: Boolean) {
    companion object {
        fun of(j: JSONObject) = RoomCast(j.optString("id"), j.optString("by"), j.optString("byName"), j.optString("title"), j.optInt("files"), j.optBoolean("screen"),
            j.optBoolean("party"), j.optBoolean("locked"), j.optInt("watching"), j.optString("address"), j.optString("leaf"), j.optBoolean("picture"))
    }
}

/**
 * This phone on its way into another device's broadcast (N-404): the ticket from the hub, the certificate that one phone
 * has and no other, and the password. The passes it got stay until the app is closed, so a right password isn't asked for
 * again while that broadcast runs; each belongs to the certificate it was proved on and is never sent to another.
 */
internal object CastGuestClient {
    private class Pass(val leaf: String, val pass: String)
    private val passes = ConcurrentHashMap<String, Pass>()

    /** Where to watch [cast]: at the hub ([hub]: its address and authority) or at the phone that broadcasts, let in with [ticket]. */
    suspend fun way(cast: RoomCast, hub: WatchLink, ticket: suspend (String) -> JSONObject): WatchLink {
        WatchTrust.install()
        if (cast.address.isEmpty()) return hub.copy(id = cast.id)
        val given = ticket(cast.id)
        val link = WatchLink("https://" + given.getString("address"), cast.id, hub.ca)
        val leaf = given.getString("leaf")
        WatchTrust.trust(link, hub.ca ?: throw WatchException(401, msg("Connect to the hub again.")))
        WatchTrust.only(link.hostPort, leaf)
        if (passes[cast.id]?.leaf != leaf) passes.remove(cast.id)
        WatchClient(link).ticket(given.getString("ticket"))
        return link
    }

    /** Joins at [link], with the pass from before when there is one. 412 ([CastDoor.LOCKED]) asks for the password. */
    suspend fun join(client: WatchClient): JSONObject = try { client.join(passes[client.link.id]?.pass.orEmpty()) } catch (e: WatchException) {
        // 2.2.1: the password is another one now, so the pass from before is no use.
        if (e.status == CastDoor.LOCKED) passes.remove(client.link.id)
        throw e
    }

    /**
     * Proves [password] to the phone behind [client] without sending it: pairing's three steps ([HubPake]), which also show
     * that this very certificate is that phone's own and nobody, the hub included, is in between.
     */
    suspend fun prove(client: WatchClient, name: String, password: String): Unit = withContext(Dispatchers.IO) {
        val me = HubPake.exactly(HubPake.PHONE, CastPassword.clean(password))
        val first = client.step(JSONObject().put("step", 1).put("name", name.ifBlank { "Phone" }).put("round1", HubPake.round1(me.createRound1PayloadToSend())))
        val run = first.json.getString("id")
        val second = try {
            me.validateRound1PayloadReceived(HubPake.round1(first.json.getJSONObject("round1")))
            client.step(JSONObject().put("step", 2).put("id", run).put("round2", HubPake.round2(me.createRound2PayloadToSend())))
                .also { me.validateRound2PayloadReceived(HubPake.round2(it.json.getJSONObject("round2"))) }
        } catch (e: java.io.IOException) { throw e } catch (e: Exception) { throw WatchException(403, NOT_THEM) }
        val keying = me.calculateKeyingMaterial()
        val binding = HubPake.binding(second.chain)
        if (!HubPake.binding(first.chain).contentEquals(binding)) throw WatchException(403, NOT_THEM)
        val third = client.step(JSONObject().put("step", 3).put("id", run).put("confirm", HubPake.confirmation(keying, HubPake.PHONE, binding)))
        if (!HubPake.binding(third.chain).contentEquals(binding) || !HubPake.confirms(keying, HubPake.HUB, binding, third.json.optString("confirm")))
            throw WatchException(403, NOT_THEM)
        passes[client.link.id] = Pass(HubPake.sha256(third.chain.first()), HubPake.open(keying, binding, third.json.getJSONObject("session")))
    }

    /** Whether this phone already proved the password of broadcast [id]. */
    fun open(id: String) = passes.containsKey(id)

    val NOT_THEM = msg("That phone couldn't prove it's the one that broadcasts. Check that you're on your own network and try again.")
}
