package dev.nostafobic.prism.watch

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.nostafobic.prism.GrabStore
import dev.nostafobic.prism.PlayerActivity
import dev.nostafobic.prism.R
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.CodeBoxes
import dev.nostafobic.prism.design.EmptyState
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassField
import dev.nostafobic.prism.design.GlassIconButton
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.GlassProgress
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismMotion
import dev.nostafobic.prism.design.PrismRadius
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismSystemBars
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.SectionTitle
import dev.nostafobic.prism.design.entrance
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.prismClickable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Where the viewer is: the link, confirming the friend's phone, entering name and code, watching, or done. */
private sealed interface Step {
    data class Link(val error: String = "") : Step
    data object Checking : Step
    data class Confirm(val link: WatchLink, val ca: String) : Step
    data class Gate(val client: WatchClient, val info: JSONObject, val error: String = "") : Step
    data class Watching(val client: WatchClient, val state: JSONObject) : Step
    data class Ended(val message: String) : Step
}

private fun Step.order() = when (this) { is Step.Link -> 0; Step.Checking -> 1; is Step.Confirm -> 2; is Step.Gate -> 3; is Step.Watching -> 4; is Step.Ended -> 5 }

/**
 * Watch a friend's PRISM broadcast inside PRISM (N-44), no browser needed: their files play in PRISM's player
 * (with audio and subtitle tracks), and a live screen plays here with the phone's hardware decoder.
 */
