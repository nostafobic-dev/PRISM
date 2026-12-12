package dev.nostafobic.prism

import dev.nostafobic.prism.ui.shell.Destination
import dev.nostafobic.prism.ui.shell.SubTabs
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.runtime.MutableState
import dev.nostafobic.prism.files.FileSort
import dev.nostafobic.prism.files.PhoneFiles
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
import dev.nostafobic.prism.design.partSlide
import dev.nostafobic.prism.design.entrance
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.animation.animateContentSize
import dev.nostafobic.prism.design.toneCard
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import dev.nostafobic.prism.design.liquidPress
import dev.nostafobic.prism.design.tapPop
import dev.nostafobic.prism.design.tapPulse
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import dev.nostafobic.prism.design.prismCombinedClickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import dev.nostafobic.prism.cloud.CameraBackup
import dev.nostafobic.prism.cloud.Cloud
import dev.nostafobic.prism.cloud.CloudIndex
import dev.nostafobic.prism.cloud.CloudNode
import dev.nostafobic.prism.cloud.CloudPhase
import dev.nostafobic.prism.cloud.CloudSpace
import dev.nostafobic.prism.cloud.SafeLock
import dev.nostafobic.prism.cloud.SafePhase
import dev.nostafobic.prism.cloud.CloudTransfer
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.EmptyState
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.GlassDivider
import dev.nostafobic.prism.design.GlassField
import dev.nostafobic.prism.design.PinField
import dev.nostafobic.prism.design.SecretEntry
import dev.nostafobic.prism.design.SecretSlot
import dev.nostafobic.prism.design.GlassSegmented
import dev.nostafobic.prism.design.GlassIconButton
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.GlassProgress
import dev.nostafobic.prism.design.GlassSegmented
import dev.nostafobic.prism.design.GlassSelect
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.WarningNote
import dev.nostafobic.prism.design.ErrorNote
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismMotion
import dev.nostafobic.prism.design.PrismRadius
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.SectionTitle
import dev.nostafobic.prism.design.ToggleRow
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.prismClickable
import dev.nostafobic.prism.ui.shell.LargeTitle
import dev.nostafobic.prism.ui.shell.PrismLazyPage
import dev.nostafobic.prism.ui.shell.PrismPage
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

/** The Cloud tab (decision N-31): connect Telegram, set up the cloud's keys, then a file manager. */
@Composable
internal fun CloudScreen(prefs: Preferences, tab: Destination, go: (Destination) -> Unit) {
    val context = LocalContext.current
    val cloud = remember { Cloud.get(context) }
    LaunchedEffect(Unit) { cloud.resume() }
    val phase by cloud.phase.collectAsState()
    val current = phase
    when {
        tab == Destination.Cloud && current is CloudPhase.Ready -> CloudHome(cloud, prefs, current.account)
        tab == Destination.Cloud -> CloudSetup(cloud, current)
        current !is CloudPhase.Ready -> CloudGate(tab.label) { go(Destination.Cloud) }
        tab == Destination.CloudSearch -> CloudSearchPage(cloud) { folder -> CloudNav.open(folder); go(Destination.Cloud) }
        tab == Destination.CloudBackup -> BackupPage(cloud)
        else -> CloudSettingsPage(cloud)
    }
}

/** Asks another Cloud tab to show a folder (Search → Files). */
private object CloudNav {
    val folder = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    fun open(id: String) { folder.value = id }
}

@Composable
private fun CloudGate(title: String, connect: () -> Unit) {
    PrismPage {
        LargeTitle(title)
        EmptyState(R.drawable.ic_cloud, "Connect PRISM Cloud first", "Sign in with your Telegram and unlock your cloud on the Files tab.") {
            GlassButton("Connect", connect, icon = R.drawable.ic_cloud, kind = ButtonKind.Primary)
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
private fun CloudSetup(cloud: Cloud, phase: CloudPhase) {
    var consent by remember { mutableStateOf(false) }
    PrismPage {
        LargeTitle("Cloud", "Back up and organise files in your own Telegram, encrypted on this phone.")
        // Steps slide in from the side they come from; errors on the same step update in place.
        AnimatedContent(
            targetState = phase,
            contentKey = { it::class },
            transitionSpec = {
                val forward = stepOrder(targetState) >= stepOrder(initialState)
                (slideInHorizontally(spring(dampingRatio = 0.86f, stiffness = 380f)) { if (forward) it / 3 else -it / 3 } +
                    fadeIn(tween(220, delayMillis = 40))) togetherWith
                    (slideOutHorizontally(tween(200)) { if (forward) -it / 4 else it / 4 } + fadeOut(tween(140))) using
                    SizeTransform(clip = false) { _, _ -> spring(dampingRatio = 0.9f, stiffness = 420f) }
            },
            label = "Cloud setup step",
        ) { phase -> Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.l)) { SetupStep(cloud, phase) { consent = true } } }
    }
    if (consent) ConsentDialog({ consent = false }) { consent = false; cloud.connect() }
}

@Composable
private fun SetupStep(cloud: Cloud, phase: CloudPhase, askConsent: () -> Unit) {
        when (phase) {
            CloudPhase.Off -> Welcome(askConsent)
            is CloudPhase.AppId -> AppIdStep(cloud, phase.error)
            CloudPhase.Starting -> Working("Starting Telegram…")
            is CloudPhase.Preparing -> Working(phase.step + "…")
            is CloudPhase.Phone -> PhoneStep(cloud, phase.error)
            is CloudPhase.Code -> CodeStep(cloud, phase)
            is CloudPhase.Password -> PasswordStep(cloud, phase)
            is CloudPhase.Email -> SingleField("Your email", "Telegram asks for an email address for this account.", "name@example.com",
                "Continue", phase.error, KeyboardType.Email) { cloud.email(it) }
            is CloudPhase.EmailCode -> SingleField("Check your email", "Telegram sent a code to ${phase.pattern}.", "Code",
                "Continue", phase.error, KeyboardType.Number) { cloud.emailCode(it) }
            is CloudPhase.Qr -> QrStep(cloud, phase.link)
            CloudPhase.NoAccount -> GlassPanel {
                SectionTitle("No Telegram account")
                Note("This number doesn't have a Telegram account yet. Create one in the Telegram app, then come back and connect.")
                GlassButton("Start over", cloud::logout)
            }
            is CloudPhase.NewPassphrase -> NewPassphraseStep(cloud, phase.error)
            is CloudPhase.Recovery -> RecoveryStep(phase.key, onDone = cloud::recoverySaved)
            is CloudPhase.Unlock -> UnlockStep(cloud, phase.error)
            is CloudPhase.Failed -> GlassPanel {
                SectionTitle("Cloud is unavailable")
                ErrorNote(phase.message)
                dev.nostafobic.prism.design.ButtonRow {
                    GlassButton("Try again", cloud::retry, Modifier.weight(1f), kind = ButtonKind.Primary)
                    GlassButton("Sign out", cloud::logout, Modifier.weight(1f), icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Danger)
                }
            }
            is CloudPhase.SignedOut -> SignedOutStep(phase.reason, cloud::connect)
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
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
            dev.nostafobic.prism.design.CriticalBadge(size = 28.dp, ring = androidx.compose.ui.graphics.Color.Transparent)
            PrismText("Signed out of Telegram", style = Prism.type.headline, modifier = Modifier.weight(1f))
        }
        Note(reason)
        Note("Your files are still in your Telegram. Log in again to reach them; PRISM will ask for your cloud passphrase once more, since its keys left this phone with the session.")
        dev.nostafobic.prism.design.CountdownButton("Log in", SIGNED_OUT_WAIT_S, logIn, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Feature(@DrawableRes icon: Int, title: String, detail: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(40.dp).glass(RoundedCornerShape(13.dp), GlassStyle.Tinted), contentAlignment = Alignment.Center) {
            PrismIcon(icon, null, size = 20.dp, tint = PrismColors.Silver)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
            PrismText(title, style = Prism.type.headline)
            Note(detail)
        }
    }
}

@Composable
private fun Welcome(connect: () -> Unit) {
    GlassPanel(spacing = PrismSpace.l) {
        PrismText("Your files, in your Telegram", style = Prism.type.title)
        Feature(R.drawable.ic_lock, "Encrypted on this phone", "Files are locked before they leave. Telegram, and anyone who gets into your account, sees only scrambled data.")
        Feature(R.drawable.ic_folder_grid, "A real file manager", "Folders, uploads, previews, open and save, from any phone you sign in on.")
        Feature(R.drawable.ic_cloud, "No PRISM server", "Everything lives in a private channel in your own Telegram account. Free, and nobody else in between.")
        GlassButton("Connect Telegram", connect, Modifier.fillMaxWidth(), icon = R.drawable.ic_cloud, kind = ButtonKind.Primary)
        Note("PRISM isn't made by or affiliated with Telegram.")
    }
}

@Composable
private fun ConsentDialog(dismiss: () -> Unit, accept: () -> Unit) {
    GlassDialog(dismiss, "Before you connect", actions = {
        GlassButton("Not now", dismiss, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("I understand", accept, kind = ButtonKind.Primary)
    }) {
        Bullet("PRISM signs in to your Telegram account on this phone, like any Telegram app. It appears in Telegram → Settings → Devices, and you can end it there or here at any time.")
        Bullet("PRISM creates one private channel, \"PRISM Cloud\", and only reads and writes there. It doesn't read your chats or contacts.")
        Bullet("Encrypted folders: files are encrypted on this phone with a key made from your passphrase. Without your passphrase or recovery key nobody can open them: not Telegram, not the PRISM authors, and not you.")
        Bullet("Unencrypted folders (your choice per folder): files are stored as they are, so anyone with access to your Telegram account can see them.")
        Bullet("Your sign-in and keys are stored encrypted on this phone. PRISM sends nothing anywhere except to Telegram.")
        Bullet("Telegram's limits apply: up to 2 GB per file (PRISM splits bigger files), and heavy use can trigger its rate limits.")
    }
}

@Composable
private fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        Box(Modifier.padding(top = 8.dp).size(5.dp).background(PrismColors.Cyan, CircleShape))
        PrismText(text, Modifier.weight(1f), style = Prism.type.callout, color = PrismColors.Silver)
    }
}

@Composable
private fun Working(text: String) {
    GlassPanel {
        PrismText(text, style = Prism.type.headline)
        GlassProgress(null)
    }
}

