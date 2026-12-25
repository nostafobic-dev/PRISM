// Cloud › the Safe's screens: set up, locked, forgot, delete, settings, change PIN/password,
// copy or move into the Safe, move between Cloud and Safe. Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.qefto

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.cloud.SafeLock
import dev.nostafobic.qefto.cloud.SafePhase
import dev.nostafobic.qefto.cloud.changeSafeSecret
import dev.nostafobic.qefto.cloud.deleteSafe
import dev.nostafobic.qefto.cloud.engineFor
import dev.nostafobic.qefto.cloud.fingerprintOn
import dev.nostafobic.qefto.cloud.lockSafe
import dev.nostafobic.qefto.cloud.moveAcross
import dev.nostafobic.qefto.cloud.openRememberedSafe
import dev.nostafobic.qefto.cloud.refresh
import dev.nostafobic.qefto.cloud.safeFingerprint
import dev.nostafobic.qefto.cloud.safeRemembered
import dev.nostafobic.qefto.cloud.safeScreenLock
import dev.nostafobic.qefto.cloud.safeUsesPin
import dev.nostafobic.qefto.cloud.setFingerprint
import dev.nostafobic.qefto.cloud.setSafeFingerprint
import dev.nostafobic.qefto.cloud.setSafeScreenLock
import dev.nostafobic.qefto.cloud.setStrict
import dev.nostafobic.qefto.cloud.setupSafe
import dev.nostafobic.qefto.cloud.strict
import dev.nostafobic.qefto.cloud.unlockSafe
import dev.nostafobic.qefto.cloud.unlockSafeWithFingerprint
import dev.nostafobic.qefto.cloud.unlockSafeWithRecovery
import dev.nostafobic.qefto.cloud.safeRecoverySaved
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.buttonClickable
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassDivider
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.PinField
import dev.nostafobic.qefto.design.SecretEntry
import dev.nostafobic.qefto.design.SecretSlot
import dev.nostafobic.qefto.design.GlassSegmented
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.NoteUnder
import dev.nostafobic.qefto.design.ViewSwitch
import dev.nostafobic.qefto.design.WarningNote
import dev.nostafobic.qefto.design.ErrorNote
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.SectionTitle
import dev.nostafobic.qefto.design.ToggleRow
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.flow.first

/** The Safe's page while it isn't open. [shut]: it has just been locked here, so its padlock shuts before anything is asked (376). */
@Composable
internal fun SafeGate(cloud: Cloud, phase: SafePhase, shut: Boolean = false) {
    // rc28 (owner: "typing a wrong pin automatically switches to password and says it's a wrong password"): the PIN pad or
    // the keyboard is chosen here, above the phases, so it outlives "Unlocking…" (which takes the locked page away; the
    // choice used to live on that page and went back to what this phone remembers, the keyboard until a PIN has opened it).
    var usePin by rememberSaveable { mutableStateOf(cloud.safeUsesPin) }
    // 2.0.1 part 5: a Safe that asks to be opened is set up, so its tip has done its job.
    if (phase is SafePhase.Locked) {
        val context = androidx.compose.ui.platform.LocalContext.current
        androidx.compose.runtime.LaunchedEffect(Unit) { Tips.used(context, "safe") }
    }
    // 376: one step gives way to the next ("Unlocking…", the PIN again after a wrong one), and the card glides to its height.
    ViewSwitch(phase, label = "Safe gate", key = { it::class }) { phase -> when (phase) {
        SafePhase.Checking -> Working(tr("Looking for your Safe…"))
        is SafePhase.Working -> Working(stepText(phase.step))
        SafePhase.NotSetUp -> SafeSetup(cloud)
        is SafePhase.Recovery -> RecoveryStep(phase.key, tr("The Safe's recovery key"), tr("If you forget the Safe's passphrase, this key is the only way back in."), cloud::safeRecoverySaved)
        is SafePhase.Locked -> SafeLocked(cloud, phase.error, usePin, shut) { usePin = it }
        is SafePhase.Failed -> GlassPanel {
            SectionTitle(tr("The Safe couldn't be set up"))
            ErrorNote(told(phase.message))
            GlassButton(tr("Try again"), { cloud.lockSafe(); cloud.refresh() })
        }
        SafePhase.Open -> Unit
    } }
}

