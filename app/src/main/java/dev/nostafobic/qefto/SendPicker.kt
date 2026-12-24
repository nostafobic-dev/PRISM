package dev.nostafobic.qefto

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.EmptyState
import dev.nostafobic.qefto.design.GlassField
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.PlainIconButton
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.SkeletonVideoCards
import dev.nostafobic.qefto.design.Unfold
import dev.nostafobic.qefto.design.WarningNote
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.skeleton
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.files.AppBackup
import dev.nostafobic.qefto.files.Category
import dev.nostafobic.qefto.files.FileKind
import dev.nostafobic.qefto.files.FileSort
import dev.nostafobic.qefto.files.InstalledApp
import dev.nostafobic.qefto.files.PhoneFile
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.ui.shell.QeftoLazyGridPage
import dev.nostafobic.qefto.ui.shell.QeftoLazyPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/*
 * Hub › Share › Send, one place of its explorer (2.1.1, N-398; the owner: "images show like a list, not grid box shaped.
 * Same for videos", "There's no filtering option(name/date/size etc), no search option either"): photos are the grid of
 * Files › Images (days, a day's circle, a sideways drag to pick a run), videos its cards two to a row, the rest rows.
 * Each has the lists' own Sort and a search that opens under it.
 */

/** Something picked to send, kept while you walk through kinds and folders. */
internal sealed interface Pick {
    val key: String
    data class OnPhone(val file: PhoneFile) : Pick { override val key get() = key(file.path) }
    data class App(val app: InstalledApp) : Pick { override val key get() = "a:" + app.pkg }
    companion object { fun key(path: String) = "f:$path" }
}

/** The places' own kinds of order: photos, videos, documents and APKs newest first, folders and apps by name. */
internal fun startSort(place: String) = if (place.startsWith("cat:")) FileSort("date", descending = true) else FileSort()

/** Whose sort a [place] shares: every kind of file has its own, the folders one between them. */
internal fun sortOwner(place: String) = if (place.startsWith("dir:")) "dir:" else place

internal fun sortedApps(apps: List<InstalledApp>, sort: FileSort, words: String): List<InstalledApp> {
    val order = when (sort.by) {
        "size" -> compareBy<InstalledApp> { it.size }
        "date" -> compareBy { it.installed }
        else -> compareBy { it.label.lowercase() }
    }
    val found = if (words.isBlank()) apps else apps.filter { it.label.contains(words.trim(), ignoreCase = true) || it.pkg.contains(words.trim(), ignoreCase = true) }
    return found.sortedWith(if (sort.descending) order.reversed() else order)
}

/**
 * One place: the page's [top] (its title, who gets it, what's being sent), then the place's name, Sort and Search, and
 * what's in it. [open] goes into a folder, [toggle] picks or drops one thing; [picks] is everything picked anywhere.
 */
