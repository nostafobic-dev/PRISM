// Cloud › accounts on screen (rc33, N-305 Part B, N-307): following the account on screen, switching (the top bar's
// photo, the account chip, the accounts sheet), adding an account, and the same place in the next account.
// The accounts themselves are in cloud/CloudAccounts.kt. Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.qefto

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudAccounts
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudPhase
import dev.nostafobic.qefto.cloud.CloudProfile
import dev.nostafobic.qefto.cloud.connect
import dev.nostafobic.qefto.cloud.awaitReady
import dev.nostafobic.qefto.cloud.named
import dev.nostafobic.qefto.cloud.otherAccounts
import dev.nostafobic.qefto.cloud.resume
import dev.nostafobic.qefto.cloud.sendToAccount
import dev.nostafobic.qefto.cloud.signedIn
import dev.nostafobic.qefto.design.AccountChip
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.CHOICE_MARK
import dev.nostafobic.qefto.design.CHOICE_ROW_HEIGHT
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSheet
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.tr

/** The cloud of the account on screen ([CloudAccounts.shown]); a switch gives the next account's. */
@Composable
internal fun rememberShownCloud(): Cloud {
    val context = LocalContext.current
    remember { CloudAccounts.load(context) }
    val id by CloudAccounts.shown.collectAsState()
    return remember(id) { Cloud.of(context, id) }
}

/** The accounts on this phone, in order. */
@Composable
internal fun rememberAccounts(): List<String> {
    val context = LocalContext.current
    remember { CloudAccounts.load(context) }
    val ids by CloudAccounts.ids.collectAsState()
    return ids
}

/** Puts the account [step] places from the one on screen on screen (a swipe on the photo, the chip); false with one. */
internal fun stepAccount(context: Context, step: Int): Boolean {
    val id = CloudAccounts.step(context, step) ?: return false
    CloudAccounts.show(context, id)
    return true
}

/** Account [id]'s colour, the ring round its photo (owner's suggestion 3). */
@Composable
internal fun accountColour(id: String): Color {
    val context = LocalContext.current
    return QeftoColors.account(remember(id) { CloudAccounts.colour(context, id) })
}

/** "@username", or the name for an account without one; null before it signed in. */
internal fun CloudProfile.at(): String = if (username.isNotBlank()) "@$username" else name.ifBlank { tr("Telegram account") }

/** The account's initials, for a photo it doesn't have. */
internal fun CloudProfile?.initials(): String =
    this?.name?.split(' ')?.filter { it.isNotBlank() }?.take(2)?.joinToString("") { it.take(1).uppercase() }?.ifBlank { null } ?: "?"

/**
 * rc33: which account an action is for, for its words ("Sign out of @handle"): the account's handle with two or more
 * accounts on this phone, null with one (the words stay as they were).
 */
@Composable
internal fun accountNamed(cloud: Cloud): String? {
    val accounts = rememberAccounts()
    val profile by cloud.profile.collectAsState()
    return if (accounts.size < 2) null else profile?.at() ?: tr("this account")
}

/**
 * rc33 (N-305 Part B): the account chip for a cloud page's title (Files, a folder, a kind, Search, Backup), or null
 * with one account, where there's nothing to switch to.
 */
@Composable
internal fun accountChip(): (@Composable () -> Unit)? {
    val accounts = rememberAccounts()
    if (accounts.size < 2) return null
    return { AccountSwitchChip() }
}

/**
 * The account on screen as a compact chip ([AccountChip]): a tap puts the next account on screen, or with more than
 * two opens the accounts sheet; a swipe on it steps either way, as on the top bar's photo.
 */
@Composable
private fun AccountSwitchChip() {
    val context = LocalContext.current
    val cloud = rememberShownCloud()
    val profile by cloud.profile.collectAsState()
    val problem by cloud.problem.collectAsState()
    val accounts = rememberAccounts()
    var sheet by remember { mutableStateOf(false) }
    val photo = profile?.photo
    AccountChip(remember(photo) { photo?.asImageBitmap() }, profile.initials(), accountColour(cloud.accountId),
        label = (profile?.at() ?: tr("not signed in")).let { if (accounts.size > 2) tr("Account {}. Choose an account", it) else tr("Account {}. Switch to the other account", it) },
        onClick = { if (accounts.size > 2) sheet = true else stepAccount(context, 1) },
        problem = problem != null && profile != null, onStep = { stepAccount(context, it) })
    if (sheet) AccountsSheet(dismiss = { sheet = false })
}

/**
 * rc33 (N-305 Part B): the accounts on this phone as a short sheet: each with its photo in its colour, its name and
 * handle (or its problem), the one on screen ticked; a tap puts it on screen. [add] (when set and there's room) adds
 * one more at the end.
 */