/**
 * The pad's key size on the Safe's pages (beta21): everything else on the page ([reserved], not counting Android's
 * bars) and the pad fit on the screen, so nobody scrolls (and taps a wrong digit) to reach it.
 */
@Composable
private fun safePadKey(reserved: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height
    val bars = WindowInsets.systemBars.asPaddingValues()
    val screen = with(density) { window.toDp() } - bars.calculateTopPadding() - bars.calculateBottomPadding()
    return dev.nostafobic.qefto.design.padKeyFor(screen, reserved)
}

/** What the Safe is, behind the (i) next to its title (beta21: it used to fill the setup page). */
@Composable
internal fun SafeInfoDialog(close: () -> Unit) {
    GlassDialog(close, tr("About the Safe"), actions = { GlassButton(tr("Got it"), close, kind = ButtonKind.Primary) }) {
        Feature(R.drawable.ic_key, tr("Its own PIN or password"), tr("Different from your cloud's. Even someone who knows your cloud passphrase can't open the Safe."))
        Feature(R.drawable.ic_fingerprint, tr("Fingerprint on this phone"), tr("Turn it on in the Safe's settings and this phone opens the Safe with your fingerprint. The PIN or password always works too."))
        Feature(R.drawable.ic_lock, tr("Stays private on the phone"), tr("No screenshots while it's open. Photos open inside Qefto only, and it locks when you leave."))
        Note(tr("A PIN is quick but easier to guess than a password for someone who gets into your Telegram. Nobody can reset either: after setting one up you get a recovery key to keep."))
    }
}

@Composable
private fun SafeSetup(cloud: Cloud) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    // beta11: a 6-digit PIN on the number pad, or a password. Either can be switched later in Safe settings.
    var usePin by rememberSaveable { mutableStateOf(true) }
    var confirming by remember { mutableStateOf(false) }
    var shake by remember { mutableStateOf(0) }
    val key = safePadKey(452.dp)
    // beta21: no explanations above the pad (they're behind the (i) by the title), so the pad needs no scrolling.
    GlassPanel(spacing = QeftoSpace.m) {
        GlassSegmented(listOf(true to tr("6-digit PIN"), false to tr("Password")), usePin, { usePin = it; first = ""; second = ""; confirming = false }, Modifier.fillMaxWidth())
        // 373: the pad and the keyboard take each other's place, as on the locked Safe.
        ViewSwitch(usePin, label = "Safe setup", forward = { _, to -> !to }) { pin ->
        Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        if (pin) {
            QeftoText(if (!confirming) tr("Choose a 6-digit PIN") else tr("Type the same PIN again"), style = Qefto.type.headline,
                modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            if (!confirming) PinField(first, { first = it }, onDone = { confirming = true }, keySize = key)
            else PinField(second, { second = it }, shake = shake, keySize = key, onDone = { again ->
                if (again == first) { cloud.setupSafe(first.toCharArray(), pin = true); first = ""; second = "" }
                else { second = ""; shake++ }
            })
        } else {
            // beta20: typed on QEFTO's own keyboard unless the user picks the phone's (with a warning for other companies' keyboards).
            val ready = first.length >= 8 && first == second
            SecretEntry(listOf(SecretSlot(tr("Safe password"), first, { first = it }), SecretSlot(tr("Type it again"), second, { second = it })),
                tr("Set up"), ready = ready, onDone = { if (ready) { cloud.setupSafe(first.toCharArray()); first = ""; second = "" } })
            val mismatch = second.length >= first.length && second.isNotEmpty() && second != first
            Note(when {
                mismatch -> tr("The two don't match.")
                first.length < 8 -> tr("At least 8 characters.")
                else -> tr("You'll get a recovery key next.")
            }, if (mismatch) QeftoColors.Caution else QeftoColors.Muted)
        }
        }
        }
    }
}

