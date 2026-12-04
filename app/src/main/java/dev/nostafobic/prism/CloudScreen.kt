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
                Note(phase.message, PrismColors.Fault)
                Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    GlassButton("Try again", cloud::retry, kind = ButtonKind.Primary)
                    GlassButton("Sign out", cloud::logout, kind = ButtonKind.Quiet)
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
        GlassButton("Not now", dismiss, kind = ButtonKind.Quiet)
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
            icon = R.drawable.ic_link)
        GlassField(id, { id = it.filter(Char::isDigit).take(12) }, Modifier.fillMaxWidth(), label = "api_id", placeholder = "1234567",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        GlassField(hash, { hash = it.trim().take(40) }, Modifier.fillMaxWidth(), label = "api_hash", placeholder = "32 letters and digits",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
        if (error.isNotBlank()) Note(error, PrismColors.Fault)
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
        if (error.isNotBlank()) Note(error, PrismColors.Fault)
        val busy by cloud.busy.collectAsState()
        GlassButton(if (busy) "Sending…" else "Next", { cloud.phone("+" + country.dial + national) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary,
            enabled = !busy && national.length >= 4)
        GlassButton("Sign in with a QR code instead", cloud::qr, Modifier.fillMaxWidth(), icon = R.drawable.ic_scan, kind = ButtonKind.Quiet)
    }
    if (picking) CountryPicker(country, { picking = false }) { iso = it.iso; picking = false }
}

/** Every country with its flag and calling code, searchable by name or code (beta21). */
@Composable
private fun CountryPicker(current: dev.nostafobic.prism.cloud.Country, dismiss: () -> Unit, pick: (dev.nostafobic.prism.cloud.Country) -> Unit) {
    var query by remember { mutableStateOf("") }
    val found = remember(query) { dev.nostafobic.prism.cloud.Countries.search(query) }
    GlassDialog(dismiss, "Your country", actions = { GlassButton("Cancel", dismiss, kind = ButtonKind.Quiet) }) {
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
        if (phase.error.isNotBlank()) Note(phase.error, PrismColors.Fault)
        val busy by cloud.busy.collectAsState()
        GlassButton(if (busy) "Checking…" else "Sign in", { cloud.code(code) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary,
            enabled = !busy && code.length >= 4)
        GlassButton("Change number", cloud::logout, kind = ButtonKind.Quiet)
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
        if (phase.error.isNotBlank()) Note(phase.error, PrismColors.Fault)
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
        if (error.isNotBlank()) Note(error, PrismColors.Fault)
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
        GlassButton("Use my phone number instead", cloud::usePhoneInstead, Modifier.fillMaxWidth(), kind = ButtonKind.Quiet)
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
        if (second.length >= first.length && second.isNotEmpty() && second != first) Note("The two don't match.", PrismColors.Fault)
        if (error.isNotBlank()) Note(error, PrismColors.Fault)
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
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            GlassButton("Copy", {
                val clip = ClipData.newPlainText("PRISM recovery key", key)
                // Android 13+: keep the key out of the clipboard preview.
                if (Build.VERSION.SDK_INT >= 33) clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                toast.show("Copied. Paste it somewhere safe, then clear your clipboard.")
            }, icon = R.drawable.ic_copy)
            GlassButton("Save as text", {
                runCatching {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "PRISM Cloud recovery key: $key"), "Save recovery key"))
                }
            }, icon = R.drawable.ic_link)
        }
        ToggleRow("I saved my recovery key", "You can't see it again later.", saved, { saved = it })
        GlassButton("Continue", onDone, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = saved)
    }
}

