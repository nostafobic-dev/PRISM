package dev.nostafobic.qefto

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.onClick
import androidx.compose.foundation.indication
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nostafobic.qefto.cloud.CloudProblem
import dev.nostafobic.qefto.cloud.CloudProfile
import dev.nostafobic.qefto.cloud.onForeground
import dev.nostafobic.qefto.cloud.reconnect
import dev.nostafobic.qefto.design.tipAnchor
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.GlassDivider
import dev.nostafobic.qefto.design.GlassSegmented
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.GlassTab
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.ErrorNote
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.accountRing
import dev.nostafobic.qefto.design.blockTouches
import dev.nostafobic.qefto.design.swipeShown
import dev.nostafobic.qefto.design.swipeToSwitch
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.QeftoTheme
import dev.nostafobic.qefto.cloud.CloudPhase
import dev.nostafobic.qefto.design.sectionSurface
import dev.nostafobic.qefto.design.SectionLabel
import dev.nostafobic.qefto.design.SectionCard
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.ToggleRow
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.chromeTint
import dev.nostafobic.qefto.design.buttonClickable
import dev.nostafobic.qefto.design.buttonFeedback
import dev.nostafobic.qefto.design.drawSideGlyph
import dev.nostafobic.qefto.design.watchTouches
import dev.nostafobic.qefto.design.flyTarget
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.rememberGlassQuality
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.LocalTitleCollapse
import dev.nostafobic.qefto.ui.shell.QeftoScaffold
import dev.nostafobic.qefto.ui.shell.Side
import dev.nostafobic.qefto.ui.shell.TitleCollapse
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Which tab each side was last left on, as "side:route|side:route". N-367: never Settings, which an older build could have saved. */
internal fun recall(memory: String, side: Side): Destination? =
    memory.split('|').firstNotNullOfOrNull { entry -> entry.split(':').takeIf { it.size == 2 && it[0] == side.key }?.get(1) }
        ?.let(Destination::fromRoute)?.takeIf { it.side == side && it.tab }

private fun memorize(memory: String, page: Destination): String =
    (memory.split('|').filter { it.isNotBlank() && !it.startsWith(page.side.key + ":") } + "${page.side.key}:${page.route}").joinToString("|")

