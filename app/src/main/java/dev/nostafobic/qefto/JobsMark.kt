package dev.nostafobic.qefto

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.buttonClickable
import dev.nostafobic.qefto.design.softEdges
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.ButtonRow
import dev.nostafobic.qefto.design.DrawnCheck
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GrowWindow
import dev.nostafobic.qefto.design.PlainIconButton
import dev.nostafobic.qefto.design.PopCard
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.anchorBounds
import dev.nostafobic.qefto.design.chromeTint
import dev.nostafobic.qefto.design.fineSpring
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.rememberReducedMotion
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.ui.shell.Destination
import kotlinx.coroutines.delay

/*
 * 2.0.1 part 2 (owner, item 3; the plan in docs/NEXT_SESSION.md › 2.0.1 plan › Part 2):
 *  - [JobsMark]: the top bar's round mark for every job you wait on (it took the hub transfer ring's place): the ring
 *    fills with all of them together, the icon says the newest, and a dot inside it says several are running.
 *  - [JobsWindow]: holding it (a tap until 2.1.1: that opens Transfers now, N-407) grows the mark in place into a compact window: each job with how far it is and Cancel (what's
 *    done stays done), and Cancel all. A tap on a job opens its page.
 *  - [JobPopup]: a job the user starts (not one coming in) first shows a pop-up in the middle: a circle with "3 / 12"
 *    in it, Hide (it shrinks into the mark) and Cancel. None for a job over in a moment, or whose own page is on screen.
 * [JobsLayer] draws the window and the pop-up above the app; [JobsUi] is what they share with the mark.
 */

/** Where the mark is and what's open over it (one per frame, made in [QeftoApp]). */
@Stable
internal class JobsUi {
    /** The mark's bounds (root coordinates), for the window to grow from and the pop-up to shrink into. */
    var markAt by mutableStateOf<Rect?>(null)
    var open by mutableStateOf(false)
    /** The job the pop-up shows, by key. */
    var popup by mutableStateOf<String?>(null)
    /** True when the pop-up left by Hide (into the mark), false by Cancel (where it is). */
    var hidden by mutableStateOf(true)
    /** A job just started, waiting [JobPopup.wait] before its pop-up. */
    internal var candidate by mutableStateOf<String?>(null)
    /** The keys seen in the last look; null before the first (what runs as QEFTO opens isn't new). */
    internal var known: Set<String>? = null

    /** A new list of jobs: a new job someone started (and whose page isn't on screen) becomes the pop-up's candidate. */
    fun look(jobs: List<WorkJob>, page: Destination) {
        val before = known
        known = jobs.map { it.key }.toSet()
        if (before == null || popup != null || candidate != null || open) return
        candidate = jobs.firstOrNull { it.announce && it.key !in before && !(it.listed && it.home == page) }?.key
    }
}

/** The label the mark is read out with. */
internal fun jobsLabel(jobs: List<WorkJob>): String {
    if (jobs.isEmpty()) return tr("All done")
    val percent = (overallProgress(jobs) * 100).toInt()
    val what = jobs.singleOrNull()?.title ?: tr("{} jobs running", jobs.size)
    return tr("{}, {} percent. Show what's running.", what, percent)
}

/**
 * 2.1.0 rc3 list, item 14 (owner: the jobs mark "appears/disappears with no motion"): measured frame by frame, it came in
 * over about 150 ms while sliding over the day/night button next to it (its room opened from its left edge), and went in
 * about 90 ms (a 140 ms fade). Now it grows and fades in place on unslop's one ease-out curve while its room opens from
 * its right edge, so it never crosses its neighbour; its ring draws itself in from empty; and it shrinks and fades in
 * place, fading out evenly, as its room closes. None of it with Remove animations.
 */
internal val JobsMarkEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
internal const val JOBS_MARK_IN_MS = 400
internal const val JOBS_MARK_OUT_MS = 360
/** How long the tick stays once every job is over, before the mark goes. */
internal const val JOBS_MARK_DONE_MS = 1_400L

private val JobsMarkEnter: EnterTransition =
    expandHorizontally(tween(JOBS_MARK_IN_MS, easing = JobsMarkEase), expandFrom = Alignment.End, clip = false) +
        fadeIn(tween(JOBS_MARK_IN_MS, easing = JobsMarkEase)) +
        scaleIn(tween(JOBS_MARK_IN_MS, easing = JobsMarkEase), initialScale = 0.6f)
