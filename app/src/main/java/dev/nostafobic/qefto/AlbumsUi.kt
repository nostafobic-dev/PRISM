package dev.nostafobic.qefto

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
import dev.nostafobic.qefto.design.forText
import dev.nostafobic.qefto.design.rememberLast
import dev.nostafobic.qefto.design.Unfolding
import dev.nostafobic.qefto.design.ViewSwitch
import dev.nostafobic.qefto.design.tipAnchor
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.GlassToggle
import dev.nostafobic.qefto.design.MenuItem
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.PlainIconButton
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoMotion
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.SectionTitle
import dev.nostafobic.qefto.design.entrance
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.qeftoCombinedClickable
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.photos.Album
import dev.nostafobic.qefto.photos.AlbumSet
import dev.nostafobic.qefto.photos.PhotoAlbums
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.PageIntro
import dev.nostafobic.qefto.ui.shell.QeftoPage

/*
 * Photo albums on screen (beta77, N-170), shared by the Files and Cloud sides: the Albums section of each home, the
 * album tiles, Edit albums, Move to album and the look-alike groups. The sides feed them their own pictures.
 */

/** The place an album opens at, in both sides' browsers. */
internal const val ALBUM_PLACE = "album:"
internal const val ALBUMS_EDIT = "albums:edit"
/** rc37: the Albums page, in both sides' browsers, opened from the Albums button beside Photos' title. */
internal const val ALBUMS = "albums"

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

internal fun itemsLabel(n: Int) = if (n == 1) tr("1 item") else tr("{} items", n)

/**
 * rc37 (owner: "put albums inside photos section, both for Cloud and files side. There will be albums option … next to
 * "PHOTOS" text. By clicking it, users can navigate to albums. This will keep the ui clean and minimalistic"): the way
 * to the albums, beside the title of the Cloud's Photos and the Files side's Images. A pill with the word, or the icon
 * alone when the title would be squeezed (large text, or [chip], the account chip, beside it too).
 */
@Composable
internal fun AlbumsTitleButton(title: String, onClick: () -> Unit, chip: (@Composable () -> Unit)? = null) {
    // 2.1.0 part 3 (N4): the title as LargeTitle shows it, in sentence case in every theme.
    val shown = title
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val titleStyle = Qefto.type.largeTitle
    val wordStyle = Qefto.type.label
    androidx.compose.foundation.layout.BoxWithConstraints {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val titleWidth = remember(measurer, shown, titleStyle) { measurer.measure(shown, titleStyle.forText(shown), maxLines = 1).size.width }
        val word = tr("Albums")
        val wordWidth = remember(measurer, wordStyle, word) { measurer.measure(word, wordStyle.forText(word), maxLines = 1).size.width }
        // The pill: its padding, icon and gap around the word; the chip keeps its own room after it.
        val pill = wordWidth + with(density) { (QeftoSpace.m + 20.dp + QeftoSpace.s + QeftoSpace.l).roundToPx() }
        val besides = if (chip == null) 0 else with(density) { (dev.nostafobic.qefto.design.MinTouch + QeftoSpace.s).roundToPx() }
        // rc41 (owner's Crema screenshot, "PHOTO / S"): LargeTitle's row puts QeftoSpace.m between the title and this
        // button, and that gap is inside the room measured here; left out, a title within it of the end took the pill.
        val gap = with(density) { QeftoSpace.m.roundToPx() }
        val fits = titleWidth + gap + pill + besides <= constraints.maxWidth
        Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
            // 2.0.1 part 5: opening the albums retires their tip.
            val context = androidx.compose.ui.platform.LocalContext.current
            val open = { Tips.used(context, "albums"); onClick() }
            // 2.0.1 part 5b: the first time it shows, a floating tip points at it (Tips.pages).
            Box(Modifier.tipAnchor("images.albums", if (fits) dev.nostafobic.qefto.design.ButtonSize.Regular.shape() else RoundedCornerShape(QeftoRadius.iconButton))) {
                if (fits) dev.nostafobic.qefto.design.GlassPillButton(R.drawable.ic_albums, tr("Albums"), open)
                else dev.nostafobic.qefto.design.GlassIconButton(R.drawable.ic_albums, tr("Albums"), open)
            }
            chip?.invoke()
        }
    }
}

/**
 * The Albums page (rc37; the homes' Albums section before). Off: what sorting does, and Sort photos. Sorting: real
 * progress (done of total) and Stop; albums fill in as it goes. Then the albums with something in them (and the user's
 * own), two to a row, and Edit albums beside the title. [where] says where QEFTO looks at the photos.
 */