@Composable
private fun UnlockStep(cloud: Cloud, error: String) {
    var passphrase by remember { mutableStateOf("") }
    var recovery by rememberSaveable { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    GlassPanel {
        SectionTitle("Unlock your cloud")
        Note("This Telegram account already has a PRISM Cloud. Enter its passphrase to open it on this phone.")
        if (!recovery) {
            GlassField(passphrase, { passphrase = it }, Modifier.fillMaxWidth(), label = "Passphrase", visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
            if (error.isNotBlank()) Note(error, PrismColors.Fault)
            GlassButton("Unlock", { cloud.unlock(passphrase.toCharArray()); passphrase = "" }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = passphrase.isNotEmpty())
            GlassButton("Use my recovery key", { recovery = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_key, kind = ButtonKind.Quiet)
        } else {
            GlassField(code, { code = it.uppercase().take(48) }, Modifier.fillMaxWidth(), label = "Recovery key", placeholder = "XXXX-XXXX-XXXX-…",
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false), textStyle = Prism.type.body.copy(fontFamily = FontFamily.Monospace))
            if (error.isNotBlank()) Note(error, PrismColors.Fault)
            GlassButton("Unlock with recovery key", { cloud.unlockWithRecovery(code) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = code.length >= 32)
            GlassButton("Use my passphrase", { recovery = false }, Modifier.fillMaxWidth(), kind = ButtonKind.Quiet)
        }
        GlassButton("Sign out of Telegram", cloud::logout, kind = ButtonKind.Quiet)
    }
}

// -------------------------------------------------------------------------------------------------
// Files
// -------------------------------------------------------------------------------------------------


/** The cloud once it's open: the main cloud and the Safe, switched at the top. */
@Composable
private fun CloudHome(cloud: Cloud, prefs: Preferences, account: String) {
    var space by rememberSaveable { mutableStateOf(CloudSpace.Cloud) }
    val folderState = rememberSaveable { mutableStateOf(CloudIndex.ROOT) }
    // beta27: the Cloud Explorer (a proper file explorer for the cloud) is open.
    val exploring = rememberSaveable { mutableStateOf(false) }
    val wanted by CloudNav.folder.collectAsState()
    LaunchedEffect(wanted) { wanted?.let { folderState.value = it; exploring.value = true; space = CloudSpace.Cloud; CloudNav.folder.value = null } }
    val safe by cloud.safe.collectAsState()
    BackHandler(space == CloudSpace.Safe) { space = CloudSpace.Cloud }
    var info by remember { mutableStateOf(false) }
    val top: @Composable () -> Unit = {
        when {
            space == CloudSpace.Cloud -> LargeTitle("Cloud", account)
            safe == SafePhase.Open -> LargeTitle("Safe", "Private documents, audio and videos behind a second lock.", onBack = { space = CloudSpace.Cloud })
            // beta21: the setup and unlock pages keep the title short, so the pad fits; the (i) explains the Safe.
            else -> LargeTitle("Safe", onBack = { space = CloudSpace.Cloud },
                trailing = { GlassIconButton(R.drawable.ic_info, "About the Safe", { info = true }, tint = PrismColors.Muted) })
        }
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
    // beta27: the cloud only; the phone's files are the Files side's job.
    if (space == CloudSpace.Cloud) CloudFiles(cloud, prefs, space, top, folderState, exploring) { space = CloudSpace.Safe }
    else if (safe == SafePhase.Open) CloudFiles(cloud, prefs, space, top, folderState)
    else PrismPage {
        top()
        SafeGate(cloud, safe)
    }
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
            Note(phase.message, PrismColors.Fault)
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
    val word = if (cloud.safeUsesPin) "PIN" else "password"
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
            if (finger != null && (recovery || !cloud.safeUsesPin)) fingerKey()
        }
        if (!recovery && cloud.safeUsesPin) {
            PinField(secret, { secret = it }, shake = error.hashCode().takeIf { error.isNotBlank() } ?: 0, keySize = safePadKey(472.dp),
                corner = if (finger != null) fingerKey else null, onDone = { pin -> cloud.unlockSafe(pin.toCharArray(), context); secret = "" })
            if (error.isNotBlank()) Note(error.replace("passphrase", "PIN"), PrismColors.Fault)
        } else if (!recovery) {
            SecretEntry(listOf(SecretSlot("Safe password", secret, { secret = it })), "Unlock", ready = secret.isNotEmpty(),
                onDone = { cloud.unlockSafe(secret.toCharArray(), context); secret = "" })
            if (error.isNotBlank()) Note(error.replace("passphrase", "password"), PrismColors.Fault)
        } else {
            SecretEntry(listOf(SecretSlot("Recovery key", code, { code = it }, hidden = false)), "Unlock", ready = code.length >= 32,
                onDone = { cloud.unlockSafeWithRecovery(code) }, accept = { c -> c.uppercaseChar().takeIf { it in 'A'..'Z' || it in '0'..'9' || it == '-' } },
                maxLength = 48, upper = true, monospace = true)
            if (error.isNotBlank()) Note(error, PrismColors.Fault)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
            GlassButton(if (recovery) "Use the $word" else "Recovery key", { recovery = !recovery }, icon = if (recovery) null else R.drawable.ic_key, kind = ButtonKind.Quiet)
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
    GlassButton("Forgot it?", { asking = true }, kind = ButtonKind.Quiet)
    if (asking) GlassDialog({ asking = false }, "Forgot the $word?", actions = {
        GlassButton("Cancel", { asking = false }, kind = ButtonKind.Quiet)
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
        GlassButton("Cancel", close, kind = ButtonKind.Quiet)
        GlassButton("Delete", {
            SafeLock.confirm(context, "Delete the Safe") { ok, _ ->
                if (ok) {
                    close()
                    cloud.deleteSafe { error -> toast.show(error ?: "The Safe was deleted. You can set up a new one.", error = error != null) }
                }
            }
        }, kind = ButtonKind.Danger, enabled = typed.trim() == "DELETE")
    }) {
        Note("Every file in the Safe is deleted from your Telegram for good. Nobody can bring them back: not with the PIN, the password or the recovery key.", PrismColors.Fault)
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

@Composable
private fun CloudFiles(cloud: Cloud, prefs: Preferences, space: CloudSpace, top: @Composable () -> Unit,
    folderState: androidx.compose.runtime.MutableState<String>, exploringState: androidx.compose.runtime.MutableState<Boolean>? = null, openSafe: () -> Unit = {}) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val safe = space == CloudSpace.Safe
    var cloudFolder by folderState
    // Photos and videos, audio, documents or backups across the whole cloud (beta11).
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    var safeFolder by rememberSaveable { mutableStateOf(CloudIndex.ROOT) }
    val folder = if (safe) safeFolder else cloudFolder
    val go: (String) -> Unit = { if (safe) safeFolder = it else cloudFolder = it }
    val version by cloud.version.collectAsState()
    val transfers by cloud.transfers.collectAsState()
    val index = cloud.engineFor(space)?.index
    // A folder deleted on another phone: go back to the top.
    if (folder != CloudIndex.ROOT && index != null && index.get(folder) == null) go(CloudIndex.ROOT)
    // beta27: the explorer's own order (folders first, then by date, name or size).
    var order by rememberSaveable { mutableStateOf("-date") }
    val items = remember(version, folder, space, order) {
        val all = index?.children(folder).orEmpty()
        val (folders, files) = all.partition { it.folder }
        fun sorted(list: List<CloudNode>) = when (order.removePrefix("-")) {
            "name" -> list.sortedBy { it.name.lowercase() }
            "size" -> list.sortedBy { it.size }
            else -> list.sortedBy { if (it.at > 0) it.at else it.modified }
        }.let { if (order.startsWith("-")) it.reversed() else it }
        sorted(folders) + sorted(files)
    }
    val ownExploring = remember { mutableStateOf(true) }
    val exploringHolder: androidx.compose.runtime.MutableState<Boolean> = exploringState ?: ownExploring
    var exploring by exploringHolder
    val path = remember(version, folder, space) { index?.path(folder).orEmpty() }
    val usage = remember(version, space) { index?.usage() ?: (0L to 0) }
    val encrypted = safe || (index?.encrypts(folder) ?: true)
    var newFolder by remember { mutableStateOf(false) }
    var safeSettings by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<List<Uri>>(emptyList()) }
    // beta25: hold to select, then the bar (no ⋯ on rows any more).
    var selecting by rememberSaveable(space) { mutableStateOf(false) }
    val selected = remember(space) { androidx.compose.runtime.mutableStateListOf<String>() }
    var more by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf<List<String>>(emptyList()) }
    var deleting by remember { mutableStateOf<List<String>>(emptyList()) }
    var renaming by remember { mutableStateOf<CloudNode?>(null) }
    var exporting by remember { mutableStateOf<List<CloudNode>>(emptyList()) }
    val view = androidx.compose.ui.platform.LocalView.current
    val bounds = remember { HashMap<String, androidx.compose.ui.geometry.Rect>() }
    fun stopSelecting() { selecting = false; selected.clear() }
    fun toggle(id: String) {
        if (id in selected) { selected.remove(id); dev.nostafobic.prism.design.PrismHaptics.tick(view) }
        else { selected.add(id); dev.nostafobic.prism.design.PrismHaptics.select(view) }
    }
    BackHandler(selecting) { stopSelecting() }
    var external by remember { mutableStateOf<CloudNode?>(null) }
    BackHandler(folder != CloudIndex.ROOT && kind == null && !selecting) { go(path.dropLast(1).lastOrNull()?.id ?: CloudIndex.ROOT) }
    BackHandler(!safe && exploring && folder == CloudIndex.ROOT && kind == null && !selecting) { exploring = false }
    BackHandler(kind != null && !selecting) { kind = null }
    val kindNodes = remember(version, kind) {
        val k = kind ?: return@remember null
        val all = index?.all().orEmpty()
        if (k == "backups") all.filter { it.folder && it.parent == CloudIndex.ROOT && it.name in BACKUP_FOLDERS }
        else all.filter { !it.folder && kindOf(it) == k }.sortedByDescending { it.modified }
    }
    // beta27: what an action did flies to where it shows: transfers to the Backup tab.
    val fly = dev.nostafobic.prism.design.LocalFlyFx.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        if (safe) picked = uris
        else {
            cloud.upload(uris, folder)
            fly.fly(R.drawable.ic_cloud_upload, "tab:cloud-backup")
            toast.show(if (uris.size == 1) "Uploading 1 file" else "Uploading ${uris.size} files")
        }
    }
    LaunchedEffect(Unit) { cloud.refresh() }

    fun openExternally(node: CloudNode) = scope.launch {
        runCatching { openGrowing(view, GrabFiles.uriFor(context, cloud.fetchToCache(node, space)), node.name, bounds[node.id]) }
            .onFailure { if (it !is kotlinx.coroutines.CancellationException) toast.show(it.message ?: "Couldn't open ${node.name}.", error = true) }
    }

    val install = rememberInstaller()
    val viewer = rememberImageViewer()
    var gridTouch: MediaGridTouch? = null
    /** beta26: pictures open in PRISM's own viewer, swiping through the others in this view. */
    fun showPictures(node: CloudNode) {
        val pictures = (kindNodes ?: items).filter { it.kind == CloudNode.Kind.Image }
        viewer.show(pictures.map { n ->
            ViewerItem(n.id, n.name, if (n.at > 0) n.at else n.modified,
                load = { max -> if (safe) cloud.safeImage(n) else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { decodePicture(cloud.fetchToCache(n, space), max) } },
                openElsewhere = if (safe) null else ({ scope.launch { runCatching { openElsewhere(context, GrabFiles.uriFor(context, cloud.fetchToCache(n, space)), n.name) } } }),
                save = if (safe) null else ({
                    fly.fly(R.drawable.ic_download, "tab:cloud-backup")
                    scope.launch {
                        runCatching { cloud.save(n, prefs.destination, space) }
                            .onSuccess { toast.show("Saved to ${prefs.destination.label} / Cloud") }
                            .onFailure { if (it !is kotlinx.coroutines.CancellationException) toast.show(it.message ?: "Couldn't save ${n.name}.", error = true) }
                    }
                }),
                delete = { cloud.delete(n.id, space); true },
            )
        }, pictures.indexOfFirst { it.id == node.id }.coerceAtLeast(0), boundsOf = { key -> gridTouch?.boundsOf(key) ?: bounds[key] })
    }
    fun open(node: CloudNode) {
        if (node.folder) { if (!safe) exploring = true; go(node.id); return }
        when {
            node.kind == CloudNode.Kind.Image -> showPictures(node)
            // Apps restored from the cloud install right here (N-43).
            dev.nostafobic.prism.files.ApkInstaller.installable(node.name) -> scope.launch {
                runCatching { install(cloud.fetchToCache(node, space), node.name.substringBeforeLast('.')) }
                    .onFailure { if (it !is kotlinx.coroutines.CancellationException) toast.show(it.message ?: "Couldn't download ${node.name}.", error = true) }
            }
            // beta32: songs stream straight from the cloud, with the rest of the list as the queue, like a music app.
            node.kind == CloudNode.Kind.Audio -> {
                val songs = (kindNodes ?: items).filter { !it.folder && it.kind == CloudNode.Kind.Audio }.ifEmpty { listOf(node) }
                val start = songs.indexOfFirst { it.id == node.id }.coerceAtLeast(0)
                PlayerActivity.open(context, songs.map { dev.nostafobic.prism.cloud.CloudStreams.uri(space, it) }, songs.map { it.name }, start, secure = safe)
            }
            node.kind == CloudNode.Kind.Video -> scope.launch {
                runCatching {
                    val file = cloud.fetchToCache(node, space)
                    PlayerActivity.open(context, listOf(GrabFiles.uriFor(context, file)), listOf(node.name), secure = safe)
                }.onFailure { if (it !is kotlinx.coroutines.CancellationException) toast.show(it.message ?: "Couldn't open ${node.name}.", error = true) }
            }
            safe -> external = node
            else -> openExternally(node)
        }
    }

    val shellBars = dev.nostafobic.prism.ui.shell.LocalShellBars.current
    fun nodes(): List<CloudNode> = selected.mapNotNull { index?.get(it) }
    androidx.compose.runtime.DisposableEffect(selecting) {
        if (selecting) {
            shellBars.top = {
                val shown = (kindNodes ?: items).map { it.id }
                SelectionTop(selected.size, nodes().filter { !it.folder }.sumOf { it.size }.takeIf { selected.isNotEmpty() },
                    shown.isNotEmpty() && selected.size == shown.size, close = { stopSelecting() }, toggleAll = {
                        if (selected.size == shown.size) selected.clear() else { selected.clear(); selected.addAll(shown) }
                        dev.nostafobic.prism.design.PrismHaptics.select(view)
                    })
            }
            shellBars.bottom = {
                CloudSelectionActions(selected.isNotEmpty(), safe,
                    onSave = {
                        val files = nodes().filter { !it.folder }
                        when {
                            files.isEmpty() -> toast.show("Pick files to save; folders are saved file by file.")
                            safe -> exporting = files
                            else -> {
                                stopSelecting()
                                fly.fly(R.drawable.ic_download, "tab:cloud-backup")
                                toast.show(if (files.size == 1) "Saving ${files[0].name}" else "Saving ${files.size} files")
                                scope.launch {
                                    val saved = files.count { node -> runCatching { cloud.save(node, prefs.destination, space) }.isSuccess }
                                    if (saved == files.size) dev.nostafobic.prism.design.PrismHaptics.confirm(view)
                                    toast.show(if (saved == files.size) "Saved to ${prefs.destination.label} / Cloud" else "Saved $saved of ${files.size}", error = saved < files.size)
                                }
                            }
                        }
                    },
                    onMove = { moving = selected.toList() }, onDelete = { deleting = selected.toList() }, onMore = { more = true })
            }
        }
        onDispose { shellBars.top = null; shellBars.bottom = null }
    }
    // beta25: photos and videos across the cloud as a Google Photos-style grid.
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val touch = remember { MediaGridTouch(gridState, scope) }
    gridTouch = touch
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        if (touch.opened != null) scope.launch { touch.landing.snapTo(1.08f); touch.landing.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 320f)) }
        onPauseOrDispose { }
    }
    dev.nostafobic.prism.design.PullToRefresh({ cloud.refresh(); kotlinx.coroutines.delay(900) }) {
    if (kind == "media" && kindNodes != null) {
        val edge = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.toPx() }
        dev.nostafobic.prism.ui.shell.PrismLazyGridPage(
            Modifier.mediaGridTouch(touch, selected, { selecting }, { selecting = true },
                open = { tile, from -> index?.get(tile.key)?.let { node -> bounds[node.id] = from; open(node) } }, edge = edge, view = view),
            state = gridState,
        ) {
            item(key = "top", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { top() }
            item(key = "kind-head", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    GlassIconButton(R.drawable.ic_chevron_back, "Back", { kind = null; stopSelecting() })
                    Column(Modifier.weight(1f)) {
                        PrismText("Photos & videos", style = Prism.type.title)
                        Note("${kindNodes.size} from every folder, newest first")
                    }
                }
            }
            if (kindNodes.isEmpty()) item(key = "kind-empty", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                EmptyState(R.drawable.ic_photo, "No photos or videos yet", "They appear here once they're in your cloud.")
            }
            else mediaTiles(
                kindNodes.map { n ->
                    GridTile(n.id, if (n.at > 0) n.at else n.modified, n.kind == CloudNode.Kind.Video, n.name,
                        if (n.durationMs > 0) mediaClock(n.durationMs) else "") { if (n.thumb != null) cloud.thumbnail(n, space) else null }
                },
                grouped = true, selecting = selecting, selected = selected, touch = touch,
                tap = { tile -> if (selecting) toggle(tile.key) else index?.get(tile.key)?.let(::open) },
                hold = { tile -> if (!selecting) { selecting = true; selected.add(tile.key) } },
            )
        }
    } else PrismLazyPage {
        item(key = "top") { top() }
        if (kindNodes != null) {
            item(key = "kind-head") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    GlassIconButton(R.drawable.ic_chevron_back, "Back", { kind = null })
                    Column(Modifier.weight(1f)) {
                        PrismText(CLOUD_KINDS.firstOrNull { it.first == kind }?.second ?: "Files", style = Prism.type.title)
                        Note(if (kind == "backups") "Folders PRISM backs up into" else "${kindNodes.size} file${if (kindNodes.size == 1) "" else "s"}, newest first, from every folder")
                    }
                }
            }
            if (kindNodes.isEmpty()) item(key = "kind-empty") { EmptyState(R.drawable.ic_cloud, "Nothing here yet", "Files of this kind appear here once they're in your cloud.") }
            items(kindNodes, key = { "kind-" + it.id }) { node ->
                Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
                    CloudRow(cloud, node, space, selecting, node.id in selected,
                        onOpen = { if (selecting) toggle(node.id) else if (node.folder) { kind = null; exploring = true; go(node.id) } else open(node) },
                        onHold = { if (!selecting) { selecting = true; selected.add(node.id) } else toggle(node.id) }, bounds = { bounds[node.id] = it })
                    if (!node.folder) Note(cloud.location(space, node), modifier = Modifier.padding(start = PrismSpace.s))
                }
            }
        } else {
        val home = !safe && folder == CloudIndex.ROOT && !exploring
        if (home) {
            item(key = "hero") {
                HeroCard(usage.second.toLong(), index?.all()?.count { it.folder } ?: 0, Formatter.formatShortFileSize(context, usage.first),
                    onUpload = { pick.launch(arrayOf("*/*")) }, onFolder = { newFolder = true }, onSync = { cloud.refresh(); toast.show("Checking for changes") })
            }
            item(key = "safe-card") { SafeCard(openSafe) }
            item(key = "kinds") { CloudKinds { kind = it } }
            // beta27: like the Files side's Places, the way into the Cloud Explorer and its main folders.
            item(key = "places") {
                val all = index?.all().orEmpty()
                CloudPlaces(all.count { it.folder }, all.count { !it.folder }, items.filter { it.folder && it.name in BACKUP_FOLDERS }) { target ->
                    exploring = true; go(target)
                }
            }
        } else if (!safe) {
            // The Cloud Explorer: where you are, how much is here, and the way back up.
            item(key = "explorer-title") {
                val here = path.lastOrNull()
                val folders = items.count { it.folder }
                val files = items.size - folders
                LargeTitle(here?.name ?: "Cloud Explorer",
                    listOf(if (folders > 0) "$folders folder${if (folders == 1) "" else "s"}" else "", if (files > 0) "$files file${if (files == 1) "" else "s"}" else "",
                        Formatter.formatShortFileSize(context, items.filter { !it.folder }.sumOf { it.size }).takeIf { files > 0 }.orEmpty())
                        .filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Empty" },
                    onBack = { if (folder == CloudIndex.ROOT) exploring = false else go(path.dropLast(1).lastOrNull()?.id ?: CloudIndex.ROOT) })
            }
            item(key = "crumbs") { Crumbs(path, "Cloud Explorer") { go(it) } }
            item(key = "order") { CloudOrder(order) { order = it } }
        } else {
            item(key = "summary") {
                Note("${usage.second} files · ${Formatter.formatShortFileSize(context, usage.first)} in the Safe")
            }
            // At the Safe's top the title already says "Safe" (beta21).
            if (path.isNotEmpty()) item(key = "crumbs") { Crumbs(path, "Safe") { go(it) } }
        }
        if (!home) item(key = "actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                GlassButton(if (safe) "Add files" else "Upload here", { pick.launch(arrayOf("*/*")) }, icon = R.drawable.ic_cloud_upload, kind = ButtonKind.Primary)
                GlassButton("New folder", { newFolder = true }, icon = R.drawable.ic_folder_add)
                Box(Modifier.weight(1f))
                if (safe) GlassIconButton(R.drawable.ic_settings, "Safe settings", { safeSettings = true }, tint = PrismColors.Muted)
                else GlassIconButton(R.drawable.ic_history, "Refresh", cloud::refresh, tint = PrismColors.Muted)
            }
        }
        if (!safe && !home) item(key = "lock") {
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                PrismIcon(if (encrypted) R.drawable.ic_lock else R.drawable.ic_lock_open_rot, null, size = 16.dp,
                    tint = if (encrypted) PrismColors.Success else PrismColors.Caution)
                Note(if (encrypted) "Files here are encrypted before upload." else "Files here are uploaded as they are, not encrypted.",
                    if (encrypted) PrismColors.Muted else PrismColors.Caution)
            }
        }
        // beta27: transfers show only in the Backup tab (an upload flies there to say so).
        if (!home) {
            if (items.isEmpty()) item(key = "empty") {
                EmptyState(if (safe) R.drawable.ic_lock else R.drawable.ic_folder,
                    if (folder != CloudIndex.ROOT) "This folder is empty" else if (safe) "The Safe is empty" else "Your cloud is empty",
                    if (safe) "Tap Add files to move private documents, audio and videos in." else "Tap Upload here to add files, or New folder to organise them.")
            } else items(items, key = { it.id }) { node ->
                Box(Modifier.animateItem()) {
                    CloudRow(cloud, node, space, selecting, node.id in selected,
                        onOpen = { if (selecting) toggle(node.id) else open(node) },
                        onHold = { if (!selecting) { selecting = true; selected.add(node.id) } else toggle(node.id) }, bounds = { bounds[node.id] = it })
                }
            }
        }
        }
    }
    }

    if (newFolder) NewFolderDialog(encrypted, safe, { newFolder = false }) { name, enc ->
        newFolder = false
        cloud.makeFolder(folder, name, enc, space) { error -> if (error != null) toast.show(error, error = true) }
    }
    if (more) {
        val one = selected.singleOrNull()?.let { index?.get(it) }
        dev.nostafobic.prism.design.GlassMenu(listOfNotNull(
            one?.takeIf { !it.folder }?.let { node -> dev.nostafobic.prism.design.MenuItem(R.drawable.ic_eye, "Open in another app") { stopSelecting(); if (safe) external = node else openExternally(node) } },
            one?.let { node -> dev.nostafobic.prism.design.MenuItem(R.drawable.ic_edit, "Rename") { renaming = node } },
            dev.nostafobic.prism.design.MenuItem(R.drawable.ic_invert, "Invert selection") {
                val all = (kindNodes ?: items).map { it.id }
                val now = all.filter { it !in selected }
                selected.clear(); selected.addAll(now); dev.nostafobic.prism.design.PrismHaptics.select(view)
            },
        ), onDismiss = { more = false })
    }
    renaming?.let { node ->
        var name by remember(node.id) { mutableStateOf(node.name) }
        GlassDialog({ renaming = null }, "Rename", actions = {
            GlassButton("Cancel", { renaming = null }, kind = ButtonKind.Quiet)
            GlassButton("Rename", { cloud.rename(node.id, name, space); renaming = null; stopSelecting() }, kind = ButtonKind.Primary, enabled = name.isNotBlank())
        }) { GlassField(name, { name = it.take(200) }, Modifier.fillMaxWidth()) }
    }
    if (moving.isNotEmpty()) MoveDialog(cloud, moving, space, { moving = emptyList() }) { stopSelecting() }
    if (deleting.isNotEmpty()) {
        val list = deleting.mapNotNull { index?.get(it) }
        GlassDialog({ deleting = emptyList() }, if (list.size == 1) "Delete ${list[0].name}?" else "Delete ${list.size} items?", actions = {
            GlassButton("Cancel", { deleting = emptyList() }, kind = ButtonKind.Quiet)
            GlassButton("Delete", {
                list.forEach { cloud.delete(it.id, space) }
                deleting = emptyList(); stopSelecting(); dev.nostafobic.prism.design.PrismHaptics.confirm(view)
            }, kind = ButtonKind.Danger)
        }) { Note(if (list.any { it.folder }) "Folders are deleted with everything in them, from your Telegram for good." else "Deleted from your Telegram for good.") }
    }
    if (exporting.isNotEmpty()) GlassDialog({ exporting = emptyList() }, "Save copies to the phone?", actions = {
        GlassButton("Cancel", { exporting = emptyList() }, kind = ButtonKind.Quiet)
        GlassButton("Save copies", {
            val files = exporting
            exporting = emptyList(); stopSelecting()
            fly.fly(R.drawable.ic_download, "tab:cloud-backup")
            scope.launch {
                val saved = files.count { node -> runCatching { cloud.save(node, prefs.destination, space) }.isSuccess }
                toast.show(if (saved == files.size) "Saved to ${prefs.destination.label} / Cloud" else "Saved $saved of ${files.size}", error = saved < files.size)
            }
        }, kind = ButtonKind.Primary)
    }) { Note("The copies are decrypted and saved in ${prefs.destination.label} / Cloud, where other apps can see them. The files stay in the Safe too.") }
    if (safeSettings) SafeSettingsDialog(cloud) { safeSettings = false }
    external?.let { node ->
        GlassDialog({ external = null }, "Open in another app?", actions = {
            GlassButton("Cancel", { external = null }, kind = ButtonKind.Quiet)
            GlassButton("Open", { external = null; openExternally(node) }, kind = ButtonKind.Primary)
        }) { Note("PRISM can't show this kind of file itself. Opening it gives the other app a decrypted copy, which stays on this phone until the Safe locks.") }
    }
    if (picked.isNotEmpty()) GlassDialog({ picked = emptyList() }, "Add ${if (picked.size == 1) "1 file" else "${picked.size} files"} to the Safe", actions = {
        GlassButton("Cancel", { picked = emptyList() }, kind = ButtonKind.Quiet)
        GlassButton("Copy", { cloud.upload(picked, folder, space); picked = emptyList(); fly.fly(R.drawable.ic_lock, "tab:cloud-backup") })
        GlassButton("Move", {
            fly.fly(R.drawable.ic_lock, "tab:cloud-backup")
            cloud.upload(picked, folder, space, removeOriginals = true) { kept ->
                if (kept > 0) toast.show("Added. $kept original${if (kept == 1) "" else "s"} couldn't be removed from the phone; delete ${if (kept == 1) "it" else "them"} yourself.")
            }
            picked = emptyList()
        }, kind = ButtonKind.Primary)
    }) {
        Note("Move removes each original from the phone once it's safely stored in the Safe. Copy leaves the originals where they are.")
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Crumbs(path: List<CloudNode>, root: String = "Cloud", go: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.xs), verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
        Crumb(root, path.isEmpty()) { go(CloudIndex.ROOT) }
        path.forEachIndexed { i, node ->
            PrismText("›", Modifier.padding(top = 10.dp), color = PrismColors.Faint)
            Crumb(node.name, i == path.lastIndex) { go(node.id) }
        }
    }
}

@Composable
private fun Crumb(text: String, current: Boolean, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(PrismRadius.chip))
        .prismClickable(!current, label = "Open $text", shape = RoundedCornerShape(PrismRadius.chip), onClick = onClick)
        .then(if (current) Modifier.glass(RoundedCornerShape(PrismRadius.chip), GlassStyle.Tinted) else Modifier)
        .padding(horizontal = PrismSpace.m), contentAlignment = Alignment.Center) {
        PrismText(text, style = Prism.type.label, color = if (current) PrismColors.White else PrismColors.Muted, maxLines = 1)
    }
}

@Composable
private fun Transfers(list: List<CloudTransfer>, clear: () -> Unit) {
    val cloud = Cloud.get(LocalContext.current)
    val until by dev.nostafobic.prism.cloud.TelegramLimits.until.collectAsState()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(until) { while (until > System.currentTimeMillis()) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
    val active = list.any { it.state == CloudTransfer.State.Waiting || it.state == CloudTransfer.State.Running }
    GlassPanel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            PrismText("Transfers", Modifier.weight(1f), style = Prism.type.headline)
            if (active) GlassButton("Stop all", cloud::stopTransfers, kind = ButtonKind.Danger)
            if (list.any { it.state == CloudTransfer.State.Done || it.state == CloudTransfer.State.Failed })
                GlassButton("Clear finished", clear, kind = ButtonKind.Quiet)
        }
        // Telegram's own speed limit: PRISM waits it out and continues by itself.
        if (until > now) Note("Telegram asked PRISM to slow down. Uploads continue in ${((until - now) / 1000).let { "%d:%02d".format(it / 60, it % 60) }}, by themselves.", PrismColors.Caution)
        list.takeLast(6).reversed().forEach { t ->
            Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    PrismIcon(if (t.upload) R.drawable.ic_cloud_upload else R.drawable.ic_download, null, size = 16.dp, tint = PrismColors.Muted)
                    PrismText(t.name, Modifier.weight(1f), style = Prism.type.body, maxLines = 1)
                    PrismText(when (t.state) {
                        CloudTransfer.State.Waiting -> "Waiting"
                        CloudTransfer.State.Running -> t.fraction?.let { "${(it * 100).toInt()}%" } ?: "…"
                        CloudTransfer.State.Done -> if (t.error == Cloud.SKIPPED) "Skipped" else "Done"
                        CloudTransfer.State.Failed -> "Failed"
                    }, style = Prism.type.caption, color = when (t.state) {
                        CloudTransfer.State.Done -> PrismColors.Success
                        CloudTransfer.State.Failed -> PrismColors.Fault
                        else -> PrismColors.Muted
                    })
                }
                if (t.state == CloudTransfer.State.Running) GlassProgress(t.fraction)
                if (t.state == CloudTransfer.State.Failed && t.error.isNotBlank()) Note(t.error, PrismColors.Fault)
                if (t.error == Cloud.SKIPPED) Note("Already in this folder, so it wasn't uploaded again.")
            }
        }
    }
}

/** A cloud file or folder (beta25: hold to select; no ⋯, the bar below does the rest). */
@Composable
private fun CloudRow(cloud: Cloud, node: CloudNode, space: CloudSpace, selecting: Boolean, selected: Boolean, onOpen: () -> Unit, onHold: () -> Unit,
    bounds: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null) {
    val context = LocalContext.current
    val thumb by produceState<Bitmap?>(null, node.id, node.thumb) { if (node.thumb != null) value = cloud.thumbnail(node, space) }
    val shape = RoundedCornerShape(PrismRadius.tile)
    val pick by androidx.compose.animation.core.animateFloatAsState(if (selecting && selected) 1f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 520f), label = "Pick")
    Row(
        Modifier.entrance().fillMaxWidth()
            .graphicsLayer { val s = 1f - 0.018f * pick; scaleX = s; scaleY = s }
            .prismCombinedClickable(label = if (selecting) "${node.name}, ${if (selected) "selected" else "not selected"}" else if (node.folder) "Open folder ${node.name}" else "Open ${node.name}",
                longLabel = "Select", depth = PrismMotion.PressDepthLarge, shape = shape, onLongClick = onHold, onClick = onOpen)
            .then(if (selected) Modifier.clip(shape).background(PrismColors.Well, shape) else Modifier.glass(shape, Prism.glass)).padding(PrismSpace.m),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).then(if (bounds != null) Modifier.onGloballyPositioned { bounds(it.boundsInRoot()) } else Modifier)) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).glass(RoundedCornerShape(14.dp), GlassStyle.Tinted), contentAlignment = Alignment.Center) {
                PrismIcon(when (node.kind) {
                    CloudNode.Kind.Folder -> if (node.encrypted) R.drawable.ic_lock_folder else R.drawable.ic_folder
                    CloudNode.Kind.Image -> R.drawable.ic_photo
                    CloudNode.Kind.Video -> R.drawable.ic_video
                    CloudNode.Kind.Audio -> R.drawable.ic_music
                    CloudNode.Kind.File -> R.drawable.ic_file
                }, null, tint = PrismColors.Silver)
                thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            if (node.encrypted && !node.folder && space == CloudSpace.Cloud && !selecting) Box(Modifier.align(Alignment.BottomEnd).size(20.dp).background(Color(0xE6101014), CircleShape),
                contentAlignment = Alignment.Center) { PrismIcon(R.drawable.ic_lock, "Encrypted", size = 11.dp, tint = PrismColors.Success) }
            if (selecting) {
                Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(18.dp).border(1.5.dp, Color.White.copy(alpha = 0.92f), CircleShape)
                    .background(Color.Black.copy(alpha = 0.22f), CircleShape))
                Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(18.dp).graphicsLayer { scaleX = pick; scaleY = pick }
                    .background(PrismColors.Accent, CircleShape).border(1.5.dp, Color.White.copy(alpha = 0.92f), CircleShape), contentAlignment = Alignment.Center) {
                    PrismIcon(R.drawable.ic_check, null, size = 12.dp, tint = PrismColors.OnAccent)
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
            PrismText(node.name, style = Prism.type.body.copy(fontWeight = if (node.folder) FontWeight.SemiBold else FontWeight.Normal), maxLines = 2)
            Note(if (node.folder) (if (space == CloudSpace.Safe) "Folder" else if (node.encrypted) "Folder · encrypted" else "Folder · not encrypted")
                else listOf(Formatter.formatShortFileSize(context, node.size),
                    DateUtils.getRelativeTimeSpanString(if (node.at > 0) node.at else node.modified).toString()).joinToString(" · "))
        }
    }
}

