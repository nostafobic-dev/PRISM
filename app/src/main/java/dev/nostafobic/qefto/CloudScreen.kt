// Cloud › the screen's entry: the tabs, the home ↔ explorer switch, the places and kinds the pages share.
// The pages are in the Cloud*.kt files next to it. See docs/SKELETON.md › 4.

package dev.nostafobic.qefto

import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.ui.shell.Destination
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.MutableState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.nostafobic.qefto.cloud.CameraBackup
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudNode
import dev.nostafobic.qefto.cloud.CloudPhase
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.cloud.SafePhase
import dev.nostafobic.qefto.cloud.engineFor
import dev.nostafobic.qefto.cloud.lockSafe
import dev.nostafobic.qefto.cloud.refresh
import dev.nostafobic.qefto.cloud.resume
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.LockTurn
import dev.nostafobic.qefto.design.PageMotion
import dev.nostafobic.qefto.design.PageSwitch
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.rememberLast
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.QeftoPage
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

/** The Cloud tab (decision N-31): connect Telegram, set up the cloud's keys, then a file manager. */
@Composable
internal fun CloudScreen(prefs: Preferences, tab: Destination, go: (Destination) -> Unit) {
    val context = LocalContext.current
    // rc33 (N-305 Part B): the account on screen; a switch (the top bar's photo, the account chip, Settings' accounts)
    // swaps every page to the other account's, each page starting afresh for it (the Files tab at the same place).
    val shown = rememberShownCloud()
    LaunchedEffect(shown) { shown.resume() }
    val accounts = rememberAccounts()
    // 376: the other account's page glides in from its side, as the tabs do; it took the place of this one's in one frame.
    PageSwitch(shown, label = "Account", motion = PageMotion.Glide, forward = { from, to -> accounts.indexOf(to.accountId) >= accounts.indexOf(from.accountId) }) { cloud ->
    val phase by cloud.phase.collectAsState()
    // 376: signed in and unlocked, the cloud opens behind the last step ([PageMotion.Open]), and closes again when it's signed
    // out. The one that leaves stays as it was.
    PageSwitch(phase is CloudPhase.Ready, label = "Cloud opens", motion = PageMotion.Open, forward = { _, to -> to }) { open ->
        val ready = rememberLast(phase as? CloudPhase.Ready)
        val step = rememberLast(phase.takeIf { it !is CloudPhase.Ready })
        when {
            tab == Destination.Cloud && open -> ready?.let { CloudHome(cloud, prefs, it.account) { go(Destination.CloudSearch) } }
            tab == Destination.Cloud -> step?.let { CloudSetup(cloud, it) }
            !open -> CloudGate(tab.label) { go(Destination.Cloud) }
            // rc33 (owner's suggestion 1): a folder found in another account opens there, that account put on screen.
            tab == Destination.CloudSearch -> CloudSearchPage(cloud, prefs, openFolder = { account, folder ->
                if (account != cloud.accountId) dev.nostafobic.qefto.cloud.CloudAccounts.show(context, account)
                CloudNav.open(folder); go(Destination.Cloud)
            }, moveToSafe = { account, ids ->
                // rc38: picks from Search go into the Safe as the explorer's do: it opens (to unlock or set up) with them waiting.
                if (account != cloud.accountId) dev.nostafobic.qefto.cloud.CloudAccounts.show(context, account)
                CloudNav.toSafe(ids); go(Destination.Cloud)
            })
            tab == Destination.CloudBackup -> BackupPage(cloud)
            else -> CloudSettingsPage(cloud) { go(Destination.Cloud) }
        }
    }
    }
}

/** Asks another Cloud tab to show a folder (Search → Files); rc38: or the Safe, with files from Search to move in. */
private object CloudNav {
    val folder = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    fun open(id: String) { folder.value = id }
    val safe = kotlinx.coroutines.flow.MutableStateFlow<List<String>?>(null)
    fun toSafe(ids: List<String>) { safe.value = ids }
}