@Composable
private fun AppIdStep(cloud: Cloud, error: String) {
    val context = LocalContext.current
    var id by rememberSaveable { mutableStateOf("") }
    var hash by rememberSaveable { mutableStateOf("") }
    GlassPanel {
        SectionTitle("One-time setup: your Telegram app ID")
        Note("Telegram gives every app its own ID. This build doesn't include one, so you make your own once. It's free, takes two minutes, and stays encrypted on this phone.")
        Step(1, "Open my.telegram.org in a browser and sign in with your phone number. Telegram sends the code to your Telegram app.")
        Step(2, "Tap API development tools. Fill in App title: PRISM, Short name: prism, Platform: Android. Leave the rest empty and tap Create application.")
        Step(3, "Copy api_id and api_hash into the fields below.")
        GlassButton("Open my.telegram.org", { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://my.telegram.org")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } },
            icon = R.drawable.ic_link, kind = ButtonKind.Link)
        GlassField(id, { id = it.filter(Char::isDigit).take(12) }, Modifier.fillMaxWidth(), label = "api_id", placeholder = "1234567",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        GlassField(hash, { hash = it.trim().take(40) }, Modifier.fillMaxWidth(), label = "api_hash", placeholder = "32 letters and digits",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
        if (error.isNotBlank()) ErrorNote(error)
        GlassButton("Save and continue", { cloud.saveAppId(id, hash) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = id.isNotBlank() && hash.isNotBlank())
    }
}

@Composable
private fun Step(number: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(26.dp).glass(CircleShape, GlassStyle.Tinted), contentAlignment = Alignment.Center) {
            PrismText("$number", style = Prism.type.label)
        }
        PrismText(text, Modifier.weight(1f), style = Prism.type.callout, color = PrismColors.Silver)
    }
}

/**
 * The phone number (beta21): the country is picked from a list with flags (the phone's own country first), then just
 * the number. A full number pasted with its + code picks its country by itself.
 */
@Composable
internal fun PhoneStep(cloud: Cloud, error: String) {
    val context = LocalContext.current
    val guess = remember { dev.nostafobic.prism.cloud.Countries.guess(context) }
    var iso by rememberSaveable { mutableStateOf(guess.iso) }
    val country = dev.nostafobic.prism.cloud.Countries.byIso(iso) ?: guess
    var number by rememberSaveable { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    // A trunk 0 typed before the number (01712… in Bangladesh, 07700… in the UK) isn't dialled from abroad.
    val national = number.filter(Char::isDigit).let { if (country.iso == "IT") it else it.removePrefix("0") }
    GlassPanel {
        SectionTitle("Sign in to Telegram")
        Note("Pick your country and type your phone number. Telegram sends a code to your Telegram app or by SMS.")
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
            val shape = RoundedCornerShape(PrismRadius.control)
            Row(
                Modifier.heightIn(min = 52.dp).prismClickable(label = "Change the country", shape = shape) { picking = true }
                    .semantics { contentDescription = "Country: ${country.name}, plus ${country.dial}" }
                    .clip(shape).background(PrismColors.Surface).border(1.dp, PrismColors.Line, shape).padding(horizontal = PrismSpace.m),
                horizontalArrangement = Arrangement.spacedBy(PrismSpace.xs + 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PrismText(country.flag, style = Prism.type.title)
                PrismText("+${country.dial}", style = Prism.type.body)
                PrismIcon(R.drawable.ic_expand, null, size = 18.dp, tint = PrismColors.Muted)
            }
            GlassField(number, { typed ->
                val split = dev.nostafobic.prism.cloud.Countries.split(typed, country)
                if (split != null) { iso = split.first.iso; number = split.second.take(15) }
                else number = typed.filter { it.isDigit() || it == ' ' || it == '-' }.take(18)
            }, Modifier.weight(1f), placeholder = "Phone number", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
        }
        Note(country.name)
        if (error.isNotBlank()) ErrorNote(error)
        val busy by cloud.busy.collectAsState()
        GlassButton(if (busy) "Sending…" else "Next", { cloud.phone("+" + country.dial + national) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary,
            enabled = !busy && national.length >= 4)
        GlassButton("Sign in with a QR code instead", cloud::qr, Modifier.fillMaxWidth(), icon = R.drawable.ic_scan, kind = ButtonKind.Link)
    }
    if (picking) CountryPicker(country, { picking = false }) { iso = it.iso; picking = false }
}

/** Every country with its flag and calling code, searchable by name or code (beta21). */
@Composable
private fun CountryPicker(current: dev.nostafobic.prism.cloud.Country, dismiss: () -> Unit, pick: (dev.nostafobic.prism.cloud.Country) -> Unit) {
    var query by remember { mutableStateOf("") }
    val found = remember(query) { dev.nostafobic.prism.cloud.Countries.search(query) }
    GlassDialog(dismiss, "Your country", actions = { GlassButton("Cancel", dismiss, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet) }) {
        GlassField(query, { query = it.take(40) }, Modifier.fillMaxWidth(), placeholder = "Search by name or code", leading = R.drawable.ic_search,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
        Box(Modifier.fillMaxWidth().height(380.dp)) {
            if (found.isEmpty()) Note("No country matches \"$query\".")
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize()) {
                items(found.size, key = { found[it].iso }) { i ->
                    val c = found[i]
                    val selected = c == current
                    val shape = RoundedCornerShape(PrismRadius.chip)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape)
                            .then(if (selected) Modifier.background(PrismColors.Well) else Modifier)
                            .prismClickable(label = "${c.name}, plus ${c.dial}", shape = shape) { pick(c) }
                            .padding(horizontal = PrismSpace.s),
                        horizontalArrangement = Arrangement.spacedBy(PrismSpace.m),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PrismText(c.flag, style = Prism.type.title)
                        PrismText(c.name, style = Prism.type.body, maxLines = 1, modifier = Modifier.weight(1f))
                        PrismText("+${c.dial}", style = Prism.type.callout, color = PrismColors.Muted)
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
        SectionTitle("Enter the code")
        Note("Telegram sent a code ${phase.via} for ${phase.phone}.")
        GlassField(code, { code = it.filter(Char::isLetterOrDigit).take(12) }, Modifier.fillMaxWidth(), placeholder = "Code",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = Prism.type.title.copy(letterSpacing = 6.sp))
        if (phase.error.isNotBlank()) ErrorNote(phase.error)
        val busy by cloud.busy.collectAsState()
        GlassButton(if (busy) "Checking…" else "Sign in", { cloud.code(code) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary,
            enabled = !busy && code.length >= 4)
        GlassButton("Change number", cloud::logout, icon = dev.nostafobic.prism.R.drawable.ic_phone, kind = ButtonKind.Link)
    }
}

@Composable
internal fun PasswordStep(cloud: Cloud, phase: CloudPhase.Password) {
    var password by remember { mutableStateOf("") }
    GlassPanel {
        SectionTitle("Two-step verification")
        Note("This account has a Telegram password. Enter it to finish signing in.")
        // beta29: the hint on its own line, in green, so it's seen before typing (beta30: plain, no icon or panel).
        if (phase.hint.isNotBlank()) PasswordHint(phase.hint)
        GlassField(password, { password = it }, Modifier.fillMaxWidth(), placeholder = "Telegram password",
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        if (phase.error.isNotBlank()) ErrorNote(phase.error)
        val busy by cloud.busy.collectAsState()
        GlassButton(if (busy) "Checking…" else "Continue", { cloud.password(password); password = "" }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary,
            enabled = !busy && password.isNotEmpty())
    }
}

/** The hint the user set for their Telegram password: "Hint:" and the hint itself in green, no icon or panel (beta30). */
@Composable
internal fun PasswordHint(hint: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        PrismText("Hint:", style = Prism.type.label, color = PrismColors.Muted)
        PrismText(hint, style = Prism.type.label, color = PrismColors.Success, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SingleField(title: String, detail: String, placeholder: String, action: String, error: String, type: KeyboardType, submit: (String) -> Unit) {
    var value by rememberSaveable(title) { mutableStateOf("") }
    GlassPanel {
        SectionTitle(title)
        Note(detail)
        GlassField(value, { value = it.take(120) }, Modifier.fillMaxWidth(), placeholder = placeholder, keyboardOptions = KeyboardOptions(keyboardType = type))
        if (error.isNotBlank()) ErrorNote(error)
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
        SectionTitle("Scan with Telegram")
        Note("On a phone or computer where you're signed in to Telegram: Settings → Devices → Link Desktop Device, then scan this code.")
        Image(image, "Telegram sign-in QR code", Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(Color.White).padding(PrismSpace.s))
        GlassButton("Use my phone number instead", cloud::usePhoneInstead, Modifier.fillMaxWidth(), icon = dev.nostafobic.prism.R.drawable.ic_phone, kind = ButtonKind.Link)
    }
}

@Composable
private fun NewPassphraseStep(cloud: Cloud, error: String) {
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
        else Note(strength, if (first.length < 8) PrismColors.Muted else PrismColors.Success)
        GlassField(second, { second = it.take(256) }, Modifier.fillMaxWidth(), label = "Type it again", visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false), isError = second.length >= first.length && second.isNotEmpty() && second != first)
        // Only once the second one is as long as the first: not while it's still being typed.
        if (second.length >= first.length && second.isNotEmpty() && second != first) ErrorNote("The two don't match.")
        if (error.isNotBlank()) ErrorNote(error)
        GlassButton("Create my cloud", { cloud.create(first.toCharArray()); first = ""; second = "" }, Modifier.fillMaxWidth(),
            kind = ButtonKind.Primary, enabled = first.length >= 8 && first == second)
    }
}

@Composable
private fun RecoveryStep(key: String, title: String = "Your recovery key", what: String = "your passphrase", onDone: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var saved by remember { mutableStateOf(false) }
    GlassPanel {
        SectionTitle(title)
        Note("If you forget $what, this key is the only way back in. Write it down or store it somewhere safe, away from this phone. It's shown only this once.")
        PrismText(key, Modifier.fillMaxWidth().glass(RoundedCornerShape(PrismRadius.control), GlassStyle.Tinted).padding(PrismSpace.l),
            style = Prism.type.headline.copy(fontFamily = FontFamily.Monospace, letterSpacing = 1.sp, lineHeight = 26.sp))
        dev.nostafobic.prism.design.ButtonRow {
            GlassButton("Copy", {
                val clip = ClipData.newPlainText("PRISM recovery key", key)
                // Android 13+: keep the key out of the clipboard preview.
                if (Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                toast.show("Copied. Paste it somewhere safe, then clear your clipboard.")
            }, Modifier.weight(1f), icon = R.drawable.ic_copy)
            GlassButton("Save as text", {
                runCatching {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "PRISM Cloud recovery key: $key"), "Save recovery key"))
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
        Note("This Telegram account already has a PRISM Cloud. Enter its passphrase to open it on this phone.")
        if (!recovery) {
            GlassField(passphrase, { passphrase = it }, Modifier.fillMaxWidth(), label = "Passphrase", visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
            if (error.isNotBlank()) ErrorNote(error)
            GlassButton("Unlock", { cloud.unlock(passphrase.toCharArray()); passphrase = "" }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = passphrase.isNotEmpty())
            GlassButton("Use my recovery key", { recovery = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_key, kind = ButtonKind.Link)
        } else {
            GlassField(code, { code = it.uppercase().take(48) }, Modifier.fillMaxWidth(), label = "Recovery key", placeholder = "XXXX-XXXX-XXXX-…",
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false), textStyle = Prism.type.body.copy(fontFamily = FontFamily.Monospace))
            if (error.isNotBlank()) ErrorNote(error)
            GlassButton("Unlock with recovery key", { cloud.unlockWithRecovery(code) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = code.length >= 32)
            GlassButton("Use my passphrase", { recovery = false }, Modifier.fillMaxWidth(), icon = dev.nostafobic.prism.R.drawable.ic_key, kind = ButtonKind.Link)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassButton("Sign out of Telegram", cloud::logout, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Danger)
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
    GlassButton("Forgot it?", { asking = true }, icon = dev.nostafobic.prism.R.drawable.ic_key, kind = ButtonKind.Link)
    if (asking) GlassDialog({ asking = false }, "Forgot the passphrase?", actions = {
        GlassButton("Cancel", { asking = false }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Start over…", { asking = false; starting = true }, kind = ButtonKind.Danger)
    }) {
        Note("The recovery key you got when you set up the cloud opens it too.")
        GlassButton("Use my recovery key", { asking = false; useRecovery() }, icon = dev.nostafobic.prism.R.drawable.ic_key, kind = ButtonKind.Link)
        Note("Lost both? Then nobody can open this cloud, not even PRISM. You can start over with a new, empty cloud.")
    }
    if (starting) StartOverDialog(cloud) { starting = false }
}

@Composable
private fun StartOverDialog(cloud: Cloud, close: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var typed by remember { mutableStateOf("") }
    var keep by remember { mutableStateOf(false) }
    GlassDialog(onDismiss = close, title = "Start over with a new cloud?", actions = {
        GlassButton("Cancel", close, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Start over", {
            SafeLock.confirm(context, "Start over with a new cloud") { ok, _ ->
                if (ok) {
                    close()
                    cloud.startOver(keep) { error ->
                        toast.show(error ?: if (keep) "Old cloud kept in Telegram as \"PRISM Cloud (old)\". Choose a passphrase for the new one."
                            else "Old cloud deleted. Choose a passphrase for the new one.", error = error != null)
                    }
                }
            }
        }, kind = ButtonKind.Danger, enabled = typed.trim() == "DELETE")
    }) {
        ErrorNote("This can't be undone. PRISM loses every file in this cloud and in its Safe, on every phone. Encrypted files can't be opened by anyone without the passphrase or the recovery key.")
        ToggleRow("Keep the old channel in Telegram",
            if (keep) "It's renamed \"PRISM Cloud (old)\" and PRISM stops opening it. Files from normal folders can still be saved from it in Telegram."
            else "Off: the PRISM Cloud channel and everything in it is deleted from your Telegram.", keep, { keep = it })
        GlassField(typed, { typed = it.take(12) }, Modifier.fillMaxWidth(), label = "Type DELETE to confirm",
            keyboardOptions = KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Characters, autoCorrectEnabled = false))
    }
}

// -------------------------------------------------------------------------------------------------
// Files
// -------------------------------------------------------------------------------------------------


/** The cloud once it's open: the main cloud and the Safe, switched at the top. */
@Composable
private fun CloudHome(cloud: Cloud, prefs: Preferences, account: String) {
    var space by rememberSaveable { mutableStateOf(CloudSpace.Cloud) }
    // beta34: where the Cloud side and the Safe are: the home, a folder ("dir:<id>") or a kind ("kind:<key>").
    val cloudPlace = rememberSaveable { mutableStateOf(HOME) }
    val safePlace = rememberSaveable { mutableStateOf(dirPlace(CloudIndex.ROOT)) }
    val wanted by CloudNav.folder.collectAsState()
    LaunchedEffect(wanted) { wanted?.let { cloudPlace.value = dirPlace(it); space = CloudSpace.Cloud; CloudNav.folder.value = null } }
    val safe by cloud.safe.collectAsState()
    BackHandler(space == CloudSpace.Safe) { space = CloudSpace.Cloud }
    // beta88: files from the cloud waiting to move into the Safe while it's unlocked (or set up) for them.
    var waiting by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(space) { if (space == CloudSpace.Cloud) waiting = emptyList() }
    var info by remember { mutableStateOf(false) }
    // beta21: the Safe's setup and unlock pages keep the title short, so the pad fits; the (i) explains the Safe.
    val lockedTop: @Composable () -> Unit = {
        LargeTitle("Safe", onBack = { space = CloudSpace.Cloud },
            trailing = { GlassIconButton(R.drawable.ic_info, "About the Safe", { info = true }, tint = PrismColors.Muted) })
    }
    if (info) SafeInfoDialog { info = false }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val view = androidx.compose.ui.platform.LocalView.current
    // beta22: the Safe opening after an unlock answers with a confirm buzz.
    val wasLocked = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    LaunchedEffect(safe) {
        if (safe == SafePhase.Open && wasLocked.get()) dev.nostafobic.prism.design.PrismHaptics.confirm(view)
        wasLocked.set(safe is SafePhase.Locked || safe is SafePhase.Working)
    }
    // The Safe locks two minutes after PRISM goes to the background (not while PRISM's player shows one of its files),
    // and when you leave the Cloud tab.
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        var timer: kotlinx.coroutines.Job? = null
        val scope = kotlinx.coroutines.MainScope()
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> timer = scope.launch {
                    kotlinx.coroutines.delay(120_000)
                    if (!PlayerActivity.secureShowing) cloud.lockSafe()
                }
                androidx.lifecycle.Lifecycle.Event.ON_START -> timer?.cancel()
                else -> Unit
            }
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer); scope.cancel(); cloud.lockSafe() }
    }
    // No screenshots or app-switcher previews while the Safe is open.
    val secure = space == CloudSpace.Safe && safe == SafePhase.Open
    androidx.compose.runtime.DisposableEffect(secure) {
        val window = (view.context as? android.app.Activity)?.window
        if (secure) window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (secure) window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
    // beta27: the cloud only; the phone's files are the Files side's job. beta34: the Files side's explorer. rc6 (owner's
    // item 10, N-251: "a page that changes slides in from its side"): the Safe comes in from the right and the cloud
    // back from the left, PRISM's page motion.
    dev.nostafobic.prism.design.PageSwitch(space, label = "Cloud or Safe", forward = { _, to -> to == CloudSpace.Safe }) { shown ->
        if (shown == CloudSpace.Cloud) CloudFiles(cloud, prefs, CloudSpace.Cloud, account, cloudPlace, openSafe = { space = CloudSpace.Safe },
            moveToSafe = { waiting = it; space = CloudSpace.Safe })
        else if (safe == SafePhase.Open) CloudFiles(cloud, prefs, CloudSpace.Safe, account, safePlace, leave = { space = CloudSpace.Cloud })
        else PrismPage {
            lockedTop()
            SafeGate(cloud, safe)
        }
    }
    if (waiting.isNotEmpty() && space == CloudSpace.Safe && safe == SafePhase.Open)
        MoveAcross(cloud, waiting, CloudSpace.Cloud, CloudSpace.Safe, close = { waiting = emptyList() })
}

private fun kotlinx.coroutines.CoroutineScope.cancel() = coroutineContext[kotlinx.coroutines.Job]?.cancel()

@Composable
internal fun SafeGate(cloud: Cloud, phase: SafePhase) {
    when (phase) {
        SafePhase.Checking -> Working("Looking for your Safe…")
        is SafePhase.Working -> Working(phase.step + "…")
        SafePhase.NotSetUp -> SafeSetup(cloud)
        is SafePhase.Recovery -> RecoveryStep(phase.key, "The Safe's recovery key", "the Safe's passphrase", cloud::safeRecoverySaved)
        is SafePhase.Locked -> SafeLocked(cloud, phase.error)
        is SafePhase.Failed -> GlassPanel {
            SectionTitle("The Safe couldn't be set up")
            ErrorNote(phase.message)
            GlassButton("Try again", { cloud.lockSafe(); cloud.refresh() })
        }
        SafePhase.Open -> Unit
    }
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
    return dev.nostafobic.prism.design.padKeyFor(screen, reserved)
}

/** What the Safe is, behind the (i) next to its title (beta21: it used to fill the setup page). */
@Composable
private fun SafeInfoDialog(close: () -> Unit) {
    GlassDialog(close, "About the Safe", actions = { GlassButton("Got it", close, kind = ButtonKind.Primary) }) {
        Feature(R.drawable.ic_key, "Its own PIN or password", "Different from your cloud's. Even someone who knows your cloud passphrase can't open the Safe.")
        Feature(R.drawable.ic_fingerprint, "Fingerprint on this phone", "After the first unlock, this phone opens the Safe with your fingerprint. The PIN or password always works too.")
        Feature(R.drawable.ic_lock, "Stays private on the phone", "No screenshots while it's open. Photos open inside PRISM only, and it locks when you leave.")
        Note("A PIN is quick but easier to guess than a password for someone who gets into your Telegram. Nobody can reset either: after setting one up you get a recovery key to keep.")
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
    GlassPanel(spacing = PrismSpace.m) {
        GlassSegmented(listOf(true to "6-digit PIN", false to "Password"), usePin, { usePin = it; first = ""; second = ""; confirming = false }, Modifier.fillMaxWidth())
        if (usePin) {
            PrismText(if (!confirming) "Choose a 6-digit PIN" else "Type the same PIN again", style = Prism.type.headline,
                modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            if (!confirming) PinField(first, { first = it }, onDone = { confirming = true }, keySize = key)
            else PinField(second, { second = it }, shake = shake, keySize = key, onDone = { again ->
                if (again == first) { cloud.setupSafe(first.toCharArray(), pin = true); first = ""; second = "" }
                else { second = ""; shake++ }
            })
        } else {
            // beta20: typed on PRISM's own keyboard unless the user picks the phone's (with a warning for other companies' keyboards).
            val ready = first.length >= 8 && first == second
            SecretEntry(listOf(SecretSlot("Safe password", first, { first = it }), SecretSlot("Type it again", second, { second = it })),
                "Set up", ready = ready, onDone = { if (ready) { cloud.setupSafe(first.toCharArray()); first = ""; second = "" } })
            val mismatch = second.length >= first.length && second.isNotEmpty() && second != first
            Note(when {
                mismatch -> "The two don't match."
                first.length < 8 -> "At least 8 characters."
                else -> "You'll get a recovery key next."
            }, if (mismatch) PrismColors.Caution else PrismColors.Muted)
        }
    }
}

@Composable
private fun SafeLocked(cloud: Cloud, error: String) {
    val context = LocalContext.current
    var secret by remember { mutableStateOf("") }
    var recovery by rememberSaveable { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    val canFinger = remember { SafeLock.available(context) }
    // beta21: only a fingerprint (never the phone's screen lock) opens the Safe, or its own PIN or password. In
    // "ask for both" mode the fingerprint comes after the PIN instead.
    val finger: (() -> Unit)? = when {
        !canFinger || cloud.strict -> null
        cloud.safeRemembered -> ({ cloud.openRememberedSafe(context) })
        cloud.fingerprintOn -> ({ cloud.unlockSafeWithFingerprint(context) })
        else -> null
    }
    // Ask for the fingerprint straight away, once, like a phone's lock screen.
    LaunchedEffect(Unit) { if (error.isEmpty() && !recovery) finger?.invoke() }
    // beta80 (owner: a Safe set up with a 6-digit PIN "asks for password" on another phone, which "keeps hackers in
    // confusion, but the user gets confused too"): the PIN pad or the keyboard can be chosen here. Which one the Safe uses
    // isn't stored in the cloud (that would tell anyone it's six digits); what opens it is remembered on this phone.
    var usePin by rememberSaveable { mutableStateOf(cloud.safeUsesPin) }
    val word = if (usePin) "PIN" else "password"
    // beta22: the fingerprint as on a Pixel's lock screen: thin ridges on the pad, no button around them.
    val fingerKey: @Composable () -> Unit = {
        Box(Modifier.size(56.dp).prismClickable(label = "Unlock with fingerprint", shape = CircleShape) { finger?.invoke() },
            contentAlignment = Alignment.Center) { PrismIcon(R.drawable.ic_fingerprint, null, size = 38.dp, tint = PrismColors.White) }
    }
    GlassPanel(spacing = PrismSpace.m) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            PrismIcon(R.drawable.ic_lock, null, size = 18.dp, tint = PrismColors.Muted)
            Column(Modifier.weight(1f)) {
                PrismText(if (recovery) "Enter the Safe's recovery key" else "Enter the Safe's $word", style = Prism.type.headline)
                if (cloud.strict && cloud.fingerprintOn && !recovery) Note("Then confirm with your fingerprint.")
            }
            // With a password, the fingerprint button sits by the heading (with a PIN it's on the pad, left of 0).
            if (finger != null && (recovery || !usePin)) fingerKey()
        }
        if (!recovery && usePin) {
            PinField(secret, { secret = it }, shake = error.hashCode().takeIf { error.isNotBlank() } ?: 0, keySize = safePadKey(472.dp),
                corner = if (finger != null) fingerKey else null, onDone = { pin -> cloud.unlockSafe(pin.toCharArray(), context); secret = "" })
            if (error.isNotBlank()) ErrorNote(error.replace("passphrase", "PIN"))
        } else if (!recovery) {
            SecretEntry(listOf(SecretSlot("Safe password", secret, { secret = it })), "Unlock", ready = secret.isNotEmpty(),
                onDone = { cloud.unlockSafe(secret.toCharArray(), context); secret = "" })
            if (error.isNotBlank()) ErrorNote(error.replace("passphrase", "password"))
        } else {
            SecretEntry(listOf(SecretSlot("Recovery key", code, { code = it }, hidden = false)), "Unlock", ready = code.length >= 32,
                onDone = { cloud.unlockSafeWithRecovery(code) }, accept = { c -> c.uppercaseChar().takeIf { it in 'A'..'Z' || it in '0'..'9' || it == '-' } },
                maxLength = 48, upper = true, monospace = true)
            if (error.isNotBlank()) ErrorNote(error)
        }
        if (!recovery) GlassButton(if (usePin) "Use password instead" else "Use PIN instead", { usePin = !usePin; secret = "" },
            icon = if (usePin) R.drawable.ic_edit else R.drawable.ic_keypad, kind = ButtonKind.Chip)
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
            GlassButton(if (recovery) "Use the $word" else "Recovery key", { recovery = !recovery }, icon = if (recovery) null else R.drawable.ic_key, kind = ButtonKind.Link)
            Box(Modifier.weight(1f))
            ForgotSafe(cloud, word)
        }
    }
}

/** For a Safe whose PIN or password and recovery key are lost (beta19): the only way out is to delete it. */
@Composable
private fun ForgotSafe(cloud: Cloud, word: String) {
    var asking by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    GlassButton("Forgot it?", { asking = true }, icon = dev.nostafobic.prism.R.drawable.ic_key, kind = ButtonKind.Link)
    if (asking) GlassDialog({ asking = false }, "Forgot the $word?", actions = {
        GlassButton("Cancel", { asking = false }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Delete the Safe", { asking = false; deleting = true }, kind = ButtonKind.Danger)
    }) {
        Note("The recovery key you got when you set up the Safe opens it too: tap Recovery key.")
        Note("Lost both? Then nobody can open the Safe, not even PRISM. You can delete it and set up a new one.")
    }
    if (deleting) DeleteSafeDialog(cloud) { deleting = false }
}

/** Deleting the Safe (beta19): a plain warning, typing DELETE, then the phone's screen lock when it has one. */
@Composable
private fun DeleteSafeDialog(cloud: Cloud, close: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var typed by remember { mutableStateOf("") }
    GlassDialog(onDismiss = close, title = "Delete the Safe?", actions = {
        GlassButton("Cancel", close, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Delete", {
            SafeLock.confirm(context, "Delete the Safe") { ok, _ ->
                if (ok) {
                    close()
                    cloud.deleteSafe { error -> toast.show(error ?: "The Safe was deleted. You can set up a new one.", error = error != null) }
                }
            }
        }, kind = ButtonKind.Danger, enabled = typed.trim() == "DELETE")
    }) {
        ErrorNote("Every file in the Safe is deleted from your Telegram for good. Nobody can bring them back: not with the PIN, the password or the recovery key.")
        Note("Your main cloud isn't touched. Afterwards you can set up a new Safe.")
        GlassField(typed, { typed = it.take(12) }, Modifier.fillMaxWidth(), label = "Type DELETE to confirm",
            keyboardOptions = KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Characters, autoCorrectEnabled = false))
    }
}

/** The Safe's settings (beta21: behind the gear in the open Safe, no longer in the Cloud side's Settings). */
@Composable
private fun SafeSettingsDialog(cloud: Cloud, close: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var finger by remember { mutableStateOf(cloud.safeFingerprint) }
    var strict by remember { mutableStateOf(cloud.strict) }
    val canUse = remember { SafeLock.available(context) }
    var changing by remember { mutableStateOf<Boolean?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val word = if (cloud.safeUsesPin) "PIN" else "password"
    GlassDialog(close, "Safe settings", actions = { GlassButton("Done", close, kind = ButtonKind.Primary) }) {
        if (canUse) {
            ToggleRow("Unlock with fingerprint", "On this phone only. The $word always works too.", finger, { on ->
                cloud.setSafeFingerprint(on); finger = cloud.safeFingerprint; strict = cloud.strict
                toast.show(if (on) "The Safe opens with your fingerprint on this phone" else "The Safe asks for the $word every time")
            })
            if (finger) ToggleRow("Ask for both", "The $word and then your fingerprint, every time, for extra caution.", strict, { on ->
                if (!on) { cloud.setStrict(false); strict = false }
                else cloud.setFingerprint(context, true) { error ->
                    if (error != null) toast.show(error, error = true) else { cloud.setStrict(true); strict = true }
                }
            })
            Note("The Safe's key is kept sealed by Android's Keystore and opens only with a fingerprint, never the phone's screen lock. A new phone, or PRISM after reinstalling, asks for the $word once.")
        } else Note("Fingerprint unlock needs a fingerprint set up in Android's settings. Until then the Safe asks for its $word.")
        GlassDivider()
        GlassButton(if (cloud.safeUsesPin) "Switch to a password" else "Switch to a 6-digit PIN", { changing = !cloud.safeUsesPin },
            Modifier.fillMaxWidth(), icon = R.drawable.ic_key)
        GlassButton("Lock now", { close(); cloud.lockSafe() }, Modifier.fillMaxWidth(), icon = R.drawable.ic_lock)
        GlassButton("Delete the Safe", { deleting = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_trash, kind = ButtonKind.Danger)
    }
    changing?.let { toPin -> ChangeSafeSecret(cloud, toPin) { changing = null } }
    if (deleting) DeleteSafeDialog(cloud) { deleting = false; close() }
}

// -------------------------------------------------------------------------------------------------
// The Cloud Explorer (beta34): the Files side's explorer, exploring the cloud
// -------------------------------------------------------------------------------------------------

private const val HOME = "home"
private fun dirPlace(id: String) = "dir:$id"

/** The Upload picker's place: "upload:" and the cloud folder files go to (empty: the top of the cloud). */
private const val UPLOAD = "upload:"

/**
 * Upload (beta72, owner: "an Upload button that opens the Files browser"): PRISM's own Files browser as a picker for
 * the cloud folder [target]. A tap picks a file, holding a folder picks all of it, and Upload sends them there; then
 * [close] returns to the folder. Android's own picker stays one tap away (From another app) for files PRISM's browser
 * can't reach (other apps' storage, a memory card, Drive), and is all there is while "All files access" is off.
 * beta88 (owner: "no folder uploading option in the safe"): the Safe's Add here is the same picker, folders and their
 * sub-folders too, with Copy or Move (the originals leave the phone once they're stored in the Safe).
 */
/** beta97: folders about to go up, what they're called on screen, and how to start once asked ([FolderTwinsGate]). */
internal class FolderUpload(val folders: List<java.io.File>, val space: CloudSpace, val into: String, val go: (moves: Map<String, String>) -> Unit)

/**
 * beta97 (owner: "when I upload a folder, if some files of the folder already exist in cloud, don't upload the files
 * twice, instead, move the existing files in that uploaded folder. Ask for confirmation … showing a list of the already
 * existing files"; chose Move them in): before [request]'s folders go up, the files already in the cloud are found; if
 * there are any, they're listed (each with where it is now), all ticked, and the ticked ones move into the new folder
 * instead of being uploaded. An unticked one stays where it is (and isn't uploaded twice either).
 */
@Composable
internal fun FolderTwinsGate(request: FolderUpload?, dismiss: () -> Unit) {
    request ?: return
    val context = LocalContext.current
    val cloud = remember { Cloud.get(context) }
    var twins by remember(request) { mutableStateOf<List<Cloud.Twin>?>(null) }
    val left = remember(request) { androidx.compose.runtime.mutableStateListOf<String>() }
    LaunchedEffect(request) {
        val found = runCatching { cloud.folderTwins(request.folders, request.space) }.getOrDefault(emptyList())
        if (found.isEmpty()) { request.go(emptyMap()); dismiss() } else twins = found
    }
    val list = twins
    if (list == null) {
        GlassDialog(dismiss, "Checking your cloud…", actions = {
            GlassButton("Cancel", dismiss, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        }) { Note("Looking for files of ${request.into} that are already in your cloud, so none goes up twice."); GlassProgress(null) }
        return
    }
    val moving = list.count { it.file.path !in left }
    GlassDialog(dismiss, "${list.size} already in your cloud", actions = {
        GlassButton("Cancel", dismiss, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(if (moving > 0) "Move $moving in, upload" else "Upload", {
            request.go(list.filter { it.file.path !in left }.associate { it.file.path to it.node.id }); dismiss()
        }, kind = ButtonKind.Primary)
    }) {
        Note("These files of ${request.into} are already in your cloud. Instead of being uploaded again, the ticked ones move into ${request.into}. Untick one to leave it where it is; it isn't uploaded twice either way.")
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
            items(list, key = { it.file.path }) { t ->
                ExplorerRow(t.file.name, "Now in ${t.where}", R.drawable.ic_doc, folder = false, selecting = true, selected = t.file.path !in left,
                    onClick = { if (t.file.path in left) left.remove(t.file.path) else left.add(t.file.path) })
            }
        }
    }
}

@Composable
private fun CloudUploadPicker(cloud: Cloud, prefs: Preferences, target: String, space: CloudSpace, close: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val fly = dev.nostafobic.prism.design.LocalFlyFx.current
    val granted = dev.nostafobic.prism.rememberFilesAccess()
    val safe = space == CloudSpace.Safe
    val where = if (target == CloudIndex.ROOT) (if (safe) "the top of the Safe" else "the top of your cloud")
        else cloud.engineFor(space)?.index?.get(target)?.name ?: "this folder"
    var pickedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var pickedFiles by remember { mutableStateOf<Pair<List<java.io.File>, List<java.io.File>>?>(null) }
    val other = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        if (safe) { pickedUris = uris; return@rememberLauncherForActivityResult }
        cloud.upload(uris, target)
        fly.fly(R.drawable.ic_cloud_upload, "tab:cloud-backup")
        toast.show(if (uris.size == 1) "Uploading 1 file" else "Uploading ${uris.size} files")
        close()
    }
    // beta96: Installed apps, beside the phone's files and another app's. rc3 (owner: "you placed installed apk upload
    // button on the top, put it inside apks option"): with All files access it's APKs → Installed; without it (no APKs
    // tile to open), it stays beside From another app.
    var installed by rememberSaveable { mutableStateOf(false) }
    var asking by remember { mutableStateOf<FolderUpload?>(null) }
    val fromApps: @Composable () -> Unit = {
        dev.nostafobic.prism.design.ButtonRow {
            GlassButton("Installed apps", { installed = true }, Modifier.weight(1f), icon = R.drawable.ic_apps, kind = ButtonKind.Secondary)
            GlassButton("From another app", { other.launch(arrayOf("*/*")) }, Modifier.weight(1f), icon = R.drawable.ic_link, kind = ButtonKind.Secondary)
        }
    }
    val fromOther: @Composable () -> Unit = {
        GlassButton("From another app", { other.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_link, kind = ButtonKind.Secondary)
    }
    val title = if (safe) "Add to the Safe" else "Upload"
    // rc6 (owner's item 10, N-251): Installed apps comes in from the right, the picker back from the left (its own
    // Back closes it).
    dev.nostafobic.prism.design.PageSwitch(installed, label = "Upload installed apps", forward = { _, to -> to }) { apps ->
    if (apps) dev.nostafobic.prism.CloudAppsPicker(target, space, where) { installed = false }
    else if (!granted) dev.nostafobic.prism.AccessGate(title, onBack = close, extra = fromApps)
    else dev.nostafobic.prism.PhoneBrowser(prefs, title,
        if (safe) "To $where. Tap files to pick them, or hold a folder to add all of it, with its folders inside."
        else "To $where. Tap files to pick them, or hold a folder to send all of it.",
        upload = { files, folders ->
            if (safe) pickedFiles = files to folders
            else if (folders.isEmpty()) { if (files.isNotEmpty()) cloud.uploadFiles(files, target); close() }
            // beta97: files of the folders already in the cloud are asked about first (FolderTwinsGate).
            else asking = FolderUpload(folders, space, if (folders.size == 1) folders[0].name else "these folders") { moves ->
                if (files.isNotEmpty()) cloud.uploadFiles(files, target)
                folders.forEach { cloud.uploadFolderInto(it, target, moves = moves) }
                close()
            }
        }, uploadLabel = if (safe) "Add" else "Upload", onBack = close, homeExtra = fromOther,
        installedApps = { back -> dev.nostafobic.prism.CloudAppsPicker(target, space, where, title = "APKs", close = back) })
    }
    FolderTwinsGate(asking) { asking = null }

    if (pickedUris.isNotEmpty()) SafeCopyOrMove(if (pickedUris.size == 1) "1 file" else "${pickedUris.size} files", { pickedUris = emptyList() },
        copy = { cloud.upload(pickedUris, target, space) },
        move = {
            cloud.upload(pickedUris, target, space, removeOriginals = true) { kept ->
                if (kept > 0) toast.show("Added. $kept original${if (kept == 1) "" else "s"} couldn't be removed from the phone; delete ${if (kept == 1) "it" else "them"} yourself.")
            }
        }, done = { pickedUris = emptyList(); fly.fly(R.drawable.ic_lock, "tab:cloud-backup"); close() })
    pickedFiles?.let { (files, folders) ->
        val what = listOfNotNull(
            files.size.takeIf { it > 0 }?.let { "$it file${if (it == 1) "" else "s"}" },
            folders.size.takeIf { it > 0 }?.let { "$it folder${if (it == 1) "" else "s"}" },
        ).joinToString(" and ")
        SafeCopyOrMove(what, { pickedFiles = null },
            copy = {
                if (files.isNotEmpty()) cloud.uploadFiles(files, target, space)
                folders.forEach { cloud.uploadFolderInto(it, target, space) }
            },
            move = {
                if (files.isNotEmpty()) cloud.uploadFiles(files, target, space) { file, stored -> if (stored) PhoneFiles.delete(context, file) }
                folders.forEach { cloud.uploadFolderInto(it, target, space, removeOriginals = true) }
            }, folders = folders.isNotEmpty(),
            done = {
                pickedFiles = null
                fly.fly(R.drawable.ic_lock, "tab:cloud-backup")
                toast.show("Adding $what to the Safe")
                close()
            })
    }
}

/** Copy or Move into the Safe (beta23; beta88 for folders too): Move removes each original once it's stored. */
@Composable
internal fun SafeCopyOrMove(what: String, dismiss: () -> Unit, copy: () -> Unit, move: () -> Unit, done: () -> Unit, folders: Boolean = false) {
    GlassDialog(dismiss, "Add $what to the Safe", actions = {
        GlassButton("Cancel", dismiss, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Copy", { copy(); done() })
        GlassButton("Move", { move(); done() }, kind = ButtonKind.Primary)
    }) {
        Note("Move removes each original from the phone once it's safely stored in the Safe. Copy leaves the originals where they are.")
        if (folders) Note("Folders keep their folders inside. Hidden files are left out.")
    }
}

/**
 * The cloud's files (beta34, owner: "make the cloud explorer 100% identical to the file explorer"). A home like the
 * Files side's (the storage card, Kinds, Places) and, from it, the same explorer built from the same pieces
 * (Explorer.kt): the title with what's here, the folder's path, the Name / Size / Date / Type chips with Select and New
 * folder, the same rows, hold to select, the action bar, the More menu, Details, the folder picker, the photo grid and
 * the slide between folders. Only the cloud has: Upload here, the encrypted-or-not note, Save to the phone, Share
 * (downloads first) and the Safe, which is the same explorer behind its lock.
 */
@Composable
private fun CloudFiles(cloud: Cloud, prefs: Preferences, space: CloudSpace, account: String, placeState: MutableState<String>,
    openSafe: () -> Unit = {}, leave: () -> Unit = {}, moveToSafe: (List<String>) -> Unit = {}) {
    var place by placeState
    val safe = space == CloudSpace.Safe
    // beta72 (owner: the Cloud side shows only the cloud): Upload opens the Files browser as a picker ("upload:<folder id>"),
    // a page deeper than where it was opened; Back or an upload returns there.
    var returnTo by rememberSaveable { mutableStateOf(HOME) }
    fun go(from: String, to: String) { if (to.startsWith(UPLOAD)) returnTo = from; place = to }
    LaunchedEffect(Unit) { cloud.refresh() }
    fun depth(p: String): Int = when {
        p == HOME -> 0
        p.startsWith(UPLOAD) -> depth(returnTo) + 1
        p.startsWith("dir:") -> 1 + (cloud.engineFor(space)?.index?.path(p.removePrefix("dir:"))?.size ?: 0)
        else -> 1
    }
    /** Where Back goes from [p]; null leaves this space (the Safe back to the cloud). */
    fun parentOf(p: String): String? = when {
        p.startsWith(UPLOAD) -> returnTo
        p.startsWith("dir:") -> {
            val id = p.removePrefix("dir:")
            if (id == CloudIndex.ROOT) (if (safe) null else HOME) else dirPlace(cloud.engineFor(space)?.index?.get(id)?.parent ?: CloudIndex.ROOT)
        }
        p == HOME -> null
        else -> HOME
    }
    fun up(p: String) { parentOf(p)?.let { place = it } ?: leave() }
    BackHandler(parentOf(place) != null) { up(place) }
    // beta64: into a folder the page comes in from the right; back, from the left (PRISM's page motion).
    dev.nostafobic.prism.design.PageSwitch(place, label = "Cloud place", forward = { from, to -> depth(to) >= depth(from) }) { current ->
        when {
            current == HOME -> CloudHomePage(cloud, account, openSafe) { go(current, it) }
            current.startsWith(UPLOAD) -> CloudUploadPicker(cloud, prefs, current.removePrefix(UPLOAD), space) { place = returnTo }
            // beta77: photo albums' Edit albums and Look-alikes, from the home's Albums section.
            current == ALBUMS_EDIT -> CloudAlbumsEdit(cloud) { place = HOME }
            else -> CloudBrowse(cloud, prefs, space, current, open = { go(current, it) }, up = { up(current) }, moveToSafe = moveToSafe)
        }
    }
}

/** The Cloud home (beta34): like the Files side's, with the cloud's own card and the Safe. */
@Composable
private fun CloudHomePage(cloud: Cloud, account: String, openSafe: () -> Unit, open: (String) -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val version by cloud.version.collectAsState()
    val problem by cloud.problem.collectAsState()
    val index = cloud.engine?.index
    val all = remember(version) { index?.all()?.toList().orEmpty() }
    val usage = remember(version) { index?.usage() ?: (0L to 0) }
    val special = remember(all) { all.filter { it.folder && it.parent == CloudIndex.ROOT && it.name in BACKUP_FOLDERS }.sortedBy { it.name } }
    val stats = remember(all) {
        val files = all.filter { !it.folder }
        fun of(key: String) = files.filter { kindOf(it) == key }.let { it.size to it.sumOf { n -> n.size } }
        CLOUD_KINDS.associate { (key, _) -> key to of(key) }
    }
    var newFolder by remember { mutableStateOf(false) }
    val stars by dev.nostafobic.prism.cloud.CloudStars.ids.collectAsState()
    LaunchedEffect(Unit) { dev.nostafobic.prism.cloud.CloudStars.load(context) }
    val starred = remember(all, stars) {
        val index = cloud.engine?.index
        all.filter { it.folder && it.id in stars }.sortedBy { it.name.lowercase() }
            .map { it to (index?.path(it.parent)?.joinToString(" / ") { n -> n.name }?.ifBlank { null } ?: "Your cloud") }
    }
    dev.nostafobic.prism.design.PullToRefresh({ cloud.refresh(); kotlinx.coroutines.delay(900) }) {
        CloudHomeContent(account, usage.second.toLong(), all.count { it.folder }, Formatter.formatShortFileSize(context, usage.first), stats, special,
            starred = starred,
            onUpload = { open(UPLOAD + CloudIndex.ROOT) }, onFolder = { newFolder = true },
            onSync = { cloud.refresh(); toast.show("Checking for changes") }, openSafe = openSafe, open = open,
            banner = { CloudConnectionCard(cloud, problem) }, albums = { CloudAlbums(cloud, version, open) })
    }
    if (newFolder) NewFolderDialog(true, false, { newFolder = false }) { name, encrypted ->
        newFolder = false
        cloud.makeFolder(CloudIndex.ROOT, name, encrypted) { error -> if (error != null) toast.show(error, error = true) }
    }
}

/** What the Cloud home shows, for the screen and its screenshot test. [stats] is count and bytes per kind. */
@Composable
internal fun CloudHomeContent(account: String, files: Long, folders: Int, size: String, stats: Map<String, Pair<Int, Long>>, special: List<CloudNode>,
    onUpload: () -> Unit, onFolder: () -> Unit, onSync: () -> Unit, openSafe: () -> Unit, open: (String) -> Unit, banner: @Composable () -> Unit = {},
    albums: @Composable () -> Unit = {}, starred: List<Pair<CloudNode, String>> = emptyList()) {
    val context = LocalContext.current
    PrismPage {
        LargeTitle("Cloud", account)
        // beta51: a connection problem (with Reconnect) or the one-time background tip, above everything else.
        banner()
        HeroCard(files, folders, size, onUpload, onFolder, onSync)
        SafeCard(openSafe)
        GroupLabel("Kinds")
        CLOUD_KINDS.chunked(2).forEach { pair ->
            Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                pair.forEach { (key, label) ->
                    val (count, bytes) = stats[key] ?: (0 to 0L)
                    KindTile(label, "$count · ${Formatter.formatShortFileSize(context, bytes)}",
                        cloudKindIcon(key), Modifier.weight(1f).fillMaxHeight()) { open("kind:$key") }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
        albums()
        GroupLabel("Places")
        GlassPanel(spacing = PrismSpace.xs, contentPadding = androidx.compose.foundation.layout.PaddingValues(PrismSpace.s)) {
            PlaceRow(R.drawable.ic_folder_grid, "Cloud Explorer", "$folders folder${if (folders == 1) "" else "s"} · $files file${if (files == 1L) "" else "s"}") {
                open(dirPlace(CloudIndex.ROOT))
            }
            // beta97 (owner): the folders you starred, a tap away.
            starred.forEach { (node, path) -> PlaceRow(R.drawable.ic_star_filled, node.name, path) { open(dirPlace(node.id)) } }
            special.forEach { node ->
                PlaceRow(when (node.name) {
                    CameraBackup.FOLDERS -> R.drawable.ic_backup
                    CameraBackup.FOLDER -> R.drawable.ic_photo
                    "App backups" -> R.drawable.ic_apps
                    else -> R.drawable.ic_phone
                }, node.name, when (node.name) {
                    CameraBackup.FOLDERS -> "Folders backed up from the phone"
                    CameraBackup.FOLDER -> "The old camera-roll backup"
                    "App backups" -> "Apps saved from the phone"
                    else -> "Files sent from the phone"
                }) { open(dirPlace(node.id)) }
            }
        }
    }
}

@DrawableRes private fun cloudKindIcon(key: String) = when (key) {
    "photos" -> R.drawable.ic_image
    "videos" -> R.drawable.ic_video
    "audio" -> R.drawable.ic_music
    else -> R.drawable.ic_doc
}

/** The date a cloud file shows and sorts by: when the file itself last changed, else when it was uploaded. */
internal fun cloudDate(node: CloudNode) = if (node.modified > 0) node.modified else node.at

/** The same kinds as the Files side's (for icons and the Type order). */
internal fun cloudKind(node: CloudNode) = if (node.folder) dev.nostafobic.prism.files.FileKind.Folder else PhoneFiles.kind(node.name, node.mime)

/** Sorted like the Files side (PhoneFiles.sorted): folders first, then by the chosen order; a folder's size is its item count. */
internal fun sortCloud(nodes: List<CloudNode>, sort: FileSort, counts: Map<String, Int>): List<CloudNode> {
    fun size(n: CloudNode) = if (n.folder) (counts[n.id] ?: 0).toLong() else n.size
    val order = when (sort.by) {
        "size" -> compareBy<CloudNode> { size(it) }
        "date" -> compareBy { cloudDate(it) }
        "type" -> compareBy<CloudNode> { cloudKind(it).ordinal }.thenBy { it.name.substringAfterLast('.', "").lowercase(java.util.Locale.US) }
        else -> compareBy { it.name.lowercase(java.util.Locale.ROOT) }
    }
    return nodes.sortedWith(compareBy<CloudNode> { !it.folder }.then(if (sort.descending) order.reversed() else order))
}

/** How big a selection is, folders with everything in them. */
/**
 * rc2 (owner's item-1 loophole A: Save and Share skipped the folders in a selection): the files of [chosen], each with
 * the folders between the chosen folder and it (the chosen folder's own name first), so a saved folder keeps its
 * shape on the phone. A chosen file has no folders.
 */
/** rc2: the most cloud files Share downloads for one share sheet. */
internal const val SHARE_LIMIT = 100

internal fun cloudFilesOf(index: CloudIndex?, chosen: List<CloudNode>): List<Pair<CloudNode, List<String>>> {
    index ?: return chosen.filter { !it.folder }.map { it to emptyList() }
    val seen = HashSet<String>()
    return chosen.flatMap { pick ->
        if (!pick.folder) listOf(pick to emptyList())
        else index.descendants(pick.id).mapNotNull { index.get(it) }.filter { !it.folder }.map { file ->
            val folders = index.path(file.parent)
            file to folders.drop(folders.indexOfFirst { it.id == pick.id }.coerceAtLeast(0)).map { it.name }
        }
    }.filter { seen.add(it.first.id) }
}

private fun selectionBytes(index: CloudIndex?, ids: List<String>): Long {
    index ?: return 0
    val chosen = ids.mapNotNull { index.get(it) }
    val folders = chosen.filter { it.folder }.map { it.id }
    val files = chosen.filter { !it.folder }.sumOf { it.size }
    if (folders.isEmpty()) return files
    return files + index.all().filter { n -> !n.folder && folders.any { f -> index.isInside(n.parent, f) } }.sumOf { it.size }
}

/** A cloud file or folder: the explorer kit's row, with the cloud's one mark (not encrypted). */
@Composable
internal fun CloudEntryRow(node: CloudNode, items: Int, space: CloudSpace, selecting: Boolean, selected: Boolean, onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null, thumb: (suspend () -> Bitmap?)? = null, bounds: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
    detail: String? = null, opening: Opening? = null) {
    val context = LocalContext.current
    val described = entryDetail(context, node.folder, if (node.folder) items.toLong() else node.size, cloudDate(node))
    ExplorerRow(node.name, detail ?: described, fileKindIcon(cloudKind(node)), node.folder, selecting, selected, onClick, onLongClick,
        thumbKey = node.id to node.thumb, thumb = thumb, bounds = bounds, description = described, opening = opening) {
        if (space == CloudSpace.Cloud && !node.encrypted) PrismIcon(R.drawable.ic_lock_open_rot, "Not encrypted", size = 14.dp, tint = PrismColors.Caution)
    }
}

/**
 * A cloud folder, a kind of file, or the Safe, as the Files side's sortable list with selection (beta34). Hold a row
 * (or tap Select) to pick; the top bar shows how many and how big, the tab bar becomes Save, Move, Share, Delete and
 * More (Open in another app, Rename, Details, Invert selection). Photos & videos is the photo grid.
 */
@Composable
private fun CloudBrowse(cloud: Cloud, prefs: Preferences, space: CloudSpace, place: String, open: (String) -> Unit, up: () -> Unit,
    moveToSafe: (List<String>) -> Unit = {}) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    val safe = space == CloudSpace.Safe
    val version by cloud.version.collectAsState()
    val index = cloud.engineFor(space)?.index
    val folderId = place.removePrefix("dir:").takeIf { place.startsWith("dir:") }
    val kind = place.removePrefix("kind:").takeIf { place.startsWith("kind:") }
    // beta77: an album's photos and videos ("album:<key>"; never in the Safe).
    val album = place.removePrefix(ALBUM_PLACE).takeIf { place.startsWith(ALBUM_PLACE) && !safe }
    val albumsVersion by dev.nostafobic.prism.photos.PhotoAlbums.cloud.version.collectAsState()
    val albumSet by dev.nostafobic.prism.photos.PhotoAlbums.albums.collectAsState()
    val albumsWork by dev.nostafobic.prism.photos.PhotoAlbums.cloud.work.collectAsState()
    var movingTo by remember { mutableStateOf(false) }
    // A folder deleted on another phone: go back up.
    val gone = folderId != null && folderId != CloudIndex.ROOT && index != null && index.get(folderId) == null
    LaunchedEffect(gone) { if (gone) up() }
    var sortKey by rememberSaveable(place) { mutableStateOf(prefs.fileSort) }
    val sort = FileSort.of(sortKey)
    val counts = remember(version, space) { index?.all()?.groupingBy { it.parent }?.eachCount().orEmpty() }
    val entries = remember(version, place, sortKey, space, if (album != null) albumsVersion else 0) {
        val raw = when {
            index == null -> emptyList()
            folderId != null -> index.children(folderId)
            kind != null -> index.all().filter { !it.folder && kindOf(it) == kind }
            album != null -> index.all().filter { !it.folder && it.kind == CloudNode.Kind.Image && dev.nostafobic.prism.photos.PhotoAlbums.cloud.albumOf(it.id) == album }
            else -> emptyList()
        }
        sortCloud(raw, sort, counts)
    }
    val path = remember(version, folderId, space) { folderId?.let { index?.path(it) }.orEmpty() }
    val title = when {
        kind != null -> CLOUD_KINDS.firstOrNull { it.first == kind }?.second ?: "Files"
        album != null -> albumSet.label(album)
        folderId == CloudIndex.ROOT -> if (safe) "Safe" else "Cloud Explorer"
        else -> path.lastOrNull()?.name ?: if (safe) "Safe" else "Cloud Explorer"
    }
    val summary = if (entries.isEmpty()) "Empty"
        else "${entries.size} item${if (entries.size == 1) "" else "s"} · ${Formatter.formatShortFileSize(context, entries.filter { !it.folder }.sumOf { it.size })}"
    val encrypted = safe || folderId == null || (index?.encrypts(folderId) ?: true)
    // beta35: a list with songs or videos opens the connection to Telegram's file servers, so the first one starts sooner.
    val firstMedia = entries.firstOrNull { it.kind == CloudNode.Kind.Audio || it.kind == CloudNode.Kind.Video }
    LaunchedEffect(firstMedia?.id) { firstMedia?.let { cloud.warmConnection(space, it) } }

    var selecting by rememberSaveable(place) { mutableStateOf(false) }
    val selected = remember(place) { androidx.compose.runtime.mutableStateListOf<String>() }
    var deleting by remember { mutableStateOf<List<String>>(emptyList()) }
    var newFolder by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<CloudNode?>(null) }
    var details by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf<List<CloudNode>>(emptyList()) }
    var external by remember { mutableStateOf<CloudNode?>(null) }
    // beta96: a file PRISM can't show, waiting for a yes before it's downloaded; and whether it's on the phone already.
    var asking by remember { mutableStateOf<CloudNode?>(null) }
    var onPhone by remember { mutableStateOf<dev.nostafobic.prism.SavedFile?>(null) }
    var across by remember { mutableStateOf<List<String>>(emptyList()) }
    var safeSettings by remember { mutableStateOf(false) }
    fun stop() { selecting = false; selected.clear() }
    fun toggle(id: String) {
        if (id in selected) { selected.remove(id); dev.nostafobic.prism.design.PrismHaptics.tick(view) }
        else { selected.add(id); dev.nostafobic.prism.design.PrismHaptics.select(view) }
    }
    fun nodes(): List<CloudNode> = selected.mapNotNull { index?.get(it) }
    PruneSelection(selected, if (index == null) null else entries.map { it.id })
    BackHandler(selecting) { stop() }
    // beta25: photos as the Google Photos-style grid; a picture opens growing out of its tile and lands back.
    // beta50 (owner): videos are their own kind, two to a row like the Library's.
    val grid = kind == "photos" || album != null
    val videos = kind == "videos"
    // beta91 (owner: "the group series option … should be across the app"; chose the Videos views): series and sets of
    // movies as one card, as in the Library, with the same switch (kept for the cloud) and a page per group.
    val groupPrefs = remember { context.getSharedPreferences("prism.cloud.view", android.content.Context.MODE_PRIVATE) }
    var grouping by remember { mutableStateOf(groupPrefs.getBoolean("group", true)) }
    var openGroup by rememberSaveable(place) { mutableStateOf<String?>(null) }
    val groupEntries = remember(entries, grouping, videos) {
        if (!videos) emptyList() else if (grouping) VideoGroups.group(entries) { it.name } else entries.map { VideoGroups.Entry.Single(it) }
    }
    val shownGroup = groupEntries.firstNotNullOfOrNull { e -> (e as? VideoGroups.Entry.Group)?.takeIf { it.title == openGroup } }
    BackHandler(shownGroup != null && !selecting) { openGroup = null }
    // rc6 (owner's item 10, N-251): a series opened comes in from the right, all the videos back from the left; the
    // title and tools stay, and the list keeps its place.
    val slide = dev.nostafobic.prism.design.rememberPartSlide(shownGroup?.title) { _, to -> to != null }
    /** A group card picks or drops all of its videos at once (beta94, owner: "I can't select a video group"). */
    fun toggleGroup(ids: List<String>) {
        if (ids.all { it in selected }) { selected.removeAll(ids.toSet()); dev.nostafobic.prism.design.PrismHaptics.tick(view) }
        else { selected.addAll(ids.filter { it !in selected }); dev.nostafobic.prism.design.PrismHaptics.select(view) }
    }
    val bounds = remember { HashMap<String, androidx.compose.ui.geometry.Rect>() }
    val picks = selected.toList()
    val bytes = remember(picks, version) { if (picks.isEmpty()) null else selectionBytes(index, picks) }
    // The bars below are set once when selecting starts; these keep what they show current.
    val shownBytes by androidx.compose.runtime.rememberUpdatedState(bytes)
    // beta94 (owner: selecting all inside a series deleted the videos outside it too): Select all and Invert cover what
    // the page shows, so inside a group only that group's videos.
    val shownEntries by androidx.compose.runtime.rememberUpdatedState(shownGroup?.items ?: entries)
    // beta27: what an action did flies to where it shows: transfers to the Backup tab.
    val fly = dev.nostafobic.prism.design.LocalFlyFx.current
    val here = folderId ?: CloudIndex.ROOT

    // beta51 (owner): files being fetched to open (true once they're here), so their rows show it.
    val opening = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    /** Fetches [node] (the row shows how far), then hands the file to [use]. A tap on a file already coming does nothing. */
    fun fetching(node: CloudNode, use: suspend (java.io.File) -> Unit) {
        if (node.id in opening) return
        opening[node.id] = false
        scope.launch {
            try {
                val started = android.os.SystemClock.uptimeMillis()
                val file = cloud.fetchToCache(node, space)
                // A file that had to come from the cloud shows its tick for a moment; one already here opens at once.
                if (android.os.SystemClock.uptimeMillis() - started > 250) { opening[node.id] = true; kotlinx.coroutines.delay(420) }
                use(file)
            } catch (e: Exception) {
                if (e !is kotlinx.coroutines.CancellationException) toast.show(e.message ?: "Couldn't open ${node.name}.", error = true)
            } finally { opening.remove(node.id) }
        }
    }
    fun openExternally(node: CloudNode) = fetching(node) { file -> openGrowing(view, GrabFiles.uriFor(context, file), node.name, bounds[node.id]) }
    fun save(picks: List<CloudNode>) {
        // rc2: chosen folders are saved with everything in them, as folders under Cloud.
        val files = cloudFilesOf(index, picks)
        if (files.isEmpty()) { toast.show("Nothing to save: the folders are empty."); return }
        stop()
        fly.fly(R.drawable.ic_download, "tab:cloud-backup")
        toast.show(if (files.size == 1) "Saving ${files[0].first.name}" else "Saving ${files.size} files")
        // rc7: the cloud runs the saves (leaving this screen doesn't end them as "Saved 0 of 1"); a stop isn't an error.
        val where = prefs.destination.label
        cloud.saveAll(files, prefs.destination, space) { r -> savedNote(r, where)?.let { (text, error) ->
            if (!error && r.stopped == 0) dev.nostafobic.prism.design.PrismHaptics.confirm(view)
            toast.show(text, error = error)
        } }
    }
    /** Share needs the files on the phone: they're downloaded first (to PRISM's cache), then handed to the share sheet. */
    fun share(picks: List<CloudNode>) {
        // rc2: chosen folders share what's in them; each file is downloaded first, so not too many at once.
        val files = cloudFilesOf(index, picks).map { it.first }
        if (files.isEmpty()) { toast.show("Nothing to share: the folders are empty."); return }
        if (files.size > SHARE_LIMIT) { toast.show("That's ${files.size} files: share up to $SHARE_LIMIT at once, or Save them.", error = true); return }
        stop()
        toast.show(if (files.size == 1) "Getting ${files[0].name} ready…" else "Getting ${files.size} files ready…")
        scope.launch {
            val ready = files.mapNotNull { node -> runCatching { cloud.fetchToCache(node, space) }.getOrNull()?.let { it to node.name } }
            if (ready.isEmpty()) { toast.show("Couldn't download them to share.", error = true); return@launch }
            val uris = ArrayList(ready.map { GrabFiles.uriFor(context, it.first) })
            val intent = if (uris.size == 1) android.content.Intent(android.content.Intent.ACTION_SEND).putExtra(android.content.Intent.EXTRA_STREAM, uris[0]).setType(GrabFiles.mimeType(ready[0].second))
                else android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, uris).setType("*/*")
            runCatching {
                context.startActivity(android.content.Intent.createChooser(intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    val install = rememberInstaller()
    val viewer = rememberImageViewer()
    var gridTouch: MediaGridTouch? = null
    /** beta26: pictures open in PRISM's own viewer, swiping through the others in this view. */
    fun showPictures(node: CloudNode) {
        val pictures = entries.filter { it.kind == CloudNode.Kind.Image }
        viewer.show(pictures.map { n ->
            ViewerItem(n.id, n.name, cloudDate(n),
                load = { max ->
                    if (safe) cloud.safeImage(n)
                    else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        val file = cloud.fetchToCache(n, space)
                        // beta91: a photo with an old, small preview gets a sharp one kept on this phone.
                        cloud.keepSharpPreview(n, file)
                        decodePicture(file, max)
                    }
                },
                openElsewhere = if (safe) null else ({ scope.launch { runCatching { openElsewhere(context, GrabFiles.uriFor(context, cloud.fetchToCache(n, space)), n.name) } } }),
                save = if (safe) null else ({
                    fly.fly(R.drawable.ic_download, "tab:cloud-backup")
                    val where = prefs.destination.label
                    cloud.saveAll(listOf(n to emptyList()), prefs.destination, space) { r -> savedNote(r, where)?.let { (text, error) -> toast.show(text, error = error) } }
                }),
                delete = { cloud.delete(n.id, space); true },
            )
        }, pictures.indexOfFirst { it.id == node.id }.coerceAtLeast(0), boundsOf = { key -> gridTouch?.boundsOf(key) ?: bounds[key] })
    }
    fun openNode(node: CloudNode) {
        if (node.folder) { open(dirPlace(node.id)); return }
        when {
            node.kind == CloudNode.Kind.Image -> showPictures(node)
            // Apps restored from the cloud install right here (N-43).
            dev.nostafobic.prism.files.ApkInstaller.installable(node.name) -> fetching(node) { file -> install(file, node.name.substringBeforeLast('.')) }
            // beta32/33: songs and videos stream straight from the cloud, with the others in this list as the queue.
            node.kind == CloudNode.Kind.Audio || node.kind == CloudNode.Kind.Video -> {
                val queue = entries.filter { !it.folder && it.kind == node.kind }.ifEmpty { listOf(node) }
                val start = queue.indexOfFirst { it.id == node.id }.coerceAtLeast(0)
                PlayerActivity.open(context, queue.map { dev.nostafobic.prism.cloud.CloudStreams.uri(space, it) }, queue.map { it.name }, start, secure = safe)
            }
            safe -> external = node
            // beta96 (owner: "when I click on a document/file … it starts downloading the file silently. Make it ask to
            // download the file and show downloading progress in backup section"): asked first, saved in Downloads /
            // PRISM / Cloud (where Save puts it), then opened; one already there opens at once.
            else -> scope.launch {
                onPhone = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    dev.nostafobic.prism.GrabFiles.existing(context, prefs.destination.copy(section = "Cloud"), node.name, node.size)
                }
                asking = node
            }
        }
    }

    // The selection takes over the top bar and the tab bar, as on the Files side.
    val bars = dev.nostafobic.prism.ui.shell.LocalShellBars.current
    androidx.compose.runtime.DisposableEffect(selecting) {
        if (selecting) {
            bars.top = {
                val list = shownEntries
                SelectionTop(selected.size, shownBytes, list.isNotEmpty() && selected.size == list.size, close = { stop() }, toggleAll = {
                    if (selected.size == list.size) selected.clear() else { selected.clear(); selected.addAll(list.map { it.id }) }
                    dev.nostafobic.prism.design.PrismHaptics.select(view)
                })
            }
            bars.bottom = {
                SelectionBar(selected.isNotEmpty(), listOfNotNull(
                    SelectionKey(R.drawable.ic_download, if (safe) "Save copy" else "Save") {
                        val list = nodes()
                        when {
                            list.isEmpty() -> toast.show("Pick files or folders to save.")
                            safe -> exporting = list
                            else -> save(list)
                        }
                    },
                    SelectionKey(R.drawable.ic_move, "Move") { moving = true },
                    if (safe) null else SelectionKey(R.drawable.ic_share, "Share") {
                        val list = nodes()
                        if (list.isEmpty()) toast.show("Pick files or folders to share.") else share(list)
                    },
                    SelectionKey(R.drawable.ic_trash, "Delete", danger = true) { deleting = selected.toList() },
                    SelectionKey(R.drawable.ic_more, "More") { more = true },
                ))
            }
        }
        onDispose { bars.top = null; bars.bottom = null }
    }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val touch = remember { MediaGridTouch(gridState, scope) }
    gridTouch = touch
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        if (touch.opened != null) scope.launch { touch.landing.snapTo(1.08f); touch.landing.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 320f)) }
        onPauseOrDispose { }
    }
    val cloudStars by dev.nostafobic.prism.cloud.CloudStars.ids.collectAsState()
    LaunchedEffect(Unit) { dev.nostafobic.prism.cloud.CloudStars.load(context) }
    val tools = when {
        folderId == null -> emptyList()
        safe -> listOf(ExplorerTool(R.drawable.ic_cloud_upload, "Add here") { open(UPLOAD + folderId) },
            ExplorerTool(R.drawable.ic_settings, "Safe settings") { safeSettings = true })
        // beta97: a folder can be starred where it is.
        folderId == CloudIndex.ROOT -> listOf(ExplorerTool(R.drawable.ic_cloud_upload, "Upload here") { open(UPLOAD + folderId) })
        else -> listOf(ExplorerTool(R.drawable.ic_cloud_upload, "Upload here") { open(UPLOAD + folderId) },
            if (folderId in cloudStars) ExplorerTool(R.drawable.ic_star_filled, "Starred") { dev.nostafobic.prism.cloud.CloudStars.set(context, folderId, false); toast.show("Star removed") }
            else ExplorerTool(R.drawable.ic_star, "Star") { dev.nostafobic.prism.cloud.CloudStars.set(context, folderId, true); toast.show("Starred: it's on the Cloud's home") })
    }
    dev.nostafobic.prism.design.PullToRefresh({ cloud.refresh(); kotlinx.coroutines.delay(900) }) {
    if (grid) {
        val edge = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.toPx() }
        dev.nostafobic.prism.ui.shell.PrismLazyGridPage(
            Modifier.mediaGridTouch(touch, selected, { selecting }, { selecting = true },
                open = { tile, from -> index?.get(tile.key)?.let { node -> bounds[node.id] = from; openNode(node) } }, edge = edge, view = view),
            state = gridState,
        ) {
            item(key = "title", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { LargeTitle(title, summary, onBack = up) }
            item(key = "tools", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Box(Modifier.padding(bottom = PrismSpace.s)) {
                    SortBar(sort, { sortKey = it.key }, selecting, { if (it) selecting = true else stop() }, null)
                }
            }
            if (entries.isEmpty()) item(key = "empty", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                if (album != null) EmptyState(albumIcon(album), "Nothing here yet",
                    "Photos and videos sorted into this album appear here. To add one, hold it in another album, then More → Move to album.")
                else EmptyState(R.drawable.ic_photo, "Nothing here", "Photos in your cloud appear here.")
            }
            else mediaTiles(
                entries.map { n ->
                    GridTile(n.id, cloudDate(n), n.kind == CloudNode.Kind.Video, n.name,
                        if (n.durationMs > 0) mediaClock(n.durationMs) else "") { if (n.thumb != null) cloud.thumbnail(n, space) else null }
                },
                grouped = sort.by == "date", selecting = selecting, selected = selected, touch = touch,
                tap = { tile -> if (selecting) toggle(tile.key) else index?.get(tile.key)?.let(::openNode) },
                hold = { tile -> if (!selecting) { selecting = true; selected.add(tile.key) } },
            )
        }
    } else PrismLazyPage {
        item(key = "title") { LargeTitle(title, summary, onBack = up) }
        if (path.isNotEmpty()) item(key = "path") { Note(path.joinToString(" / ") { it.name }) }
        // The cloud's own note: a folder whose files go up as they are, not encrypted.
        if (!encrypted) item(key = "plain") {
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                PrismIcon(R.drawable.ic_lock_open_rot, null, size = 16.dp, tint = PrismColors.Caution)
                WarningNote("Files here are uploaded as they are, not encrypted.")
            }
        }
        item(key = "tools") {
            SortBar(sort, { sortKey = it.key }, selecting, { if (it) selecting = true else stop() },
                if (folderId != null) ({ newFolder = true }) else null, tools)
        }
        // beta95 (owner: "add continue watching feature in cloud videos too… last watched videos don't show up like file
        // side videos section"): the cloud's videos you stopped part-way, as on Files → Videos (never the Safe's).
        if (videos && !safe && !selecting && shownGroup == null && entries.isNotEmpty()) item(key = "continue") {
            val memory by dev.nostafobic.prism.PlaybackMemory.version.collectAsState()
            val asItems = remember(entries) { entries.associateBy { cloudLibraryItem(space, it) } }
            val going = remember(asItems, memory) { continuing(context, asItems.keys.toList()) }
            Box(Modifier.partSlide(slide)) {
                ContinueWatching(going, thumb = { item -> asItems[item]?.let { n -> if (n.thumb != null) cloud.thumbnail(n, space)?.asImageBitmap() else null } }) { item ->
                    asItems[item]?.let(::openNode)
                }
            }
        }
        if (videos && entries.size > 1 && shownGroup == null) item(key = "grouping") {
            dev.nostafobic.prism.design.GlassChoiceChip("Group series", grouping, {
                grouping = !grouping
                groupPrefs.edit().putBoolean("group", grouping).apply()
            }, Modifier.partSlide(slide))
        }
        when {
            entries.isEmpty() -> item(key = "empty") {
                when {
                    kind != null -> EmptyState(R.drawable.ic_cloud, "Nothing here yet", "Files of this kind appear here once they're in your cloud.")
                    folderId != CloudIndex.ROOT -> EmptyState(R.drawable.ic_folder, "Nothing here", "This folder has no files.")
                    safe -> EmptyState(R.drawable.ic_lock, "The Safe is empty", "Tap the upload button above to move private files in.")
                    else -> EmptyState(R.drawable.ic_folder, "Your cloud is empty", "Tap the upload button above to add files, or make a folder.")
                }
            }
            videos && shownGroup != null -> {
                val group = shownGroup
                item(key = "group-title") {
                    // rc7 (owner: two identical round back buttons "do different jobs"): leaving the series is a small chip above
                    // its title ("‹ All videos"), not the big round button that leaves the Videos page.
                    Column(Modifier.partSlide(slide), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
                        dev.nostafobic.prism.design.SeriesBack { openGroup = null }
                        PrismText(group.title, style = Prism.type.title, maxLines = 2)
                        Note("${group.items.size} videos · ${Formatter.formatShortFileSize(context, group.items.sumOf { it.size })}")
                    }
                }
                videoRows(group.items, { it.id }) { node, modifier, index ->
                    CloudVideoCard(cloud, node, space, modifier.partSlide(slide), if (selecting) node.id in selected else null,
                        onClick = {
                            if (selecting) toggle(node.id)
                            else PlayerActivity.open(context, group.items.map { dev.nostafobic.prism.cloud.CloudStreams.uri(space, it) }, group.items.map { it.name }, index, secure = safe)
                        },
                        onHold = { if (!selecting) { selecting = true; selected.add(node.id) } else toggle(node.id) })
                }
            }
            videos -> videoRows(groupEntries, { e -> when (e) { is VideoGroups.Entry.Single -> e.item.id; is VideoGroups.Entry.Group -> "group:" + e.title } }) { e, modifier, _ ->
                when (e) {
                    is VideoGroups.Entry.Single -> CloudVideoCard(cloud, e.item, space, modifier.partSlide(slide), if (selecting) e.item.id in selected else null,
                        onClick = { if (selecting) toggle(e.item.id) else openNode(e.item) },
                        onHold = { if (!selecting) { selecting = true; selected.add(e.item.id) } else toggle(e.item.id) })
                    is VideoGroups.Entry.Group -> {
                        val ids = e.items.map { it.id }
                        CloudVideoCard(cloud, e.items.first(), space, modifier.partSlide(slide), if (selecting) ids.all { it in selected } else null,
                            onClick = { if (selecting) toggleGroup(ids) else openGroup = e.title },
                            onHold = { if (!selecting) { selecting = true; selected.addAll(ids.filter { it !in selected }) } else toggleGroup(ids) }, group = e)
                    }
                }
            }
            else -> items(entries, key = { it.id }) { node ->
                // beta27: rows slide into place, and out when they're deleted or moved.
                Box(Modifier.animateItem()) {
                    CloudEntryRow(node, counts[node.id] ?: 0, space, selecting, node.id in selected,
                        onClick = { if (selecting) toggle(node.id) else openNode(node) },
                        onLongClick = { if (!selecting) { selecting = true; selected.add(node.id) } else toggle(node.id) },
                        // beta43: songs show their cover too (read once from the song when it has no preview yet).
                        thumb = if (node.thumb != null || node.kind == CloudNode.Kind.Audio) ({ cloud.cover(node, space) }) else null,
                        bounds = { bounds[node.id] = it }, opening = opening[node.id]?.let { done -> openingState(cloud, space, node.id, done) })
                }
            }
        }
    }
    }

    if (newFolder && folderId != null) NewFolderDialog(encrypted, safe, { newFolder = false }) { name, enc ->
        newFolder = false
        cloud.makeFolder(folderId, name, enc, space) { error -> if (error != null) toast.show(error, error = true) }
    }
    if (deleting.isNotEmpty()) {
        val list = deleting.mapNotNull { index?.get(it) }
        ConfirmDelete(list.size, { deleting = emptyList() },
            note = when {
                safe -> "They're removed from the Safe for good. Folders are deleted with everything in them."
                album != null -> "They're deleted from your Telegram for good, not only from this album. To keep them, use More → Remove from album."
                else -> "They're deleted from your Telegram for good. Folders are deleted with everything in them."
            }) {
            list.forEach { cloud.delete(it.id, space) }
            deleting = emptyList(); stop()
            dev.nostafobic.prism.design.PrismHaptics.confirm(view)
            toast.show("Deleted")
        }
    }
    if (more) {
        val one = selected.singleOrNull()?.let { index?.get(it) }
        dev.nostafobic.prism.design.GlassMenu(listOfNotNull(
            one?.takeIf { !it.folder }?.let { node -> dev.nostafobic.prism.design.MenuItem(R.drawable.ic_eye, "Open in another app") { stop(); if (safe) external = node else openExternally(node) } },
            one?.let { node -> dev.nostafobic.prism.design.MenuItem(R.drawable.ic_edit, "Rename") { renaming = node } },
            // rc2 (owner's item-1 loophole B): in an album, pictures can leave it without being deleted.
            if (album != null) dev.nostafobic.prism.design.MenuItem(R.drawable.ic_close, "Remove from album") {
                val ids = selected.toList()
                dev.nostafobic.prism.photos.PhotoAlbums.remove(context, dev.nostafobic.prism.photos.PhotoAlbums.Side.Cloud, ids)
                stop(); dev.nostafobic.prism.design.PrismHaptics.confirm(view)
                toast.show(if (ids.size == 1) "Removed from ${albumSet.label(album)}; it's still in your cloud" else "Removed ${ids.size} from ${albumSet.label(album)}; they're still in your cloud")
            } else null,
            // beta77: with the cloud's albums on, photos and videos can be put in another album (or a new one).
            if (!safe && albumsWork != dev.nostafobic.prism.photos.PhotoAlbums.Work.Off && nodes().any { it.kind == CloudNode.Kind.Image })
                dev.nostafobic.prism.design.MenuItem(R.drawable.ic_albums, "Move to album") { movingTo = true } else null,
            // beta88 (owner): files and folders move between the cloud and the Safe (down to this phone, up with the other key).
            dev.nostafobic.prism.design.MenuItem(if (safe) R.drawable.ic_cloud_upload else R.drawable.ic_lock_folder, if (safe) "Move to the cloud" else "Move to the Safe") {
                val ids = selected.toList()
                when {
                    safe || cloud.engineFor(CloudSpace.Safe) != null -> across = ids
                    else -> {
                        stop()
                        toast.show(if (cloud.safe.value == SafePhase.NotSetUp) "Set up the Safe first; then pick where they go." else "Unlock the Safe; then pick where they go.")
                        moveToSafe(ids)
                    }
                }
            },
            // beta97: star the folders picked (not in the Safe).
            nodes().filter { it.folder }.takeIf { it.isNotEmpty() && !safe }?.let { folders ->
                val all = folders.all { it.id in cloudStars }
                dev.nostafobic.prism.design.MenuItem(if (all) R.drawable.ic_star_filled else R.drawable.ic_star, if (all) "Remove star" else "Star") {
                    folders.forEach { dev.nostafobic.prism.cloud.CloudStars.set(context, it.id, !all) }
                    stop(); toast.show(if (all) "Stars removed" else "Starred: on the Cloud's home")
                }
            },
            dev.nostafobic.prism.design.MenuItem(R.drawable.ic_info, "Details") { details = true },
            dev.nostafobic.prism.design.MenuItem(R.drawable.ic_invert, "Invert selection") {
                val now = shownEntries.map { it.id }.filter { it !in selected }
                selected.clear(); selected.addAll(now); dev.nostafobic.prism.design.PrismHaptics.select(view)
            },
        ), onDismiss = { more = false })
    }
    if (across.isNotEmpty()) MoveAcross(cloud, across, space, if (safe) CloudSpace.Cloud else CloudSpace.Safe, close = { across = emptyList() }, started = { stop() })
    if (movingTo) MoveToAlbumMenu(album, { movingTo = false }) { key ->
        movingTo = false
        val media = nodes().filter { it.kind == CloudNode.Kind.Image }.map { it.id }
        dev.nostafobic.prism.photos.PhotoAlbums.move(context, dev.nostafobic.prism.photos.PhotoAlbums.Side.Cloud, media, key)
        stop()
        dev.nostafobic.prism.design.PrismHaptics.confirm(view)
        toast.show(if (media.size == 1) "Moved to ${albumSet.label(key)}" else "Moved ${media.size} to ${albumSet.label(key)}")
    }
    if (moving) {
        val ids = selected.toList()
        CloudFolderPicker(cloud, space, ids, here, { moving = false }) { target ->
            moving = false
            val list = ids.mapNotNull { index?.get(it) }.filter { it.parent != target }
            stop()
            list.forEach { cloud.move(it.id, target, space) }
            dev.nostafobic.prism.design.PrismHaptics.confirm(view)
            val name = if (target == CloudIndex.ROOT) (if (safe) "Safe" else "Cloud Explorer") else index?.get(target)?.name.orEmpty()
            toast.show(if (list.isEmpty()) "Already there" else "Moved to $name")
        }
    }
    renaming?.let { node ->
        NameDialog("Rename", node.name, "Rename", { renaming = null }) { name ->
            renaming = null
            cloud.rename(node.id, name.trim(), space); stop()
        }
    }
    if (details) {
        val list = nodes()
        GlassDialog({ details = false }, if (list.size == 1) "Details" else "${list.size} items", actions = { GlassButton("Done", { details = false }, kind = ButtonKind.Primary) }) {
            val folders = list.count { it.folder }
            PrismText(listOfNotNull(
                (list.size - folders).takeIf { it > 0 }?.let { "$it file${if (it == 1) "" else "s"}" },
                folders.takeIf { it > 0 }?.let { "$it folder${if (it == 1) "" else "s"}" },
                bytes?.let { Formatter.formatFileSize(context, it) },
            ).joinToString(" · "))
            val stamp = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
            list.singleOrNull()?.let { one ->
                Note("In " + cloud.location(space, one))
                if (one.modified > 0) Note("Changed " + stamp.format(java.util.Date(one.modified)))
                if (one.at > 0) Note("Uploaded " + stamp.format(java.util.Date(one.at)))
                if (!one.folder) Note(one.mime.ifBlank { PhoneFiles.mimeOf(one.name) }.ifBlank { "Unknown type" })
                if (!safe) Note(if (one.encrypted) "Encrypted on this phone before upload" else "Not encrypted: stored as it is", if (one.encrypted) PrismColors.Muted else PrismColors.Caution)
            } ?: list.map { it.parent }.distinct().let { places -> Note(if (places.size == 1) "In " + cloud.location(space, list[0]) else "In ${places.size} places") }
        }
    }
    if (exporting.isNotEmpty()) GlassDialog({ exporting = emptyList() }, "Save copies to the phone?", actions = {
        GlassButton("Cancel", { exporting = emptyList() }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Save copies", { val files = exporting; exporting = emptyList(); save(files) }, kind = ButtonKind.Primary)
    }) { Note("The copies are decrypted and saved in ${prefs.destination.label} / Cloud, where other apps can see them. The files stay in the Safe too.") }
    if (safeSettings) SafeSettingsDialog(cloud) { safeSettings = false }
    asking?.let { node ->
        val here = onPhone
        GlassDialog({ asking = null }, if (here != null) "It's on this phone" else "Download this file?", actions = {
            GlassButton("Cancel", { asking = null }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
            if (here != null) GlassButton("Open", {
                asking = null
                runCatching { openGrowing(view, here.uri, node.name, bounds[node.id]) }.onFailure { toast.show("No app here opens ${node.name}.", error = true) }
            }, kind = ButtonKind.Primary)
            else GlassButton("Download", {
                asking = null
                fly.fly(R.drawable.ic_download, "tab:cloud-backup")
                toast.show("Downloading ${node.name}")
                scope.launch {
                    runCatching { cloud.save(node, prefs.destination, space) }
                        .onSuccess { saved -> runCatching { openGrowing(view, saved.uri, node.name, bounds[node.id]) } }
                        .onFailure { e -> if (e !is kotlinx.coroutines.CancellationException) toast.show(e.message ?: "Couldn't download ${node.name}.", error = true) }
                }
            }, kind = ButtonKind.Primary)
        }) {
            PrismText(node.name, style = Prism.type.headline, maxLines = 2)
            if (here != null) Note("${Formatter.formatShortFileSize(context, node.size)} · already in ${prefs.destination.label} / Cloud, so it opens from there.")
            else Note("${Formatter.formatShortFileSize(context, node.size)}. PRISM can't show this kind of file itself, so it's saved in ${prefs.destination.label} / Cloud and opens in another app when it's here. Its progress shows on Backup.")
        }
    }
    external?.let { node ->
        GlassDialog({ external = null }, "Open in another app?", actions = {
            GlassButton("Cancel", { external = null }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
            GlassButton("Open", { external = null; openExternally(node) }, kind = ButtonKind.Primary)
        }) { Note("PRISM can't show this kind of file itself. Opening it gives the other app a decrypted copy, which stays on this phone until the Safe locks.") }
    }
}

// -------------------------------------------------------------------------------------------------
// Photo albums (beta77, N-170): the cloud's photos, sorted on this phone from their previews
// -------------------------------------------------------------------------------------------------

/** The cloud's photos and videos, newest first, grouped by the album each shows in. */
private fun cloudAlbumMembers(cloud: Cloud): Map<String, List<CloudNode>> {
    val shelf = dev.nostafobic.prism.photos.PhotoAlbums.cloud
    val out = LinkedHashMap<String, MutableList<CloudNode>>()
    cloud.engine?.index?.all()?.filter { !it.folder && it.kind == CloudNode.Kind.Image }?.sortedByDescending { cloudDate(it) }?.forEach { n ->
        shelf.albumOf(n.id)?.let { out.getOrPut(it) { ArrayList() }.add(n) }
    }
    return out
}

/** The Cloud home's Albums section, and Look-alikes under it. New uploads are sorted as the home opens or the cloud changes. */
@Composable
private fun CloudAlbums(cloud: Cloud, cloudVersion: Long, open: (String) -> Unit) {
    val context = LocalContext.current
    val albums = dev.nostafobic.prism.photos.PhotoAlbums
    val side = dev.nostafobic.prism.photos.PhotoAlbums.Side.Cloud
    LaunchedEffect(Unit) { albums.load(context) }
    val work by albums.cloud.work.collectAsState()
    val version by albums.cloud.version.collectAsState()
    val set by albums.albums.collectAsState()
    LaunchedEffect(cloudVersion) { if (albums.cloudOpen(cloud)) albums.refresh(context, side) { albums.cloudItems(cloud) } }
    val members = remember(cloudVersion, version) { cloudAlbumMembers(cloud) }
    val cards = remember(members, set) {
        albumCards(set, members.mapValues { it.value.size }) { key ->
            val newest = members[key]?.firstOrNull { it.thumb != null }
            (newest?.id to newest?.thumb) to newest?.let { n -> suspend { cloud.thumbnail(n) } }
        }
    }
    AlbumsSection(work, cards, "in your cloud from its small preview, here on the phone (never the Safe's)",
        onSort = { if (albums.cloudOpen(cloud)) albums.sort(context, side) { albums.cloudItems(cloud) } },
        onStop = { albums.stop(side) }, onEdit = { open(ALBUMS_EDIT) }, open = open)
}

@Composable
private fun CloudAlbumsEdit(cloud: Cloud, onBack: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val albums = dev.nostafobic.prism.photos.PhotoAlbums
    val version by albums.cloud.version.collectAsState()
    val cloudVersion by cloud.version.collectAsState()
    val set by albums.albums.collectAsState()
    val counts = remember(version, cloudVersion, set) { cloudAlbumMembers(cloud).mapValues { it.value.size } }
    // beta79: an album of your own can be filled from cloud folders, on a page of its own.
    var folderFor by rememberSaveable { mutableStateOf<String?>(null) }
    dev.nostafobic.prism.design.PageSwitch(folderFor, label = "Album folders", forward = { _, to -> to != null }) { key ->
        if (key == null) AlbumsEditPage(counts, onBack, side = "cloud", onFolders = { folderFor = it },
            onSortAgain = {
                if (albums.cloudOpen(cloud)) { albums.sortAgain(context, dev.nostafobic.prism.photos.PhotoAlbums.Side.Cloud) { albums.cloudItems(cloud) }; toast.show("Sorting your cloud's photos again") }
            })
        else CloudFolderPage(cloud, "Fill ${set.label(key)}", "Photos in the folders you choose, now and later, go into this album.",
            set.folders[key].orEmpty().filter { it.startsWith("cloud:") }.map { it.removePrefix("cloud:") }.toSet(), close = { folderFor = null }) { path ->
            albums.edit(context) { it.toggleFolder(key, "cloud:$path") }
            folderFor = null
        }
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
    val fly = dev.nostafobic.prism.design.LocalFlyFx.current
    val view = androidx.compose.ui.platform.LocalView.current
    val toSafe = to == CloudSpace.Safe
    var into by remember { mutableStateOf<String?>(null) }
    val index = cloud.engineFor(from)?.index
    // What's moving: every file, in folders too, and how big they are together.
    val files = remember(ids) {
        ids.mapNotNull { index?.get(it) }.flatMap { n -> if (n.folder) index?.descendants(n.id).orEmpty().mapNotNull { index?.get(it) } else listOf(n) }.filter { !it.folder }
    }
    val label = ids.singleOrNull()?.let { index?.get(it)?.name } ?: "${ids.size} items"
    val place = if (toSafe) "the Safe" else "your cloud"
    val target = into
    if (target == null) {
        CloudFolderPicker(cloud, to, emptyList(), CloudIndex.ROOT, close, title = if (toSafe) "Move to the Safe" else "Move to the cloud", across = true) { into = it }
        return
    }
    val plain = !toSafe && cloud.engineFor(to)?.index?.encrypts(target) == false
    GlassDialog(close, "Move $label to $place?", actions = {
        GlassButton("Back", { into = null }, icon = R.drawable.ic_chevron_back, kind = ButtonKind.Quiet)
        GlassButton("Move", {
            close(); started()
            fly.fly(if (toSafe) R.drawable.ic_lock else R.drawable.ic_cloud_upload, "tab:cloud-backup")
            toast.show("Moving $label to $place. Backup shows how far it's got.")
            cloud.moveAcross(ids, from, to, target) { moved, failed ->
                if (failed == 0) { dev.nostafobic.prism.design.PrismHaptics.confirm(view); toast.show("Moved $label to $place") }
                else toast.show("Moved $moved. $failed couldn't move and stayed where ${if (failed == 1) "it was" else "they were"}; Backup says why.", error = true)
            }
        }, kind = ButtonKind.Primary)
    }) {
        Note(if (toSafe) "Telegram can't change how a file is locked where it is. So PRISM downloads each file to this phone, uploads it again encrypted with the Safe's key, and only then deletes it from your cloud."
            else "PRISM downloads each file from the Safe to this phone, uploads it again into your cloud, and only then deletes it from the Safe.")
        if (plain) WarningNote("The folder you picked keeps files as they are: they won't be encrypted in your cloud.")
        if (files.isNotEmpty()) Note("${if (files.size == 1) "1 file" else "${files.size} files"}, ${Formatter.formatShortFileSize(context, files.sumOf { it.size })}: it takes about as long as downloading and uploading ${if (files.size == 1) "it" else "them"}. It carries on if you leave this screen or PRISM.")
        Note("A file that can't move stays where it was. Folders come along with what's inside.")
    }
}

/** Picks a cloud folder to move into (beta34), like the Files side's: open folders, go up, make a new one. */
@Composable
private fun CloudFolderPicker(cloud: Cloud, space: CloudSpace, moving: List<String>, start: String, dismiss: () -> Unit,
    title: String = "Move to", across: Boolean = false, pick: (String) -> Unit) {
    val index = cloud.engineFor(space)?.index ?: return
    val version by cloud.version.collectAsState()
    val toast = LocalToast.current
    var at by remember { mutableStateOf(start.takeIf { it == CloudIndex.ROOT || index.get(it)?.folder == true } ?: CloudIndex.ROOT) }
    var creating by remember { mutableStateOf(false) }
    val folders = remember(at, version) { index.children(at).filter { it.folder && it.id !in moving }.sortedBy { it.name.lowercase() } }
    val path = remember(at, version) { index.path(at) }
    val root = if (space == CloudSpace.Safe) "Safe" else "Cloud Explorer"
    // A folder can't go inside itself.
    val blocked = moving.any { id -> index.get(id)?.folder == true && index.isInside(at, id) && at != CloudIndex.ROOT }
    val nodes = remember(moving) { moving.mapNotNull { index.get(it) } }
    GlassDialog(dismiss, title, actions = {
        GlassButton("Cancel", dismiss, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(if (across) "Here" else "Move here", { pick(at) }, kind = ButtonKind.Primary, enabled = !blocked)
    }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            if (at != CloudIndex.ROOT) GlassIconButton(R.drawable.ic_chevron_back, "Up", { at = path.dropLast(1).lastOrNull()?.id ?: CloudIndex.ROOT })
            Column(Modifier.weight(1f)) {
                PrismText(path.lastOrNull()?.name ?: root, style = Prism.type.headline, maxLines = 1)
                Note(path.joinToString(" / ") { it.name }.ifBlank { "Top" })
            }
            GlassIconButton(R.drawable.ic_folder_add, "New folder", { creating = true }, tint = PrismColors.Muted)
        }
        Box(Modifier.fillMaxWidth().height(300.dp)) {
            if (folders.isEmpty()) Note(if (across) "No folders inside. Tap Here to put them here." else "No folders inside. Tap Move here to put them here.")
            else androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize()) {
                items(folders, key = { it.id }) { f -> MenuRow(R.drawable.ic_folder, f.name) { at = f.id } }
            }
        }
        // beta88: from the Safe, a folder that keeps files as they are would store them unencrypted.
        if (across) { if (space == CloudSpace.Cloud && !index.encrypts(at)) WarningNote("Files here are stored as they are, not encrypted.") }
        else if (space == CloudSpace.Cloud && nodes.any { !it.folder && index.encrypts(at) != it.encrypted }) WarningNote("Files keep how they were uploaded: encrypted ones stay encrypted, others stay as they are. Upload again to change that.")
    }
    if (creating) NameDialog("New folder", "", "Create", { creating = false }) { name ->
        creating = false
        cloud.makeFolder(at, name.trim(), index.encrypts(at), space) { error -> if (error != null) toast.show(error, error = true) }
    }
}

/**
 * The transfers' summary (beta96, owner: "the transfers show only six uploading files at a time … show them all as a
 * list"; chose grouped): how far everything moving has got, its speed and time left, Stop all and Clear finished, and
 * why it may be slow (Telegram's waits and its speed limit for free accounts). The rows follow it in groups (Now,
 * Waiting, Failed, Done), every file listed.
 */
@Composable
internal fun TransfersSummary(list: List<CloudTransfer>, clear: () -> Unit) {
    val context = LocalContext.current
    val cloud = Cloud.get(context)
    val until by dev.nostafobic.prism.cloud.TelegramLimits.until.collectAsState()
    val slowed by dev.nostafobic.prism.cloud.TelegramLimits.slowed.collectAsState()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(until, slowed) { while (until > System.currentTimeMillis() || dev.nostafobic.prism.cloud.TelegramLimits.slowedNow()) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) }; now = System.currentTimeMillis() }
    val active = list.filter { it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running }
    val counted = list.filter { it.state != CloudTransfer.State.Failed && it.total > 0 }
    val size = counted.sumOf { it.total }
    val done = counted.sumOf { if (it.state == CloudTransfer.State.Done) it.total else it.done.coerceAtMost(it.total) }
    val finished = list.count { it.state == CloudTransfer.State.Done }
    GlassPanel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            Column(Modifier.weight(1f)) {
                PrismText("Transfers", style = Prism.type.headline)
                Note(listOfNotNull(
                    "$finished of ${list.size} done",
                    if (size > 0) "${Formatter.formatShortFileSize(context, done)} of ${Formatter.formatShortFileSize(context, size)}" else null,
                ).joinToString(" · "))
            }
            if (active.isNotEmpty()) GlassButton("Stop all", cloud::stopTransfers, kind = ButtonKind.Danger)
            else if (list.any { it.state == CloudTransfer.State.Done || it.state == CloudTransfer.State.Failed })
                GlassButton("Clear", clear, icon = dev.nostafobic.prism.R.drawable.ic_clean, kind = ButtonKind.Secondary)
        }
        if (active.isNotEmpty()) {
            GlassProgress(if (size > 0) (done.toFloat() / size).coerceIn(0f, 1f) else null)
            dev.nostafobic.prism.design.TransferRateNote("all", done, size)
        }
        // Telegram's own limits: PRISM waits them out and goes on by itself.
        if (until > now) WarningNote("Telegram asked PRISM to slow down. Uploads continue in ${((until - now) / 1000).let { "%d:%02d".format(it / 60, it % 60) }}, by themselves.")
        if (active.any { it.upload } && dev.nostafobic.prism.cloud.TelegramLimits.slowedNow(now))
            WarningNote("Telegram is limiting this account's upload speed right now (it does this to free accounts from time to time). PRISM keeps going at the speed Telegram allows.")
    }
}

/** One transfer as a card: name, state, and while it runs its progress, speed and time left (beta96: shown for every file). */
@Composable
internal fun TransferCard(t: CloudTransfer) {
    GlassPanel {
        TransferLine(t)
        if (t.state == CloudTransfer.State.Running) {
            GlassProgress(t.fraction)
            dev.nostafobic.prism.design.TransferRateNote(t.id, t.done, t.total)
        }
        if (t.state == CloudTransfer.State.Failed && t.error.isNotBlank()) ErrorNote(t.error)
        if (t.error == Cloud.SKIPPED) Note("Already in this folder, so it wasn't uploaded again.")
        else if (t.state == CloudTransfer.State.Done && t.error.isNotBlank()) Note(t.error)
    }
}

/** One transfer on a line: which way, its name, and its state or size. */
@Composable
internal fun TransferLine(t: CloudTransfer, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        PrismIcon(if (t.upload) R.drawable.ic_cloud_upload else R.drawable.ic_download, null, size = 16.dp, tint = PrismColors.Muted)
        PrismText(t.name, Modifier.weight(1f), style = Prism.type.body, maxLines = 1)
        PrismText(when (t.state) {
            CloudTransfer.State.Waiting -> if (t.total > 0) Formatter.formatShortFileSize(context, t.total) else "Waiting"
            CloudTransfer.State.Running -> t.fraction?.let { "${(it * 100).toInt()}%" } ?: "…"
            CloudTransfer.State.Done -> if (t.error == Cloud.SKIPPED || t.error.isNotBlank()) "Skipped" else "Done"
            CloudTransfer.State.Failed -> "Failed"
        }, style = Prism.type.caption, color = when (t.state) {
            CloudTransfer.State.Done -> PrismColors.Success
            CloudTransfer.State.Failed -> PrismColors.Fault
            else -> PrismColors.Muted
        })
    }
}

/** A group's heading in Backup's list: its name and count, and an action. */
@Composable
internal fun TransferGroupTitle(title: String, count: Int, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = PrismSpace.s), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        PrismText(title, style = Prism.type.headline)
        PrismText("$count", Modifier.weight(1f), style = Prism.type.label, color = PrismColors.Muted)
        action?.invoke()
    }
}

@Composable
private fun NewFolderDialog(parentEncrypted: Boolean, safe: Boolean, dismiss: () -> Unit, create: (String, Boolean) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var encrypted by rememberSaveable { mutableStateOf(parentEncrypted) }
    GlassDialog(dismiss, "New folder", actions = {
        GlassButton("Cancel", dismiss, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Create", { create(name, safe || encrypted) }, kind = ButtonKind.Primary, enabled = name.isNotBlank())
    }) {
        GlassField(name, { name = it.take(120) }, Modifier.fillMaxWidth(), placeholder = "Folder name")
        if (!safe) {
            ToggleRow("Encrypt files in this folder", "Recommended. Can't be changed later.", encrypted, { encrypted = it })
            if (!encrypted) WarningNote("Files in this folder are uploaded as they are. Anyone who gets into your Telegram account, and Telegram itself, can see them, and you can open them in Telegram's own apps. The folder's name stays private.")
        }
    }
}

/** The black hero card: how much is in the cloud, and the three things you do most. */
@Composable
internal fun HeroCard(files: Long, folders: Int, size: String, onUpload: () -> Unit, onFolder: () -> Unit, onSync: () -> Unit) {
    val p = Prism.palette
    val shape = RoundedCornerShape(PrismRadius.card)
    // beta79 (owner: near-white in some dark themes): the theme's own tones, not the fixed hero colour.
    Column(
        Modifier.entrance().fillMaxWidth().toneCard(shape).padding(PrismSpace.xl),
        verticalArrangement = Arrangement.spacedBy(PrismSpace.m),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(p.accent, CircleShape), contentAlignment = Alignment.Center) {
                PrismIcon(R.drawable.ic_cloud, null, size = 20.dp, tint = p.onAccent)
            }
            PrismText("Telegram Cloud", style = Prism.type.headline, color = p.ink.copy(alpha = 0.85f))
            Box(Modifier.weight(1f))
            PrismIcon(R.drawable.ic_lock, "Encrypted on this phone", size = 16.dp, tint = p.muted)
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            dev.nostafobic.prism.design.CountUp(files, style = Prism.type.largeTitle.copy(fontSize = 56.sp, lineHeight = 60.sp), color = p.ink)
            PrismText(if (files == 1L) "file" else "files", Modifier.padding(bottom = 10.dp), style = Prism.type.title, color = p.muted)
        }
        PrismText("in $folders folder${if (folders == 1) "" else "s"} · $size · safe in your account", style = Prism.type.callout, color = p.muted)
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            HeroAction(R.drawable.ic_cloud_upload, "Upload", Modifier.weight(1f), onUpload)
            HeroAction(R.drawable.ic_folder_add, "Folder", Modifier.weight(1f), onFolder)
            HeroAction(R.drawable.ic_history, "Sync", Modifier.weight(1f), onSync)
        }
    }
}

@Composable
private fun HeroAction(@DrawableRes icon: Int, label: String, modifier: Modifier, onClick: () -> Unit) {
    val p = Prism.palette
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.heightIn(min = 84.dp).prismClickable(label = label, depth = 0.94f, haptic = true, shape = shape, onClick = onClick)
            .clip(shape).background(p.well, shape).padding(vertical = PrismSpace.m),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PrismSpace.s, Alignment.CenterVertically),
    ) {
        PrismIcon(icon, null, size = 22.dp, tint = p.ink)
        PrismText(label, style = Prism.type.label, color = p.ink)
    }
}

/** The card that opens the Safe: beta79, a deep gradient of the theme's own accent (it was the same violet in every theme). */
@Composable
internal fun SafeCard(open: () -> Unit) {
    val p = Prism.palette
    val shape = RoundedCornerShape(PrismRadius.card)
    Row(
        Modifier.entrance().fillMaxWidth().prismClickable(label = "Open the Safe", shape = shape, lift = true, onClick = open)
            .clip(shape).background(Brush.linearGradient(dev.nostafobic.prism.design.safeColours(p)), shape)
            .padding(PrismSpace.xl),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.l), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).background(Color(0x33FFFFFF), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            PrismIcon(R.drawable.ic_lock, null, size = 24.dp, tint = dev.nostafobic.prism.design.safeKey(p))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
            PrismText("Safe", style = Prism.type.title, color = Color.White)
            PrismText("Its own passphrase and fingerprint. Only you can open it.", style = Prism.type.callout, color = Color.White.copy(alpha = 0.8f))
        }
        PrismIcon(R.drawable.ic_chevron, null, size = 20.dp, tint = Color.White)
    }
}

// -------------------------------------------------------------------------------------------------
// Search, Backup and Settings tabs (N-39)
// -------------------------------------------------------------------------------------------------

/** Finds files and folders in the cloud by name. The Safe isn't searched. */
@Composable
private fun CloudSearchPage(cloud: Cloud, openFolder: (String) -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    val version by cloud.version.collectAsState()
    val results = remember(text, version) { cloud.search(text).filter { it.first == CloudSpace.Cloud }.map { it.second } }
    val install = rememberInstaller()
    PrismLazyPage {
        item(key = "title") { LargeTitle("Search", "Find anything in your cloud by its name. The Safe isn't searched.") }
        item(key = "field") {
            GlassField(text, { text = it.take(80) }, Modifier.fillMaxWidth(), placeholder = "File or folder name", leading = R.drawable.ic_search,
                trailing = if (text.isNotEmpty()) ({ dev.nostafobic.prism.design.PlainIconButton(R.drawable.ic_close, "Clear", { text = "" }) }) else null)
        }
        when {
            text.isBlank() -> item(key = "hint") { EmptyState(R.drawable.ic_search, "Search your cloud", "Names are searched on this phone; nothing is sent to Telegram.") }
            results.isEmpty() -> item(key = "none") { EmptyState(R.drawable.ic_search, "No matches", "Nothing in your cloud is called anything like \"$text\".") }
            else -> {
            item(key = "count") { Note("${results.size} match${if (results.size == 1) "" else "es"}") }
            items(results, key = { it.id }) { node ->
                // beta78 (owner: lists): rows slide into place, and out when they go, the others closing the gap.
                Box(Modifier.animateItem()) {
                // beta34: the explorer's row, with where it is as the second line (like the Files side's search).
                // Holding a search result opens the folder it's in.
                CloudEntryRow(node, 0, CloudSpace.Cloud, selecting = false, selected = false, detail = cloud.location(CloudSpace.Cloud, node),
                    thumb = if (node.thumb != null || node.kind == CloudNode.Kind.Audio) ({ cloud.cover(node, CloudSpace.Cloud) }) else null, onClick = {
                        if (node.folder) openFolder(node.id)
                        // beta32: a song found by search streams too (beta33: and a video).
                        else if (node.kind == CloudNode.Kind.Audio || node.kind == CloudNode.Kind.Video)
                            PlayerActivity.open(context, listOf(dev.nostafobic.prism.cloud.CloudStreams.uri(CloudSpace.Cloud, node)), listOf(node.name))
                        else scope.launch {
                            runCatching {
                                val file = cloud.fetchToCache(node)
                                if (dev.nostafobic.prism.files.ApkInstaller.installable(node.name)) install(file, node.name.substringBeforeLast('.'))
                                else if (node.kind == CloudNode.Kind.Video || node.kind == CloudNode.Kind.Audio)
                                    PlayerActivity.open(context, listOf(GrabFiles.uriFor(context, file)), listOf(node.name))
                                else GrabFiles.open(context, GrabFiles.uriFor(context, file), node.name)
                            }.onFailure { if (it !is kotlinx.coroutines.CancellationException) toast.show(it.message ?: "Couldn't open ${node.name}.", error = true) }
                        }
                    }, onLongClick = { openFolder(node.parent) })
                }
            }
            }
        }
    }
}

/** The Backup tab (beta11): live progress only. Folder backup's settings are in Settings (beta25). */
@Composable
private fun BackupPage(cloud: Cloud) {
    val context = LocalContext.current
    val transfers by cloud.transfers.collectAsState()
    val status by CameraBackup.status.collectAsState()
    LaunchedEffect(Unit) { CameraBackup.loadStatus(context) }
    // rc3 (owner: "make three sections, Active, Done, Failed like the media → queue"): one view at a time, picked under
    // the title as on Queue. Active has the automatic backup, the transfers' summary, Now and Waiting; Done and Failed
    // their own lists, with Clear (and Retry all on Failed).
    var viewName by rememberSaveable { mutableStateOf(BackupView.Active.name) }
    val view = BackupView.valueOf(viewName)
    val running = transfers.filter { it.state == CloudTransfer.State.Running }
    val waiting = transfers.filter { it.state == CloudTransfer.State.Waiting }
    val failed = transfers.filter { it.state == CloudTransfer.State.Failed }.asReversed()
    val done = transfers.filter { it.state == CloudTransfer.State.Done }.asReversed()
    PrismLazyPage {
        item(key = "title") {
            LargeTitle("Backup", if (transfers.isEmpty()) "What's uploading and downloading right now."
                else "${running.size + waiting.size} active · ${done.size} done · ${failed.size} failed")
        }
        item(key = "views") {
            dev.nostafobic.prism.design.GlassSegmented(BackupView.entries.map { it to it.label }, view, { viewName = it.name }, Modifier.fillMaxWidth())
        }
        when (view) {
            BackupView.Active -> {
                item(key = "auto") { AutomaticBackupPanel(status) }
                if (running.isEmpty() && waiting.isEmpty()) item(key = "none") {
                    EmptyState(R.drawable.ic_cloud_upload, "Nothing uploading", "Uploads and downloads show their progress here, and in a notification while PRISM is in the background.")
                } else {
                    item(key = "summary") { TransfersSummary(transfers, cloud::clearFinished) }
                    if (running.isNotEmpty()) {
                        item(key = "h-now") { TransferGroupTitle("Now", running.size) }
                        items(running, key = { "t-" + it.id }) { t -> Box(Modifier.animateItem()) { TransferCard(t) } }
                    }
                    if (waiting.isNotEmpty()) {
                        item(key = "h-waiting") { TransferGroupTitle("Waiting", waiting.size) }
                        items(waiting, key = { "t-" + it.id }) { t -> TransferLine(t, Modifier.animateItem().padding(horizontal = PrismSpace.s, vertical = PrismSpace.xs)) }
                    }
                }
            }
            BackupView.Done -> {
                if (done.isEmpty()) item(key = "none-done") {
                    EmptyState(R.drawable.ic_cloud, "No finished transfers", "Files that went up to your cloud or came down to this phone are listed here.")
                } else {
                    item(key = "h-done") {
                        TransferGroupTitle("Done", done.size, action = {
                            GlassButton("Clear", { cloud.clearFinished(CloudTransfer.State.Done) }, icon = R.drawable.ic_clean, kind = ButtonKind.Secondary)
                        })
                    }
                    items(done, key = { "t-" + it.id }) { t -> TransferLine(t, Modifier.animateItem().padding(horizontal = PrismSpace.s, vertical = PrismSpace.xs)) }
                }
            }
            BackupView.Failed -> {
                if (failed.isEmpty()) item(key = "none-failed") {
                    EmptyState(R.drawable.ic_check, "Nothing failed", "Uploads and downloads that stopped or failed show here, to retry or clear.")
                } else {
                    item(key = "h-failed") {
                        TransferGroupTitle("Failed", failed.size, action = {
                            if (failed.any { cloud.canRetry(it.id) })
                                GlassButton("Retry all", { cloud.retry(failed.map { it.id }) }, icon = R.drawable.ic_reset, kind = ButtonKind.Secondary)
                            GlassButton("Clear", { cloud.clearFinished(CloudTransfer.State.Failed) }, icon = R.drawable.ic_clean, kind = ButtonKind.Quiet)
                        })
                    }
                    items(failed, key = { "t-" + it.id }) { t -> Box(Modifier.animateItem()) { TransferCard(t) } }
                }
            }
        }
    }
}

/** Cloud → Backup's three views (rc3), as Media → Queue has them. A stopped transfer counts as failed (it can be retried). */
internal enum class BackupView(val label: String) {
    Active("Active"), Done("Done"), Failed("Failed");

    fun matches(t: CloudTransfer) = when (this) {
        Active -> t.state == CloudTransfer.State.Running || t.state == CloudTransfer.State.Waiting
        Done -> t.state == CloudTransfer.State.Done
        Failed -> t.state == CloudTransfer.State.Failed
    }
}

/** Camera roll and folder backups' own line on Backup → Active: running or not, and the last check. */
@Composable
private fun AutomaticBackupPanel(status: CameraBackup.Status) {
    GlassPanel {
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).glass(CircleShape, GlassStyle.Tinted), contentAlignment = Alignment.Center) {
                PrismIcon(R.drawable.ic_backup, null, size = 22.dp, tint = if (status.running) PrismColors.Success else PrismColors.Silver)
            }
            Column(Modifier.weight(1f)) {
                PrismText(if (status.running) "Backing up" else "Automatic backup", style = Prism.type.headline)
                Note(status.message.ifBlank { "Camera roll and folder backups report here. Set them up in Settings and on Files." })
            }
        }
        if (status.running) {
            GlassProgress(if (status.uploaded + status.waiting > 0) status.uploaded.toFloat() / (status.uploaded + status.waiting) else null)
            Note("${status.uploaded} uploaded · ${status.waiting.coerceAtLeast(0)} to go")
        } else if (status.lastRun > 0) Note("Last check ${android.text.format.DateUtils.getRelativeTimeSpanString(status.lastRun)} · ${status.uploaded} uploaded")
    }
}

