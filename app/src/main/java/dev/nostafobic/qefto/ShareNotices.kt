package dev.nostafobic.qefto

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/*
 * beta91 (owner, from their last test): "While receiving a file, I can't track the progress if I'm in other tabs", and
 * "a notification arrives for a file, but none of these happens if a broadcast or clipboard text is sent".
 *  - A small ring in the top bar, next to the hub mark, fills as files go between devices (both ways); with several at
 *    once it shows the total and how many. A tap opens Share on Receive or Send.
 *  - A text or link put on the hub's clipboard by another device, and a broadcast starting on the hub this phone joined,
 *    are announced like files, with nothing to accept: in QEFTO a notice slides down from the top (Copy, or Watch);
 *    elsewhere a notification says it ("Text from …" with Copy; "… is live" with Watch).
 *  - 2.1.1 (N-411): a device that joins this phone's hub is announced the same way, with Remove.
 *  - A received file, once saved: "Saved to Received" with Open.
 */

/** Which view Share should open on when something outside it (the top ring) asks: true for Receive. */
internal object ShareNav {
    val receive = MutableStateFlow<Boolean?>(null)
    /** 2.0.1 part 5: a tip's Guide asks for the Clipboard view. */
    val clipboard = MutableStateFlow(false)
}

/** The sends between devices that are moving, each as a whole ([sending], [receiving]), as one total. */
internal data class TransferTotals(val count: Int, val done: Long, val size: Long, val receiving: Boolean) {
    val progress get() = if (size > 0) (done.toFloat() / size).coerceIn(0f, 1f) else 0f
}

/**
 * The files of the sends that are on their way to a device: the ones moving, the ones through and the ones still to come,
 * as their card counts them ([CardLeg]). A send whose next file is just being asked for or opened is still on its way; one
 * that waits for a yes, or for a browser to save it, isn't. 2.2.1: it was the file moving right now alone, so the marks
 * and the notification began again with every file of a send.
 */
internal fun sending(rows: List<Sharing.Outgoing>): List<Sharing.Outgoing> = rows.groupBy { it.send to it.to.id }.values.filter { way ->
    way.any { it.phase == Sharing.Phase.Sending || it.phase == Sharing.Phase.Delivering } ||
        way.any { it.phase == Sharing.Phase.Done } && way.any { it.phase == Sharing.Phase.Waiting || it.phase == Sharing.Phase.Asking && !it.asking }
}.flatten().filter { it.phase != Sharing.Phase.Declined && it.phase != Sharing.Phase.Stopped }

/** The same of the sends coming to this phone, once it said yes. */
internal fun receiving(rows: List<Sharing.Incoming>): List<Sharing.Incoming> =
    rows.groupBy { it.card }.values.filter { way -> way.any { it.phase == Sharing.InPhase.Receiving || it.phase == Sharing.InPhase.Saving } }
        .flatten().filter { it.phase != Sharing.InPhase.Declined }

/**
 * The sends on their way: this phone's (a joined phone's upload is the first half, the other device taking it the
 * second; the hub phone's own files are already there) and what it's receiving. Null when nothing is moving.
 */
internal fun transferTotals(outgoing: List<Sharing.Outgoing>, incoming: List<Sharing.Incoming>): TransferTotals? {
    val sending = sending(outgoing)
    val receiving = receiving(incoming)
    if (sending.isEmpty() && receiving.isEmpty()) return null
    val size = sending.sumOf { it.size.coerceAtLeast(0) } + receiving.sumOf { it.size.coerceAtLeast(0) }
    val done = sending.sumOf { (it.share * it.size.coerceAtLeast(0)).toLong() } +
        receiving.sumOf { when (it.phase) {
            Sharing.InPhase.Saving, Sharing.InPhase.Saved -> it.size.coerceAtLeast(0)
            Sharing.InPhase.Receiving -> it.done.coerceIn(0, it.size.coerceAtLeast(0))
            else -> 0L
        } }
    return TransferTotals(sending.size + receiving.size, done, size, receiving.isNotEmpty())
}