/** The cloud selection's actions (beta25), in the tab bar's place and look. */
@Composable
private fun CloudSelectionActions(enabled: Boolean, safe: Boolean, onSave: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit, onMore: () -> Unit) {
    val pill = RoundedCornerShape(50)
    Row(
        Modifier.fillMaxWidth().height(68.dp)
            .shadow(18.dp, pill, clip = false, ambientColor = Color(0x22000000), spotColor = Color(0x33000000))
            .glass(pill, Prism.glass).padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CloudActionKey(R.drawable.ic_download, if (safe) "Save copy" else "Save", enabled, onClick = onSave)
        CloudActionKey(R.drawable.ic_move, "Move", enabled, onClick = onMove)
        CloudActionKey(R.drawable.ic_trash, "Delete", enabled, danger = true, onClick = onDelete)
        CloudActionKey(R.drawable.ic_more, "More", enabled, onClick = onMore)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.CloudActionKey(@DrawableRes icon: Int, label: String, enabled: Boolean, danger: Boolean = false, onClick: () -> Unit) {
    val pill = RoundedCornerShape(50)
    val shown by androidx.compose.animation.core.animateFloatAsState(if (enabled) 1f else 0.35f, label = "Action")
    // beta27: a tap ripples and pops the icon, so it's clear it landed.
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val view = androidx.compose.ui.platform.LocalView.current
    Column(
        Modifier.weight(1f).fillMaxHeight().tapPulse(source, pill).liquidPress(source, 0.88f)
            .clickable(source, null, enabled = enabled, onClickLabel = label, role = androidx.compose.ui.semantics.Role.Button) { dev.nostafobic.prism.design.PrismHaptics.tick(view); onClick() }
            .graphicsLayer { alpha = shown },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        PrismIcon(icon, null, size = 22.dp, tint = if (danger) PrismColors.Fault else PrismColors.White, modifier = Modifier.tapPop(source))
        PrismText(label, style = Prism.type.caption, color = if (danger) PrismColors.Fault else PrismColors.Silver, maxLines = 1)
    }
}

@Composable
private fun NewFolderDialog(parentEncrypted: Boolean, safe: Boolean, dismiss: () -> Unit, create: (String, Boolean) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var encrypted by rememberSaveable { mutableStateOf(parentEncrypted) }
    GlassDialog(dismiss, "New folder", actions = {
        GlassButton("Cancel", dismiss, kind = ButtonKind.Quiet)
        GlassButton("Create", { create(name, safe || encrypted) }, kind = ButtonKind.Primary, enabled = name.isNotBlank())
    }) {
        GlassField(name, { name = it.take(120) }, Modifier.fillMaxWidth(), placeholder = "Folder name")
        if (!safe) {
            ToggleRow("Encrypt files in this folder", "Recommended. Can't be changed later.", encrypted, { encrypted = it })
            if (!encrypted) Note("Files in this folder are uploaded as they are. Anyone who gets into your Telegram account, and Telegram itself, can see them, and you can open them in Telegram's own apps. The folder's name stays private.",
                PrismColors.Caution)
        }
    }
}

@Composable
private fun ActionRow(@DrawableRes icon: Int, text: String, danger: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(PrismRadius.control))
        .prismClickable(label = text, depth = PrismMotion.PressDepthLarge, shape = RoundedCornerShape(PrismRadius.control), onClick = onClick).padding(horizontal = PrismSpace.s),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
        PrismIcon(icon, null, size = 20.dp, tint = if (danger) PrismColors.Fault else PrismColors.Silver)
        PrismText(text, style = Prism.type.body, color = if (danger) PrismColors.Fault else PrismColors.White)
    }
}

