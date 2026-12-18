package dev.nostafobic.prism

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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.chromeTint
import dev.nostafobic.prism.design.prismClickable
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
 *    are announced like files, with nothing to accept: in PRISM a notice slides down from the top (Copy, or Watch);
 *    elsewhere a notification says it ("Text from …" with Copy; "… is live" with Watch).
 *  - A received file, once saved: "Saved to Received" with Open.
 */

/** Which view Share should open on when something outside it (the top ring) asks: true for Receive. */
internal object ShareNav {
    val receive = MutableStateFlow<Boolean?>(null)
}

/** Files moving between devices right now, as one total. */
internal data class TransferTotals(val count: Int, val done: Long, val size: Long, val receiving: Boolean) {
    val progress get() = if (size > 0) (done.toFloat() / size).coerceIn(0f, 1f) else 0f
}

/**
 * The files on their way: this phone's sends (a joined phone's upload is the first half, the other device taking it the
 * second; the hub phone's own files are already there) and what it's receiving. Null when nothing is moving.
 */
internal fun transferTotals(outgoing: List<Sharing.Outgoing>, incoming: List<Sharing.Incoming>): TransferTotals? {
    val sending = outgoing.filter { it.phase == Sharing.Phase.Sending || it.phase == Sharing.Phase.Delivering }
    val receiving = incoming.filter { it.phase == Sharing.InPhase.Receiving || it.phase == Sharing.InPhase.Saving }
    if (sending.isEmpty() && receiving.isEmpty()) return null
    fun share(row: Sharing.Outgoing): Float {
        val two = row.to.app
        return when (row.phase) {
            Sharing.Phase.Sending -> if (two) row.progress * 0.5f else row.progress
            else -> if (two) 0.5f + row.progress * 0.5f else row.progress
        }
    }
    val size = sending.sumOf { it.size.coerceAtLeast(0) } + receiving.sumOf { it.size.coerceAtLeast(0) }
    val done = sending.sumOf { (share(it) * it.size.coerceAtLeast(0)).toLong() } +
        receiving.sumOf { if (it.phase == Sharing.InPhase.Saving) it.size.coerceAtLeast(0) else it.done.coerceIn(0, it.size.coerceAtLeast(0)) }
    return TransferTotals(sending.size + receiving.size, done, size, receiving.isNotEmpty())
}

/**
 * The top bar's transfer ring: round like the theme switch, the ring filling as the files go; an arrow (down while
 * receiving, up while only sending) or, with several, how many. It stays a moment full with a tick when they're done.
 */
