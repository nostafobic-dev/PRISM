package dev.nostafobic.qefto

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import dev.nostafobic.qefto.design.TransferMeter
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import java.util.Locale

/*
 * rc4 (owner, from ColorOS 17's floating notifications: "System content, Brave-like", "Live Updates", and item 11: "I
 * can't track [sending/receiving] outside of the app"). Every transfer notification reads like Brave's download: what
 * is moving as the title, "18 MB / 2.98 GB" under it, the speed and time left beside the app's name, the bar, and
 * Cancel. On Android 16 and later each one asks to be a Live Update: a chip in the status bar and a place at the top of
 * the shade and the lock screen (the phone's settings decide; nothing private shows on the lock screen).
 */

/** Live Updates (Android 16): the extra that asks for promotion, read by the system from API 36. */
internal object LiveUpdate {
    const val REQUEST = "android.requestPromotedOngoing"

    /** Asks for [builder]'s ongoing notification to be a Live Update; [chip] is the status bar chip's short text ("45%"). */
    fun promote(builder: Notification.Builder, chip: String?) {
        builder.addExtras(Bundle().apply { putBoolean(REQUEST, true) })
        if (Build.VERSION.SDK_INT >= 36 && chip != null) builder.setShortCriticalText(chip)
    }
}

/** "18 MB", "2.98 GB": a size the way Android writes it (1000s), short enough for a notification's line. */
internal fun shortBytes(bytes: Long): String {
    val b = bytes.coerceAtLeast(0).toDouble()
    fun f(v: Double, digits: Int, unit: String) = String.format(Locale.US, "%.${digits}f $unit", v)
    return when {
        b >= 1e12 -> (b / 1e12).let { f(it, if (it < 10) 2 else if (it < 100) 1 else 0, "TB") }
        b >= 1e9 -> (b / 1e9).let { f(it, if (it < 10) 2 else if (it < 100) 1 else 0, "GB") }
        b >= 1e6 -> (b / 1e6).let { f(it, if (it < 10) 1 else 0, "MB") }
        b >= 1e3 -> f(b / 1e3, 0, "kB")
        else -> f(b, 0, "B")
    }
}

/** "18 MB / 2.98 GB", or the size alone when [done] isn't known. */
internal fun bytesLine(done: Long, size: Long): String? = when {
    size <= 0 -> null
    done < 0 -> num(shortBytes(size))
    else -> num("${shortBytes(done.coerceAtMost(size))} / ${shortBytes(size)}")
}

/** "40 s left", "3 min left", "1 h 20 min left": short enough for the notification's header. */
internal fun shortLeft(seconds: Long): String = when {
    seconds < 60 -> tr("{} s left", seconds.coerceAtLeast(1))
    seconds < 3600 -> tr("{} min left", (seconds + 30) / 60)
    else -> tr("{} h {} min left", seconds / 3600, (seconds % 3600 + 30) / 60)
}

/** "9.8 MB/s · 3 min left" for the header, or null without a speed. */
internal fun paceLine(rate: Float?, done: Long, size: Long): String? {
    if (rate == null || rate <= 0f) return null
    val speed = num(shortBytes(rate.toLong()) + "/s")
    if (size <= 0 || done < 0 || done >= size) return speed
    return "$speed · ${shortLeft(((size - done) / rate).toLong())}"
}

/** What one hub transfer notification says (worked out without Android, so it's unit-tested). */
internal data class HubTransferNotice(val title: String, val text: String, val sub: String?, val percent: Int?, val chip: String?)

/**
 * Item 11: one notification per direction while files go between devices ("Sending 3 files to Pixel", "Receiving a
 * file from Laptop"): the file going now and how much of all of them is done, the speed and time left, the bar, and
 * Cancel. When they're through, "Sent 3 files to Pixel" (Open goes to Share) takes its place; files received end as
 * [ReceivedNotice]'s "Received 3 files" with Open, in the same place.
 */
internal object HubTransferNotices {
    const val SENDING = 779
    private const val CHANNEL = "qefto_transfers"

