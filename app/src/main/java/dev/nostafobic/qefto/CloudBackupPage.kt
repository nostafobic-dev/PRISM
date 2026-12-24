// Cloud › Backup tab: Active · Done · Failed, the transfer cards, automatic and folder backup.
// Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.qefto

import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import dev.nostafobic.qefto.design.agoText
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.design.trAs
import dev.nostafobic.qefto.files.PhoneFiles
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import dev.nostafobic.qefto.design.ViewSwitch
import dev.nostafobic.qefto.design.tipAnchor
import dev.nostafobic.qefto.design.accountRing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.CameraBackup
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudTransfer
import dev.nostafobic.qefto.cloud.canRetry
import dev.nostafobic.qefto.cloud.clearFinished
import dev.nostafobic.qefto.cloud.named
import dev.nostafobic.qefto.cloud.retry
import dev.nostafobic.qefto.cloud.stopTransfers
import dev.nostafobic.qefto.cloud.stopOne
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.EmptyState
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDivider
import dev.nostafobic.qefto.design.GlassSegmented
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.WarningNote
import dev.nostafobic.qefto.design.NoteUnder
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.SectionTitle
import dev.nostafobic.qefto.design.SectionCard
import dev.nostafobic.qefto.design.StatusTone
import dev.nostafobic.qefto.design.ToggleRow
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.PageIntro
import dev.nostafobic.qefto.ui.shell.QeftoLazyPage
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

/**
 * The transfers' summary (beta96, owner: "the transfers show only six uploading files at a time … show them all as a
 * list"; chose grouped): how far everything moving has got, its speed and time left, Stop all, and why it may be slow
 * (Telegram's waits and its speed limit for free accounts). The rows follow it in groups (Now, Waiting, Failed, Done),
 * every file listed.
 *
 * 2.1.0 (owner after rc13: "Can you merge Transfers and Backing up cards in to only Backing up? … The cards are a little
 * big, compact and slim them"): it's also the automatic backup's card, one card where there were two: "Backing up"
 * while folder backup runs ([status]; its files not started yet, [queue], count in the bytes and the time left),
 * "Transfers" for uploads and downloads of your own, "Automatic backup" with its last check when nothing moves. Its
 * padding is 12 dp top and bottom (16 at the sides) and its lines 8 dp apart, as on [TransferCard].
 */