@Composable
internal fun AlbumsPage(work: PhotoAlbums.Work, cards: List<AlbumCard>, where: String, onSort: () -> Unit, onStop: () -> Unit,
    onEdit: () -> Unit, open: (String) -> Unit, onBack: () -> Unit, chip: (@Composable () -> Unit)? = null, extra: @Composable () -> Unit = {}) {
    QeftoPage {
        val summary = if (work is PhotoAlbums.Work.Ready && cards.isNotEmpty()) (if (cards.size == 1) tr("1 album") else tr("{} albums", cards.size)) else null
        LargeTitle(tr("Albums"), summary, onBack = onBack, trailing = if (work == PhotoAlbums.Work.Off && chip == null) null else ({
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
                if (work != PhotoAlbums.Work.Off) dev.nostafobic.qefto.design.GlassIconButton(R.drawable.ic_edit, tr("Edit albums"), onEdit)
                chip?.invoke()
            }
        }))
        AlbumsBody(work, cards, where, onSort, onStop, open, extra)
    }
}

@Composable
private fun AlbumsBody(work: PhotoAlbums.Work, cards: List<AlbumCard>, where: String, onSort: () -> Unit, onStop: () -> Unit,
    open: (String) -> Unit, extra: @Composable () -> Unit) {
    // 376: Sort photos gives way to how far it is, and that to the albums, which glide up as it goes.
    val card = work !is PhotoAlbums.Work.Ready || work.left > 0
    val shown = rememberLast(work.takeIf { card })
    Column(Modifier.fillMaxWidth()) {
    // The gap to the albums comes and goes with it.
    Unfolding(card, gap = 0.dp) { shown?.let { state -> Box(Modifier.padding(bottom = if (work == PhotoAlbums.Work.Off) 0.dp else QeftoSpace.l)) { ViewSwitch(state, label = "Albums", key = { it::class }) { work -> when (work) {
        PhotoAlbums.Work.Off -> GlassPanel {
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(QeftoColors.Well), contentAlignment = Alignment.Center) {
                    QeftoIcon(R.drawable.ic_albums, null, size = 20.dp, tint = QeftoColors.White)
                }
                SectionTitle(tr("Sort into albums"), tr("Selfies, people, pets, food, nature, places, things, documents and screenshots."), Modifier.weight(1f))
            }
            Note(where + " " + tr("Nothing is sent anywhere to recognise them, and you can move, rename or hide albums."))
            GlassButton(tr("Sort photos"), onSort, Modifier.fillMaxWidth(), icon = R.drawable.ic_albums, kind = ButtonKind.Primary)
        }
        is PhotoAlbums.Work.Sorting -> GlassPanel {
            Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                SectionTitle(tr("Sorting photos"))
                // beta78: the count rolls over as photos are sorted.
                dev.nostafobic.qefto.design.RollingText(tr("{} of {}", work.done, work.total), style = Qefto.type.callout)
            }
            GlassProgress(if (work.total > 0) work.done.toFloat() / work.total else null, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
                Note(tr("Albums fill in as it goes. You can keep using Qefto."), modifier = Modifier.weight(1f))
                GlassButton(tr("Stop"), onStop, icon = dev.nostafobic.qefto.R.drawable.ic_stop, kind = ButtonKind.Danger)
            }
        }
        is PhotoAlbums.Work.Failed -> GlassPanel {
            SectionTitle(tr("Albums couldn't be sorted"), told(work.message))
            GlassButton(tr("Try again"), onSort, icon = R.drawable.ic_albums, kind = ButtonKind.Secondary)
        }
        is PhotoAlbums.Work.Ready -> Row(Modifier.fillMaxWidth().padding(horizontal = QeftoSpace.xs),
            horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Note(tr("{} not in an album yet", itemsLabel(work.left)), modifier = Modifier.weight(1f))
            GlassButton(tr("Sort now"), onSort, icon = dev.nostafobic.qefto.R.drawable.ic_albums, kind = ButtonKind.Secondary)
        }
    } } } } }
    if (work != PhotoAlbums.Work.Off) Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.l)) {
        if (cards.isEmpty() && work is PhotoAlbums.Work.Ready) Note(tr("No photos or videos here yet."), modifier = Modifier.padding(horizontal = QeftoSpace.xs))
        cards.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                pair.forEach { card -> AlbumTile(card, Modifier.weight(1f)) { open(ALBUM_PLACE + card.key) } }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
        extra()
    }
    }
}