@Composable
internal fun AccountsSheet(dismiss: () -> Unit, add: (() -> Unit)? = null) {
    val context = LocalContext.current
    val accounts = rememberAccounts()
    val shown by CloudAccounts.shown.collectAsState()
    QeftoSheet(dismiss, tr("Accounts")) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            accounts.forEach { id -> AccountRow(id, id == shown) { dismiss(); CloudAccounts.show(context, id) } }
        }
        if (add != null && accounts.size < CloudAccounts.MAX)
            GlassButton(tr("Add account"), { dismiss(); add() }, Modifier.fillMaxWidth(), icon = R.drawable.ic_add, kind = ButtonKind.Secondary)
        Note(if (accounts.size < CloudAccounts.MAX) tr("Each account has its own cloud, Safe and passphrase. Up to {} accounts.", CloudAccounts.MAX)
            else tr("Each account has its own cloud, Safe and passphrase. {} accounts is the most Qefto keeps.", CloudAccounts.MAX))
    }
}

/**
 * rc34 (N-308): the chip of a chosen account (a backed-up folder's, the share sheet's): its photo in its colour with
 * the swap mark; a tap opens [AccountPickSheet].
 */
@Composable
internal fun AccountChipOf(id: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val cloud = remember(id) { Cloud.of(context, id) }
    val profile by cloud.profile.collectAsState()
    val photo = profile?.photo
    AccountChip(remember(photo) { photo?.asImageBitmap() }, profile.initials(), accountColour(id), label = label, onClick = onClick, modifier = modifier)
}

/** rc34: a sheet to pick one account: [title], the accounts but [exclude] with [current] ticked, and [note] under them. */
@Composable
internal fun AccountPickSheet(title: String, current: String?, note: String?, dismiss: () -> Unit, exclude: String? = null, pick: (String) -> Unit) {
    val accounts = rememberAccounts()
    QeftoSheet(dismiss, title) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            accounts.filter { it != exclude }.forEach { id -> AccountRow(id, id == current) { dismiss(); pick(id) } }
        }
        note?.let { Note(it) }
    }
}

/** One account in [AccountsSheet] or You's account card: its photo in its colour, name, handle or problem, a tick when on screen. */
@Composable
internal fun AccountRow(id: String, shown: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val cloud = remember(id) { Cloud.of(context, id) }
    val profile by cloud.profile.collectAsState()
    val problem by cloud.problem.collectAsState()
    val phase by cloud.phase.collectAsState()
    val shape = RoundedCornerShape(QeftoRadius.control)
    val name = profile?.name?.ifBlank { null } ?: if (profile == null) tr("Not signed in") else tr("Telegram account")
    Row(
        Modifier.fillMaxWidth().heightIn(min = CHOICE_ROW_HEIGHT)
            .qeftoClickable(role = Role.RadioButton, label = name, shape = shape, onClick = onClick)
            .semantics { selected = shown }
            .padding(horizontal = QeftoSpace.s, vertical = QeftoSpace.xs),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(profile, 40.dp, problem, ring = accountColour(id))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            QeftoText(name, style = Qefto.type.headline, maxLines = 1)
            val who = profile
            val wrong = problem
            when {
                who != null && wrong != null -> Note(wrong.label, color = QeftoColors.Fault)
                who != null -> Note(listOfNotNull(who.username.takeIf { it.isNotBlank() }?.let { "@$it" }, when {
                    !cloud.signedIn || phase is CloudPhase.Ready -> null
                    phase is CloudPhase.Unlock -> tr("Needs its passphrase")
                    // N-306: an account not on screen with nothing to do closes its Telegram client.
                    phase == CloudPhase.Starting && !shown -> tr("Asleep")
                    else -> tr("Opening…")
                }).joinToString(" · ").ifBlank { tr("No username") })
                else -> Note(tr("Sign-in not finished"))
            }
        }
        if (shown) Box(Modifier.size(CHOICE_MARK).clip(CircleShape).background(QeftoColors.Accent), contentAlignment = Alignment.Center) {
            QeftoIcon(R.drawable.ic_check, null, size = 14.dp, tint = QeftoColors.OnAccent)
        }
    }
}

/**
 * rc33 (N-305 Part B: "Add account opens setup without touching the first account"): a new account goes on screen
 * and its sign-in starts at once (the phone's Telegram app ID is shared, the first account's consent stands); the
 * accounts already here stay signed in, unlocked and running. Null with [CloudAccounts.MAX] accounts already.
 */