@Composable
internal fun SendPlace(place: String, title: String, granted: Boolean, sort: FileSort, onSort: (FileSort) -> Unit, picks: SnapshotStateMap<String, Pick>,
    picked: () -> Unit, toggle: (Pick) -> Unit, open: (String) -> Unit, back: () -> Unit, top: List<Pair<String, @Composable () -> Unit>>) {
    val context = LocalContext.current
    var finding by rememberSaveable { mutableStateOf(false) }
    var words by rememberSaveable { mutableStateOf("") }
    fun find(on: Boolean) { finding = on; if (!on) words = "" }
    BackHandler(finding) { find(false) }

    val all by produceState<List<PhoneFile>?>(null, granted) {
        value = when {
            place == SEND_APPS || !granted -> emptyList()
            place.startsWith("dir:") -> PhoneFiles.list(File(place.removePrefix("dir:")), false, FileSort())
            else -> PhoneFiles.category(context, Category.valueOf(place.removePrefix("cat:")), startSort(place), false)
        }
    }
    val files by produceState<List<PhoneFile>?>(null, all, sort.key, words) {
        val here = all ?: return@produceState
        val text = words.trim()
        value = withContext(Dispatchers.Default) {
            if (text.isEmpty()) return@withContext PhoneFiles.sorted(here, sort)
            val named = here.filter { it.name.contains(text, ignoreCase = true) }
            // In a folder, what's in the folders under it too.
            val below = if (!place.startsWith("dir:") || text.length < 2) emptyList() else {
                delay(220)
                val root = place.removePrefix("dir:").trimEnd('/') + "/"
                PhoneFiles.search(context, text, false).filter { it.path.startsWith(root) }
            }
            PhoneFiles.sorted((named + below).distinctBy { it.path }, sort)
        }
    }
    val installed by produceState<List<InstalledApp>?>(null) { if (place == SEND_APPS) value = AppBackup.apps(context, false) }
    val apps = remember(installed, sort, words) { installed?.let { sortedApps(it, sort, words) } }
    val count = if (place == SEND_APPS) apps?.size else files?.size

    val head: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(R.drawable.ic_chevron_back, tr("Back"), back)
                Column(Modifier.weight(1f)) {
                    QeftoText(title, style = Qefto.type.title)
                    Note(when {
                        count == null -> tr("Loading…")
                        words.isNotBlank() -> if (count == 1) tr("1 match") else tr("{} matches", count)
                        place.startsWith("dir:") -> tr("Tap a file to pick it. Hold a folder to send all of it.")
                        else -> tr("{} · tap to pick", count)
                    })
                }
            }
            if (place != SEND_APPS && !granted) WarningNote(tr("Allow Qefto to see your files first (on the previous screen)."))
            else Unfold(finding, gap = QeftoSpace.s, above = {
                SortBar(sort, onSort, false, null, null,
                    listOf(if (finding) ExplorerTool(R.drawable.ic_close, tr("Close search")) { find(false) } else ExplorerTool(R.drawable.ic_search, tr("Search")) { find(true) }),
                    if (place == SEND_APPS) SORTS.filter { it.first != "type" } else SORTS)
            }) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { if (words.isEmpty()) runCatching { focus.requestFocus() } }
                GlassField(words, { words = it.take(80) }, Modifier.fillMaxWidth().focusRequester(focus), placeholder = tr("Search"), leading = R.drawable.ic_search,
                    trailing = if (words.isNotEmpty()) ({ PlainIconButton(R.drawable.ic_close, tr("Clear"), { words = "" }) }) else null)
            }
        }
    }
    val nothing: @Composable () -> Unit = {
        if (words.isNotBlank()) EmptyState(R.drawable.ic_search, tr("No matches"), tr("Nothing here is called anything like \"{}\".", words.trim()))
        else EmptyState(R.drawable.ic_folder, tr("Nothing here"), tr("This place has no files."))
    }

    if (place == "cat:${Category.Images.name}") {
        PhotoPicker(files, sort, picks, picked, top, head, nothing)
        return
    }
    val videos = place == "cat:${Category.Videos.name}"
    QeftoLazyPage {
        top.forEach { (key, part) -> item(key = key) { part() } }
        item(key = "where") { head() }
        when {
            // 374: rows stand in while the list is read, as in Files (it was a bar across the top that came and went, moving the rest).
            count == null -> if (videos) items(3, key = { "loading-$it" }) { SkeletonVideoCards(it) } else cardSkeleton(8)
            count == 0 -> if (granted || place == SEND_APPS) item(key = "none") { nothing() }
            place == SEND_APPS -> cardItems(apps.orEmpty(), key = { "a:" + it.pkg }) { app ->
                val pick = Pick.App(app)
                ExplorerRow(app.label, listOf(app.version.takeIf { it.isNotBlank() }?.let { "v$it" }, num(Formatter.formatShortFileSize(context, app.size)),
                    if (app.split) tr("in parts") else null).filterNotNull().joinToString(" · "), R.drawable.ic_apps, folder = false, selecting = true,
                    selected = pick.key in picks, onClick = { toggle(pick) }, thumbKey = app.pkg, thumb = { AppBackup.icon(context, app) })
            }
            videos -> videoRows(files.orEmpty(), { it.path }) { file, modifier, _ ->
                val pick = Pick.OnPhone(file)
                VideoCard(file.asLibraryItem(), modifier, selected = pick.key in picks, onClick = { toggle(pick) }, onHold = null)
            }
            else -> cardItems(files.orEmpty(), key = { "f:" + it.path }) { file ->
                val pick = Pick.OnPhone(file)
                FileRow(file, starred = false, selecting = true, selected = pick.key in picks,
                    onClick = { if (file.folder) open("dir:" + file.path) else toggle(pick) }, backedUp = false,
                    // A match from a folder below says where it is.
                    detail = if (words.isNotBlank() && place.startsWith("dir:")) file.path.removePrefix(PhoneFiles.root.path).trimStart('/').substringBeforeLast('/', tr("Internal storage")) else null,
                    onLongClick = if (file.folder) ({ toggle(pick) }) else null)
            }
        }
    }
}

