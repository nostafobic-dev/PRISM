package dev.nostafobic.prism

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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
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
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import dev.nostafobic.prism.cloud.Cloud
import dev.nostafobic.prism.cloud.CloudIndex
import dev.nostafobic.prism.cloud.CloudNode
import dev.nostafobic.prism.cloud.CloudPhase
import dev.nostafobic.prism.cloud.CloudTransfer
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.EmptyState
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.GlassField
import dev.nostafobic.prism.design.GlassIconButton
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.GlassProgress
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
internal fun CloudScreen(prefs: Preferences) {
    val context = LocalContext.current
    val cloud = remember { Cloud.get(context) }
    LaunchedEffect(Unit) { cloud.resume() }
    val phase by cloud.phase.collectAsState()
    when (val current = phase) {
        is CloudPhase.Ready -> CloudFiles(cloud, prefs, current.account)
        else -> CloudSetup(cloud, current)
    }
}

// -------------------------------------------------------------------------------------------------
// Setup
// -------------------------------------------------------------------------------------------------

@Composable
private fun CloudSetup(cloud: Cloud, phase: CloudPhase) {
    var consent by remember { mutableStateOf(false) }
    PrismPage {
        LargeTitle("Cloud", "Back up and organise files in your own Telegram, encrypted on this phone.")
        when (phase) {
            CloudPhase.Off -> Welcome { consent = true }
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
            is CloudPhase.Recovery -> RecoveryStep(cloud, phase.key)
            is CloudPhase.Unlock -> UnlockStep(cloud, phase.error)
            is CloudPhase.Failed -> GlassPanel {
                SectionTitle("Cloud is unavailable")
                Note(phase.message, PrismColors.Fault)
                Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    GlassButton("Try again", cloud::connect, kind = ButtonKind.Primary)
                    GlassButton("Sign out", cloud::logout, kind = ButtonKind.Quiet)
                }
            }
            is CloudPhase.Ready -> Unit
        }
    }
    if (consent) ConsentDialog({ consent = false }) { consent = false; cloud.connect() }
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

@Composable
private fun PhoneStep(cloud: Cloud, error: String) {
    var phone by rememberSaveable { mutableStateOf("+") }
    GlassPanel {
        SectionTitle("Sign in to Telegram")
        Note("Your phone number with the country code. Telegram sends a code to your Telegram app or by SMS.")
        GlassField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(20) }, Modifier.fillMaxWidth(), placeholder = "+880 1…",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
        if (error.isNotBlank()) Note(error, PrismColors.Fault)
        GlassButton("Next", { cloud.phone(phone) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = phone.count(Char::isDigit) >= 6)
        GlassButton("Sign in with a QR code instead", cloud::qr, Modifier.fillMaxWidth(), icon = R.drawable.ic_scan, kind = ButtonKind.Quiet)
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
        GlassButton("Sign in", { cloud.code(code) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = code.length >= 4)
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            GlassButton("Send it another way", cloud::resendCode, kind = ButtonKind.Quiet)
            GlassButton("Change number", cloud::logout, kind = ButtonKind.Quiet)
        }
    }
}

@Composable
private fun PasswordStep(cloud: Cloud, phase: CloudPhase.Password) {
    var password by remember { mutableStateOf("") }
    GlassPanel {
        SectionTitle("Two-step verification")
        Note("This account has a Telegram password. Enter it to finish signing in." + if (phase.hint.isNotBlank()) " Hint: ${phase.hint}" else "")
        GlassField(password, { password = it }, Modifier.fillMaxWidth(), placeholder = "Telegram password",
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        if (phase.error.isNotBlank()) Note(phase.error, PrismColors.Fault)
        GlassButton("Continue", { cloud.password(password); password = "" }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = password.isNotEmpty())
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
        Note(strength, if (first.length < 8) PrismColors.Caution else PrismColors.Success)
        GlassField(second, { second = it.take(256) }, Modifier.fillMaxWidth(), label = "Type it again", visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false), isError = second.isNotEmpty() && second != first)
        if (second.isNotEmpty() && second != first) Note("The two don't match yet.", PrismColors.Fault)
        if (error.isNotBlank()) Note(error, PrismColors.Fault)
        GlassButton("Create my cloud", { cloud.create(first.toCharArray()); first = ""; second = "" }, Modifier.fillMaxWidth(),
            kind = ButtonKind.Primary, enabled = first.length >= 8 && first == second)
    }
}

