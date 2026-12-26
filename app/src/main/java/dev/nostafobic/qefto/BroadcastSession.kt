package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.design.msg
import org.json.JSONObject
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** 2.1.1 (N-406): a video that isn't on this phone but in a browser's page ([PageCast]), read as someone watches it. */
internal interface FarFile {
    /** The file from byte [at] on. Nothing is fetched before the first read. */
    fun open(at: Long): InputStream
    /** The picture the page made of it; null until it has. */
    fun thumbnail(): ByteArray?
}

/**
 * One media file in a broadcast. Bytes are streamed straight from the source (a SAF Uri on the
 * phone, a File in tests); nothing is copied into the cache (audit F-11).
 */
internal class BroadcastItem(
    val id: String,
    val name: String,
    val mime: String,
    val size: Long,
    /** Folder path inside a picked folder, e.g. "Season 1/Extras"; empty for the top level. */
    val folder: String = "",
    val modified: Long = 0,
    private val opener: () -> FileInputStream = { throw java.io.FileNotFoundException() },
    private val subtitleOpener: (() -> InputStream)? = null,
    private val thumbnailer: (() -> ByteArray?)? = null,
    durationMs: Long = 0,
    /** beta53: a path FFmpeg can read the file at, when the phone gives QEFTO one (else it is fed through a pipe). */
    val path: String? = null,
    /** Set for a browser's video: its bytes and picture come from here, not from [opener]. */
    val far: FarFile? = null,
) {
    @Volatile var durationMs: Long = durationMs
    /** 2.1.1 (N-395): a wide video, once measured, so a viewer's player opens sideways at once. */
    @Volatile var wide: Boolean? = null
    @Volatile private var thumbnail: ByteArray? = null
    @Volatile private var thumbnailTried = false

    val audio get() = mime.startsWith("audio/")
    val hasSubtitles get() = subtitleOpener != null
    /** Strong validator for caching: changes whenever the source file changes. */
    val etag: String by lazy {
        val digest = MessageDigest.getInstance("SHA-256").digest("$id|$size|$modified|$name".toByteArray())
        "\"" + hex(digest).take(32) + "\""
    }

    /** The file from byte [at] on. */
    fun open(at: Long = 0): InputStream = far?.open(at) ?: try { opener().at(at) } catch (e: SecurityException) {
        throw HubError(410, msg("The host no longer has access to this file. Ask them to pick it again."))
    } catch (e: java.io.FileNotFoundException) {
        throw HubError(410, msg("This file was moved or deleted on the host phone."))
    }

    fun subtitlesVtt(): String? = subtitleOpener?.let { open ->
        Subtitles.toVtt(open().use { it.readUpTo(4 * 1024 * 1024) }.toString(Charsets.UTF_8))
    }

    @Synchronized fun thumbnail(): ByteArray? {
        far?.let { return it.thumbnail() }
        if (!thumbnailTried) {
            thumbnailTried = true
            thumbnail = runCatching { thumbnailer?.invoke() }.getOrNull()
        }
        return thumbnail
    }

    fun json() = obj(
        "id" to id, "name" to name, "mime" to mime, "size" to size, "folder" to folder, "modified" to modified,
        "durationMs" to durationMs, "audio" to audio, "subtitles" to hasSubtitles, "wide" to wide,
    )
}

/** This file read from byte [start] on; closed when it can't be. */
internal fun <T : FileInputStream> T.at(start: Long): T = also { if (start > 0) try { it.channel.position(start) } catch (e: Exception) { it.close(); throw e } }

/**
 * Watch party: the host drives one item and every viewer follows. Position is stored with the time it
 * was set, so anyone can compute where playback is now.
 */
internal data class Party(val itemId: String, val playing: Boolean, val positionMs: Long, val updatedAt: Long, val durationMs: Long = 0) {
    fun position(now: Long): Long {
        val raw = if (playing) positionMs + (now - updatedAt) else positionMs
        return if (durationMs > 0) raw.coerceIn(0, durationMs) else raw.coerceAtLeast(0)
    }
}