/**
 * Folder backup (beta25: it replaces the camera-roll backup). Like Google Photos' device folders: pick folders on the
 * phone, suggested ones first, and PRISM keeps each in your cloud as it is, subfolders included, at the top of the cloud (beta43).
 * New files go up by themselves (when files change, and every few hours), each only once.
 */
@Composable
private fun FolderBackupPanel(addFolder: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var settings by remember { mutableStateOf(CameraBackup.settings(context)) }
    val status by CameraBackup.status.collectAsState()
    LaunchedEffect(Unit) { CameraBackup.loadStatus(context) }
    val granted = dev.nostafobic.prism.files.PhoneFiles.granted
    val suggestions = remember { CameraBackup.suggestions() }
    fun update(next: CameraBackup.Settings) { settings = next; CameraBackup.save(context, next) }
    fun toggle(path: String, on: Boolean) {
        update(settings.copy(folders = if (on) (settings.folders + path).distinct() else settings.folders - path))
        if (on) { CameraBackup.runNow(context); toast.show("${java.io.File(path).name} will be backed up") }
    }
    GlassPanel {
        SectionTitle("Folder backup", if (settings.folders.isEmpty()) "Off" else "${settings.folders.size} folder${if (settings.folders.size == 1) "" else "s"}")
        Note("Pick folders on this phone. PRISM keeps each one in your cloud as it is, with its subfolders, encrypted. New files go up by themselves, each only once.")
        if (settings.folders.isNotEmpty()) {
            val line = when {
                status.running -> "Backing up · ${status.waiting} left"
                status.lastRun > 0 -> listOf(status.message, "Checked ${DateUtils.getRelativeTimeSpanString(status.lastRun)}").filter { it.isNotBlank() }.joinToString(" · ")
                else -> status.message.ifBlank { "Waiting for the first check." }
            }
            Note(line, if (status.running) PrismColors.Cyan else PrismColors.Muted)
            if (status.running) GlassProgress(null)
        }
        if (!granted) {
            WarningNote("Folder backup needs \"All files access\" for PRISM.")
            GlassButton("Allow all files access", {
                runCatching {
                    context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }, icon = R.drawable.ic_shield, kind = ButtonKind.Primary)
        }
        // Suggested folders first, then any others already chosen.
        val shown = (suggestions.map { it.path } + settings.folders).distinct()
        shown.forEach { path ->
            val file = java.io.File(path)
            val on = path in settings.folders
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).glass(CircleShape, GlassStyle.Tinted), contentAlignment = Alignment.Center) {
                    PrismIcon(if (path.contains("DCIM")) R.drawable.ic_photo else R.drawable.ic_folder, null, size = 20.dp, tint = PrismColors.Silver)
                }
                Column(Modifier.weight(1f)) {
                    PrismText(file.name, style = Prism.type.headline, maxLines = 1)
                    Note(path.removePrefix(dev.nostafobic.prism.files.PhoneFiles.root.path).trimStart('/').ifBlank { "Internal storage" })
                }
                if (granted) dev.nostafobic.prism.design.GlassToggle(on, { toggle(path, it) })
            }
        }
        GlassButton("Add another folder", addFolder, Modifier.fillMaxWidth(), icon = R.drawable.ic_folder_add, enabled = granted)
        if (settings.folders.isNotEmpty()) {
            GlassDivider()
            ToggleRow("Wi-Fi only", "Don't use mobile data.", settings.wifiOnly, { update(settings.copy(wifiOnly = it)) })
            ToggleRow("Only while charging", null, settings.charging, { update(settings.copy(charging = it)) })
            val fly = dev.nostafobic.prism.design.LocalFlyFx.current
            val scope = rememberCoroutineScope()
            // beta91 (owner: it said "Backing up your folders" even with nothing to back up): it says it's checking, then
            // what the run found: how many new files are going up, or that there's nothing new.
            GlassButton("Back up now", {
                val asked = System.currentTimeMillis()
                CameraBackup.runNow(context)
                toast.show(if (settings.wifiOnly) "Checking for new files (on Wi-Fi)…" else "Checking for new files…")
                scope.launch {
                    val found = kotlinx.coroutines.withTimeoutOrNull(120_000) {
                        // The first report of the run that just started.
                        CameraBackup.status.first { it.lastRun >= asked && (it.running || it.message.isNotBlank()) }
                    } ?: return@launch
                    when {
                        found.running && found.waiting + found.uploaded > 0 -> {
                            val n = found.waiting + found.uploaded
                            fly.fly(R.drawable.ic_cloud_upload, "tab:cloud-backup")
                            toast.show(if (n == 1) "Backing up 1 new file" else "Backing up $n new files")
                        }
                        found.uploaded == 0 && found.waiting <= 0 -> toast.show("Nothing new to back up. Everything is in your cloud.")
                        else -> toast.show(found.message)
                    }
                }
            }, Modifier.fillMaxWidth(), icon = R.drawable.ic_cloud_upload)
        }
    }
}