@Composable
private fun MoveDialog(cloud: Cloud, ids: List<String>, space: CloudSpace, dismiss: () -> Unit, moved: () -> Unit = {}) {
    val index = cloud.engineFor(space)?.index ?: return
    val nodes = remember(ids) { ids.mapNotNull { index.get(it) } }
    var target by remember { mutableStateOf(CloudIndex.ROOT) }
    val folders = remember(target) { index.children(target).filter { it.folder && it.id !in ids } }
    val path = remember(target) { index.path(target) }
    val blocked = nodes.any { it.parent == target || (it.folder && index.isInside(target, it.id)) }
    GlassDialog(dismiss, if (nodes.size == 1) "Move ${nodes[0].name}" else "Move ${nodes.size} items", actions = {
        GlassButton("Cancel", dismiss, kind = ButtonKind.Quiet)
        GlassButton("Move here", { nodes.forEach { cloud.move(it.id, target, space) }; dismiss(); moved() }, kind = ButtonKind.Primary, enabled = !blocked)
    }) {
        Crumbs(path, if (space == CloudSpace.Safe) "Safe" else "Cloud") { target = it }
        if (folders.isEmpty()) Note("No folders here.")
        folders.forEach { f -> ActionRow(if (f.encrypted) R.drawable.ic_lock_folder else R.drawable.ic_folder, f.name) { target = f.id } }
        if (space == CloudSpace.Cloud && nodes.any { !it.folder && index.encrypts(target) != it.encrypted }) Note(
            "Files keep how they were uploaded: encrypted ones stay encrypted, others stay as they are. Upload again to change that.", PrismColors.Caution)
    }
}