    fun sending(rows: List<Sharing.Outgoing>, rate: Float?): HubTransferNotice? {
        val active = rows.filter { it.phase.active }
        if (active.isEmpty()) return null
        // 2.2.1: each send as a whole, as its card counts it: what's through stays in the count until all of it is.
        val whole = started(rows)
        val files = whole.map { it.batch }.distinct().size
        val devices = active.map { it.to.name.ifBlank { tr("a device") } }.distinct()
        val to = if (devices.size == 1) devices.first() else tr("{} devices", devices.size)
        val title = if (files == 1) tr("Sending a file to {}", to) else tr("Sending {} files to {}", files, to)
        val moving = active.filter { it.phase == Sharing.Phase.Sending || it.phase == Sharing.Phase.Delivering }
        if (moving.isEmpty()) {
            val asking = active.firstOrNull { it.phase == Sharing.Phase.Asking }
            val ready = active.firstOrNull { it.phase == Sharing.Phase.Ready }
            return HubTransferNotice(title, when {
                asking != null -> asking.to.name.let { if (it.isBlank()) tr("Waiting for them to accept") else tr("Waiting for {} to accept", it) }
                ready != null -> ready.to.name.let { if (it.isBlank()) tr("Waiting for them to tap Save file") else tr("Waiting for {} to tap Save file", it) }
                else -> tr("Waiting to start")
            }, null, null, null)
        }
        val size = whole.sumOf { it.size.coerceAtLeast(0) }
        val done = gone(whole)
        val now = moving.first()
        val percent = if (size > 0) (done * 100 / size).toInt().coerceIn(0, 100) else null
        return HubTransferNotice(title, listOfNotNull(now.name, bytesLine(done, size)).joinToString(" · "), paceLine(rate, done, size),
            percent, percent?.let { tr("{}%", it) })
    }

    /** The files of every send that isn't over yet, without the ones left out of it. */
    private fun started(rows: List<Sharing.Outgoing>): List<Sharing.Outgoing> {
        val going = rows.filter { it.phase.active }.mapTo(HashSet()) { it.send }
        return rows.filter { it.send in going && it.phase != Sharing.Phase.Declined && it.phase != Sharing.Phase.Stopped }
    }
    private fun gone(rows: List<Sharing.Outgoing>) = rows.sumOf { (it.share * it.size.coerceAtLeast(0)).toLong() }

    fun receiving(rows: List<Sharing.Incoming>, rate: Float?): HubTransferNotice? {
        val active = rows.filter { it.phase == Sharing.InPhase.Receiving || it.phase == Sharing.InPhase.Saving }
        if (active.isEmpty()) return null
        val senders = active.map { senderName(it.fromId, it.fromName) }.distinct()
        val from = if (senders.size == 1) senders.first() else tr("{} devices", senders.size)
        val totals = transferTotals(emptyList(), rows)
        val files = totals?.count ?: active.size
        val title = if (files == 1) tr("Receiving a file from {}", from) else tr("Receiving {} files from {}", files, from)
        val size = totals?.size ?: 0L
        val done = totals?.done ?: 0L
        val now = active.firstOrNull { it.phase == Sharing.InPhase.Receiving } ?: active.first()
        val percent = if (size > 0) (done * 100 / size).toInt().coerceIn(0, 100) else null
        return HubTransferNotice(title, listOfNotNull(now.name, bytesLine(done, size)).joinToString(" · "), paceLine(rate, done, size),
            percent, percent?.let { tr("{}%", it) })
    }

    /** What's left once a sending run ends: "Sent 3 files to Pixel" (and how many failed), or null to just go. */
    fun sent(rows: List<Sharing.Outgoing>): Pair<String, String>? {
        val sent = rows.filter { it.phase == Sharing.Phase.Done }
        val failed = rows.filter { it.phase == Sharing.Phase.Failed || it.phase == Sharing.Phase.Declined }
        if (sent.isEmpty() && failed.isEmpty()) return null
        val files = sent.map { it.batch }.distinct().size
        val devices = sent.map { it.to.name.ifBlank { tr("a device") } }.distinct()
        val to = if (devices.size == 1) devices.first() else tr("{} devices", devices.size)
        val text = listOfNotNull(
            sent.map { it.name }.distinct().take(3).joinToString(", ").ifBlank { null },
            failed.size.takeIf { it > 0 }?.let { tr("{} didn't go", it) },
        ).joinToString(" · ")
        return if (sent.isEmpty()) failed.map { it.batch }.distinct().size.let { if (it == 1) tr("Couldn't send a file") else tr("Couldn't send {} files", it) } to text
        else (if (files == 1) tr("Sent a file to {}", to) else tr("Sent {} files to {}", files, to)) to text
    }