/**
 * 2.0.1: how the top bar's optional marks (hub, transfers) come and go: their room opens and closes on a spring that
 * doesn't overshoot, so the marks beside them glide instead of jumping.
 */
internal val TopMarkEnter = androidx.compose.animation.expandHorizontally(
    spring(dampingRatio = 1f, stiffness = 380f, visibilityThreshold = androidx.compose.ui.unit.IntSize(1, 1)),
    expandFrom = Alignment.Start, clip = false) + androidx.compose.animation.fadeIn(tween(220, delayMillis = 60))
internal val TopMarkExit = androidx.compose.animation.shrinkHorizontally(
    spring(dampingRatio = 1f, stiffness = 380f, visibilityThreshold = androidx.compose.ui.unit.IntSize(1, 1)),
    shrinkTowards = Alignment.Start, clip = false) + androidx.compose.animation.fadeOut(tween(140))

/** What a device that joined is, and whether others on the network could read what goes between it and this phone (N-411). */
internal fun joinWords(peer: HubPeer) = when {
    peer.app -> tr("Qefto phone · encrypted")
    peer.exposed -> tr("Browser · not encrypted")
    else -> tr("Browser · encrypted")
}

/** What QEFTO announces from the hub besides files (beta91): a text or link, a broadcast that started, or a device that joined this phone's hub. */
internal object RoomNotices {
    sealed interface Notice { val key: String }
    data class Text(override val key: String, val fromName: String, val text: String) : Notice
    data class Live(override val key: String, val who: String, val title: String, val detail: String, val broadcast: String) : Notice

    data class Joined(override val key: String, val peer: HubPeer) : Notice
    fun joinKey(peerId: String) = "join:$peerId"

    private val shownFlow = MutableStateFlow<List<Notice>>(emptyList())
    /** The notices for QEFTO's top banner, oldest first (only while QEFTO is on screen; otherwise they're notifications). */
    val shown: StateFlow<List<Notice>> = shownFlow.asStateFlow()

    private var room: ShareRoom? = null
    private var seeded = false
    private val known = mutableSetOf<String>()
    private var live = emptySet<String>()

    /** Called with each look at the room: what's new since the last one is announced. */
    @Synchronized fun look(context: Context?, from: ShareRoom, state: RoomState) {
        if (from !== room) { room = from; seeded = false; known.clear(); live = emptySet() }
        val ids = state.clips.map { it.id }.toSet()
        val fresh = state.clips.filter { it.id !in known && it.from != state.me }.reversed()
        known.retainAll(ids); known += ids
        // What was already on the clipboard when this phone came in isn't news.
        val texts = if (seeded) fresh else emptyList()
        seeded = true
        val hub = state.devices.firstOrNull { it.host }?.name?.takeIf { it.isNotBlank() } ?: tr("The hub phone")
        // 2.1.1 (N-404): every device's, not only the hub's; this phone's own isn't news to it.
        val on = state.casts.filter { it.by != state.me }
        val started = on.filter { it.id !in live }
        live = on.map { it.id }.toSet()
        // A broadcast that ended takes its notice with it.
        shownFlow.update { all -> all.filterNot { it is Live && it.broadcast !in live } }
        val notices = texts.map { Text("clip:${it.id}", senderName(it.from, it.fromName), it.text) } +
            started.map { Live("live:${it.id}", if (it.by == "host") hub else senderName(it.by, it.byName), it.title.ifBlank { tr("Broadcast") }, liveDetail(it), it.id) }
        if (notices.isEmpty()) return
        announce(context, notices)
    }

    private fun announce(context: Context?, notices: List<Notice>) {
        if (IncomingAlert.visible || context == null) shownFlow.update { all -> kept(all + notices) }
        else notices.forEach { runCatching { notify(context, it) } }
    }