@Composable
private fun RecoveryStep(cloud: Cloud, key: String) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var saved by remember { mutableStateOf(false) }
    GlassPanel {
        SectionTitle("Your recovery key")
        Note("If you forget your passphrase, this key is the only way back in. Write it down or store it somewhere safe, away from this phone. It's shown only this once.")
        SelectionContainer {
            PrismText(key, Modifier.fillMaxWidth().glass(RoundedCornerShape(PrismRadius.control), GlassStyle.Tinted).padding(PrismSpace.l),
                style = Prism.type.headline.copy(fontFamily = FontFamily.Monospace, letterSpacing = 1.sp, lineHeight = 26.sp))
        }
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
        GlassButton("Open my cloud", cloud::recoverySaved, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = saved)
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

@Composable
private fun CloudFiles(cloud: Cloud, prefs: Preferences, account: String) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var folder by rememberSaveable { mutableStateOf(CloudIndex.ROOT) }
    val version by cloud.version.collectAsState()
    val transfers by cloud.transfers.collectAsState()
    val index = cloud.engine?.index
    // A folder deleted on another phone: go back to the top.
    if (folder != CloudIndex.ROOT && index?.get(folder) == null) folder = CloudIndex.ROOT
    val items = remember(version, folder) { index?.children(folder).orEmpty() }
    val path = remember(version, folder) { index?.path(folder).orEmpty() }
    val usage = remember(version) { index?.usage() ?: (0L to 0) }
    val encrypted = index?.encrypts(folder) ?: true
    var newFolder by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<CloudNode?>(null) }
    var logout by remember { mutableStateOf(false) }
    BackHandler(folder != CloudIndex.ROOT) { folder = path.dropLast(1).lastOrNull()?.id ?: CloudIndex.ROOT }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) { cloud.upload(uris, folder); toast.show(if (uris.size == 1) "Uploading 1 file" else "Uploading ${uris.size} files") }
    }
    LaunchedEffect(Unit) { cloud.refresh() }

    fun open(node: CloudNode) {
        if (node.folder) { folder = node.id; return }
        scope.launch {
            runCatching {
                val file = cloud.fetchToCache(node)
                val uri = GrabFiles.uriFor(context, file)
                if (node.kind == CloudNode.Kind.Video || node.kind == CloudNode.Kind.Audio) PlayerActivity.open(context, listOf(uri), listOf(node.name))
                else GrabFiles.open(context, uri, node.name)
            }.onFailure { toast.show(it.message ?: "Couldn't open ${node.name}.", error = true) }
        }
    }

    PrismLazyPage {
        item(key = "title") {
            LargeTitle("Cloud", "${usage.second} files · ${Formatter.formatShortFileSize(context, usage.first)} · $account")
        }
        item(key = "crumbs") { Crumbs(path) { folder = it } }
        item(key = "actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                GlassButton("Upload", { pick.launch(arrayOf("*/*")) }, icon = R.drawable.ic_cloud_upload, kind = ButtonKind.Primary)
                GlassButton("New folder", { newFolder = true }, icon = R.drawable.ic_folder_add)
                Box(Modifier.weight(1f))
                GlassIconButton(R.drawable.ic_history, "Refresh", cloud::refresh, tint = PrismColors.Muted)
            }
        }
        item(key = "lock") {
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                PrismIcon(if (encrypted) R.drawable.ic_lock else R.drawable.ic_lock_open_rot, null, size = 16.dp,
                    tint = if (encrypted) PrismColors.Success else PrismColors.Caution)
                Note(if (encrypted) "Files here are encrypted before upload." else "Files here are uploaded as they are, not encrypted.",
                    if (encrypted) PrismColors.Muted else PrismColors.Caution)
            }
        }
        if (transfers.isNotEmpty()) item(key = "transfers") { Transfers(transfers, cloud::clearFinished) }
        if (items.isEmpty()) item(key = "empty") {
            EmptyState(R.drawable.ic_cloud, if (folder == CloudIndex.ROOT) "Your cloud is empty" else "This folder is empty",
                "Tap Upload to add files, or New folder to organise them.")
        } else items(items, key = { it.id }) { node -> CloudRow(cloud, node, { open(node) }, { menu = node }) }
        item(key = "account") {
            GlassPanel {
                SectionTitle("Account", account)
                Note("Stored in the private \"PRISM Cloud\" channel of your Telegram account. Other phones signed in to the same account see the same cloud after unlocking it.")
                GlassButton("Sign out of Telegram", { logout = true }, kind = ButtonKind.Quiet)
            }
        }
    }

    if (newFolder) NewFolderDialog(encrypted, { newFolder = false }) { name, enc ->
        newFolder = false
        cloud.makeFolder(folder, name, enc) { error -> if (error != null) toast.show(error, error = true) }
    }
    menu?.let { node ->
        ItemDialog(cloud, node, prefs, { menu = null }, onOpen = { menu = null; open(node) })
    }
    if (logout) GlassDialog({ logout = false }, "Sign out?", actions = {
        GlassButton("Cancel", { logout = false }, kind = ButtonKind.Quiet)
        GlassButton("Sign out", { logout = false; cloud.logout() }, kind = ButtonKind.Danger)
    }) {
        Note("This phone forgets your Telegram session and the cloud's key. Your files stay in Telegram; sign in and unlock again to see them.")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Crumbs(path: List<CloudNode>, go: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.xs), verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
        Crumb("Cloud", path.isEmpty()) { go(CloudIndex.ROOT) }
        path.forEachIndexed { i, node ->
            PrismText("›", Modifier.padding(top = 10.dp), color = PrismColors.Faint)
            Crumb(node.name, i == path.lastIndex) { go(node.id) }
        }
    }
}

@Composable
private fun Crumb(text: String, current: Boolean, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(PrismRadius.chip))
        .prismClickable(!current, label = "Open $text", onClick = onClick)
        .then(if (current) Modifier.glass(RoundedCornerShape(PrismRadius.chip), GlassStyle.Tinted) else Modifier)
        .padding(horizontal = PrismSpace.m), contentAlignment = Alignment.Center) {
        PrismText(text, style = Prism.type.label, color = if (current) PrismColors.White else PrismColors.Muted, maxLines = 1)
    }
}

@Composable
private fun Transfers(list: List<CloudTransfer>, clear: () -> Unit) {
    GlassPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrismText("Transfers", Modifier.weight(1f), style = Prism.type.headline)
            if (list.any { it.state == CloudTransfer.State.Done || it.state == CloudTransfer.State.Failed })
                GlassButton("Clear finished", clear, kind = ButtonKind.Quiet)
        }
        list.takeLast(6).reversed().forEach { t ->
            Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                    PrismIcon(if (t.upload) R.drawable.ic_cloud_upload else R.drawable.ic_download, null, size = 16.dp, tint = PrismColors.Muted)
                    PrismText(t.name, Modifier.weight(1f), style = Prism.type.body, maxLines = 1)
                    PrismText(when (t.state) {
                        CloudTransfer.State.Waiting -> "Waiting"
                        CloudTransfer.State.Running -> t.fraction?.let { "${(it * 100).toInt()}%" } ?: "…"
                        CloudTransfer.State.Done -> "Done"
                        CloudTransfer.State.Failed -> "Failed"
                    }, style = Prism.type.caption, color = when (t.state) {
                        CloudTransfer.State.Done -> PrismColors.Success
                        CloudTransfer.State.Failed -> PrismColors.Fault
                        else -> PrismColors.Muted
                    })
                }
                if (t.state == CloudTransfer.State.Running) GlassProgress(t.fraction)
                if (t.state == CloudTransfer.State.Failed && t.error.isNotBlank()) Note(t.error, PrismColors.Fault)
            }
        }
    }
}

@Composable
private fun CloudRow(cloud: Cloud, node: CloudNode, onOpen: () -> Unit, onMore: () -> Unit) {
    val context = LocalContext.current
    val thumb by produceState<android.graphics.Bitmap?>(null, node.id, node.thumb) { if (node.thumb != null) value = cloud.thumbnail(node) }
    val shape = RoundedCornerShape(PrismRadius.tile)
    Row(
        Modifier.fillMaxWidth().prismClickable(label = if (node.folder) "Open folder ${node.name}" else "Open ${node.name}",
            depth = PrismMotion.PressDepthLarge, onClick = onOpen)
            .glass(shape, Prism.glass).padding(PrismSpace.m),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp)) {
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
            if (node.encrypted && !node.folder) Box(Modifier.align(Alignment.BottomEnd).size(20.dp).background(Color(0xE6101014), CircleShape),
                contentAlignment = Alignment.Center) { PrismIcon(R.drawable.ic_lock, "Encrypted", size = 11.dp, tint = PrismColors.Success) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
            PrismText(node.name, style = Prism.type.body.copy(fontWeight = if (node.folder) FontWeight.SemiBold else FontWeight.Normal), maxLines = 2)
            Note(if (node.folder) (if (node.encrypted) "Folder · encrypted" else "Folder · not encrypted")
                else listOf(Formatter.formatShortFileSize(context, node.size),
                    DateUtils.getRelativeTimeSpanString(if (node.at > 0) node.at else node.modified).toString()).joinToString(" · "))
        }
        GlassIconButton(R.drawable.ic_more, "More for ${node.name}", onMore, tint = PrismColors.Muted)
    }
}

@Composable
private fun NewFolderDialog(parentEncrypted: Boolean, dismiss: () -> Unit, create: (String, Boolean) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var encrypted by rememberSaveable { mutableStateOf(parentEncrypted) }
    GlassDialog(dismiss, "New folder", actions = {
        GlassButton("Cancel", dismiss, kind = ButtonKind.Quiet)
        GlassButton("Create", { create(name, encrypted) }, kind = ButtonKind.Primary, enabled = name.isNotBlank())
    }) {
        GlassField(name, { name = it.take(120) }, Modifier.fillMaxWidth(), placeholder = "Folder name")
        ToggleRow("Encrypt files in this folder", "Recommended. Can't be changed later.", encrypted, { encrypted = it })
        if (!encrypted) Note("Files in this folder are uploaded as they are. Anyone who gets into your Telegram account, and Telegram itself, can see them, and you can open them in Telegram's own apps. The folder's name stays private.",
            PrismColors.Caution)
    }
}

@Composable
private fun ItemDialog(cloud: Cloud, node: CloudNode, prefs: Preferences, dismiss: () -> Unit, onOpen: () -> Unit) {
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var renaming by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(node.name) }
    when {
        renaming -> GlassDialog(dismiss, "Rename", actions = {
            GlassButton("Cancel", dismiss, kind = ButtonKind.Quiet)
            GlassButton("Rename", { cloud.rename(node.id, name); dismiss() }, kind = ButtonKind.Primary, enabled = name.isNotBlank())
        }) { GlassField(name, { name = it.take(200) }, Modifier.fillMaxWidth()) }
        moving -> MoveDialog(cloud, node, dismiss)
        deleting -> GlassDialog(dismiss, "Delete ${node.name}?", actions = {
            GlassButton("Cancel", dismiss, kind = ButtonKind.Quiet)
            GlassButton("Delete", { cloud.delete(node.id); dismiss() }, kind = ButtonKind.Danger)
        }) {
            Note(if (node.folder) "The folder and everything in it is deleted from your Telegram for good." else "The file is deleted from your Telegram for good.")
        }
        else -> GlassDialog(dismiss, node.name, actions = { GlassButton("Close", dismiss, kind = ButtonKind.Quiet) }) {
            if (!node.folder) Note(listOf(node.mime.ifBlank { "File" }, if (node.encrypted) "Encrypted" else "Not encrypted",
                node.parts.size.let { if (it > 1) "$it parts" else "" }).filter { it.isNotBlank() }.joinToString(" · "))
            ActionRow(R.drawable.ic_play, if (node.folder) "Open" else "Open on this phone", onClick = onOpen)
            if (!node.folder) ActionRow(R.drawable.ic_download, "Save to phone") {
                dismiss()
                scope.launch {
                    runCatching { cloud.save(node, prefs.destination) }
                        .onSuccess { toast.show("Saved to ${prefs.destination.label} / Cloud") }
                        .onFailure { toast.show(it.message ?: "Couldn't save ${node.name}.", error = true) }
                }
            }
            ActionRow(R.drawable.ic_edit, "Rename") { renaming = true }
            ActionRow(R.drawable.ic_folder, "Move to…") { moving = true }
            ActionRow(R.drawable.ic_trash, "Delete", danger = true) { deleting = true }
        }
    }
}

@Composable
private fun ActionRow(@DrawableRes icon: Int, text: String, danger: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(PrismRadius.control))
        .prismClickable(label = text, depth = PrismMotion.PressDepthLarge, onClick = onClick).padding(horizontal = PrismSpace.s),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
        PrismIcon(icon, null, size = 20.dp, tint = if (danger) PrismColors.Fault else PrismColors.Silver)
        PrismText(text, style = Prism.type.body, color = if (danger) PrismColors.Fault else PrismColors.White)
    }
}

@Composable
private fun MoveDialog(cloud: Cloud, node: CloudNode, dismiss: () -> Unit) {
    val index = cloud.engine?.index ?: return
    var target by remember { mutableStateOf(CloudIndex.ROOT) }
    val folders = remember(target) { index.children(target).filter { it.folder && it.id != node.id } }
    val path = remember(target) { index.path(target) }
    GlassDialog(dismiss, "Move ${node.name}", actions = {
        GlassButton("Cancel", dismiss, kind = ButtonKind.Quiet)
        GlassButton("Move here", { cloud.move(node.id, target); dismiss() }, kind = ButtonKind.Primary,
            enabled = target != node.parent && !(node.folder && index.isInside(target, node.id)))
    }) {
        Crumbs(path) { target = it }
        if (folders.isEmpty()) Note("No folders here.")
        folders.forEach { f -> ActionRow(if (f.encrypted) R.drawable.ic_lock_folder else R.drawable.ic_folder, f.name) { target = f.id } }
        if (!node.folder && index.encrypts(target) != node.encrypted) Note(
            if (node.encrypted) "This file stays encrypted even in an unencrypted folder." else "This file stays unencrypted. Upload it again to encrypt it.",
            PrismColors.Caution)
    }
}
