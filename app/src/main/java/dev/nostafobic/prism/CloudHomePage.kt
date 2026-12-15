// Cloud › Files tab home: the hero card, kinds, starred and special folders, the Safe card, albums.
// Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.prism

import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import dev.nostafobic.prism.design.CARD_SHADOW_BLUR
import dev.nostafobic.prism.design.CARD_SHADOW_DARK
import dev.nostafobic.prism.design.CARD_SHADOW_DROP
import dev.nostafobic.prism.design.CARD_SHADOW_LIGHT
import dev.nostafobic.prism.design.glassShadow
import dev.nostafobic.prism.design.entrance
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import dev.nostafobic.prism.design.toneCard
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nostafobic.prism.cloud.CameraBackup
import dev.nostafobic.prism.cloud.Cloud
import dev.nostafobic.prism.cloud.CloudIndex
import dev.nostafobic.prism.cloud.CloudNode
import dev.nostafobic.prism.cloud.makeFolder
import dev.nostafobic.prism.cloud.refresh
import dev.nostafobic.prism.cloud.thumbnail
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismRadius
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.prismClickable
import dev.nostafobic.prism.ui.shell.LargeTitle
import dev.nostafobic.prism.ui.shell.PrismPage
import kotlinx.coroutines.flow.first

/** The Cloud home (beta34): like the Files side's, with the cloud's own card and the Safe. */
@Composable
internal fun CloudHomePage(cloud: Cloud, account: String, openSafe: () -> Unit, open: (String) -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val version by cloud.version.collectAsState()
    val problem by cloud.problem.collectAsState()
    val index = cloud.engine?.index
    val all = remember(version) { index?.all()?.toList().orEmpty() }
    val usage = remember(version) { index?.usage() ?: (0L to 0) }
    val special = remember(all) { all.filter { it.folder && it.parent == CloudIndex.ROOT && it.name in BACKUP_FOLDERS }.sortedBy { it.name } }
    val stats = remember(all) {
        val files = all.filter { !it.folder }
        fun of(key: String) = files.filter { kindOf(it) == key }.let { it.size to it.sumOf { n -> n.size } }
        CLOUD_KINDS.associate { (key, _) -> key to of(key) }
    }
    var newFolder by remember { mutableStateOf(false) }
    val stars by cloud.stars.ids.collectAsState()
    LaunchedEffect(cloud) { cloud.stars.load() }
    val starred = remember(all, stars) {
        val index = cloud.engine?.index
        all.filter { it.folder && it.id in stars }.sortedBy { it.name.lowercase() }
            .map { it to (index?.path(it.parent)?.joinToString(" / ") { n -> n.name }?.ifBlank { null } ?: "Your cloud") }
    }
    dev.nostafobic.prism.design.PullToRefresh({ cloud.refresh(); kotlinx.coroutines.delay(900) }) {
        CloudHomeContent(account, usage.second.toLong(), all.count { it.folder }, Formatter.formatShortFileSize(context, usage.first), stats, special,
            starred = starred,
            onUpload = { open(UPLOAD + CloudIndex.ROOT) }, onFolder = { newFolder = true },
            onSync = { cloud.refresh(); toast.show("Checking for changes") }, openSafe = openSafe, open = open,
            banner = { CloudConnectionCard(cloud, problem) })
    }
    // rc37: the albums are a page of Photos now (Albums beside its title); new uploads are still sorted as this opens.
    CloudAlbumsUpkeep(cloud, version)
    if (newFolder) NewFolderDialog(true, false, { newFolder = false }, taken = { cloudNameTaken(cloud.engine?.index, CloudIndex.ROOT, it) }) { name, encrypted ->
        newFolder = false
        cloud.makeFolder(CloudIndex.ROOT, name, encrypted) { error -> if (error != null) toast.show(error, error = true) }
    }
}