@Composable
internal fun QeftoApp(store: GrabStore, incoming: Incoming, requestNotifications: () -> Unit, start: Destination = Destination.Start) {
    val context = LocalContext.current
    val prefs by store.settings.collectAsState()
    // Only the active count is read here (for the Queue badge). Collecting the whole list at the root would
    // recompose the app frame and whatever screen is open on every progress update.
    val active by remember(store) { store.downloads.map { jobs -> jobs.count { it.state.active } }.distinctUntilChanged() }
        .collectAsState(store.downloads.value.count { it.state.active })
    // beta89 (owner chose "reopen where you left"): QEFTO opens on the side and tab it was last on, unless that was
    // more than a few hours ago (LastPlace).
    var route by rememberSaveable { mutableStateOf(if (start == Destination.Start) LastPlace.restore(context) ?: start.route else start.route) }
    LaunchedEffect(route) { LastPlace.save(context, route) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val watch = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) LastPlace.save(context, route)
        }
        lifecycle.lifecycle.addObserver(watch)
        onDispose { lifecycle.lifecycle.removeObserver(watch) }
    }
    // beta79 (owner chose "new photos at once"): while QEFTO is open, photos that reach the cloud (from this phone or
    // another) are sorted into the cloud's albums within seconds, whatever screen is showing. Nothing runs collecting
    // until the cloud changes.
    // rc33 (N-305 Part B): the albums are the account on screen's; after a switch they're sorted again from its cloud
    // once it's open.
    remember { dev.nostafobic.qefto.cloud.CloudAccounts.load(context) }
    val shownAccount by dev.nostafobic.qefto.cloud.CloudAccounts.shown.collectAsState()
    val firstAccount = remember { shownAccount }
    LaunchedEffect(shownAccount) {
        val cloud = dev.nostafobic.qefto.cloud.Cloud.of(context, shownAccount)
        val albums = dev.nostafobic.qefto.photos.PhotoAlbums
        var switched = shownAccount != firstAccount
        cloud.version.collect {
            if (albums.isOn(context, dev.nostafobic.qefto.photos.PhotoAlbums.Side.Cloud) && albums.cloudOpen(cloud)) {
                if (switched) { switched = false; albums.sortAgain(context, dev.nostafobic.qefto.photos.PhotoAlbums.Side.Cloud) { albums.cloudItems(cloud) } }
                else albums.refresh(context, dev.nostafobic.qefto.photos.PhotoAlbums.Side.Cloud) { albums.cloudItems(cloud) }
            }
        }
    }
    var memory by rememberSaveable { mutableStateOf("") }
    var link by rememberSaveable { mutableStateOf("") }
    var focus by remember { mutableStateOf<Pair<String, Long>?>(null) }
    // The sides menu (beta22.1: a live logo, see SidesMenu.kt).
    val sides = remember { SidesMenuState() }
    // A side picked in the sides menu: the menu already showed the light travelling, so the top bar's logo just takes it.
    val quiet = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    var you by rememberSaveable { mutableStateOf(false) }
    // 2.1.0 rc3 list part 6 (item 13): a theme picked in You grows out of its card (ThemeGrow.kt).
    val themeGrow = remember { ThemeGrow() }
    var tour by rememberSaveable { mutableStateOf(false) }
    val toast = remember { ToastState() }
    val collapse = remember { TitleCollapse() }
    // rc33: the account on screen's (a swipe on its photo puts another on screen).
    val cloud = rememberShownCloud()
    val accounts = rememberAccounts()
    // beta59: sending and receiving save into Received and notify a joined phone of files sent to it.
    remember { Sharing.attach(context) }
    val profile by cloud.profile.collectAsState()
    // beta28: a red mark on the account photo when the session ended or Telegram can't be reached.
    val problem by cloud.problem.collectAsState()
    // beta51: back on screen, a cloud link that isn't connected tries again at once (not at TDLib's next try).
    androidx.lifecycle.compose.LifecycleResumeEffect(cloud) {
        cloud.onForeground()
        onPauseOrDispose { }
    }
    // rc33: the same Telegram account signed in twice: the later one is signed out again, and this says why.
    LaunchedEffect(Unit) {
        dev.nostafobic.qefto.cloud.CloudAccounts.duplicates.collect { handle -> toast.show("$handle is already on this phone", error = true) }
    }
    // 2.0.1 (owner, item 6): the copies' 10-minute timer couldn't run in the background, so they were cleared as QEFTO started.
    val clearedCopies by dev.nostafobic.qefto.cloud.CopiesAutoClear.notice.collectAsState()
    LaunchedEffect(clearedCopies) {
        val freed = clearedCopies ?: return@LaunchedEffect
        kotlinx.coroutines.delay(1_200)
        toast.show("Qefto was stopped in the background, so it cleared its downloaded copies as it started again" +
            if (freed >= 1L shl 20) " · " + android.text.format.Formatter.formatShortFileSize(context, freed) else "")
        dev.nostafobic.qefto.cloud.CopiesAutoClear.noticed(context)
    }
    val page = Destination.fromRoute(route)
    val side = page.side
    // rc8 (owner): red dots on the tabs where something waits for an answer. What feeds them, and the tab on screen
    // counting as seen (TabDots.kt). 2.0.1 part 2 (item 11): running work no longer lights them; the progress mark does.
    LaunchedEffect(store) {
        launch { Sharing.incoming.collect(DotSources::incoming) }
        launch { Sharing.broadcast.collect(DotSources::broadcast) }
    }
    Looking(page.route)
    val lit by remember { TabDots.dots.map { book -> Destination.entries.filter { book.dot(it.route) }.toSet() }.distinctUntilChanged() }
        .collectAsState(emptySet())
    // 2.0.1 part 2 (owner, item 3): every job someone waits on, on every side, in one mark (JobsMark.kt).
    val jobs by remember(store) { Jobs.all(context, store.downloads) }.collectAsState(emptyList())
    // 2.1.0 rc3 list, item 17: the hub's transfers are on the hub mark only (Jobs.kt markedJobs).
    val marked = remember(jobs) { markedJobs(jobs) }
    val jobsUi = remember { JobsUi() }
    val hubUi = remember { HubMarkUi() }
    // N-367: Settings is a page over the side's tabs: [under] is the tab it's over (lit in the bar, and where Back goes).
    val under = if (page.tab) page else recall(memory, side) ?: side.home
    var section by rememberSaveable { mutableStateOf(side) }
    fun go(to: Destination) {
        if (!to.tab) section = to.side
        if (to == page) return
        if (page.tab) memory = memorize(memory, page)
        if (to.tab) memory = memorize(memory, to)
        collapse.progress = 0f
        route = to.route
    }
    fun turn(to: Side) { if (to != side) go(recall(memory, to) ?: to.home) }

    LaunchedEffect(incoming.event) {
        if (incoming.hub) go(Destination.Hub)
        if (incoming.cloud) go(Destination.Cloud)
        incoming.share?.let { view -> ShareNav.receive.value = view == "receive"; go(Destination.HubShare) }
        if (incoming.queue) go(Destination.Queue)
        if (incoming.queue && incoming.job != null) focus = incoming.job to incoming.event
        // beta69: broadcast links are gone (watching needs a connection to the hub); an old one leads to Broadcast › Watch.
        incoming.link?.let { shared ->
            if (oldBroadcastLink(shared)) { go(Destination.HubBroadcast); toast.show("Broadcasts now play on connected devices only. Connect to the hub, then open Watch.") }
            else { link = shared; go(Destination.Download) }
        }
        incoming.clipboard?.let { copied ->
            if (oldBroadcastLink(copied)) return@LaunchedEffect
            val host = runCatching { java.net.URI(copied).host?.removePrefix("www.") }.getOrNull() ?: "a site"
            toast.show("Copied link from $host", "Download") { link = copied; go(Destination.Download) }
        }
    }
    // Back: a side's own tabs first, then back to the Media side, then out of QEFTO.
    BackHandler(page != side.home || side != Side.Media) { if (!page.tab) go(under) else if (page != side.home) go(side.home) else turn(Side.Media) }
    LaunchedEffect(route) { FrameStats.section(route) }
    val play: (Uri, String) -> Unit = { uri, name -> PlayerActivity.open(context, listOf(uri), listOf(name)) }

    // beta21: something playing outside the player shows in the mini player above the tab bar (never a Safe file).
    val playing by PlaybackService.active.collectAsState()
    val safePlaying by PlaybackService.secure.collectAsState()
    // beta26: QEFTO's own picture viewer, opened from any page.
    val viewer = remember { ImageViewerState() }
    // beta27: icons that fly to where an action's result went.
    val fly = remember { dev.nostafobic.qefto.design.FlyFx() }
    // 2.0.1 part 5 (the owner's item 12): tips (Tips.kt). One is considered per run of QEFTO: none on the first launch,
    // the backup tip on the second, then at most one a day, once QEFTO has been open a few seconds and nothing else is
    // asking for attention (You, the tour, the side hint, the picture viewer, something playing).
    val tipsOn by remember { Tips.on(context) }.collectAsState()
    var tip by remember { mutableStateOf<Tip?>(null) }
    var tipWords by remember { mutableStateOf("") }
    // 2.0.1 part 5b (the owner's tip designs): the spots tips point at, the spotlight walk (a side's first visit, or
    // Guide's spot) and the floating tip on screen. One tip of any kind at a time; a launch with a walk or a floating
    // tip gets no tip card too.
    val tipAnchors = remember { dev.nostafobic.qefto.design.TipAnchors() }
    var tipWalk by remember { mutableStateOf<TipWalk?>(null) }
    var pageTip by remember { mutableStateOf<PageTip?>(null) }
    var autoTipped by remember { mutableStateOf(false) }
    val tipsSeen by remember { Tips.seen(context) }.collectAsState()
    // 2.1.0 (owner after rc13, the Media walk's Queue tip over the sides menu): something over the app. A tip doesn't
    // start, or waits out of sight, while the sides menu (until it's fully gone), a pop-up, the hub's or the jobs' window,
    // the theme grow, You, the tour or the picture viewer is up.
    fun tipCovered() = you || tour || viewer.open || sides.open || sides.visible || jobsUi.open || hubUi.open ||
        themeGrow.running || dev.nostafobic.qefto.design.SheetStack.showing
    // 2.1.0 (370, N-369): nor while the keyboard is up (a stray tap in the link box), which would cover a tip over the tabs.
    val typing = rememberKeyboardUp()
    fun tipQuiet() = tipsOn == true && !tipCovered() && !typing.value && !playing && prefs.toured && prefs.sideHint
    LaunchedEffect(Unit) {
        if (!Tips.considerOnce()) return@LaunchedEffect
        val launch = Tips.launched(context)
        if (launch < 2) return@LaunchedEffect
        kotlinx.coroutines.delay(Tips.DELAY_MS)
        androidx.compose.runtime.snapshotFlow { tipQuiet() && tipWalk == null && pageTip == null }.first { it }
        if (autoTipped) return@LaunchedEffect
        val facts = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Tips.facts(context, store) }
        val book = Tips.book(context)
        val chosen = Tips.choose(Tips.all, facts, book, launch, System.currentTimeMillis()) ?: return@LaunchedEffect
        Tips.shown(context, chosen)
        tipWords = Tips.words(chosen, book)
        tip = chosen
    }
    // Left alone, a tip goes after a while, as Later (it comes back another day in other words).
    LaunchedEffect(tip) { tip?.let { t -> kotlinx.coroutines.delay(25_000); if (t !in Tips.moments) Tips.later(context, t); tip = null } }
    LaunchedEffect(tipsOn) { if (tipsOn == false) { tip = null; tipWalk = null; pageTip = null } }
    // A side's first visit walks through it; a spot seen for the first time gets its floating tip. Each once, ever, and
    // only once the page has settled with the spot on screen.
    LaunchedEffect(side) {
        androidx.compose.runtime.snapshotFlow {
            if (!tipQuiet() || tip != null || tipWalk != null || pageTip != null) null else {
                val seen = tipsSeen.orEmpty()
                val steps = Tips.walks[side]
                val walkId = "${Tips.WALK}${side.name}"
                if (steps != null && walkId !in seen && tipAnchors.of(steps.first().anchor) != null) TipWalk(walkId, steps)
                else Tips.pages.firstOrNull { it.id !in seen && tipAnchors.of(it.step.anchor) != null }
            }
        }.collectLatest { next ->
            if (next == null) return@collectLatest
            kotlinx.coroutines.delay(1_200)
            // 2.1.0 (owner after rc13): what changed in the wait is asked again (the spot measured where it is now, the
            // app still quiet), not taken from before it.
            val spot = when (next) { is TipWalk -> next.steps.first().anchor; is PageTip -> next.step.anchor; else -> return@collectLatest }
            tipAnchors.refresh(spot)
            if (!tipQuiet() || tip != null || tipWalk != null || pageTip != null || tipAnchors.of(spot) == null) return@collectLatest
            autoTipped = true
            when (next) {
                is TipWalk -> { Tips.markSeen(context, next.id); tipWalk = next }
                is PageTip -> { Tips.markSeen(context, next.id); pageTip = next }
            }
        }
    }
    // A moment's tip (all set, heads up) once its moment comes, after the toast that usually comes with it.
    val saying by Tips.saying.collectAsState()
    LaunchedEffect(saying) {
        val t = saying ?: return@LaunchedEffect
        kotlinx.coroutines.delay(3_500)
        androidx.compose.runtime.snapshotFlow { tipQuiet() && tip == null && tipWalk == null }.first { it }
        Tips.markSeen(context, t.id)
        Tips.saying.value = null
        pageTip = null
        tipWords = t.text
        tip = t
    }
    // Tips about a tab retire once you've been there; the link tip once something downloads.
    LaunchedEffect(page) {
        when (page) {
            Destination.FilesApps -> Tips.used(context, "apps")
            Destination.HubShare -> Tips.used(context, "share")
            Destination.HubBroadcast -> Tips.used(context, "broadcast")
            Destination.FilesSearch -> Tips.used(context, "search")
            Destination.CloudSearch -> Tips.used(context, "cloudSearch")
            Destination.Library -> Tips.used(context, "library")
            else -> Unit
        }
    }
    LaunchedEffect(active) { if (active > 0) Tips.used(context, "link") }
    fun tipGuide(t: Tip) {
        Tips.used(context, t.id)
        tip = null
        if (t in Tips.moments) return
        when (val g = t.guide) {
            is TipGuide.Tab -> { if (g.clipboard) ShareNav.clipboard.value = true; go(g.to) }
            TipGuide.You -> you = true
            TipGuide.Here, null -> Unit
        }
        // 2.0.1 part 5b: once there, a spotlight rings the spot (its floating tip has said its piece then).
        t.spot?.let { spot ->
            Tips.pages.filter { it.step.anchor == spot.anchor }.forEach { Tips.markSeen(context, it.id) }
            pageTip = null
            tipWalk = TipWalk("guide:${t.id}", listOf(spot), patience = 2_500)
        }
    }
    val shownLook = dev.nostafobic.qefto.design.rememberLook(prefs.dark, prefs.dayLook, prefs.nightLook)
    QeftoTheme(glass = GlassStyle(prefs.glassIntensity, rememberGlassQuality(prefs.liveBlur)), look = shownLook) {
        androidx.compose.runtime.CompositionLocalProvider(LocalImageViewer provides viewer, dev.nostafobic.qefto.design.LocalFlyFx provides fly,
            dev.nostafobic.qefto.design.LocalTipAnchors provides tipAnchors) {
        dev.nostafobic.qefto.design.QeftoSystemBars()
        // beta87: the app icon's questions, and the icon following Day and Night when that's on.
        androidx.compose.runtime.CompositionLocalProvider(dev.nostafobic.qefto.design.LocalToast provides toast) {
            AppIconPrompts(shownLook.key, prefs.dayLook, prefs.nightLook)
        }
        val tabs = remember(side, active, lit) {
            side.tabs.map { GlassTab(it.route, it.label, it.icon, if (it == Destination.Queue) active else 0, dot = it in lit) }
        }
        Box(Modifier.fillMaxSize().watchTouches(fly)) {
            // rc11: the app blurs behind the sides menu (SidesMenu.kt).
            Box(Modifier.fillMaxSize().sidesFrame(sides, Qefto.glass.quality == dev.nostafobic.qefto.design.GlassQuality.Backdrop).themeGrowFrame(themeGrow)) {
            QeftoScaffold(
                side = side,
                selected = page,
                lit = under,
                tabs = tabs,
                onSelect = { go(Destination.fromRoute(it)) },
                toast = toast,
                collapse = collapse,
                // beta55 (owner): files sent to this phone are put to you here, wherever you are. rc4: on the frame's
                // frosted glass, above the toasts.
                notices = { if (!viewer.open) IncomingFiles(framed = false) },
                // Hold the logo for all sides; a tap only reminds you to hold (beta23.1, owner's decision).
                // rc8: a red dot on the sides button while a tab on another side has one.
                topStart = {
                    Box {
                        Box(Modifier.tipAnchor("top.side", RoundedCornerShape(QeftoRadius.button))) { SideButton(side, page, sides, quiet) }
                        if (lit.any { it.side != side }) Box(Modifier.align(Alignment.TopEnd).size(9.dp)
                            .semantics { contentDescription = "Something new on another side" }
                            .background(QeftoColors.Critical, CircleShape))
                    }
                },
                // The Telegram account belongs to the Cloud side; elsewhere a small round button opens the app's settings.
                topEnd = {
                    // 2.0.1: the hub and transfer marks carry their own gap, so it closes with them when they go.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // beta59 (owner): while the hub is on (or this phone joined one), a small mark on every side.
                        // 2.0.1 part 2 (item 4): it says what the hub is doing; holding it grows it into its window (HubMark.kt).
                        HubIndicator(hubUi, gap = QeftoSpace.s) { go(Destination.Hub) }
                        // beta91 (owner): files going between devices, both ways, as a ring that fills. 2.0.1 part 2 (item 3):
                        // that ring became the mark for every job, all sides; a tap grows it into their window.
                        JobsMark(marked, jobsUi, gap = QeftoSpace.s)
                        // beta25: day, night or follow the phone, right in the top bar.
                        ThemeSwitch(prefs.theme, Modifier.padding(end = QeftoSpace.s).tipAnchor("top.theme", RoundedCornerShape(QeftoRadius.button))) { value ->
                            store.setPreferences { it.copy(theme = value) }
                            // beta87 (owner): the icon is offered for the theme now showing, or (Auto) asked to follow.
                            AppIcons.themeChosen(context, value, prefs.dayLook, prefs.nightLook)
                        }
                        if (side == Side.Cloud) ProfileButton(profile, problem, ring = if (accounts.size > 1) accountColour(cloud.accountId) else null,
                            onStep = if (accounts.size > 1) ({ step -> stepAccount(context, step) }) else null) { you = true }
                        else YouButton(profile, problem) { you = true }
                    }
                },
                mini = if (playing && !safePlaying) ({ modifier -> MiniPlayer(modifier) }) else null,
                // rc11: a side picked in the sides menu arrives under the grown piece, with no qefto turn.
                instantTurn = { sides.instant },
                tip = tip?.let { t -> { modifier ->
                    TipCard(t, tipWords, modifier = modifier,
                        onLater = { if (t !in Tips.moments) Tips.later(context, t); tip = null },
                        onNever = { Tips.never(context, t); tip = null; toast.show("That tip won't show again. You › Tips turns them all off.") },
                        onGuide = { tipGuide(t) })
                } },
            ) { current ->
                when (current) {
                    Destination.Download -> DownloadScreen(link, { link = it }, prefs, requestNotifications) { go(Destination.Queue) }
                    Destination.Queue -> {
                        val queue by store.downloads.collectAsState()
                        QueueScreen(queue, store, requestNotifications, play, focus)
                    }
                    Destination.Library -> LibraryScreen(prefs) { items, index ->
                        // 2.1.0 rc3 list, part 2 (owner's item 9): videos from the Library play the Library, then the phone's.
                        PlayerActivity.open(context, items.map { it.uri }, items.map { it.name }, index)
                    }
                    Destination.MediaSettings, Destination.HubSettings, Destination.CloudSettings, Destination.FilesSettings ->
                        SettingsPage(store, prefs, section, { section = it; collapse.progress = 0f }, ::go, back = { go(under) }, requestNotifications)
                    Destination.Hub, Destination.HubShare, Destination.HubBroadcast ->
                        HubScreen(store, prefs, current, ::go, requestNotifications)
                    Destination.Cloud, Destination.CloudSearch, Destination.CloudBackup ->
                        CloudScreen(prefs, current, ::go)
                    Destination.Files, Destination.FilesSearch, Destination.FilesClean, Destination.FilesApps ->
                        FilesScreen(store, prefs, current, ::go)
                }
            }
            }
            JobsLayer(marked, jobsUi, page, ::go)
            HubWindow(hubUi, jobs, ::go)
            SidesMenu(sides, side) { quiet.set(true); turn(it) }
            // First run: show once how turning sides works.
            if (!prefs.sideHint && prefs.toured) SideHint { store.setPreferences { it.copy(sideHint = true) } }
            ImageViewer(viewer)
            dev.nostafobic.qefto.design.FlyFxHost(fly)
            // 2.0.1 part 5b: the spotlight and the floating tips, over the frame.
            TipLayer(tipAnchors, pageTip, tipWalk, onBubbleDone = { pageTip = null }, onWalk = { tipWalk = it }, quiet = !tipCovered())
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalThemeGrow provides themeGrow) {
            if (you) YouSheet(store, prefs, profile, problem, side, { you = false },
                settings = { you = false; go(side.settings) },
                cloudSettings = { you = false; go(Destination.CloudSettings) },
                connect = { you = false; go(Destination.Cloud) },
                showTour = { you = false; tour = true })
        }
        // The theme grow's window over everything, then the theme's icon offered over the page (You stays closed).
        ThemeGrowHost(themeGrow)
        if (tour) WelcomeTour { tour = false }
        // Over the picture viewer, the notice comes above it instead.
        if (viewer.open) androidx.compose.runtime.CompositionLocalProvider(dev.nostafobic.qefto.design.LocalToast provides toast) { IncomingFiles() }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Top bar
// -------------------------------------------------------------------------------------------------

/**
 * The side button (beta11): only the QEFTO logo is tappable. A tap turns to the next side; holding it shows every
 * side. Next to it, the side's name, which hands over to the page's name as its title scrolls away.
 *
 * beta21: the logo's four pieces are the four sides. Turning sends the mark round to the next piece, clockwise, while
 * the pieces burst out a little and settle back with a twist. beta22: no tile, just the glyph in ink with the side
 * you're on in grey; a crisp tick as the mark lands.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SideButton(side: Side, page: Destination, menu: SidesMenuState, quiet: java.util.concurrent.atomic.AtomicBoolean) {
    val collapse = LocalTitleCollapse.current
    val view = androidx.compose.ui.platform.LocalView.current
    val source = remember { MutableInteractionSource() }
    val reduced = dev.nostafobic.qefto.design.rememberReducedMotion()
    val position = remember { androidx.compose.animation.core.Animatable(side.ordinal.toFloat()) }
    val burst = remember { androidx.compose.animation.core.Animatable(0f) }
    // beta23.1: a tap doesn't turn sides any more. The logo wiggles with a double tick, as if asking to be held, and
    // its label says so for a moment.
    val nudge = remember { androidx.compose.animation.core.Animatable(0f) }
    var hint by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val remind: () -> Unit = {
        scope.launch {
            hint = true
            launch {
                dev.nostafobic.qefto.design.QeftoHaptics.tick(view)
                kotlinx.coroutines.delay(150)
                dev.nostafobic.qefto.design.QeftoHaptics.tick(view)
            }
            nudge.snapTo(0f)
            nudge.animateTo(1f, tween(if (reduced) 0 else 560, easing = androidx.compose.animation.core.LinearEasing))
            kotlinx.coroutines.delay(1_400)
            hint = false
        }
    }
    val remindNow by androidx.compose.runtime.rememberUpdatedState(remind)
    LaunchedEffect(side) {
        val now = kotlin.math.round(position.value).toInt()
        val steps = Math.floorMod(side.ordinal - now, 4)
        if (steps == 0) return@LaunchedEffect
        val target = (now + steps).toFloat()
        if (reduced || quiet.getAndSet(false)) { position.snapTo(target); return@LaunchedEffect }
        launch {
            burst.animateTo(1f, tween(120, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            burst.animateTo(0f, spring(dampingRatio = 1f, stiffness = 300f))
        }
        var landed = false
        position.animateTo(target, spring(dampingRatio = 1f, stiffness = 260f)) {
            if (!landed && kotlin.math.abs(value - target) < 0.1f) { landed = true; dev.nostafobic.qefto.design.QeftoHaptics.land(view) }
        }
    }
    // beta21: the page's name takes over only once the large title has scrolled well away, and gives back only once
    // it's well in view, with a short fade between: no half-way mix of the two names when the page stops.
    var collapsed by remember { mutableStateOf(collapse.progress >= 0.9f) }
    LaunchedEffect(collapse) {
        androidx.compose.runtime.snapshotFlow { collapse.progress }.collect { p ->
            if (!collapsed && p >= 0.9f) collapsed = true else if (collapsed && p <= 0.35f) collapsed = false
        }
    }
    val swap = androidx.compose.animation.core.animateFloatAsState(if (collapsed) 1f else 0f,
        if (reduced) androidx.compose.animation.core.snap() else tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "Title")
    Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
        // Holding opens the live sides menu, and the same finger keeps going: slide onto a side and let go to pick it.
        // A tap only reminds you to hold. While the menu is on screen this logo hides, so there's only one.
        var boxAt by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
        // 2.1.0 buttons (N-340): a press tints a circle round the logo (no squish).
        val logoPress = dev.nostafobic.qefto.design.rememberButtonPress(source)
        Box(
            Modifier.size(48.dp).onGloballyPositioned { boxAt = it.positionInRoot() }
                .graphicsLayer { alpha = if (menu.visible) 0f else 1f }
                .buttonFeedback(logoPress, RoundedCornerShape(QeftoRadius.iconButton), QeftoColors.White)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val press = androidx.compose.foundation.interaction.PressInteraction.Press(down.position)
                        source.tryEmit(press)
                        var up: androidx.compose.ui.input.pointer.PointerInputChange? = null
                        val early = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { up = waitForUpOrCancellation(); true }
                        if (early == true) {
                            val lifted = up
                            source.tryEmit(if (lifted != null) androidx.compose.foundation.interaction.PressInteraction.Release(press) else androidx.compose.foundation.interaction.PressInteraction.Cancel(press))
                            if (lifted != null) { lifted.consume(); remindNow() }
                            return@awaitEachGesture
                        }
                        source.tryEmit(androidx.compose.foundation.interaction.PressInteraction.Release(press))
                        dev.nostafobic.qefto.design.QeftoHaptics.longPress(view)
                        menu.finger = boxAt + down.position
                        menu.open = true
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                            menu.finger = boxAt + change.position
                        }
                        menu.lift()
                    }
                }
                .semantics {
                    contentDescription = "Qefto, ${side.title} side. Hold to switch sides."
                    onClick("All sides") { menu.open = true; true }
                    onLongClick("All sides") { menu.open = true; true }
                },
            contentAlignment = Alignment.Center,
        ) {
            val fly = dev.nostafobic.qefto.design.LocalFlyFx.current
            dev.nostafobic.qefto.design.QeftoSideGlyph({ position.value }, { burst.value },
                Modifier.size(32.dp).onGloballyPositioned { menu.anchor = it.boundsInRoot() }
                    .flyTarget(fly, "logo").graphicsLayer {
                    val t = nudge.value
                    // A little swell (rc7: the two sideways swings are gone, owner's word).
                    val s = 1f + 0.1f * kotlin.math.sin(t * Math.PI.toFloat())
                    scaleX = s; scaleY = s
                })
        }
        Box(contentAlignment = Alignment.CenterStart) {
            Column(Modifier.graphicsLayer {
                val p = swap.value
                alpha = (1f - p * 2f).coerceIn(0f, 1f); translationY = -8.dp.toPx() * p
            }) {
                if (!dev.nostafobic.qefto.ui.shell.shortScreen()) QeftoWordmark(fontSize = 11.sp, color = QeftoColors.Muted)
                androidx.compose.animation.AnimatedContent(hint, transitionSpec = {
                    (androidx.compose.animation.fadeIn(tween(160)) + androidx.compose.animation.slideInVertically { it / 2 }) togetherWith
                        (androidx.compose.animation.fadeOut(tween(120)) + androidx.compose.animation.slideOutVertically { -it / 2 })
                }, label = "Side name") { showing ->
                    if (showing) QeftoText("Hold to switch", style = Qefto.type.label, color = QeftoColors.White, maxLines = 1,
                        modifier = Modifier.padding(vertical = 2.dp))
                    else QeftoText(side.title, style = Qefto.type.headline, maxLines = 1)
                }
            }
            QeftoText(page.label, style = Qefto.type.headline, maxLines = 1, modifier = Modifier.graphicsLayer {
                val p = swap.value
                alpha = (p * 2f - 1f).coerceIn(0f, 1f); translationY = 8.dp.toPx() * (1f - p)
            })
        }
    }
}

/**
 * Day, night or follow the phone (beta25, owner: a switch at the top right with three symbols, no words). Folded, it
 * shows the current choice; a tap opens it into all three, the current one marked, and it folds again on its own.
 */
@Composable
private fun ThemeSwitch(theme: String, modifier: Modifier = Modifier, set: (String) -> Unit) {
    val view = androidx.compose.ui.platform.LocalView.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    val options = listOf("light" to R.drawable.ic_sun, "dark" to R.drawable.ic_moon, "system" to R.drawable.ic_theme_auto)
    val labels = mapOf("light" to "Day", "dark" to "Night", "system" to "Follow the phone")
    LaunchedEffect(open, theme) { if (open) { kotlinx.coroutines.delay(2_600); open = false } }
    // 2.1.0 buttons (N-340): a pill of glass; it opens and folds without a bounce, its symbols cross-fade.
    val pill = RoundedCornerShape(QeftoRadius.button)
    Row(
        modifier.height(44.dp).chromeTint(pill)
            .animateContentSize(spring(dampingRatio = 1f, stiffness = 520f)).padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!open) {
            androidx.compose.animation.AnimatedContent(theme, transitionSpec = {
                androidx.compose.animation.fadeIn(tween(dev.nostafobic.qefto.design.BUTTON_PRESS_OUT_MS)) togetherWith
                    androidx.compose.animation.fadeOut(tween(dev.nostafobic.qefto.design.BUTTON_PRESS_IN_MS))
            }, label = "Theme") { now ->
                ThemeKey(options.first { it.first == now }.second, "Theme: ${labels[now]}. Change", selected = false) { open = true; dev.nostafobic.qefto.design.QeftoHaptics.pop(view) }
            }
        } else options.forEachIndexed { i, (key, icon) ->
            val arrive = remember { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(Unit) { kotlinx.coroutines.delay(i * 40L); arrive.animateTo(1f, tween(dev.nostafobic.qefto.design.BUTTON_PRESS_OUT_MS, easing = dev.nostafobic.qefto.design.ButtonEase)) }
            Box(Modifier.graphicsLayer { alpha = arrive.value.coerceIn(0f, 1f) }) {
                ThemeKey(icon, labels.getValue(key), selected = key == theme) {
                    if (key != theme) { set(key); dev.nostafobic.qefto.design.QeftoHaptics.select(view) }
                    scope.launch { kotlinx.coroutines.delay(420); open = false }
                }
            }
        }
    }
}

@Composable
private fun ThemeKey(@androidx.annotation.DrawableRes icon: Int, label: String, selected: Boolean, onClick: () -> Unit) {
    val fill by androidx.compose.animation.animateColorAsState(if (selected) QeftoColors.Accent else Color.Transparent, label = "Theme key")
    val shape = RoundedCornerShape(QeftoRadius.buttonCompact)
    Box(Modifier.size(40.dp).buttonClickable(shape, label = label, ink = if (selected) QeftoColors.OnAccent else QeftoColors.White, onClick = onClick).background(fill, shape),
        contentAlignment = Alignment.Center) {
        QeftoIcon(icon, null, size = 20.dp, tint = if (selected) QeftoColors.OnAccent else QeftoColors.White)
    }
}

/** A small round button on the Media, Hub and Files sides: the account photo if signed in, a plain icon otherwise. */
@Composable
internal fun YouButton(profile: CloudProfile?, problem: CloudProblem?, onClick: () -> Unit) {
    // The red mark sits outside the round glass, which would clip it (beta28).
    Box(Modifier.size(44.dp)) {
        Box(Modifier.fillMaxSize().buttonClickable(CircleShape, label = "App settings" + (problem?.let { ", ${it.label}" } ?: ""), onClick = onClick)
            .chromeTint(CircleShape), contentAlignment = Alignment.Center) {
            if (profile != null) Avatar(profile, 38.dp) else QeftoIcon(R.drawable.ic_person, null, size = 20.dp, tint = QeftoColors.Muted)
        }
        if (profile != null && problem != null) {
            dev.nostafobic.qefto.design.CriticalBadge(Modifier.align(Alignment.BottomEnd).offset(x = 2.dp, y = 2.dp), 17.dp, label = problem.label)
        }
    }
}

/**
 * Shown once, after the tour: how turning sides works, pointing at the logo. 2.1.0 (370, N-369): nothing on it answers
 * until it's in sight (a tap in the half second before it was drawn closed it for good), and a tap beside it closes it a
 * moment after that, as the spotlight's.
 */
@Composable
private fun SideHint(done: () -> Unit) {
    val arrive = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(500); arrive.animateTo(1f, tween(260)) }
    val pulse by androidx.compose.animation.core.rememberInfiniteTransition(label = "Hint").animateFloat(1f, 1.18f,
        androidx.compose.animation.core.infiniteRepeatable(tween(700), androidx.compose.animation.core.RepeatMode.Reverse), label = "Pulse")
    val closable = dev.nostafobic.qefto.design.rememberTipClosable(arrive)
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = arrive.value }.blockTouches { arrive.value < 1f }) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
            .blockTouches { !closable.value }.pointerInput(Unit) { detectTapGestures { done() } })
        Box(Modifier.windowInsetsPadding(dev.nostafobic.qefto.design.steadyStatusBars).padding(start = QeftoSpace.l, top = QeftoSpace.s).size(48.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }
            .background(QeftoColors.Surface, CircleShape), contentAlignment = Alignment.Center) {
            dev.nostafobic.qefto.design.QeftoSideGlyph({ 0f }, { 0f }, Modifier.size(32.dp))
        }
        Column(
            Modifier.windowInsetsPadding(dev.nostafobic.qefto.design.steadyStatusBars).padding(start = QeftoSpace.l, end = QeftoSpace.l, top = 72.dp).widthIn(max = 360.dp)
                // Taps on the card stay on it, as on the spotlight's bubble.
                .pointerInput(Unit) { detectTapGestures { } }
                .glass(RoundedCornerShape(QeftoRadius.card), Qefto.glass, raised = false).padding(QeftoSpace.l),
            verticalArrangement = Arrangement.spacedBy(QeftoSpace.s),
        ) {
            QeftoText("Turn Qefto's sides", style = Qefto.type.headline)
            Note("Hold the Qefto logo to see all four sides: Media, Hub, Cloud and Files. Keep your finger down, slide onto one and let go. A tap only reminds you to hold.")
            // N-344: a tip's small button.
            androidx.compose.runtime.CompositionLocalProvider(dev.nostafobic.qefto.design.LocalButtonSize provides dev.nostafobic.qefto.design.ButtonSize.Tip) {
                GlassButton("Got it", done, kind = ButtonKind.Primary)
            }
        }
    }
}