    private val started = java.util.concurrent.atomic.AtomicBoolean(false)
    /** Whether the notifications are being kept (then [ReceivedNotice] waits for the last file). */
    val running get() = started.get()

    /** Starts following, once per process (the app and the hub's service both call it). */
    fun start(context: Context) {
        if (started.compareAndSet(false, true)) follow(context.applicationContext,
            CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default))
    }

    /** Follows what moves and keeps the two notifications in step, at most once a second. */
    private fun follow(context: Context, scope: CoroutineScope) = scope.launch {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return@launch
        val sendMeter = TransferMeter()
        val getMeter = TransferMeter()
        val sentKeys = mutableSetOf<Long>()
        var sendingShown = false
        var receivingShown = false
        combine(Sharing.outgoing, Sharing.incoming) { o, i -> o to i }.conflate().collect { (out, inc) ->
            val now = SystemClock.elapsedRealtime()
            runCatching {
                // Sending.
                val active = out.filter { it.phase.active }
                if (active.isNotEmpty()) {
                    sentKeys += active.map { it.key }
                    sendMeter.add(now, gone(started(out)))
                    sending(out, sendMeter.rate)?.let { manager.notify(SENDING, build(context, it, receive = false)); sendingShown = true }
                } else if (sendingShown) {
                    sendingShown = false
                    val result = sent(out.filter { it.key in sentKeys })
                    sentKeys.clear()
                    if (result == null) manager.cancel(SENDING) else manager.notify(SENDING, done(context, result.first, result.second))
                }
                // Receiving.
                val getting = receiving(inc, null)
                if (getting != null) {
                    transferTotals(emptyList(), inc)?.let { getMeter.add(now, it.done) }
                    manager.notify(ReceivedNotice.ID, build(context, receiving(inc, getMeter.rate) ?: getting, receive = true))
                    receivingShown = true
                } else if (receivingShown) {
                    receivingShown = false
                    // "Received 3 files" with Open in its place, or nothing if none came through.
                    if (!ReceivedNotice.show(context)) manager.cancel(ReceivedNotice.ID)
                }
            }
            delay(1_000)
        }
    }

    @Volatile private var channelMade = false

    private fun channel(context: Context) {
        if (channelMade) return
        context.getSystemService(NotificationManager::class.java)
            ?.createNotificationChannel(NotificationChannel(CHANNEL, tr("Sending and receiving files"), NotificationManager.IMPORTANCE_LOW))
        channelMade = true
    }

    private fun open(context: Context, receive: Boolean) = PendingIntent.getActivity(context, if (receive) 7_791 else 7_792,
        Intent(context, QeftoActivity::class.java).putExtra("share", if (receive) "receive" else "send")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun build(context: Context, notice: HubTransferNotice, receive: Boolean): Notification {
        channel(context)
        val cancel = PendingIntent.getBroadcast(context, if (receive) 7_793 else 7_794,
            Intent(context, ShareActionReceiver::class.java).setAction(if (receive) ShareActionReceiver.STOP_RECEIVING else ShareActionReceiver.STOP_SENDING),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = Notification.Builder(context, CHANNEL)
            .setSmallIcon(if (receive) R.drawable.ic_download else R.drawable.ic_share)
            .setContentTitle(notice.title).setContentText(notice.text)
            .setContentIntent(open(context, receive)).setCategory(Notification.CATEGORY_PROGRESS)
            .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setProgress(100, notice.percent ?: 0, notice.percent == null)
            // The names stay off the lock screen.
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(Notification.Builder(context, CHANNEL).setSmallIcon(if (receive) R.drawable.ic_download else R.drawable.ic_share)
                .setContentTitle(if (receive) tr("Receiving files") else tr("Sending files")).build())
            .addAction(Notification.Action.Builder(null, tr("Cancel"), cancel).build())
        if (notice.sub != null) builder.setSubText(notice.sub)
        LiveUpdate.promote(builder, notice.chip)
        return builder.build()
    }

    private fun done(context: Context, title: String, text: String): Notification {
        channel(context)
        val open = open(context, receive = false)
        return Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_share)
            .setContentTitle(title).setContentText(text.ifBlank { null }).setContentIntent(open).setAutoCancel(true)
            .setCategory(Notification.CATEGORY_STATUS).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_share).setContentTitle(title).build())
            .addAction(Notification.Action.Builder(null, tr("Open"), open).build()).build()
    }
}
