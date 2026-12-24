package dev.nostafobic.qefto

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil.compose.AsyncImage
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.EmptyState
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassIconButton
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassProgress
import dev.nostafobic.qefto.design.GlassSegmented
import dev.nostafobic.qefto.design.GlassStyle
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.StatusDot
import dev.nostafobic.qefto.design.glass
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.design.trAs
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.PageIntro
import dev.nostafobic.qefto.ui.shell.QeftoLazyPage
import kotlinx.coroutines.delay

/** The Queue's three views. rc7: a download the user stopped leaves the queue, so Failed holds only real failures. */
internal enum class QueueFilter(private val called: String) {
    ACTIVE(msg("Active")), DONE(msg("Finished")), FAILED(msg("Failed"));

    val label: String get() = if (this == DONE) trAs("Done", tr(called)) else tr(called)

    fun matches(job: DownloadJob) = when (this) {
        ACTIVE -> job.state.active
        DONE -> job.state == JobState.DONE
        FAILED -> job.state == JobState.FAILED
    }

    companion object {
        fun of(job: DownloadJob) = entries.firstOrNull { it.matches(job) } ?: FAILED
    }
}

/**
 * [focus] is a job to bring into view (from the download notification) and the event that asked, so the
 * same job can be focused again later.
 */
@Composable
internal fun QueueScreen(jobs: List<DownloadJob>, store: GrabStore, requestNotifications: () -> Unit, onPlay: (Uri, String) -> Unit,
    focus: Pair<String, Long>? = null, start: QueueFilter = QueueFilter.ACTIVE) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var filterName by rememberSaveable { mutableStateOf(start.name) }
    val filter = QueueFilter.valueOf(filterName)
    val count = jobs.count { it.state.active }
    val completed = jobs.count { it.state == JobState.DONE }
    val failed = jobs.count { QueueFilter.FAILED.matches(it) }
    val visible = remember(jobs, filter) { jobs.filter(filter::matches) }
    val list = rememberLazyListState()
    var highlighted by remember { mutableStateOf<String?>(null) }
    // Saved with the section, so returning to the Queue later doesn't replay an old focus request.
    var handled by rememberSaveable { mutableLongStateOf(0L) }
    // Checked on every resume: the user may have turned notifications on or off in Android's settings.
    var notifying by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) { notifying = NotificationManagerCompat.from(context).areNotificationsEnabled(); onPauseOrDispose { } }

    LaunchedEffect(focus) {
        if (focus == null || focus.second == handled) return@LaunchedEffect
        handled = focus.second
        val job = jobs.firstOrNull { it.id == focus.first } ?: return@LaunchedEffect
        val target = QueueFilter.of(job)
        filterName = target.name
        val index = jobs.filter(target::matches).indexOfFirst { it.id == job.id }
        if (index >= 0) list.animateScrollToItem(index + HEADER_ROWS + if (count > 0 && !notifying) 1 else 0)
        highlighted = job.id
        delay(2_500)
        highlighted = null
    }

    QeftoLazyPage(state = list) {
        item(key = "title", contentType = "title") {
            LargeTitle(tr("Queue"), if (jobs.isEmpty()) null else tr("{} active · {} done · {} failed", count, completed, failed),
                intro = if (jobs.isEmpty()) PageIntro("download.queue", tr("Track progress and open saved files.")) else null)
        }
        item(key = "filter", contentType = "filter") {
            GlassSegmented(QueueFilter.entries.map { it to it.label }, filter, { filterName = it.name }, Modifier.fillMaxWidth())
        }
        if (count > 0 && !notifying) item(key = "notifications", contentType = "note") {
            GlassPanel(Modifier.animateItem(), spacing = QeftoSpace.s, contentPadding = CardPadding) {
                QeftoText(tr("Notifications are off"), style = Qefto.type.body)
                Note(tr("Downloads keep running. Their progress shows here instead of in the notification shade."))
                GlassButton(tr("Turn on"), {
                    runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
                }, icon = R.drawable.ic_settings, kind = ButtonKind.Secondary)
            }
        }
        if (visible.isEmpty()) item(key = "empty", contentType = "empty") {
            EmptyState(R.drawable.ic_queue, when (filter) {
                QueueFilter.ACTIVE -> tr("Nothing downloading")
                QueueFilter.DONE -> tr("No finished downloads")
                QueueFilter.FAILED -> tr("No failed or cancelled downloads")
            }, when {
                jobs.isEmpty() -> tr("Analyze a link in Download to add your first item.")
                filter == QueueFilter.ACTIVE -> tr("Queued, scheduled and running downloads appear here.")
                else -> tr("Items matching this filter appear here.")
            }, Modifier.animateItem())
        }
        items(visible, key = { it.id }, contentType = { if (it.state.active) "active" else "finished" }) { job ->
            // beta78 (owner: lists): rows slide into place, and out when they go, the others closing the gap.
            Box(Modifier.animateItem()) {
            JobCard(job, highlighted == job.id,
                onRemove = {
                    store.dismiss(job.id)?.let { removed -> toast.show(tr("Removed from queue"), tr("Undo")) { store.undo(removed) } }
                },
                onCancel = { DownloadService.cancelJob(context, job.id) },
                onRetry = {
                    val retry = store.enqueue(job.plan.copy(destination = store.settings.value.destination.forMedia(job.plan.audio)))
                    try {
                        DownloadService.start(context); requestNotifications(); filterName = QueueFilter.ACTIVE.name
                    } catch (e: Exception) { store.update(retry.id) { it.copy(state = JobState.FAILED, status = userError(e)) } }
                },
                onCaptions = { runCatching { DownloadService.retryCaptions(context, job.id) }.onFailure { toast.show(told(userError(it)), error = true) } },
                onFile = { share -> runCatching {
                    if (!share && GrabFiles.mimeType(job.fileName).let { it.startsWith("video/") || it.startsWith("audio/") })
                        onPlay(Uri.parse(job.uri), job.fileName)
                    else GrabFiles.open(context, Uri.parse(job.uri), job.fileName, share) }
                    .onFailure { toast.show(tr("Couldn't open the saved file."), error = true) } })
            }
        }
    }
}

