// Cloud › full-page folder choices: a phone folder to back up, phone folders, cloud folders.
// Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.qefto

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import dev.nostafobic.qefto.files.PhoneFiles
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.CameraBackup
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.EmptyState
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.PageIntro
import dev.nostafobic.qefto.ui.shell.QeftoLazyPage
import kotlinx.coroutines.flow.first

/**
 * Choosing a folder to back up (beta78, owner: "instead of a pop up window, show a full screen folder selection page"):
 * a page of its own, like the Files browser. Tap a folder to go in (the page slides in from the right; Back or the
 * arrow goes up), and **Back up** keeps the folder you're in. Folders already backed up show a tick.
 */
@Composable
internal fun BackupFolderPage(close: () -> Unit, pick: (java.io.File) -> Unit) {
    val context = LocalContext.current
    val chosen = remember { CameraBackup.settings(context).folders.toSet() }
    PhoneFolderPage("Choose a folder", PageIntro("cloud.backup.folder", "Pick the folder to keep in your cloud, with its subfolders."), chosen, "Backed up", "This folder is already backed up.",
        { folder, top -> if (top) "Back up all of Internal storage" else "Back up ${folder.name}" }, R.drawable.ic_cloud_upload, close, pick)
}

/**
 * A full page for choosing a folder on the phone (beta78 for Folder backup; beta79 also for the folders that fill an
 * album of your own): tap a folder to go in, Back or the arrow to go up, the main button chooses the folder you're in.
 * Folders in [chosen] show [chosenLabel] with a tick; there the button is off unless [toggles] (it then takes it away).
 */
@Composable
internal fun PhoneFolderPage(title: String, intro: PageIntro, chosen: Set<String>, chosenLabel: String, chosenNote: String,
    action: (java.io.File, Boolean) -> String, @DrawableRes icon: Int, close: () -> Unit, pick: (java.io.File) -> Unit, toggles: Boolean = false,
    removeAction: (java.io.File) -> String = { "Stop using ${it.name}" }) {
    val root = dev.nostafobic.qefto.files.PhoneFiles.root
    var at by rememberSaveable { mutableStateOf(root.path) }
    fun depth(path: String) = path.removePrefix(root.path).count { it == '/' }
    fun up() { at = if (at == root.path) at else java.io.File(at).parent?.takeIf { it.startsWith(root.path) } ?: root.path }
    BackHandler { if (at == root.path) close() else up() }
    dev.nostafobic.qefto.design.PageSwitch(at, label = "Folder page", forward = { from, to -> depth(to) >= depth(from) }) { path ->
        val current = java.io.File(path)
        val top = path == root.path
        val folders by androidx.compose.runtime.produceState<List<java.io.File>?>(null, path) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                current.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith('.') && it.name != "Android" }.sortedBy { it.name.lowercase() }
            }
        }
        val isChosen = path in chosen
        dev.nostafobic.qefto.ui.shell.QeftoLazyPage {
            item(key = "title") {
                LargeTitle(if (top) title else current.name, if (top) null else path.removePrefix(root.path).trimStart('/').replace("/", " / "),
                    onBack = { if (top) close() else up() }, intro = intro.takeIf { top })
            }
            item(key = "pick") {
                if (isChosen && toggles) GlassButton(removeAction(current), { pick(current) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_close, kind = ButtonKind.Danger)
                else GlassButton(action(current, top), { pick(current) }, Modifier.fillMaxWidth(), icon = icon, kind = ButtonKind.Primary, enabled = !isChosen)
            }
            if (isChosen) item(key = "already") { Note(chosenNote) }
            val list = folders
            when {
                // beta89 (owner): rows shaped like folders stand in while they load.
                list == null -> items(6, key = { "loading-$it" }) { dev.nostafobic.qefto.design.SkeletonRow(it) }
                list.isEmpty() -> item(key = "none") { EmptyState(R.drawable.ic_folder, "No folders inside", "Choose this folder, or go back up.") }
                else -> items(list, key = { it.path }) { folder ->
                    Box(Modifier.animateItem()) {
                        ExplorerRow(folder.name, if (folder.path in chosen) chosenLabel else "Folder", R.drawable.ic_folder, folder = true,
                            selecting = false, selected = false, onClick = { at = folder.path }) {
                            if (folder.path in chosen) QeftoIcon(R.drawable.ic_check, chosenLabel, size = 14.dp, tint = QeftoColors.Success)
                        }
                    }
                }
            }
        }
    }
}

/**
 * The cloud's version of [PhoneFolderPage] (beta79, for the folders that fill an album of your own): its folders, by
 * their path of names ("Holiday/Day 1"); the Safe's aren't here.
 */
@Composable
internal fun CloudFolderPage(cloud: Cloud, title: String, intro: PageIntro, chosen: Set<String>, close: () -> Unit, pick: (String) -> Unit) {
    val index = cloud.engine?.index
    var at by rememberSaveable { mutableStateOf(CloudIndex.ROOT) }
    fun pathOf(id: String) = index?.path(id).orEmpty().joinToString("/") { it.name }
    fun depth(id: String) = index?.path(id)?.size ?: 0
    fun up() { at = index?.get(at)?.parent ?: CloudIndex.ROOT }
    BackHandler { if (at == CloudIndex.ROOT) close() else up() }
    dev.nostafobic.qefto.design.PageSwitch(at, label = "Cloud folder page", forward = { from, to -> depth(to) >= depth(from) }) { id ->
        val top = id == CloudIndex.ROOT
        val path = pathOf(id)
        val folders = remember(id) { index?.children(id).orEmpty().filter { it.folder }.sortedBy { it.name.lowercase() } }
        val isChosen = path in chosen
        dev.nostafobic.qefto.ui.shell.QeftoLazyPage {
            item(key = "title") {
                LargeTitle(if (top) title else index?.get(id)?.name.orEmpty(), if (top) null else path.replace("/", " / "), onBack = { if (top) close() else up() },
                    intro = intro.takeIf { top })
            }
            if (!top) item(key = "pick") {
                if (isChosen) GlassButton("Stop using ${index?.get(id)?.name.orEmpty()}", { pick(path) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_close, kind = ButtonKind.Danger)
                else GlassButton("Use ${index?.get(id)?.name.orEmpty()}", { pick(path) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_albums, kind = ButtonKind.Primary)
            }
            if (folders.isEmpty()) item(key = "none") { EmptyState(R.drawable.ic_folder, "No folders inside", if (top) "Make folders in your cloud first." else "Choose this folder, or go back up.") }
            else items(folders, key = { it.id }) { folder ->
                Box(Modifier.animateItem()) {
                    val inUse = pathOf(folder.id) in chosen
                    ExplorerRow(folder.name, if (inUse) "Fills this album" else "Folder", R.drawable.ic_folder, folder = true,
                        selecting = false, selected = false, onClick = { at = folder.id }) {
                        if (inUse) QeftoIcon(R.drawable.ic_check, "Fills this album", size = 14.dp, tint = QeftoColors.Success)
                    }
                }
            }
        }
    }
}
