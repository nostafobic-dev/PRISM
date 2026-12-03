package dev.nostafobic.prism

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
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
                topStart = { SideButton(side, page) { switching = true } },
                topEnd = { ProfileButton(profile) { you = true } },
            ) { current ->
                when (current) {
                    Destination.Download -> DownloadScreen(link, { link = it }, prefs, requestNotifications) { go(Destination.Queue) }
                    Destination.Queue -> {
                        val queue by store.downloads.collectAsState()
                        QueueScreen(queue, store, requestNotifications, play, focus)
                    }
                    Destination.Library -> LibraryScreen(prefs) { items, index -> PlayerActivity.open(context, items.map { it.uri }, items.map { it.name }, index) }
                    Destination.MediaSettings -> MediaSettingsScreen(store, prefs)
                    Destination.Hub, Destination.HubShare, Destination.HubNearby, Destination.HubDevices, Destination.HubSettings ->
                        HubScreen(store, prefs, current, ::go, requestNotifications)
                    Destination.Cloud, Destination.CloudSearch, Destination.CloudBackup, Destination.CloudSettings ->
                        CloudScreen(prefs, current, ::go)
                    Destination.Files, Destination.FilesSearch, Destination.FilesClean, Destination.FilesApps, Destination.FilesSettings ->
                        FilesScreen(store, prefs, current, ::go)
                }
            }
            SideSwitcher(switching, side, { switching = false }, ::turn)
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
 * The side button: the PRISM mark with the side's name, which hands over to the page's name as its title scrolls
 * away. Tapping it shows PRISM's sides.
 */
@Composable
private fun SideButton(side: Side, page: Destination, onClick: () -> Unit) {
    val collapse = LocalTitleCollapse.current
    val pill = RoundedCornerShape(PrismRadius.control)
    Row(
        Modifier.heightIn(min = 48.dp).clip(pill)
            .prismClickable(label = "Sides of PRISM. Now: ${side.title}", depth = PrismMotion.PressDepthLarge, shape = pill, onClick = onClick)
            .padding(end = PrismSpace.s),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.s + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PrismLogo(Modifier.size(34.dp))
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
        PrismIcon(R.drawable.ic_expand, null, size = 16.dp, tint = PrismColors.Muted)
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
        enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = 420f)) { -it / 3 } + fadeIn(tween(140)) +
            scaleIn(spring(dampingRatio = 0.8f, stiffness = 420f), initialScale = 0.96f),
        exit = slideOutVertically(tween(160)) { -it / 4 } + fadeOut(tween(120)) + scaleOut(tween(160), targetScale = 0.97f),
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
    // Cards arrive one after another, like the faces of the prism coming round.
    val arrive = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(40L * order); arrive.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 380f)) }
    Column(
        modifier.graphicsLayer {
            val t = arrive.value
            alpha = t.coerceIn(0f, 1f); translationY = (1f - t) * 22.dp.toPx(); rotationX = (1f - t) * 24f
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
    }
    if (privacy) PrivacyDialog { privacy = false }
    if (smoothness) GlassDialog({ smoothness = false }, "Smoothness", actions = { GlassButton("Done", { smoothness = false }, kind = ButtonKind.Primary) }) {
        SmoothnessPanel()
    }
}