private val JobsMarkExit: ExitTransition =
    shrinkHorizontally(tween(JOBS_MARK_OUT_MS, easing = JobsMarkEase), shrinkTowards = Alignment.End, clip = false) +
        // A straight fade, so the mark stays in sight while it shrinks (on the ease-out curve it was mostly gone in a
        // third of the time, which read as the old instant exit).
        fadeOut(tween(JOBS_MARK_OUT_MS, easing = LinearEasing)) +
        scaleOut(tween(JOBS_MARK_OUT_MS, easing = JobsMarkEase), targetScale = 0.6f)

/** The top bar's mark (beside the hub mark): shown while any job runs, then a moment with a tick. */
@Composable
internal fun JobsMark(jobs: List<WorkJob>, ui: JobsUi, gap: Dp = 0.dp, missed: Boolean = false, transfers: () -> Unit = {}) {
    var last by remember { mutableStateOf<List<WorkJob>>(emptyList()) }
    // Up from the first job until the tick's moment is over, so the mark never blinks off as the last job ends.
    var held by remember { mutableStateOf(false) }
    if (jobs.isNotEmpty()) { last = jobs; held = true }
    LaunchedEffect(jobs.isEmpty()) {
        // beta91's ring: [last] stays through the exit, so it fades and its room closes smoothly.
        if (jobs.isEmpty() && held) { if (!missed) delay(JOBS_MARK_DONE_MS); held = false }
    }
    val shown = jobs.ifEmpty { last }
    val reduced = rememberReducedMotion()
    // N-407: it stays while something didn't go and nobody has looked at it yet.
    val trouble = missed && jobs.isEmpty()
    androidx.compose.animation.AnimatedVisibility(jobs.isNotEmpty() || held || trouble,
        enter = if (reduced) EnterTransition.None else JobsMarkEnter,
        exit = if (reduced) ExitTransition.None else JobsMarkExit) {
        Box(Modifier.padding(end = gap)) {
            val target = if (jobs.isEmpty()) 1f else overallProgress(shown)
            // Item 14: the ring fills from empty as the mark comes in, then follows the jobs.
            val fill = remember { Animatable(if (reduced) target else 0f) }
            LaunchedEffect(target) { fill.animateTo(target, if (reduced) snap() else fineSpring(dampingRatio = 1f, stiffness = 120f)) }
            val label = if (trouble) tr("Something didn't go. Open Transfers.") else jobsLabel(jobs)
            val ring = QeftoColors.Accent
            val track = QeftoColors.Faint
            // While its window is open the mark steps back, so it reads as the window it grew into.
            val hidden by animateFloatAsState(if (ui.open) 0f else 1f, tween(140), label = "Jobs mark under its window")
            Box(
                Modifier.size(36.dp).anchorBounds { ui.markAt = it }.graphicsLayer { alpha = hidden }
                    // 2.1.0 buttons (N-340): stays round (a progress ring); a press tints it, no squish.
                    // N-407: a tap opens Transfers; holding it grows it into its window, as the hub mark.
                    .buttonClickable(CircleShape, label = tr("Open Transfers"), longLabel = tr("Show what's running"),
                        onLongClick = { if (jobs.isNotEmpty()) ui.open = true }, onClick = transfers)
                    .semantics { contentDescription = label }
                    .chromeTint(CircleShape)
                    .drawBehind {
                        val stroke = 3.dp.toPx()
                        val inset = stroke / 2 + 3.dp.toPx()
                        val box = Size(size.width - inset * 2, size.height - inset * 2)
                        drawArc(track, 0f, 360f, false, Offset(inset, inset), box, style = Stroke(stroke))
                        drawArc(ring, -90f, 360f * fill.value, false, Offset(inset, inset), box, style = Stroke(stroke, cap = StrokeCap.Round))
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (trouble) Box(Modifier.size(10.dp).background(QeftoColors.Critical, CircleShape))
                else if (jobs.isEmpty()) DrawnCheck(true, Modifier.size(14.dp), color = QeftoColors.Mint, ink = QeftoColors.Background, label = tr("Done"))
                else if (shown.size == 1) QeftoIcon(shown.single().kind.icon, null, size = 14.dp, tint = QeftoColors.White)
                else {
                    // The owner: "a dot inside it when several run": under the newest one's icon.
                    QeftoIcon(shown.last().kind.icon, null, size = 12.dp, tint = QeftoColors.White, modifier = Modifier.offset(y = (-2).dp))
                    Box(Modifier.align(Alignment.Center).offset(y = 8.dp).size(4.dp).background(QeftoColors.White, CircleShape))
                }
            }
        }
    }
}

/** A job's round progress: the ring, and in it the kind's icon (or a tick when it's done). */
@Composable
private fun JobRing(progress: Float?, icon: Int, size: Dp, stroke: Dp = 3.dp, done: Boolean = false, center: (@Composable () -> Unit)? = null) {
    val shown by animateFloatAsState(if (done) 1f else progress ?: 0f, fineSpring(dampingRatio = 1f, stiffness = 140f), label = "Job ring")
    val ring = if (done) QeftoColors.Mint else QeftoColors.Accent
    val track = QeftoColors.Faint
    Box(Modifier.size(size).drawBehind {
        val s = stroke.toPx()
        val inset = s / 2
        val box = Size(this.size.width - s, this.size.height - s)
        drawArc(track, 0f, 360f, false, Offset(inset, inset), box, style = Stroke(s))
        drawArc(ring, -90f, 360f * shown, false, Offset(inset, inset), box, style = Stroke(s, cap = StrokeCap.Round))
    }, contentAlignment = Alignment.Center) {
        when {
            done -> DrawnCheck(true, Modifier.size(size * 0.42f), color = QeftoColors.Mint, ink = QeftoColors.Background, label = tr("Done"))
            center != null -> center()
            else -> QeftoIcon(icon, null, size = size * 0.4f, tint = QeftoColors.White)
        }
    }
}

/** "3 / 12 · 45%", or the percent alone for one item. */
private fun WorkJob.howFar(): String? = listOfNotNull(count, percent?.let { "$it%" }).joinToString(" · ").ifBlank { null }?.let(::num)

/** One job in the window: its ring, what it is, how far, and Cancel. */
@Composable
private fun JobRow(job: WorkJob, open: (() -> Unit)?, cancel: (() -> Unit)?) {
    val shape = RoundedCornerShape(QeftoRadius.tile)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (open != null) Modifier.qeftoClickable(label = tr("Open {}", job.title), shape = shape, onClick = open) else Modifier)
            .padding(start = QeftoSpace.xs, top = QeftoSpace.xs, bottom = QeftoSpace.xs),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        JobRing(job.progress, job.kind.icon, 40.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            QeftoText(job.title, style = Qefto.type.label, color = QeftoColors.White, maxLines = 2)
            if (job.detail.isNotBlank()) QeftoText(job.detail, style = Qefto.type.caption, color = QeftoColors.Muted, maxLines = 1)
            job.howFar()?.let { QeftoText(it, style = Qefto.type.caption, color = QeftoColors.Muted, maxLines = 1) }
        }
        if (cancel != null) PlainIconButton(R.drawable.ic_close, tr("Cancel {}", job.title), cancel, tint = QeftoColors.Fault)
    }
}

