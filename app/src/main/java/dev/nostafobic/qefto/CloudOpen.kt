// Cloud: opening a file Qefto can't show itself. Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.qefto

import android.content.ActivityNotFoundException
import android.os.SystemClock
import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudNode
import dev.nostafobic.qefto.cloud.CloudSpace
import dev.nostafobic.qefto.cloud.fetchToCache
import dev.nostafobic.qefto.cloud.save
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.LocalFlyFx
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.ToastState
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * What a tap does with a cloud file that Qefto doesn't show itself: the explorer's way, for Search too (2.2.1: there it was
 * downloaded without a sign and then opened somewhere). A document is asked about first ([ask], [CloudAskDialog]); a file
 * being fetched says so on its row ([row]). Search has several accounts' files, so each call names its cloud.
 */
@Stable
internal class CloudOpener(private val view: android.view.View, private val scope: CoroutineScope, private val toast: ToastState,
    private val prefs: () -> Preferences, private val bounds: (Cloud, CloudNode) -> Rect?) {
    /** beta51: files being fetched to open (true once they're here), so their rows show it. */
    private val opening = mutableStateMapOf<String, Boolean>()

    /** beta96: a file that waits for a yes before it's downloaded, and where it is on the phone if it's there already. */
    internal class Asked(val cloud: Cloud, val node: CloudNode, val here: SavedFile?)
    internal var asking by mutableStateOf<Asked?>(null)

    private fun key(cloud: Cloud, node: CloudNode) = cloud.accountId + ":" + node.id

    /** What [node]'s row says while it's fetched; null when it isn't. */
    @Composable
    fun row(cloud: Cloud, node: CloudNode, space: CloudSpace): Opening? = opening[key(cloud, node)]?.let { done -> openingState(cloud, space, node.id, done) }

    /** Fetches [node] (its row shows how far), then hands the file to [use]. A tap on a file already coming does nothing. */
    fun fetching(cloud: Cloud, node: CloudNode, space: CloudSpace, use: suspend (File) -> Unit) {
        val key = key(cloud, node)
        if (key in opening) return
        opening[key] = false
        scope.launch {
            try {
                val started = SystemClock.uptimeMillis()
                val file = cloud.fetchToCache(node, space)
                // A file that had to come from the cloud shows its tick for a moment; one already here opens at once.
                if (SystemClock.uptimeMillis() - started > 250) { opening[key] = true; delay(420) }
                use(file)
            } catch (e: ActivityNotFoundException) { toast.show(tr("No app here opens {}.", node.name), error = true)
            } catch (e: Exception) {
                if (e !is CancellationException) toast.show(e.message?.let(::told) ?: tr("Couldn't open {}.", node.name), error = true)
            } finally { opening.remove(key) }
        }
    }

    /** Fetches [node], then opens it in another app. */
    fun elsewhere(cloud: Cloud, node: CloudNode, space: CloudSpace) =
        fetching(cloud, node, space) { file -> openGrowing(view, GrabFiles.uriFor(view.context, file), node.name, bounds(cloud, node)) }

    /**
     * beta96: a document is asked about before it's downloaded, saved in Downloads / Qefto / Cloud (where Save puts it) with
     * its progress on Backup, then opened; one already there opens at once.
     */
    fun ask(cloud: Cloud, node: CloudNode) {
        scope.launch {
            val here = withContext(Dispatchers.IO) { GrabFiles.existing(view.context, prefs().destination.copy(section = "Cloud"), node.name, node.size) }
            asking = Asked(cloud, node, here)
        }
    }

    /** Opens the copy on the phone. */
    internal fun openHere(asked: Asked, saved: SavedFile) {
        runCatching { openGrowing(view, saved.uri, asked.node.name, bounds(asked.cloud, asked.node)) }
            .onFailure { toast.show(tr("No app here opens {}.", asked.node.name), error = true) }
    }

    internal fun download(asked: Asked) {
        val node = asked.node
        toast.show(tr("Downloading {}", node.name))
        scope.launch {
            runCatching { asked.cloud.save(node, prefs().destination, CloudSpace.Cloud) }
                .onSuccess { openHere(asked, it) }
                .onFailure { e -> if (e !is CancellationException) toast.show(e.message?.let(::told) ?: tr("Couldn't download {}.", node.name), error = true) }
        }
    }
}

/** The page's [CloudOpener]; [bounds]: where a file's row is on the screen, for another app to grow out of. Its question is [CloudAskDialog]. */
@Composable
internal fun rememberCloudOpener(prefs: Preferences, bounds: (Cloud, CloudNode) -> Rect?): CloudOpener {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    val now by rememberUpdatedState(prefs)
    val where by rememberUpdatedState(bounds)
    return remember(view, scope, toast) { CloudOpener(view, scope, toast, { now }, { cloud, node -> where(cloud, node) }) }
}

/** "Download this file?", or that it's on the phone already. */
@Composable
internal fun CloudAskDialog(opener: CloudOpener, prefs: Preferences) {
    val context = LocalContext.current
    val fly = LocalFlyFx.current
    val asked = opener.asking ?: return
    val here = asked.here
    val dismiss = { opener.asking = null }
    val size = num(Formatter.formatShortFileSize(context, asked.node.size))
    GlassDialog(dismiss, if (here != null) tr("It's on this phone") else tr("Download this file?"), actions = {
        GlassButton(tr("Cancel"), dismiss, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        if (here != null) GlassButton(tr("Open"), { dismiss(); opener.openHere(asked, here) }, kind = ButtonKind.Primary)
        else GlassButton(tr("Download"), {
            dismiss()
            fly.fly(R.drawable.ic_download, "tab:cloud-backup")
            opener.download(asked)
        }, kind = ButtonKind.Primary)
    }) {
        QeftoText(asked.node.name, style = Qefto.type.headline, maxLines = 2)
        if (here != null) Note(tr("{} · already in {} / Cloud, so it opens from there.", size, prefs.destination.label))
        else Note(tr("{}. Qefto can't show this kind of file itself, so it's saved in {} / Cloud and opens in another app when it's here. Its progress shows on Backup.", size, prefs.destination.label))
    }
}
