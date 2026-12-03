package dev.nostafobic.prism

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import coil.compose.AsyncImage
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.EmptyState
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassIconButton
import dev.nostafobic.prism.design.GlassPanel
import dev.nostafobic.prism.design.GlassProgress
import dev.nostafobic.prism.design.GlassSegmented
import dev.nostafobic.prism.design.GlassStyle
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismIcon
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.StatusDot
import dev.nostafobic.prism.design.glass
import dev.nostafobic.prism.ui.shell.LargeTitle
import dev.nostafobic.prism.ui.shell.PrismPage
import kotlinx.coroutines.delay

private enum class Filter(val label: String) { ALL("All"), ACTIVE("Active"), DONE("Done"), FAILED("Failed") }

@Composable
fun QueueScreen(jobs: List<DownloadJob>, store: GrabStore, requestNotifications: () -> Unit, onPlay: (Uri, String) -> Unit,
    onVault: (Uri) -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    var filterName by rememberSaveable { mutableStateOf(Filter.ALL.name) }
    val filter = Filter.valueOf(filterName)
    val count = jobs.count { it.state.active }
    val completed = jobs.count { it.state == JobState.DONE }
    val failed = jobs.count { it.state == JobState.FAILED }
    val visible = jobs.filter {
        when (filter) {
            Filter.ALL -> true
            Filter.ACTIVE -> it.state.active
            Filter.DONE -> it.state == JobState.DONE
            Filter.FAILED -> it.state == JobState.FAILED
        }
    }

    PrismPage {
        LargeTitle("Queue", if (jobs.isEmpty()) "Track progress and open saved files." else "$count active · $completed done · $failed failed")
        GlassSegmented(Filter.entries.map { it to it.label }, filter, { filterName = it.name }, Modifier.fillMaxWidth())
        if (visible.isEmpty()) EmptyState(R.drawable.ic_queue, when (filter) {
            Filter.ALL -> "No downloads yet"
            Filter.ACTIVE -> "Nothing downloading"
            Filter.DONE -> "No finished downloads"
            Filter.FAILED -> "No failed downloads"
        }, if (filter == Filter.ALL) "Analyze a link in Download to add your first item." else "Items matching this filter appear here.")
        visible.forEach { job ->
            key(job.id) {
                JobCard(job,
                    onRemove = {
                        store.dismiss(job.id)?.let { removed -> toast.show("Removed from queue", "Undo") { store.undo(removed) } }
                    },
                    onCancel = { DownloadService.cancelJob(context, job.id) },
                    onRetry = {
                        val retry = store.enqueue(job.plan.copy(destination = store.settings.value.destination.forMedia(job.plan.audio)))
                        try {
                            DownloadService.start(context); requestNotifications(); filterName = Filter.ALL.name
                        } catch (e: Exception) { store.update(retry.id) { it.copy(state = JobState.FAILED, status = userError(e)) } }
                    },
                    onCaptions = { runCatching { DownloadService.retryCaptions(context, job.id) }.onFailure { toast.show(userError(it), error = true) } },
                    onFile = { share -> runCatching {
                        if (!share && GrabFiles.mimeType(job.fileName).let { it.startsWith("video/") || it.startsWith("audio/") })
                            onPlay(Uri.parse(job.uri), job.fileName)
                        else GrabFiles.open(context, Uri.parse(job.uri), job.fileName, share) }
                        .onFailure { toast.show("Couldn't open the saved file.", error = true) } },
                    onVault = { onVault(Uri.parse(job.uri)) })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JobCard(job: DownloadJob, onRemove: () -> Unit, onCancel: () -> Unit, onRetry: () -> Unit,
    onCaptions: () -> Unit, onFile: (Boolean) -> Unit, onVault: () -> Unit) {
    var now by remember(job.retryAt) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(job.retryAt) { while (job.retryAt > now) { delay(1_000); now = System.currentTimeMillis() } }
    val wait = ((job.retryAt - now + 999) / 1000).coerceAtLeast(0)
    val stateColor = when (job.state) {
        JobState.FAILED -> PrismColors.Fault
        JobState.DONE -> if (job.missingCaptions) PrismColors.Caution else PrismColors.Success
        JobState.CANCELLED -> PrismColors.Faint
        else -> PrismColors.Cyan
    }
    GlassPanel {
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).glass(RoundedCornerShape(14.dp), GlassStyle.Tinted),
                contentAlignment = Alignment.Center) {
                PrismIcon(if (job.plan.audio) R.drawable.ic_music else R.drawable.ic_video, null, tint = PrismColors.Silver)
                if (job.plan.image.startsWith("http")) AsyncImage(job.plan.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xs)) {
                PrismText(job.plan.title.ifBlank { "Shared link" }, style = Prism.type.headline, maxLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(stateColor)
                    PrismText("${job.state.label} · ${job.plan.description}", style = Prism.type.caption, color = stateColor)
                }
            }
            if (!job.state.active && !job.addingCaptions) GlassIconButton(R.drawable.ic_close, "Dismiss ${job.plan.title}", onRemove,
                tint = PrismColors.Muted)
        }
        if (job.state.active || job.addingCaptions) {
            GlassProgress(if (job.state == JobState.DOWNLOADING && job.percent > 0f) job.percent / 100f else null)
        }
        Note(job.status, if (job.state == JobState.FAILED) PrismColors.Fault else PrismColors.Muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
            when (job.state) {
                JobState.DONE -> {
                    GlassButton("Play", { onFile(false) }, icon = R.drawable.ic_play)
                    GlassButton("Share", { onFile(true) })
                    if (!job.plan.audio) GlassButton("Create vault", onVault, icon = R.drawable.ic_lock, enabled = !job.addingCaptions)
                    if (job.missingCaptions) GlassButton(if (wait > 0) "Subtitles in ${durationText(wait)}" else "Retry subtitles",
                        onCaptions, enabled = !job.addingCaptions && wait == 0L)
                }
                JobState.FAILED, JobState.CANCELLED -> GlassButton("Retry", onRetry, icon = R.drawable.ic_history, kind = ButtonKind.Primary)
                else -> GlassButton("Cancel", onCancel, kind = ButtonKind.Danger, enabled = job.status != "Cancelling…")
            }
        }
    }
}
