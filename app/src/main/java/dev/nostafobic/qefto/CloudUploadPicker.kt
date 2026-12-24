// Cloud › Upload: the upload picker (phone files and folders, other apps) and the question about
// files already in the cloud (FolderTwinsGate). Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.qefto

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.files.PhoneFiles
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudIndex
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.cloud.engineFor
import dev.nostafobic.qefto.cloud.folderTwins
import dev.nostafobic.qefto.cloud.upload
import dev.nostafobic.qefto.cloud.uploadFiles
import dev.nostafobic.qefto.cloud.uploadFolderInto
import dev.nostafobic.qefto.design.softEdges
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoStepSheet
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

/**
 * Upload (beta72, owner: "an Upload button that opens the Files browser"): QEFTO's own Files browser as a picker for
 * the cloud folder [target]. A tap picks a file, holding a folder picks all of it, and Upload sends them there; then
 * [close] returns to the folder. Android's own picker stays one tap away (From another app) for files QEFTO's browser
 * can't reach (other apps' storage, a memory card, Drive), and is all there is while "All files access" is off.
 * beta88 (owner: "no folder uploading option in the safe"): the Safe's Add here is the same picker, folders and their
 * sub-folders too, with Copy or Move (the originals leave the phone once they're stored in the Safe).
 */
/** beta97: folders about to go up, what they're called on screen, and how to start once asked ([FolderTwinsGate]). */
internal class FolderUpload(val folders: List<java.io.File>, val space: CloudSpace, val into: String, val go: (moves: Map<String, String>) -> Unit)

/**
 * beta97 (owner: "when I upload a folder, if some files of the folder already exist in cloud, don't upload the files
 * twice, instead, move the existing files in that uploaded folder. Ask for confirmation … showing a list of the already
 * existing files"; chose Move them in): before [request]'s folders go up, the files already in the cloud are found; if
 * there are any, they're listed (each with where it is now), all ticked, and the ticked ones move into the new folder
 * instead of being uploaded. An unticked one stays where it is (and isn't uploaded twice either).
 */
@Composable
internal fun FolderTwinsGate(request: FolderUpload?, dismiss: () -> Unit) {
    request ?: return
    val context = LocalContext.current
    // rc33: the account on screen's cloud.
    val cloud = rememberShownCloud()
    var twins by remember(request) { mutableStateOf<List<Cloud.Twin>?>(null) }
    val these = request.folders.size != 1
    val left = remember(request) { androidx.compose.runtime.mutableStateListOf<String>() }
    LaunchedEffect(request) {
        val found = runCatching { cloud.folderTwins(request.folders, request.space) }.getOrDefault(emptyList())
        if (found.isEmpty()) { request.go(emptyMap()); dismiss() } else twins = found
    }
    // 373: one pop-up, whose answer slides in where it was checking (it was two, the first cut off).
    QeftoStepSheet(dismiss, twins, title = { if (it == null) tr("Checking your cloud…") else tr("{} already in your cloud", it.size) }, key = { it == null }, actions = { list ->
        GlassButton(tr("Cancel"), dismiss, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        val moving = list?.count { it.file.path !in left } ?: 0
        if (list != null) GlassButton(if (moving > 0) tr("Move {} in, upload", moving) else tr("Upload"), {
            request.go(list.filter { it.file.path !in left }.associate { it.file.path to it.node.id }); dismiss()
        }, kind = ButtonKind.Primary)
    }) { list ->
        if (list == null) {
            Note(if (these) tr("Looking for files of these folders that are already in your cloud, so none goes up twice.") else tr("Looking for files of {} that are already in your cloud, so none goes up twice.", request.into))
            GlassProgress(null)
            return@QeftoStepSheet
        }
        Note(if (these) tr("These files of the folders are already in your cloud. Instead of being uploaded again, the ticked ones move into them. Untick one to leave it where it is; it isn't uploaded twice either way.")
            else tr("These files of {} are already in your cloud. Instead of being uploaded again, the ticked ones move into {}. Untick one to leave it where it is; it isn't uploaded twice either way.", request.into, request.into))
        val rows = androidx.compose.foundation.lazy.rememberLazyListState()
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp).softEdges(rows), state = rows,
            verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
            items(list, key = { it.file.path }) { t ->
                ExplorerRow(t.file.name, tr("Now in {}", t.where), R.drawable.ic_doc, folder = false, selecting = true, selected = t.file.path !in left,
                    onClick = { if (t.file.path in left) left.remove(t.file.path) else left.add(t.file.path) })
            }
        }
    }
}