    /** The last few; never without one about a device that joined, however many texts it sent since. */
    private fun kept(all: List<Notice>): List<Notice> {
        var over = all.count { it !is Joined } - MAX_SHOWN
        return all.filter { it is Joined || over-- <= 0 }
    }

    /** The pairing window is open: it says itself who joined, so the notice waits ([dismiss]ed there once it's said). */
    val pairing = MutableStateFlow(false)

    /**
     * 2.1.1 (N-411, the owner: "yes to all four"): a device paired with this phone's hub. The code should only ever reach
     * someone who was meant to have it, so the owner sees at once who used it, and can end it there.
     */
    fun joined(context: Context, peer: HubPeer) = announce(context, listOf(Joined(joinKey(peer.id), peer)))

    /** This phone let [peerId] go: there's nothing to remove any more. One that left by itself keeps its notice, or it could hide that it was here. */
    fun removed(context: Context, peerId: String) {
        dismiss(joinKey(peerId))
        context.getSystemService(NotificationManager::class.java)?.cancel(joinKey(peerId), JOIN_ID)
    }

    /** The hub stopped (or an earlier one ended with Qefto): nobody is joined. */
    fun hubOver(context: Context) {
        shownFlow.update { all -> all.filterNot { it is Joined } }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.activeNotifications.filter { it.id == JOIN_ID }.forEach { manager.cancel(it.tag, it.id) }
    }

    fun dismiss(key: String) = shownFlow.update { all -> all.filterNot { it.key == key } }

    fun reset() = synchronized(this) { room = null; seeded = false; known.clear(); live = emptySet(); shownFlow.value = emptyList() }

    fun liveDetail(b: RoomCast) = when {
        b.locked -> tr("Asks for a password")
        b.screen -> tr("Live screen")
        b.party -> tr("Watch party · everyone watches together")
        else -> if (b.files == 1) tr("1 video to watch") else tr("{} videos to watch", b.files)
    }

    private const val MAX_SHOWN = 6
    private const val CHANNEL = "qefto_shared"
    private const val JOIN_CHANNEL = "qefto_joined"
    const val TEXT_ID = 775
    const val LIVE_ID = 776
    const val JOIN_ID = 782