@Composable
private fun SafeLocked(cloud: Cloud, error: String, usePin: Boolean, shut: Boolean, choosePin: (Boolean) -> Unit) {
    val context = LocalContext.current
    var secret by remember { mutableStateOf("") }
    var recovery by rememberSaveable { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    val canFinger = remember { SafeLock.available(context) } && cloud.safeFingerprint
    // N-401: the phone's screen lock too, once the person turned that on.
    val canLock = remember { SafeLock.screenLock(context) } && cloud.safeScreenLock
    // beta21: a fingerprint opens the Safe, or its own PIN or password. In "ask for both" mode the fingerprint comes
    // after the PIN instead.
    val finger: (() -> Unit)? = when {
        !(canFinger || canLock) || cloud.strict -> null
        cloud.safeRemembered -> ({ cloud.openRememberedSafe(context) })
        canFinger && cloud.fingerprintOn -> ({ cloud.unlockSafeWithFingerprint(context) })
        else -> null
    }
    // Ask for the fingerprint straight away, once, like a phone's lock screen. 376: just locked, once that has been seen
    // (Android's prompt came up over it).
    val still = dev.nostafobic.qefto.design.rememberReducedMotion()
    LaunchedEffect(Unit) {
        if (shut && !still) kotlinx.coroutines.delay(dev.nostafobic.qefto.design.LOCK_TURN_MS.toLong())
        if (error.isEmpty() && !recovery) finger?.invoke()
    }
    // beta80 (owner: a Safe set up with a 6-digit PIN "asks for password" on another phone, which "keeps hackers in
    // confusion, but the user gets confused too"): the PIN pad or the keyboard can be chosen here. Which one the Safe uses
    // isn't stored in the cloud (that would tell anyone it's six digits); what opens it is remembered on this phone.
    // rc28: chosen in [SafeGate] ([usePin], [choosePin]).
    val word = if (usePin) tr("PIN") else tr("password")
    // beta22: the fingerprint as on a Pixel's lock screen: thin ridges on the pad, no button around them.
    val fingerKey: @Composable () -> Unit = {
        // 2.1.0 buttons (N-340): a press tints the circle round it, as the pad's keys.
        val label = when { !canLock -> tr("Unlock with fingerprint"); canFinger -> tr("Unlock with fingerprint or screen lock"); else -> tr("Unlock with the phone's screen lock") }
        Box(Modifier.size(56.dp).buttonClickable(RoundedCornerShape(QeftoRadius.fab), label = label) { finger?.invoke() },
            contentAlignment = Alignment.Center) { QeftoIcon(if (canFinger) R.drawable.ic_fingerprint else R.drawable.ic_phone, null, size = if (canFinger) 38.dp else 32.dp, tint = QeftoColors.White) }
    }
    // 373: the PIN, the password and the recovery key slide into each other's place, and the card glides to the new height.
    val way = when { recovery -> SafeWay.Recovery; usePin -> SafeWay.Pin; else -> SafeWay.Password }
    // An error is about the way it was made with: it goes once another one is chosen ("Wrong PIN" was said of a PIN nobody had typed).
    var old by remember(error) { mutableStateOf(false) }
    GlassPanel {
        ViewSwitch(way, label = "Safe", forward = { from, to -> to > from }) { by ->
        Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
            QeftoIcon(R.drawable.ic_lock, null, size = 18.dp, tint = QeftoColors.Muted)
            Column(Modifier.weight(1f)) {
                QeftoText(tr("Enter the Safe's {}", tr(by.word)), style = Qefto.type.headline)
                if (cloud.strict && cloud.fingerprintOn && by != SafeWay.Recovery) Note(tr("Then confirm with your fingerprint."))
            }
            // With a password, the fingerprint button sits by the heading (with a PIN it's on the pad, left of 0).
            if (finger != null && by != SafeWay.Pin) fingerKey()
        }
        val wrong = if (by != way || old) "" else if (by == SafeWay.Recovery) told(error) else told(error).replace(tr("passphrase"), tr(by.word))
        NoteUnder(wrong) {
            when (by) {
                SafeWay.Pin -> PinField(secret, { secret = it }, shake = wrong.hashCode(), keySize = safePadKey(472.dp),
                    corner = if (finger != null) fingerKey else null, onDone = { pin -> old = false; cloud.unlockSafe(pin.toCharArray(), context); secret = "" })
                SafeWay.Password -> SecretEntry(listOf(SecretSlot(tr("Safe password"), secret, { secret = it })), tr("Unlock"), ready = secret.isNotEmpty(),
                    onDone = { old = false; cloud.unlockSafe(secret.toCharArray(), context); secret = "" })
                SafeWay.Recovery -> SecretEntry(listOf(SecretSlot(tr("Recovery key"), code, { code = it }, hidden = false)), tr("Unlock"), ready = code.length >= 32,
                    onDone = { old = false; cloud.unlockSafeWithRecovery(code) }, accept = { c -> c.uppercaseChar().takeIf { it in 'A'..'Z' || it in '0'..'9' || it == '-' } },
                    maxLength = 48, upper = true, monospace = true)
            }
        }
        if (by != SafeWay.Recovery) GlassButton(if (by == SafeWay.Pin) tr("Use password instead") else tr("Use PIN instead"), { choosePin(!usePin); secret = ""; old = true },
            icon = if (by == SafeWay.Pin) R.drawable.ic_edit else R.drawable.ic_keypad, kind = ButtonKind.Chip)
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            GlassButton(if (by == SafeWay.Recovery) tr("Use the {}", word) else tr("Recovery key"), { recovery = !recovery; old = true }, icon = if (by == SafeWay.Recovery) null else R.drawable.ic_key, kind = ButtonKind.Link)
            ForgotSafe(cloud, word)
        }
        }
        }
    }
}