/**
 * The Cloud home's way into its folders (beta27, like the Files side's Places): the Cloud Explorer with everything, then
 * the folders PRISM keeps things in (folder backups, app backups, uploads from the phone) when they exist.
 */
@Composable
internal fun CloudPlaces(folders: Int, files: Int, special: List<CloudNode>, open: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
        SectionLabel("Places")
        GlassPanel(spacing = PrismSpace.xs, contentPadding = androidx.compose.foundation.layout.PaddingValues(PrismSpace.s)) {
            CloudPlaceRow(R.drawable.ic_folder_grid, "Cloud Explorer", "$folders folder${if (folders == 1) "" else "s"} · $files file${if (files == 1) "" else "s"}") { open(CloudIndex.ROOT) }
            special.forEach { node ->
                CloudPlaceRow(when (node.name) {
                    CameraBackup.FOLDERS -> R.drawable.ic_backup
                    CameraBackup.FOLDER -> R.drawable.ic_photo
                    "App backups" -> R.drawable.ic_apps
                    else -> R.drawable.ic_phone
                }, node.name, when (node.name) {
                    CameraBackup.FOLDERS -> "Folders backed up from the phone"
                    CameraBackup.FOLDER -> "The old camera-roll backup"
                    "App backups" -> "Apps saved from the phone"
                    else -> "Files sent from the phone"
                }) { open(node.id) }
            }
        }
    }
}