/** The cloud once it's open: the main cloud and the Safe, switched at the top. */
@Composable
private fun CloudHome(cloud: Cloud, prefs: Preferences, account: String, toSearch: () -> Unit) {
    var space by rememberSaveable { mutableStateOf(CloudSpace.Cloud) }
    // beta34: where the Cloud side and the Safe are: the home, a folder ("dir:<id>") or a kind ("kind:<key>").
    // rc33: an account just put on screen opens at the same place as the one before it (its home if that isn't there).
    val cloudPlace = rememberSaveable { mutableStateOf(CarriedPlace.take(cloud, HOME) ?: HOME) }
    LaunchedEffect(cloud) { androidx.compose.runtime.snapshotFlow { cloudPlace.value }.collect { CarriedPlace.at(cloud, it) } }
    val safePlace = rememberSaveable { mutableStateOf(dirPlace(CloudIndex.ROOT)) }
    // rc29: where Back goes from each (the page a place was opened from), kept here with the places.
    val cloudTrail = rememberPlaceTrail()
    val safeTrail = rememberPlaceTrail()
    val wanted by CloudNav.folder.collectAsState()
    LaunchedEffect(wanted) {
        wanted?.let {
            // rc29: a folder opened from Search goes back to Search, and this tab to where it was.
            val to = dirPlace(it)
            if (cloudPlace.value != to) { cloudTrail.opened(FROM_SEARCH + cloudPlace.value); cloudPlace.value = to }
            space = CloudSpace.Cloud; CloudNav.folder.value = null
        }
    }
    val safe by cloud.safe.collectAsState()
    BackHandler(space == CloudSpace.Safe) { space = CloudSpace.Cloud }
    // beta88: files from the cloud waiting to move into the Safe while it's unlocked (or set up) for them.
    var waiting by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(space) { if (space == CloudSpace.Cloud) waiting = emptyList() }
    // rc38: files picked in Search to move into the Safe (after the line above, which empties [waiting] at the start).
    val toSafe by CloudNav.safe.collectAsState()
    LaunchedEffect(toSafe) { toSafe?.let { space = CloudSpace.Safe; waiting = it; CloudNav.safe.value = null } }
    var info by remember { mutableStateOf(false) }
    // beta21: the Safe's setup and unlock pages keep the title short, so the pad fits; the (i) explains the Safe.
    val lockedTop: @Composable () -> Unit = {
        LargeTitle(tr("Safe"), onBack = { space = CloudSpace.Cloud },
            trailing = { GlassIconButton(R.drawable.ic_info, tr("About the Safe"), { info = true }, tint = QeftoColors.Muted) })
    }
    if (info) SafeInfoDialog { info = false }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val view = androidx.compose.ui.platform.LocalView.current
    // 376: how often the Safe locked with Qefto out of sight. Coming back then shows its lock at once, never its files leaving.
    var unseen by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    // beta22: the Safe opening after an unlock answers with a confirm buzz.
    val wasLocked = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    LaunchedEffect(safe) {
        if (safe == SafePhase.Open && wasLocked.get()) dev.nostafobic.qefto.design.QeftoHaptics.confirm(view)
        wasLocked.set(safe is SafePhase.Locked || safe is SafePhase.Working)
    }
    // The Safe locks two minutes after QEFTO goes to the background (not while QEFTO's player shows one of its files),
    // and when you leave the Cloud tab.
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        var timer: kotlinx.coroutines.Job? = null
        val scope = kotlinx.coroutines.MainScope()
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> timer = scope.launch {
                    kotlinx.coroutines.delay(120_000)
                    if (!PlayerActivity.secureShowing) { unseen++; cloud.lockSafe() }
                }
                androidx.lifecycle.Lifecycle.Event.ON_START -> timer?.cancel()
                else -> Unit
            }
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer); scope.cancel(); cloud.lockSafe() }
    }
    // beta27: the cloud only; the phone's files are the Files side's job. beta34: the Files side's explorer. rc6 (owner's
    // item 10, N-251: "a page that changes slides in from its side"): the Safe comes in from the right and the cloud
    // back from the left, QEFTO's page motion.
    PageSwitch(space, label = "Cloud or Safe", forward = { _, to -> to == CloudSpace.Safe }) { shown ->
        if (shown == CloudSpace.Cloud) CloudFiles(cloud, prefs, CloudSpace.Cloud, account, cloudPlace, cloudTrail, openSafe = { space = CloudSpace.Safe },
            moveToSafe = { waiting = it; space = CloudSpace.Safe }, toSearch = toSearch)
        // 376 (the owner: "there's no locking/unlocking animation in the safe"): its files open behind the lock and it closes
        // in front of them, with a padlock that swings open or shut over the change.
        else androidx.compose.runtime.key(unseen) { Box(Modifier.fillMaxSize()) {
            val opened = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
            androidx.compose.runtime.SideEffect { if (safe == SafePhase.Open) opened.set(true) }
            PageSwitch(safe == SafePhase.Open, label = "Safe opens", motion = PageMotion.Open, forward = { _, to -> to }) { open ->
                if (open) {
                    NoScreenshots()
                    CloudFiles(cloud, prefs, CloudSpace.Safe, account, safePlace, safeTrail, leave = { space = CloudSpace.Cloud })
                } else {
                    // The gate leaves as it last was, not blank.
                    val gate = rememberLast(safe.takeIf { it != SafePhase.Open })
                    val shut = remember { opened.get() }
                    QeftoPage {
                        lockedTop()
                        gate?.let { SafeGate(cloud, it, shut) }
                    }
                }
            }
            LockTurn(safe == SafePhase.Open, Modifier.align(Alignment.Center))
        } }
    }
    if (waiting.isNotEmpty() && space == CloudSpace.Safe && safe == SafePhase.Open)
        MoveAcross(cloud, waiting, CloudSpace.Cloud, CloudSpace.Safe, close = { waiting = emptyList() })
}