/** A device watching: always one paired with the hub ([peerId]), since beta69 (owner: connect first, then watch). */
internal class BroadcastViewer(val id: String, val name: String, val client: String, val joined: Long, val until: Long, val peerId: String = "") {
    @Volatile var lastSeen = joined
    @Volatile var watching = ""
    fun json(now: Long) = obj("id" to id, "name" to name, "joined" to joined, "watching" to watching,
        "active" to (now - lastSeen < BroadcastHub.PRESENCE_MS))
}

internal class Broadcast(
    val id: String,
    val title: String,
    items: List<BroadcastItem>,
    val maxViewers: Int,
    /** Set for a live screen cast (N-28): viewers watch [screen] instead of browsing files. */
    val screen: ScreenFeed? = null,
    password: String = "",
) {
    /** 2.1.1 (N-404): what a viewer has to know to join; empty lets every device on the hub in. 2.2.1: it can change while it's on ([BroadcastHub.lock]). */
    @Volatile var password: String = password
        internal set
    val locked get() = password.isNotEmpty()
    val live get() = screen != null
    /** beta53 (owner): files can be added while the broadcast is on; viewers see them at their next refresh. */
    @Volatile var items: List<BroadcastItem> = items
        private set
    @Volatile private var byId = items.associateBy { it.id }
    fun has(itemId: String) = itemId in byId
    fun item(itemId: String) = byId[itemId] ?: throw HubError(404, msg("This file is not in the broadcast."))

    /** Adds the files not already in it; returns how many were new. */
    @Synchronized fun add(more: List<BroadcastItem>): Int {
        val fresh = more.distinctBy { it.id }.filter { it.id !in byId }
        insist(items.size + fresh.size <= BroadcastHub.MAX_ITEMS, 400, msg("A broadcast can hold up to {} files.", BroadcastHub.MAX_ITEMS))
        if (fresh.isEmpty()) return 0
        items = items + fresh
        byId = items.associateBy { it.id }
        return fresh.size
    }

    /** 2.1.1 (N-400): takes one file out; false when it isn't there any more. */
    @Synchronized fun remove(itemId: String): Boolean {
        if (itemId !in byId) return false
        items = items.filter { it.id != itemId }
        byId = items.associateBy { it.id }
        return true
    }
}

/**
 * Broadcast sessions with their own viewer role (audit F-11): a viewer cookie only works on
 * `/api/b/<id>/...`; it can never analyze, download, convert or transfer. beta69 (owner: "remove the broadcast link
 * sharing completely, users now need to connect first and then they can watch"): only devices paired with the hub can
 * join, with their paired name; no links to share, no viewer codes. A viewer the host removes can't come back into that
 * broadcast, and one whose device is disconnected from the hub stops watching at once.
 */
internal class BroadcastHub(private val access: HubAccess, private val clock: () -> Long = System::currentTimeMillis) {
    private val rng = SecureRandom()
    private val viewers = mutableMapOf<String, BroadcastViewer>()
    private val wires = mutableMapOf<String, MutableSet<java.io.Closeable>>()
    /** Devices the host removed from the current broadcast. */
    private val blocked = mutableSetOf<String>()
    @Volatile var current: Broadcast? = null
        private set
    @Volatile var party: Party? = null
        private set
    /** Called when the viewer count may have changed (wake/Wi-Fi locks, notification). */
    @Volatile var changed: () -> Unit = {}
    /** beta53: called with a broadcast's id when it ends, so work prepared for it (audio tracks, subtitles) goes too. */
    @Volatile var ended: (String) -> Unit = {}
    /** 2.1.1: called with a broadcast's id and a file's when that file is taken out of it. */
    @Volatile var taken: (String, String) -> Unit = { _, _ -> }

    fun scope(id: String) = "b:$id"

