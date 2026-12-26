// Cloud › Search tab. Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.qefto

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudPhase
import dev.nostafobic.qefto.cloud.resume
import dev.nostafobic.qefto.cloud.signedIn
import dev.nostafobic.qefto.cloud.CloudNode
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.cloud.cover
import dev.nostafobic.qefto.cloud.engineFor
import dev.nostafobic.qefto.cloud.fetchToCache
import dev.nostafobic.qefto.cloud.location
import dev.nostafobic.qefto.cloud.saveAll
import dev.nostafobic.qefto.cloud.search
import dev.nostafobic.qefto.design.EmptyState
import dev.nostafobic.qefto.design.GlassChoiceChip
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.MenuItem
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.PageIntro
import dev.nostafobic.qefto.ui.shell.QeftoLazyPage
import kotlinx.coroutines.launch

/**
 * Finds files and folders in the cloud by name. The Safe isn't searched. rc33 (owner's suggestion 1, N-306/N-307):
 * with two or more accounts, "All accounts" searches every account's cloud at once (waking any that sleep), each result
 * marked with its account; a folder found in another account opens there ([openFolder] gets the account and folder).
 *
 * rc38 (owner: "When I search for a file and hold it, it doesn't select, instead it navigates to its folder … add hold
 * to select feature in search section too … do whatever I want (download, move, share, everything that a normal select
 * option allows)"; N-312): hold a result to pick it (keep the finger down and move to pick a run), tap to pick more;
 * the bars are the explorer's ([CloudSelectionTools]), with More → Show in folder for one pick (what a hold used to
 * do). A selection is one account's: from All accounts, the first pick's ([moveToSafe] gets that account too).
 */