@Composable
internal fun CloudUploadPicker(cloud: Cloud, prefs: Preferences, target: String, space: CloudSpace, close: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val fly = dev.nostafobic.qefto.design.LocalFlyFx.current
    val granted = dev.nostafobic.qefto.rememberFilesAccess()
    val safe = space == CloudSpace.Safe
    val where = if (target == CloudIndex.ROOT) (if (safe) tr("the top of the Safe") else tr("the top of your cloud"))
        else cloud.engineFor(space)?.index?.get(target)?.name ?: tr("this folder")
    var pickedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var pickedFiles by remember { mutableStateOf<Pair<List<java.io.File>, List<java.io.File>>?>(null) }
    val other = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        if (safe) { pickedUris = uris; return@rememberLauncherForActivityResult }
        cloud.upload(uris, target)
        fly.fly(R.drawable.ic_cloud_upload, "tab:cloud-backup")
        toast.show(if (uris.size == 1) tr("Uploading 1 file") else tr("Uploading {} files", uris.size))
        close()
    }
    // beta96: Installed apps, beside the phone's files and another app's. rc3 (owner: "you placed installed apk upload
    // button on the top, put it inside apks option"): with All files access it's APKs → Installed; without it (no APKs
    // tile to open), it stays beside From another app.
    var installed by rememberSaveable { mutableStateOf(false) }
    var asking by remember { mutableStateOf<FolderUpload?>(null) }
    val fromApps: @Composable () -> Unit = {
        dev.nostafobic.qefto.design.ButtonRow {
            GlassButton(tr("Installed apps"), { installed = true }, Modifier.weight(1f), icon = R.drawable.ic_apps, kind = ButtonKind.Secondary)
            GlassButton(tr("From another app"), { other.launch(arrayOf("*/*")) }, Modifier.weight(1f), icon = R.drawable.ic_link, kind = ButtonKind.Secondary)
        }
    }
    val fromOther: @Composable () -> Unit = {
        GlassButton(tr("From another app"), { other.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_link, kind = ButtonKind.Secondary)
    }
    val to = when {
        target != CloudIndex.ROOT -> tr("To {}.", where)
        safe -> tr("To the top of the Safe.")
        else -> tr("To the top of your cloud.")
    }
    val title = if (safe) tr("Add to the Safe") else tr("Upload")
    // rc6 (owner's item 10, N-251): Installed apps comes in from the right, the picker back from the left (its own
    // Back closes it).
    dev.nostafobic.qefto.design.PageSwitch(installed, label = "Upload installed apps", forward = { _, to -> to }) { apps ->
    if (apps) dev.nostafobic.qefto.CloudAppsPicker(target, space, where) { installed = false }
    else if (!granted) dev.nostafobic.qefto.AccessGate(title, onBack = close, extra = fromApps)
    else dev.nostafobic.qefto.PhoneBrowser(prefs, title, to,
        intro = if (safe) dev.nostafobic.qefto.ui.shell.PageIntro("safe.add", tr("Tap files to pick them, or hold a folder to add all of it, with its folders inside."))
        else dev.nostafobic.qefto.ui.shell.PageIntro("cloud.upload", tr("Tap files to pick them, or hold a folder to send all of it.")),
        upload = { files, folders ->
            if (safe) pickedFiles = files to folders
            else if (folders.isEmpty()) { if (files.isNotEmpty()) cloud.uploadFiles(files, target); close() }
            // beta97: files of the folders already in the cloud are asked about first (FolderTwinsGate).
            else asking = FolderUpload(folders, space, folders[0].name) { moves ->
                if (files.isNotEmpty()) cloud.uploadFiles(files, target)
                folders.forEach { cloud.uploadFolderInto(it, target, moves = moves) }
                close()
            }
        }, uploadLabel = if (safe) tr("Add") else tr("Upload"), onBack = close, homeExtra = fromOther,
        installedApps = { back -> dev.nostafobic.qefto.CloudAppsPicker(target, space, where, title = tr("APKs"), close = back) })
    }
    FolderTwinsGate(asking) { asking = null }

    if (pickedUris.isNotEmpty()) SafeCopyOrMove(if (pickedUris.size == 1) tr("1 file") else tr("{} files", pickedUris.size), { pickedUris = emptyList() },
        copy = { cloud.upload(pickedUris, target, space) },
        move = {
            cloud.upload(pickedUris, target, space, removeOriginals = true) { kept ->
                if (kept > 0) toast.show(if (kept == 1) tr("Added. 1 original couldn't be removed from the phone; delete it yourself.") else tr("Added. {} originals couldn't be removed from the phone; delete them yourself.", kept))
            }
        }, done = { pickedUris = emptyList(); fly.fly(R.drawable.ic_lock, "tab:cloud-backup"); close() })
    pickedFiles?.let { (files, folders) ->
        val what = listOfNotNull(
            files.size.takeIf { it > 0 }?.let { if (it == 1) tr("1 file") else tr("{} files", it) },
            folders.size.takeIf { it > 0 }?.let { if (it == 1) tr("1 folder") else tr("{} folders", it) },
        ).reduceOrNull { a, b -> tr("{} and {}", a, b) }.orEmpty()
        SafeCopyOrMove(what, { pickedFiles = null },
            copy = {
                if (files.isNotEmpty()) cloud.uploadFiles(files, target, space)
                folders.forEach { cloud.uploadFolderInto(it, target, space) }
            },
            move = {
                if (files.isNotEmpty()) cloud.uploadFiles(files, target, space) { file, stored -> if (stored) PhoneFiles.delete(context, file) }
                folders.forEach { cloud.uploadFolderInto(it, target, space, removeOriginals = true) }
            }, folders = folders.isNotEmpty(),
            done = {
                pickedFiles = null
                fly.fly(R.drawable.ic_lock, "tab:cloud-backup")
                toast.show(tr("Adding {} to the Safe", what))
                close()
            })
    }
}
