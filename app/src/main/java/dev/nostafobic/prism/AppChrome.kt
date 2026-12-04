package dev.nostafobic.prism

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nostafobic.prism.cloud.Cloud
import dev.nostafobic.prism.cloud.CloudProfile
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.GlassDivider
import dev.nostafobic.prism.design.GlassSegmented
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.GlassTab
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismMotion
import dev.nostafobic.prism.design.PrismRadius
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.PrismTheme
import dev.nostafobic.prism.design.SectionTitle
import dev.nostafobic.prism.design.ToastState
import dev.nostafobic.prism.design.ToggleRow
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.prismClickable
import dev.nostafobic.prism.design.liquidPress
import dev.nostafobic.prism.design.rememberGlassQuality
import dev.nostafobic.prism.ui.shell.Destination
import dev.nostafobic.prism.ui.shell.LocalTitleCollapse
import dev.nostafobic.prism.ui.shell.PrismScaffold
import dev.nostafobic.prism.ui.shell.Side
import dev.nostafobic.prism.ui.shell.TitleCollapse
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Which tab each side was last left on, as "side:route|side:route". */
private fun recall(memory: String, side: Side): Destination? =
    memory.split('|').firstNotNullOfOrNull { entry -> entry.split(':').takeIf { it.size == 2 && it[0] == side.key }?.get(1) }
        ?.let(Destination::fromRoute)?.takeIf { it.side == side }

private fun memorize(memory: String, page: Destination): String =
    (memory.split('|').filter { it.isNotBlank() && !it.startsWith(page.side.key + ":") } + "${page.side.key}:${page.route}").joinToString("|")