internal fun addAccount(context: Context, toast: ToastState?): String? {
    val id = CloudAccounts.add(context)
    if (id == null) { toast?.show(tr("Qefto keeps up to {} accounts. Sign out of one first.", CloudAccounts.MAX), error = true); return null }
    CloudAccounts.show(context, id)
    Cloud.of(context, id).connect()
    return id
}

/**
 * rc33: an account being added that hasn't signed in yet, with two or more accounts: a note and Cancel, which forgets
 * it and puts the account from before back on screen. Back does the same.
 */
@Composable
internal fun AddingPanel(cloud: Cloud) {
    val context = LocalContext.current
    val accounts = rememberAccounts()
    val phase by cloud.phase.collectAsState()
    // Not for a session Telegram ended (its own page says so and signs in again).
    val adding = accounts.size > 1 && !cloud.signedIn && phase !is CloudPhase.Ready && phase !is CloudPhase.SignedOut
    fun cancel() = CloudAccounts.signOut(context, cloud.accountId)
    androidx.activity.compose.BackHandler(adding) { cancel() }
    if (!adding) return
    GlassPanel {
        Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Avatar(null, 40.dp, ring = accountColour(cloud.accountId))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                QeftoText(tr("Adding an account"), style = Qefto.type.headline)
                Note(tr("Sign in with another Telegram account. Your other accounts stay signed in."))
            }
        }
        GlassButton(tr("Cancel"), ::cancel, Modifier.fillMaxWidth(), icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
    }
}

/**
 * rc33 (N-305 Part B: "the page swaps to the same place in the other account (its home if the folder isn't there)"):
 * [place] in [from]'s cloud as the same place in [to]'s. A folder is found by its path of names from the top; a kind
 * ("kind:videos") or the home is the same everywhere; anything else (an album, the upload picker, a folder that isn't
 * there) is the home.
 */
internal fun samePlace(place: String, from: CloudIndex?, to: CloudIndex?, home: String): String {
    if (place == home || place.startsWith("kind:") || place == ALBUMS) return place
    if (!place.startsWith("dir:")) return home
    val id = place.removePrefix("dir:")
    if (id == CloudIndex.ROOT) return place
    val names = from?.path(id)?.map { it.name } ?: return home
    if (names.isEmpty() || to == null) return home
    var at = CloudIndex.ROOT
    for (name in names) at = to.children(at).firstOrNull { it.folder && it.name == name }?.id ?: return home
    return dirPlace(at)
}

/**
 * rc33: the Files tab's place, carried over a switch: the home of the account on screen says where it is ([at]), and
 * the next account's home starts at the same place ([take]), once its cloud is open.
 */
internal object CarriedPlace {
    @Volatile private var last: Pair<Cloud, String>? = null

    fun at(cloud: Cloud, place: String) { last = cloud to place }

    /** Where [cloud] (just put on screen) opens: the same place as the account before it, or null to start at home. */
    fun take(cloud: Cloud, home: String): String? {
        val (before, place) = last ?: return null
        if (before === cloud) return null
        last = null
        return samePlace(place, before.engine?.index, cloud.engine?.index, home)
    }
}

/** rc34: "Move to @bea" with two accounts, "Move to another account" with more (or "Copy to", for a [copy]). */
@Composable
internal fun otherAccountLabel(copy: Boolean, cloud: Cloud, accounts: List<String>): String {
    val context = LocalContext.current
    val other = accounts.singleOrNull { it != cloud.accountId }?.takeIf { accounts.size == 2 } ?: return if (copy) tr("Copy to another account") else tr("Move to another account")
    val profile by remember(other) { Cloud.of(context, other) }.profile.collectAsState()
    val name = profile?.at() ?: return if (copy) tr("Copy to the other account") else tr("Move to the other account")
    return if (copy) tr("Copy to {}", name) else tr("Move to {}", name)
}

/** rc34: a selection on its way to another account ([SendToAccount]): its items, and whether they're copied or moved. */
internal data class SendRequest(val ids: List<String>, val copy: Boolean)

/**
 * rc34 (suggestion 2, N-308): Move or Copy to another account, from a selection in the cloud: the account (asked only
 * with three or more), its cloud opened (it may sleep), a folder there, then a last look. Each file comes down to this
 * phone and goes up to the other account encrypted with its key; a move deletes it here once it's there. One row per
 * file on Backup, with both accounts' photos.
 */
