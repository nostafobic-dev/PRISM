package dev.nostafobic.prism

import android.graphics.Bitmap
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.GlassProgress
import dev.nostafobic.prism.design.GlassToggle
import dev.nostafobic.prism.design.MenuItem
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.PlainIconButton
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismMotion
import dev.nostafobic.prism.design.PrismRadius
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.SectionTitle
import dev.nostafobic.prism.design.entrance
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.design.prismClickable
import dev.nostafobic.prism.design.prismCombinedClickable
import dev.nostafobic.prism.photos.Album
import dev.nostafobic.prism.photos.AlbumSet
import dev.nostafobic.prism.photos.PhotoAlbums
import dev.nostafobic.prism.ui.shell.LargeTitle
import dev.nostafobic.prism.ui.shell.PrismPage

/*
 * Photo albums on screen (beta77, N-170), shared by the Files and Cloud sides: the Albums section of each home, the
 * album tiles, Edit albums, Move to album and the look-alike groups. The sides feed them their own pictures.
 */

/** The place an album opens at, in both sides' browsers. */
internal const val ALBUM_PLACE = "album:"
internal const val ALBUMS_EDIT = "albums:edit"

@DrawableRes internal fun albumIcon(key: String) = when (Album.of(key)) {
    Album.Selfies -> R.drawable.ic_selfie
    Album.People -> R.drawable.ic_people
    Album.Pets -> R.drawable.ic_paw
    Album.Food -> R.drawable.ic_food
    Album.Nature -> R.drawable.ic_nature
    Album.City -> R.drawable.ic_city
    Album.Things -> R.drawable.ic_home
    Album.Screenshots -> R.drawable.ic_screenshot
    Album.Documents -> R.drawable.ic_doc
    null -> R.drawable.ic_albums
}

/** One album on a home: [cover] loads its newest picture (keyed by [coverKey]). */
internal class AlbumCard(val key: String, val title: String, val count: Int, val coverKey: Any?, val cover: (suspend () -> Bitmap?)?)

internal fun itemsLabel(n: Int) = if (n == 1) "1 item" else "$n items"

/**
 * The Albums section of a home. Off: what sorting does, and Sort photos. Sorting: real progress (done of total) and
 * Stop; albums fill in as it goes. Then the albums with something in them (and the user's own), two to a row, and
 * Edit albums. [where] finishes "PRISM looks at each photo and video …".
 */
