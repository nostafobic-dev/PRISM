// Cloud › passphrase: a new passphrase, the recovery key, unlock, forgot it, start over.
// Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.qefto

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.sp
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.SafeLock
import dev.nostafobic.qefto.cloud.create
import dev.nostafobic.qefto.cloud.startOver
import dev.nostafobic.qefto.cloud.unlock
import dev.nostafobic.qefto.cloud.unlockWithRecovery
import dev.nostafobic.qefto.cloud.logout
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.ErrorNote
import dev.nostafobic.qefto.design.NoteUnder
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.SectionTitle
import dev.nostafobic.qefto.design.ToggleRow
import dev.nostafobic.qefto.design.ViewSwitch
import dev.nostafobic.qefto.design.glass
import kotlinx.coroutines.flow.first

@Composable
internal fun NewPassphraseStep(cloud: Cloud, error: String) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val strength = when {
        first.length < 8 -> "Too short"
        first.length < 12 -> "OK. Longer is stronger"
        first.length < 16 -> "Good"
        else -> "Strong"
    }
    GlassPanel {
        SectionTitle("Protect your cloud")
        Note("Choose a passphrase. It encrypts your files and folder names on this phone before anything is uploaded. Nobody can reset it, which is what keeps your files private. A short sentence is easy to remember and hard to guess.")
        GlassField(first, { first = it.take(256) }, Modifier.fillMaxWidth(), label = "Passphrase", visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
        // Nothing is "wrong" before anything is typed: a neutral hint first, the strength once there's a passphrase.
        if (first.isEmpty()) Note("At least 8 characters. A short sentence works well.")
        else Note(strength, if (first.length < 8) QeftoColors.Muted else QeftoColors.Success)
        // Only once the second one is as long as the first: not while it's still being typed.
        val differ = second.length >= first.length && second.isNotEmpty() && second != first
        NoteUnder(if (differ) "The two don't match." else error) {
            GlassField(second, { second = it.take(256) }, Modifier.fillMaxWidth(), label = "Type it again", visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false), isError = differ)
        }
        GlassButton("Create my cloud", { cloud.create(first.toCharArray()); first = ""; second = "" }, Modifier.fillMaxWidth(),
            kind = ButtonKind.Primary, enabled = first.length >= 8 && first == second)
    }
}

@Composable
internal fun RecoveryStep(key: String, title: String = "Your recovery key", what: String = "your passphrase", onDone: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var saved by remember { mutableStateOf(false) }
    GlassPanel {
        SectionTitle(title)
        Note("If you forget $what, this key is the only way back in. Write it down or store it somewhere safe, away from this phone. It's shown only this once.")
        QeftoText(key, Modifier.fillMaxWidth().glass(RoundedCornerShape(QeftoRadius.control), GlassStyle.Tinted).padding(QeftoSpace.l),
            style = Qefto.type.headline.copy(fontFamily = FontFamily.Monospace, letterSpacing = 1.sp, lineHeight = 26.sp))
        dev.nostafobic.qefto.design.ButtonRow {
            GlassButton("Copy", {
                val clip = ClipData.newPlainText("Qefto recovery key", key)
                // Android 13+: keep the key out of the clipboard preview.
                if (Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                toast.show("Copied. Paste it somewhere safe, then clear your clipboard.")
            }, Modifier.weight(1f), icon = R.drawable.ic_copy)
            GlassButton("Save as text", {
                runCatching {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "Qefto Cloud recovery key: $key"), "Save recovery key"))
                }
            }, Modifier.weight(1f), icon = R.drawable.ic_link)
        }
        ToggleRow("I saved my recovery key", "You can't see it again later.", saved, { saved = it })
        GlassButton("Continue", onDone, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = saved)
    }
}

