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
 * What Backup says beside its cards (N-407; the cards took the place of beta96's summary and rows): Telegram's own limits
 * while something uploads, and with nothing going, when the folders were last looked at.
 */
@Composable
internal fun BackupStatus(uploading: Boolean, going: Boolean, status: CameraBackup.Status) {
    val context = LocalContext.current
    val until by dev.nostafobic.qefto.cloud.TelegramLimits.until.collectAsState()
    val slowed by dev.nostafobic.qefto.cloud.TelegramLimits.slowed.collectAsState()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(until, slowed) { while (until > System.currentTimeMillis() || dev.nostafobic.qefto.cloud.TelegramLimits.slowedNow()) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) }; now = System.currentTimeMillis() }
    // Telegram's own limits: QEFTO waits them out and goes on by itself.
    NoteUnder(if (until > now) tr("Telegram asked Qefto to slow down. Uploads continue in {}, by themselves.", num(((until - now) / 1000).let { "%d:%02d".format(java.util.Locale.ROOT, it / 60, it % 60) })) else "", StatusTone.Warning) {
        NoteUnder(if (uploading && dev.nostafobic.qefto.cloud.TelegramLimits.slowedNow(now))
            tr("Telegram is limiting this account's upload speed. It does this to accounts without Telegram Premium once they have uploaded a lot; Premium lifts it. Qefto keeps going at the speed Telegram allows.") else "", StatusTone.Warning) {
            dev.nostafobic.qefto.design.Unfold(!going, gap = 0.dp) {
                GlassPanel(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = QeftoSpace.l, vertical = QeftoSpace.m)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                        Box(Modifier.size(40.dp).background(QeftoColors.Well, CircleShape), contentAlignment = Alignment.Center) {
                            QeftoIcon(R.drawable.ic_backup, null, size = 20.dp, tint = QeftoColors.White)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                            QeftoText(tr("Automatic backup"), style = Qefto.type.headline, maxLines = 2)
                            val said = told(status.message)
                            if (status.running) Note(tr("Looking for new files"))
                            else if (said.isNotBlank()) Note(said)
                            else if (status.lastRun <= 0) Note(tr("Folder backups report here. Set them up in You › Settings › Cloud."))
                            if (!status.running && status.lastRun > 0) Note(tr("Last check {} · {} uploaded", agoText(status.lastRun), status.uploaded))
                        }
                        if (status.running) dev.nostafobic.qefto.design.PlainIconButton(R.drawable.ic_stop, tr("Stop {}", tr("Automatic backup")), { CameraBackup.stop(context) }, tint = QeftoColors.White)
                    }
                }
            }
        }
    }
}

/** A card's account, where there are several: its photo, or its first initial in the theme's ink on its well, in its ring. */
@Composable
internal fun MiniAvatar(profile: dev.nostafobic.qefto.cloud.CloudProfile?, ring: androidx.compose.ui.graphics.Color) {
    val photo = profile?.photo
    Box(Modifier.size(TRANSFER_AVATAR).accountRing(ring).clip(CircleShape).background(QeftoColors.Well), contentAlignment = Alignment.Center) {
        if (photo != null) androidx.compose.foundation.Image(remember(photo) { photo.asImageBitmap() }, null, Modifier.fillMaxSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else QeftoText(profile?.name?.trim()?.take(1)?.uppercase()?.ifBlank { null } ?: "?", style = Qefto.type.caption, color = QeftoColors.White, maxLines = 1)
    }
}

private val TRANSFER_AVATAR = 20.dp

/** The Backup tab (beta11): live progress only. Folder backup's settings are in Settings (beta25). */
@Composable
internal fun BackupPage(go: (dev.nostafobic.qefto.ui.shell.Destination) -> Unit) {
    val context = LocalContext.current
    // N-407: a card for each folder, upload, download and move, every account's (rc34, N-308).
    val cards by remember { Transfers.cloud(context) }.collectAsState(initial = remember { Transfers.cloudNow(context) })
    val status by CameraBackup.status.collectAsState()
    LaunchedEffect(Unit) { CameraBackup.loadStatus(context) }
    // rc3 (owner: "make three sections, Active, Done, Failed like the media → queue"): one view at a time, picked under
    // the title as on Queue.
    var viewName by rememberSaveable { mutableStateOf(BackupView.Active.name) }
    val view = BackupView.valueOf(viewName)
    val going = cards.filter { it.active }
    val failed = cards.filter { !it.active && it.trouble }
    val done = cards.filter { !it.active && !it.trouble }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    CardPages(cards, go) { open -> QeftoLazyPage(state = list) {
        item(key = "title") {
            LargeTitle(tr("Backup"), trailing = accountChip(), intro = if (cards.isEmpty()) PageIntro("cloud.backup", tr("What's uploading and downloading right now.")) else null)
        }
        item(key = "views") {
            // 2.0.1 part 2 (item 11): no red dot on Active any more; the top bar's progress mark shows transfers.
            dev.nostafobic.qefto.design.GlassSegmented(BackupView.entries.map { it to it.shown }, view, { viewName = it.name }, Modifier.fillMaxWidth())
        }
        when (view) {
            BackupView.Active -> {
                item(key = "status") { BackupStatus(uploading = going.any { it.kind == JobKind.Backup || it.kind == JobKind.Upload }, going = going.isNotEmpty(), status) }
                if (going.isEmpty()) item(key = "none") {
                    EmptyState(R.drawable.ic_cloud_upload, tr("Nothing uploading"), tr("Uploads and downloads show their progress here, and in a notification while Qefto is in the background."), Modifier.animateItem())
                }
                sendCards(going, open, finished = false)
            }
            BackupView.Done -> {
                if (done.isEmpty()) item(key = "none-done") {
                    EmptyState(R.drawable.ic_cloud, tr("No finished transfers"), tr("Files that went up to your cloud or came down to this phone are listed here."), Modifier.animateItem())
                } else {
                    item(key = "h-done") { GroupHead(BackupView.Done.shown, done.size) { GlassButton(tr("Clear"), { TransferActions.clear(done) }, kind = ButtonKind.Quiet) } }
                    sendCards(done, open, finished = false)
                }
            }
            BackupView.Failed -> {
                if (failed.isEmpty()) item(key = "none-failed") {
                    EmptyState(R.drawable.ic_check, tr("Nothing failed"), tr("Uploads and downloads that stopped or failed show here, to retry or clear."), Modifier.animateItem())
                } else {
                    item(key = "h-failed") { GroupHead(tr("Failed"), failed.size) {
                        if (failed.count { it.retry } > 1) GlassButton(tr("Retry all"), { failed.filter { it.retry }.forEach { TransferActions.retry(it) } }, icon = R.drawable.ic_reset, kind = ButtonKind.Quiet)
                        GlassButton(tr("Clear"), { TransferActions.clear(failed) }, kind = ButtonKind.Quiet)
                    } }
                    sendCards(failed, open, finished = false)
                }
            }
        }
    } }
}

/** Cloud → Backup's three views (rc3), as Media → Queue has them. A stopped transfer counts as failed (it can be retried). */
internal enum class BackupView(val label: String) {
    Active(msg("Active")), Done(msg("Done")), Failed(msg("Failed"));

    /** "Done" is a button's word in Bangla; a finished transfer is "Completed", as on Queue. */
    val shown: String get() = if (this == Done) trAs("Done", tr("Completed")) else tr(label)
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