    @Synchronized fun start(title: String, items: List<BroadcastItem>, maxViewers: Int, password: String = ""): Broadcast {
        insist(items.isNotEmpty(), 400, msg("Choose at least one video."))
        insist(items.size <= MAX_ITEMS, 400, msg("A broadcast can hold up to {} files.", MAX_ITEMS))
        stopLocked()
        val label = title.filter { !it.isISOControl() }.trim().take(80).ifBlank { tr("Qefto broadcast") }
        return on(Broadcast(token(12), label, items, maxViewers.coerceIn(1, MAX_VIEWERS), password = CastPassword.clean(password)))
    }

    /** Starts a live screen cast (N-28) for the devices connected to the hub. */
    @Synchronized fun startScreen(title: String, feed: ScreenFeed, maxViewers: Int, password: String = ""): Broadcast {
        stopLocked()
        val label = title.filter { !it.isISOControl() }.trim().take(80).ifBlank { tr("Live screen") }
        return on(Broadcast(token(12), label, emptyList(), maxViewers.coerceIn(1, MAX_VIEWERS), feed, CastPassword.clean(password)))
    }

    private fun on(b: Broadcast): Broadcast {
        current = b
        door = if (b.locked) CastDoor(b.password, clock) else null
        return b
    }

    /** The current broadcast's door, when it has a password (N-404). */
    private var door: CastDoor? = null

    /**
     * 2.2.1: gives the broadcast that's on the password [word], another one than it had, or with an empty one none. Who's
     * watching stays; whoever comes from now on needs the new one, also a device that proved the old one and left.
     */
    @Synchronized fun lock(word: String) {
        val b = current ?: return
        val clean = CastPassword.clean(word)
        if (clean == b.password) return
        b.password = clean
        door = if (b.locked) CastDoor(clean, clock) else null
        changed()
    }

    /** The door of broadcast [id] for [peer]; none where there's no password. A device the host removed doesn't get to try. */
    @Synchronized fun door(id: String, peer: HubPeer): CastDoor {
        val b = current?.takeIf { it.id == id } ?: throw HubError(404, msg("This broadcast has ended."))
        insist(peer.id !in blocked, 403, msg("The host removed you from this broadcast."))
        return door ?: throw HubError(409, "Broadcast ${b.id} has no password.")
    }

    @Synchronized fun stop() { stopLocked() }

    /** beta53 (owner): adds files to the running file broadcast. Returns how many were new. */
    @Synchronized fun add(items: List<BroadcastItem>): Int {
        val b = current ?: throw HubError(409, msg("Start a broadcast first."))
        insist(!b.live, 409, msg("A live screen can't take files."))
        return b.add(items).also { if (it > 0) changed() }
    }

    /**
     * 2.1.1 (owner: "there's no option to stop broadcasting selected video files", N-400): takes [itemId] out of the
     * running broadcast. Who's playing it gets no more of it and is told so, a watch party on it ends, and the rest goes on.
     * Returns whether the broadcast is still on: with its last file gone there's nothing left to watch, so it stops.
     */
    @Synchronized fun take(itemId: String): Boolean {
        val b = current ?: return false
        if (!b.remove(itemId)) return true
        if (b.items.isEmpty()) { stopLocked(); return false }
        if (party?.itemId == itemId) party = null
        viewers.values.forEach { if (it.watching == itemId) it.watching = "" }
        runCatching { taken(b.id, itemId) }
        changed()
        return true
    }

    private fun stopLocked() {
        val live = current?.screen != null
        current?.let { access.cancel(scope(it.id)); it.screen?.close(); runCatching { ended(it.id) } }
        current = null
        door = null
        party = null
        viewers.clear()
        blocked.clear()
        val left = wires.keys.toList()
        // A screen's viewers are told that it's over (ScreenFeed.close), and nothing else comes after that: time to read it
        // before they're cut off, or they'd take it for a lost connection. Someone who joins again is another viewer.
        if (live && left.isNotEmpty()) kotlin.concurrent.thread(isDaemon = true, name = "qefto-live-end") { Thread.sleep(END_MS); synchronized(this) { closeWires(left) } }
        else closeWires(left)
        changed()
    }