/**
 * No screenshots or app-switcher previews while the open Safe is on screen. 376: from its first frame to its last, so also
 * while it leaves (it was up to the moment it locked, or Back was pressed).
 */
@Composable
private fun NoScreenshots() {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
        val window = (view.context as? android.app.Activity)?.window
        window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

private fun kotlinx.coroutines.CoroutineScope.cancel() = coroutineContext[kotlinx.coroutines.Job]?.cancel()

private const val HOME = "home"
internal fun dirPlace(id: String) = "dir:$id"

/** rc29: a trail step that returns to the Search tab, this tab then showing the place after it. */
private const val FROM_SEARCH = "search:"

/** The Upload picker's place: "upload:" and the cloud folder files go to (empty: the top of the cloud). */
internal const val UPLOAD = "upload:"

/**
 * The cloud's files (beta34, owner: "make the cloud explorer 100% identical to the file explorer"). A home like the
 * Files side's (the storage card, Kinds, Places) and, from it, the same explorer built from the same pieces
 * (Explorer.kt): the title with what's here, the folder's path, the Name / Size / Date / Type chips with Select and New
 * folder, the same rows, hold to select, the action bar, the More menu, Details, the folder picker, the photo grid and
 * the slide between folders. Only the cloud has: Upload here, the encrypted-or-not note, Save to the phone, Share
 * (downloads first) and the Safe, which is the same explorer behind its lock.
 */
@Composable
internal fun CloudFiles(cloud: Cloud, prefs: Preferences, space: CloudSpace, account: String, placeState: MutableState<String>, trail: PlaceTrail,
    openSafe: () -> Unit = {}, leave: () -> Unit = {}, moveToSafe: (List<String>) -> Unit = {}, toSearch: () -> Unit = {}) {
    var place by placeState
    val safe = space == CloudSpace.Safe
    // beta72 (owner: the Cloud side shows only the cloud): Upload opens the Files browser as a picker ("upload:<folder id>"),
    // a page deeper than where it was opened; Back or an upload returns there.
    var returnTo by rememberSaveable { mutableStateOf(HOME) }
    fun go(from: String, to: String) {
        if (to == place) return
        if (to.startsWith(UPLOAD)) returnTo = from
        // rc29: Back returns here (Places → a backup folder back to this home, not the top of the cloud).
        if (from == place) trail.opened(from)
        place = to
    }
    LaunchedEffect(Unit) { cloud.refresh() }
    fun depth(p: String): Int = when {
        p == HOME -> 0
        // rc37: Photos → Albums → an album or Edit albums, each a page deeper.
        p == ALBUMS -> 2
        p.startsWith(ALBUM_PLACE) || p == ALBUMS_EDIT -> 3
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
        p == ALBUMS -> "kind:photos"
        p.startsWith(ALBUM_PLACE) || p == ALBUMS_EDIT -> ALBUMS
        else -> HOME
    }
    fun up(p: String) {
        val to = trail.back() ?: parentOf(p) ?: return leave()
        if (to.startsWith(FROM_SEARCH)) { place = to.removePrefix(FROM_SEARCH); toSearch(); return }
        place = to
        if (to == HOME) trail.clear()
    }
    BackHandler(!trail.isEmpty || parentOf(place) != null) { up(place) }
    // beta64: into a folder the page comes in from the right; back, from the left (QEFTO's page motion).
    PageSwitch(place, label = "Cloud place", forward = { from, to -> depth(to) >= depth(from) }) { current ->
        when {
            current == HOME -> CloudHomePage(cloud, account, openSafe) { go(current, it) }
            current.startsWith(UPLOAD) -> CloudUploadPicker(cloud, prefs, current.removePrefix(UPLOAD), space) { up(current) }
            // beta77: photo albums' Edit albums and Look-alikes, from the home's Albums section.
            current == ALBUMS_EDIT -> CloudAlbumsEdit(cloud) { up(current) }
            // rc37 (owner: albums inside Photos): the Albums page, from the button beside Photos' title.
            current == ALBUMS && !safe -> CloudAlbums(cloud, open = { go(current, it) }, onBack = { up(current) })
            else -> CloudBrowse(cloud, prefs, space, current, open = { go(current, it) }, up = { up(current) }, moveToSafe = moveToSafe)
        }
    }
}

/** The Files tab's shortcuts across the whole cloud (beta11). */
// beta50 (owner): photos and videos apart, no Backups tile (backed-up folders are under Places).
internal val CLOUD_KINDS = listOf("photos" to msg("Photos"), "videos" to msg("Videos"), "audio" to msg("Audio"), "docs" to msg("Documents"))
internal val BACKUP_FOLDERS = setOf(CameraBackup.FOLDER, CameraBackup.FOLDERS, "App backups", "From phone")

internal fun kindOf(node: CloudNode) = when (node.kind) {
    CloudNode.Kind.Image -> "photos"
    CloudNode.Kind.Video -> "videos"
    CloudNode.Kind.Audio -> "audio"
    else -> "docs"
}
