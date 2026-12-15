// Cloud › accounts on screen (rc33, N-305 Part B, N-307): following the account on screen, switching (the top bar's
// photo, the account chip, the accounts sheet), adding an account, and the same place in the next account.
// The accounts themselves are in cloud/CloudAccounts.kt. Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.prism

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
import dev.nostafobic.prism.cloud.Cloud
import dev.nostafobic.prism.cloud.CloudAccounts
import dev.nostafobic.prism.cloud.CloudIndex
import dev.nostafobic.prism.cloud.CloudPhase
import dev.nostafobic.prism.cloud.CloudProfile
import dev.nostafobic.prism.cloud.connect
import dev.nostafobic.prism.cloud.signedIn
import dev.nostafobic.prism.design.AccountChip
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.CHOICE_MARK
import dev.nostafobic.prism.design.CHOICE_ROW_HEIGHT
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismMotion
import dev.nostafobic.prism.design.PrismRadius
import dev.nostafobic.prism.design.PrismSheet
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.design.prismClickable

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
    return PrismColors.account(remember(id) { CloudAccounts.colour(context, id) })
}

/** "@username", or the name for an account without one; null before it signed in. */
internal fun CloudProfile.at(): String = if (username.isNotBlank()) "@$username" else name.ifBlank { "Telegram account" }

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
    return if (accounts.size < 2) null else profile?.at() ?: "this account"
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
        label = "Account ${profile?.at() ?: "not signed in"}. " + if (accounts.size > 2) "Choose an account" else "Switch to the other account",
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
    PrismSheet(dismiss, "Accounts") {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
            accounts.forEach { id -> AccountRow(id, id == shown) { dismiss(); CloudAccounts.show(context, id) } }
        }
        if (add != null && accounts.size < CloudAccounts.MAX)
            GlassButton("Add account", { dismiss(); add() }, Modifier.fillMaxWidth(), icon = R.drawable.ic_add, kind = ButtonKind.Secondary)
        Note(if (accounts.size < CloudAccounts.MAX) "Each account has its own cloud, Safe and passphrase. Up to ${CloudAccounts.MAX} accounts."
            else "Each account has its own cloud, Safe and passphrase. ${CloudAccounts.MAX} accounts is the most PRISM keeps.")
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
    val shape = RoundedCornerShape(PrismRadius.control)
    val name = profile?.name?.ifBlank { null } ?: if (profile == null) "Not signed in" else "Telegram account"
    Row(
        Modifier.fillMaxWidth().heightIn(min = CHOICE_ROW_HEIGHT)
            .prismClickable(role = Role.RadioButton, label = name, depth = PrismMotion.PressDepthLarge, shape = shape, onClick = onClick)
            .semantics { selected = shown }
            .padding(horizontal = PrismSpace.s, vertical = PrismSpace.xs),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(profile, 40.dp, problem, ring = accountColour(id))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
            PrismText(name, style = Prism.type.headline, maxLines = 1)
            val who = profile
            val wrong = problem
            when {
                who != null && wrong != null -> Note(wrong.label, color = PrismColors.Fault)
                who != null -> Note(listOfNotNull(who.username.takeIf { it.isNotBlank() }?.let { "@$it" }, when {
                    !cloud.signedIn || phase is CloudPhase.Ready -> null
                    phase is CloudPhase.Unlock -> "Needs its passphrase"
                    // N-306: an account not on screen with nothing to do closes its Telegram client.
                    phase == CloudPhase.Starting && !shown -> "Asleep"
                    else -> "Opening…"
                }).joinToString(" · ").ifBlank { "No username" })
                else -> Note("Sign-in not finished")
            }
        }
        if (shown) Box(Modifier.size(CHOICE_MARK).clip(CircleShape).background(PrismColors.Accent), contentAlignment = Alignment.Center) {
            PrismIcon(R.drawable.ic_check, null, size = 14.dp, tint = PrismColors.OnAccent)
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
    if (id == null) { toast?.show("PRISM keeps up to ${CloudAccounts.MAX} accounts. Sign out of one first.", error = true); return null }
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
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Avatar(null, 40.dp, ring = accountColour(cloud.accountId))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
                PrismText("Adding an account", style = Prism.type.headline)
                Note("Sign in with another Telegram account. Your other accounts stay signed in.")
            }
        }
        GlassButton("Cancel", ::cancel, Modifier.fillMaxWidth(), icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
    }
}

/**
 * rc33 (N-305 Part B: "the page swaps to the same place in the other account (its home if the folder isn't there)"):
 * [place] in [from]'s cloud as the same place in [to]'s. A folder is found by its path of names from the top; a kind
 * ("kind:videos") or the home is the same everywhere; anything else (an album, the upload picker, a folder that isn't
 * there) is the home.
 */
internal fun samePlace(place: String, from: CloudIndex?, to: CloudIndex?, home: String): String {
    if (place == home || place.startsWith("kind:")) return place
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