/** What the Cloud home shows, for the screen and its screenshot test. [stats] is count and bytes per kind. */
@Composable
internal fun CloudHomeContent(account: String, files: Long, folders: Int, size: String, stats: Map<String, Pair<Int, Long>>, special: List<CloudNode>,
    onUpload: () -> Unit, onFolder: () -> Unit, onSync: () -> Unit, openSafe: () -> Unit, open: (String) -> Unit, banner: @Composable () -> Unit = {},
    starred: List<Pair<CloudNode, String>> = emptyList()) {
    val context = LocalContext.current
    PrismPage {
        // rc33 (N-305 Part B): the account chip, with two or more accounts.
        LargeTitle("Cloud", account, trailing = accountChip())
        // beta51: a connection problem (with Reconnect) or the one-time background tip, above everything else.
        banner()
        HeroCard(files, folders, size, onUpload, onFolder, onSync)
        SafeCard(openSafe)
        GroupLabel("Kinds")
        KindGrid(CLOUD_KINDS.map { (key, label) ->
            val (count, bytes) = stats[key] ?: (0 to 0L)
            KindItem(label, "$count · ${Formatter.formatShortFileSize(context, bytes)}", cloudKindIcon(key)) { open("kind:$key") }
        })
        GroupLabel("Places")
        GlassPanel(spacing = PrismSpace.xs, contentPadding = androidx.compose.foundation.layout.PaddingValues(PrismSpace.s)) {
            PlaceRow(R.drawable.ic_folder_grid, "Cloud Explorer", "$folders folder${if (folders == 1) "" else "s"} · $files file${if (files == 1L) "" else "s"}") {
                open(dirPlace(CloudIndex.ROOT))
            }
            // beta97 (owner): the folders you starred, a tap away.
            starred.forEach { (node, path) -> PlaceRow(R.drawable.ic_star_filled, node.name, path) { open(dirPlace(node.id)) } }
            special.forEach { node ->
                PlaceRow(when (node.name) {
                    CameraBackup.FOLDERS -> R.drawable.ic_backup
                    CameraBackup.FOLDER -> R.drawable.ic_photo
                    "App backups" -> R.drawable.ic_apps
                    else -> R.drawable.ic_phone
                }, node.name, when (node.name) {
                    CameraBackup.FOLDERS -> "Folders backed up from the phone"
                    CameraBackup.FOLDER -> "The old camera-roll backup"
                    "App backups" -> "Apps saved from the phone"
                    else -> "Files sent from the phone"
                }) { open(dirPlace(node.id)) }
            }
        }
    }
}

@DrawableRes private fun cloudKindIcon(key: String) = when (key) {
    "photos" -> R.drawable.ic_image
    "videos" -> R.drawable.ic_video
    "audio" -> R.drawable.ic_music
    else -> R.drawable.ic_doc
}

/** The cloud's photos and videos, newest first, grouped by the album each shows in. */
private fun cloudAlbumMembers(cloud: Cloud): Map<String, List<CloudNode>> {
    val shelf = dev.nostafobic.prism.photos.PhotoAlbums.cloud
    val out = LinkedHashMap<String, MutableList<CloudNode>>()
    cloud.engine?.index?.all()?.filter { !it.folder && it.kind == CloudNode.Kind.Image }?.sortedByDescending { cloudDate(it) }?.forEach { n ->
        shelf.albumOf(n.id)?.let { out.getOrPut(it) { ArrayList() }.add(n) }
    }
    return out
}

/** rc37: the Cloud home still sorts new uploads as it opens or the cloud changes (its Albums section did). */
@Composable
private fun CloudAlbumsUpkeep(cloud: Cloud, cloudVersion: Long) {
    val context = LocalContext.current
    val albums = dev.nostafobic.prism.photos.PhotoAlbums
    LaunchedEffect(Unit) { albums.load(context) }
    LaunchedEffect(cloudVersion) {
        if (albums.cloudOpen(cloud)) albums.refresh(context, dev.nostafobic.prism.photos.PhotoAlbums.Side.Cloud) { albums.cloudItems(cloud) }
    }
}

/** The Cloud's Albums page (rc37; the home's Albums section before). New uploads are sorted as it opens or the cloud changes. */
@Composable
internal fun CloudAlbums(cloud: Cloud, open: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val cloudVersion by cloud.version.collectAsState()
    val albums = dev.nostafobic.prism.photos.PhotoAlbums
    val side = dev.nostafobic.prism.photos.PhotoAlbums.Side.Cloud
    LaunchedEffect(Unit) { albums.load(context) }
    val work by albums.cloud.work.collectAsState()
    val version by albums.cloud.version.collectAsState()
    val set by albums.albums.collectAsState()
    LaunchedEffect(cloudVersion) { if (albums.cloudOpen(cloud)) albums.refresh(context, side) { albums.cloudItems(cloud) } }
    val members = remember(cloudVersion, version) { cloudAlbumMembers(cloud) }
    val cards = remember(members, set) {
        albumCards(set, members.mapValues { it.value.size }) { key ->
            val newest = members[key]?.firstOrNull { it.thumb != null }
            (newest?.id to newest?.thumb) to newest?.let { n -> suspend { cloud.thumbnail(n) } }
        }
    }
    AlbumsPage(work, cards, "in your cloud from its small preview, here on the phone (never the Safe's)",
        onSort = { if (albums.cloudOpen(cloud)) albums.sort(context, side) { albums.cloudItems(cloud) } },
        onStop = { albums.stop(side) }, onEdit = { open(ALBUMS_EDIT) }, open = open, onBack = onBack, chip = accountChip())
}