@Composable
internal fun TransfersSummary(list: List<CloudTransfer>, status: CameraBackup.Status = CameraBackup.Status(),
    queue: List<CameraBackup.Queued> = emptyList()) {
    val context = LocalContext.current
    val until by dev.nostafobic.qefto.cloud.TelegramLimits.until.collectAsState()
    val slowed by dev.nostafobic.qefto.cloud.TelegramLimits.slowed.collectAsState()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(until, slowed) { while (until > System.currentTimeMillis() || dev.nostafobic.qefto.cloud.TelegramLimits.slowedNow()) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) }; now = System.currentTimeMillis() }
    val active = list.filter { it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running }
    val counted = list.filter { it.state != CloudTransfer.State.Failed && it.total > 0 }
    val size = counted.sumOf { it.total } + queue.sumOf { it.size }
    val done = counted.sumOf { if (it.state == CloudTransfer.State.Done) it.total else it.done.coerceAtMost(it.total) }
    val finished = list.count { it.state == CloudTransfer.State.Done }
    val backingUp = status.running || queue.isNotEmpty()
    val moving = backingUp || active.isNotEmpty()
    GlassPanel(spacing = QeftoSpace.s, contentPadding = SLIM_CARD) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
            Box(Modifier.size(BACKUP_MARK).glass(CircleShape, GlassStyle.Tinted), contentAlignment = Alignment.Center) {
                QeftoIcon(R.drawable.ic_backup, null, size = 20.dp, tint = if (moving) QeftoColors.Success else QeftoColors.Silver)
            }
            Column(Modifier.weight(1f)) {
                // 2.1.1: on two lines, a little smaller if a word needs it, where "Stop all" leaves it too little room.
                val title = when { backingUp -> tr("Backing up"); active.isNotEmpty() -> tr("Transfers"); else -> tr("Automatic backup") }
                androidx.compose.foundation.layout.BoxWithConstraints {
                    QeftoText(title, style = dev.nostafobic.qefto.design.fitted(title.split(' '), Qefto.type.headline, maxWidth), maxLines = 2)
                }
                Note(when {
                    backingUp -> tr("{} uploaded · {} to go", status.uploaded, queue.size)
                    active.isNotEmpty() -> tr("{} of {} done", finished, list.size)
                    else -> told(status.message).ifBlank { tr("Folder backups report here. Set them up in You › Settings › Cloud.") }
                })
            }
            // rc34 (N-308): every account's; the folder backup's pass stops with them.
            // 376: it comes and goes with them, and the bar gives way to the last check in its place.
            val still = dev.nostafobic.qefto.design.rememberReducedMotion()
            androidx.compose.animation.AnimatedVisibility(moving, label = "Stop all",
                enter = if (still) androidx.compose.animation.EnterTransition.None else fadeIn(tween(200, delayMillis = 60)) + expandHorizontally(tween(220), expandFrom = Alignment.End),
                exit = if (still) androidx.compose.animation.ExitTransition.None else fadeOut(tween(120)) + shrinkHorizontally(tween(200), shrinkTowards = Alignment.End)) {
                GlassButton(tr("Stop all"), {
                    Cloud.live().forEach { it.stopTransfers() }
                    if (backingUp) CameraBackup.stop(context)
                }, kind = ButtonKind.Danger)
            }
        }
        NoteUnder(if ((backingUp || active.any { it.upload }) && dev.nostafobic.qefto.cloud.TelegramLimits.slowedNow(now))
            tr("Telegram is limiting this account's upload speed. It does this to accounts without Telegram Premium once they have uploaded a lot; Premium lifts it. Qefto keeps going at the speed Telegram allows.") else "", StatusTone.Warning, QeftoSpace.s) {
            // Telegram's own limits: QEFTO waits them out and goes on by itself.
            NoteUnder(if (until > now) tr("Telegram asked Qefto to slow down. Uploads continue in {}, by themselves.", num(((until - now) / 1000).let { "%d:%02d".format(java.util.Locale.ROOT, it / 60, it % 60) })) else "", StatusTone.Warning, QeftoSpace.s) {
                ViewSwitch(when { moving -> 0; status.lastRun > 0 -> 1; else -> 2 }, label = "Backup now") { stage -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                if (stage == 0) {
                    GlassProgress(if (size > 0) (done.toFloat() / size).coerceIn(0f, 1f) else null)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                        Note(if (size > 0) tr("{} of {}", num(Formatter.formatShortFileSize(context, done)), num(Formatter.formatShortFileSize(context, size))) else "",
                            modifier = Modifier.weight(1f))
                        dev.nostafobic.qefto.design.TransferRateNote("all", done, size)
                    }
                } else if (stage == 1) Note(tr("Last check {} · {} uploaded", agoText(status.lastRun), status.uploaded))
                } }
            }
        }
    }
}

/** 2.1.0 (owner after rc13: slimmer cards): Backup's cards, 12 dp top and bottom, 16 dp at the sides. */
private val SLIM_CARD = androidx.compose.foundation.layout.PaddingValues(horizontal = QeftoSpace.l, vertical = QeftoSpace.m)

/** The backup mark's well on [TransfersSummary] (was 44 dp on the automatic backup's own card). */
private val BACKUP_MARK = 36.dp

/**
 * 2.1.0 (owner after rc13): a file of the folder backup not started yet ([CameraBackup.queue]), on a line like a
 * waiting transfer's, with its own Stop: the pass passes it over this time ([CameraBackup.skip]).
 */