/** The mark's window: every job with Cancel, and Cancel all; "All done" for a moment when the last one ends. */
@Composable
internal fun JobsWindow(jobs: List<WorkJob>, ui: JobsUi, go: (Destination) -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(ui.open, jobs.isEmpty()) { if (ui.open && jobs.isEmpty()) { delay(1_200); ui.open = false } }
    GrowWindow(ui.open, ui.markAt, { ui.open = false }, tr("Running now")) {
        Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically) {
            QeftoText(tr("Running now"), Modifier.weight(1f), style = Qefto.type.headline, color = QeftoColors.White, maxLines = 1)
            if (jobs.isNotEmpty()) QeftoText(if (jobs.size == 1) tr("1 job") else tr("{} jobs", jobs.size), style = Qefto.type.caption, color = QeftoColors.Muted)
        }
        if (jobs.isEmpty()) {
            Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m),
                verticalAlignment = Alignment.CenterVertically) {
                DrawnCheck(true, Modifier.size(24.dp), color = QeftoColors.Mint, ink = QeftoColors.Background, label = null)
                QeftoText(tr("All done"), style = Qefto.type.body, color = QeftoColors.White)
            }
        } else {
            // 2.1.0 part 4 (item 4): soft edges where the list goes on.
            val scroll = rememberScrollState()
            Column(Modifier.heightIn(max = 360.dp).softEdges(scroll).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
                jobs.forEach { job ->
                    androidx.compose.runtime.key(job.key) {
                        JobRow(job, job.home?.let { home -> { ui.open = false; go(home) } }, job.stop?.let { { Jobs.stop(context, job) } })
                    }
                }
            }
            if (jobs.any { it.stop != null }) GlassButton(if (jobs.size == 1) tr("Cancel") else tr("Cancel all"), { Jobs.stopAll(context, jobs); ui.open = false },
                Modifier.fillMaxWidth(), icon = R.drawable.ic_stop, kind = ButtonKind.Danger)
        }
    }
}