/**
 * Choosing a folder to back up (beta78, owner: "instead of a pop up window, show a full screen folder selection page"):
 * a page of its own, like the Files browser. Tap a folder to go in (the page slides in from the right; Back or the
 * arrow goes up), and **Back up** keeps the folder you're in. Folders already backed up show a tick.
 */
@Composable
internal fun BackupFolderPage(close: () -> Unit, pick: (java.io.File) -> Unit) {
    val context = LocalContext.current
    val chosen = remember { CameraBackup.settings(context).folders.toSet() }
    PhoneFolderPage("Choose a folder", "Pick the folder to keep in your cloud, with its subfolders.", chosen, "Backed up", "This folder is already backed up.",
        { folder, top -> if (top) "Back up all of Internal storage" else "Back up ${folder.name}" }, R.drawable.ic_cloud_upload, close, pick)
}

/**
 * A full page for choosing a folder on the phone (beta78 for Folder backup; beta79 also for the folders that fill an
 * album of your own): tap a folder to go in, Back or the arrow to go up, the main button chooses the folder you're in.
 * Folders in [chosen] show [chosenLabel] with a tick; there the button is off unless [toggles] (it then takes it away).
 */
@Composable
internal fun PhoneFolderPage(title: String, intro: String, chosen: Set<String>, chosenLabel: String, chosenNote: String,
    action: (java.io.File, Boolean) -> String, @DrawableRes icon: Int, close: () -> Unit, pick: (java.io.File) -> Unit, toggles: Boolean = false,
    removeAction: (java.io.File) -> String = { "Stop using ${it.name}" }) {
    val root = dev.nostafobic.prism.files.PhoneFiles.root
    var at by rememberSaveable { mutableStateOf(root.path) }
    fun depth(path: String) = path.removePrefix(root.path).count { it == '/' }
    fun up() { at = if (at == root.path) at else java.io.File(at).parent?.takeIf { it.startsWith(root.path) } ?: root.path }
    BackHandler { if (at == root.path) close() else up() }
    dev.nostafobic.prism.design.PageSwitch(at, label = "Folder page", forward = { from, to -> depth(to) >= depth(from) }) { path ->
        val current = java.io.File(path)
        val top = path == root.path
        val folders by androidx.compose.runtime.produceState<List<java.io.File>?>(null, path) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                current.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith('.') && it.name != "Android" }.sortedBy { it.name.lowercase() }
            }
        }
        val isChosen = path in chosen
        dev.nostafobic.prism.ui.shell.PrismLazyPage {
            item(key = "title") {
                LargeTitle(if (top) title else current.name, if (top) intro else path.removePrefix(root.path).trimStart('/').replace("/", " / "),
                    onBack = { if (top) close() else up() })
            }
            item(key = "pick") {
                if (isChosen && toggles) GlassButton(removeAction(current), { pick(current) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_close, kind = ButtonKind.Danger)
                else GlassButton(action(current, top), { pick(current) }, Modifier.fillMaxWidth(), icon = icon, kind = ButtonKind.Primary, enabled = !isChosen)
            }
            if (isChosen) item(key = "already") { Note(chosenNote) }
            val list = folders
            when {
                // beta89 (owner): rows shaped like folders stand in while they load.
                list == null -> items(6, key = { "loading-$it" }) { dev.nostafobic.prism.design.SkeletonRow(it) }
                list.isEmpty() -> item(key = "none") { EmptyState(R.drawable.ic_folder, "No folders inside", "Choose this folder, or go back up.") }
                else -> items(list, key = { it.path }) { folder ->
                    Box(Modifier.animateItem()) {
                        ExplorerRow(folder.name, if (folder.path in chosen) chosenLabel else "Folder", R.drawable.ic_folder, folder = true,
                            selecting = false, selected = false, onClick = { at = folder.path }) {
                            if (folder.path in chosen) PrismIcon(R.drawable.ic_check, chosenLabel, size = 14.dp, tint = PrismColors.Success)
                        }
                    }
                }
            }
        }
    }
}

