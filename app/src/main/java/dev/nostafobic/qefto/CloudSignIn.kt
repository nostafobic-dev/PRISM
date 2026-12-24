// Cloud › sign-in: the Connect screen, the setup flow and its steps (welcome, consent, app ID, phone,
// country, code, password, QR), signed out. Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.qefto

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudPhase
import dev.nostafobic.qefto.cloud.code
import dev.nostafobic.qefto.cloud.connect
import dev.nostafobic.qefto.cloud.email
import dev.nostafobic.qefto.cloud.emailCode
import dev.nostafobic.qefto.cloud.password
import dev.nostafobic.qefto.cloud.phone
import dev.nostafobic.qefto.cloud.saveAppId
import dev.nostafobic.qefto.cloud.logout
import dev.nostafobic.qefto.cloud.qr
import dev.nostafobic.qefto.cloud.recoverySaved
import dev.nostafobic.qefto.cloud.retry
import dev.nostafobic.qefto.cloud.usePhoneInstead
import dev.nostafobic.qefto.cloud.backToPhone
import dev.nostafobic.qefto.cloud.forgotPassword
import dev.nostafobic.qefto.cloud.recoveryCode
import dev.nostafobic.qefto.cloud.resetPassword
import dev.nostafobic.qefto.cloud.cancelForgot
import dev.nostafobic.qefto.cloud.NO_RECOVERY
import dev.nostafobic.qefto.cloud.PasswordReset
import dev.nostafobic.qefto.cloud.shown
import dev.nostafobic.qefto.design.latinDigits
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.softEdges
import dev.nostafobic.qefto.design.ButtonRow
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.EmptyState
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.NoteUnder
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.SectionTitle
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.design.trAs
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.PageIntro
import dev.nostafobic.qefto.ui.shell.QeftoPage
import kotlinx.coroutines.flow.first