@Composable
internal fun QueuedLine(q: CameraBackup.Queued, modifier: Modifier = Modifier, showAccount: Boolean = false) {
    val context = LocalContext.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
        if (showAccount) {
            val owner = remember(q.account) { Cloud.of(context, q.account) }
            val profile by owner.profile.collectAsState()
            Box(Modifier.semantics(mergeDescendants = true) { contentDescription = profile?.at() ?: owner.named }) {
                MiniAvatar(profile, accountColour(owner.accountId))
            }
        }
        QeftoIcon(R.drawable.ic_cloud_upload, null, size = 16.dp, tint = QeftoColors.Muted)
        QeftoText(q.name, Modifier.weight(1f), style = Qefto.type.body, maxLines = 1)
        QeftoText(if (q.size > 0) num(Formatter.formatShortFileSize(context, q.size)) else tr("Waiting"), style = Qefto.type.caption, color = QeftoColors.Muted)
        dev.nostafobic.qefto.design.PlainIconButton(R.drawable.ic_stop, tr("Stop {}", q.name), { CameraBackup.skip(q.key) }, tint = QeftoColors.Fault)
    }
}

/** One transfer as a card: name, state, and while it runs its progress, speed and time left (beta96: shown for every file). */
@Composable
internal fun TransferCard(t: CloudTransfer, stop: (() -> Unit)? = null, owner: Cloud? = null) {
    // 2.1.0 (owner after rc13): slimmer, as the summary.
    GlassPanel(spacing = QeftoSpace.s, contentPadding = SLIM_CARD) {
        // 373: the bar folds away as the file is done, and why one failed unfolds.
        NoteUnder(if (t.state == CloudTransfer.State.Failed) told(t.error) else "", gap = QeftoSpace.s) {
            dev.nostafobic.qefto.design.Unfold(t.state == CloudTransfer.State.Running, QeftoSpace.s, above = { TransferLine(t, stop = stop, owner = owner) }) {
                GlassProgress(t.fraction)
                dev.nostafobic.qefto.design.TransferRateNote(t.id, t.done, t.total)
            }
        }
        if (t.error == Cloud.SKIPPED) Note(tr("Already in this folder, so it wasn't uploaded again."))
        else if (t.state == CloudTransfer.State.Done && t.error.isNotBlank()) Note(told(t.error))
    }
}

/**
 * One transfer on a line: which way, its name, and its state or size. rc26 (owner: "there is no individual stop
 * uploading button in the backup section"): a waiting or running one has its own Stop at the end ([stop]).
 */
@Composable
internal fun TransferLine(t: CloudTransfer, modifier: Modifier = Modifier, stop: (() -> Unit)? = null, owner: Cloud? = null) {
    val context = LocalContext.current
    val active = t.state == CloudTransfer.State.Waiting || t.state == CloudTransfer.State.Running
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
        // rc34 (N-308): with two or more accounts, whose transfer it is (and where a move or copy goes).
        if (owner != null) TransferAccounts(owner, t)
        QeftoIcon(if (t.upload) R.drawable.ic_cloud_upload else R.drawable.ic_download, null, size = 16.dp, tint = QeftoColors.Muted)
        QeftoText(t.name, Modifier.weight(1f), style = Qefto.type.body, maxLines = 1)
        QeftoText(when (t.state) {
            CloudTransfer.State.Waiting -> if (t.total > 0) num(Formatter.formatShortFileSize(context, t.total)) else tr("Waiting")
            CloudTransfer.State.Running -> t.fraction?.let { tr("{}%", (it * 100).toInt()) } ?: "…"
            CloudTransfer.State.Done -> if (t.error == Cloud.SKIPPED || t.error.isNotBlank()) tr("Skipped") else BackupView.Done.shown
            CloudTransfer.State.Failed -> tr("Failed")
        }, style = Qefto.type.caption, color = when (t.state) {
            CloudTransfer.State.Done -> QeftoColors.Success
            CloudTransfer.State.Failed -> QeftoColors.Fault
            else -> QeftoColors.Muted
        })
        if (stop != null && active) dev.nostafobic.qefto.design.PlainIconButton(R.drawable.ic_stop, tr("Stop {}", t.name), stop, tint = QeftoColors.Fault)
    }
}

