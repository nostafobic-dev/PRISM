package dev.nostafobic.prism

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
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.ButtonRow
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.TopBanner

/*
 * beta55 (owner): files sent to this phone wait for a yes. beta59 (owner): the question comes as a small notice that
 * slides down from the top, wherever you are in PRISM, instead of a window in the middle of the screen; the hub phone
 * and phones that joined it are asked the same way. In the background, a notification opens it.
 */

/** Whether a PRISM screen that asks about incoming files is showing (then no notification is posted). */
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

/** A name for the sender: the hub phone is "Hub phone" (its hub calls itself "PRISM phone"). */
internal fun senderName(id: String, name: String) = if (id == "host") "Hub phone" else name.ifBlank { "A connected device" }

/**
 * Asks about files sent to this phone, one sender at a time, in the top notice: Accept takes them all (saved in
 * Received as they arrive), Decline turns them down, and swiping it away (Later) hides it until that sender offers
 * something new.
 */
@Composable
internal fun IncomingFiles() {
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
            dev.nostafobic.prism.design.PrismHaptics.confirm(view)
            toast.show(if (done == 1) "Receiving ${shown.files.first().name}. It's saved in Received." else "Receiving $done files. They're saved in Received.")
        } else if (!yes) { dev.nostafobic.prism.design.PrismHaptics.tick(view); toast.show("Declined") }
    }
    val count = request?.files?.size ?: 0
    // beta91 (owner): a text from another device, or a broadcast starting, comes the same way, after any files.
    val notices by RoomNotices.shown.collectAsStateWithLifecycle()
    val notice = if (request == null) notices.firstOrNull() else null
    TopBanner(
        key = request?.let { it.from + it.files.joinToString { f -> f.id } } ?: notice?.key,
        icon = when (notice) { is RoomNotices.Text -> R.drawable.ic_clipboard; is RoomNotices.Live -> R.drawable.ic_cast; null -> R.drawable.ic_download },
        title = when (notice) {
            is RoomNotices.Text -> "Text from ${notice.fromName}"
            is RoomNotices.Live -> "${notice.who} is live"
            null -> if (count == 1) "Receive a file?" else "Receive $count files?"
        },
        detail = when (notice) {
            is RoomNotices.Text -> "Copy it to paste anywhere"
            is RoomNotices.Live -> "${notice.title} · ${notice.detail}"
            null -> request?.let { "${senderName(it.from, it.fromName)} wants to send you ${if (count == 1) "this" else "these"}" }.orEmpty()
        },
        onLater = { request?.let { r -> later = later + r.files.map { it.id } } ?: notice?.let { RoomNotices.dismiss(it.key) } },
    ) {
        request?.let { shown ->
            IncomingRequestContent(shown, accept = { answer(shown, true) }, decline = { answer(shown, false) })
            if (waiting > 1) Note("${waiting - 1} more ${if (waiting == 2) "device wants" else "devices want"} to send you files.")
        } ?: notice?.let { NoticeContent(it) }
    }
}

/** A text (Copy, and Open for a link) or a broadcast (Watch), with nothing to accept (beta91). */
@Composable
private fun NoticeContent(notice: RoomNotices.Notice) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val view = androidx.compose.ui.platform.LocalView.current
    when (notice) {
        is RoomNotices.Text -> Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
            PrismText(notice.text, style = Prism.type.body, maxLines = 6)
            ButtonRow {
                RoomNotices.link(notice.text)?.let { url ->
                    GlassButton("Open", {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url)) }
                        RoomNotices.dismiss(notice.key)
                    }, Modifier.weight(1f), icon = R.drawable.ic_link, kind = ButtonKind.Quiet)
                }
                GlassButton("Copy", {
                    context.getSystemService(android.content.ClipboardManager::class.java)
                        ?.setPrimaryClip(android.content.ClipData.newPlainText("PRISM", notice.text))
                    dev.nostafobic.prism.design.PrismHaptics.confirm(view)
                    toast.show("Copied")
                    RoomNotices.dismiss(notice.key)
                }, Modifier.weight(1f), icon = R.drawable.ic_copy, kind = ButtonKind.Primary)
            }
        }
        is RoomNotices.Live -> GlassButton("Watch", {
            dev.nostafobic.prism.watch.WatchActivity.open(context, notice.broadcast)
            RoomNotices.dismiss(notice.key)
        }, Modifier.fillMaxWidth(), icon = R.drawable.ic_play, kind = ButtonKind.Primary)
    }
}

/** What the notice asks: what and how big, and Decline or Accept side by side. */
@Composable
internal fun IncomingRequestContent(request: IncomingRequest, accept: () -> Unit, decline: () -> Unit) {
    val context = LocalContext.current
    val count = request.files.size
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
        Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
            request.files.take(3).forEach { o ->
                Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                    PrismText(o.name, Modifier.weight(1f), style = Prism.type.body, maxLines = 2)
                    PrismText(Formatter.formatShortFileSize(context, o.size.coerceAtLeast(0)), style = Prism.type.caption, color = PrismColors.Muted)
                }
            }
            if (count > 3) Note("and ${count - 3} more · ${Formatter.formatShortFileSize(context, request.bytes)} in all")
        }
        ButtonRow {
            GlassButton("Decline", decline, Modifier.weight(1f), kind = ButtonKind.Danger)
            GlassButton("Accept", accept, Modifier.weight(1f), icon = R.drawable.ic_download, kind = ButtonKind.Primary)
        }
    }
}

/**
 * The notification for files waiting while PRISM isn't on screen (beta55). It names the sender and how many files,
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
        manager.createNotificationChannel(NotificationChannel("prism_incoming", "Files sent to this phone", NotificationManager.IMPORTANCE_HIGH))
        val senders = waiting.map { it.second.ifBlank { "A connected device" } }.distinct()
        val title = senders.first() + (if (senders.size > 1) " and others" else "") +
            " wants to send you " + (if (waiting.size == 1) "a file" else "${waiting.size} files")
        val open = PendingIntent.getActivity(context, ID, Intent(context, PrismActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(ID, Notification.Builder(context, "prism_incoming").setSmallIcon(R.drawable.ic_download)
            .setContentTitle(title).setContentText("Open PRISM to accept or decline.").setContentIntent(open)
            .setAutoCancel(true).setCategory(Notification.CATEGORY_MESSAGE).build())
    }

    @Synchronized fun cancel(context: Context) {
        announced.clear()
        context.getSystemService(NotificationManager::class.java)?.cancel(ID)
    }
}
