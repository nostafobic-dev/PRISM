package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.num
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.ButtonRow
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.TopBanner
import dev.nostafobic.qefto.design.BannerAction
import dev.nostafobic.qefto.design.tr

/*
 * beta55 (owner): files sent to this phone wait for a yes. beta59 (owner): the question comes as a small notice that
 * slides down from the top, wherever you are in QEFTO, instead of a window in the middle of the screen; the hub phone
 * and phones that joined it are asked the same way. In the background, a notification opens it.
 */

/** How long a notice at the top stays before it goes by itself (rc7: 10 s; rc8, owner: "reduce … from 10 to 3 second"). */
internal const val NOTICE_SHOWN_MS = 3_000L

/** Whether a QEFTO screen that asks about incoming files is showing (then no notification is posted). */
internal object IncomingAlert {
    private val screens = java.util.concurrent.atomic.AtomicInteger()
    val visible get() = screens.get() > 0
    fun onScreen(on: Boolean) { if (on) screens.incrementAndGet() else screens.updateAndGet { (it - 1).coerceAtLeast(0) } }
}

/** One sender's files waiting for this phone's answer. */
internal data class IncomingRequest(val from: String, val fromName: String, val files: List<Sharing.Incoming>) {
    val bytes get() = files.sumOf { it.size.coerceAtLeast(0) }
}

/** The files waiting for this phone's answer, grouped by who sent them, oldest sender first. */
internal fun incomingRequests(incoming: List<Sharing.Incoming>): List<IncomingRequest> =
    incoming.filter { it.phase == Sharing.InPhase.Asking }.groupBy { it.fromId }
        .map { (from, files) -> IncomingRequest(from, files.first().fromName, files) }

/** A name for the sender: the hub phone is "Hub phone" (its hub calls itself "QEFTO phone"). */
internal fun senderName(id: String, name: String) = if (id == "host") tr("Hub phone") else name.ifBlank { tr("A connected device") }

/**
 * Asks about files sent to this phone, one sender at a time, in the top notice: Accept takes them all (saved in
 * Received as they arrive), Decline turns them down, and swiping it away (Later) hides it until that sender offers
 * something new.
 */
@Composable
internal fun IncomingFiles(framed: Boolean = true) {
    val toast = LocalToast.current
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        IncomingAlert.onScreen(true)
        onPauseOrDispose { IncomingAlert.onScreen(false) }
    }
    val incoming by Sharing.incoming.collectAsStateWithLifecycle()
    // Put off ("Later"): until the sender offers another file.
    var later by remember { mutableStateOf(emptySet<String>()) }
    val request = incomingRequests(incoming).firstOrNull { r -> r.files.any { it.id !in later } }
    val waiting = incomingRequests(incoming).count { r -> r.files.any { it.id !in later } }
    fun answer(shown: IncomingRequest, yes: Boolean) {
        val done = Sharing.answer(shown.files.map { it.id }, yes)
        if (yes && done > 0) {
            dev.nostafobic.qefto.design.QeftoHaptics.confirm(view)
            toast.show(if (done == 1) tr("Receiving {}. It's saved in Received.", shown.files.first().name) else tr("Receiving {} files. They're saved in Received.", done))
        } else if (!yes) { dev.nostafobic.qefto.design.QeftoHaptics.tick(view); toast.show(tr("Declined")) }
    }
    val count = request?.files?.size ?: 0
    // beta91 (owner): a text from another device, or a broadcast starting, comes the same way, after any files.
    val notices by RoomNotices.shown.collectAsStateWithLifecycle()
    val pairing by RoomNotices.pairing.collectAsStateWithLifecycle()
    val notice = if (request == null) notices.firstOrNull { !pairing || it !is RoomNotices.Joined } else null
    val context = LocalContext.current
    // beta98 (owner: the accept notice was "too big … make a compact version … minimalistic"): one line saying who and
    // what, a short detail, and the answers at its side; swipe it away for later.
    val sender = request?.let { senderName(it.from, it.fromName) }
    val shownKey = request?.let { it.from + it.files.joinToString { f -> f.id } } ?: notice?.key
    val putOff = { request?.let { r -> later = later + r.files.map { it.id } } ?: notice?.let { RoomNotices.dismiss(it.key) }; Unit }
    // rc7 (owner: "the notification for the confirmation stays forever, it should stay for 10 seconds only"): each notice
    // goes by itself after NOTICE_SHOWN_MS (3 s since rc8), as if swiped away (Later): files still wait on Hub → Share → Receive.
    val hide by androidx.compose.runtime.rememberUpdatedState(putOff)
    androidx.compose.runtime.LaunchedEffect(shownKey) {
        if (shownKey == null) return@LaunchedEffect
        kotlinx.coroutines.delay(NOTICE_SHOWN_MS)
        hide()
    }
    TopBanner(
        key = shownKey,
        icon = when (notice) { is RoomNotices.Text -> R.drawable.ic_clipboard; is RoomNotices.Live -> R.drawable.ic_cast
            is RoomNotices.Joined -> if (notice.peer.app) R.drawable.ic_phone else R.drawable.ic_devices; null -> R.drawable.ic_download },
        title = when (notice) {
            is RoomNotices.Text -> tr("Text from {}", notice.fromName)
            is RoomNotices.Live -> tr("{} is live", notice.who)
            is RoomNotices.Joined -> tr("{} joined your hub", notice.peer.name)
            null -> if (count == 1) tr("{} sends a file", sender) else tr("{} sends {} files", sender, count)
        },
        detail = when (notice) {
            is RoomNotices.Text -> notice.text
            is RoomNotices.Live -> "${notice.title} · ${notice.detail}"
            is RoomNotices.Joined -> joinWords(notice.peer)
            null -> request?.let { r ->
                listOfNotNull(
                    r.files.take(2).joinToString(", ") { it.name }.let { if (count > 2) tr("{} and {} more", it, count - 2) else it },
                    Formatter.formatShortFileSize(context, r.bytes),
                    if (waiting > 1) tr("{} more waiting", waiting - 1) else null,
                ).joinToString(" · ")
            }.orEmpty()
        },
        onLater = putOff,
        actions = when {
            request != null -> listOf(
                BannerAction(R.drawable.ic_close, tr("Decline"), danger = true) { answer(request, false) },
                BannerAction(R.drawable.ic_download, tr("Accept"), primary = true) { answer(request, true) },
            )
            notice != null -> noticeActions(notice)
            else -> emptyList()
        },
        framed = framed,
    )
}

