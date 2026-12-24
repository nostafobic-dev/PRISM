package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.cloud.PhoneSpace
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.FadeInImage
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDivider
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoListSheet
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.TickRow
import dev.nostafobic.qefto.design.TickRowIcon
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.files.FileKind
import dev.nostafobic.qefto.files.PhoneFile
import dev.nostafobic.qefto.files.PhoneFiles

/*
 * Cloud's settings › Free up space: which files leave the phone (2.1.0, 371, the owner's pick A). One list, largest first,
 * every file with a tick; it was five long paths and "and 80 more", with nothing to leave out.
 */

/**
 * The phone files Free up space found (account id → copy), largest first. All are ticked to begin with; [stay] holds those
 * the owner unticked, by path, which are never deleted.
 */
internal class FreeUp(found: List<Pair<String, PhoneSpace.Copy>>) {
    val rows = found.sortedWith(compareByDescending<Pair<String, PhoneSpace.Copy>> { it.second.node.size }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.second.file.name }
        .thenBy { it.second.file.path })
    var stay by mutableStateOf(emptySet<String>())
        private set

    /** What Delete deletes: the ticked files, and no other. */
    val going by derivedStateOf { rows.filter { goes(it.second) } }
    val bytes by derivedStateOf { going.sumOf { it.second.node.size } }

    fun goes(copy: PhoneSpace.Copy) = copy.file.path !in stay

    val all get() = when (going.size) { rows.size -> ToggleableState.On; 0 -> ToggleableState.Off; else -> ToggleableState.Indeterminate }

    /** A tap on All files: all of them, or none if all were ticked. */
    fun toggleAll() { stay = if (stay.isEmpty()) rows.mapTo(HashSet()) { it.second.file.path } else emptySet() }

    fun toggle(copy: PhoneSpace.Copy) { stay = copy.file.path.let { if (it in stay) stay - it else stay + it } }
}

/** The list. [many]: more than one account's cloud was looked in. [delete] gets the ticked files. */
@Composable
internal fun FreeUpSheet(free: FreeUp, many: Boolean, close: () -> Unit, delete: (List<Pair<String, PhoneSpace.Copy>>) -> Unit) {
    val context = LocalContext.current
    fun size(bytes: Long) = num(Formatter.formatShortFileSize(context, bytes))
    val list = rememberLazyListState()
    var whole by remember { mutableStateOf(false) }
    // Back to the top as it gets short again, or it would show its end.
    LaunchedEffect(whole) { if (!whole) list.scrollToItem(0) }
    val count = free.rows.size
    val going = free.going.size
    QeftoListSheet(close, if (going == 0) tr("Nothing to free up") else tr("Free up {}?", size(free.bytes)), list, actions = {
        GlassButton(tr("Cancel"), close, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(if (going == 0) tr("Delete") else tr("Delete {}", files(going)), { free.going.let { if (it.isNotEmpty()) delete(it) } }, kind = ButtonKind.Danger, enabled = going > 0)
    }, under = if (count <= FREE_UP_FIRST) null else ({
        GlassButton(if (whole) tr("Show fewer") else tr("Show all {}", files(count)), { whole = !whole }, Modifier.fillMaxWidth(), kind = ButtonKind.Secondary)
    })) {
        item("words") {
            Note(if (many) tr("Your accounts' clouds keep an exact copy of each file, and Bring back downloads it again. Untick what should stay on this phone.")
                else tr("Your cloud keeps an exact copy of each file, and Bring back downloads it again. Untick what should stay on this phone."),
                modifier = Modifier.padding(bottom = QeftoSpace.s))
        }
        item("all") {
            TickRow(tr("All files"), tr("{} of {} · {}", going, count, size(free.bytes)), free.all, free::toggleAll) { TickRowIcon(R.drawable.ic_file) }
            GlassDivider(Modifier.padding(vertical = QeftoSpace.xs))
        }
        items(if (whole) free.rows else free.rows.take(FREE_UP_FIRST), key = { it.second.file.path }) { (_, copy) ->
            TickRow(copy.file.name, "${folder(copy)} · ${size(copy.node.size)}", if (free.goes(copy)) ToggleableState.On else ToggleableState.Off, { free.toggle(copy) },
                lines = 1, cut = TextOverflow.MiddleEllipsis, quiet = true) { Picture(copy) }
        }
    }
}

private fun files(n: Int) = if (n == 1) tr("1 file") else tr("{} files", n)

/** The folder a file is in, by its own name. */
private fun folder(copy: PhoneSpace.Copy) = copy.file.parentFile.let { if (it == null || it == PhoneFiles.root) tr("Internal storage") else it.name }

/** A photo's or video's own small picture, an app's icon, or the icon of what it is, as in Files' lists. */
@Composable
private fun Picture(copy: PhoneSpace.Copy) {
    val context = LocalContext.current
    val file = remember(copy) { PhoneFile(copy.file.path, copy.file.name, copy.node.size, 0, folder = false) }
    val preview by produceState<Bitmap?>(null, file) {
        if (file.kind == FileKind.Image || file.kind == FileKind.Video || file.kind == FileKind.Apk) value = PhoneFiles.thumbnail(context, file, PreviewSize.Row)
    }
    Box(Modifier.size(CARD_PREVIEW).clip(RoundedCornerShape(12.dp)).background(QeftoColors.Well), contentAlignment = Alignment.Center) {
        val image = preview
        if (image != null) FadeInImage(image, Modifier.fillMaxSize()) else QeftoIcon(fileKindIcon(file.kind), null, size = 20.dp, tint = QeftoColors.Silver)
    }
}

/** How many files the list shows before Show all. */
internal const val FREE_UP_FIRST = 5