@Composable
internal fun CloudGate(title: String, connect: () -> Unit) {
    QeftoPage {
        LargeTitle(title)
        EmptyState(R.drawable.ic_cloud, tr("Connect Qefto Cloud first"), tr("Sign in with your Telegram and unlock your cloud on the Cloud tab.")) {
            GlassButton(tr("Connect"), connect, icon = R.drawable.ic_cloud, kind = ButtonKind.Primary)
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Setup
// -------------------------------------------------------------------------------------------------

/** Where each setup step sits in the flow, so moving between them slides forwards or back. */
private fun stepOrder(phase: CloudPhase): Int = when (phase) {
    CloudPhase.Off -> 0
    is CloudPhase.AppId -> 1
    CloudPhase.Starting -> 2
    is CloudPhase.Phone, is CloudPhase.Qr -> 3
    is CloudPhase.Code -> 4
    is CloudPhase.Password, is CloudPhase.Email, is CloudPhase.EmailCode -> 5
    CloudPhase.NoAccount -> 5
    is CloudPhase.Preparing -> 6
    is CloudPhase.NewPassphrase, is CloudPhase.Unlock -> 7
    is CloudPhase.Recovery -> 8
    is CloudPhase.Failed -> 9
    is CloudPhase.SignedOut -> 1
    is CloudPhase.Ready -> 10
}

@Composable
internal fun CloudSetup(cloud: Cloud, phase: CloudPhase) {
    var consent by remember { mutableStateOf(false) }
    QeftoPage {
        // rc33 (N-305 Part B): the account chip (another account while this one starts or signs in), and Cancel while adding one.
        LargeTitle(tr("Cloud"), trailing = accountChip(), intro = PageIntro("cloud.signin", tr("Back up and organise files in your own Telegram, encrypted on this phone.")))
        AddingPanel(cloud)
        // Steps slide in from the side they come from; errors on the same step update in place.
        AnimatedContent(
            targetState = phase,
            contentKey = { it::class },
            transitionSpec = {
                val forward = stepOrder(targetState) >= stepOrder(initialState)
                (slideInHorizontally(spring(dampingRatio = 1f, stiffness = 380f)) { if (forward) it / 3 else -it / 3 } +
                    fadeIn(tween(220, delayMillis = 40))) togetherWith
                    (slideOutHorizontally(tween(200)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(140))) using
                    SizeTransform(clip = false) { _, _ -> spring(dampingRatio = 1f, stiffness = 420f) }
            },
            label = "Cloud setup step",
        ) { phase -> Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.l)) { SetupStep(cloud, phase) { consent = true } } }
    }
    if (consent) ConsentDialog({ consent = false }) { consent = false; cloud.connect() }
}

@Composable
private fun SetupStep(cloud: Cloud, phase: CloudPhase, askConsent: () -> Unit) {
        when (phase) {
            CloudPhase.Off -> Welcome(askConsent)
            is CloudPhase.AppId -> AppIdStep(cloud, told(phase.error))
            CloudPhase.Starting -> Working(tr("Starting Telegram…"))
            is CloudPhase.Preparing -> Working(stepText(phase.step))
            is CloudPhase.Phone -> PhoneStep(cloud, told(phase.error))
            is CloudPhase.Code -> CodeStep(cloud, phase)
            is CloudPhase.Password -> PasswordStep(cloud, phase)
            is CloudPhase.Email -> SingleField(tr("Your email"), tr("Telegram asks for an email address for this account."), "name@example.com",
                tr("Continue"), told(phase.error), KeyboardType.Email) { cloud.email(it) }
            is CloudPhase.EmailCode -> SingleField(tr("Check your email"), tr("Telegram sent a code to {}.", phase.pattern), tr("Code"),
                tr("Continue"), told(phase.error), KeyboardType.Number) { cloud.emailCode(latinDigits(it)) }
            is CloudPhase.Qr -> QrStep(cloud, phase.link)
            CloudPhase.NoAccount -> GlassPanel {
                SectionTitle(tr("No Telegram account"))
                Note(tr("This number doesn't have a Telegram account yet. Create one in the Telegram app, then come back and connect."))
                GlassButton(trAs("Start over", tr("Try again")), cloud::logout)
            }
            is CloudPhase.NewPassphrase -> NewPassphraseStep(cloud, told(phase.error))
            is CloudPhase.Recovery -> RecoveryStep(phase.key, onDone = cloud::recoverySaved)
            is CloudPhase.Unlock -> UnlockStep(cloud, told(phase.error))
            is CloudPhase.Failed -> GlassPanel {
                SectionTitle(tr("Cloud is unavailable"))
                dev.nostafobic.qefto.design.ErrorNote(told(phase.message))
                dev.nostafobic.qefto.design.ButtonRow {
                    GlassButton(tr("Try again"), cloud::retry, Modifier.weight(1f), kind = ButtonKind.Primary)
                    GlassButton(tr("Sign out"), cloud::logout, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Danger)
                }
            }
            is CloudPhase.SignedOut -> SignedOutStep(told(phase.reason), cloud::connect)
            is CloudPhase.Ready -> Unit
        }
}

/** How long the "Signed out" step waits before it opens the sign-in by itself (beta28). */
internal const val SIGNED_OUT_WAIT_S = 15

/**
 * Telegram ended this phone's session (beta28). Not "Try again": nothing here can bring the session back, so the one
 * way on is signing in again, which opens by itself after [SIGNED_OUT_WAIT_S] seconds.
 */
@Composable
internal fun SignedOutStep(reason: String, logIn: () -> Unit) {
    GlassPanel {
        Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
            dev.nostafobic.qefto.design.CriticalBadge(size = 28.dp, ring = androidx.compose.ui.graphics.Color.Transparent)
            QeftoText(tr("Signed out of Telegram"), style = Qefto.type.headline, modifier = Modifier.weight(1f))
        }
        Note(reason)
        Note(tr("Your files are still in your Telegram. Log in again to reach them; Qefto will ask for your cloud passphrase once more, since its keys left this phone with the session."))
        dev.nostafobic.qefto.design.CountdownButton(tr("Log in"), SIGNED_OUT_WAIT_S, logIn, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun Feature(@DrawableRes icon: Int, title: String, detail: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(40.dp).glass(RoundedCornerShape(13.dp), GlassStyle.Tinted), contentAlignment = Alignment.Center) {
            QeftoIcon(icon, null, size = 20.dp, tint = QeftoColors.Silver)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            QeftoText(title, style = Qefto.type.headline)
            Note(detail)
        }
    }
}

@Composable
private fun Welcome(connect: () -> Unit) {
    GlassPanel(spacing = QeftoSpace.l) {
        QeftoText(tr("Your files, in your Telegram"), style = Qefto.type.title)
        Feature(R.drawable.ic_lock, tr("Encrypted on this phone"), tr("Files are locked before they leave. Telegram, and anyone who gets into your account, sees only scrambled data."))
        Feature(R.drawable.ic_folder_grid, tr("A real file manager"), tr("Folders, uploads, previews, open and save, from any phone you sign in on."))
        Feature(R.drawable.ic_cloud, tr("No Qefto server"), tr("Everything lives in a private channel in your own Telegram account. Free, and nobody else in between."))
        GlassButton(tr("Connect Telegram"), connect, Modifier.fillMaxWidth(), icon = R.drawable.ic_cloud, kind = ButtonKind.Primary)
        Note(tr("Qefto isn't made by or affiliated with Telegram."))
    }
}

@Composable
private fun ConsentDialog(dismiss: () -> Unit, accept: () -> Unit) {
    GlassDialog(dismiss, tr("Before you connect"), actions = {
        GlassButton(tr("Not now"), dismiss, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(tr("I understand"), accept, kind = ButtonKind.Primary)
    }) {
        Bullet(tr("Qefto signs in to your Telegram account on this phone, like any Telegram app. It appears in Telegram → Settings → Devices, and you can end it there or here at any time."))
        Bullet(tr("Qefto creates one private channel, \"Qefto Cloud\", and only reads and writes there. It doesn't read your chats or contacts."))
        Bullet(tr("Encrypted folders: files are encrypted on this phone with a key made from your passphrase. Without your passphrase or recovery key nobody can open them: not Telegram, not the Qefto authors, and not you."))
        Bullet(tr("Unencrypted folders (your choice per folder): files are stored as they are, so anyone with access to your Telegram account can see them."))
        Bullet(tr("Your sign-in and keys are stored encrypted on this phone. Qefto sends nothing anywhere except to Telegram."))
        Bullet(tr("Telegram's limits apply: up to 2 GB per file (Qefto splits bigger files), and heavy use can trigger its rate limits."))
    }
}

@Composable
private fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
        Box(Modifier.padding(top = 8.dp).size(5.dp).background(QeftoColors.Cyan, CircleShape))
        QeftoText(text, Modifier.weight(1f), style = Qefto.type.callout, color = QeftoColors.Silver)
    }
}