/** A text's answers (Copy, and Open for a link), a broadcast's (Watch) or a new device's (Remove) on the compact banner (beta98). */
@Composable
private fun noticeActions(notice: RoomNotices.Notice): List<BannerAction> {
    val context = LocalContext.current
    val toast = LocalToast.current
    val view = androidx.compose.ui.platform.LocalView.current
    return when (notice) {
        is RoomNotices.Text -> listOfNotNull(
            RoomNotices.link(notice.text)?.let { url ->
                BannerAction(R.drawable.ic_link, tr("Open")) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url)) }
                    RoomNotices.dismiss(notice.key)
                }
            },
            BannerAction(R.drawable.ic_copy, tr("Copy"), primary = true) {
                context.getSystemService(android.content.ClipboardManager::class.java)
                    ?.setPrimaryClip(android.content.ClipData.newPlainText("Qefto", notice.text))
                dev.nostafobic.qefto.design.QeftoHaptics.confirm(view)
                toast.show(tr("Copied"))
                RoomNotices.dismiss(notice.key)
            },
        )
        is RoomNotices.Live -> listOf(BannerAction(R.drawable.ic_play, tr("Watch"), primary = true) {
            dev.nostafobic.qefto.watch.WatchActivity.open(context, notice.broadcast)
            RoomNotices.dismiss(notice.key)
        })
        is RoomNotices.Joined -> listOf(BannerAction(R.drawable.ic_close, tr("Remove"), danger = true) {
            HubService.remove(notice.peer.id)
            dev.nostafobic.qefto.design.QeftoHaptics.tick(view)
            toast.show(tr("{} disconnected", notice.peer.name))
            RoomNotices.dismiss(notice.key)
        })
    }
}

/** What the notice asks: what and how big, and Decline or Accept side by side. */
@Composable
internal fun IncomingRequestContent(request: IncomingRequest, accept: () -> Unit, decline: () -> Unit) {
    val context = LocalContext.current
    val count = request.files.size
    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
            request.files.take(3).forEach { o ->
                Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
                    QeftoText(o.name, Modifier.weight(1f), style = Qefto.type.body, maxLines = 2)
                    QeftoText(Formatter.formatShortFileSize(context, o.size.coerceAtLeast(0)), style = Qefto.type.caption, color = QeftoColors.Muted)
                }
            }
            if (count > 3) Note(tr("and {} more · {} in all", count - 3, num(Formatter.formatShortFileSize(context, request.bytes))))
        }
        ButtonRow {
            GlassButton(tr("Decline"), decline, Modifier.weight(1f), kind = ButtonKind.Danger)
            GlassButton(tr("Accept"), accept, Modifier.weight(1f), icon = R.drawable.ic_download, kind = ButtonKind.Primary)
        }
    }
}

/**
 * The notification for files waiting while QEFTO isn't on screen (beta55). It names the sender and how many files,
 * never the files (it can show on the lock screen). [waiting] is each offer's id and its sender's name.
 */
internal object IncomingNotice {
    private const val ID = 774
    private val announced = mutableSetOf<String>()

    @Synchronized fun update(context: Context, waiting: List<Pair<String, String>>) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (waiting.isEmpty()) { if (announced.isNotEmpty()) { manager.cancel(ID); announced.clear() }; return }
        announced.retainAll(waiting.map { it.first }.toSet())
        val fresh = waiting.filter { it.first !in announced }
        announced += fresh.map { it.first }
        if (fresh.isEmpty()) return
        if (IncomingAlert.visible) { manager.cancel(ID); return }
        manager.createNotificationChannel(NotificationChannel("qefto_incoming", tr("Files sent to this phone"), NotificationManager.IMPORTANCE_HIGH))
        val senders = waiting.map { it.second.ifBlank { tr("A connected device") } }.distinct()
        val title = when {
            senders.size > 1 -> tr("{} and others want to send you {} files", senders.first(), waiting.size)
            waiting.size == 1 -> tr("{} wants to send you a file", senders.first())
            else -> tr("{} wants to send you {} files", senders.first(), waiting.size)
        }
        val open = PendingIntent.getActivity(context, ID, Intent(context, QeftoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(ID, Notification.Builder(context, "qefto_incoming").setSmallIcon(R.drawable.ic_download)
            .setContentTitle(title).setContentText(tr("Open Qefto to accept or decline.")).setContentIntent(open)
            .setAutoCancel(true).setCategory(Notification.CATEGORY_MESSAGE).build())
    }

    @Synchronized fun cancel(context: Context) {
        announced.clear()
        context.getSystemService(NotificationManager::class.java)?.cancel(ID)
    }
}