    /**
     * The notification. On the lock screen only who sent a text shows, never the text (a public version without it).
     */
    private fun notify(context: Context, notice: Notice) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, tr("Texts and broadcasts from the hub"), NotificationManager.IMPORTANCE_HIGH))
        val app = PendingIntent.getActivity(context, LIVE_ID, Intent(context, QeftoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        when (notice) {
            is Text -> {
                val title = tr("Text from {}", notice.fromName)
                val copy = PendingIntent.getBroadcast(context, notice.key.hashCode(), ShareActionReceiver.copy(context, notice.text, notice.key),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val builder = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_clipboard)
                    .setContentTitle(title).setContentText(notice.text.take(200)).setStyle(Notification.BigTextStyle().bigText(notice.text.take(1_000)))
                    .setContentIntent(app).setAutoCancel(true).setCategory(Notification.CATEGORY_MESSAGE)
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setPublicVersion(Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_clipboard).setContentTitle(title).build())
                    .addAction(Notification.Action.Builder(null, tr("Copy"), copy).build())
                link(notice.text)?.let { url ->
                    val open = PendingIntent.getActivity(context, notice.key.hashCode() + 1, OpenActivity.intent(context, url, null, url.toString()),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    builder.addAction(Notification.Action.Builder(null, tr("Open"), open).build())
                }
                manager.notify(notice.key, TEXT_ID, builder.build())
            }
            is Live -> {
                val watch = PendingIntent.getActivity(context, notice.key.hashCode(), dev.nostafobic.qefto.watch.WatchActivity.intent(context, notice.broadcast),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                manager.notify(notice.key, LIVE_ID, Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_cast)
                    .setContentTitle(tr("{} is live", notice.who)).setContentText("${notice.title} · ${notice.detail}")
                    .setContentIntent(watch).setAutoCancel(true).setCategory(Notification.CATEGORY_EVENT)
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setPublicVersion(Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_cast).setContentTitle(tr("{} is live", notice.who)).build())
                    .addAction(Notification.Action.Builder(null, tr("Watch"), watch).build()).build())
            }
            is Joined -> {
                // Its own channel, so it can stay on with the texts turned off.
                manager.createNotificationChannel(NotificationChannel(JOIN_CHANNEL, tr("Devices joining your hub"), NotificationManager.IMPORTANCE_HIGH))
                val title = tr("{} joined your hub", notice.peer.name)
                val hub = PendingIntent.getActivity(context, JOIN_ID, Intent(context, QeftoActivity::class.java).putExtra("hub", true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val remove = PendingIntent.getBroadcast(context, notice.key.hashCode(), ShareActionReceiver.remove(context, notice.peer.id),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val text = tr("{}. Remove it if you don't know it.", joinWords(notice.peer))
                fun builder() = Notification.Builder(context, JOIN_CHANNEL).setSmallIcon(if (notice.peer.app) R.drawable.ic_phone else R.drawable.ic_devices).setContentTitle(title)
                manager.notify(notice.key, JOIN_ID, builder().setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
                    .setContentIntent(hub).setAutoCancel(true).setCategory(Notification.CATEGORY_STATUS)
                    .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(builder().build())
                    .addAction(Notification.Action.Builder(null, tr("Remove"), remove).build()).build())
            }
        }
    }

    /** The text as a web link to open, if that's all it is. */
    fun link(text: String): Uri? = text.trim().takeIf { Regex("^https?://\\S+$", RegexOption.IGNORE_CASE).matches(it) }?.let(Uri::parse)
}

/**
 * Open on a notification: a received file, or a link someone sent. 2.2.0: the notification names this screen of QEFTO's, which
 * shows nothing and passes on; it used to leave the bare request with Android, where nothing at all happened when no app
 * could open it. 2.2.1: a picture, video or song stays in Qefto ([OpenWithActivity]), as everywhere else in it; the rest
 * goes to the app the person opens such things with. Not exported: only QEFTO's own notifications come here.
 */
class OpenActivity : android.app.Activity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data
        if (uri != null) try {
            val own = uri.scheme == "content" && listOf("image/", "video/", "audio/").any { intent.type.orEmpty().startsWith(it) }
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, intent.type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                .apply { if (own) setClass(this@OpenActivity, OpenWithActivity::class.java).putExtra(OpenWithActivity.RECEIVED, true) })
        } catch (_: Exception) {
            android.widget.Toast.makeText(applicationContext, tr("No app here opens {}.", intent.getStringExtra(NAME).orEmpty()), android.widget.Toast.LENGTH_LONG).show()
        }
        finish()
    }

    companion object {
        private const val NAME = "name"
        /** Opens [uri], a [type] of file (null: a link), called [name]. */
        fun intent(context: Context, uri: Uri, type: String?, name: String) = Intent(context, OpenActivity::class.java).setDataAndType(uri, type).putExtra(NAME, name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

/** A hub notification's button: Copy on a text (beta91), Cancel on a transfer, Remove on a device that joined. Not exported: only QEFTO can call it. */
class ShareActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // rc4: Cancel on the sending or receiving notification.
        when (intent.action) {
            STOP_SENDING -> { Sharing.stop(); return }
            STOP_RECEIVING -> { Sharing.incoming.value.filter { it.phase.active && it.phase != Sharing.InPhase.Asking }.forEach { Sharing.stopReceiving(it.id) }; return }
        }
        if (intent.action == REMOVE_DEVICE) {
            val peer = intent.getStringExtra(EXTRA_TAG) ?: return
            HubService.remove(peer)
            RoomNotices.removed(context, peer)
            return
        }
        if (intent.action != COPY) return
        val text = intent.getStringExtra(EXTRA_TEXT) ?: return
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Qefto", text))
        intent.getStringExtra(EXTRA_TAG)?.let { context.getSystemService(NotificationManager::class.java)?.cancel(it, RoomNotices.TEXT_ID) }
        // Android 13 and later show their own "Copied" note.
        if (Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(context, tr("Copied"), android.widget.Toast.LENGTH_SHORT).show()
    }

    internal companion object {
        const val COPY = "dev.nostafobic.qefto.COPY_TEXT"
        const val STOP_SENDING = "dev.nostafobic.qefto.STOP_SENDING"
        const val STOP_RECEIVING = "dev.nostafobic.qefto.STOP_RECEIVING"
        const val REMOVE_DEVICE = "dev.nostafobic.qefto.REMOVE_DEVICE"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_TAG = "tag"
        fun copy(context: Context, text: String, tag: String) = Intent(context, ShareActionReceiver::class.java).setAction(COPY)
            .putExtra(EXTRA_TEXT, text).putExtra(EXTRA_TAG, tag)
        fun remove(context: Context, peerId: String) = Intent(context, ShareActionReceiver::class.java).setAction(REMOVE_DEVICE).putExtra(EXTRA_TAG, peerId)
    }
}

/**
 * beta91 (owner: "Open from the notice"): a file sent to this phone, saved in Received, with its name and Open (several
 * within a minute: how many, and Open goes to QEFTO). On the lock screen, without the names. rc4 (owner: "Received 3
 * files" with Open): while files are still coming the receiving notification ([HubTransferNotices]) shows their
 * progress in this place; this takes it over once they're all in.
 */
internal object ReceivedNotice {
    const val ID = 777
    private const val CHANNEL = "qefto_saved"
    private val recent = ArrayDeque<Pair<Long, SavedFile>>()

    @Synchronized fun saved(context: Context, file: SavedFile) {
        recent.addLast(SystemClock.elapsedRealtime() to file)
        // More still on their way: the receiving notification says so, and this follows when they're in.
        if (HubTransferNotices.running && Sharing.incoming.value.any { it.phase == Sharing.InPhase.Receiving || it.phase == Sharing.InPhase.Saving }) return
        show(context)
    }

    /** Posts "Received …" for the files saved in the last minute; false when there are none. */
    @Synchronized fun show(context: Context): Boolean {
        val now = SystemClock.elapsedRealtime()
        while (recent.firstOrNull()?.let { now - it.first > 60_000 } == true) recent.removeFirst()
        val count = recent.size
        val file = recent.lastOrNull()?.second ?: return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        manager.createNotificationChannel(NotificationChannel(CHANNEL, tr("Received files"), NotificationManager.IMPORTANCE_DEFAULT))
        val open = if (count == 1) PendingIntent.getActivity(context, ID,
            OpenActivity.intent(context, file.uri, GrabFiles.mimeType(file.name), file.name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        else PendingIntent.getActivity(context, ID, Intent(context, QeftoActivity::class.java).putExtra("share", "receive")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val title = title(count)
        val text = if (count == 1) file.name else recent.reversed().take(3).joinToString(", ") { it.second.name }.let { if (count > 3) tr("{} and more", it) else it }
        manager.notify(ID, Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_download)
            .setContentTitle(title).setContentText(text).setSubText(tr("Saved to Received")).setContentIntent(open).setAutoCancel(true)
            .setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_STATUS)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_download).setContentTitle(title).build())
            .addAction(Notification.Action.Builder(null, tr("Open"), open).build()).build())
        return true
    }

    fun title(count: Int) = if (count == 1) tr("Received a file") else tr("Received {} files", count)

    /** For tests. */
    @Synchronized internal fun reset() = recent.clear()
}
