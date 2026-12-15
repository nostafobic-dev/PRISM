// Cloud › Search tab. Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.prism

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import dev.nostafobic.prism.cloud.Cloud
import dev.nostafobic.prism.cloud.CloudNode
import dev.nostafobic.prism.cloud.CloudSpace
import dev.nostafobic.prism.cloud.cover
import dev.nostafobic.prism.cloud.fetchToCache
import dev.nostafobic.prism.cloud.location
import dev.nostafobic.prism.cloud.search
import dev.nostafobic.prism.design.EmptyState
import dev.nostafobic.prism.design.GlassField
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.ui.shell.LargeTitle
import dev.nostafobic.prism.ui.shell.PrismLazyPage
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

/** Finds files and folders in the cloud by name. The Safe isn't searched. */
@Composable
internal fun CloudSearchPage(cloud: Cloud, openFolder: (String) -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    val version by cloud.version.collectAsState()
    val results = remember(text, version) { cloud.search(text).filter { it.first == CloudSpace.Cloud }.map { it.second } }
    val install = rememberInstaller()
    PrismLazyPage {
        item(key = "title") { LargeTitle("Search", "Find anything in your cloud by its name. The Safe isn't searched.") }
        item(key = "field") {
            GlassField(text, { text = it.take(80) }, Modifier.fillMaxWidth(), placeholder = "File or folder name", leading = R.drawable.ic_search,
                trailing = if (text.isNotEmpty()) ({ dev.nostafobic.prism.design.PlainIconButton(R.drawable.ic_close, "Clear", { text = "" }) }) else null)
        }
        when {
            text.isBlank() -> item(key = "hint") { EmptyState(R.drawable.ic_search, "Search your cloud", "Names are searched on this phone; nothing is sent to Telegram.") }
            results.isEmpty() -> item(key = "none") { EmptyState(R.drawable.ic_search, "No matches", "Nothing in your cloud is called anything like \"$text\".") }
            else -> {
            item(key = "count") { Note("${results.size} match${if (results.size == 1) "" else "es"}") }
            items(results, key = { it.id }) { node ->
                // beta78 (owner: lists): rows slide into place, and out when they go, the others closing the gap.
                Box(Modifier.animateItem()) {
                // beta34: the explorer's row, with where it is as the second line (like the Files side's search).
                // Holding a search result opens the folder it's in.
                CloudEntryRow(node, 0, CloudSpace.Cloud, selecting = false, selected = false, detail = cloud.location(CloudSpace.Cloud, node),
                    thumb = if (node.thumb != null || node.kind == CloudNode.Kind.Audio) ({ cloud.cover(node, CloudSpace.Cloud) }) else null, onClick = {
                        if (node.folder) openFolder(node.id)
                        // beta32: a song found by search streams too (beta33: and a video).
                        else if (node.kind == CloudNode.Kind.Audio || node.kind == CloudNode.Kind.Video)
                            PlayerActivity.open(context, listOf(dev.nostafobic.prism.cloud.CloudStreams.uri(CloudSpace.Cloud, node, cloud.accountId)), listOf(node.name))
                        else scope.launch {
                            runCatching {
                                val file = cloud.fetchToCache(node)
                                if (dev.nostafobic.prism.files.ApkInstaller.installable(node.name)) install(file, node.name.substringBeforeLast('.'))
                                else if (node.kind == CloudNode.Kind.Video || node.kind == CloudNode.Kind.Audio)
                                    PlayerActivity.open(context, listOf(GrabFiles.uriFor(context, file)), listOf(node.name))
                                else GrabFiles.open(context, GrabFiles.uriFor(context, file), node.name)
                            }.onFailure { if (it !is kotlinx.coroutines.CancellationException) toast.show(it.message ?: "Couldn't open ${node.name}.", error = true) }
                        }
                    }, onLongClick = { openFolder(node.parent) })
                }
            }
            }
        }
    }
}
