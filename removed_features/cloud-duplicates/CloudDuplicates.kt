// Removed from app/src/main/java/dev/nostafobic/prism/CloudScreen.kt in beta94 (see README.md). Not compiled.
package dev.nostafobic.prism

/**
 * Duplicates in the cloud (beta79, owner: "add duplicate file detection feature in cloud side, replace it with
 * look-alikes"; chose all files): files with exactly the same content, found from the checksum PRISM stores with every
 * file, so nothing is downloaded. The Safe isn't looked in. The oldest copy of each is kept unless you change the picks.
 */
@Composable
private fun CloudDuplicates(cloud: Cloud, onBack: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val view = androidx.compose.ui.platform.LocalView.current
    val version by cloud.version.collectAsState()
    val groups = remember(version) { cloudDuplicates(cloud.engine?.index?.all().orEmpty()) }
    val selected = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var picked by remember { mutableStateOf(false) }
    // Pick the extra copies once, when the groups are first found (and again after a change in the cloud).
    LaunchedEffect(groups) {
        selected.clear()
        selected.addAll(groups.flatMap { g -> g.sortedBy { cloudDate(it) }.drop(1).map { it.id } })
        if (!picked) { picked = true; if (groups.isEmpty()) toast.show("No duplicates in your cloud") }
    }
    var confirm by remember { mutableStateOf(false) }
    val chosen = groups.flatten().filter { it.id in selected }
    PrismLazyPage {
        item(key = "title") { LargeTitle("Duplicates", "Files in your cloud with exactly the same content.", onBack = onBack) }
        item(key = "panel") {
            GlassPanel(Modifier.animateContentSize(androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 420f))) {
                SectionTitle("Duplicate files", if (groups.isEmpty()) "None" else
                    "${groups.size} group${if (groups.size == 1) "" else "s"} · ${Formatter.formatShortFileSize(context, groups.sumOf { it.first().size * (it.size - 1) })} in extra copies")
                if (chosen.isNotEmpty()) GlassButton("Delete ${chosen.size}", { confirm = true }, Modifier.fillMaxWidth(), icon = R.drawable.ic_trash, kind = ButtonKind.Danger)
                Note("PRISM compares each file's checksum, so only true copies show, never files that just look alike. The oldest copy of each is kept unless you change the picks. The Safe isn't included.")
            }
        }
        if (groups.isEmpty()) item(key = "none") {
            Box(Modifier.animateItem()) { EmptyState(R.drawable.ic_duplicate, "No duplicates", "Every file in your cloud is one of a kind.") }
        }
        groups.forEach { group ->
            val key = group.first().sha256
            item(key = "group-$key") {
                PrismText("${group.size} copies · ${Formatter.formatShortFileSize(context, group.first().size)} each", Modifier.animateItem().padding(top = PrismSpace.s),
                    style = Prism.type.label, color = PrismColors.Muted)
            }
            items(group, key = { "dup-${it.id}" }) { node ->
                Box(Modifier.animateItem()) {
                    CloudEntryRow(node, 0, CloudSpace.Cloud, selecting = true, selected = node.id in selected,
                        onClick = {
                            if (node.id in selected) selected.remove(node.id) else selected.add(node.id)
                            dev.nostafobic.prism.design.PrismHaptics.tick(view)
                        },
                        thumb = if (node.thumb != null) ({ cloud.thumbnail(node) }) else null, detail = cloud.location(CloudSpace.Cloud, node))
                }
            }
        }
    }
    if (confirm) ConfirmDelete(chosen.size, { confirm = false },
        note = "They're deleted from your Telegram for good. One copy of each file stays.") {
        confirm = false
        val ids = chosen.map { it.id }
        ids.forEach { cloud.delete(it, CloudSpace.Cloud) }
        selected.removeAll { it in ids }
        dev.nostafobic.prism.design.PrismHaptics.confirm(view)
        toast.show("Deleting ${ids.size} extra cop${if (ids.size == 1) "y" else "ies"}")
    }
}

/** Groups of cloud files with the same checksum and size (two or more each), biggest waste first. */
internal fun cloudDuplicates(nodes: Collection<CloudNode>): List<List<CloudNode>> =
    nodes.filter { !it.folder && it.size > 0 && it.sha256.isNotBlank() }
        .groupBy { it.sha256 to it.size }.values.filter { it.size > 1 }
        .sortedByDescending { it.first().size * (it.size - 1) }


// From AlbumsUi.kt:
internal const val DUPLICATES = "duplicates"