/**
 * rc34 (N-308): a transfer's account on its row, as its photo in its colour; a file moving or copying to another
 * account shows that one's photo after an arrow. TalkBack reads the accounts' names.
 */
@Composable
private fun TransferAccounts(owner: Cloud, t: CloudTransfer) {
    val context = LocalContext.current
    val accounts = rememberAccounts()
    val from by owner.profile.collectAsState()
    val target = remember(t.toAccount, accounts) { t.toAccount.takeIf { it.isNotEmpty() && it in accounts }?.let { Cloud.of(context, it) } }
    val toProfile = target?.profile?.collectAsState()?.value
    val words = (from?.at() ?: owner.named).let { by -> if (target == null) by else tr("{} to {}", by, toProfile?.at() ?: target.named) }
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = words }, verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
        MiniAvatar(from, accountColour(owner.accountId))
        if (target != null) {
            QeftoIcon(R.drawable.ic_chevron, null, size = 12.dp, tint = QeftoColors.Muted)
            MiniAvatar(toProfile, accountColour(target.accountId))
        }
    }
}

/** A transfer row's account: its photo, or its first initial in the theme's ink on its well, in its ring (24 dp). */
@Composable
private fun MiniAvatar(profile: dev.nostafobic.qefto.cloud.CloudProfile?, ring: androidx.compose.ui.graphics.Color) {
    val photo = profile?.photo
    Box(Modifier.size(TRANSFER_AVATAR).accountRing(ring).clip(CircleShape).background(QeftoColors.Well), contentAlignment = Alignment.Center) {
        if (photo != null) androidx.compose.foundation.Image(remember(photo) { photo.asImageBitmap() }, null, Modifier.fillMaxSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else QeftoText(profile?.name?.trim()?.take(1)?.uppercase()?.ifBlank { null } ?: "?", style = Qefto.type.caption, color = QeftoColors.White, maxLines = 1)
    }
}

private val TRANSFER_AVATAR = 24.dp

/** A group's heading in Backup's list: its name and count, and an action. */
@Composable
internal fun TransferGroupTitle(title: String, count: Int, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = QeftoSpace.s), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
        QeftoText(title, style = Qefto.type.headline)
        QeftoText(num("$count"), Modifier.weight(1f), style = Qefto.type.label, color = QeftoColors.Muted)
        action?.invoke()
    }
}