@Composable
internal fun CloudAlbumsEdit(cloud: Cloud, onBack: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val albums = dev.nostafobic.prism.photos.PhotoAlbums
    val version by albums.cloud.version.collectAsState()
    val cloudVersion by cloud.version.collectAsState()
    val set by albums.albums.collectAsState()
    val counts = remember(version, cloudVersion, set) { cloudAlbumMembers(cloud).mapValues { it.value.size } }
    // beta79: an album of your own can be filled from cloud folders, on a page of its own.
    var folderFor by rememberSaveable { mutableStateOf<String?>(null) }
    dev.nostafobic.prism.design.PageSwitch(folderFor, label = "Album folders", forward = { _, to -> to != null }) { key ->
        if (key == null) AlbumsEditPage(counts, onBack, side = "cloud", onFolders = { folderFor = it },
            onSortAgain = {
                if (albums.cloudOpen(cloud)) { albums.sortAgain(context, dev.nostafobic.prism.photos.PhotoAlbums.Side.Cloud) { albums.cloudItems(cloud) }; toast.show("Sorting your cloud's photos again") }
            })
        else CloudFolderPage(cloud, "Fill ${set.label(key)}", "Photos in the folders you choose, now and later, go into this album.",
            set.folders[key].orEmpty().filter { it.startsWith("cloud:") }.map { it.removePrefix("cloud:") }.toSet(), close = { folderFor = null }) { path ->
            albums.edit(context) { it.toggleFolder(key, "cloud:$path") }
            folderFor = null
        }
    }
}

/** The black hero card: how much is in the cloud, and the three things you do most. */
@Composable
internal fun HeroCard(files: Long, folders: Int, size: String, onUpload: () -> Unit, onFolder: () -> Unit, onSync: () -> Unit) {
    val p = Prism.palette
    val shape = RoundedCornerShape(PrismRadius.card)
    // beta79 (owner: near-white in some dark themes): the theme's own tones, not the fixed hero colour.
    Column(
        Modifier.entrance().fillMaxWidth().toneCard(shape).padding(PrismSpace.xl),
        verticalArrangement = Arrangement.spacedBy(PrismSpace.m),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).background(p.accent, CircleShape), contentAlignment = Alignment.Center) {
                PrismIcon(R.drawable.ic_cloud, null, size = 20.dp, tint = p.onAccent)
            }
            PrismText("Telegram Cloud", style = Prism.type.headline, color = p.ink.copy(alpha = 0.85f))
            Box(Modifier.weight(1f))
            PrismIcon(R.drawable.ic_lock, "Encrypted on this phone", size = 16.dp, tint = p.muted)
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            dev.nostafobic.prism.design.CountUp(files, style = Prism.type.largeTitle.copy(fontSize = 56.sp, lineHeight = 60.sp), color = p.ink)
            PrismText(if (files == 1L) "file" else "files", Modifier.padding(bottom = 10.dp), style = Prism.type.title, color = p.muted)
        }
        PrismText("in $folders folder${if (folders == 1) "" else "s"} · $size · safe in your account", style = Prism.type.callout, color = p.muted)
        // rc26: side by side while the three words fit whole; on a narrow phone with large text, one under another.
        val actions = listOf(Triple(R.drawable.ic_cloud_upload, "Upload", onUpload), Triple(R.drawable.ic_folder_add, "Folder", onFolder),
            Triple(R.drawable.ic_history, "Sync", onSync))
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val wordStyle = Prism.type.label
        val gap = with(androidx.compose.ui.platform.LocalDensity.current) { PrismSpace.s.roundToPx() }
        androidx.compose.foundation.layout.BoxWithConstraints {
            val widest = actions.maxOf { measurer.measure(it.second, wordStyle, maxLines = 1).size.width }
            // Each pill has [gap] of room on either side of its word.
            val slot = (constraints.maxWidth - 2 * gap) / 3
            if (widest + 2 * gap <= slot) Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                actions.forEach { (icon, word, act) -> HeroAction(icon, word, Modifier.weight(1f), act) }
            } else Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                actions.forEach { (icon, word, act) -> HeroAction(icon, word, Modifier.fillMaxWidth(), act) }
            }
        }
    }
}

