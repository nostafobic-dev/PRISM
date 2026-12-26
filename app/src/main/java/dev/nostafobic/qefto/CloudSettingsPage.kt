// Settings › Cloud: folder list, Tidy now, sign out, start over, Free up space / Bring back.
// Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.qefto

import android.text.format.DateUtils
import android.text.format.Formatter
import dev.nostafobic.qefto.design.agoText
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.files.PhoneFiles
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.CameraBackup
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudNode
import dev.nostafobic.qefto.cloud.deletePhoneBackups
import dev.nostafobic.qefto.cloud.refresh
import dev.nostafobic.qefto.design.tipAnchor
import dev.nostafobic.qefto.design.ToggleRow
import dev.nostafobic.qefto.cloud.forgetCloudKey
import dev.nostafobic.qefto.cloud.forgetSafeKey
import dev.nostafobic.qefto.cloud.knownIndex
import dev.nostafobic.qefto.cloud.loadTidy
import dev.nostafobic.qefto.cloud.tidyLog
import dev.nostafobic.qefto.cloud.trimTelegramCache
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.SectionTitle
import dev.nostafobic.qefto.design.SectionCard
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.PageIntro
import dev.nostafobic.qefto.ui.shell.QeftoPage
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

/**
 * The Cloud side's settings: the account, how this phone unlocks the cloud and the Safe, and signing out. rc33
 * (N-305 Part B): the account card's switch button, Add account at the bottom ([adding] shows the new account's
 * sign-in on the Files tab).
 */
@Composable
internal fun CloudSettingsPage(cloud: Cloud, adding: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    // beta78: choosing a backup folder is a page of its own, sliding in over the settings.
    var choosing by rememberSaveable { mutableStateOf(false) }
    dev.nostafobic.qefto.design.PageSwitch(choosing, label = "Backup folder page", forward = { _, to -> to }) { open ->
        // N-367: a page of its own, without the Settings page's switch under its title.
        if (open) dev.nostafobic.qefto.ui.shell.InnerPage { BackupFolderPage(close = { choosing = false }) { folder ->
            choosing = false
            val now = CameraBackup.settings(context)
            // rc34 (N-308): to the account on screen.
            CameraBackup.save(context, now.withFolder(folder.path, cloud.accountId))
            CameraBackup.runNow(context)
            toast.show(tr("{} will be backed up", folder.name.ifBlank { tr("Internal storage") }))
        } } else {
            // 2.0.1 (owner: pulling down here refreshed nothing): the page refreshes, fades back in, and its panels read
            // permissions, backup status and space again.
            dev.nostafobic.qefto.design.PullToRefresh({ cloud.refresh() }) { CloudSettingsContent(cloud, adding) { choosing = true } }
        }
    }
}

/**
 * beta96 (owner, item 14): Free up space (phone files whose exact copy is in the cloud leave the phone), Bring back
 * (they come back where they were) and deleting this phone's backups from the cloud (folder backup turns off with it).
 */