@Composable
private fun CloudPlaceRow(@DrawableRes icon: Int, title: String, detail: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PrismRadius.control)
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).prismClickable(label = "Open $title", depth = PrismMotion.PressDepthLarge, shape = shape, onClick = onClick)
        .padding(horizontal = PrismSpace.s, vertical = PrismSpace.xs),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).glass(RoundedCornerShape(14.dp), GlassStyle.Tinted), contentAlignment = Alignment.Center) {
            PrismIcon(icon, null, size = 21.dp, tint = PrismColors.White)
        }
        Column(Modifier.weight(1f)) {
            PrismText(title, style = Prism.type.headline, maxLines = 1)
            Note(detail)
        }
        PrismIcon(R.drawable.ic_chevron, null, size = 18.dp, tint = PrismColors.Muted)
    }
}

/** The explorer's order (beta27): date (newest first), name or size; tap again to reverse. Folders always come first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CloudOrder(order: String, set: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        listOf("date" to "Date", "name" to "Name", "size" to "Size").forEach { (key, label) ->
            val active = order.removePrefix("-") == key
            val down = order.startsWith("-")
            dev.nostafobic.prism.design.GlassChoiceChip(if (active) "$label ${if (down) "↓" else "↑"}" else label, active, {
                set(if (active) (if (down) key else "-$key") else if (key == "name") key else "-$key")
            })
        }
    }
}

/** A grey label above a group, like the section names in the owner's references. */
@Composable
private fun SectionLabel(text: String) {
    PrismText(text, Modifier.padding(start = PrismSpace.xs, top = PrismSpace.s), style = Prism.type.headline.copy(fontWeight = FontWeight.Normal),
        color = PrismColors.Muted)
}