@Composable
internal fun AlbumsSection(work: PhotoAlbums.Work, cards: List<AlbumCard>, where: String, onSort: () -> Unit, onStop: () -> Unit,
    onEdit: () -> Unit, open: (String) -> Unit, extra: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { GroupLabel("Albums") }
        // rc27: the button keeps its 48 dp to touch, but the row is only as tall as the label, so Albums sits as close
        // to its cards as Kinds does to its tiles (the button's height pushed the label up into the gap above).
        if (work != PhotoAlbums.Work.Off) PlainIconButton(R.drawable.ic_edit, "Edit albums", onEdit, Modifier.layout { m, c ->
            val button = m.measure(c.copy(minHeight = 0))
            val row = LABEL_ROW.roundToPx()
            layout(button.width, row) { button.place(0, (row - button.height) / 2) }
        })
    }
    when (work) {
        PhotoAlbums.Work.Off -> GlassPanel {
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(PrismColors.Well), contentAlignment = Alignment.Center) {
                    PrismIcon(R.drawable.ic_albums, null, size = 20.dp, tint = PrismColors.White)
                }
                SectionTitle("Sort into albums", "Selfies, people, pets, food, nature, places, things, documents and screenshots.", Modifier.weight(1f))
            }
            Note("PRISM looks at each photo $where. Nothing is sent anywhere to recognise them, and you can move, rename or hide albums.")
            GlassButton("Sort photos", onSort, Modifier.fillMaxWidth(), icon = R.drawable.ic_albums, kind = ButtonKind.Primary)
        }
        is PhotoAlbums.Work.Sorting -> GlassPanel {
            Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
                SectionTitle("Sorting photos")
                // beta78: the count rolls over as photos are sorted.
                dev.nostafobic.prism.design.RollingText("${work.done} of ${work.total}", style = Prism.type.callout)
            }
            GlassProgress(if (work.total > 0) work.done.toFloat() / work.total else null, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
                Note("Albums fill in as it goes. You can keep using PRISM.", modifier = Modifier.weight(1f))
                GlassButton("Stop", onStop, icon = dev.nostafobic.prism.R.drawable.ic_stop, kind = ButtonKind.Danger)
            }
        }
        is PhotoAlbums.Work.Failed -> GlassPanel {
            SectionTitle("Albums couldn't be sorted", work.message)
            GlassButton("Try again", onSort, icon = R.drawable.ic_albums, kind = ButtonKind.Secondary)
        }
        is PhotoAlbums.Work.Ready -> if (work.left > 0) Row(Modifier.fillMaxWidth().padding(horizontal = PrismSpace.xs),
            horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Note("${itemsLabel(work.left)} not in an album yet", modifier = Modifier.weight(1f))
            GlassButton("Sort now", onSort, icon = dev.nostafobic.prism.R.drawable.ic_albums, kind = ButtonKind.Secondary)
        }
    }
    if (work != PhotoAlbums.Work.Off) {
        if (cards.isEmpty() && work is PhotoAlbums.Work.Ready) Note("No photos or videos here yet.", modifier = Modifier.padding(horizontal = PrismSpace.xs))
        cards.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m)) {
                pair.forEach { card -> AlbumTile(card, Modifier.weight(1f)) { open(ALBUM_PLACE + card.key) } }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
        extra()
    }
}

/**
 * An album: its newest picture (or its icon while there's none), name and how many. rc27 (owner: box-shaped buttons
 * look cheap; compact them): the picture fills the card's top edge to edge, wider and shorter (it sat inset in a frame,
 * a box in a box), with the name and count under it.
 */
@Composable
internal fun AlbumTile(card: AlbumCard, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PrismRadius.tile)
    Column(
        modifier.entrance().prismClickable(label = "Open ${card.title}, ${itemsLabel(card.count)}", shape = shape, lift = true, onClick = onClick)
            .glass(shape, Prism.glass, button = true),
    ) {
        val cover by produceState<Bitmap?>(null, card.coverKey) { value = card.cover?.invoke() }
        // The picture's slot is the same size before and after it loads.
        Box(Modifier.fillMaxWidth().aspectRatio(ALBUM_COVER_RATIO).background(PrismColors.Well), contentAlignment = Alignment.Center) {
            val image = cover
            if (image != null) dev.nostafobic.prism.design.FadeInImage(image, Modifier.fillMaxSize())
            else PrismIcon(albumIcon(card.key), null, size = 28.dp, tint = PrismColors.Silver)
        }
        Column(Modifier.padding(horizontal = PrismSpace.m, vertical = PrismSpace.s + PrismSpace.xxs)) {
            PrismText(card.title, style = Prism.type.headline, maxLines = 1)
            dev.nostafobic.prism.design.RollingText(itemsLabel(card.count))
        }
    }
}

/** rc27: how tall a section label's row is when a button sits at its end. */
internal val LABEL_ROW = 24.dp

/** rc27: an album's picture, as wide as its card and this much wider than tall (1.3 before, inset in a frame). */
internal const val ALBUM_COVER_RATIO = 1.6f

/** The albums a home shows: sorted ones with something in them, the user's own always, hidden ones never. */
internal fun albumCards(set: AlbumSet, counts: Map<String, Int>, cover: (String) -> Pair<Any?, (suspend () -> Bitmap?)?>): List<AlbumCard> =
    set.shown().filter { (counts[it] ?: 0) > 0 || set.isCustom(it) }.map { key ->
        val (coverKey, load) = cover(key)
        AlbumCard(key, set.label(key), counts[key] ?: 0, coverKey, load)
    }