/** Photos to send, as Files › Images shows them: three to a row under their days, with a circle on each and on each day. */
@Composable
private fun PhotoPicker(files: List<PhoneFile>?, sort: FileSort, picks: SnapshotStateMap<String, Pick>, picked: () -> Unit,
    top: List<Pair<String, @Composable () -> Unit>>, head: @Composable () -> Unit, nothing: @Composable () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val here by rememberUpdatedState(remember(files) { files.orEmpty().associateBy { it.path } })
    // The grid's touch picks in a list of its own, of the photos on show; what's picked elsewhere stays out of its reach.
    val chosen = remember { mutableStateListOf<String>() }
    LaunchedEffect(Unit) {
        snapshotFlow { picks.keys.mapNotNull { key -> key.removePrefix(Pick.key("")).takeIf { it in here } } }.collect { now ->
            if (now.toSet() != chosen.toSet()) { chosen.clear(); chosen.addAll(now) }
        }
    }
    LaunchedEffect(Unit) {
        var before = emptySet<String>()
        snapshotFlow { chosen.toSet() }.collect { now ->
            (before - now).forEach { if (it in here) picks.remove(Pick.key(it)) }
            val new = (now - before).mapNotNull { here[it] }.filter { Pick.key(it.path) !in picks }
            if (new.isNotEmpty()) { picked(); new.forEach { file -> Pick.OnPhone(file).let { picks[it.key] = it } } }
            before = now
        }
    }
    val pictures = rememberMediaGroups(files, grouped = sort.by == "date") {
        files.orEmpty().map { f -> GridTile(f.path, f.modified, f.kind == FileKind.Video, f.name) { PhoneFiles.thumbnail(context, f) } }
    }
    val state = rememberLazyGridState()
    val touch = rememberMediaGridTouch(state, rememberCoroutineScope())
    val edge = with(LocalDensity.current) { 96.dp.toPx() }
    QeftoLazyGridPage(Modifier.imePadding().mediaGridTouch(touch, chosen, { true }, {}, open = { _, _ -> }, edge = edge, view = view), state = state) {
        // As far apart as on the other places' pages, so nothing over the photos moves between them (the grid's own gap is 4 dp).
        item(key = "top", span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.l)) { top.forEach { (_, part) -> part() } }
        }
        item(key = "where", span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.padding(top = QeftoSpace.m, bottom = if (pictures.grouped) 0.dp else QeftoSpace.s)) { head() }
        }
        when {
            files == null -> items(18, key = { "loading-$it" }) { Box(Modifier.aspectRatio(1f).skeleton(RoundedCornerShape(12.dp))) }
            files.isEmpty() -> item(key = "none", span = { GridItemSpan(maxLineSpan) }) { nothing() }
            else -> mediaTiles(pictures, selecting = true, selected = chosen, touch = touch,
                tap = { tile -> if (!chosen.remove(tile.key)) chosen.add(tile.key) }, hold = {})
        }
    }
}