@Composable
internal fun CloudSearchPage(cloud: Cloud, prefs: Preferences, openFolder: (account: String, folder: String) -> Unit,
    moveToSafe: (account: String, ids: List<String>) -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
    var text by rememberSaveable { mutableStateOf("") }
    val accounts = rememberAccounts()
    // Kept while QEFTO runs, so a folder opened in another account leaves Search as it was.
    val everywhere by SearchWhere.all.collectAsState()
    val all = everywhere && accounts.size > 1
    // The account on screen first, then the others in their order.
    val clouds = remember(accounts, all, cloud) {
        if (all) listOf(cloud) + accounts.filter { it != cloud.accountId }.map { Cloud.of(context, it) }.filter { it.signedIn } else listOf(cloud)
    }
    LaunchedEffect(clouds) { clouds.forEach { it.resume() } }
    // Any account's folders or opening changing searches again.
    val changed by remember(clouds) {
        kotlinx.coroutines.flow.combine(clouds.flatMap { listOf(it.version, it.phase) }) { it.contentHashCode() }
    }.collectAsState(0)
    val results = remember(text, changed, clouds) { searchClouds(clouds, text) }
    // The other accounts still opening (the one on screen is first in the list).
    val waking = remember(changed, clouds) { clouds.drop(1).count { it.phase.value !is CloudPhase.Ready } }
    val install = rememberInstaller()
    val viewer = rememberImageViewer()
    val page = dev.nostafobic.qefto.design.LocalPagePlace.current
    val fly = dev.nostafobic.qefto.design.LocalFlyFx.current
    val bounds = remember { HashMap<String, androidx.compose.ui.geometry.Rect>() }
    fun keyOf(owner: Cloud, node: CloudNode) = owner.accountId + ":" + node.id
    /** 2.2.1: a photo opens in Qefto's viewer, as in the explorer, swiping through the others it found; it went to another app. */
    fun showPictures(owner: Cloud, node: CloudNode) {
        val pictures = results.filter { it.second.kind == CloudNode.Kind.Image }
        viewer.show(pictures.map { (from, n) ->
            cloudPhoto(context, scope, from, n, CloudSpace.Cloud, keyOf(from, n)) {
                fly.fly(R.drawable.ic_download, "tab:cloud-backup")
                val where = prefs.destination.label
                from.saveAll(listOf(n to emptyList()), prefs.destination, CloudSpace.Cloud) { r -> savedNote(r, where)?.let { (text, error) -> toast.show(text, error = error) } }
            }
        }, pictures.indexOfFirst { keyOf(it.first, it.second) == keyOf(owner, node) }.coerceAtLeast(0), boundsOf = { bounds[it] }, page = page)
    }

    // rc38 (N-312): hold to select. [selected] holds node ids of [account]'s cloud ([selCloud]; null: none picked yet,
    // so the account on screen's results can be swept).
    var selecting by rememberSaveable { mutableStateOf(false) }
    val selected = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var account by rememberSaveable { mutableStateOf<String?>(null) }
    fun stop() { selecting = false; selected.clear(); account = null }
    val selCloud = clouds.firstOrNull { it.accountId == (account ?: cloud.accountId) } ?: cloud
    val mine = results.filter { it.first.accountId == selCloud.accountId }.map { it.second }
    PruneSelection(selected, mine.map { it.id })
    LaunchedEffect(selected.isEmpty()) { if (selected.isEmpty()) account = null }
    BackHandler(selecting) { stop() }
    // Switching between this account and all of them ends a selection (its account may leave the list).
    LaunchedEffect(all) { if (selecting) stop() }
    // The keyboard goes, so the selection's bar shows.
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(selecting) { if (selecting) { focus.clearFocus(); keyboard?.hide() } }
    /** Picks or drops [node] of [from]'s cloud; a selection stays in one account. */
    fun pick(from: Cloud, node: CloudNode) {
        if (selected.isNotEmpty() && from.accountId != selCloud.accountId) {
            toast.show(tr("Pick from one account at a time: your picks are in {}'s cloud.", selCloud.profile.value?.at() ?: tr("another account")))
            return
        }
        account = from.accountId
        if (node.id in selected) { selected.remove(node.id); dev.nostafobic.qefto.design.QeftoHaptics.tick(view) }
        else { selected.add(node.id); dev.nostafobic.qefto.design.QeftoHaptics.select(view) }
    }
    fun hold(from: Cloud, node: CloudNode) {
        if (selecting) { pick(from, node); return }
        selecting = true; account = from.accountId; selected.add(node.id)
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val drag = rememberDragSelect(selected, { selecting }) { mine.map { SweepEntry(selCloud.accountId + ":" + it.id, listOf(it.id)) } }
    val index = selCloud.engineFor(CloudSpace.Cloud)?.index
    // Move's folder picker starts where the picks are when they're all in one folder.
    val here = selected.mapNotNull { index?.get(it)?.parent }.distinct().singleOrNull() ?: CloudIndex.ROOT
    val one = selected.singleOrNull()?.let { index?.get(it) }

    QeftoLazyPage(Modifier.dragSelect(drag, listState), state = listState) {
        item(key = "title") {
            LargeTitle(tr("Search"), trailing = accountChip(), intro = PageIntro("cloud.search", if (all) tr("Find anything in all your accounts' clouds by its name. The Safes aren't searched.")
                else tr("Find anything in your cloud by its name. The Safe isn't searched.")))
        }
        item(key = "field") {
            GlassField(text, { text = it.take(80) }, Modifier.fillMaxWidth(), placeholder = tr("File or folder name"), leading = R.drawable.ic_search,
                trailing = if (text.isNotEmpty()) ({ dev.nostafobic.qefto.design.PlainIconButton(R.drawable.ic_close, tr("Clear"), { text = "" }) }) else null)
        }
        if (accounts.size > 1) item(key = "where") {
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                GlassChoiceChip(tr("This account"), !all, { SearchWhere.all.value = false })
                GlassChoiceChip(tr("All accounts"), all, { SearchWhere.all.value = true })
            }
        }
        if (all && waking > 0 && text.isNotBlank()) item(key = "waking") { Note(if (waking == 1) tr("Opening 1 more account…") else tr("Opening {} more accounts…", waking), modifier = Modifier.animateItem()) }
        when {
            text.isBlank() -> item(key = "hint") { EmptyState(R.drawable.ic_search, if (all) tr("Search all your clouds") else tr("Search your cloud"), tr("Names are searched on this phone; nothing is sent to Telegram."), Modifier.animateItem()) }
            results.isEmpty() -> item(key = "none") { EmptyState(R.drawable.ic_search, tr("No matches"), (if (all) tr("Nothing in your clouds is called anything like \"{}\".", text) else tr("Nothing in your cloud is called anything like \"{}\".", text)), Modifier.animateItem()) }
            else -> {
            item(key = "count") { Note(if (results.size == 1) tr("1 match") else tr("{} matches", results.size), modifier = Modifier.animateItem()) }
            // beta78 (owner: lists): rows slide into place, and out when they go, the others closing the gap.
            cardItems(results, key = { it.first.accountId + ":" + it.second.id }) { (owner, node) ->
                Box(Modifier.dragSelectable(drag, owner.accountId + ":" + node.id)) {
                // beta34: the explorer's row, with where it is as the second line (like the Files side's search).
                // rc33: from all accounts, the account first. rc38: holding a result picks it (it opened its folder).
                val where = owner.location(CloudSpace.Cloud, node)
                CloudEntryRow(node, 0, CloudSpace.Cloud, selecting = selecting, selected = owner.accountId == account && node.id in selected.asSet(),
                    detail = if (all) (owner.profile.value?.at() ?: tr("Account")) + " · " + where else where,
                    thumb = if (node.thumb != null || node.kind == CloudNode.Kind.Audio) ({ owner.cover(node, CloudSpace.Cloud) }) else null, onClick = {
                        if (selecting) pick(owner, node)
                        else if (node.folder) openFolder(owner.accountId, node.id)
                        else if (node.kind == CloudNode.Kind.Image) showPictures(owner, node)
                        // beta32: a song found by search streams too (beta33: and a video).
                        else if (node.kind == CloudNode.Kind.Audio || node.kind == CloudNode.Kind.Video)
                            PlayerActivity.open(context, listOf(dev.nostafobic.qefto.cloud.CloudStreams.uri(CloudSpace.Cloud, node, owner.accountId)), listOf(node.name))
                        else scope.launch {
                            runCatching {
                                val file = owner.fetchToCache(node)
                                if (dev.nostafobic.qefto.files.ApkInstaller.installable(node.name)) install(file, node.name.substringBeforeLast('.'))
                                else if (node.kind == CloudNode.Kind.Video || node.kind == CloudNode.Kind.Audio)
                                    PlayerActivity.open(context, listOf(GrabFiles.uriFor(context, file)), listOf(node.name))
                                else GrabFiles.open(context, GrabFiles.uriFor(context, file), node.name)
                            }.onFailure { if (it !is kotlinx.coroutines.CancellationException) toast.show(it.message?.let(::told) ?: tr("Couldn't open {}.", node.name), error = true) }
                        }
                    }, onLongClick = { hold(owner, node) }, bounds = { bounds[keyOf(owner, node)] = it })
                }
            }
            }
        }
    }
    CloudSelectionTools(selCloud, prefs, CloudSpace.Cloud, selecting, selected, ::stop, shown = mine, here = here,
        moveToSafe = { ids -> moveToSafe(selCloud.accountId, ids) },
        openElsewhere = { node ->
            scope.launch {
                runCatching { openGrowing(view, GrabFiles.uriFor(context, selCloud.fetchToCache(node)), node.name, null) }
                    .onFailure { if (it !is kotlinx.coroutines.CancellationException) toast.show(it.message?.let(::told) ?: tr("Couldn't open {}.", node.name), error = true) }
            }
        },
        extra = listOfNotNull(one?.let { node ->
            MenuItem(R.drawable.ic_folder, tr("Show in folder")) { val from = selCloud.accountId; stop(); openFolder(from, node.parent) }
        }))
}

/** rc33: whether Search looks in all accounts (while QEFTO runs; a switch of account keeps it). */
private object SearchWhere { val all = kotlinx.coroutines.flow.MutableStateFlow(false) }

/**
 * rc33: [text] in each of [clouds]' main cloud (not the Safes), folders first, then the newest; each result with the
 * cloud it's in. At most 300, like one account's search.
 */
internal fun searchClouds(clouds: List<Cloud>, text: String): List<Pair<Cloud, CloudNode>> =
    clouds.flatMap { c -> c.search(text).filter { it.first == CloudSpace.Cloud }.map { c to it.second } }
        .sortedWith(compareBy<Pair<Cloud, CloudNode>> { !it.second.folder }.thenByDescending { it.second.modified }).take(300)