/** The ways into a locked Safe, in the order they slide (373), and what each is called. */
private enum class SafeWay(val word: String) { Pin(msg("PIN")), Password(msg("password")), Recovery(msg("recovery key")) }

/** For a Safe whose PIN or password and recovery key are lost (beta19): the only way out is to delete it. */
@Composable
private fun ForgotSafe(cloud: Cloud, word: String) {
    var asking by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    GlassButton(tr("Forgot it?"), { asking = true }, icon = dev.nostafobic.qefto.R.drawable.ic_key, kind = ButtonKind.Link)
    if (asking) GlassDialog({ asking = false }, tr("Forgot the {}?", word), actions = {
        GlassButton(tr("Cancel"), { asking = false }, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(tr("Delete the Safe"), { asking = false; deleting = true }, kind = ButtonKind.Danger)
    }) {
        Note(tr("The recovery key you got when you set up the Safe opens it too: tap Recovery key."))
        Note(tr("Lost both? Then nobody can open the Safe, not even Qefto. You can delete it and set up a new one."))
    }
    if (deleting) DeleteSafeDialog(cloud) { deleting = false }
}

/** Deleting the Safe (beta19): a plain warning, typing DELETE, then the phone's screen lock when it has one. */
@Composable
private fun DeleteSafeDialog(cloud: Cloud, close: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var typed by remember { mutableStateOf("") }
    GlassDialog(onDismiss = close, title = tr("Delete the Safe?"), actions = {
        GlassButton(tr("Cancel"), close, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(tr("Delete"), {
            SafeLock.confirm(context, tr("Delete the Safe")) { ok, _ ->
                if (ok) {
                    close()
                    cloud.deleteSafe { error -> toast.show(error?.let(::told) ?: tr("The Safe was deleted. You can set up a new one."), error = error != null) }
                }
            }
        }, kind = ButtonKind.Danger, enabled = typed.trim() == "DELETE")
    }) {
        ErrorNote(tr("Every file in the Safe is deleted from your Telegram for good. Nobody can bring them back: not with the PIN, the password or the recovery key."))
        Note(tr("Your main cloud isn't touched. Afterwards you can set up a new Safe."))
        GlassField(typed, { typed = it.take(12) }, Modifier.fillMaxWidth(), label = tr("Type DELETE to confirm"),
            keyboardOptions = KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Characters, autoCorrectEnabled = false))
    }
}

/** The Safe's settings (beta21: behind the gear in the open Safe, no longer in the Cloud side's Settings). */
@Composable
internal fun SafeSettingsDialog(cloud: Cloud, close: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var finger by remember { mutableStateOf(cloud.safeFingerprint) }
    var strict by remember { mutableStateOf(cloud.strict) }
    var screenLock by remember { mutableStateOf(cloud.safeScreenLock) }
    val canUse = remember { SafeLock.available(context) }
    val canLock = remember { SafeLock.screenLock(context) }
    var changing by remember { mutableStateOf<Boolean?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val word = if (cloud.safeUsesPin) tr("PIN") else tr("password")
    // rc16: unlocking and the Safe's own actions each their own card (the owner's sectioned layout, N-282).
    GlassDialog(close, tr("Safe settings"), actions = { GlassButton(tr("Done"), close, kind = ButtonKind.Primary) }, sectioned = true) {
        dev.nostafobic.qefto.design.SectionCard(tr("Unlocking"), icon = R.drawable.ic_fingerprint) {
        // N-401: the phone's own lock is a second switch, off until turned on. "Ask for both" leaves no room for it.
        val lockRow: @Composable () -> Unit = {
            ToggleRow(tr("Unlock with the phone's screen lock"), tr("Your phone's PIN, pattern or password. Anyone who knows it can open the Safe."), screenLock, { on ->
                cloud.setSafeScreenLock(on) { error -> cloud.setSafeScreenLock(false); screenLock = false; toast.show(told(error), error = true) }
                screenLock = cloud.safeScreenLock
                toast.show(when {
                    screenLock -> tr("The phone's screen lock opens the Safe too")
                    finger -> tr("The phone's screen lock no longer opens the Safe")
                    else -> tr("The Safe asks for the {} every time", word)
                })
            })
        }
        if (canUse) {
            dev.nostafobic.qefto.design.Unfold(canLock && !strict, above = {
            dev.nostafobic.qefto.design.Unfold(finger, above = {
                ToggleRow(tr("Unlock with fingerprint"), tr("On this phone only. The {} always works too.", word), finger, { on ->
                    cloud.setSafeFingerprint(on) { error -> cloud.setSafeFingerprint(false); finger = false; toast.show(told(error), error = true) }
                    finger = cloud.safeFingerprint; strict = cloud.strict
                    toast.show(when {
                        on -> tr("The Safe opens with your fingerprint on this phone")
                        screenLock -> tr("The Safe asks for the {} or the phone's screen lock", word)
                        else -> tr("The Safe asks for the {} every time", word)
                    })
                })
            }) {
                ToggleRow(tr("Ask for both"), tr("The {} and then your fingerprint, every time, for extra caution.", word), strict, { on ->
                    if (!on) { cloud.setStrict(false); strict = false }
                    else cloud.setFingerprint(context, true) { error ->
                        if (error != null) toast.show(told(error), error = true) else { cloud.setStrict(true); strict = true; screenLock = false }
                    }
                })
            }
            }) { lockRow() }
        } else if (canLock && !strict) lockRow()
        Note(if (canUse || screenLock) tr("The Safe's key is kept sealed by Android's Keystore and opens only in the ways turned on here. A new phone, or Qefto after reinstalling, asks for the {} once.", word)
            else tr("Fingerprint unlock needs a fingerprint set up in Android's settings. Until then the Safe asks for its {}.", word))
        }
        dev.nostafobic.qefto.design.SectionCard(tr("The Safe"), detail = if (cloud.safeUsesPin) tr("Opens with a 6-digit PIN") else tr("Opens with a password"),
            icon = R.drawable.ic_lock_folder) {
            GlassButton(if (cloud.safeUsesPin) tr("Switch to a password") else tr("Switch to a 6-digit PIN"), { changing = !cloud.safeUsesPin },
                Modifier.fillMaxWidth(), icon = R.drawable.ic_key)
            GlassButton(tr("Lock now"), { close(); cloud.lockSafe() }, Modifier.fillMaxWidth(), icon = R.drawable.ic_lock)
            GlassButton(tr("Delete the Safe"), { deleting = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_trash, kind = ButtonKind.Danger)
        }
    }
    changing?.let { toPin -> ChangeSafeSecret(cloud, toPin) { changing = null } }
    if (deleting) DeleteSafeDialog(cloud) { deleting = false; close() }
}

// -------------------------------------------------------------------------------------------------
// The Cloud Explorer (beta34): the Files side's explorer, exploring the cloud
// -------------------------------------------------------------------------------------------------

/** Copy or Move into the Safe (beta23; beta88 for folders too): Move removes each original once it's stored. */
@Composable
internal fun SafeCopyOrMove(what: String, dismiss: () -> Unit, copy: () -> Unit, move: () -> Unit, done: () -> Unit, folders: Boolean = false) {
    GlassDialog(dismiss, tr("Add {} to the Safe", what), actions = {
        GlassButton(tr("Cancel"), dismiss, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(tr("Copy"), { copy(); done() })
        GlassButton(tr("Move"), { move(); done() }, kind = ButtonKind.Primary)
    }) {
        Note(tr("Move removes each original from the phone once it's safely stored in the Safe. Copy leaves the originals where they are."))
        if (folders) Note(tr("Folders keep their folders inside. Hidden files are left out."))
    }
}

/**
 * beta88 (owner: "there is no option to move a folder/file from cloud → private safe in the cloud explorer"; chose Move,
 * the other way too, "but let the user know what's happening"): [ids] from [from] into a folder of [to]. First the
 * folder there, then what will happen (each file comes down to this phone and goes up again with the other key; the
 * original is deleted only after), then it runs as transfers, shown on Backup.
 */
@Composable
internal fun MoveAcross(cloud: Cloud, ids: List<String>, from: CloudSpace, to: CloudSpace, close: () -> Unit, started: () -> Unit = {}) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val fly = dev.nostafobic.qefto.design.LocalFlyFx.current
    val view = androidx.compose.ui.platform.LocalView.current
    val toSafe = to == CloudSpace.Safe
    var into by remember { mutableStateOf<String?>(null) }
    val index = cloud.engineFor(from)?.index
    // What's moving: every file, in folders too, and how big they are together.
    val files = remember(ids) {
        ids.mapNotNull { index?.get(it) }.flatMap { n -> if (n.folder) index?.descendants(n.id).orEmpty().mapNotNull { index?.get(it) } else listOf(n) }.filter { !it.folder }
    }
    val label = ids.singleOrNull()?.let { index?.get(it)?.name } ?: tr("{} items", ids.size)
    val target = into
    if (target == null) {
        CloudFolderPicker(cloud, to, emptyList(), CloudIndex.ROOT, close, title = if (toSafe) tr("Move to the Safe") else tr("Move to the cloud"), across = true) { into = it }
        return
    }
    val plain = !toSafe && cloud.engineFor(to)?.index?.encrypts(target) == false
    GlassDialog(close, if (toSafe) tr("Move {} to the Safe?", label) else tr("Move {} to your cloud?", label), actions = {
        GlassButton(tr("Back"), { into = null }, icon = R.drawable.ic_chevron_back, kind = ButtonKind.Quiet)
        GlassButton(tr("Move"), {
            close(); started()
            fly.fly(if (toSafe) R.drawable.ic_lock else R.drawable.ic_cloud_upload, "tab:cloud-backup")
            toast.show(if (toSafe) tr("Moving {} to the Safe. Backup shows how far it's got.", label) else tr("Moving {} to your cloud. Backup shows how far it's got.", label))
            cloud.moveAcross(ids, from, to, target) { moved, failed ->
                if (failed == 0) { dev.nostafobic.qefto.design.QeftoHaptics.confirm(view); toast.show(if (toSafe) tr("Moved {} to the Safe", label) else tr("Moved {} to your cloud", label)) }
                else toast.show((if (failed == 1) tr("Moved {}. {} couldn't move and stayed where it was; Backup says why.", moved, failed) else tr("Moved {}. {} couldn't move and stayed where they were; Backup says why.", moved, failed)), error = true)
            }
        }, kind = ButtonKind.Primary)
    }) {
        Note(if (toSafe) tr("Telegram can't change how a file is locked where it is. So Qefto downloads each file to this phone, uploads it again encrypted with the Safe's key, and only then deletes it from your cloud.")
            else tr("Qefto downloads each file from the Safe to this phone, uploads it again into your cloud, and only then deletes it from the Safe."))
        if (plain) WarningNote(tr("The folder you picked keeps files as they are: they won't be encrypted in your cloud."))
        if (files.isNotEmpty()) num(Formatter.formatShortFileSize(context, files.sumOf { it.size })).let { size ->
            Note(if (files.size == 1) tr("1 file, {}: it takes about as long as downloading and uploading it. It carries on if you leave this screen or Qefto.", size)
                else tr("{} files, {}: it takes about as long as downloading and uploading them. It carries on if you leave this screen or Qefto.", files.size, size))
        }
        Note(tr("A file that can't move stays where it was. Folders come along with what's inside."))
    }
}

/** A new PIN or password for the open Safe (beta11). */
@Composable
private fun ChangeSafeSecret(cloud: Cloud, pin: Boolean, dismiss: () -> Unit) {
    val toast = LocalToast.current
    var value by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    GlassDialog(dismiss, if (pin) tr("New 6-digit PIN") else tr("New password"), actions = {
        GlassButton(tr("Cancel"), dismiss, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        if (!pin) GlassButton(tr("Save"), {
            busy = true
            cloud.changeSafeSecret(value.toCharArray(), false) { error -> busy = false; if (error == null) { toast.show(tr("The Safe now opens with the new password")); dismiss() } else toast.show(told(error), error = true) }
        }, kind = ButtonKind.Primary, enabled = value.length >= 8 && !busy)
    }) {
        if (pin) PinField(value, { value = it }, onDone = { digits ->
            busy = true
            cloud.changeSafeSecret(digits.toCharArray(), true) { error -> busy = false; if (error == null) { toast.show(tr("The Safe now opens with the new PIN")); dismiss() } else toast.show(told(error), error = true) }
        })
        else SecretEntry(listOf(SecretSlot(tr("New password"), value, { value = it })), tr("Save"), ready = value.length >= 8 && !busy, onDone = {
            busy = true
            cloud.changeSafeSecret(value.toCharArray(), false) { error -> busy = false; if (error == null) { toast.show(tr("The Safe now opens with the new password")); dismiss() } else toast.show(told(error), error = true) }
        })
        if (busy) GlassProgress(null)
        Note(tr("The Safe's files stay as they are, and your recovery key keeps working."))
    }
}