/**
 * rc26 (owner: "compact the buttons in the cloud card … looks classic"): a pill with the icon beside the word, as tall as
 * the kit's buttons ([dev.nostafobic.prism.design.MinTouch]); it was an 84 dp tile with the icon above. Where the two
 * don't fit side by side (a narrow phone, large text), the word alone.
 */
@Composable
private fun HeroAction(@DrawableRes icon: Int, label: String, modifier: Modifier, onClick: () -> Unit) {
    val p = Prism.palette
    val shape = RoundedCornerShape(PrismRadius.control)
    androidx.compose.ui.layout.Layout(
        content = {
            PrismIcon(icon, null, size = 18.dp, tint = p.ink)
            PrismText(label, style = Prism.type.label, color = p.ink, maxLines = 1)
        },
        modifier = modifier.heightIn(min = dev.nostafobic.prism.design.MinTouch)
            .prismClickable(label = label, haptic = true, shape = shape, onClick = onClick)
            .clip(shape).background(p.well, shape).padding(horizontal = PrismSpace.s),
    ) { (iconPart, wordPart), c ->
        val gap = PrismSpace.xs.roundToPx() + 2.dp.roundToPx()
        val glyph = iconPart.measure(androidx.compose.ui.unit.Constraints())
        val both = glyph.width + gap + wordPart.maxIntrinsicWidth(c.maxHeight) <= c.maxWidth
        val word = wordPart.measure(androidx.compose.ui.unit.Constraints(maxWidth = if (both) c.maxWidth - glyph.width - gap else c.maxWidth))
        val inner = if (both) glyph.width + gap + word.width else word.width
        val w = if (c.hasBoundedWidth) c.maxWidth.coerceAtLeast(inner) else inner
        val h = maxOf(c.minHeight, glyph.height, word.height)
        layout(w, h) {
            var x = (w - inner) / 2
            if (both) { glyph.place(x, (h - glyph.height) / 2); x += glyph.width + gap }
            word.place(x, (h - word.height) / 2)
        }
    }
}

/**
 * The card that opens the Safe: beta79, a deep gradient of the theme's own accent (it was the same violet in every theme).
 * rc27 (owner: compact box-shaped buttons): closer edges and a smaller lock, with the raised cards' lit edge and shadow.
 */
@Composable
internal fun SafeCard(open: () -> Unit) {
    val p = Prism.palette
    val shape = RoundedCornerShape(PrismRadius.card)
    Row(
        Modifier.entrance().fillMaxWidth().prismClickable(label = "Open the Safe", shape = shape, lift = true, onClick = open)
            .glassShadow(shape, CARD_SHADOW_BLUR, CARD_SHADOW_DROP, if (p.dark) CARD_SHADOW_DARK else CARD_SHADOW_LIGHT)
            .clip(shape).background(Brush.linearGradient(dev.nostafobic.prism.design.safeColours(p)), shape)
            .border(1.dp, Brush.verticalGradient(0f to Color.White.copy(alpha = 0.22f), 0.5f to Color.White.copy(alpha = 0.06f), 1f to Color.White.copy(alpha = 0.02f)), shape)
            .padding(horizontal = PrismSpace.l, vertical = PrismSpace.l),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.m + PrismSpace.xxs), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).background(Color(0x33FFFFFF), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            PrismIcon(R.drawable.ic_lock, null, size = 22.dp, tint = dev.nostafobic.prism.design.safeKey(p))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
            PrismText("Safe", style = Prism.type.title, color = Color.White)
            PrismText("Its own passphrase and fingerprint. Only you can open it.", style = Prism.type.callout, color = Color.White.copy(alpha = 0.8f))
        }
        PrismIcon(R.drawable.ic_chevron, null, size = 20.dp, tint = Color.White)
    }
}

// -------------------------------------------------------------------------------------------------
// Search, Backup and Settings tabs (N-39)
// -------------------------------------------------------------------------------------------------