    /** Remembers an open connection of [viewerId] so removing the viewer cuts its stream at once. */
    @Synchronized fun tie(viewerId: String, connection: java.io.Closeable) { wires.getOrPut(viewerId) { mutableSetOf() }.add(connection) }
    @Synchronized fun untie(viewerId: String, connection: java.io.Closeable) { wires[viewerId]?.remove(connection) }
    /** [but]: the connection that asked for it. 376: it was cut as well, before its answer, so the browser asked again or gave up. */
    private fun closeWires(ids: List<String>, but: java.io.Closeable? = null) {
        ids.flatMap { wires.remove(it)?.toList().orEmpty() }.forEach { if (it !== but) runCatching { it.close() } }
    }

    /**
     * The paired device [peer] joins broadcast [id] under its paired name; returns the viewer's cookie token. The same
     * device joining again (a reload, the app reopening) takes its old place instead of a second one; what the old one had
     * open is cut, but not [over], the connection this came on. With a password, [pass] is what the door gave this device.
     */
    @Synchronized fun join(id: String, peer: HubPeer, client: String, over: java.io.Closeable? = null, pass: String = ""): String {
        val b = current?.takeIf { it.id == id } ?: throw HubError(404, msg("This broadcast has ended."))
        insist(peer.id !in blocked, 403, msg("The host removed you from this broadcast."))
        insist(door?.opens(pass, peer.id) != false, CastDoor.LOCKED, msg("This broadcast asks for a password."))
        val time = clock()
        expire(time)
        viewers.entries.filter { it.value.peerId == peer.id }.forEach { (key, old) -> viewers.remove(key); closeWires(listOf(old.id), over) }
        insist(viewers.size < b.maxViewers, 409, msg("This broadcast is full. Try again later."))
        val label = peer.name.filter { !it.isISOControl() }.trim().take(40).ifBlank { tr("Viewer") }
        val key = token(32)
        viewers[key] = BroadcastViewer(token(8), label, client, time, time + SESSION_MS, peer.id)
        changed()
        return key
    }

    /** Resolves a viewer cookie for broadcast [id]; marks the viewer as present. */
    @Synchronized fun viewer(id: String, key: String, hidden: Boolean = false): Pair<Broadcast, BroadcastViewer> {
        val b = current?.takeIf { it.id == id } ?: throw HubError(410, msg("This broadcast has ended."))
        val time = clock()
        val v = viewers[key]?.takeIf { it.until > time } ?: throw HubError(401, msg("Open the broadcast again from the hub."))
        if (v.peerId.isNotEmpty() && !access.live(v.peerId)) {
            // The host disconnected this device from the hub: it stops watching too.
            viewers.remove(key); closeWires(listOf(v.id)); changed()
            throw HubError(401, msg("This device isn't connected to the hub any more. Connect again to watch."))
        }
        v.lastSeen = time
        // Watching is being here, also when the hub's own page is closed.
        if (v.peerId.isNotEmpty()) access.saw(v.peerId, hidden)
        return b to v
    }

    /** [over]: the connection the goodbye came on, kept for its answer. */
    @Synchronized fun leave(key: String, over: java.io.Closeable? = null) { viewers.remove(key)?.let { closeWires(listOf(it.id), over); changed() } }

    /** 2.1.1 (N-410): the hub let device [peerId] go, so what it's watching stops now, not at its next question. */
    @Synchronized fun gone(peerId: String, over: java.io.Closeable? = null) {
        val left = viewers.filterValues { it.peerId == peerId }
        if (left.isEmpty()) return
        left.keys.forEach(viewers::remove); closeWires(left.values.map { it.id }, over); changed()
    }

