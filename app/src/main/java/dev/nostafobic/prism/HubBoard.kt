package dev.nostafobic.prism

/**
 * The hub's shared clipboard: short texts and links any paired device (or the phone) can post and
 * every paired device can copy. Kept in memory only and cleared when the hub stops.
 */
internal class HubBoard(private val clock: () -> Long = System::currentTimeMillis) {
    data class Clip(val id: String, val fromId: String, val fromName: String, val text: String, val time: Long)

    private val clips = ArrayDeque<Clip>()
    private val posts = mutableMapOf<String, ArrayDeque<Long>>()

    @Synchronized fun post(from: HubPeer, text: String): Clip {
        val clean = text.replace("\r\n", "\n").filter { it == '\n' || it == '\t' || !it.isISOControl() }.trim()
        insist(clean.isNotEmpty(), 400, "Type something to share.")
        insist(clean.length <= MAX_CHARS, 413, "Shared text can be up to ${MAX_CHARS / 1000} thousand characters.")
        val now = clock()
        val recent = posts.getOrPut(from.id) { ArrayDeque() }
        while (recent.firstOrNull()?.let { it <= now - 60_000 } == true) recent.removeFirst()
        insist(recent.size < MAX_PER_MINUTE, 429, "Too many posts. Wait a minute.")
        recent.addLast(now)
        val clip = Clip(id(), from.id, from.name, clean, now)
        clips.addFirst(clip)
        while (clips.size > MAX_CLIPS) clips.removeLast()
        return clip
    }

    @Synchronized fun list(): List<Clip> = clips.toList()

    /** The author or the phone can remove a clip. */
    @Synchronized fun remove(clipId: String, who: String) {
        val clip = clips.firstOrNull { it.id == clipId } ?: throw HubError(404, "That item is gone.")
        insist(who == "host" || who == clip.fromId, 403, "Only the sender or the host phone can remove this.")
        clips.remove(clip)
    }

    /** A device that disconnects keeps its posts; they just show who sent them. */
    @Synchronized fun clear() { clips.clear(); posts.clear() }

    fun json(now: Long = clock()) = array(list().map {
        obj("id" to it.id, "from" to it.fromId, "fromName" to it.fromName, "text" to it.text, "ageMs" to (now - it.time).coerceAtLeast(0))
    })

    companion object {
        const val MAX_CHARS = 10_000
        const val MAX_CLIPS = 30
        const val MAX_PER_MINUTE = 20
    }
}