/**
 * The cloud's version of [PhoneFolderPage] (beta79, for the folders that fill an album of your own): its folders, by
 * their path of names ("Holiday/Day 1"); the Safe's aren't here.
 */
@Composable
internal fun CloudFolderPage(cloud: Cloud, title: String, intro: String, chosen: Set<String>, close: () -> Unit, pick: (String) -> Unit) {
    val index = cloud.engine?.index
    var at by rememberSaveable { mutableStateOf(CloudIndex.ROOT) }
    fun pathOf(id: String) = index?.path(id).orEmpty().joinToString("/") { it.name }
    fun depth(id: String) = index?.path(id)?.size ?: 0
    fun up() { at = index?.get(at)?.parent ?: CloudIndex.ROOT }
    BackHandler { if (at == CloudIndex.ROOT) close() else up() }
    dev.nostafobic.prism.design.PageSwitch(at, label = "Cloud folder page", forward = { from, to -> depth(to) >= depth(from) }) { id ->
        val top = id == CloudIndex.ROOT
        val path = pathOf(id)
        val folders = remember(id) { index?.children(id).orEmpty().filter { it.folder }.sortedBy { it.name.lowercase() } }
        val isChosen = path in chosen
        dev.nostafobic.prism.ui.shell.PrismLazyPage {
            item(key = "title") {
                LargeTitle(if (top) title else index?.get(id)?.name.orEmpty(), if (top) intro else path.replace("/", " / "), onBack = { if (top) close() else up() })
            }
            if (!top) item(key = "pick") {
                if (isChosen) GlassButton("Stop using ${index?.get(id)?.name.orEmpty()}", { pick(path) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_close, kind = ButtonKind.Danger)
                else GlassButton("Use ${index?.get(id)?.name.orEmpty()}", { pick(path) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_albums, kind = ButtonKind.Primary)
            }
            if (folders.isEmpty()) item(key = "none") { EmptyState(R.drawable.ic_folder, "No folders inside", if (top) "Make folders in your cloud first." else "Choose this folder, or go back up.") }
            else items(folders, key = { it.id }) { folder ->
                Box(Modifier.animateItem()) {
                    val inUse = pathOf(folder.id) in chosen
                    ExplorerRow(folder.name, if (inUse) "Fills this album" else "Folder", R.drawable.ic_folder, folder = true,
                        selecting = false, selected = false, onClick = { at = folder.id }) {
                        if (inUse) PrismIcon(R.drawable.ic_check, "Fills this album", size = 14.dp, tint = PrismColors.Success)
                    }
                }
            }
        }
    }
}

/** The Cloud side's settings: the account, how this phone unlocks the cloud and the Safe, and signing out. */
@Composable
private fun CloudSettingsPage(cloud: Cloud) {
    val context = LocalContext.current
    val toast = LocalToast.current
    // beta78: choosing a backup folder is a page of its own, sliding in over the settings.
    var choosing by rememberSaveable { mutableStateOf(false) }
    dev.nostafobic.prism.design.PageSwitch(choosing, label = "Backup folder page", forward = { _, to -> to }) { open ->
        if (open) BackupFolderPage(close = { choosing = false }) { folder ->
            choosing = false
            val now = CameraBackup.settings(context)
            CameraBackup.save(context, now.copy(folders = (now.folders + folder.path).distinct()))
            CameraBackup.runNow(context)
            toast.show("${folder.name.ifBlank { "Internal storage" }} will be backed up")
        } else CloudSettingsContent(cloud) { choosing = true }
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
    val fly = dev.nostafobic.prism.design.LocalFlyFx.current
    val granted = dev.nostafobic.prism.files.PhoneFiles.granted
    var freed by remember { mutableStateOf(dev.nostafobic.prism.cloud.PhoneSpace.freed(context)) }
    var checking by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var found by remember { mutableStateOf<List<dev.nostafobic.prism.cloud.PhoneSpace.Copy>?>(null) }
    var bringing by remember { mutableStateOf(false) }
    var mine by remember { mutableStateOf<List<CloudNode>?>(null) }
    var looking by remember { mutableStateOf(false) }
    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)
    GlassPanel {
        SectionTitle("Space on this phone", if (freed.isEmpty()) null else "${freed.size} file${if (freed.size == 1) "" else "s"} freed · ${size(freed.sumOf { it.size })}")
        Note("Free up space deletes files on this phone that have an exact copy in your cloud (checked by their content, not their name). Your cloud keeps them, and Bring back downloads them to where they were.")
        if (!granted) Note("It needs All files access: open the Files side once to allow it.")
        checking?.let { (n, of) ->
            Note(if (of == 0) "Looking through this phone…" else "Checking $n of $of files…")
            GlassProgress(if (of > 0) n.toFloat() / of else null)
        }
        dev.nostafobic.prism.design.ButtonRow {
            GlassButton("Free up space", {
                val engine = cloud.engine ?: return@GlassButton
                scope.launch {
                    checking = 0 to 0
                    val list = runCatching { dev.nostafobic.prism.cloud.PhoneSpace.copies(engine.index, dev.nostafobic.prism.files.PhoneFiles.root) { n, of -> checking = n to of } }.getOrDefault(emptyList())
                    checking = null
                    if (list.isEmpty()) toast.show("Nothing to free: no file on this phone has a copy in your cloud") else found = list
                }
            }, Modifier.weight(1f), icon = R.drawable.ic_clean, kind = ButtonKind.Primary, enabled = granted && checking == null && cloud.engine != null)
            if (freed.isNotEmpty()) GlassButton("Bring back", { bringing = true }, Modifier.weight(1f), icon = R.drawable.ic_download, kind = ButtonKind.Secondary)
        }
        GlassButton(if (looking) "Looking…" else "Delete this phone's backups", {
            val engine = cloud.engine ?: return@GlassButton
            scope.launch {
                looking = true
                val list = runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { dev.nostafobic.prism.cloud.PhoneSpace.phoneBackups(context, engine.index) } }.getOrDefault(emptyList())
                looking = false
                if (list.isEmpty()) toast.show("No backups from this phone in your cloud") else mine = list
            }
        }, Modifier.fillMaxWidth(), icon = R.drawable.ic_trash, kind = ButtonKind.Danger, enabled = !looking && cloud.engine != null)
    }
    found?.let { list ->
        GlassDialog({ found = null }, "Free up ${size(list.sumOf { it.node.size })}?", actions = {
            GlassButton("Cancel", { found = null }, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
            GlassButton("Delete from phone", {
                found = null
                scope.launch {
                    val removed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { dev.nostafobic.prism.cloud.PhoneSpace.free(context, list) }
                    freed = dev.nostafobic.prism.cloud.PhoneSpace.freed(context)
                    dev.nostafobic.prism.design.PrismHaptics.confirm(view)
                    toast.show("Freed ${size(removed.sumOf { it.size })} · ${removed.size} file${if (removed.size == 1) "" else "s"}", error = removed.size < list.size)
                }
            }, kind = ButtonKind.Danger)
        }) {
            Note("${list.size} file${if (list.size == 1) " on this phone has" else "s on this phone have"} an exact copy in your cloud. ${if (list.size == 1) "It's" else "They're"} deleted from this phone; your cloud keeps ${if (list.size == 1) "it" else "them"}, and Bring back downloads ${if (list.size == 1) "it" else "them"} again.")
            list.take(5).forEach { Note("• " + it.file.path.removePrefix(dev.nostafobic.prism.files.PhoneFiles.root.path).trimStart('/')) }
            if (list.size > 5) Note("and ${list.size - 5} more")
        }
    }
    if (bringing) GlassDialog({ bringing = false }, "Bring back ${size(freed.sumOf { it.size })}?", actions = {
        GlassButton("Cancel", { bringing = false }, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Bring back", {
            bringing = false
            fly.fly(R.drawable.ic_download, "tab:cloud-backup")
            cloud.bringBack(freed) { n -> freed = dev.nostafobic.prism.cloud.PhoneSpace.freed(context); toast.show("$n file${if (n == 1) " is" else "s are"} back on this phone") }
        }, kind = ButtonKind.Primary)
    }) { Note("${freed.size} file${if (freed.size == 1) "" else "s"} Free up space removed ${if (freed.size == 1) "is" else "are"} downloaded from your cloud to where ${if (freed.size == 1) "it was" else "they were"}. Their progress shows on Backup.") }
    mine?.let { list ->
        GlassDialog({ mine = null }, "Delete this phone's backups?", actions = {
            GlassButton("Cancel", { mine = null }, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
            GlassButton("Delete ${list.size}", {
                mine = null
                // Folder backup turns off first, so nothing goes up again.
                CameraBackup.save(context, CameraBackup.settings(context).copy(on = false, folders = emptyList()))
                CameraBackup.stop(context)
                cloud.deletePhoneBackups(list) { n -> dev.nostafobic.prism.design.PrismHaptics.confirm(view); toast.show("Deleted $n backup${if (n == 1) "" else "s"} from your cloud · Folder backup is off") }
            }, kind = ButtonKind.Danger)
        }) {
            Note("${list.size} file${if (list.size == 1) "" else "s"} (${size(list.sumOf { it.size })}) that this phone's folder backup put in your cloud ${if (list.size == 1) "is" else "are"} deleted from your Telegram for good. The files on this phone stay. Folder backup turns off, so they aren't uploaded again. Other phones' backups and files you uploaded yourself aren't touched.")
        }
    }
}

@Composable
private fun CloudSettingsContent(cloud: Cloud, addFolder: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val profile by cloud.profile.collectAsState()
    var logout by remember { mutableStateOf(false) }
    var forget by remember { mutableStateOf(false) }
    var guide by remember { mutableStateOf(false) }
    PrismPage {
        LargeTitle("Settings", "Your account, keys and this phone. The Safe's settings are in the Safe.")
        GlassPanel {
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
                Avatar(profile, 60.dp)
                Column(Modifier.weight(1f)) {
                    PrismText(profile?.name?.ifBlank { null } ?: "Telegram account", style = Prism.type.title)
                    Note(profile?.username?.takeIf { it.isNotBlank() }?: "No username")
                }
            }
            Note("PRISM is signed in as one of your Telegram devices (Telegram → Settings → Devices). Your files live in the private \"PRISM Cloud\" channel.")
        }
        FolderBackupPanel(addFolder)
        PhoneSpacePanel(cloud)
        PhotoAlbumsSettings(dev.nostafobic.prism.photos.PhotoAlbums.Side.Cloud, sortAgain = {
            val albums = dev.nostafobic.prism.photos.PhotoAlbums
            if (albums.cloudOpen(cloud)) { albums.sortAgain(context, dev.nostafobic.prism.photos.PhotoAlbums.Side.Cloud) { albums.cloudItems(cloud) }; toast.show("Sorting your cloud's photos again") }
        })
        GlassPanel {
            SectionTitle("Unlocking", "This phone remembers the cloud's key")
            Note("You type the passphrase once per phone. The key is kept encrypted by Android's Keystore on this phone only, and is gone if PRISM is uninstalled, its data is cleared, or you sign out. Another phone asks for the passphrase or recovery key once.")
            GlassButton("Forget the key on this phone", { forget = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_key, kind = ButtonKind.Danger)
        }
        // beta72 (owner: "the cloud log compacted over time", N-163).
        val tidy by cloud.tidy.collectAsState()
        LaunchedEffect(Unit) { cloud.loadTidy() }
        GlassPanel {
            SectionTitle("Folder list", "Small encrypted notes in your channel")
            Note("Each change to your folders (new, renamed, moved, deleted) is a small note in the PRISM Cloud channel. Once a day PRISM replaces old notes with one encrypted summary, checked before anything is removed, so another phone opens your cloud sooner. Your files are never touched.")
            Note(if (tidy.at > 0) "Last tidied ${android.text.format.DateUtils.getRelativeTimeSpanString(tidy.at)} · ${tidy.removed} notes" else "Not tidied on this phone yet")
            GlassButton(if (tidy.running) "Tidying…" else "Tidy now", { cloud.tidyLog(manual = true) { toast.show(it) } }, Modifier.fillMaxWidth(),
                icon = R.drawable.ic_clean, kind = ButtonKind.Secondary, enabled = !tidy.running)
        }
        GlassPanel {
            SectionTitle("This phone")
            // beta51: the phone maker's background switches, so the cloud stays connected while PRISM is in recents.
            GlassButton("Keep PRISM connected", { guide = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_battery, kind = ButtonKind.Secondary)
            GlassButton("Clear downloaded copies", {
                java.io.File(context.cacheDir, "cloud-open").deleteRecursively()
                toast.show("Copies of opened cloud files were removed from this phone")
            }, Modifier.fillMaxWidth(), icon = R.drawable.ic_trash, kind = ButtonKind.Secondary)
            GlassButton("Sign out of Telegram", { logout = true }, Modifier.fillMaxWidth(), icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Danger)
            Note("Signing out forgets the Telegram session and the keys here. Your files stay in Telegram.")
        }
    }
    if (guide) BackgroundGuide { guide = false }
    if (forget) GlassDialog({ forget = false }, "Forget the key?", actions = {
        GlassButton("Cancel", { forget = false }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Forget", { forget = false; cloud.forgetCloudKey(); cloud.forgetSafeKey(); toast.show("PRISM asks for the passphrase next time it starts") }, kind = ButtonKind.Danger)
    }) { Note("The cloud stays open until PRISM closes. Next time, you'll need the passphrase or recovery key. Make sure you have one of them.") }
    if (logout) GlassDialog({ logout = false }, "Sign out?", actions = {
        GlassButton("Cancel", { logout = false }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Sign out", { logout = false; cloud.logout() }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Danger)
    }) {
        Note("This phone forgets your Telegram session and the cloud's keys. Your files stay in Telegram; sign in and unlock again to see them.")
    }
}


/** The Files tab's shortcuts across the whole cloud (beta11). */
// beta50 (owner): photos and videos apart, no Backups tile (backed-up folders are under Places).
private val CLOUD_KINDS = listOf("photos" to "Photos", "videos" to "Videos", "audio" to "Audio", "docs" to "Documents")
private val BACKUP_FOLDERS = setOf(CameraBackup.FOLDER, CameraBackup.FOLDERS, "App backups", "From phone")

private fun kindOf(node: CloudNode) = when (node.kind) {
    CloudNode.Kind.Image -> "photos"
    CloudNode.Kind.Video -> "videos"
    CloudNode.Kind.Audio -> "audio"
    else -> "docs"
}

/** beta50: a cloud video as the Library's card: its preview, resolution and length from what was saved with it. */
@Composable
private fun CloudVideoCard(cloud: Cloud, node: CloudNode, space: CloudSpace, modifier: Modifier, selected: Boolean?, onClick: () -> Unit, onHold: () -> Unit,
    group: VideoGroups.Entry.Group<CloudNode>? = null) {
    val context = LocalContext.current
    val thumb by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, node.id, node.thumb) {
        value = if (node.thumb == null) null else runCatching { cloud.thumbnail(node, space) }.getOrNull()?.asImageBitmap()
    }
    val title = group?.title ?: node.name.substringBeforeLast('.')
    // beta89: how far you got in it (never for the Safe's videos, which aren't remembered).
    val memory by dev.nostafobic.prism.PlaybackMemory.version.collectAsState()
    val watched = remember(node.name, node.durationMs, memory, space) {
        if (space == CloudSpace.Safe || group != null) 0f
        else dev.nostafobic.prism.PlaybackMemory.forFile(context, node.name, node.durationMs)?.let { if (it.finished) 1f else it.progress } ?: 0f
    }
    // beta91: a series or set of movies: its count, and the stacked edge behind.
    if (group != null) {
        VideoTile(title, note = Formatter.formatShortFileSize(context, group.items.sumOf { it.size }), thumb = thumb, modifier = modifier,
            corner = "${group.items.size} videos", stacked = true, selected = selected, label = "Open $title", longLabel = "Select", onClick = onClick, onHold = onHold)
        return
    }
    VideoTile(title, watched = watched, note = listOf(Formatter.formatShortFileSize(context, node.size), android.text.format.DateUtils.getRelativeTimeSpanString(cloudDate(node)).toString()).joinToString(" · "),
        thumb = thumb, modifier = modifier, resolution = resolutionLabel(node.width, node.height), corner = if (node.durationMs > 0) mediaClock(node.durationMs) else null,
        selected = selected, longLabel = "Select", onClick = onClick, onHold = onHold)
}


/** A new PIN or password for the open Safe (beta11). */
@Composable
private fun ChangeSafeSecret(cloud: Cloud, pin: Boolean, dismiss: () -> Unit) {
    val toast = LocalToast.current
    var value by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    GlassDialog(dismiss, if (pin) "New 6-digit PIN" else "New password", actions = {
        GlassButton("Cancel", dismiss, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        if (!pin) GlassButton("Save", {
            busy = true
            cloud.changeSafeSecret(value.toCharArray(), false) { error -> busy = false; if (error == null) { toast.show("The Safe now opens with the new password"); dismiss() } else toast.show(error, error = true) }
        }, kind = ButtonKind.Primary, enabled = value.length >= 8 && !busy)
    }) {
        if (pin) PinField(value, { value = it }, onDone = { digits ->
            busy = true
            cloud.changeSafeSecret(digits.toCharArray(), true) { error -> busy = false; if (error == null) { toast.show("The Safe now opens with the new PIN"); dismiss() } else toast.show(error, error = true) }
        })
        else SecretEntry(listOf(SecretSlot("New password", value, { value = it })), "Save", ready = value.length >= 8 && !busy, onDone = {
            busy = true
            cloud.changeSafeSecret(value.toCharArray(), false) { error -> busy = false; if (error == null) { toast.show("The Safe now opens with the new password"); dismiss() } else toast.show(error, error = true) }
        })
        if (busy) GlassProgress(null)
        Note("The Safe's files stay as they are, and your recovery key keeps working.")
    }
}

/** beta95: a cloud video as the Library's item (its address streams from the cloud), for Continue watching. */
internal fun cloudLibraryItem(space: CloudSpace, node: CloudNode) = LibraryItem(
    dev.nostafobic.prism.cloud.CloudStreams.uri(space, node), node.name,
    node.mime.takeIf { it.startsWith("video/") } ?: "video/*", node.size, cloudDate(node), "Cloud",
    node.width, node.height, node.durationMs)

/**
 * rc7: what a finished [Cloud.saveAll] says, and whether it's an error; null says nothing (every file was stopped by
 * the user, which is no failure). Only a real failure is an error.
 */
internal fun savedNote(r: Cloud.SaveReport, where: String): Pair<String, Boolean>? = when {
    r.saved + r.stopped < r.total -> (if (r.total == 1) r.error ?: "Couldn't save it." else "Saved ${r.saved} of ${r.total}") to true
    r.saved == 0 -> null
    r.stopped > 0 -> "Saved ${r.saved} to $where / Cloud; you stopped ${r.stopped}" to false
    r.already == r.total -> "Already on your phone, in $where / Cloud" to false
    r.already > 0 -> "Saved to $where / Cloud (${r.already} were already there)" to false
    else -> "Saved to $where / Cloud" to false
}