/**
 * An album: its newest picture (or its icon while there's none), name and how many. rc27 (owner: box-shaped buttons
 * look cheap; compact them): the picture fills the card's top edge to edge, wider and shorter (it sat inset in a frame,
 * a box in a box), with the name and count under it.
 */
@Composable
internal fun AlbumTile(card: AlbumCard, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(QeftoRadius.tile)
    Column(
        modifier.entrance().qeftoClickable(label = tr("Open {}, {}", card.title, itemsLabel(card.count)), shape = shape, onClick = onClick)
            .glass(shape, Qefto.glass, button = true),
    ) {
        val cover by produceState<Bitmap?>(null, card.coverKey) { value = card.cover?.invoke() }
        // The picture's slot is the same size before and after it loads.
        Box(Modifier.fillMaxWidth().aspectRatio(ALBUM_COVER_RATIO).background(QeftoColors.Well), contentAlignment = Alignment.Center) {
            val image = cover
            if (image != null) dev.nostafobic.qefto.design.FadeInImage(image, Modifier.fillMaxSize())
            else QeftoIcon(albumIcon(card.key), null, size = 28.dp, tint = QeftoColors.Silver)
        }
        Column(Modifier.padding(horizontal = QeftoSpace.m, vertical = QeftoSpace.s + QeftoSpace.xxs)) {
            QeftoText(card.title, style = Qefto.type.headline, maxLines = 1)
            dev.nostafobic.qefto.design.RollingText(itemsLabel(card.count))
        }
    }
}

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
    QeftoPage {
        LargeTitle(tr("Edit albums"), onBack = onBack, intro = PageIntro("albums.edit", tr("Names, which albums show, and your own. The Files and Cloud sides share them.")))
        GlassPanel(spacing = QeftoSpace.xs, contentPadding = androidx.compose.foundation.layout.PaddingValues(QeftoSpace.s)) {
            set.all().forEach { key ->
                // beta79: an album of your own shows the folders that fill it on this side.
                val feeds = set.folders[key].orEmpty().filter { it.startsWith("$side:") }.map { it.removePrefix("$side:").substringAfterLast('/').ifBlank { tr("Internal storage") } }
                AlbumEditRow(key, set.label(key), counts[key] ?: 0, key !in set.hidden, set.isCustom(key), feeds,
                    onShow = { on -> PhotoAlbums.edit(context) { it.show(key, on) } },
                    onRename = { renaming = key }, onRemove = { removing = key }, onFolders = onFolders?.let { f -> { f(key) } })
            }
        }
        GlassButton(tr("New album"), { adding = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_add, kind = ButtonKind.Secondary)
        // beta79 (owner: "there is no new sorting option"): sort every photo again with the current rules.
        if (onSortAgain != null) GlassButton(tr("Sort again"), onSortAgain, Modifier.fillMaxWidth(), icon = R.drawable.ic_albums, kind = ButtonKind.Secondary)
        Note(tr("Hidden albums keep their photos. To put a photo in another album, hold it in an album, then More → Move to album. Your own albums can also fill themselves from folders (the folder button). Sort again sorts every photo afresh; photos you moved stay where you put them."))
    }
    renaming?.let { key ->
        NameDialog(tr("Rename album"), set.label(key), tr("Rename"), { renaming = null }) { name ->
            renaming = null
            // Its own name again isn't a new one: it stays in the chosen language.
            if (name.trim() != set.label(key)) PhotoAlbums.edit(context) { it.rename(key, name) }
        }
    }
    if (adding) NameDialog(tr("New album"), "", tr("Create"), { adding = false }) { name ->
        adding = false
        val key = PhotoAlbums.add(context, name)
        // beta79: a new album goes straight on to the folders that can fill it (Back leaves it empty).
        onFolders?.invoke(key)
    }
    removing?.let { key ->
        dev.nostafobic.qefto.design.GlassDialog({ removing = null }, tr("Remove {}?", set.label(key)), actions = {
            GlassButton(tr("Cancel"), { removing = null }, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
            GlassButton(tr("Remove"), { removing = null; PhotoAlbums.remove(context, key) }, icon = dev.nostafobic.qefto.R.drawable.ic_trash, kind = ButtonKind.Danger)
        }) { Note(tr("Its photos stay on the phone and in the cloud, back in the albums they were sorted into.")) }
    }
}

@Composable
private fun AlbumEditRow(key: String, name: String, count: Int, shown: Boolean, custom: Boolean, feeds: List<String>, onShow: (Boolean) -> Unit,
    onRename: () -> Unit, onRemove: () -> Unit, onFolders: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(horizontal = QeftoSpace.xs, vertical = QeftoSpace.xxs),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(QeftoColors.Well).graphicsLayer { alpha = if (shown) 1f else 0.5f },
            contentAlignment = Alignment.Center) {
            QeftoIcon(albumIcon(key), null, size = 20.dp, tint = QeftoColors.White)
        }
        Column(Modifier.weight(1f)) {
            QeftoText(name, style = Qefto.type.headline, maxLines = 1, color = if (shown) QeftoColors.White else QeftoColors.Muted)
            Note(listOfNotNull(if (shown) null else tr("Hidden"), itemsLabel(count),
                feeds.takeIf { it.isNotEmpty() }?.let { tr("from {}", it.joinToString(", ")) }).joinToString(" · "))
        }
        if (custom && onFolders != null) PlainIconButton(R.drawable.ic_folder, tr("Folders for {}", name), onFolders)
        PlainIconButton(R.drawable.ic_edit, tr("Rename {}", name), onRename)
        if (custom) PlainIconButton(R.drawable.ic_trash, tr("Remove {}", name), onRemove)
        GlassToggle(shown, onShow, Modifier.semantics { contentDescription = tr("Show {}", name) })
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
    if (naming) NameDialog(tr("New album"), "", tr("Create"), dismiss) { name -> move(PhotoAlbums.add(context, name)); dismiss() }
    else dev.nostafobic.qefto.design.GlassMenu(
        set.shown().filter { it != current }.map { key -> MenuItem(albumIcon(key), set.label(key)) { move(key) } } +
            MenuItem(R.drawable.ic_add, tr("New album…")) { naming = true },
        onDismiss = { closing = true })
}