/** The Backup tab (beta11): live progress only. Folder backup's settings are in Settings (beta25). */
@Composable
internal fun BackupPage(cloud: Cloud) {
    val context = LocalContext.current
    // rc34 (N-308 Part C): every account's transfers in one list; with two or more accounts each row shows its account,
    // and Stop, Retry and Clear go to the account each row belongs to.
    val owned by remember { Cloud.ownedTransfers(context) }.collectAsState(initial = remember { Cloud.ownedTransfersNow(context) })
    val accounts = rememberAccounts()
    val owners = remember(owned) { owned.associate { (c, t) -> t to c } }
    fun ownerOf(t: CloudTransfer) = owners[t] ?: cloud
    val shownOwner: (CloudTransfer) -> Cloud? = { t -> if (accounts.size > 1) ownerOf(t) else null }
    val transfers = remember(owned) { owned.map { it.second } }
    fun key(t: CloudTransfer) = "t-" + ownerOf(t).accountId + "-" + t.id
    val status by CameraBackup.status.collectAsState()
    // 2.1.0 (owner after rc13): the folder backup's files not started yet, listed under Waiting with their own Stop.
    val queue by CameraBackup.queue.collectAsState()
    LaunchedEffect(Unit) { CameraBackup.loadStatus(context) }
    // rc3 (owner: "make three sections, Active, Done, Failed like the media → queue"): one view at a time, picked under
    // the title as on Queue. Active has the automatic backup, the transfers' summary, Now and Waiting; Done and Failed
    // their own lists, with Clear (and Retry all on Failed).
    var viewName by rememberSaveable { mutableStateOf(BackupView.Active.name) }
    val view = BackupView.valueOf(viewName)
    val byState = remember(transfers) { transfers.groupBy { it.state } }
    val running = byState[CloudTransfer.State.Running].orEmpty()
    val waiting = byState[CloudTransfer.State.Waiting].orEmpty()
    val failed = byState[CloudTransfer.State.Failed].orEmpty().asReversed()
    val done = byState[CloudTransfer.State.Done].orEmpty().asReversed()
    QeftoLazyPage {
        item(key = "title") {
            val quiet = transfers.isEmpty() && queue.isEmpty()
            LargeTitle(tr("Backup"), if (quiet) null else tr("{} active · {} done · {} failed", running.size + waiting.size + queue.size, done.size, failed.size),
                trailing = accountChip(), intro = if (quiet) PageIntro("cloud.backup", tr("What's uploading and downloading right now.")) else null)
        }
        item(key = "views") {
            // 2.0.1 part 2 (item 11): no red dot on Active any more; the top bar's progress mark shows transfers.
            dev.nostafobic.qefto.design.GlassSegmented(BackupView.entries.map { it to it.shown }, view, { viewName = it.name }, Modifier.fillMaxWidth())
        }
        when (view) {
            BackupView.Active -> {
                // 2.1.0 (owner after rc13): one card, Backing up (it was the automatic backup's card and the transfers' two).
                item(key = "summary") { TransfersSummary(transfers, status, queue) }
                if (running.isEmpty() && waiting.isEmpty() && queue.isEmpty()) item(key = "none") {
                    EmptyState(R.drawable.ic_cloud_upload, tr("Nothing uploading"), tr("Uploads and downloads show their progress here, and in a notification while Qefto is in the background."), Modifier.animateItem())
                } else {
                    if (running.isNotEmpty()) {
                        item(key = "h-now") { Box(Modifier.animateItem()) { TransferGroupTitle(tr("Now"), running.size) } }
                        items(running, key = ::key) { t -> Box(Modifier.animateItem()) { TransferCard(t, stop = { ownerOf(t).stopOne(t.id) }, owner = shownOwner(t)) } }
                    }
                    if (waiting.isNotEmpty() || queue.isNotEmpty()) {
                        item(key = "h-waiting") { Box(Modifier.animateItem()) { TransferGroupTitle(tr("Waiting"), waiting.size + queue.size) } }
                        items(waiting, key = ::key) { t -> TransferLine(t, Modifier.animateItem().padding(horizontal = QeftoSpace.s), stop = { ownerOf(t).stopOne(t.id) }, owner = shownOwner(t)) }
                        // Every file the folder backup still has to send, each with its own Stop.
                        items(queue, key = { "q-" + it.account + "-" + it.key }) { q ->
                            QueuedLine(q, Modifier.animateItem().padding(horizontal = QeftoSpace.s), showAccount = accounts.size > 1)
                        }
                    }
                }
            }
            BackupView.Done -> {
                if (done.isEmpty()) item(key = "none-done") {
                    EmptyState(R.drawable.ic_cloud, tr("No finished transfers"), tr("Files that went up to your cloud or came down to this phone are listed here."), Modifier.animateItem())
                } else {
                    item(key = "h-done") {
                        TransferGroupTitle(BackupView.Done.shown, done.size, action = {
                            GlassButton(tr("Clear"), { Cloud.live().forEach { it.clearFinished(CloudTransfer.State.Done) } }, icon = R.drawable.ic_clean, kind = ButtonKind.Secondary)
                        })
                    }
                    items(done, key = ::key) { t -> TransferLine(t, Modifier.animateItem().padding(horizontal = QeftoSpace.s, vertical = QeftoSpace.xs), owner = shownOwner(t)) }
                }
            }
            BackupView.Failed -> {
                if (failed.isEmpty()) item(key = "none-failed") {
                    EmptyState(R.drawable.ic_check, tr("Nothing failed"), tr("Uploads and downloads that stopped or failed show here, to retry or clear."), Modifier.animateItem())
                } else {
                    item(key = "h-failed") {
                        TransferGroupTitle(tr("Failed"), failed.size, action = {
                            if (failed.any { ownerOf(it).canRetry(it.id) })
                                GlassButton(tr("Retry all"), { failed.groupBy(::ownerOf).forEach { (c, rows) -> c.retry(rows.map { it.id }) } }, icon = R.drawable.ic_reset, kind = ButtonKind.Secondary)
                            GlassButton(tr("Clear"), { Cloud.live().forEach { it.clearFinished(CloudTransfer.State.Failed) } }, icon = R.drawable.ic_clean, kind = ButtonKind.Quiet)
                        })
                    }
                    items(failed, key = ::key) { t -> Box(Modifier.animateItem()) { TransferCard(t, owner = shownOwner(t)) } }
                }
            }
        }
    }
}

