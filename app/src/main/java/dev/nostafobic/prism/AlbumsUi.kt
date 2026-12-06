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
internal const val LOOKALIKES = "lookalikes"

@DrawableRes internal fun albumIcon(key: String) = when (Album.of(key)) {
    Album.Selfies -> R.drawable.ic_selfie
    Album.People -> R.drawable.ic_people
    Album.Pets -> R.drawable.ic_paw
    Album.Food -> R.drawable.ic_food
    Album.Nature -> R.drawable.ic_nature
    Album.City -> R.drawable.ic_city
    Album.Things -> R.drawable.ic_home
    Album.Screenshots -> R.drawable.ic_screenshot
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
        if (work != PhotoAlbums.Work.Off) PlainIconButton(R.drawable.ic_edit, "Edit albums", onEdit)
    }
    when (work) {
        PhotoAlbums.Work.Off -> GlassPanel {
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(PrismColors.Well), contentAlignment = Alignment.Center) {
                    PrismIcon(R.drawable.ic_albums, null, size = 20.dp, tint = PrismColors.White)
                }
                SectionTitle("Sort into albums", "Selfies, people, pets, food, nature, places, things and screenshots.", Modifier.weight(1f))
            }
            Note("PRISM looks at each photo and video $where. Nothing is sent anywhere to recognise them, and you can move, rename or hide albums.")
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
            GlassButton("Sort now", onSort, icon = dev.nostafobic.prism.R.drawable.ic_albums, kind = ButtonKind.Quiet)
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