    /** Host removes a viewer: its cookie stops working and its open streams are closed. */
    @Synchronized fun remove(viewerId: String) {
        viewers.values.filter { it.id == viewerId }.forEach { if (it.peerId.isNotEmpty()) blocked += it.peerId }
        if (viewers.entries.removeAll { it.value.id == viewerId }) { closeWires(listOf(viewerId)); changed() }
    }

    /** Public facts shown before joining: no file list. */
    @Synchronized fun info(id: String): JSONObject {
        val b = current?.takeIf { it.id == id } ?: throw HubError(404, msg("This broadcast has ended."))
        return obj("id" to b.id, "title" to b.title, "files" to b.items.size, "screen" to b.live, "locked" to b.locked)
    }

    @Synchronized fun viewers(): List<BroadcastViewer> = viewers.values.sortedBy { it.joined }

    /** Viewers seen in the last [PRESENCE_MS]. */
    @Synchronized fun activeViewers(): Int { val t = clock(); return viewers.values.count { t - it.lastSeen < PRESENCE_MS } }

    /** How many of them have each file open, by its id. */
    @Synchronized fun watched(): Map<String, Int> { val t = clock(); return viewers.values.filter { t - it.lastSeen < PRESENCE_MS && it.watching.isNotEmpty() }.groupingBy { it.watching }.eachCount() }

    private fun expire(time: Long) { viewers.entries.removeAll { it.value.until <= time } }

    /** Starts a watch party on [itemId], paused at the start. */
    @Synchronized fun startParty(itemId: String) {
        val b = current ?: throw HubError(409, msg("Start a broadcast first."))
        insist(!b.live, 409, msg("A live screen is already in sync for everyone."))
        val item = b.item(itemId)
        party = Party(item.id, false, 0, clock(), item.durationMs)
    }

    /** Host controls: play/pause and/or jump to [seekMs]. */
    @Synchronized fun controlParty(playing: Boolean? = null, seekMs: Long? = null) {
        val p = party ?: return
        val now = clock()
        val duration = current?.let { b -> runCatching { b.item(p.itemId).durationMs }.getOrNull() } ?: p.durationMs
        party = p.copy(playing = playing ?: p.playing, positionMs = (seekMs ?: p.position(now)).coerceAtLeast(0), updatedAt = now,
            durationMs = duration)
    }

    @Synchronized fun stopParty() { party = null }

    fun state(b: Broadcast, v: BroadcastViewer): JSONObject {
        val now = clock()
        return obj(
            "id" to b.id, "title" to b.title, "viewer" to v.name,
            "items" to array(b.items.map { it.json() }),
            "screen" to b.screen?.json(),
            "party" to party?.let { obj("item" to it.itemId, "playing" to it.playing, "positionMs" to it.position(now)) },
        )
    }

    private fun token(bytes: Int) = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(bytes).also(rng::nextBytes))

    companion object {
        const val MAX_ITEMS = 2000
        const val MAX_VIEWERS = 32
        const val SESSION_MS = 4 * 3_600_000L
        const val PRESENCE_MS = 30_000L
        /** How long a screen's viewers have to read that it's over. */
        const val END_MS = 1_500L
        const val COOKIE = "__Host-qefto-b"
    }
}

/** Subtitle helpers for the web player. */
internal object Subtitles {
    /** Converts SRT to WebVTT; VTT passes through. Handles BOMs and CRLF. */
    fun toVtt(text: String): String {
        val clean = text.removePrefix("﻿").replace("\r\n", "\n").replace('\r', '\n')
        if (clean.trimStart().startsWith("WEBVTT")) return clean
        val body = clean.lines().joinToString("\n") { line ->
            if ("-->" in line) line.replace(Regex("""(\d{1,2}:\d{2}:\d{2}),(\d{3})"""), "$1.$2") else line
        }
        return "WEBVTT\n\n" + body.trim() + "\n"
    }
}