@Composable
internal fun PrismApp(store: GrabStore, incoming: Incoming, requestNotifications: () -> Unit, start: Destination = Destination.Start) {
    val context = LocalContext.current
    val prefs by store.settings.collectAsState()
    // Only the active count is read here (for the Queue badge). Collecting the whole list at the root would
    // recompose the app frame and whatever screen is open on every progress update.
    val active by remember(store) { store.downloads.map { jobs -> jobs.count { it.state.active } }.distinctUntilChanged() }
        .collectAsState(store.downloads.value.count { it.state.active })
    var route by rememberSaveable { mutableStateOf(start.route) }
    var memory by rememberSaveable { mutableStateOf("") }
    var link by rememberSaveable { mutableStateOf("") }
    var focus by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var switching by rememberSaveable { mutableStateOf(false) }
    var you by rememberSaveable { mutableStateOf(false) }
    var tour by rememberSaveable { mutableStateOf(false) }
    val toast = remember { ToastState() }
    val collapse = remember { TitleCollapse() }
    val cloud = remember { Cloud.get(context) }
    val profile by cloud.profile.collectAsState()
    val page = Destination.fromRoute(route)
    val side = page.side
    fun go(to: Destination) {
        if (to == page) return
        memory = memorize(memory, to)
        collapse.progress = 0f
        route = to.route
    }
    fun turn(to: Side) { switching = false; if (to != side) go(recall(memory, to) ?: to.home) }

    LaunchedEffect(incoming.event) {
        if (incoming.hub) go(Destination.Hub)
        if (incoming.cloud) go(Destination.Cloud)
        if (incoming.queue) go(Destination.Queue)
        if (incoming.queue && incoming.job != null) focus = incoming.job to incoming.event
        // A friend's broadcast link opens the in-app viewer (N-44); any other link goes to Download.
        incoming.link?.let { shared ->
            if (dev.nostafobic.prism.watch.WatchLink.parse(shared) != null) dev.nostafobic.prism.watch.WatchActivity.open(context, shared)
            else { link = shared; go(Destination.Download) }
        }
        incoming.clipboard?.let { copied ->
            if (dev.nostafobic.prism.watch.WatchLink.parse(copied) != null) {
                toast.show("Copied a PRISM broadcast link", "Watch") { dev.nostafobic.prism.watch.WatchActivity.open(context, copied) }
                return@LaunchedEffect
            }
            val host = runCatching { java.net.URI(copied).host?.removePrefix("www.") }.getOrNull() ?: "a site"
            toast.show("Copied link from $host", "Download") { link = copied; go(Destination.Download) }
        }
    }
    // Back: a side's own tabs first, then back to the Media side, then out of PRISM.
    BackHandler(page != side.home || side != Side.Media) { if (page != side.home) go(side.home) else turn(Side.Media) }
    LaunchedEffect(route) { FrameStats.section(route) }
    val play: (Uri, String) -> Unit = { uri, name -> PlayerActivity.open(context, listOf(uri), listOf(name)) }

    PrismTheme(spectrum = prefs.rgb, glass = GlassStyle(prefs.glassIntensity, rememberGlassQuality(prefs.liveBlur)), dark = prefs.dark) {
        dev.nostafobic.prism.design.PrismSystemBars()
        val tabs = remember(side, active) { side.tabs.map { GlassTab(it.route, it.label, it.icon, if (it == Destination.Queue) active else 0) } }
        Box(Modifier.fillMaxSize()) {
            PrismScaffold(
                side = side,
                selected = page,
                tabs = tabs,
                onSelect = { go(Destination.fromRoute(it)) },
                toast = toast,
                collapse = collapse,
                // Tap the logo: the next side. Hold it: all sides (beta11).
                topStart = { SideButton(side, page, next = { turn(Side.entries[(side.ordinal + 1) % Side.entries.size]) }, menu = { switching = true }) },
                // The Telegram account belongs to the Cloud side; elsewhere a small round button opens the app's settings.
                topEnd = { if (side == Side.Cloud) ProfileButton(profile) { you = true } else YouButton(profile) { you = true } },
            ) { current ->
                when (current) {
                    Destination.Download -> DownloadScreen(link, { link = it }, prefs, requestNotifications) { go(Destination.Queue) }
                    Destination.Queue -> {
                        val queue by store.downloads.collectAsState()
                        QueueScreen(queue, store, requestNotifications, play, focus)
                    }
                    Destination.Library -> LibraryScreen(prefs) { items, index -> PlayerActivity.open(context, items.map { it.uri }, items.map { it.name }, index) }
                    Destination.MediaSettings -> MediaSettingsScreen(store, prefs)
                    Destination.Hub, Destination.HubShare, Destination.HubClipboard, Destination.HubDevices, Destination.HubSettings ->
                        HubScreen(store, prefs, current, ::go, requestNotifications)
                    Destination.Cloud, Destination.CloudSearch, Destination.CloudBackup, Destination.CloudSettings ->
                        CloudScreen(prefs, current, ::go)
                    Destination.Files, Destination.FilesSearch, Destination.FilesClean, Destination.FilesApps, Destination.FilesSettings ->
                        FilesScreen(store, prefs, current, ::go)
                }
            }
            SideSwitcher(switching, side, { switching = false }, ::turn)
            // First run: show once how turning sides works.
            if (!prefs.sideHint && prefs.toured) SideHint { store.setPreferences { it.copy(sideHint = true) } }
        }
        if (you) YouSheet(store, prefs, profile, { you = false },
            cloudSettings = { you = false; go(Destination.CloudSettings) },
            connect = { you = false; go(Destination.Cloud) },
            showTour = { you = false; tour = true })
        if (tour) WelcomeTour { tour = false }
    }
}

// -------------------------------------------------------------------------------------------------
// Top bar
// -------------------------------------------------------------------------------------------------

/**
 * The side button (beta11): only the PRISM logo is tappable. A tap turns to the next side; holding it shows every
 * side. Next to it, the side's name, which hands over to the page's name as its title scrolls away.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SideButton(side: Side, page: Destination, next: () -> Unit, menu: () -> Unit) {
    val collapse = LocalTitleCollapse.current
    val view = androidx.compose.ui.platform.LocalView.current
    val tile = RoundedCornerShape(34.dp * dev.nostafobic.prism.design.PrismMark.CORNER)
    val source = remember { MutableInteractionSource() }
    Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s + 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).liquidPress(source, 0.88f).combinedClickable(
                interactionSource = source, indication = remember { dev.nostafobic.prism.design.ShapedPressIndication(tile) },
                onClickLabel = "Next side", onLongClickLabel = "All sides",
                onLongClick = { dev.nostafobic.prism.design.PrismHaptics.select(view); menu() },
                onClick = { dev.nostafobic.prism.design.PrismHaptics.select(view); next() },
            ).semantics { contentDescription = "PRISM, ${side.title} side. Tap for the next side, hold for all sides." },
            contentAlignment = Alignment.Center,
        ) { PrismLogo(Modifier.size(34.dp)) }
        Box(contentAlignment = Alignment.CenterStart) {
            Column(Modifier.graphicsLayer {
                val p = collapse.progress
                alpha = 1f - p; translationY = -8.dp.toPx() * p
            }) {
                PrismWordmark(fontSize = 11.sp, color = PrismColors.Muted)
                PrismText(side.title, style = Prism.type.headline, maxLines = 1)
            }
            PrismText(page.label, style = Prism.type.headline, maxLines = 1, modifier = Modifier.graphicsLayer {
                val p = collapse.progress
                alpha = p; translationY = 8.dp.toPx() * (1f - p)
            })
        }
    }
}

/** A small round button on the Media, Hub and Files sides: the account photo if signed in, a plain icon otherwise. */
@Composable
private fun YouButton(profile: CloudProfile?, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).prismClickable(label = "App settings", depth = 0.9f, shape = CircleShape, onClick = onClick)
        .glass(CircleShape, Prism.glass), contentAlignment = Alignment.Center) {
        if (profile != null) Avatar(profile, 38.dp) else PrismIcon(R.drawable.ic_person, null, size = 20.dp, tint = PrismColors.Muted)
    }
}