@Composable
internal fun TransferRing(outgoingFlow: StateFlow<List<Sharing.Outgoing>> = Sharing.outgoing,
    incomingFlow: StateFlow<List<Sharing.Incoming>> = Sharing.incoming, gap: androidx.compose.ui.unit.Dp = 0.dp, onOpen: (receiving: Boolean) -> Unit) {
    val outgoing by outgoingFlow.collectAsStateWithLifecycle()
    val incoming by incomingFlow.collectAsStateWithLifecycle()
    val totals = transferTotals(outgoing, incoming)
    var last by remember { mutableStateOf<TransferTotals?>(null) }
    var finished by remember { mutableStateOf(false) }
    if (totals != null) { last = totals; finished = false }
    LaunchedEffect(totals == null) {
        // 2.0.1 (owner's recording: the hub mark "lags/stutters while repositioning"): [last] stays through the exit, so
        // the ring fades and its room (gap included) closes smoothly; clearing it emptied the ring at once and the
        // marks beside it jumped twice.
        if (totals == null && last != null) { finished = true; kotlinx.coroutines.delay(1_400); finished = false }
    }
    val shown = totals ?: last
    androidx.compose.animation.AnimatedVisibility(totals != null || finished,
        enter = TopMarkEnter + androidx.compose.animation.scaleIn(spring(dampingRatio = 0.6f, stiffness = 520f), initialScale = 0.5f),
        exit = TopMarkExit + androidx.compose.animation.scaleOut(tween(180), targetScale = 0.6f)) {
        val now = shown ?: return@AnimatedVisibility
        Box(Modifier.padding(end = gap)) {
        val target = if (totals == null) 1f else now.progress
        val progress by animateFloatAsState(target, dev.nostafobic.prism.design.fineSpring(dampingRatio = 1f, stiffness = 120f), label = "Transfer ring")
        val ring = PrismColors.Accent
        val track = PrismColors.Faint
        val what = if (now.receiving) "Receiving" else "Sending"
        val label = if (totals == null) "Transfers done" else
            "$what ${if (now.count == 1) "a file" else "${now.count} files"}, ${(now.progress * 100).toInt()} percent. Open Share."
        Box(
            Modifier.size(36.dp).prismClickable(label = label, depth = 0.9f, shape = CircleShape) { onOpen(now.receiving) }
                .semantics { contentDescription = label }
                .chromeTint(CircleShape)
                .drawBehind {
                    val stroke = 3.dp.toPx()
                    val inset = stroke / 2 + 3.dp.toPx()
                    val box = Size(size.width - inset * 2, size.height - inset * 2)
                    drawArc(track, 0f, 360f, false, Offset(inset, inset), box, style = Stroke(stroke))
                    drawArc(ring, -90f, 360f * progress, false, Offset(inset, inset), box, style = Stroke(stroke, cap = StrokeCap.Round))
                },
            contentAlignment = Alignment.Center,
        ) {
            when {
                totals == null -> dev.nostafobic.prism.design.DrawnCheck(true, Modifier.size(14.dp), color = PrismColors.Mint, ink = PrismColors.Background, label = "Done")
                now.count > 1 -> PrismText(if (now.count > 9) "9+" else "${now.count}", style = Prism.type.caption, color = PrismColors.White, maxLines = 1)
                else -> PrismIcon(R.drawable.ic_download, null, size = 14.dp, tint = PrismColors.White,
                    modifier = Modifier.graphicsLayer { rotationZ = if (now.receiving) 0f else 180f })
            }
        }
        }
    }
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

/** What PRISM announces from the hub besides files (beta91): a text or link, or a broadcast that started. */
internal object RoomNotices {
    sealed interface Notice { val key: String }
    data class Text(override val key: String, val fromName: String, val text: String) : Notice
    data class Live(override val key: String, val who: String, val title: String, val detail: String, val broadcast: String) : Notice

    private val shownFlow = MutableStateFlow<List<Notice>>(emptyList())
    /** The notices for PRISM's top banner, oldest first (only while PRISM is on screen; otherwise they're notifications). */
    val shown: StateFlow<List<Notice>> = shownFlow.asStateFlow()

    private var room: ShareRoom? = null
    private var seeded = false
    private val known = mutableSetOf<String>()
    private var live: String? = null

    /** Called with each look at the room: what's new since the last one is announced. */
    @Synchronized fun look(context: Context?, from: ShareRoom, state: RoomState) {
        if (from !== room) { room = from; seeded = false; known.clear(); live = null }
        val ids = state.clips.map { it.id }.toSet()
        val fresh = state.clips.filter { it.id !in known && it.from != state.me }.reversed()
        known.retainAll(ids); known += ids
        // What was already on the clipboard when this phone came in isn't news.
        val texts = if (seeded) fresh else emptyList()
        seeded = true
        val hub = state.devices.firstOrNull { it.host }?.name?.takeIf { it.isNotBlank() } ?: "The hub phone"
        val b = state.broadcast
        val started = if (b != null && b.id != live) b else null
        live = b?.id
        // A broadcast that ended takes its notice with it.
        if (b == null) shownFlow.update { all -> all.filterNot { it is Live } }
        val notices = texts.map { Text("clip:${it.id}", senderName(it.from, it.fromName), it.text) } +
            listOfNotNull(started?.let { Live("live:${it.id}", hub, it.title.ifBlank { "Broadcast" }, liveDetail(it), it.id) })
        if (notices.isEmpty()) return
        if (IncomingAlert.visible || context == null) shownFlow.update { all -> (all + notices).takeLast(MAX_SHOWN) }
        else notices.forEach { runCatching { notify(context, it) } }
    }

    fun dismiss(key: String) = shownFlow.update { all -> all.filterNot { it.key == key } }

    fun reset() = synchronized(this) { room = null; seeded = false; known.clear(); live = null; shownFlow.value = emptyList() }

    fun liveDetail(b: RoomBroadcast) = when {
        b.screen -> "Live screen"
        b.party -> "Watch party · everyone watches together"
        else -> "${b.files} video${if (b.files == 1) "" else "s"} to watch"
    }

    private const val MAX_SHOWN = 6
    private const val CHANNEL = "prism_shared"
    const val TEXT_ID = 775
    const val LIVE_ID = 776

    /**
     * The notification. On the lock screen only who sent a text shows, never the text (a public version without it).
     */
    private fun notify(context: Context, notice: Notice) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Texts and broadcasts from the hub", NotificationManager.IMPORTANCE_HIGH))
        val app = PendingIntent.getActivity(context, LIVE_ID, Intent(context, PrismActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        when (notice) {
            is Text -> {
                val title = "Text from ${notice.fromName}"
                val copy = PendingIntent.getBroadcast(context, notice.key.hashCode(), ShareActionReceiver.copy(context, notice.text, notice.key),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val builder = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_clipboard)
                    .setContentTitle(title).setContentText(notice.text.take(200)).setStyle(Notification.BigTextStyle().bigText(notice.text.take(1_000)))
                    .setContentIntent(app).setAutoCancel(true).setCategory(Notification.CATEGORY_MESSAGE)
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setPublicVersion(Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_clipboard).setContentTitle(title).build())
                    .addAction(Notification.Action.Builder(null, "Copy", copy).build())
                link(notice.text)?.let { url ->
                    val open = PendingIntent.getActivity(context, notice.key.hashCode() + 1, Intent(Intent.ACTION_VIEW, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    builder.addAction(Notification.Action.Builder(null, "Open", open).build())
                }
                manager.notify(notice.key, TEXT_ID, builder.build())
            }
            is Live -> {
                val watch = PendingIntent.getActivity(context, LIVE_ID + 1, dev.nostafobic.prism.watch.WatchActivity.intent(context, notice.broadcast),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                manager.notify("live", LIVE_ID, Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_cast)
                    .setContentTitle("${notice.who} is live").setContentText("${notice.title} · ${notice.detail}")
                    .setContentIntent(watch).setAutoCancel(true).setCategory(Notification.CATEGORY_EVENT)
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setPublicVersion(Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_cast).setContentTitle("${notice.who} is live").build())
                    .addAction(Notification.Action.Builder(null, "Watch", watch).build()).build())
            }
        }
    }

    /** The text as a web link to open, if that's all it is. */
    fun link(text: String): Uri? = text.trim().takeIf { Regex("^https?://\\S+$", RegexOption.IGNORE_CASE).matches(it) }?.let(Uri::parse)
}

/** Copies a text sent from the hub, from its notification's Copy button (beta91). Not exported: only PRISM can call it. */
class ShareActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // rc4: Cancel on the sending or receiving notification.
        when (intent.action) {
            STOP_SENDING -> { Sharing.stop(); return }
            STOP_RECEIVING -> { Sharing.incoming.value.filter { it.phase.active && it.phase != Sharing.InPhase.Asking }.forEach { Sharing.stopReceiving(it.id) }; return }
        }
        if (intent.action != COPY) return
        val text = intent.getStringExtra(EXTRA_TEXT) ?: return
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("PRISM", text))
        intent.getStringExtra(EXTRA_TAG)?.let { context.getSystemService(NotificationManager::class.java)?.cancel(it, RoomNotices.TEXT_ID) }
        // Android 13 and later show their own "Copied" note.
        if (Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(context, "Copied", android.widget.Toast.LENGTH_SHORT).show()
    }

    internal companion object {
        const val COPY = "dev.nostafobic.prism.COPY_TEXT"
        const val STOP_SENDING = "dev.nostafobic.prism.STOP_SENDING"
        const val STOP_RECEIVING = "dev.nostafobic.prism.STOP_RECEIVING"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_TAG = "tag"
        fun copy(context: Context, text: String, tag: String) = Intent(context, ShareActionReceiver::class.java).setAction(COPY)
            .putExtra(EXTRA_TEXT, text).putExtra(EXTRA_TAG, tag)
    }
}