/**
 * Edit albums (both sides share the list): rename any album, hide the ones you don't want on the homes, make your own
 * and remove those. Hidden albums keep their pictures; a removed album's pictures go back where they were sorted.
 */
@Composable
internal fun AlbumsEditPage(counts: Map<String, Int>, onBack: () -> Unit, side: String = "phone", onFolders: ((String) -> Unit)? = null,
    onSortAgain: (() -> Unit)? = null) {
    val context = LocalContext.current
    val set by PhotoAlbums.albums.collectAsState()
    var renaming by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    PrismPage {
        LargeTitle("Edit albums", "Names, which albums show, and your own. The Files and Cloud sides share them.", onBack = onBack)
        GlassPanel(spacing = PrismSpace.xs, contentPadding = androidx.compose.foundation.layout.PaddingValues(PrismSpace.s)) {
            set.all().forEach { key ->
                // beta79: an album of your own shows the folders that fill it on this side.
                val feeds = set.folders[key].orEmpty().filter { it.startsWith("$side:") }.map { it.removePrefix("$side:").substringAfterLast('/').ifBlank { "Internal storage" } }
                AlbumEditRow(key, set.label(key), counts[key] ?: 0, key !in set.hidden, set.isCustom(key), feeds,
                    onShow = { on -> PhotoAlbums.edit(context) { it.show(key, on) } },
                    onRename = { renaming = key }, onRemove = { removing = key }, onFolders = onFolders?.let { f -> { f(key) } })
            }
        }
        GlassButton("New album", { adding = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_add, kind = ButtonKind.Secondary)
        // beta79 (owner: "there is no new sorting option"): sort every photo again with the current rules.
        if (onSortAgain != null) GlassButton("Sort again", onSortAgain, Modifier.fillMaxWidth(), icon = R.drawable.ic_albums, kind = ButtonKind.Secondary)
        Note("Hidden albums keep their photos. To put a photo in another album, hold it in an album, then More → Move to album. Your own albums can also fill themselves from folders (the folder button). Sort again sorts every photo afresh; photos you moved stay where you put them.")
    }
    renaming?.let { key ->
        NameDialog("Rename album", set.label(key), "Rename", { renaming = null }) { name ->
            renaming = null
            PhotoAlbums.edit(context) { it.rename(key, name) }
        }
    }
    if (adding) NameDialog("New album", "", "Create", { adding = false }) { name ->
        adding = false
        val key = PhotoAlbums.add(context, name)
        // beta79: a new album goes straight on to the folders that can fill it (Back leaves it empty).
        onFolders?.invoke(key)
    }
    removing?.let { key ->
        dev.nostafobic.prism.design.GlassDialog({ removing = null }, "Remove ${set.label(key)}?", actions = {
            GlassButton("Cancel", { removing = null }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
            GlassButton("Remove", { removing = null; PhotoAlbums.remove(context, key) }, icon = dev.nostafobic.prism.R.drawable.ic_trash, kind = ButtonKind.Danger)
        }) { Note("Its photos stay on the phone and in the cloud, back in the albums they were sorted into.") }
    }
}

@Composable
private fun AlbumEditRow(key: String, name: String, count: Int, shown: Boolean, custom: Boolean, feeds: List<String>, onShow: (Boolean) -> Unit,
    onRename: () -> Unit, onRemove: () -> Unit, onFolders: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = PrismSpace.xs, vertical = PrismSpace.xxs),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(PrismColors.Well).graphicsLayer { alpha = if (shown) 1f else 0.5f },
            contentAlignment = Alignment.Center) {
            PrismIcon(albumIcon(key), null, size = 20.dp, tint = PrismColors.White)
        }
        Column(Modifier.weight(1f)) {
            PrismText(name, style = Prism.type.headline, maxLines = 1, color = if (shown) PrismColors.White else PrismColors.Muted)
            Note(listOfNotNull(if (shown) null else "Hidden", itemsLabel(count),
                feeds.takeIf { it.isNotEmpty() }?.let { "from " + it.joinToString(", ") }).joinToString(" · "))
        }
        if (custom && onFolders != null) PlainIconButton(R.drawable.ic_folder, "Folders for $name", onFolders)
        PlainIconButton(R.drawable.ic_edit, "Rename $name", onRename)
        if (custom) PlainIconButton(R.drawable.ic_trash, "Remove $name", onRemove)
        GlassToggle(shown, onShow, Modifier.semantics { contentDescription = "Show $name" })
    }
}