/** The black hero card: how much is in the cloud, and the three things you do most. */
@Composable
internal fun HeroCard(files: Long, folders: Int, size: String, onUpload: () -> Unit, onFolder: () -> Unit, onSync: () -> Unit) {
    val p = Prism.palette
    val shape = RoundedCornerShape(PrismRadius.card)
    Column(
        Modifier.entrance().fillMaxWidth().clip(shape).background(p.hero, shape)
            .then(if (p.dark) Modifier.border(1.dp, p.line, shape) else Modifier)
            .padding(PrismSpace.xl),
        verticalArrangement = Arrangement.spacedBy(PrismSpace.m),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(p.blue, CircleShape), contentAlignment = Alignment.Center) {
                PrismIcon(R.drawable.ic_cloud, null, size = 20.dp, tint = Color.White)
            }
            PrismText("Telegram Cloud", style = Prism.type.headline, color = p.onHero.copy(alpha = 0.85f))
            Box(Modifier.weight(1f))
            PrismIcon(R.drawable.ic_lock, "Encrypted on this phone", size = 16.dp, tint = p.onHero.copy(alpha = 0.6f))
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            dev.nostafobic.prism.design.CountUp(files, style = Prism.type.largeTitle.copy(fontSize = 56.sp, lineHeight = 60.sp), color = p.onHero)
            PrismText(if (files == 1L) "file" else "files", Modifier.padding(bottom = 10.dp), style = Prism.type.title, color = p.onHero.copy(alpha = 0.6f))
        }
        PrismText("in $folders folder${if (folders == 1) "" else "s"} · $size · safe in your account", style = Prism.type.callout, color = p.onHero.copy(alpha = 0.6f))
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
            .clip(shape).background(p.heroRaised, shape).padding(vertical = PrismSpace.m),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PrismSpace.s, Alignment.CenterVertically),
    ) {
        PrismIcon(icon, null, size = 22.dp, tint = p.onHero)
        PrismText(label, style = Prism.type.label, color = p.onHero)
    }
}

