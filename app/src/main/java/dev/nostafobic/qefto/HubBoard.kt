package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.msg

/**
 * The hub's shared clipboard: short texts and links any paired device (or the phone) can post, for every paired device
 * or only the chosen ones (2.1.0, 373). A text for some is only ever told to them and its sender: [list] and [json]
 * leave it out for the rest, the hub's own phone too. Kept in memory only and cleared when the hub stops.
 */
internal class HubBoard(private val clock: () -> Long = System::currentTimeMillis) {
    /** [to]: who it's for, their names by id; null is everyone, devices that join later too. */
    data class Clip(val id: String, val fromId: String, val fromName: String, val text: String, val time: Long, val to: Map<String, String>? = null) {
        fun seenBy(who: String) = to == null || who == fromId || who in to

        /** Who got it, as [who] is told it: its sender the name or how many, someone it's for only that. Empty for everyone. */
        fun audience(who: String) = when {
            to == null -> ""
            who != fromId -> if (to.size == 1) msg("only to you") else msg("to you and {} more", to.size - 1)
            to.size == 1 -> to.entries.single().let { (id, name) ->
                if (id == "host") msg("to the hub phone") else if (name.isBlank()) msg("to a connected device") else msg("to {}", name)
            }
            else -> msg("to {} devices", to.size)
        }
    }

    private val clips = ArrayDeque<Clip>()
    private val posts = mutableMapOf<String, ArrayDeque<Long>>()

    /** [to]: only these devices (see [targets]); null is everyone. */
    @Synchronized fun post(from: HubPeer, text: String, to: Collection<HubPeer>? = null): Clip {
        val clean = text.replace("\r\n", "\n").filter { it == '\n' || it == '\t' || !it.isISOControl() }.trim()
        insist(clean.isNotEmpty(), 400, msg("Type something to share."))
        insist(clean.length <= MAX_CHARS, 413, msg("Shared text can be up to {} thousand characters.", MAX_CHARS / 1000))
        insist(to == null || to.isNotEmpty(), 400, msg("Choose who to send to."))
        val now = clock()
        val recent = posts.getOrPut(from.id) { ArrayDeque() }
        while (recent.firstOrNull()?.let { it <= now - 60_000 } == true) recent.removeFirst()
        insist(recent.size < MAX_PER_MINUTE, 429, msg("Too many posts. Wait a minute."))
        recent.addLast(now)
        val clip = Clip(id(), from.id, from.name, clean, now, to?.associate { it.id to it.name })
        clips.addFirst(clip)
        while (clips.size > MAX_CLIPS) clips.removeLast()
        return clip
    }

    /** Every clip; what a device may see is [list] for it. */
    @Synchronized fun list(): List<Clip> = clips.toList()
    fun list(who: String) = list().filter { it.seenBy(who) }

    /** The author or the phone can remove a clip (one it can see). */
    @Synchronized fun remove(clipId: String, who: String) {
        val clip = clips.firstOrNull { it.id == clipId && it.seenBy(who) } ?: throw HubError(404, msg("That item is gone."))
        insist(who == "host" || who == clip.fromId, 403, msg("Only the sender or the host phone can remove this."))
        clips.remove(clip)
    }

    /** A device that disconnects keeps its posts; they just show who sent them. */
    @Synchronized fun clear() { clips.clear(); posts.clear() }

    /** What [who] is told. */
    fun json(who: String, now: Long = clock()) = array(list(who).map {
        obj("id" to it.id, "from" to it.fromId, "fromName" to it.fromName, "text" to it.text, "ageMs" to (now - it.time).coerceAtLeast(0), "audience" to it.audience(who))
    })

    companion object {
        const val MAX_CHARS = 10_000
        const val MAX_CLIPS = 30
        const val MAX_PER_MINUTE = 20

        /** The devices in the hub ([peers]) that [ids] name, for a text from [who]; those that have left are passed over. */
        fun targets(who: String, ids: Collection<String>, peers: List<HubPeer>): List<HubPeer> {
            insist(ids.isNotEmpty(), 400, msg("Choose who to send to."))
            return peers.filter { it.id != who && it.id in ids }.also { insist(it.isNotEmpty(), 409, msg("That device left the hub. Choose who to send to.")) }
        }
    }
}