/** The Telegram account (photo and @username) where Settings used to be; "Sign in" when QEFTO Cloud isn't connected. */
@Composable
internal fun ProfileButton(profile: CloudProfile?, problem: CloudProblem?, ring: androidx.compose.ui.graphics.Color? = null,
    onStep: ((Int) -> Boolean)? = null, onClick: () -> Unit) {
    // 2.1.0 buttons (N-340): a pill of glass, the photo in it round.
    val pill = RoundedCornerShape(QeftoRadius.button)
    // rc33 (owner: "swipe account bar (upper right corner) to switch accounts like google", N-305/N-307): with two or
    // more accounts a swipe on it, sideways or up and down, puts the next or previous account on screen: the photo
    // and name slide out the way the finger went and the next come in from the other side, with a tick. A tap still
    // opens You. [ring]: the account's colour round its photo.
    val swipe = dev.nostafobic.qefto.design.rememberSwipeSwitch()
    Row(
        Modifier.heightIn(min = 44.dp)
            .swipeToSwitch(swipe, enabled = onStep != null) { onStep?.invoke(it) == true }
            .buttonClickable(pill, label = "Profile and app settings", onClick = onClick)
            .chromeTint(pill).padding(start = 4.dp, end = QeftoSpace.m, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.swipeShown(swipe), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
            Avatar(profile, 34.dp, problem, ring)
            // beta28: the reason, in a word or two, where the username goes while something's wrong.
            val shown = problem?.takeIf { profile != null }
            // 2.1.0 (371): the pill narrows and widens with it (it jumped to the new line's width once the fade was over).
            androidx.compose.animation.AnimatedContent(shown, contentAlignment = Alignment.CenterStart, transitionSpec = {
                androidx.compose.animation.fadeIn(tween(220)) togetherWith androidx.compose.animation.fadeOut(tween(220))
            }, label = "Account line") { now ->
                if (now != null) QeftoText(now.label, style = Qefto.type.label, color = QeftoColors.Fault, maxLines = 1, modifier = Modifier.widthIn(max = 128.dp))
                else QeftoText(profile?.handle ?: "Sign in", style = Qefto.type.label, maxLines = 1, modifier = Modifier.widthIn(max = 128.dp))
            }
        }
    }
}