/**
 * How long a job runs before its pop-up shows: one over in a moment says so with its toast alone. 2.1.0 (371; the owner:
 * the delete progress came after the first file was gone): deleting from the cloud shows at once, at 0 of N (Telegram
 * takes its time over each one, so it's never over in a moment); deleting phone files as soon as it isn't.
 */
internal object JobPopup {
    const val SHOW_AFTER_MS = 700L
    /** Under this, a phone delete is over before a pop-up could be read. */
    const val PHONE_DELETE_MS = 150L

    fun wait(job: WorkJob): Long = when {
        job.kind != JobKind.Delete -> SHOW_AFTER_MS
        job.stop == JobStop.Files -> PHONE_DELETE_MS
        else -> 0L
    }
}

/** The pop-up for a job the user just started: its circle with "3 / 12", what it is, Hide and Cancel. */
@Composable
internal fun JobPopup(jobs: List<WorkJob>, ui: JobsUi) {
    val context = LocalContext.current
    val current by rememberUpdatedState(jobs)
    // A job just started waits a moment, so a quick one never flashes a pop-up.
    LaunchedEffect(ui.candidate) {
        val key = ui.candidate ?: return@LaunchedEffect
        delay(current.firstOrNull { it.key == key }?.let(JobPopup::wait) ?: 0L)
        if (current.any { it.key == key } && ui.popup == null && !ui.open) { ui.hidden = true; ui.popup = key }
        ui.candidate = null
    }
    var lastJob by remember { mutableStateOf<WorkJob?>(null) }
    val key = ui.popup
    val job = jobs.firstOrNull { it.key == key }
    if (job != null) lastJob = job
    val done = key != null && job == null
    // Over while it's open: the circle closes with a tick, then it goes into the mark.
    LaunchedEffect(done) { if (done) { delay(900); ui.hidden = true; ui.popup = null } }
    val shown = job ?: lastJob
    PopCard(key != null, if (ui.hidden) ui.markAt else null, { ui.hidden = true; ui.popup = null }, shown?.title ?: "Job") {
        shown ?: return@PopCard
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            JobRing(shown.progress, shown.kind.icon, 104.dp, stroke = 6.dp, done = done) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    QeftoText(num(shown.count ?: shown.percent?.let { "$it%" } ?: "…"), style = Qefto.type.title, color = QeftoColors.White, maxLines = 1)
                    if (shown.count != null) shown.percent?.let { QeftoText(num("$it%"), style = Qefto.type.caption, color = QeftoColors.Muted, maxLines = 1) }
                }
            }
        }
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            QeftoText(if (done) tr("Done") else shown.title, style = Qefto.type.headline, color = QeftoColors.White, textAlign = TextAlign.Center, maxLines = 2)
            if (!done && shown.detail.isNotBlank()) QeftoText(shown.detail, style = Qefto.type.caption, color = QeftoColors.Muted, textAlign = TextAlign.Center, maxLines = 1)
        }
        ButtonRow {
            GlassButton(tr("Hide"), { ui.hidden = true; ui.popup = null }, Modifier.weight(1f), kind = ButtonKind.Secondary)
            GlassButton(tr("Cancel"), { job?.let { Jobs.stop(context, it) }; ui.hidden = false; ui.popup = null }, Modifier.weight(1f),
                kind = ButtonKind.Danger, enabled = job?.stop != null)
        }
    }
}

/** The window and the pop-up, above the whole app (the frame's root, after the scaffold). */
@Composable
internal fun JobsLayer(jobs: List<WorkJob>, ui: JobsUi, page: Destination, go: (Destination) -> Unit) {
    LaunchedEffect(jobs) { ui.look(jobs, page) }
    JobPopup(jobs, ui)
    JobsWindow(jobs, ui, go)
}