/**
 * beta91 (owner: "Open from the notice"): a file sent to this phone, saved in Received, with its name and Open (several
 * within a minute: how many, and Open goes to PRISM). On the lock screen, without the names. rc4 (owner: "Received 3
 * files" with Open): while files are still coming the receiving notification ([HubTransferNotices]) shows their
 * progress in this place; this takes it over once they're all in.
 */
internal object ReceivedNotice {
    const val ID = 777
    private const val CHANNEL = "prism_saved"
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
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Received files", NotificationManager.IMPORTANCE_DEFAULT))
        val open = if (count == 1) PendingIntent.getActivity(context, ID,
            Intent(Intent.ACTION_VIEW).setDataAndType(file.uri, GrabFiles.mimeType(file.name))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        else PendingIntent.getActivity(context, ID, Intent(context, PrismActivity::class.java).putExtra("share", "receive")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val title = title(count)
        val text = if (count == 1) file.name else recent.reversed().take(3).joinToString(", ") { it.second.name } + if (count > 3) " and more" else ""
        manager.notify(ID, Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_download)
            .setContentTitle(title).setContentText(text).setSubText("Saved to Received").setContentIntent(open).setAutoCancel(true)
            .setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_STATUS)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_download).setContentTitle(title).build())
            .addAction(Notification.Action.Builder(null, "Open", open).build()).build())
        return true
    }

    fun title(count: Int) = if (count == 1) "Received a file" else "Received $count files"

    /** For tests. */
    @Synchronized internal fun reset() = recent.clear()
}