/** What a [CloudProblem] means, for the profile sheet (beta28). */
internal fun CloudProblem.detail(): String = when (this) {
    CloudProblem.SignedOut -> "Signed out of Telegram. Log in again on the Cloud side."
    CloudProblem.Offline -> "This phone is offline. Qefto Cloud reconnects when it's back."
    CloudProblem.Paused -> "Your phone paused Qefto's connection to save battery. Reconnect, or let Qefto run in the background."
    CloudProblem.NoConnection -> "Qefto can't reach Telegram right now. It keeps trying."
    CloudProblem.Error -> "Qefto Cloud ran into a problem. The Cloud side says what happened."
}

/**
 * The account photo, its initials, or a person icon; with a red mark at its corner while [problem] is set (beta28).
 * rc33: [ring], the account's colour round it (with two or more accounts, owner's suggestion 3).
 */
@Composable
internal fun Avatar(profile: CloudProfile?, size: Dp, problem: CloudProblem? = null, ring: androidx.compose.ui.graphics.Color? = null) {
    val photo = profile?.photo
    // The calmer night (N-362): the initials' circle is an icon well at night (the bold colour is kept to the selection).
    val night = Qefto.palette.dark
    Box(Modifier.size(size)) {
        Box(Modifier.fillMaxSize().accountRing(ring).clip(CircleShape).background(if (photo == null && profile != null && !night) QeftoColors.Accent else QeftoColors.Well),
            contentAlignment = Alignment.Center) {
            when {
                photo != null -> Image(remember(photo) { photo.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                profile != null -> QeftoText(profile.name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifBlank { "?" },
                    style = Qefto.type.label, color = if (night) QeftoColors.White else QeftoColors.OnAccent)
                else -> QeftoIcon(R.drawable.ic_person, null, size = size * 0.5f, tint = QeftoColors.Muted)
            }
        }
        if (problem != null && profile != null) {
            val badge = (size * 0.42f).coerceAtLeast(14.dp)
            dev.nostafobic.qefto.design.CriticalBadge(Modifier.align(Alignment.BottomEnd).offset(x = badge * 0.18f, y = badge * 0.18f), badge,
                label = problem.label)
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Sides
// -------------------------------------------------------------------------------------------------

// -------------------------------------------------------------------------------------------------
// Profile and app settings
// -------------------------------------------------------------------------------------------------

/**
 * You: the Telegram account, and the settings that belong to all of QEFTO (look, privacy, about).
 *
 * rc16 (owner, with an example picture: "I like the way it is organised. Each separate section"): each part is its own
 * card ([SectionCard]): the account, Settings (N-367), Themes, App icon, Style (with Vibration), App lock, About QEFTO, then the last
 * error report and the beta log when there are any.
 */
@Composable
internal fun YouSheet(store: GrabStore, prefs: Preferences, profile: CloudProfile?, problem: CloudProblem?, side: Side, dismiss: () -> Unit,
    cloudSettings: () -> Unit, connect: () -> Unit, showTour: () -> Unit, settings: () -> Unit = {}) {
    var privacy by remember { mutableStateOf(false) }
    var guide by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    val scroll = androidx.compose.foundation.rememberScrollState()
    // 2.1.0 part 3 (N5, N-330): one filled button on screen: the account card's own (Connect Telegram, Log in again,
    // Reconnect) when it shows one, otherwise Done.
    GlassDialog(dismiss, "You", actions = {
        GlassButton("Done", dismiss, kind = if (accountAsks(profile, problem, side)) ButtonKind.Secondary else ButtonKind.Primary)
    }, sectioned = true, scroll = scroll) {
        YouCards(store, prefs, profile, problem, side, cloudSettings, connect, showTour, { privacy = true }, background = { guide = true }, showAbout = { about = true }, settings = settings)
    }
    if (privacy) PrivacyDialog { privacy = false }
    if (about) AboutDialog { about = false }
    if (guide) BackgroundGuide { guide = false }
}

/** rc16: You's cards, in order (apart from the pop-up, so a test can see them all at once). */
@Composable
internal fun YouCards(store: GrabStore, prefs: Preferences, profile: CloudProfile?, problem: CloudProblem?, side: Side, cloudSettings: () -> Unit,
    connect: () -> Unit, showTour: () -> Unit, showPrivacy: () -> Unit, background: () -> Unit, showAbout: () -> Unit = {}, settings: () -> Unit = {}) {
    AccountCard(profile, problem, side, cloudSettings, connect, background)
    // N-367: the one Settings page, opened at the side you're on.
    SectionCard("Settings", detail = "For Media, Hub, Cloud and Files", icon = R.drawable.ic_settings, onClick = settings)
    // beta65 (owner): the theme presets.
    SectionCard("Themes", detail = "One for the day, one for the night.", icon = R.drawable.ic_palette) { ThemeGallery(store, prefs) }
    // beta85 (owner): an app icon to match a theme, and Restore default icon.
    SectionCard("App icon", icon = R.drawable.ic_apps) { AppIconSettings() }
    // beta70 (owner): motion, icons and the tab bar, chosen like themes. beta22: every buzz in QEFTO goes through one switch.
    SectionCard("Style", detail = "How Qefto moves and feels. Each goes with any theme.", icon = R.drawable.ic_brush) {
        StylePicker(store, prefs)
        GlassDivider()
        val vibrationContext = androidx.compose.ui.platform.LocalContext.current
        var vibration by remember { mutableStateOf(dev.nostafobic.qefto.design.QeftoHaptics.enabled) }
        ToggleRow("Vibration", "Light taps in time with movement: turning sides, swipes, selections and the keypad.", vibration,
            { on -> dev.nostafobic.qefto.design.QeftoHaptics.set(vibrationContext, on); vibration = on }, icon = R.drawable.ic_vibrate)
    }
    LockCard()
    // 2.0.1 part 5 (the owner's item 12): tips on or off.
    val tipsContext = androidx.compose.ui.platform.LocalContext.current
    val tipsOn by remember { Tips.on(tipsContext) }.collectAsState()
    SectionCard("Tips", icon = R.drawable.ic_lightbulb) {
        ToggleRow("Show tips", "A short walk the first time you open each side, a pointer to new things, and a tip card a day at most. Never for what you already use.",
            tipsOn != false, { Tips.setOn(tipsContext, it) }, icon = R.drawable.ic_lightbulb)
        // 2.1.0 rc3 list part 6 (owner): the first-visit walks again, so a side's walk can be seen once more. Walks need
        // tips on, so this turns them on too; once tapped (or before any walk) it says what will happen instead.
        val tipsSeen by remember { Tips.seen(tipsContext) }.collectAsState()
        val walked = Tips.walked(tipsSeen)
        GlassDivider()
        GlassButton(if (walked) "Show the walks again" else "Walks show again on each side",
            { Tips.walkAgain(tipsContext); Tips.setOn(tipsContext, true) }, Modifier.fillMaxWidth(),
            icon = if (walked) null else R.drawable.ic_check, enabled = walked)
    }
    SectionCard("About Qefto", detail = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", icon = R.drawable.ic_info) {
        dev.nostafobic.qefto.design.ButtonRow {
            GlassButton("Tour", showTour, Modifier.weight(1f), icon = R.drawable.ic_sides)
            GlassButton("Privacy", showPrivacy, Modifier.weight(1f), icon = R.drawable.ic_shield)
        }
        Note("By nostafobic-dev (AKA ISeeBlueZz). Free software under the GNU GPL v3.0.")
    }
    // The last unexpected error, so a bug report can include it (stays on this phone until copied).
    val context = androidx.compose.ui.platform.LocalContext.current
    var report by remember { mutableStateOf(CrashLog.read(context)) }
    report?.let { text ->
        SectionCard("Last error report", detail = text.lineSequence().drop(1).firstOrNull().orEmpty(), icon = R.drawable.ic_doc) {
            dev.nostafobic.qefto.design.ButtonRow {
                dev.nostafobic.qefto.design.CopyButton(text, Modifier.weight(1f), label = "Copy report")
                GlassButton("Clear", { CrashLog.clear(context); report = null }, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_clean, kind = ButtonKind.Secondary)
            }
        }
    }
    if (QeftoLog.available) BetaLogPanel()
    // 2.0.1 (owner, item 13): right below the troubleshooting log, the way to the About page.
    SectionCard("About", detail = "Who makes Qefto, its code, tips and how to say hi", icon = R.drawable.ic_person, onClick = showAbout)
}

/**
 * rc16: You's first card: the account's photo, name and handle, how the cloud is (connected, or its problem, with
 * Reconnect), what's in it, and the way to its settings. Fixed from the owner's example: no storage bar (QEFTO Cloud
 * has no quota, so "12.4 / 50 GB" would be made up; it says what's stored instead), one status (the chip, no online dot
 * beside it), and the whole top row is the link to the settings (on every side since
 * N-367: the Cloud side has no Settings tab any more), with its chevron, instead of a caption that looks like a link.
 */
/** Whether You's account card shows a filled button: Reconnect, Connect Telegram or Log in again. */
private fun accountAsks(profile: CloudProfile?, problem: CloudProblem?, side: Side): Boolean =
    (profile != null && problem?.reconnectable() == true) || (side != Side.Cloud && (profile == null || problem == CloudProblem.SignedOut))

@Composable
private fun AccountCard(profile: CloudProfile?, problem: CloudProblem?, side: Side, cloudSettings: () -> Unit, connect: () -> Unit, background: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val cloud = rememberShownCloud()
    val accounts = rememberAccounts()
    var reconnecting by rememberReconnecting(problem)
    val phase by cloud.phase.collectAsState()
    val version by cloud.version.collectAsState()
    val usage = remember(version, phase, profile) { if (profile == null) null else cloud.engine?.index?.usage() }
    val opens = profile != null && problem != CloudProblem.SignedOut
    val corner = RoundedCornerShape(QeftoSpace.m)
    Column(Modifier.fillMaxWidth().sectionSurface(dev.nostafobic.qefto.design.sectionShape()).padding(QeftoSpace.l),
        verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        Row(Modifier.fillMaxWidth().then(if (opens) Modifier.clip(corner).qeftoClickable(label = "Account and cloud settings", shape = corner, onClick = cloudSettings) else Modifier),
            horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Avatar(profile, 56.dp, problem, ring = if (accounts.size > 1) accountColour(cloud.accountId) else null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
                QeftoText(profile?.name?.ifBlank { null } ?: if (profile == null) "Not signed in" else "Telegram account", style = Qefto.type.headline)
                Note(when {
                    profile == null -> "Connect your Telegram to use Qefto Cloud."
                    profile.username.isNotBlank() -> "${profile.username} · Qefto Cloud"
                    else -> "Qefto Cloud"
                })
                when {
                    profile != null && problem != null -> ErrorNote(problem.detail())
                    profile != null && phase is CloudPhase.Ready -> ConnectedChip()
                }
            }
            if (opens) QeftoIcon(R.drawable.ic_chevron, null, size = 18.dp, tint = QeftoColors.Muted)
        }
        // beta51 (owner): a connection problem can be fixed from here: reconnect now, or keep QEFTO running in the background.
        if (profile != null && problem?.reconnectable() == true) {
            if (reconnecting) dev.nostafobic.qefto.design.GlassProgress(null)
            dev.nostafobic.qefto.design.ButtonRow {
                GlassButton(if (reconnecting) "Reconnecting…" else "Reconnect", { reconnecting = cloud.reconnect() }, Modifier.weight(1f), icon = R.drawable.ic_history,
                    kind = ButtonKind.Primary, enabled = !reconnecting)
                GlassButton("Background", background, Modifier.weight(1f), icon = R.drawable.ic_battery)
            }
        }
        if (side != Side.Cloud) {
            if (profile == null) GlassButton("Connect Telegram", connect, Modifier.fillMaxWidth(), icon = R.drawable.ic_cloud, kind = ButtonKind.Primary)
            else if (problem == CloudProblem.SignedOut) GlassButton("Log in again", connect, Modifier.fillMaxWidth(), icon = R.drawable.ic_cloud, kind = ButtonKind.Primary)
        }
        // rc33 (N-305 Part B): every account on this phone; a tap puts it on screen (the card then shows it).
        if (accounts.size > 1) {
            GlassDivider()
            dev.nostafobic.qefto.design.SectionLabel("Other accounts", "${accounts.size} on this phone", R.drawable.ic_person)
            Column(Modifier.selectableGroup()) {
                accounts.filter { it != cloud.accountId }.forEach { id -> AccountRow(id, shown = false) { dev.nostafobic.qefto.cloud.CloudAccounts.show(context, id) } }
            }
        }
        // What's stored: Telegram sets no limit, so a size and a count, not a bar.
        if (usage != null && usage.second > 0) {
            GlassDivider()
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m),
                verticalAlignment = Alignment.CenterVertically) {
                QeftoIcon(R.drawable.ic_cloud, null, size = 20.dp, tint = QeftoColors.Silver)
                QeftoText("In your cloud", style = Qefto.type.body, modifier = Modifier.weight(1f))
                QeftoText("${android.text.format.Formatter.formatShortFileSize(context, usage.first)} · ${usage.second} file${if (usage.second == 1) "" else "s"}",
                    style = Qefto.type.label, color = QeftoColors.Muted, maxLines = 1)
            }
        }
    }
}

/** rc16: "Connected", with the cloud in the theme's success colour (the word says it, not the colour alone). */
@Composable
private fun ConnectedChip() {
    val pill = RoundedCornerShape(dev.nostafobic.qefto.design.QeftoRadius.chip)
    Row(Modifier.clip(pill).background(QeftoColors.Success.copy(alpha = 0.16f), pill).padding(horizontal = QeftoSpace.s, vertical = QeftoSpace.xxs),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs), verticalAlignment = Alignment.CenterVertically) {
        QeftoIcon(R.drawable.ic_cloud, null, size = 14.dp, tint = QeftoColors.Success)
        QeftoText("Connected", style = Qefto.type.caption, color = QeftoColors.White)
    }
}

/** rc16: App lock as its own card: the switch, and once it's on, how long QEFTO may stay in the background. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun LockCard() {
    // App lock (beta11): turning it on asks once, so nobody locks themselves out.
    val lockContext = androidx.compose.ui.platform.LocalContext.current
    var lockOn by remember { mutableStateOf(AppLock.enabled(lockContext)) }
    val secure = remember { lockContext.getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure == true }
    SectionCard("App lock", detail = if (secure) "Ask for your fingerprint, face or screen lock when Qefto opens." else "Set a screen lock in Android's settings first.",
        icon = R.drawable.ic_lock) {
        ToggleRow("Lock Qefto", null, lockOn, { on ->
            if (!on) { AppLock.set(lockContext, false); lockOn = false }
            // rc16: through AppLock, so the screen-lock page this opens doesn't count as leaving QEFTO.
            else if (secure) AppLock.confirm(lockContext) { ok, _ -> if (ok) { AppLock.set(lockContext, true); lockOn = true } }
        })
        // beta21: how long QEFTO may stay in the background before it locks again.
        if (lockOn) {
            var after by remember { mutableStateOf(AppLock.after(lockContext)) }
            GlassDivider()
            SectionLabel("Lock after", AppLock.delays.firstOrNull { it.first == after }?.second, R.drawable.ic_schedule)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                AppLock.delays.forEach { (millis, label) ->
                    dev.nostafobic.qefto.design.GlassChoiceChip(label, after == millis, { after = millis; AppLock.setAfter(lockContext, millis) })
                }
            }
            Note(if (after == 0L) "Qefto locks as soon as you leave it. Restarting the phone always asks." else
                "Qefto locks once it has been in the background this long, even if the phone closed it meanwhile. Restarting the phone always asks.")
        }
    }
}

/**
 * The beta log's controls (beta15; rc26: every build, as the troubleshooting log): keep it on or off, share it as one file (with Android's log of
 * QEFTO and Telegram's library warnings), copy its newest part, or clear it.
 */
@Composable
internal fun BetaLogPanel() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val toast = dev.nostafobic.qefto.design.LocalToast.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var on by remember { mutableStateOf(QeftoLog.enabled) }
    var size by remember { mutableStateOf(QeftoLog.size()) }
    var busy by remember { mutableStateOf(false) }
    // rc16: its own card, like every part of You.
    // rc26: in the stable release too (owner), so no longer "Test builds only".
    SectionCard("Troubleshooting log", detail = "${android.text.format.Formatter.formatShortFileSize(context, size)} on this phone · it leaves only if you share it", icon = R.drawable.ic_doc) {
    ToggleRow("Keep a detailed log", "What Qefto does and every error, plus how smoothly screens draw, to send with a bug report. Never codes, passwords, keys, phone numbers or file names.",
        on, { value -> QeftoLog.setEnabled(context, value); on = value })
    dev.nostafobic.qefto.design.ButtonRow {
        GlassButton(if (busy) "Preparing…" else "Share log", {
            busy = true
            scope.launch {
                val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { QeftoLog.export(context) }.getOrNull() }
                busy = false
                size = QeftoLog.size()
                if (file == null) { toast.show("The log couldn't be prepared."); return@launch }
                val uri = GrabFiles.uriFor(context, file)
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"; putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    putExtra(android.content.Intent.EXTRA_SUBJECT, "Qefto troubleshooting log")
                    clipData = android.content.ClipData.newRawUri("Qefto troubleshooting log", uri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching { context.startActivity(android.content.Intent.createChooser(send, "Share the troubleshooting log").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }, Modifier.weight(1.3f), icon = R.drawable.ic_share, enabled = !busy)
        GlassButton("Copy", {
            scope.launch {
                val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { QeftoLog.tail(100_000) }
                context.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("Qefto troubleshooting log", text))
                toast.show(if (text.isEmpty()) "The log is empty" else "Copied the newest part of the log")
            }
        }, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_copy, kind = ButtonKind.Secondary)
        GlassButton("Clear", { QeftoLog.clear(); size = 0; toast.show("Log cleared") }, Modifier.weight(1f), icon = dev.nostafobic.qefto.R.drawable.ic_clean, kind = ButtonKind.Secondary)
    }
    }
}

/**
 * A QEFTO broadcast link from before beta69 ("https://192.168.1.5:11410/b/AbCd1234…"); they no longer open anything.
 * Those always named the hub's port, which ordinary download links don't, so a site's own "/b/…" pages still download.
 */
internal fun oldBroadcastLink(text: String): Boolean =
    Regex("""^\s*(?:https://)?(?:[A-Za-z0-9.\-]+|\[[0-9a-fA-F:]+]):\d{2,5}/b/[A-Za-z0-9_-]{8,40}(?:[/#?\s]|$)""").containsMatchIn(text)

/**
 * beta89 (owner chose "reopen where you left"): the tab QEFTO was last on, and when, on this phone only. Opening
 * QEFTO again within [FRESH_MS] goes back there; later, it starts on the first tab as before.
 */
internal object LastPlace {
    private const val FRESH_MS = 6 * 60 * 60 * 1000L
    private fun prefs(context: android.content.Context) = context.getSharedPreferences("qefto.place", android.content.Context.MODE_PRIVATE)

    fun save(context: android.content.Context, route: String, now: Long = System.currentTimeMillis()) {
        prefs(context).edit().putString("route", route).putLong("at", now).apply()
    }

    fun restore(context: android.content.Context, now: Long = System.currentTimeMillis()): String? {
        val p = prefs(context)
        val route = p.getString("route", null) ?: return null
        if (now - p.getLong("at", 0) > FRESH_MS) return null
        // Only a tab that still exists.
        return route.takeIf { Destination.entries.any { d -> d.route == it } }
    }
}

