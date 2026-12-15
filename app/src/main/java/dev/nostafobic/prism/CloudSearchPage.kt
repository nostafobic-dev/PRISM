// Cloud › Search tab. Part of the Cloud side: see docs/SKELETON.md › 4.

package dev.nostafobic.prism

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
import dev.nostafobic.prism.cloud.Cloud
import dev.nostafobic.prism.cloud.CloudPhase
import dev.nostafobic.prism.cloud.resume
import dev.nostafobic.prism.cloud.signedIn
import dev.nostafobic.prism.cloud.CloudNode
import dev.nostafobic.prism.cloud.CloudSpace
import dev.nostafobic.prism.cloud.cover
import dev.nostafobic.prism.cloud.fetchToCache
import dev.nostafobic.prism.cloud.location
import dev.nostafobic.prism.cloud.search
import dev.nostafobic.prism.design.EmptyState
import dev.nostafobic.prism.design.GlassChoiceChip
import dev.nostafobic.prism.design.GlassField
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.ui.shell.LargeTitle
import dev.nostafobic.prism.ui.shell.PrismLazyPage
import kotlinx.coroutines.launch

/**
 * Finds files and folders in the cloud by name. The Safe isn't searched. rc33 (owner's suggestion 1, N-306/N-307):
 * with two or more accounts, "All accounts" searches every account's cloud at once (waking any that sleep), each result
 * marked with its account; a folder found in another account opens there ([openFolder] gets the account and folder).
 */
@Composable
internal fun CloudSearchPage(cloud: Cloud, openFolder: (account: String, folder: String) -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    val accounts = rememberAccounts()
    // Kept while PRISM runs, so a folder opened in another account leaves Search as it was.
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
    PrismLazyPage {
        item(key = "title") {
            LargeTitle("Search", if (all) "Find anything in all your accounts' clouds by its name. The Safes aren't searched."
                else "Find anything in your cloud by its name. The Safe isn't searched.", trailing = accountChip())
        }
        item(key = "field") {
            GlassField(text, { text = it.take(80) }, Modifier.fillMaxWidth(), placeholder = "File or folder name", leading = R.drawable.ic_search,
                trailing = if (text.isNotEmpty()) ({ dev.nostafobic.prism.design.PlainIconButton(R.drawable.ic_close, "Clear", { text = "" }) }) else null)
        }
        if (accounts.size > 1) item(key = "where") {
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                GlassChoiceChip("This account", !all, { SearchWhere.all.value = false })
                GlassChoiceChip("All accounts", all, { SearchWhere.all.value = true })
            }
        }
        if (all && waking > 0 && text.isNotBlank()) item(key = "waking") { Note("Opening $waking more account${if (waking == 1) "" else "s"}…") }
        when {
            text.isBlank() -> item(key = "hint") { EmptyState(R.drawable.ic_search, if (all) "Search all your clouds" else "Search your cloud", "Names are searched on this phone; nothing is sent to Telegram.") }
            results.isEmpty() -> item(key = "none") { EmptyState(R.drawable.ic_search, "No matches", "Nothing in your cloud${if (all) "s" else ""} is called anything like \"$text\".") }
            else -> {
            item(key = "count") { Note("${results.size} match${if (results.size == 1) "" else "es"}") }
            items(results, key = { it.first.accountId + ":" + it.second.id }) { (owner, node) ->
                // beta78 (owner: lists): rows slide into place, and out when they go, the others closing the gap.
                Box(Modifier.animateItem()) {
                // beta34: the explorer's row, with where it is as the second line (like the Files side's search).
                // Holding a search result opens the folder it's in. rc33: from all accounts, the account first.
                val where = owner.location(CloudSpace.Cloud, node)
                CloudEntryRow(node, 0, CloudSpace.Cloud, selecting = false, selected = false,
                    detail = if (all) (owner.profile.value?.at() ?: "Account") + " · " + where else where,
                    thumb = if (node.thumb != null || node.kind == CloudNode.Kind.Audio) ({ owner.cover(node, CloudSpace.Cloud) }) else null, onClick = {
                        if (node.folder) openFolder(owner.accountId, node.id)
                        // beta32: a song found by search streams too (beta33: and a video).
                        else if (node.kind == CloudNode.Kind.Audio || node.kind == CloudNode.Kind.Video)
                            PlayerActivity.open(context, listOf(dev.nostafobic.prism.cloud.CloudStreams.uri(CloudSpace.Cloud, node, owner.accountId)), listOf(node.name))
                        else scope.launch {
                            runCatching {
                                val file = owner.fetchToCache(node)
                                if (dev.nostafobic.prism.files.ApkInstaller.installable(node.name)) install(file, node.name.substringBeforeLast('.'))
                                else if (node.kind == CloudNode.Kind.Video || node.kind == CloudNode.Kind.Audio)
                                    PlayerActivity.open(context, listOf(GrabFiles.uriFor(context, file)), listOf(node.name))
                                else GrabFiles.open(context, GrabFiles.uriFor(context, file), node.name)
                            }.onFailure { if (it !is kotlinx.coroutines.CancellationException) toast.show(it.message ?: "Couldn't open ${node.name}.", error = true) }
                        }
                    }, onLongClick = { openFolder(owner.accountId, node.parent) })
                }
            }
            }
        }
    }
}

/** rc33: whether Search looks in all accounts (while PRISM runs; a switch of account keeps it). */
private object SearchWhere { val all = kotlinx.coroutines.flow.MutableStateFlow(false) }

/**
 * rc33: [text] in each of [clouds]' main cloud (not the Safes), folders first, then the newest; each result with the
 * cloud it's in. At most 300, like one account's search.
 */
internal fun searchClouds(clouds: List<Cloud>, text: String): List<Pair<Cloud, CloudNode>> =
    clouds.flatMap { c -> c.search(text).filter { it.first == CloudSpace.Cloud }.map { c to it.second } }
        .sortedWith(compareBy<Pair<Cloud, CloudNode>> { !it.second.folder }.thenByDescending { it.second.modified }).take(300)