/** The violet card that opens the Safe. */
@Composable
internal fun SafeCard(open: () -> Unit) {
    val p = Prism.palette
    val shape = RoundedCornerShape(PrismRadius.card)
    Row(
        Modifier.entrance().fillMaxWidth().prismClickable(label = "Open the Safe", depth = PrismMotion.PressDepthLarge, shape = shape, onClick = open)
            .clip(shape).background(Brush.linearGradient(listOf(Color(0xFF1E1B4B), Color(0xFF3B2F9E), p.violet)), shape)
            .padding(PrismSpace.xl),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.l), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).background(Color(0x33FFFFFF), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            PrismIcon(R.drawable.ic_lock, null, size = 24.dp, tint = Color(0xFFFFC857))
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
            else -> items(results, key = { it.id }) { node ->
                Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
                    // Holding a search result opens the folder it's in.
                    CloudRow(cloud, node, CloudSpace.Cloud, selecting = false, selected = false, onOpen = {
                        if (node.folder) openFolder(node.id)
                        // beta32: a song found by search streams too.
                        else if (node.kind == CloudNode.Kind.Audio)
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
                    }, onHold = { openFolder(node.parent) })
                    Note(cloud.location(CloudSpace.Cloud, node), modifier = Modifier.padding(start = PrismSpace.s))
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
    PrismPage {
        LargeTitle("Backup", "What's uploading right now.")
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
        if (transfers.isNotEmpty()) Transfers(transfers, cloud::clearFinished)
        else EmptyState(R.drawable.ic_cloud_upload, "Nothing uploading", "Uploads and downloads show their progress here, and in a notification while PRISM is in the background.")
    }
}

/**
 * Folder backup (beta25: it replaces the camera-roll backup). Like Google Photos' device folders: pick folders on the
 * phone, suggested ones first, and PRISM keeps each in your cloud as it is, subfolders included, under Folder backups.
 * New files go up by themselves (when files change, and every few hours), each only once.
 */
@Composable
private fun FolderBackupPanel() {
    val context = LocalContext.current
    val toast = LocalToast.current
    var settings by remember { mutableStateOf(CameraBackup.settings(context)) }
    val status by CameraBackup.status.collectAsState()
    LaunchedEffect(Unit) { CameraBackup.loadStatus(context) }
    var picking by remember { mutableStateOf(false) }
    val granted = dev.nostafobic.prism.files.PhoneFiles.granted
    val suggestions = remember { CameraBackup.suggestions() }
    fun update(next: CameraBackup.Settings) { settings = next; CameraBackup.save(context, next) }
    fun toggle(path: String, on: Boolean) {
        update(settings.copy(folders = if (on) (settings.folders + path).distinct() else settings.folders - path))
        if (on) { CameraBackup.runNow(context); toast.show("${java.io.File(path).name} will be backed up") }
    }
    GlassPanel {
        SectionTitle("Folder backup", if (settings.folders.isEmpty()) "Off" else "${settings.folders.size} folder${if (settings.folders.size == 1) "" else "s"}")
        Note("Pick folders on this phone. PRISM keeps each one in your cloud as it is, with its subfolders, under Folder backups, encrypted. New files go up by themselves, each only once.")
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
            Note("Folder backup needs \"All files access\" for PRISM.", PrismColors.Caution)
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
        GlassButton("Add another folder", { picking = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_folder_add, enabled = granted)
        if (settings.folders.isNotEmpty()) {
            GlassDivider()
            ToggleRow("Wi-Fi only", "Don't use mobile data.", settings.wifiOnly, { update(settings.copy(wifiOnly = it)) })
            ToggleRow("Only while charging", null, settings.charging, { update(settings.copy(charging = it)) })
            val fly = dev.nostafobic.prism.design.LocalFlyFx.current
            GlassButton("Back up now", { CameraBackup.runNow(context); fly.fly(R.drawable.ic_cloud_upload, "tab:cloud-backup"); toast.show("Backing up your folders") },
                Modifier.fillMaxWidth(), icon = R.drawable.ic_cloud_upload)
        }
    }
    if (picking) FolderPicker({ picking = false }) { folder ->
        picking = false
        toggle(folder.path, true)
    }
}

/** Walks the phone's folders to pick one. */
@Composable
private fun FolderPicker(dismiss: () -> Unit, pick: (java.io.File) -> Unit) {
    val root = dev.nostafobic.prism.files.PhoneFiles.root
    var current by remember { mutableStateOf(root) }
    val folders by androidx.compose.runtime.produceState<List<java.io.File>>(emptyList(), current) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            current.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith('.') && it.name != "Android" }.sortedBy { it.name.lowercase() }
        }
    }
    GlassDialog(dismiss, "Pick a folder", actions = {
        GlassButton("Cancel", dismiss, kind = ButtonKind.Quiet)
        GlassButton("Back up ${if (current == root) "everything" else current.name}", { pick(current) }, kind = ButtonKind.Primary)
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
            if (current != root) GlassIconButton(R.drawable.ic_chevron_back, "Up", { current = current.parentFile ?: root })
            PrismText(if (current == root) "Internal storage" else current.name, style = Prism.type.headline, maxLines = 1)
        }
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
            if (folders.isEmpty()) Note("No folders inside.")
            folders.forEach { folder -> ActionRow(R.drawable.ic_folder, folder.name) { current = folder } }
        }
    }
}

/** The Cloud side's settings: the account, how this phone unlocks the cloud and the Safe, and signing out. */
@Composable
private fun CloudSettingsPage(cloud: Cloud) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val profile by cloud.profile.collectAsState()
    var logout by remember { mutableStateOf(false) }
    var forget by remember { mutableStateOf(false) }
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
        FolderBackupPanel()
        GlassPanel {
            SectionTitle("Unlocking", "This phone remembers the cloud's key")
            Note("You type the passphrase once per phone. The key is kept encrypted by Android's Keystore on this phone only, and is gone if PRISM is uninstalled, its data is cleared, or you sign out. Another phone asks for the passphrase or recovery key once.")
            GlassButton("Forget the key on this phone", { forget = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_key, kind = ButtonKind.Quiet)
        }
        GlassPanel {
            SectionTitle("This phone")
            GlassButton("Clear downloaded copies", {
                java.io.File(context.cacheDir, "cloud-open").deleteRecursively()
                toast.show("Copies of opened cloud files were removed from this phone")
            }, Modifier.fillMaxWidth(), icon = R.drawable.ic_trash, kind = ButtonKind.Quiet)
            GlassButton("Sign out of Telegram", { logout = true }, Modifier.fillMaxWidth(), kind = ButtonKind.Danger)
            Note("Signing out forgets the Telegram session and the keys here. Your files stay in Telegram.")
        }
    }
    if (forget) GlassDialog({ forget = false }, "Forget the key?", actions = {
        GlassButton("Cancel", { forget = false }, kind = ButtonKind.Quiet)
        GlassButton("Forget", { forget = false; cloud.forgetCloudKey(); cloud.forgetSafeKey(); toast.show("PRISM asks for the passphrase next time it starts") }, kind = ButtonKind.Danger)
    }) { Note("The cloud stays open until PRISM closes. Next time, you'll need the passphrase or recovery key. Make sure you have one of them.") }
    if (logout) GlassDialog({ logout = false }, "Sign out?", actions = {
        GlassButton("Cancel", { logout = false }, kind = ButtonKind.Quiet)
        GlassButton("Sign out", { logout = false; cloud.logout() }, kind = ButtonKind.Danger)
    }) {
        Note("This phone forgets your Telegram session and the cloud's keys. Your files stay in Telegram; sign in and unlock again to see them.")
    }
}


/** The Files tab's shortcuts across the whole cloud (beta11). */
private val CLOUD_KINDS = listOf("media" to "Photos & videos", "audio" to "Audio", "docs" to "Documents", "backups" to "Backups")
private val BACKUP_FOLDERS = setOf(CameraBackup.FOLDER, CameraBackup.FOLDERS, "App backups", "From phone")

private fun kindOf(node: CloudNode) = when (node.kind) {
    CloudNode.Kind.Image, CloudNode.Kind.Video -> "media"
    CloudNode.Kind.Audio -> "audio"
    else -> "docs"
}

@Composable
private fun CloudKinds(open: (String) -> Unit) {
    val icons = mapOf("media" to R.drawable.ic_photo, "audio" to R.drawable.ic_music, "docs" to R.drawable.ic_doc, "backups" to R.drawable.ic_backup)
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
        SectionLabel("Browse by kind")
        CLOUD_KINDS.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                pair.forEach { (key, label) ->
                    val shape = RoundedCornerShape(PrismRadius.tile)
                    Row(Modifier.weight(1f).heightIn(min = 64.dp).prismClickable(label = "Open $label", depth = PrismMotion.PressDepthLarge, shape = shape) { open(key) }
                        .glass(shape, Prism.glass).padding(PrismSpace.m),
                        horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(36.dp).glass(CircleShape, GlassStyle.Tinted), contentAlignment = Alignment.Center) {
                            PrismIcon(icons.getValue(key), null, size = 18.dp, tint = PrismColors.White)
                        }
                        PrismText(label, style = Prism.type.headline, maxLines = 1)
                    }
                }
            }
        }
    }
}


/** A new PIN or password for the open Safe (beta11). */
@Composable
private fun ChangeSafeSecret(cloud: Cloud, pin: Boolean, dismiss: () -> Unit) {
    val toast = LocalToast.current
    var value by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    GlassDialog(dismiss, if (pin) "New 6-digit PIN" else "New password", actions = {
        GlassButton("Cancel", dismiss, kind = ButtonKind.Quiet)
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