/** Rows above the first job in the Queue list (title and filter), not counting the notifications note. */
private const val HEADER_ROWS = 2

private val CardPadding = PaddingValues(start = QeftoSpace.m, end = QeftoSpace.s, top = QeftoSpace.s + 2.dp, bottom = QeftoSpace.s + 2.dp)
private val Thumb = 44.dp

/**
 * A compact queue card: thumbnail, title, state and one status line in a single row, then either the
 * progress bar (active) or the actions (finished). Touch targets stay 48 dp.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JobCard(job: DownloadJob, highlighted: Boolean, onRemove: () -> Unit, onCancel: () -> Unit, onRetry: () -> Unit,
    onCaptions: () -> Unit, onFile: (Boolean) -> Unit) {
    var now by remember(job.retryAt) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(job.retryAt) { while (job.retryAt > now) { delay(1_000); now = System.currentTimeMillis() } }
    val wait = ((job.retryAt - now + 999) / 1000).coerceAtLeast(0)
    val stateColor = when (job.state) {
        JobState.FAILED -> QeftoColors.Fault
        JobState.DONE -> if (job.missingCaptions) QeftoColors.Caution else QeftoColors.Success
        JobState.CANCELLED -> QeftoColors.Faint
        else -> QeftoColors.Cyan
    }
    val running = job.state.active || job.addingCaptions
    val shape = RoundedCornerShape(QeftoRadius.card)
    GlassPanel(
        if (highlighted) Modifier.border(1.dp, QeftoColors.Cyan, shape) else Modifier,
        spacing = QeftoSpace.s, contentPadding = CardPadding,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
            JobThumb(job)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                QeftoText(job.plan.title.ifBlank { tr("Shared link") }, style = Qefto.type.body, maxLines = 1)
                Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs + 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(stateColor)
                    QeftoText(listOf(job.state.label, job.plan.description).filter { it.isNotBlank() }.joinToString(" · "),
                        Modifier.weight(1f, fill = false), style = Qefto.type.caption, color = stateColor, maxLines = 1)
                    // beta78: the percentage rolls over as it climbs.
                    if (job.state == JobState.DOWNLOADING && job.percent > 0f)
                        dev.nostafobic.qefto.design.RollingText("· " + num("${job.percent.toInt()}%"), style = Qefto.type.caption, color = stateColor)
                }
                if (job.status.isNotBlank()) QeftoText(job.said, style = Qefto.type.caption,
                    color = if (job.state == JobState.FAILED) QeftoColors.Fault else QeftoColors.Muted,
                    maxLines = if (running) 1 else 2)
            }
            when {
                job.state.active -> GlassIconButton(R.drawable.ic_close, tr("Cancel {}", job.plan.title), onCancel,
                    enabled = job.status != DownloadService.CANCELLING, tint = QeftoColors.Fault)
                !job.addingCaptions -> GlassIconButton(R.drawable.ic_close, tr("Dismiss {}", job.plan.title), onRemove, tint = QeftoColors.Muted)
            }
        }
        if (running) GlassProgress(if (job.state == JobState.DOWNLOADING && job.percent > 0f) job.percent / 100f else null)
        when (job.state) {
            // 2.1.1: the subtitles' button goes under the others where it doesn't fit beside them (it was cut).
            JobState.DONE -> FlowRow(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs),
                itemVerticalAlignment = Alignment.CenterVertically) {
                GlassButton(tr("Play"), { onFile(false) }, icon = R.drawable.ic_play)
                GlassIconButton(R.drawable.ic_link, tr("Share {}", job.plan.title), { onFile(true) })
                if (job.missingCaptions) GlassButton(if (wait > 0) tr("Subtitles in {}", num(durationText(wait))) else tr("Retry subtitles"),
                    onCaptions, icon = R.drawable.ic_subtitles, kind = ButtonKind.Secondary, enabled = !job.addingCaptions && wait == 0L)
            }
            JobState.FAILED, JobState.CANCELLED -> GlassButton(tr("Retry"), onRetry, icon = R.drawable.ic_history, kind = ButtonKind.Primary)
            else -> Unit
        }
    }
}

@Composable
private fun JobThumb(job: DownloadJob) {
    val corner = RoundedCornerShape(12.dp)
    Box(Modifier.size(Thumb).clip(corner).glass(corner, GlassStyle.Tinted), contentAlignment = Alignment.Center) {
        QeftoIcon(if (job.plan.audio) R.drawable.ic_music else R.drawable.ic_video, null, size = 20.dp, tint = QeftoColors.Silver)
        val art = job.artwork
        if (art != null) AsyncImage(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}