class WatchActivity : ComponentActivity() {
    private var client: WatchClient? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WatchTrust.install()
        val start = intent.getStringExtra(LINK).orEmpty()
        val store = GrabStore.get(this)
        setContent { dev.nostafobic.prism.AppLockGate {
            val prefs by store.settings.collectAsState()
            PrismTheme(look = dev.nostafobic.prism.design.rememberLook(prefs.dark, prefs.dayLook, prefs.nightLook)) {
                PrismSystemBars()
                Viewer(start) { client = it }
            }
        } }
    }

    override fun onDestroy() {
        // Tell the host this viewer left, even as the screen closes.
        client?.let { c -> @Suppress("OPT_IN_USAGE") GlobalScope.launch(NonCancellable) { c.leave() } }
        super.onDestroy()
    }

    @Composable
    private fun Viewer(start: String, watching: (WatchClient?) -> Unit) {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        var step by remember { mutableStateOf<Step>(Step.Link()) }
        var text by rememberSaveable { mutableStateOf(start) }

        fun open(link: WatchLink) {
            step = Step.Checking
            scope.launch {
                step = runCatching {
                    val ca = WatchTrust.fingerprint(link)
                    if (link.ca != null && link.ca != ca) return@runCatching Step.Link("This link's security fingerprint doesn't match the phone at ${link.hostPort}. Ask your friend for the link again.")
                    if (link.ca == null) return@runCatching Step.Confirm(link, ca)
                    WatchTrust.trust(link, ca)
                    val client = WatchClient(link)
                    Step.Gate(client, client.info())
                }.getOrElse { Step.Link(it.message ?: "Couldn't open that broadcast.") }
            }
        }

        LaunchedEffect(Unit) { WatchLink.parse(start)?.let(::open) }
        val current = step
        BackHandler(current !is Step.Link) {
            if (current is Step.Watching) { scope.launch { current.client.leave() }; watching(null) }
            step = Step.Link()
        }
        LaunchedEffect(current) { watching((current as? Step.Watching)?.client) }
        // While watching, follow the host: new files, the screen starting or stopping, the end.
        if (current is Step.Watching) LaunchedEffect(current.client) {
            while (true) {
                delay(4000)
                val next = runCatching { current.client.state() }
                next.onSuccess { if ((step as? Step.Watching)?.client === current.client) step = Step.Watching(current.client, it) }
                next.onFailure { if (it is WatchException && it.status in setOf(401, 403, 404, 410)) { step = Step.Ended(it.message ?: "The broadcast ended."); return@LaunchedEffect } }
            }
        }

        AnimatedContent(step, contentKey = { it::class }, transitionSpec = {
            val forward = targetState.order() >= initialState.order()
            (slideInHorizontally(spring(dampingRatio = 0.9f, stiffness = 380f)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(220))) togetherWith
                (slideOutHorizontally(tween(200)) { if (forward) -it / 6 else it / 6 } + fadeOut(tween(140)))
        }, label = "Watch step") { shown ->
            when (shown) {
                is Step.Watching -> if (shown.state.optJSONObject("screen") != null) LiveScreen(shown.client) { step = Step.Ended(it) }
                else Files(shown) { step = Step.Link() }
                else -> Page(onClose = { finish() }) {
                    when (shown) {
                        is Step.Link -> LinkStep(text, { text = it }, shown.error, onScan = { scanned ->
                            text = scanned
                            WatchLink.parse(scanned)?.let(::open) ?: run { step = Step.Link("That QR code isn't a PRISM broadcast link.") }
                        }) {
                            val link = WatchLink.parse(text)
                            if (link == null) step = Step.Link("That isn't a PRISM broadcast link. It looks like https://192.168.1.5:7743/b/…") else open(link)
                        }
                        Step.Checking -> GlassPanel { PrismText("Connecting…", style = Prism.type.headline); GlassProgress(null) }
                        is Step.Confirm -> ConfirmStep(shown, { step = Step.Link() }) {
                            WatchTrust.trust(shown.link, shown.ca)
                            step = Step.Checking
                            scope.launch {
                                step = runCatching { val c = WatchClient(shown.link); Step.Gate(c, c.info()) }
                                    .getOrElse { Step.Link(it.message ?: "Couldn't open that broadcast.") }
                            }
                        }
                        is Step.Gate -> GateStep(shown) { name, code ->
                            saveWatchName(context, name)
                            scope.launch {
                                step = runCatching { Step.Watching(shown.client, shown.client.join(name, code)) }
                                    .getOrElse { shown.copy(error = it.message ?: "Couldn't join.") }
                            }
                        }
                        is Step.Ended -> EmptyState(R.drawable.ic_cast, "Broadcast over", shown.message) {
                            GlassButton("Watch another", { step = Step.Link() }, kind = ButtonKind.Primary)
                        }
                        is Step.Watching -> Unit
                    }
                }
            }
        }
    }

    @Composable
    private fun Page(onClose: () -> Unit, content: @Composable () -> Unit) {
        Column(Modifier.fillMaxSize().background(PrismColors.Background).statusBarsPadding().navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(PrismSpace.l), verticalArrangement = Arrangement.spacedBy(PrismSpace.l)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                GlassIconButton(R.drawable.ic_close, "Close", onClose)
                PrismText("Watch a broadcast", style = Prism.type.title)
            }
            content()
        }
    }

    @Composable
    private fun LinkStep(text: String, onText: (String) -> Unit, error: String, onScan: (String) -> Unit, go: () -> Unit) {
        val context = LocalContext.current
        var scanError by remember { mutableStateOf("") }
        // The link's QR code on the friend's phone, read from one photo (beta11).
        val scanner = dev.nostafobic.prism.rememberQrScanner(onText = { scanError = ""; onScan(it.trim().take(300)) }, onFail = { scanError = it })
        GlassPanel {
            SectionTitle("Your friend's link", "Watch their files or live screen here, without a browser.")
            GlassButton("Scan QR code", scanner.camera, Modifier.fillMaxWidth(), icon = R.drawable.ic_scan)
            if (scanError.isNotBlank()) Note(scanError, PrismColors.Caution)
            GlassField(text, { onText(it.take(300)) }, Modifier.fillMaxWidth(), placeholder = "https://192.168.1.5:7743/b/…",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                trailing = {
                    dev.nostafobic.prism.design.PlainIconButton(R.drawable.ic_paste, "Paste link", {
                        context.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.let(onText)
                    })
                })
            if (error.isNotBlank()) Note(error, PrismColors.Fault)
            GlassButton("Continue", go, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = text.isNotBlank())
            Note("On your friend's phone: Hub → Broadcast → show the link's QR code, or Copy link and send it to you. Both phones need to be on the same Wi-Fi (or on their remote access).")
        }
    }

    @Composable
    private fun ConfirmStep(step: Step.Confirm, cancel: () -> Unit, accept: () -> Unit) {
        GlassPanel {
            SectionTitle("Is this your friend's phone?", step.link.hostPort)
            Note("This link didn't include its security fingerprint. Compare it with the one on your friend's phone (Hub → Connect). If they match, PRISM trusts that phone for this broadcast.")
            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(PrismRadius.control)).padding(PrismSpace.m)) {
                WatchTrust.pretty(step.ca).forEach { PrismText(it, style = Prism.type.callout.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)) }
            }
            dev.nostafobic.prism.design.ButtonRow {
                GlassButton("Cancel", cancel, Modifier.weight(1f), kind = ButtonKind.Quiet)
                GlassButton("They match", accept, Modifier.weight(1f), kind = ButtonKind.Primary)
            }
        }
    }

    @Composable
    private fun GateStep(step: Step.Gate, join: (String, String) -> Unit) {
        val context = LocalContext.current
        var name by rememberSaveable { mutableStateOf(watchName(context)) }
        var code by rememberSaveable { mutableStateOf("") }
        val otp = step.info.optBoolean("otp")
        GlassPanel {
            PrismText(step.info.optString("title").ifBlank { "Broadcast" }, style = Prism.type.title)
            Note(if (step.info.optBoolean("screen")) "Live screen" else step.info.optInt("files").let { "$it file${if (it == 1) "" else "s"}" })
            GlassField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), label = "Your name", placeholder = "Shown to your friend")
            if (otp) {
                GlassField(code, { code = it.uppercase().filter { c -> c in 'A'..'Z' || c in '0'..'9' }.take(8) }, Modifier.fillMaxWidth(),
                    label = "Code from your friend's phone", placeholder = "8 characters",
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false))
                if (code.isNotEmpty()) CodeBoxes(code.padEnd(8, ' ').take(8))
            }
            if (step.error.isNotBlank()) Note(step.error, PrismColors.Fault)
            GlassButton("Watch", { join(name.trim(), code) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_play, kind = ButtonKind.Primary,
                enabled = name.isNotBlank() && (!otp || code.length == 8))
        }
    }

    /** The broadcast's files; tapping one plays it, and the rest, in PRISM's player. */
    @Composable
    private fun Files(step: Step.Watching, leave: () -> Unit) {
        val context = LocalContext.current
        val items = remember(step.state) { step.state.optJSONArray("items")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty() }
        Page(onClose = { finish() }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    PrismText(step.state.optString("title").ifBlank { "Broadcast" }, style = Prism.type.largeTitle)
                    Note("${items.size} file${if (items.size == 1) "" else "s"} · from ${step.client.link.hostPort}")
                }
                GlassButton("Leave", leave, kind = ButtonKind.Quiet)
            }
            if (items.isEmpty()) EmptyState(R.drawable.ic_play, "Nothing to play yet", "Files your friend adds appear here.")
            items.forEachIndexed { i, item ->
                ItemRow(step.client, item) {
                    PlayerActivity.open(context, items.map { Uri.parse(step.client.file(it.optString("id"))) }, items.map { it.optString("name") }, i,
                        subtitles = items.map { if (it.optBoolean("subtitles")) step.client.sub(it.optString("id")) else "" })
                }
            }
        }
    }

    @Composable
    private fun ItemRow(client: WatchClient, item: JSONObject, play: () -> Unit) {
        val shape = RoundedCornerShape(PrismRadius.tile)
        val id = item.optString("id")
        val thumb by produceState<Bitmap?>(null, id) { value = loadThumb(client.thumb(id)) }
        val audio = item.optBoolean("audio") || item.optString("mime").startsWith("audio/")
        Row(Modifier.entrance().fillMaxWidth().prismClickable(label = "Play ${item.optString("name")}", depth = PrismMotion.PressDepthLarge, shape = shape, onClick = play)
            .glass(shape, Prism.glass).padding(PrismSpace.s),
            horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 84.dp, height = 56.dp).clip(RoundedCornerShape(14.dp)).background(PrismColors.Well), contentAlignment = Alignment.Center) {
                val image = thumb
                if (image != null) Image(remember(image) { image.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else PrismIcon(if (audio) R.drawable.ic_music else R.drawable.ic_video, null, size = 22.dp, tint = PrismColors.Silver)
            }
            Column(Modifier.weight(1f)) {
                PrismText(item.optString("name"), style = Prism.type.headline, maxLines = 2)
                val ms = item.optLong("durationMs")
                Note(listOfNotNull(item.optString("folder").takeIf { it.isNotBlank() }, if (ms > 0) "%d:%02d".format(ms / 60000, ms / 1000 % 60) else null,
                    if (item.optBoolean("subtitles")) "Subtitles" else null).joinToString(" · ").ifBlank { if (audio) "Audio" else "Video" })
            }
            PrismIcon(R.drawable.ic_play, null, size = 20.dp, tint = PrismColors.White)
        }
    }

    /** A live screen, full width on black, decoded on this phone. */
    @Composable
    private fun LiveScreen(client: WatchClient, ended: (String) -> Unit) {
        var aspect by remember { mutableFloatStateOf(16f / 9) }
        LaunchedEffect(Unit) { window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            AndroidView(factory = { ctx ->
                SurfaceView(ctx).apply {
                    var decoder: LiveDecoder? = null
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(h: SurfaceHolder) {
                            decoder = LiveDecoder(client.live(), h.surface, { w, hgt -> post { aspect = w.toFloat() / hgt } },
                                { reason -> post { ended(reason) } }).also { it.start() }
                        }
                        override fun surfaceChanged(h: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                        override fun surfaceDestroyed(h: SurfaceHolder) { decoder?.stop(); decoder = null }
                    })
                }
            }, modifier = Modifier.fillMaxWidth().aspectRatio(aspect.coerceIn(0.3f, 3f)))
            Row(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(PrismSpace.l), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                GlassIconButton(R.drawable.ic_close, "Stop watching", { finish() }, tint = Color.White)
                dev.nostafobic.prism.design.LiveBadge()
            }
        }
    }

    private suspend fun loadThumb(url: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            (URL(url).openConnection() as HttpsURLConnection).run {
                connectTimeout = 6000; readTimeout = 8000
                try { if (responseCode == 200) inputStream.use { BitmapFactory.decodeStream(it) } else null } finally { disconnect() }
            }
        }.getOrNull()
    }

    companion object {
        private const val LINK = "link"
        fun open(context: Context, link: String? = null) {
            context.startActivity(Intent(context, WatchActivity::class.java).putExtra(LINK, link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