/** Shown once, after the tour: how turning sides works, pointing at the logo. */
@Composable
private fun SideHint(done: () -> Unit) {
    val arrive = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(500); arrive.animateTo(1f, tween(260)) }
    val pulse by androidx.compose.animation.core.rememberInfiniteTransition(label = "Hint").animateFloat(1f, 1.18f,
        androidx.compose.animation.core.infiniteRepeatable(tween(700), androidx.compose.animation.core.RepeatMode.Reverse), label = "Pulse")
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = arrive.value }.background(Color.Black.copy(alpha = 0.45f))
        .clickable(remember { MutableInteractionSource() }, null, onClick = done)) {
        Box(Modifier.statusBarsPadding().padding(start = PrismSpace.l, top = PrismSpace.s).size(48.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }
            .background(PrismColors.Surface, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { PrismLogo(Modifier.size(34.dp)) }
        Column(
            Modifier.statusBarsPadding().padding(start = PrismSpace.l, end = PrismSpace.l, top = 72.dp).widthIn(max = 360.dp)
                .glass(RoundedCornerShape(PrismRadius.card), Prism.glass).padding(PrismSpace.l),
            verticalArrangement = Arrangement.spacedBy(PrismSpace.s),
        ) {
            PrismText("Turn PRISM's sides", style = Prism.type.headline)
            Note("Tap the PRISM logo to go to the next side: Media, Hub, Cloud, Files. Hold it to see all sides and jump straight to one.")
            GlassButton("Got it", done, kind = ButtonKind.Primary)
        }
    }
}

/** The Telegram account (photo and @username) where Settings used to be; "Sign in" when PRISM Cloud isn't connected. */
@Composable
private fun ProfileButton(profile: CloudProfile?, onClick: () -> Unit) {
    val pill = RoundedCornerShape(PrismRadius.control)
    Row(
        Modifier.heightIn(min = 44.dp).prismClickable(label = "Profile and app settings", depth = 0.94f, shape = pill, onClick = onClick)
            .glass(pill, Prism.glass).padding(start = 4.dp, end = PrismSpace.m, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(profile, 34.dp)
        PrismText(profile?.handle ?: "Sign in", style = Prism.type.label, maxLines = 1, modifier = Modifier.widthIn(max = 128.dp))
    }
}

/** The account photo, its initials, or a person icon. */
@Composable
internal fun Avatar(profile: CloudProfile?, size: Dp) {
    val photo = profile?.photo
    Box(Modifier.size(size).clip(CircleShape).background(if (photo == null && profile != null) PrismColors.Accent else PrismColors.Well),
        contentAlignment = Alignment.Center) {
        when {
            photo != null -> Image(remember(photo) { photo.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            profile != null -> PrismText(profile.name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifBlank { "?" },
                style = Prism.type.label, color = PrismColors.OnAccent)
            else -> PrismIcon(R.drawable.ic_person, null, size = size * 0.5f, tint = PrismColors.Muted)
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Sides
// -------------------------------------------------------------------------------------------------

/** PRISM's sides, dropped down from the top bar. Picking one turns the pages to it. */
@Composable
private fun SideSwitcher(open: Boolean, current: Side, dismiss: () -> Unit, pick: (Side) -> Unit) {
    BackHandler(open, dismiss)
    AnimatedVisibility(open, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))
            .clickable(remember { MutableInteractionSource() }, null, onClick = dismiss))
    }
    AnimatedVisibility(
        open,
        enter = fadeIn(tween(160)) + slideInVertically(tween(200)) { -it / 12 },
        exit = fadeOut(tween(130)) + slideOutVertically(tween(150)) { -it / 16 },
    ) {
        Column(
            Modifier.statusBarsPadding().padding(PrismSpace.l).widthIn(max = 560.dp).fillMaxWidth()
                .glass(RoundedCornerShape(PrismRadius.sheet), Prism.glass).padding(PrismSpace.l),
            verticalArrangement = Arrangement.spacedBy(PrismSpace.m),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                PrismLogo(Modifier.size(28.dp))
                PrismText("Sides of PRISM", style = Prism.type.title, modifier = Modifier.weight(1f))
            }
            Side.entries.chunked(2).forEachIndexed { row, pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                    pair.forEachIndexed { column, side -> SideCard(side, side == current, row * 2 + column, Modifier.weight(1f)) { pick(side) } }
                }
            }
        }
    }
}

@Composable
private fun SideCard(side: Side, current: Boolean, order: Int, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PrismRadius.tile)
    // Every card, the first included, fades and rises a little, one shortly after another (beta11: simple).
    val arrive = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(60L + 35L * order); arrive.animateTo(1f, tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    Column(
        modifier.graphicsLayer {
            val t = arrive.value
            alpha = t.coerceIn(0f, 1f); translationY = (1f - t) * 10.dp.toPx()
        }.heightIn(min = 118.dp)
            .prismClickable(label = "${side.title}: ${side.tagline}", depth = PrismMotion.PressDepthLarge, shape = shape, onClick = onClick)
            .clip(shape).background(if (current) PrismColors.Accent else PrismColors.Well, shape).padding(PrismSpace.l)
            .semantics { contentDescription = side.title + if (current) ", current side" else "" },
        verticalArrangement = Arrangement.spacedBy(PrismSpace.s),
    ) {
        val ink = if (current) PrismColors.OnAccent else PrismColors.White
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (current) PrismColors.OnAccent.copy(alpha = 0.14f) else PrismColors.Surface),
            contentAlignment = Alignment.Center) { PrismIcon(side.icon, null, size = 20.dp, tint = ink) }
        PrismText(side.title, style = Prism.type.headline, color = ink)
        PrismText(side.tagline, style = Prism.type.caption, color = if (current) PrismColors.OnAccent.copy(alpha = 0.72f) else PrismColors.Muted)
    }
}