/** An album: its newest picture (or its icon while there's none), name and how many. */
@Composable
internal fun AlbumTile(card: AlbumCard, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(PrismRadius.tile)
    Column(
        modifier.entrance().prismClickable(label = "Open ${card.title}, ${itemsLabel(card.count)}", shape = shape, lift = true, onClick = onClick)
            .glass(shape, Prism.glass).padding(PrismSpace.s),
        verticalArrangement = Arrangement.spacedBy(PrismSpace.s),
    ) {
        val cover by produceState<Bitmap?>(null, card.coverKey) { value = card.cover?.invoke() }
        // The picture's slot is the same size before and after it loads.
        Box(Modifier.fillMaxWidth().aspectRatio(1.3f).clip(RoundedCornerShape(PrismRadius.tile - PrismSpace.s)).background(PrismColors.Well),
            contentAlignment = Alignment.Center) {
            val image = cover
            if (image != null) dev.nostafobic.prism.design.FadeInImage(image, Modifier.fillMaxSize())
            else PrismIcon(albumIcon(card.key), null, size = 28.dp, tint = PrismColors.Silver)
        }
        Column(Modifier.padding(horizontal = PrismSpace.xs).padding(bottom = PrismSpace.xxs)) {
            PrismText(card.title, style = Prism.type.headline, maxLines = 1)
            dev.nostafobic.prism.design.RollingText(itemsLabel(card.count))
        }
    }
}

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
internal fun AlbumsEditPage(counts: Map<String, Int>, onBack: () -> Unit) {
    val context = LocalContext.current
    val set by PhotoAlbums.albums.collectAsState()
    var renaming by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    PrismPage {
        LargeTitle("Edit albums", "Names, which albums show, and your own. The Files and Cloud sides share them.", onBack = onBack)
        GlassPanel(spacing = PrismSpace.xs, contentPadding = androidx.compose.foundation.layout.PaddingValues(PrismSpace.s)) {
            set.all().forEach { key ->
                AlbumEditRow(key, set.label(key), counts[key] ?: 0, key !in set.hidden, set.isCustom(key),
                    onShow = { on -> PhotoAlbums.edit(context) { it.show(key, on) } },
                    onRename = { renaming = key }, onRemove = { removing = key })
            }
        }
        GlassButton("New album", { adding = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_add, kind = ButtonKind.Secondary)
        Note("Hidden albums keep their photos. To put a photo in another album, hold it in an album, then More → Move to album.")
    }
    renaming?.let { key ->
        NameDialog("Rename album", set.label(key), "Rename", { renaming = null }) { name ->
            renaming = null
            PhotoAlbums.edit(context) { it.rename(key, name) }
        }
    }
    if (adding) NameDialog("New album", "", "Create", { adding = false }) { name -> adding = false; PhotoAlbums.add(context, name) }
    removing?.let { key ->
        dev.nostafobic.prism.design.GlassDialog({ removing = null }, "Remove ${set.label(key)}?", actions = {
            GlassButton("Cancel", { removing = null }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
            GlassButton("Remove", { removing = null; PhotoAlbums.remove(context, key) }, icon = dev.nostafobic.prism.R.drawable.ic_trash, kind = ButtonKind.Danger)
        }) { Note("Its photos stay on the phone and in the cloud, back in the albums they were sorted into.") }
    }
}

@Composable
private fun AlbumEditRow(key: String, name: String, count: Int, shown: Boolean, custom: Boolean, onShow: (Boolean) -> Unit,
    onRename: () -> Unit, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = PrismSpace.xs, vertical = PrismSpace.xxs),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(PrismColors.Well).graphicsLayer { alpha = if (shown) 1f else 0.5f },
            contentAlignment = Alignment.Center) {
            PrismIcon(albumIcon(key), null, size = 20.dp, tint = PrismColors.White)
        }
        Column(Modifier.weight(1f)) {
            PrismText(name, style = Prism.type.headline, maxLines = 1, color = if (shown) PrismColors.White else PrismColors.Muted)
            Note(if (shown) itemsLabel(count) else "Hidden · ${itemsLabel(count)}")
        }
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

/** A picture in a look-alike group. */
internal class LookItem(val id: String, val name: String, val size: Long, val thumb: suspend () -> Bitmap?)

/**
 * Look-alike groups: each group's pictures as tiles, three to a row. A tap picks or unpicks one (picked ones are the
 * ones to delete); holding one opens it to look closer.
 */
@Composable
internal fun LookAlikeGroup(index: Int, group: List<LookItem>, selected: SnapshotStateList<String>, open: (LookItem) -> Unit) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.s), modifier = Modifier.padding(top = PrismSpace.s)) {
        PrismText("${group.size} look-alikes · ${Formatter.formatShortFileSize(context, group.sumOf { it.size })}",
            style = Prism.type.label, color = PrismColors.Muted)
        group.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                row.forEach { item ->
                    LookTile(item, item.id in selected, Modifier.weight(1f),
                        toggle = { if (item.id in selected) selected.remove(item.id) else selected.add(item.id) }, open = { open(item) })
                }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun LookTile(item: LookItem, picked: Boolean, modifier: Modifier, toggle: () -> Unit, open: () -> Unit) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(PrismRadius.tile - PrismSpace.s)
    val preview by produceState<Bitmap?>(null, item.id) { value = item.thumb() }
    Box(modifier.aspectRatio(1f).prismCombinedClickable(label = "${item.name}, ${if (picked) "will be deleted" else "kept"}", longLabel = "Look closer",
        depth = PrismMotion.PressDepthLarge, shape = shape, onLongClick = open, onClick = toggle).clip(shape).background(PrismColors.Well)) {
        val image = preview
        if (image != null) dev.nostafobic.prism.design.FadeInImage(image, Modifier.fillMaxSize())
        if (picked) Box(Modifier.fillMaxSize().background(PrismColors.Fault.copy(alpha = 0.28f)))
        // Picked: a filled mark with a cross (deleted); kept: an empty ring.
        Box(Modifier.align(Alignment.TopEnd).padding(PrismSpace.xs).size(22.dp)
            .background(if (picked) PrismColors.Fault else Color.Black.copy(alpha = 0.25f), CircleShape)
            .border(1.5.dp, Color.White.copy(alpha = 0.92f), CircleShape), contentAlignment = Alignment.Center) {
            if (picked) PrismIcon(R.drawable.ic_close, null, size = 12.dp, tint = Color.White)
        }
        PrismText(Formatter.formatShortFileSize(context, item.size), Modifier.align(Alignment.BottomStart).padding(PrismSpace.xs)
            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(PrismRadius.control)).padding(horizontal = 6.dp, vertical = 2.dp),
            style = Prism.type.caption, color = Color.White, maxLines = 1)
    }
}