@Composable
internal fun UnlockStep(cloud: Cloud, error: String) {
    var passphrase by remember { mutableStateOf("") }
    var recovery by rememberSaveable { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    GlassPanel {
        SectionTitle("Unlock your cloud")
        Note("This Telegram account already has a Qefto Cloud. Enter its passphrase to open it on this phone.")
        // 373: as the locked Safe's ways do.
        ViewSwitch(recovery, label = "Unlock", forward = { _, to -> to }) { byKey ->
        Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        if (!byKey) {
            NoteUnder(error) {
                GlassField(passphrase, { passphrase = it }, Modifier.fillMaxWidth(), label = "Passphrase", visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
            }
            GlassButton("Unlock", { cloud.unlock(passphrase.toCharArray()); passphrase = "" }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = passphrase.isNotEmpty())
            GlassButton("Use my recovery key", { recovery = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_key, kind = ButtonKind.Link)
        } else {
            NoteUnder(error) {
                GlassField(code, { code = it.uppercase().take(48) }, Modifier.fillMaxWidth(), label = "Recovery key", placeholder = "XXXX-XXXX-XXXX-…",
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false), textStyle = Qefto.type.body.copy(fontFamily = FontFamily.Monospace))
            }
            GlassButton("Unlock with recovery key", { cloud.unlockWithRecovery(code) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = code.length >= 32)
            GlassButton("Use my passphrase", { recovery = false }, Modifier.fillMaxWidth(), icon = dev.nostafobic.qefto.R.drawable.ic_key, kind = ButtonKind.Link)
        }
        }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassButton("Sign out of Telegram", cloud::logout, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Danger)
            Box(Modifier.weight(1f))
            ForgotCloud(cloud) { recovery = true }
        }
    }
}

/**
 * For a cloud whose passphrase and recovery key are both lost (beta80): first a reminder of the recovery key, then a
 * strict warning where the old channel can be kept (renamed) or deleted, DELETE typed, and the phone's lock confirmed.
 */
@Composable
private fun ForgotCloud(cloud: Cloud, useRecovery: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    var starting by remember { mutableStateOf(false) }
    GlassButton("Forgot it?", { asking = true }, icon = dev.nostafobic.qefto.R.drawable.ic_key, kind = ButtonKind.Link)
    if (asking) GlassDialog({ asking = false }, "Forgot the passphrase?", actions = {
        GlassButton("Cancel", { asking = false }, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Start over…", { asking = false; starting = true }, kind = ButtonKind.Danger)
    }) {
        Note("The recovery key you got when you set up the cloud opens it too.")
        GlassButton("Use my recovery key", { asking = false; useRecovery() }, icon = dev.nostafobic.qefto.R.drawable.ic_key, kind = ButtonKind.Link)
        Note("Lost both? Then nobody can open this cloud, not even Qefto. You can start over with a new, empty cloud.")
    }
    if (starting) StartOverDialog(cloud) { starting = false }
}

@Composable
private fun StartOverDialog(cloud: Cloud, close: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var typed by remember { mutableStateOf("") }
    var keep by remember { mutableStateOf(false) }
    // rc33: with two or more accounts, which account's cloud starts over (the others aren't touched).
    val named = accountNamed(cloud)
    GlassDialog(onDismiss = close, title = if (named != null) "Start over $named's cloud?" else "Start over with a new cloud?", actions = {
        GlassButton("Cancel", close, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Start over", {
            SafeLock.confirm(context, "Start over with a new cloud") { ok, _ ->
                if (ok) {
                    close()
                    cloud.startOver(keep) { error ->
                        toast.show(error ?: if (keep) "Old cloud kept in Telegram as \"Qefto Cloud (old)\". Choose a passphrase for the new one."
                            else "Old cloud deleted. Choose a passphrase for the new one.", error = error != null)
                    }
                }
            }
        }, kind = ButtonKind.Danger, enabled = typed.trim() == "DELETE")
    }) {
        ErrorNote("This can't be undone. Qefto loses every file in this cloud and in its Safe, on every phone. Encrypted files can't be opened by anyone without the passphrase or the recovery key.")
        if (named != null) Note("Only $named's cloud starts over. Your other accounts and their clouds aren't touched.")
        ToggleRow("Keep the old channel in Telegram",
            if (keep) "It's renamed \"Qefto Cloud (old)\" and Qefto stops opening it. Files from normal folders can still be saved from it in Telegram."
            else "Off: the Qefto Cloud channel and everything in it is deleted from your Telegram.", keep, { keep = it })
        GlassField(typed, { typed = it.take(12) }, Modifier.fillMaxWidth(), label = "Type DELETE to confirm",
            keyboardOptions = KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Characters, autoCorrectEnabled = false))
    }
}

// -------------------------------------------------------------------------------------------------
// Files
// -------------------------------------------------------------------------------------------------