@Composable
internal fun SendToAccount(cloud: Cloud, request: SendRequest, close: () -> Unit, started: () -> Unit = {}) {
    val context = LocalContext.current
    val toast = dev.nostafobic.qefto.design.LocalToast.current
    val fly = dev.nostafobic.qefto.design.LocalFlyFx.current
    val view = androidx.compose.ui.platform.LocalView.current
    val others = remember(cloud) { cloud.otherAccounts(context) }
    var target by remember { mutableStateOf(others.singleOrNull()) }
    var into by remember { mutableStateOf<String?>(null) }
    val to = target
    if (to == null) {
        if (others.isEmpty()) { androidx.compose.runtime.LaunchedEffect(Unit) { close() }; return }
        AccountPickSheet(if (request.copy) tr("Copy to") else tr("Move to"), null, tr("The files go to the account you pick, encrypted with its key."), dismiss = close, exclude = cloud.accountId) { id ->
            target = others.firstOrNull { it.accountId == id }
        }
        return
    }
    val profile by to.profile.collectAsState()
    val name = profile?.at() ?: to.named
    val phase by to.phase.collectAsState()
    var waited by remember(to) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(to) { to.resume(); to.awaitReady(60_000); waited = true }
    if (phase !is CloudPhase.Ready || to.engine == null) {
        dev.nostafobic.qefto.design.GlassDialog(close, if (waited) tr("{} isn't open", name) else tr("Opening {}…", name), actions = {
            GlassButton(if (waited) tr("Close") else tr("Cancel"), close, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        }) {
            if (waited) Note(tr("{}'s cloud needs you first (its passphrase, or signing in). Put it on screen with the account chip, open its cloud, then try again.", name))
            else { Note(tr("{}'s cloud wakes up to take the files.", name)); dev.nostafobic.qefto.design.GlassProgress(null) }
        }
        return
    }
    val where = into
    if (where == null) {
        CloudFolderPicker(to, dev.nostafobic.qefto.cloud.CloudSpace.Cloud, emptyList(), CloudIndex.ROOT, close, title = if (request.copy) tr("Copy to {}", name) else tr("Move to {}", name), across = true) { into = it }
        return
    }
    val index = cloud.engine?.index
    val files = remember(request) {
        request.ids.mapNotNull { index?.get(it) }.flatMap { n -> if (n.folder) index?.descendants(n.id).orEmpty().mapNotNull { index?.get(it) } else listOf(n) }.filter { !it.folder }
    }
    val label = request.ids.singleOrNull()?.let { index?.get(it)?.name } ?: tr("{} items", request.ids.size)
    val plain = to.engine?.index?.encrypts(where) == false
    dev.nostafobic.qefto.design.GlassDialog(close, if (request.copy) tr("Copy {} to {}?", label, name) else tr("Move {} to {}?", label, name), actions = {
        GlassButton(tr("Back"), { into = null }, icon = R.drawable.ic_chevron_back, kind = ButtonKind.Quiet)
        GlassButton(if (request.copy) tr("Copy") else tr("Move"), {
            close(); started()
            fly.fly(R.drawable.ic_cloud_upload, "tab:cloud-backup")
            toast.show(if (request.copy) tr("Copying {} to {}. Backup shows how far it's got.", label, name) else tr("Moving {} to {}. Backup shows how far it's got.", label, name))
            cloud.sendToAccount(request.ids, to, where, request.copy) { sent, failed ->
                if (failed == 0) { dev.nostafobic.qefto.design.QeftoHaptics.confirm(view); toast.show(if (request.copy) tr("Copied {} to {}", label, name) else tr("Moved {} to {}", label, name)) }
                else toast.show(when {
                    request.copy -> if (failed == 1) tr("Copied {}. {} couldn't go and stayed where it was; Backup says why.", sent, failed) else tr("Copied {}. {} couldn't go and stayed where they were; Backup says why.", sent, failed)
                    failed == 1 -> tr("Moved {}. {} couldn't go and stayed where it was; Backup says why.", sent, failed)
                    else -> tr("Moved {}. {} couldn't go and stayed where they were; Backup says why.", sent, failed)
                }, error = true)
            }
        }, kind = ButtonKind.Primary)
    }) {
        Note(if (request.copy) tr("Qefto downloads each file to this phone and uploads it to {}'s cloud, encrypted with its key. This account keeps its own.", name)
            else tr("Qefto downloads each file to this phone, uploads it to {}'s cloud encrypted with its key, and only then deletes it from this account.", name))
        if (plain) dev.nostafobic.qefto.design.WarningNote(tr("The folder you picked keeps files as they are: they won't be encrypted in {}'s cloud.", name))
        if (files.isNotEmpty()) {
            val size = num(android.text.format.Formatter.formatShortFileSize(context, files.sumOf { it.size }))
            Note(if (files.size == 1) tr("1 file, {}: it takes about as long as downloading and uploading it. It carries on if you leave this screen or Qefto.", size)
                else tr("{} files, {}: it takes about as long as downloading and uploading them. It carries on if you leave this screen or Qefto.", files.size, size))
        }
        Note(tr("A file that can't go stays where it was. Folders come along with what's inside."))
    }
}