/** Move to album: the albums (the current one left out) and New album…, as the explorer's small menu. */
@Composable
internal fun MoveToAlbumMenu(current: String?, dismiss: () -> Unit, move: (String) -> Unit) {
    val context = LocalContext.current
    val set by PhotoAlbums.albums.collectAsState()
    var naming by remember { mutableStateOf(false) }
    // The menu closes itself before it runs the item's action: whether to close here is decided after both.
    var closing by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(closing, naming) { if (closing && !naming) dismiss() }
    if (naming) NameDialog("New album", "", "Create", dismiss) { name -> move(PhotoAlbums.add(context, name)); dismiss() }
    else dev.nostafobic.prism.design.GlassMenu(
        set.shown().filter { it != current }.map { key -> MenuItem(albumIcon(key), set.label(key)) { move(key) } } +
            MenuItem(R.drawable.ic_add, "New album…") { naming = true },
        onDismiss = { closing = true })
}

/**
 * Settings › Photo albums: whether albums are on for [side], how many are sorted, and Forget albums (turns them off and
 * deletes what was sorted on this phone; the photos themselves stay).
 */
@Composable
internal fun PhotoAlbumsSettings(side: PhotoAlbums.Side, sortAgain: (() -> Unit)? = null) {
    val context = LocalContext.current
    val toast = dev.nostafobic.prism.design.LocalToast.current
    androidx.compose.runtime.LaunchedEffect(Unit) { PhotoAlbums.load(context) }
    val shelf = PhotoAlbums.shelf(side)
    val work by shelf.work.collectAsState()
    val version by shelf.version.collectAsState()
    var forgetting by remember { mutableStateOf(false) }
    val sorted = remember(version) { shelf.sortedCount() }
    dev.nostafobic.prism.design.SectionCard("Photo albums", detail = if (work == PhotoAlbums.Work.Off) "Off" else "On · ${itemsLabel(sorted)} sorted",
        icon = R.drawable.ic_albums) {
        Note(if (side == PhotoAlbums.Side.Phone) "Photos are recognised on this phone; what PRISM saw is kept in its private storage here. New photos are sorted as they arrive, even while PRISM is closed."
            else "Photos are recognised on this phone from their small previews; what PRISM saw is kept here, encrypted. The Safe is never sorted.")
        if (work != PhotoAlbums.Work.Off) dev.nostafobic.prism.design.ButtonRow {
            if (sortAgain != null) GlassButton("Sort again", sortAgain, Modifier.weight(1f), icon = R.drawable.ic_albums, kind = ButtonKind.Secondary)
            GlassButton("Forget albums", { forgetting = true }, Modifier.weight(1f), icon = R.drawable.ic_trash, kind = ButtonKind.Danger)
        }
    }
    if (forgetting) dev.nostafobic.prism.design.GlassDialog({ forgetting = false }, "Forget albums?", actions = {
        GlassButton("Cancel", { forgetting = false }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Forget", {
            forgetting = false
            PhotoAlbums.forget(context, side)
            toast.show("Albums are off. Your photos weren't touched.")
        }, kind = ButtonKind.Danger)
    }) { Note("Albums turn off and what PRISM sorted here is deleted, with your moves. Your photos stay where they are. Sort photos turns them on again.") }
}
