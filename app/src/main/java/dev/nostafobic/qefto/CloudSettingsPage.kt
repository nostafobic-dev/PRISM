// Settings › Cloud: folder list, Tidy now, sign out, start over, Free up space / Bring back.
// Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.qefto

import android.text.format.DateUtils
import android.text.format.Formatter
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
        if (open) androidx.compose.runtime.CompositionLocalProvider(dev.nostafobic.qefto.ui.shell.LocalPageHeader provides null) { BackupFolderPage(close = { choosing = false }) { folder ->
            choosing = false
            val now = CameraBackup.settings(context)
            // rc34 (N-308): to the account on screen.
            CameraBackup.save(context, now.withFolder(folder.path, cloud.accountId))
            CameraBackup.runNow(context)
            toast.show("${folder.name.ifBlank { "Internal storage" }} will be backed up")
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
private fun PhoneSpacePanel(cloud: Cloud) {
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
    var found by remember { mutableStateOf<List<Pair<String, dev.nostafobic.qefto.cloud.PhoneSpace.Copy>>?>(null) }
    var bringing by remember { mutableStateOf(false) }
    var mine by remember { mutableStateOf<List<CloudNode>?>(null) }
    var looking by remember { mutableStateOf(false) }
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    SectionCard("Space on this phone", detail = if (freed.isEmpty()) null else "${freed.size} file${if (freed.size == 1) "" else "s"} freed · ${size(freed.sumOf { it.size })}", icon = R.drawable.ic_storage) {
        Note(if (many) "Free up space deletes files on this phone that have an exact copy in any of your accounts' clouds (checked by their content, not their name). The clouds keep them, and Bring back downloads them to where they were."
            else "Free up space deletes files on this phone that have an exact copy in your cloud (checked by their content, not their name). Your cloud keeps them, and Bring back downloads them to where they were.")
        if (!granted) Note("It needs All files access: open the Files side once to allow it.")
        checking?.let { (n, of) ->
            Note(if (of == 0) "Looking through this phone…" else "Checking $n of $of files…")
            GlassProgress(if (of > 0) n.toFloat() / of else null)
        }
        dev.nostafobic.qefto.design.ButtonRow {
            GlassButton("Free up space", {
                if (!many && cloud.engine == null) return@GlassButton
                // 2.0.1 part 5: its tip has done its job.
                Tips.used(context, "freeUp")
                scope.launch {
                    checking = 0 to 0
                    // Each account's list: the open one, or the one saved here while it sleeps.
                    val indexes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        accounts.mapNotNull { id -> dev.nostafobic.qefto.cloud.Cloud.of(context, id).knownIndex()?.let { id to it } }
                    }
                    val list = runCatching { dev.nostafobic.qefto.cloud.PhoneSpace.copiesIn(indexes, dev.nostafobic.qefto.files.PhoneFiles.root) { n, of -> checking = n to of } }.getOrDefault(emptyList())
                    checking = null
                    if (list.isEmpty()) toast.show(if (many) "Nothing to free: no file on this phone has a copy in your accounts' clouds" else "Nothing to free: no file on this phone has a copy in your cloud") else found = list
                }
            }, Modifier.weight(1f).tipAnchor("cloud.freeUp", dev.nostafobic.qefto.design.ButtonSize.Regular.shape(wide = true)), icon = R.drawable.ic_clean, kind = ButtonKind.Primary, enabled = granted && checking == null && (many || cloud.engine != null))
            if (freed.isNotEmpty()) GlassButton("Bring back", { bringing = true }, Modifier.weight(1f), icon = R.drawable.ic_download, kind = ButtonKind.Secondary)
        }
        GlassButton(if (looking) "Looking…" else "Delete this phone's backups", {
            val engine = cloud.engine ?: return@GlassButton
            scope.launch {
                looking = true
                val list = runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { dev.nostafobic.qefto.cloud.PhoneSpace.phoneBackups(context, cloud.place, engine.index) } }.getOrDefault(emptyList())
                looking = false
                if (list.isEmpty()) toast.show("No backups from this phone in your cloud") else mine = list
            }
        }, Modifier.fillMaxWidth(), icon = R.drawable.ic_trash, kind = ButtonKind.Danger, enabled = !looking && cloud.engine != null)
    }
    found?.let { list ->
        GlassDialog({ found = null }, "Free up ${size(list.sumOf { it.second.node.size })}?", actions = {
            GlassButton("Cancel", { found = null }, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
            GlassButton("Delete from phone", {
                found = null
                scope.launch {
                    // Each file is remembered with the account whose cloud has it, for Bring back.
                    val removed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        list.groupBy({ it.first }, { it.second }).flatMap { (id, copies) ->
                            dev.nostafobic.qefto.cloud.PhoneSpace.free(context, if (id.isEmpty()) cloud.place else dev.nostafobic.qefto.cloud.AccountPlace(id), copies)
                        }
                    }
                    freed = freedAll()
                    dev.nostafobic.qefto.design.QeftoHaptics.confirm(view)
                    toast.show("Freed ${size(removed.sumOf { it.size })} · ${removed.size} file${if (removed.size == 1) "" else "s"}", error = removed.size < list.size)
                }
            }, kind = ButtonKind.Danger)
        }) {
            Note("${list.size} file${if (list.size == 1) " on this phone has" else "s on this phone have"} an exact copy in ${if (many) "your accounts' clouds" else "your cloud"}. ${if (list.size == 1) "It's" else "They're"} deleted from this phone; ${if (many) "the clouds keep" else "your cloud keeps"} ${if (list.size == 1) "it" else "them"}, and Bring back downloads ${if (list.size == 1) "it" else "them"} again.")
            list.take(5).forEach { Note("• " + it.second.file.path.removePrefix(dev.nostafobic.qefto.files.PhoneFiles.root.path).trimStart('/')) }
            if (list.size > 5) Note("and ${list.size - 5} more")
        }
    }
    if (bringing) GlassDialog({ bringing = false }, "Bring back ${size(freed.sumOf { it.size })}?", actions = {
        GlassButton("Cancel", { bringing = false }, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Bring back", {
            bringing = false
            fly.fly(R.drawable.ic_download, "tab:cloud-backup")
            dev.nostafobic.qefto.cloud.bringBackEverywhere(context) { n, waiting ->
                freed = freedAll()
                toast.show("$n file${if (n == 1) " is" else "s are"} back on this phone" + if (waiting.isEmpty()) "" else ". ${waiting.joinToString(" and ")} couldn't be opened; open it to bring the rest back",
                    error = waiting.isNotEmpty())
            }
        }, kind = ButtonKind.Primary)
    }) { Note("${freed.size} file${if (freed.size == 1) "" else "s"} Free up space removed ${if (freed.size == 1) "is" else "are"} downloaded from ${if (many) "your accounts' clouds" else "your cloud"} to where ${if (freed.size == 1) "it was" else "they were"}. Their progress shows on Backup.") }
    mine?.let { list ->
        GlassDialog({ mine = null }, "Delete this phone's backups?", actions = {
            GlassButton("Cancel", { mine = null }, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
            GlassButton("Delete ${list.size}", {
                mine = null
                // Folder backup turns off first, so nothing goes up again (rc34: with two or more accounts, the
                // folders going to this one).
                if (many) CameraBackup.forgetAccount(context, cloud.accountId, accounts)
                else CameraBackup.save(context, CameraBackup.settings(context).copy(on = false, folders = emptyList()))
                CameraBackup.stop(context)
                cloud.deletePhoneBackups(list) { n -> dev.nostafobic.qefto.design.QeftoHaptics.confirm(view); toast.show("Deleted $n backup${if (n == 1) "" else "s"} from your cloud · " + if (many) "Its folders' backup is off" else "Folder backup is off") }
            }, kind = ButtonKind.Danger)
        }) {
            Note("${list.size} file${if (list.size == 1) "" else "s"} (${size(list.sumOf { it.size })}) that this phone's folder backup put in your cloud ${if (list.size == 1) "is" else "are"} deleted from your Telegram for good. The files on this phone stay. ${if (many) "The folders backed up to this account stop" else "Folder backup turns off"}, so they aren't uploaded again. Other phones' backups and files you uploaded yourself aren't touched.")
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
        LargeTitle("Settings", intro = PageIntro("cloud.settings", "Your account, keys and this phone. The Safe's settings are in the Safe."))
        GlassPanel {
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
                Avatar(profile, 60.dp, ring = if (accounts.size > 1) accountColour(cloud.accountId) else null)
                Column(Modifier.weight(1f)) {
                    QeftoText(profile?.name?.ifBlank { null } ?: "Telegram account", style = Qefto.type.title)
                    Note(profile?.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "No username")
                }
                // rc33 (owner: "add a switch button in the right side of setting→accounts card"): the accounts, the one
                // on screen ticked, and Add account.
                dev.nostafobic.qefto.design.GlassIconButton(R.drawable.ic_swap, if (accounts.size > 1) "Switch account" else "Accounts", { switching = true })
            }
            Note(if (accounts.size > 1) "Qefto is signed in to ${accounts.size} Telegram accounts, each as one of its devices (Telegram → Settings → Devices). Each account's files live in its own private \"Qefto Cloud\" channel."
                else "Qefto is signed in as one of your Telegram devices (Telegram → Settings → Devices). Your files live in the private \"Qefto Cloud\" channel.")
        }
        FolderBackupPanel(addFolder)
        PhoneSpacePanel(cloud)
        PhotoAlbumsSettings(dev.nostafobic.qefto.photos.PhotoAlbums.Side.Cloud, sortAgain = {
            val albums = dev.nostafobic.qefto.photos.PhotoAlbums
            if (albums.cloudOpen(cloud)) { albums.sortAgain(context, dev.nostafobic.qefto.photos.PhotoAlbums.Side.Cloud) { albums.cloudItems(cloud) }; toast.show("Sorting your cloud's photos again") }
        })
        SectionCard("Unlocking", detail = if (named != null) "This phone remembers each account's key" else "This phone remembers the cloud's key", icon = R.drawable.ic_key) {
            Note("You type the passphrase once per phone. The key is kept encrypted by Android's Keystore on this phone only, and is gone if Qefto is uninstalled, its data is cleared, or you sign out. Another phone asks for the passphrase or recovery key once." +
                if (named != null) " Each account has its own passphrase and key." else "")
            GlassButton(if (named != null) "Forget $named's key on this phone" else "Forget the key on this phone", { forget = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_key, kind = ButtonKind.Danger)
        }
        // beta72 (owner: "the cloud log compacted over time", N-163).
        val tidy by cloud.tidy.collectAsState()
        LaunchedEffect(Unit) { cloud.loadTidy() }
        SectionCard("Folder list", detail = "Small encrypted notes in your channel", icon = R.drawable.ic_list) {
            Note("Each change to your folders (new, renamed, moved, deleted) is a small note in the Qefto Cloud channel. Once a day Qefto replaces old notes with one encrypted summary, checked before anything is removed, so another phone opens your cloud sooner. Your files are never touched.")
            Note(if (tidy.at > 0) "Last tidied ${android.text.format.DateUtils.getRelativeTimeSpanString(tidy.at)} · ${tidy.removed} notes" else "Not tidied on this phone yet")
            GlassButton(if (tidy.running) "Tidying…" else "Tidy now", { cloud.tidyLog(manual = true) { toast.show(it) } }, Modifier.fillMaxWidth(),
                icon = R.drawable.ic_clean, kind = ButtonKind.Secondary, enabled = !tidy.running)
        }
        SectionCard("This phone", icon = R.drawable.ic_phone) {
            // beta51: the phone maker's background switches, so the cloud stays connected while QEFTO is in recents.
            GlassButton("Keep Qefto connected", { guide = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_battery, kind = ButtonKind.Secondary)
            // rc26 (owner: "what's the reason behind this huge storage consumption?"): how much opened files and
            // Telegram's own cache (videos streamed) take, and both cleared here.
            var measured by remember { mutableStateOf(0) }
            val copies by produceState<Long?>(null, measured) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    listOf("cloud-open", "tdlib").sumOf { cloud.place.cache(context, it).walkTopDown().filter { f -> f.isFile }.sumOf { f -> f.length() } }
                }
            }
            GlassButton("Clear downloaded copies" + (copies?.takeIf { it >= 1L shl 20 }?.let { " · " + android.text.format.Formatter.formatShortFileSize(context, it) } ?: ""), {
                cloud.place.cache(context, "cloud-open").deleteRecursively()
                cloud.trimTelegramCache(manual = true) { left ->
                    measured++
                    toast.show(if (left == null) "Copies of opened files were removed. Telegram's cache is cleared once nothing is uploading or playing."
                        else "Copies of opened cloud files and Telegram's cache were removed from this phone")
                }
            }, Modifier.fillMaxWidth(), icon = R.drawable.ic_trash, kind = ButtonKind.Secondary)
            // 2.0.1 (owner, item 6): cleared by themselves 10 minutes after leaving QEFTO; off, Telegram's cache keeps 512 MB.
            var autoClear by remember { mutableStateOf(dev.nostafobic.qefto.cloud.CopiesAutoClear.enabled(context)) }
            ToggleRow("Clear copies after I leave",
                if (autoClear) "Downloaded copies of cloud files (videos you played, files you opened) are cleared 10 minutes after you leave Qefto. Files you saved to this phone stay. If Android stops Qefto before then, they're cleared the next time it starts."
                else "Off: Qefto keeps up to 512 MB of downloaded copies, so recent videos play again sooner, and trims them every few hours.",
                autoClear, { on -> autoClear = on; dev.nostafobic.qefto.cloud.CopiesAutoClear.setEnabled(context, on)
                    toast.show(if (on) "Downloaded copies will be cleared 10 minutes after you leave Qefto" else "Qefto keeps up to 512 MB of downloaded copies") })
        }
        // rc33 (owner: "add a add account button in the bottom of the setting"): another Telegram account, with its
        // own cloud, Safe and passphrase; the accounts here stay signed in.
        if (accounts.size < dev.nostafobic.qefto.cloud.CloudAccounts.MAX)
            GlassButton("Add account", ::add, Modifier.fillMaxWidth(), icon = R.drawable.ic_add, kind = ButtonKind.Secondary)
        else Note("Qefto keeps up to ${dev.nostafobic.qefto.cloud.CloudAccounts.MAX} accounts. Sign out of one to add another.")
        // 2.1.0 rc3 list, item 19 (owner): Sign out is no part of This phone: it stands last, below Add account, with no
        // sentence under it (its confirmation says what signing out does).
        GlassButton(if (named != null) "Sign out of $named" else "Sign out of Telegram", { logout = true }, Modifier.fillMaxWidth(), icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Danger)
    }
    if (switching) AccountsSheet(dismiss = { switching = false }, add = ::add)
    if (guide) BackgroundGuide { guide = false }
    if (forget) GlassDialog({ forget = false }, if (named != null) "Forget $named's key?" else "Forget the key?", actions = {
        GlassButton("Cancel", { forget = false }, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Forget", { forget = false; cloud.forgetCloudKey(); cloud.forgetSafeKey()
            toast.show(if (named != null) "Qefto asks for $named's passphrase next time it starts" else "Qefto asks for the passphrase next time it starts") }, kind = ButtonKind.Danger)
    }) {
        Note("The cloud stays open until Qefto closes. Next time, you'll need the passphrase or recovery key. Make sure you have one of them.")
        // rc33: one account's key only; the others keep theirs.
        if (named != null) Note("Only $named's key is forgotten. Your other accounts stay unlocked on this phone.")
    }
    if (logout) GlassDialog({ logout = false }, if (named != null) "Sign out of $named?" else "Sign out?", actions = {
        GlassButton("Cancel", { logout = false }, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Sign out", { logout = false; dev.nostafobic.qefto.cloud.CloudAccounts.signOut(context, cloud.accountId) }, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Danger)
    }) {
        Note(if (named != null) "This phone forgets $named's Telegram session and its cloud's keys, and the account leaves Qefto. Its files stay in Telegram. Your other accounts stay signed in."
            else "This phone forgets your Telegram session and the cloud's keys. Your files stay in Telegram; sign in and unlock again to see them.")
    }
}