// -------------------------------------------------------------------------------------------------
// Profile and app settings
// -------------------------------------------------------------------------------------------------

/** You: the Telegram account, and the settings that belong to all of PRISM (look, privacy, about). */
@Composable
private fun YouSheet(store: GrabStore, prefs: Preferences, profile: CloudProfile?, dismiss: () -> Unit,
    cloudSettings: () -> Unit, connect: () -> Unit, showTour: () -> Unit) {
    var privacy by remember { mutableStateOf(false) }
    var smoothness by remember { mutableStateOf(false) }
    GlassDialog(dismiss, "You", actions = { GlassButton("Done", dismiss, kind = ButtonKind.Primary) }) {
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Avatar(profile, 56.dp)
            Column(Modifier.weight(1f)) {
                PrismText(profile?.name?.ifBlank { null } ?: if (profile == null) "Not signed in" else "Telegram account", style = Prism.type.headline)
                Note(when {
                    profile == null -> "Connect your Telegram to use PRISM Cloud."
                    profile.username.isNotBlank() -> "@${profile.username} · PRISM Cloud"
                    else -> "PRISM Cloud"
                })
            }
        }
        if (profile == null) GlassButton("Connect Telegram", connect, Modifier.fillMaxWidth(), icon = R.drawable.ic_cloud, kind = ButtonKind.Primary)
        else GlassButton("Account and cloud settings", cloudSettings, Modifier.fillMaxWidth(), icon = R.drawable.ic_settings)
        GlassDivider()
        SectionTitle("Appearance")
        GlassSegmented(listOf("system" to "System", "light" to "Light", "dark" to "Dark"), prefs.theme,
            { value -> store.setPreferences { it.copy(theme = value) } }, Modifier.fillMaxWidth())
        Note("System follows your phone's dark mode. Video itself always plays on black.")
        ToggleRow("Spectrum light", "Colour in effects and the dark theme's background.", prefs.rgb, { value -> store.setPreferences { it.copy(rgb = value) } })
        GlassDivider()
        // App lock (beta11): turning it on asks once, so nobody locks themselves out.
        val lockContext = androidx.compose.ui.platform.LocalContext.current
        var lockOn by remember { mutableStateOf(AppLock.enabled(lockContext)) }
        val secure = remember { lockContext.getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure == true }
        ToggleRow("App lock", if (secure) "Ask for your fingerprint, face or screen lock when PRISM opens." else "Set a screen lock in Android's settings first.",
            lockOn, { on ->
                if (!on) { AppLock.set(lockContext, false); lockOn = false }
                else if (secure) dev.nostafobic.prism.cloud.SafeLock.confirm(lockContext) { ok, _ -> if (ok) { AppLock.set(lockContext, true); lockOn = true } }
            })
        GlassDivider()
        SectionTitle("PRISM", "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            GlassButton("Tour", showTour, icon = R.drawable.ic_sides)
            GlassButton("Privacy", { privacy = true }, icon = R.drawable.ic_shield)
            GlassButton("Smoothness", { smoothness = true }, kind = ButtonKind.Quiet)
        }
        Note("By nostafobic-dev (AKA ISeeBlueZz). Free software under the GNU GPL v3.0.")
        // The last unexpected error, so a bug report can include it (stays on this phone until copied).
        val context = androidx.compose.ui.platform.LocalContext.current
        var report by remember { mutableStateOf(CrashLog.read(context)) }
        report?.let { text ->
            GlassDivider()
            SectionTitle("Last error report", text.lineSequence().drop(1).firstOrNull().orEmpty())
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                dev.nostafobic.prism.design.CopyButton(text, label = "Copy report")
                GlassButton("Clear", { CrashLog.clear(context); report = null }, kind = ButtonKind.Quiet)
            }
        }
        if (PrismLog.available) BetaLogPanel()
    }
    if (privacy) PrivacyDialog { privacy = false }
    if (smoothness) GlassDialog({ smoothness = false }, "Smoothness", actions = { GlassButton("Done", { smoothness = false }, kind = ButtonKind.Primary) }) {
        SmoothnessPanel()
    }
}