/** In each group, every picture but the biggest is picked to delete. */
internal fun pickExtras(groups: List<List<LookItem>>): List<String> = groups.flatMap { g -> g.sortedByDescending { it.size }.drop(1).map { it.id } }

/**
 * The look-alikes view's top: what it finds, Find (or Look again) and Delete, with real progress while it compares.
 * [ready]: albums are on for this side (prints come from sorting); otherwise it offers to sort first.
 */
@Composable
internal fun LookAlikesPanel(ready: Boolean, groups: List<List<LookItem>>?, busy: Boolean, picked: List<LookItem>, find: () -> Unit, stop: () -> Unit,
    sort: () -> Unit, delete: () -> Unit) {
    val context = LocalContext.current
    GlassPanel {
        SectionTitle("Look-alike photos", groups?.let { list ->
            "${list.size} group${if (list.size == 1) "" else "s"} · ${Formatter.formatShortFileSize(context, pickExtras(list).let { ids -> list.flatten().filter { it.id in ids }.sumOf { it.size } })} in extra copies"
        } ?: "Bursts, edits and re-saved copies of the same photo, even when they aren't identical files.")
        when {
            !ready -> {
                Note("PRISM finds look-alikes while it sorts photos into albums, on this phone.")
                GlassButton("Sort photos", sort, Modifier.fillMaxWidth(), icon = R.drawable.ic_albums, kind = ButtonKind.Primary)
            }
            busy -> {
                GlassProgress(null, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
                    Note("Comparing photos…", modifier = Modifier.weight(1f))
                    GlassButton("Stop", stop, icon = dev.nostafobic.prism.R.drawable.ic_stop, kind = ButtonKind.Danger)
                }
            }
            else -> dev.nostafobic.prism.design.ButtonRow {
                GlassButton(if (groups == null) "Find look-alikes" else "Look again", find, Modifier.weight(1f), icon = R.drawable.ic_duplicate, kind = ButtonKind.Primary)
                if (picked.isNotEmpty()) GlassButton("Delete ${picked.size}", delete, Modifier.weight(1f), icon = R.drawable.ic_trash, kind = ButtonKind.Danger)
            }
        }
        if (ready) Note("The biggest copy of each is kept unless you change the picks. Hold a photo to look closer.")
    }
}

/**
 * Settings › Photo albums: whether albums are on for [side], how many are sorted, and Forget albums (turns them off and
 * deletes what was sorted on this phone; the photos themselves stay).
 */
@Composable
internal fun PhotoAlbumsSettings(side: PhotoAlbums.Side) {
    val context = LocalContext.current
    val toast = dev.nostafobic.prism.design.LocalToast.current
    androidx.compose.runtime.LaunchedEffect(Unit) { PhotoAlbums.load(context) }
    val shelf = PhotoAlbums.shelf(side)
    val work by shelf.work.collectAsState()
    val version by shelf.version.collectAsState()
    var forgetting by remember { mutableStateOf(false) }
    GlassPanel {
        val sorted = remember(version) { shelf.sortedCount() }
        SectionTitle("Photo albums", if (work == PhotoAlbums.Work.Off) "Off" else "On · ${itemsLabel(sorted)} sorted")
        Note(if (side == PhotoAlbums.Side.Phone) "Photos and videos are recognised on this phone; what PRISM saw is kept in its private storage here."
            else "Photos and videos are recognised on this phone from their small previews; what PRISM saw is kept here, encrypted. The Safe is never sorted.")
        if (work != PhotoAlbums.Work.Off) GlassButton("Forget albums", { forgetting = true }, icon = R.drawable.ic_trash, kind = ButtonKind.Danger)
    }
    if (forgetting) dev.nostafobic.prism.design.GlassDialog({ forgetting = false }, "Forget albums?", actions = {
        GlassButton("Cancel", { forgetting = false }, icon = dev.nostafobic.prism.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Forget", {
            forgetting = false
            PhotoAlbums.forget(context, side)
            toast.show("Albums are off. Your photos weren't touched.")
        }, kind = ButtonKind.Danger)
    }) { Note("Albums turn off and what PRISM sorted here is deleted, with your moves. Your photos and videos stay where they are. Sort photos turns them on again.") }
}