/** Cloud → Backup's three views (rc3), as Media → Queue has them. A stopped transfer counts as failed (it can be retried). */
internal enum class BackupView(val label: String) {
    Active(msg("Active")), Done(msg("Done")), Failed(msg("Failed"));

    /** "Done" is a button's word in Bangla; a finished transfer is "Completed", as on Queue. */
    val shown: String get() = if (this == Done) trAs("Done", tr("Completed")) else tr(label)

    fun matches(t: CloudTransfer) = when (this) {
        Active -> t.state == CloudTransfer.State.Running || t.state == CloudTransfer.State.Waiting
        Done -> t.state == CloudTransfer.State.Done
        Failed -> t.state == CloudTransfer.State.Failed
    }
}

/**
 * Folder backup (beta25: it replaces the camera-roll backup). Like Google Photos' device folders: pick folders on the
 * phone, suggested ones first, and QEFTO keeps each in your cloud as it is, subfolders included, at the top of the cloud (beta43).
 * New files go up by themselves (when files change, and every few hours), each only once.
 */
@Composable
internal fun FolderBackupPanel(addFolder: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var settings by remember { mutableStateOf(CameraBackup.settings(context)) }
    val status by CameraBackup.status.collectAsState()
    // 2.0.1 (owner: after allowing All files access it still asked for it until the tab changed): access and the
    // background check are read again on coming back to QEFTO and on each pull to refresh.
    val round = dev.nostafobic.qefto.design.refreshRound()
    LaunchedEffect(round) { CameraBackup.loadStatus(context); if (round > 0) settings = CameraBackup.settings(context) }
    var granted by remember { mutableStateOf(PhoneFiles.granted) }
    val suggestions = remember(round) { CameraBackup.suggestions() }
    // rc13 (owner: folders weren't backed up by themselves): a phone that limits QEFTO's battery use pauses the automatic
    // backup in the background, so the panel says so and opens the background guide. Checked again on coming back.
    var unrestricted by remember { mutableStateOf(BackgroundSteps.unrestricted(context)) }
    var guide by remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleResumeEffect(round) {
        unrestricted = BackgroundSteps.unrestricted(context)
        granted = PhoneFiles.granted
        onPauseOrDispose {}
    }
    fun update(next: CameraBackup.Settings) { settings = next; CameraBackup.save(context, next) }
    // rc34 (N-308): one list for the phone; a folder turned on goes to the account on screen, and its chip changes that.
    val accounts = rememberAccounts()
    val onScreen = rememberShownCloud()
    var choosing by remember { mutableStateOf<String?>(null) }
    fun toggle(path: String, on: Boolean) {
        // 2.0.1 part 5b: the first folder turned on gets the "Backup is on" tip, once (Tips.moments).
        if (on && !settings.active) Tips.say(context, "backupOn")
        update(if (on) settings.withFolder(path, onScreen.accountId) else settings.withoutFolder(path))
        if (on) { CameraBackup.runNow(context); java.io.File(path).name.let { toast.show(if (accounts.size > 1) tr("{} will be backed up to {}", it, onScreen.named) else tr("{} will be backed up", it)) } }
    }
    SectionCard(tr("Folder backup"), Modifier.tipAnchor("cloud.backup", dev.nostafobic.qefto.design.sectionShape()), detail = settings.folders.size.let { if (it == 0) tr("Off") else if (it == 1) tr("1 folder") else tr("{} folders", it) }, icon = R.drawable.ic_backup) {
        dev.nostafobic.qefto.design.Unfold(settings.folders.isNotEmpty(), above = {
            Note(if (accounts.size > 1) tr("Pick folders on this phone and the account each goes to. Qefto keeps each one in that account's cloud as it is, with its subfolders, encrypted. New files go up by themselves, each only once, to one account.")
                else tr("Pick folders on this phone. Qefto keeps each one in your cloud as it is, with its subfolders, encrypted. New files go up by themselves, each only once."))
        }) {
            BackupStatus(status)
            if (!unrestricted) {
                WarningNote(tr("This phone limits Qefto in the background, so new files may wait until you open Qefto."))
                GlassButton(tr("Let Qefto run in the background"), { guide = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_battery,
                    kind = ButtonKind.Secondary)
            }
        }
        if (guide) BackgroundGuide { guide = false; unrestricted = BackgroundSteps.unrestricted(context) }
        if (!granted) {
            WarningNote(tr("Folder backup needs \"All files access\" for Qefto."))
            GlassButton(tr("Allow all files access"), {
                runCatching {
                    context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }, Modifier.fillMaxWidth(), icon = R.drawable.ic_shield, kind = ButtonKind.Primary)
        }
        // Suggested folders first, then any others already chosen.
        val shown = (suggestions.map { it.path } + settings.folders).distinct()
        shown.forEach { path ->
            val file = java.io.File(path)
            val on = path in settings.folders
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).glass(CircleShape, GlassStyle.Tinted), contentAlignment = Alignment.Center) {
                    QeftoIcon(if (path.contains("DCIM")) R.drawable.ic_photo else R.drawable.ic_folder, null, size = 20.dp, tint = QeftoColors.Silver)
                }
                val account = if (on && accounts.size > 1) settings.accountOf(path, accounts) else null
                Column(Modifier.weight(1f)) {
                    QeftoText(file.name, style = Qefto.type.headline, maxLines = 1)
                    Note(path.removePrefix(dev.nostafobic.qefto.files.PhoneFiles.root.path).trimStart('/').ifBlank { tr("Internal storage") })
                    // rc34: turned on in another account: says which.
                    if (account != null && account != onScreen.accountId) {
                        val to = remember(account) { Cloud.of(context, account) }
                        val profile by to.profile.collectAsState()
                        Note(tr("Backed up to {}", profile?.at() ?: to.named), QeftoColors.Cyan)
                    }
                }
                if (account != null) AccountChipOf(account, tr("{} goes to {}. Choose the account", file.name, Cloud.of(context, account).named), { choosing = path })
                // 2.1.0 (371): its place is kept while the folder is off, so turning it on makes the row no taller.
                else if (accounts.size > 1) Spacer(Modifier.size(dev.nostafobic.qefto.design.MinTouch))
                if (granted) dev.nostafobic.qefto.design.GlassToggle(on, { toggle(path, it) })
            }
        }
        choosing?.let { path ->
            AccountPickSheet(tr("Back up {} to", java.io.File(path).name), settings.accountOf(path, accounts),
                tr("Files already backed up stay where they are. New files go to the account you pick, unless one of your accounts already has them."),
                dismiss = { choosing = null }) { id ->
                if (id != settings.accountOf(path, accounts)) {
                    update(settings.withFolder(path, id)); CameraBackup.runNow(context)
                    toast.show(tr("{} now goes to {}", java.io.File(path).name, Cloud.of(context, id).named))
                }
            }
        }
        dev.nostafobic.qefto.design.Unfold(settings.folders.isNotEmpty(), above = {
            GlassButton(tr("Add another folder"), addFolder, Modifier.fillMaxWidth(), icon = R.drawable.ic_folder_add, enabled = granted)
        }) {
            GlassDivider()
            ToggleRow(tr("Wi-Fi only"), tr("Don't use mobile data."), settings.wifiOnly, { update(settings.copy(wifiOnly = it)) })
            ToggleRow(tr("Only while charging"), null, settings.charging, { update(settings.copy(charging = it)) })
            val fly = dev.nostafobic.qefto.design.LocalFlyFx.current
            val scope = rememberCoroutineScope()
            // beta91 (owner: it said "Backing up your folders" even with nothing to back up): it says it's checking, then
            // what the run found: how many new files are going up, or that there's nothing new.
            GlassButton(tr("Back up now"), {
                val asked = System.currentTimeMillis()
                CameraBackup.runNow(context)
                toast.show(if (settings.wifiOnly) tr("Checking for new files (on Wi-Fi)…") else tr("Checking for new files…"))
                scope.launch {
                    val found = kotlinx.coroutines.withTimeoutOrNull(120_000) {
                        // The first report of the run that just started.
                        CameraBackup.status.first { it.lastRun >= asked && (it.running || it.message.isNotBlank()) }
                    } ?: return@launch
                    when {
                        found.running && found.waiting + found.uploaded > 0 -> {
                            val n = found.waiting + found.uploaded
                            fly.fly(R.drawable.ic_cloud_upload, "tab:cloud-backup")
                            toast.show(if (n == 1) tr("Backing up 1 new file") else tr("Backing up {} new files", n))
                        }
                        found.uploaded == 0 && found.waiting <= 0 -> toast.show(tr("Nothing new to back up. Everything is in your cloud."))
                        else -> toast.show(told(found.message))
                    }
                }
            }, Modifier.fillMaxWidth(), icon = R.drawable.ic_cloud_upload)
        }
    }
}