/** What the cloud or the Safe is doing, as [Working] says it: the engine's own English line, in the chosen language. */
internal fun stepText(step: String) = if (step == "Unlocking") trAs("Unlocking…", tr("Opening…")) else told(step) + "…"

@Composable
internal fun Working(text: String) {
    GlassPanel {
        QeftoText(text, style = Qefto.type.headline)
        GlassProgress(null)
    }
}

@Composable
private fun AppIdStep(cloud: Cloud, error: String) {
    val context = LocalContext.current
    var id by rememberSaveable { mutableStateOf("") }
    var hash by rememberSaveable { mutableStateOf("") }
    GlassPanel {
        SectionTitle(tr("One-time setup: your Telegram app ID"))
        Note(tr("Telegram gives every app its own ID. This build doesn't include one, so you make your own once. It's free, takes two minutes, and stays encrypted on this phone."))
        Step(1, tr("Open my.telegram.org in a browser and sign in with your phone number. Telegram sends the code to your Telegram app."))
        Step(2, tr("Tap API development tools. Fill in App title: Qefto, Short name: qefto, Platform: Android. Leave the rest empty and tap Create application."))
        Step(3, tr("Copy api_id and api_hash into the fields below."))
        GlassButton(tr("Open my.telegram.org"), { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://my.telegram.org")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
            icon = R.drawable.ic_link, kind = ButtonKind.Link)
        GlassField(id, { id = latinDigits(it).filter(Char::isDigit).take(12) }, Modifier.fillMaxWidth(), label = "api_id", placeholder = "1234567",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        NoteUnder(error) {
            GlassField(hash, { hash = latinDigits(it).trim().take(40) }, Modifier.fillMaxWidth(), label = "api_hash", placeholder = tr("32 letters and digits"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
        }
        GlassButton(tr("Save and continue"), { cloud.saveAppId(id, hash) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = id.isNotBlank() && hash.isNotBlank())
    }
}

@Composable
private fun Step(number: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(26.dp).glass(CircleShape, GlassStyle.Tinted), contentAlignment = Alignment.Center) {
            QeftoText(num("$number"), style = Qefto.type.label)
        }
        QeftoText(text, Modifier.weight(1f), style = Qefto.type.callout, color = QeftoColors.Silver)
    }
}

/**
 * The phone number (beta21): the country is picked from a list with flags (the phone's own country first), then just
 * the number. A full number pasted with its + code picks its country by itself.
 */
@Composable
internal fun PhoneStep(cloud: Cloud, error: String) {
    val context = LocalContext.current
    val guess = remember { dev.nostafobic.qefto.cloud.Countries.guess(context) }
    var iso by rememberSaveable { mutableStateOf(guess.iso) }
    val country = dev.nostafobic.qefto.cloud.Countries.byIso(iso) ?: guess
    var number by rememberSaveable { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    // A trunk 0 typed before the number (01712… in Bangladesh, 07700… in the UK) isn't dialled from abroad.
    val national = number.filter(Char::isDigit).let { if (country.iso == "IT") it else it.removePrefix("0") }
    GlassPanel {
        SectionTitle(tr("Sign in to Telegram"))
        Note(tr("Pick your country and type your phone number. Telegram sends a code to your Telegram app or by SMS."))
        Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
            val shape = RoundedCornerShape(QeftoRadius.control)
            Row(
                Modifier.heightIn(min = 52.dp).qeftoClickable(label = tr("Change the country"), shape = shape) { picking = true }
                    .semantics { contentDescription = tr("Country: {}, plus {}", country.shown, country.dial) }
                    .clip(shape).background(QeftoColors.Surface).border(1.dp, QeftoColors.Line, shape).padding(horizontal = QeftoSpace.m),
                horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs + 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QeftoText(country.flag, style = Qefto.type.title)
                QeftoText("+${country.dial}", style = Qefto.type.body)
                QeftoIcon(R.drawable.ic_expand, null, size = 18.dp, tint = QeftoColors.Muted)
            }
            GlassField(number, { text ->
                val typed = latinDigits(text)
                val split = dev.nostafobic.qefto.cloud.Countries.split(typed, country)
                if (split != null) { iso = split.first.iso; number = split.second.take(15) }
                else number = typed.filter { it.isDigit() || it == ' ' || it == '-' }.take(18)
            }, Modifier.weight(1f), placeholder = tr("Phone number"), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
        }
        NoteUnder(error) {
            Note(country.shown)
        }
        val busy by cloud.busy.collectAsState()
        GlassButton(if (busy) tr("Sending…") else tr("Next"), { cloud.phone("+" + country.dial + national) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary,
            enabled = !busy && national.length >= 4)
        GlassButton(tr("Sign in with a QR code instead"), cloud::qr, Modifier.fillMaxWidth(), icon = R.drawable.ic_scan, kind = ButtonKind.Link)
    }
    if (picking) CountryPicker(country, { picking = false }) { iso = it.iso; picking = false }
}

/** Every country with its flag and calling code, searchable by name or code (beta21). */
@Composable
private fun CountryPicker(current: dev.nostafobic.qefto.cloud.Country, dismiss: () -> Unit, pick: (dev.nostafobic.qefto.cloud.Country) -> Unit) {
    var query by remember { mutableStateOf("") }
    val found = remember(query) { dev.nostafobic.qefto.cloud.Countries.search(query) }
    GlassDialog(dismiss, tr("Your country"), actions = { GlassButton(tr("Cancel"), dismiss, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet) }) {
        GlassField(query, { query = it.take(40) }, Modifier.fillMaxWidth(), placeholder = tr("Search by name or code"), leading = R.drawable.ic_search,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
        Box(Modifier.fillMaxWidth().height(380.dp)) {
            if (found.isEmpty()) Note(tr("No country matches \"{}\".", query))
            val rows = androidx.compose.foundation.lazy.rememberLazyListState()
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize().softEdges(rows), state = rows) {
                items(found.size, key = { found[it].iso }) { i ->
                    val c = found[i]
                    val selected = c == current
                    val shape = RoundedCornerShape(QeftoRadius.chip)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape)
                            .then(if (selected) Modifier.background(QeftoColors.Well) else Modifier)
                            .qeftoClickable(label = tr("{}, plus {}", c.shown, c.dial), shape = shape) { pick(c) }
                            .padding(horizontal = QeftoSpace.s),
                        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QeftoText(c.flag, style = Qefto.type.title)
                        QeftoText(c.shown, style = Qefto.type.body, maxLines = 1, modifier = Modifier.weight(1f))
                        QeftoText("+${c.dial}", style = Qefto.type.callout, color = QeftoColors.Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeStep(cloud: Cloud, phase: CloudPhase.Code) {
    var code by rememberSaveable(phase.phone) { mutableStateOf("") }
    GlassPanel {
        SectionTitle(tr("Enter the code"))
        Note(tr("Telegram sent a code {} for {}.", told(phase.via), phase.phone))
        NoteUnder(told(phase.error)) {
            GlassField(code, { code = latinDigits(it).filter(Char::isLetterOrDigit).take(12) }, Modifier.fillMaxWidth(), placeholder = tr("Code"),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = Qefto.type.title.copy(letterSpacing = 6.sp))
        }
        val busy by cloud.busy.collectAsState()
        GlassButton(if (busy) tr("Checking…") else tr("Sign in"), { cloud.code(code) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary,
            enabled = !busy && code.length >= 4)
        GlassButton(tr("Change number"), cloud::logout, icon = dev.nostafobic.qefto.R.drawable.ic_phone, kind = ButtonKind.Link)
    }
}

@Composable
internal fun PasswordStep(cloud: Cloud, phase: CloudPhase.Password) {
    val forgot = phase.forgot
    if (forgot != null) { ForgotPasswordStep(cloud, phase, forgot); return }
    var password by remember { mutableStateOf("") }
    GlassPanel {
        SectionTitle(tr("Two-step verification"))
        Note(tr("This account has a Telegram password. Enter it to finish signing in."))
        // beta29: the hint on its own line, in green, so it's seen before typing (beta30: plain, no icon or panel).
        if (phase.hint.isNotBlank()) PasswordHint(phase.hint)
        NoteUnder(told(phase.error)) {
            GlassField(password, { password = it }, Modifier.fillMaxWidth(), placeholder = tr("Telegram password"),
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        }
        val busy by cloud.busy.collectAsState()
        GlassButton(if (busy) tr("Checking…") else tr("Continue"), { cloud.password(password); password = "" }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary,
            enabled = !busy && password.isNotEmpty())
        // 2.0.1 (owner): Back appears once a password was wrong (not at first, so it isn't tapped by mistake); it
        // drops this half-done sign-in and asks for a phone number again, e.g. to use another account.
        ButtonRow {
            GlassButton(tr("Forgot password?"), cloud::forgotPassword, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_key,
                kind = ButtonKind.Link, enabled = !busy)
            if (phase.error.isNotBlank()) GlassButton(tr("Back"), cloud::backToPhone, Modifier.weight(1f),
                icon = dev.nostafobic.qefto.R.drawable.ic_chevron_back, kind = ButtonKind.Link, enabled = !busy)
        }
    }
}

/**
 * 2.0.1 (owner): "Forgot password?": Telegram mails a code to the account's recovery address; after it, a new password
 * (or none) finishes the sign-in. Without a recovery address only Telegram's own app can reset it.
 */
@Composable
private fun ForgotPasswordStep(cloud: Cloud, phase: CloudPhase.Password, forgot: PasswordReset) {
    val busy by cloud.busy.collectAsState()
    GlassPanel {
        when {
            !phase.hasRecovery -> {
                SectionTitle(tr("Forgot password"))
                Note(told(NO_RECOVERY))
            }
            !forgot.checked -> {
                var code by rememberSaveable { mutableStateOf("") }
                SectionTitle(tr("Check your email"))
                Note(tr("Telegram sent a recovery code to {}.", phase.recoveryEmail.ifBlank { tr("the account's recovery email") }))
                NoteUnder(told(forgot.error)) {
                    GlassField(code, { code = latinDigits(it).filter(Char::isLetterOrDigit).take(12) }, Modifier.fillMaxWidth(), placeholder = tr("Code"),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = Qefto.type.title.copy(letterSpacing = 6.sp))
                }
                GlassButton(if (busy) tr("Checking…") else tr("Continue"), { cloud.recoveryCode(code) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary,
                    enabled = !busy && code.length >= 4)
            }
            else -> {
                var password by remember { mutableStateOf("") }
                var hint by rememberSaveable { mutableStateOf("") }
                SectionTitle(tr("New password"))
                Note(tr("Choose a new Telegram password. Leave it empty to turn two-step verification off."))
                GlassField(password, { password = it }, Modifier.fillMaxWidth(), placeholder = tr("New password"),
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                NoteUnder(told(forgot.error)) {
                    GlassField(hint, { hint = it.take(60) }, Modifier.fillMaxWidth(), placeholder = tr("Hint (optional)"))
                }
                GlassButton(if (busy) tr("Saving…") else if (password.isEmpty()) tr("Sign in without a password") else tr("Save and sign in"),
                    { cloud.resetPassword(password, if (password.isEmpty()) "" else hint) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary,
                    enabled = !busy && (password.isEmpty() || hint.trim() != password))
            }
        }
        GlassButton(tr("Back"), cloud::cancelForgot, icon = dev.nostafobic.qefto.R.drawable.ic_chevron_back, kind = ButtonKind.Link, enabled = !busy)
    }
}

/** The hint the user set for their Telegram password: "Hint:" and the hint itself in green, no icon or panel (beta30). */
@Composable
internal fun PasswordHint(hint: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
        QeftoText(tr("Hint:"), style = Qefto.type.label, color = QeftoColors.Muted)
        QeftoText(hint, style = Qefto.type.label, color = QeftoColors.Success, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SingleField(title: String, detail: String, placeholder: String, action: String, error: String, type: KeyboardType, submit: (String) -> Unit) {
    var value by rememberSaveable(title) { mutableStateOf("") }
    GlassPanel {
        SectionTitle(title)
        Note(detail)
        NoteUnder(error) {
            GlassField(value, { value = it.take(120) }, Modifier.fillMaxWidth(), placeholder = placeholder, keyboardOptions = KeyboardOptions(keyboardType = type))
        }
        GlassButton(action, { submit(value) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = value.isNotBlank())
    }
}

@Composable
private fun QrStep(cloud: Cloud, link: String) {
    val image = remember(link) {
        val code = MultiFormatWriter().encode(link, BarcodeFormat.QR_CODE, 512, 512)
        val pixels = IntArray(code.width * code.height) { i -> if (code[i % code.width, i / code.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
        Bitmap.createBitmap(pixels, code.width, code.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    GlassPanel {
        SectionTitle(tr("Scan with Telegram"))
        Note(tr("On a phone or computer where you're signed in to Telegram: Settings → Devices → Link Desktop Device, then scan this code."))
        Image(image, tr("Telegram sign-in QR code"), Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(Color.White).padding(QeftoSpace.s))
        GlassButton(tr("Use my phone number instead"), cloud::usePhoneInstead, Modifier.fillMaxWidth(), icon = dev.nostafobic.qefto.R.drawable.ic_phone, kind = ButtonKind.Link)
    }
}