@Composable
internal fun PhoneSpacePanel(cloud: Cloud) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    val fly = dev.nostafobic.qefto.design.LocalFlyFx.current
    // 2.0.1 (owner: All files access still said "needed" after allowing it): read again on coming back and on a refresh.
    var granted by remember { mutableStateOf(dev.nostafobic.qefto.files.PhoneFiles.granted) }
    val round = dev.nostafobic.qefto.design.refreshRound()
    androidx.lifecycle.compose.LifecycleResumeEffect(round) { granted = dev.nostafobic.qefto.files.PhoneFiles.granted; onPauseOrDispose {} }
    // rc34 (N-308 Part C): Free up space and Bring back look in every account on this phone.
    val accounts = rememberAccounts()
    val many = accounts.size > 1
    fun freedAll() = accounts.flatMap { dev.nostafobic.qefto.cloud.PhoneSpace.freed(context, dev.nostafobic.qefto.cloud.AccountPlace(it)) }
    var freed by remember(accounts, round) { mutableStateOf(freedAll()) }
    var checking by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var found by remember { mutableStateOf<FreeUp?>(null) }
    var bringing by remember { mutableStateOf(false) }
    var mine by remember { mutableStateOf<List<CloudNode>?>(null) }
    var looking by remember { mutableStateOf(false) }
    fun size(bytes: Long) = num(Formatter.formatShortFileSize(context, bytes))
    SectionCard(tr("Space on this phone"), detail = if (freed.isEmpty()) null else size(freed.sumOf { it.size }).let { if (freed.size == 1) tr("1 file freed · {}", it) else tr("{} files freed · {}", freed.size, it) }, icon = R.drawable.ic_storage) {
        // 373: what it's checking folds in and out, and keeps what it last said meanwhile, so the buttons move along with it.
        val said = dev.nostafobic.qefto.design.rememberLast(checking)
        dev.nostafobic.qefto.design.Unfold(checking != null, above = {
            Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                Note(if (many) tr("Free up space deletes files on this phone that have an exact copy in any of your accounts' clouds (checked by their content, not their name). The clouds keep them, and Bring back downloads them to where they were.")
                    else tr("Free up space deletes files on this phone that have an exact copy in your cloud (checked by their content, not their name). Your cloud keeps them, and Bring back downloads them to where they were."))
                if (!granted) Note(tr("It needs All files access: open the Files side once to allow it."))
            }
        }) {
            val (n, of) = said ?: (0 to 0)
            Note(if (of == 0) tr("Looking through this phone…") else tr("Checking {} of {} files…", n, of))
            GlassProgress(if (of > 0) n.toFloat() / of else null)
        }
        dev.nostafobic.qefto.design.ButtonRow {
            GlassButton(tr("Free up space"), {
                if (!many && cloud.engine == null) return@GlassButton
                // 2.0.1 part 5: its tip has done its job.
                Tips.used(context, "freeUp")
                scope.launch {
                    checking = 0 to 0
                    // Each account's list: the open one, or the one saved here while it sleeps.
                    val indexes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        accounts.mapNotNull { id -> dev.nostafobic.qefto.cloud.Cloud.of(context, id).knownIndex()?.let { id to it } }
                    }
                    val list = runCatching { dev.nostafobic.qefto.cloud.PhoneSpace.copiesIn(indexes, dev.nostafobic.qefto.files.PhoneFiles.root) { n, of -> checking = n to of } }.getOrElse { e ->
                        // 2.2.1: a check that broke off said "Nothing to free".
                        checking = null
                        if (e !is kotlinx.coroutines.CancellationException) toast.show(tr("Couldn't check the files. Try again."), error = true)
                        return@launch
                    }
                    checking = null
                    if (list.isEmpty()) toast.show(if (many) tr("Nothing to free: no file on this phone has a copy in your accounts' clouds") else tr("Nothing to free: no file on this phone has a copy in your cloud")) else found = FreeUp(list)
                }
            }, Modifier.weight(1f).tipAnchor("cloud.freeUp", dev.nostafobic.qefto.design.ButtonSize.Regular.shape(wide = true)), icon = R.drawable.ic_clean, kind = ButtonKind.Primary, enabled = granted && checking == null && (many || cloud.engine != null))
            if (freed.isNotEmpty()) GlassButton(tr("Bring back"), { bringing = true }, Modifier.weight(1f), icon = R.drawable.ic_download, kind = ButtonKind.Secondary)
        }
        GlassButton(if (looking) tr("Looking…") else tr("Delete this phone's backups"), {
            val engine = cloud.engine ?: return@GlassButton
            scope.launch {
                looking = true
                val list = runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { dev.nostafobic.qefto.cloud.PhoneSpace.phoneBackups(context, cloud.place, engine.index) } }.getOrElse { e ->
                    looking = false
                    if (e !is kotlinx.coroutines.CancellationException) toast.show(tr("Couldn't check the files. Try again."), error = true)
                    return@launch
                }
                looking = false
                if (list.isEmpty()) toast.show(tr("No backups from this phone in your cloud")) else mine = list
            }
        }, Modifier.fillMaxWidth(), icon = R.drawable.ic_trash, kind = ButtonKind.Danger, enabled = !looking && cloud.engine != null)
    }
    found?.let { free ->
        FreeUpSheet(free, many, close = { found = null }) { chosen ->
            found = null
            scope.launch {
                // Each file is remembered with the account whose cloud has it, for Bring back.
                val removed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    chosen.groupBy({ it.first }, { it.second }).flatMap { (id, copies) ->
                        dev.nostafobic.qefto.cloud.PhoneSpace.free(context, if (id.isEmpty()) cloud.place else dev.nostafobic.qefto.cloud.AccountPlace(id), copies)
                    }
                }
                freed = freedAll()
                dev.nostafobic.qefto.design.QeftoHaptics.confirm(view)
                toast.show(tr("Freed {}", size(removed.sumOf { it.size })) + " · " + if (removed.size == 1) tr("1 file") else tr("{} files", removed.size), error = removed.size < chosen.size)
            }
        }
    }
    if (bringing) GlassDialog({ bringing = false }, tr("Bring back {}?", size(freed.sumOf { it.size })), actions = {
        GlassButton(tr("Cancel"), { bringing = false }, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(tr("Bring back"), {
            bringing = false
            fly.fly(R.drawable.ic_download, "tab:cloud-backup")
            dev.nostafobic.qefto.cloud.bringBackEverywhere(context) { n, waiting ->
                freed = freedAll()
                toast.show((if (n == 1) tr("1 file is back on this phone") else tr("{} files are back on this phone", n)) + if (waiting.isEmpty()) ""
                    else tr(". {} couldn't be opened; open it to bring the rest back", waiting.reduce { a, b -> tr("{} and {}", a, b) }),
                    error = waiting.isNotEmpty())
            }
        }, kind = ButtonKind.Primary)
    }) {
        Note(when {
            freed.size == 1 -> if (many) tr("The file Free up space removed is downloaded from your accounts' clouds to where it was. Its progress shows on Backup.")
                else tr("The file Free up space removed is downloaded from your cloud to where it was. Its progress shows on Backup.")
            many -> tr("{} files Free up space removed are downloaded from your accounts' clouds to where they were. Their progress shows on Backup.", freed.size)
            else -> tr("{} files Free up space removed are downloaded from your cloud to where they were. Their progress shows on Backup.", freed.size)
        })
    }
    mine?.let { list ->
        GlassDialog({ mine = null }, tr("Delete this phone's backups?"), actions = {
            GlassButton(tr("Cancel"), { mine = null }, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
            GlassButton(tr("Delete {}", list.size), {
                mine = null
                // Folder backup turns off first, so nothing goes up again (rc34: with two or more accounts, the
                // folders going to this one).
                if (many) CameraBackup.forgetAccount(context, cloud.accountId, accounts)
                else CameraBackup.save(context, CameraBackup.settings(context).copy(on = false, folders = emptyList()))
                CameraBackup.stop(context)
                cloud.deletePhoneBackups(list) { n -> dev.nostafobic.qefto.design.QeftoHaptics.confirm(view); toast.show((if (n == 1) tr("Deleted 1 backup from your cloud") else tr("Deleted {} backups from your cloud", n)) + " · " + if (many) tr("Its folders' backup is off") else tr("Folder backup is off")) }
            }, kind = ButtonKind.Danger)
        }) {
            val bytes = size(list.sumOf { it.size })
            Note(listOf(
                if (list.size == 1) tr("1 file ({}) that this phone's folder backup put in your cloud is deleted from your Telegram for good. The files on this phone stay.", bytes)
                else tr("{} files ({}) that this phone's folder backup put in your cloud are deleted from your Telegram for good. The files on this phone stay.", list.size, bytes),
                if (many) tr("The folders backed up to this account stop, so they aren't uploaded again.") else tr("Folder backup turns off, so they aren't uploaded again."),
                tr("Other phones' backups and files you uploaded yourself aren't touched."),
            ).joinToString(" "))
        }
    }
}

@Composable
private fun CloudSettingsContent(cloud: Cloud, adding: () -> Unit, addFolder: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val profile by cloud.profile.collectAsState()
    var logout by remember { mutableStateOf(false) }
    var forget by remember { mutableStateOf(false) }
    var guide by remember { mutableStateOf(false) }
    var switching by remember { mutableStateOf(false) }
    val accounts = rememberAccounts()
    // rc33: with two or more accounts, the actions below say which one they're for ("Sign out of @handle").
    val named = accountNamed(cloud)
    fun add() { if (addAccount(context, toast) != null) adding() }
    QeftoPage {
        LargeTitle(tr("Settings"), intro = PageIntro("cloud.settings", tr("Your account, keys and this phone. The Safe's settings are in the Safe.")))
        GlassPanel {
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
                Avatar(profile, 60.dp, ring = if (accounts.size > 1) accountColour(cloud.accountId) else null)
                Column(Modifier.weight(1f)) {
                    QeftoText(profile?.name?.ifBlank { null } ?: tr("Telegram account"), style = Qefto.type.title)
                    Note(profile?.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: tr("No username"))
                }
                // rc33 (owner: "add a switch button in the right side of setting→accounts card"): the accounts, the one
                // on screen ticked, and Add account.
                dev.nostafobic.qefto.design.GlassIconButton(R.drawable.ic_swap, if (accounts.size > 1) tr("Switch account") else tr("Accounts"), { switching = true })
            }
            Note(if (accounts.size > 1) tr("Qefto is signed in to {} Telegram accounts, each as one of its devices (Telegram → Settings → Devices). Each account's files live in its own private \"Qefto Cloud\" channel.", accounts.size)
                else tr("Qefto is signed in as one of your Telegram devices (Telegram → Settings → Devices). Your files live in the private \"Qefto Cloud\" channel."))
        }
        FolderBackupPanel(addFolder)
        PhoneSpacePanel(cloud)
        PhotoAlbumsSettings(dev.nostafobic.qefto.photos.PhotoAlbums.Side.Cloud, sortAgain = {
            val albums = dev.nostafobic.qefto.photos.PhotoAlbums
            if (albums.cloudOpen(cloud)) { albums.sortAgain(context, dev.nostafobic.qefto.photos.PhotoAlbums.Side.Cloud) { albums.cloudItems(cloud) }; toast.show(tr("Sorting your cloud's photos again")) }
        })
        SectionCard(tr("Unlocking"), detail = if (named != null) tr("This phone remembers each account's key") else tr("This phone remembers the cloud's key"), icon = R.drawable.ic_key) {
            Note(tr("You type the passphrase once per phone. The key is kept encrypted by Android's Keystore on this phone only, and is gone if Qefto is uninstalled, its data is cleared, or you sign out. Another phone asks for the passphrase or recovery key once.") +
                if (named != null) " " + tr("Each account has its own passphrase and key.") else "")
            GlassButton(if (named != null) tr("Forget {}'s key on this phone", named) else tr("Forget the key on this phone"), { forget = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_key, kind = ButtonKind.Danger)
        }
        // beta72 (owner: "the cloud log compacted over time", N-163).
        val tidy by cloud.tidy.collectAsState()
        LaunchedEffect(Unit) { cloud.loadTidy() }
        SectionCard(tr("Folder list"), detail = tr("Small encrypted notes in your channel"), icon = R.drawable.ic_list) {
            Note(tr("Each change to your folders (new, renamed, moved, deleted) is a small note in the Qefto Cloud channel. Once a day Qefto replaces old notes with one encrypted summary, checked before anything is removed, so another phone opens your cloud sooner. Your files are never touched."))
            Note(if (tidy.at > 0) tr("Last tidied {} · {} notes", agoText(tidy.at), tidy.removed) else tr("Not tidied on this phone yet"))
            GlassButton(if (tidy.running) tr("Tidying…") else tr("Tidy now"), { cloud.tidyLog(manual = true) { toast.show(told(it)) } }, Modifier.fillMaxWidth(),
                icon = R.drawable.ic_clean, kind = ButtonKind.Secondary, enabled = !tidy.running)
        }
        SectionCard(tr("This phone"), icon = R.drawable.ic_phone) {
            // beta51: the phone maker's background switches, so the cloud stays connected while QEFTO is in recents.
            GlassButton(tr("Keep Qefto connected"), { guide = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_battery, kind = ButtonKind.Secondary)
            // rc26 (owner: "what's the reason behind this huge storage consumption?"): how much opened files and
            // Telegram's own cache (videos streamed) take, and both cleared here.
            var measured by remember { mutableStateOf(0) }
            val copies by produceState<Long?>(null, measured) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    listOf("cloud-open", "tdlib").sumOf { cloud.place.cache(context, it).walkTopDown().filter { f -> f.isFile }.sumOf { f -> f.length() } }
                }
            }
            GlassButton(tr("Clear downloaded copies") + (copies?.takeIf { it >= 1L shl 20 }?.let { " · " + num(android.text.format.Formatter.formatShortFileSize(context, it)) } ?: ""), {
                cloud.place.cache(context, "cloud-open").deleteRecursively()
                cloud.trimTelegramCache(manual = true) { left ->
                    measured++
                    toast.show(if (left == null) tr("Copies of opened files were removed. Telegram's cache is cleared once nothing is uploading or playing.")
                        else tr("Copies of opened cloud files and Telegram's cache were removed from this phone"))
                }
            }, Modifier.fillMaxWidth(), icon = R.drawable.ic_trash, kind = ButtonKind.Secondary)
            // 2.0.1 (owner, item 6): cleared by themselves 10 minutes after leaving QEFTO; off, Telegram's cache keeps 512 MB.
            var autoClear by remember { mutableStateOf(dev.nostafobic.qefto.cloud.CopiesAutoClear.enabled(context)) }
            ToggleRow(tr("Clear copies after I leave"),
                if (autoClear) tr("Downloaded copies of cloud files (videos you played, files you opened) are cleared 10 minutes after you leave Qefto. Files you saved to this phone stay. If Android stops Qefto before then, they're cleared the next time it starts.")
                else tr("Off: Qefto keeps up to 512 MB of downloaded copies, so recent videos play again sooner, and trims them every few hours."),
                autoClear, { on -> autoClear = on; dev.nostafobic.qefto.cloud.CopiesAutoClear.setEnabled(context, on)
                    toast.show(if (on) tr("Downloaded copies will be cleared 10 minutes after you leave Qefto") else tr("Qefto keeps up to 512 MB of downloaded copies")) })
        }
        // rc33 (owner: "add a add account button in the bottom of the setting"): another Telegram account, with its
        // own cloud, Safe and passphrase; the accounts here stay signed in.
        if (accounts.size < dev.nostafobic.qefto.cloud.CloudAccounts.MAX)
            GlassButton(tr("Add account"), ::add, Modifier.fillMaxWidth(), icon = R.drawable.ic_add, kind = ButtonKind.Secondary)
        else Note(tr("Qefto keeps up to {} accounts. Sign out of one to add another.", dev.nostafobic.qefto.cloud.CloudAccounts.MAX))
        // 2.1.0 rc3 list, item 19 (owner): Sign out is no part of This phone: it stands last, below Add account, with no
        // sentence under it (its confirmation says what signing out does).
        GlassButton(if (named != null) tr("Sign out of {}", named) else tr("Sign out of Telegram"), { logout = true }, Modifier.fillMaxWidth(), icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Danger)
    }
    if (switching) AccountsSheet(dismiss = { switching = false }, add = ::add)
    if (guide) BackgroundGuide { guide = false }
    if (forget) GlassDialog({ forget = false }, if (named != null) tr("Forget {}'s key?", named) else tr("Forget the key?"), actions = {
        GlassButton(tr("Cancel"), { forget = false }, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(tr("Forget"), { forget = false; cloud.forgetCloudKey(); cloud.forgetSafeKey()
            toast.show(if (named != null) tr("Qefto asks for {}'s passphrase next time it starts", named) else tr("Qefto asks for the passphrase next time it starts")) }, kind = ButtonKind.Danger)
    }) {
        Note(tr("The cloud stays open until Qefto closes. Next time, you'll need the passphrase or recovery key. Make sure you have one of them."))
        // rc33: one account's key only; the others keep theirs.
        if (named != null) Note(tr("Only {}'s key is forgotten. Your other accounts stay unlocked on this phone.", named))
    }
    if (logout) GlassDialog({ logout = false }, if (named != null) tr("Sign out of {}?", named) else tr("Sign out?"), actions = {
        GlassButton(tr("Cancel"), { logout = false }, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(tr("Sign out"), { logout = false; dev.nostafobic.qefto.cloud.CloudAccounts.signOut(context, cloud.accountId) }, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Danger)
    }) {
        Note(if (named != null) tr("This phone forgets {}'s Telegram session and its cloud's keys, and the account leaves Qefto. Its files stay in Telegram. Your other accounts stay signed in.", named)
            else tr("This phone forgets your Telegram session and the cloud's keys. Your files stay in Telegram; sign in and unlock again to see them."))
    }
}