/**
 * How the folder backup is doing, always as tall: what it does now, and under it when it last checked, or the moving bar
 * while it runs. 2.1.0 (371; the owner: the page shakes as a folder is turned on): it was one text that went from one
 * line to two and back as a check started, ran and ended, and the bar came on top of that. The first line keeps room for
 * the longest thing a check says on its way ([passes]), at any text size; a longer one (paused, signed out) takes more.
 */
@Composable
internal fun BackupStatus(status: CameraBackup.Status) {
    // Not seen and not read out: they only hold the room.
    val room = Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics {}
    val passes = listOf(tr("Starting when Wi-Fi is available…"), tr("Backing up · {} left", 9999), tr("Everything is backed up."))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
        Box(Modifier.fillMaxWidth()) {
            passes.forEach { Note(it, modifier = room) }
            Note(when {
                status.running -> tr("Backing up · {} left", status.waiting)
                status.message.isNotBlank() -> told(status.message)
                status.lastRun > 0 -> tr("Folder backup is on.")
                else -> tr("Waiting for the first check.")
            }, if (status.running) QeftoColors.Cyan else QeftoColors.Muted)
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            val checked = if (status.lastRun > 0) tr("Checked {}", agoText(status.lastRun)) else tr("Not checked yet")
            Note(checked, modifier = if (status.running) room else Modifier)
            if (status.running) GlassProgress(null)
        }
    }
}