/**
 * The beta log's controls (beta15, test builds only): keep it on or off, share it as one file (with Android's log of
 * PRISM and Telegram's library warnings), copy its newest part, or clear it.
 */
@Composable
internal fun BetaLogPanel() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val toast = dev.nostafobic.prism.design.LocalToast.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var on by remember { mutableStateOf(PrismLog.enabled) }
    var size by remember { mutableStateOf(PrismLog.size()) }
    var busy by remember { mutableStateOf(false) }
    GlassDivider()
    SectionTitle("Beta log", "Test builds only · ${android.text.format.Formatter.formatShortFileSize(context, size)} on this phone")
    ToggleRow("Keep a detailed log", "What PRISM does and every error, to send with a bug report. Never codes, passwords, keys, phone numbers or file names.",
        on, { value -> PrismLog.setEnabled(context, value); on = value })
    Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        GlassButton(if (busy) "Preparing…" else "Share log", {
            busy = true
            scope.launch {
                val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { PrismLog.export(context) }.getOrNull() }
                busy = false
                size = PrismLog.size()
                if (file == null) { toast.show("The log couldn't be prepared."); return@launch }
                val uri = GrabFiles.uriFor(context, file)
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"; putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    putExtra(android.content.Intent.EXTRA_SUBJECT, "PRISM beta log")
                    clipData = android.content.ClipData.newRawUri("PRISM beta log", uri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching { context.startActivity(android.content.Intent.createChooser(send, "Share the beta log").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }, icon = R.drawable.ic_share, enabled = !busy)
        GlassButton("Copy", {
            scope.launch {
                val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { PrismLog.tail(100_000) }
                context.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("PRISM beta log", text))
                toast.show(if (text.isEmpty()) "The log is empty" else "Copied the newest part of the log")
            }
        }, kind = ButtonKind.Quiet)
        GlassButton("Clear", { PrismLog.clear(); size = 0; toast.show("Log cleared") }, kind = ButtonKind.Quiet)
    }
}