/**
 * Settings › Photo albums: whether albums are on for [side], how many are sorted, and Forget albums (turns them off and
 * deletes what was sorted on this phone; the photos themselves stay).
 */
@Composable
internal fun PhotoAlbumsSettings(side: PhotoAlbums.Side, sortAgain: (() -> Unit)? = null) {
    val context = LocalContext.current
    val toast = dev.nostafobic.qefto.design.LocalToast.current
    androidx.compose.runtime.LaunchedEffect(Unit) { PhotoAlbums.load(context) }
    val shelf = PhotoAlbums.shelf(side)
    val work by shelf.work.collectAsState()
    val version by shelf.version.collectAsState()
    var forgetting by remember { mutableStateOf(false) }
    val sorted = remember(version) { shelf.sortedCount() }
    dev.nostafobic.qefto.design.SectionCard(tr("Photo albums"), detail = if (work == PhotoAlbums.Work.Off) tr("Off") else tr("On · {} sorted", itemsLabel(sorted)),
        icon = R.drawable.ic_albums) {
        // 373: the two buttons unfold once albums are on.
        dev.nostafobic.qefto.design.Unfold(work != PhotoAlbums.Work.Off, above = {
            Note(if (side == PhotoAlbums.Side.Phone) tr("Photos are recognised on this phone; what Qefto saw is kept in its private storage here. New photos are sorted as they arrive, even while Qefto is closed.")
                else tr("Photos are recognised on this phone from their small previews; what Qefto saw is kept here, encrypted. The Safe is never sorted."))
        }) {
            dev.nostafobic.qefto.design.ButtonRow {
                if (sortAgain != null) GlassButton(tr("Sort again"), sortAgain, Modifier.weight(1f), icon = R.drawable.ic_albums, kind = ButtonKind.Secondary)
                GlassButton(tr("Forget albums"), { forgetting = true }, Modifier.weight(1f), icon = R.drawable.ic_trash, kind = ButtonKind.Danger)
            }
        }
    }
    if (forgetting) dev.nostafobic.qefto.design.GlassDialog({ forgetting = false }, tr("Forget albums?"), actions = {
        GlassButton(tr("Cancel"), { forgetting = false }, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(tr("Forget"), {
            forgetting = false
            PhotoAlbums.forget(context, side)
            toast.show(tr("Albums are off. Your photos weren't touched."))
        }, kind = ButtonKind.Danger)
    }) { Note(tr("Albums turn off and what Qefto sorted here is deleted, with your moves. Your photos stay where they are. Sort photos turns them on again.")) }
}
