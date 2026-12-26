package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.os.SystemClock
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.ButtonRow
import dev.nostafobic.qefto.design.DrawnCheck
import dev.nostafobic.qefto.design.FadeInImage
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassPanel
import dev.nostafobic.qefto.design.GlassSegmented
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.PageSwitch
import dev.nostafobic.qefto.design.PlainIconButton
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoRadius
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.TickRow
import dev.nostafobic.qefto.design.TransferMeter
import dev.nostafobic.qefto.design.Unfold
import dev.nostafobic.qefto.design.momentText
import dev.nostafobic.qefto.design.num
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.rememberReducedMotion
import dev.nostafobic.qefto.design.timeText
import dev.nostafobic.qefto.design.told
import dev.nostafobic.qefto.design.tr
import dev.nostafobic.qefto.design.trAs
import dev.nostafobic.qefto.files.PhoneFiles
import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.LargeTitle
import dev.nostafobic.qefto.ui.shell.LocalPageHeader
import dev.nostafobic.qefto.ui.shell.QeftoLazyPage

/*
 * 2.1.1 part 3 (N-407): how a send looks, wherever it's listed (Transfers, Share › Send and Receive, Cloud › Backup):
 * [SendCardView], its bar with a piece for each file ([PieceBar]) and, a tap away, its files by what needs you first
 * ([OpenedSend]). [CardPages] is the page around them. What a card holds is Transfers.kt's.
 */

// ---------------------------------------------------------------------------------------------------------------------
// The words
// ---------------------------------------------------------------------------------------------------------------------

internal enum class LegTone { Plain, Waits, Bad, Good }

/** One line on how a card's way to one device stands, and the percent beside it. */
internal data class LegWords(val text: String, val percent: String = "", val tone: LegTone = LegTone.Plain)

private fun gone(kind: JobKind, n: Int, of: Int) = when (kind) {
    JobKind.Send -> tr("{} of {} sent", n, of)
    JobKind.Receive, JobKind.CloudDownload -> tr("{} of {} saved", n, of)
    JobKind.Backup, JobKind.Upload -> tr("{} of {} uploaded", n, of)
    else -> tr("{} of {} done", n, of)
}

private fun stopped(kind: JobKind, n: Int, of: Int) = when (kind) {
    JobKind.Send -> tr("Stopped, {} of {} sent", n, of)
    JobKind.Receive, JobKind.CloudDownload -> tr("Stopped, {} of {} saved", n, of)
    JobKind.Backup, JobKind.Upload -> tr("Stopped, {} of {} uploaded", n, of)
    else -> tr("Stopped, {} of {} done", n, of)
}

/** [left]: the time left, when it's known; [size] writes a number of bytes. */
internal fun legWords(card: SendCard, leg: CardLeg, left: String?, size: (Long) -> String): LegWords {
    val percent = num("${leg.percent}%")
    return when (leg.at) {
        LegAt.Asks -> LegWords(if (card.mine) tr("Waiting for {} to accept", leg.name) else tr("{} wants to send you this, {}", leg.name, size(leg.files.filter { it.asks }.sumOf { it.size })), tone = LegTone.Waits)
        LegAt.Saves -> LegWords(if (leg.count == 1) tr("Waiting for {} to save it", leg.name) else tr("Waiting for {} to save them", leg.name), tone = LegTone.Waits)
        LegAt.Going -> when {
            leg.out -> LegWords(if (card.side == CardSide.Backup) tr("No connection. It goes on by itself when it's back") else tr("The hub isn't answering. It goes on by itself when it's back"), percent, LegTone.Waits)
            leg.bytes > 0 -> LegWords(listOfNotNull(tr("{} of {}", size(leg.done), size(leg.bytes)), left).joinToString(" · "), percent)
            else -> LegWords(tr("{} of {}", leg.got, leg.count), percent)
        }
        LegAt.Declined -> if (card.mine) LegWords(tr("{} declined", leg.name), tone = LegTone.Bad) else LegWords(tr("You declined"))
        LegAt.Stopped -> LegWords(stopped(card.kind, leg.got, leg.count))
        LegAt.Over -> when {
            leg.failed > 0 -> LegWords(gone(card.kind, leg.got, leg.count))
            card.kind == JobKind.Send -> LegWords(tr("Sent, {}", size(leg.bytes)), tone = LegTone.Good)
            card.kind == JobKind.Receive -> LegWords(tr("Saved in Received, {}", size(leg.bytes)), tone = LegTone.Good)
            card.kind == JobKind.Backup -> LegWords(tr("Backed up, {}", size(leg.bytes)), tone = LegTone.Good)
            else -> LegWords(trAs("Done", tr("Completed")), tone = LegTone.Good)
        }
    }
}

/** What didn't go and why: "2 didn't go. The connection was lost."; "" when all did. */
internal fun failWords(leg: CardLeg): String {
    if (leg.failed == 0) return ""
    val why = told(leg.why.trim())
    return listOf(if (leg.failed == 1) tr("1 file didn't go.") else tr("{} files didn't go.", leg.failed), why).filter { it.isNotBlank() }.joinToString(" ")
}

/** Under a card's title: to or from whom; with its size and time once it's over, as its card is one line then. */
internal fun cardLine(card: SendCard, size: (Long) -> String, at: (Long) -> String): String = listOfNotNull(card.whom.ifBlank { null },
    card.account.ifBlank { null }, size(card.bytes).takeIf { card.quiet && card.bytes > 0 }, card.over.takeIf { it > 0 && !card.active }?.let(at)).joinToString(" · ")

@Composable
private fun rememberSize(): (Long) -> String {
    val context = LocalContext.current
    return remember(context) { { n -> num(Formatter.formatShortFileSize(context, n.coerceAtLeast(0))) } }
}

private fun overAt(at: Long) = if (DateUtils.isToday(at)) timeText(at) else momentText(at)

/** A send's speed over its last seconds, bytes a second; null until there's a second of progress to tell from. */
@Composable
private fun rememberRate(key: Any, leg: CardLeg): Float? {
    val meter = remember(key) { TransferMeter() }
    var rate by remember(key) { mutableStateOf<Float?>(null) }
    val going = leg.at == LegAt.Going && !leg.out && leg.bytes > 0
    LaunchedEffect(key, leg.done, going) {
        if (going) { meter.add(SystemClock.elapsedRealtime(), leg.done); rate = meter.rate?.takeIf { it > 0f } } else rate = null
    }
    return rate
}

private fun left(rate: Float?, leg: CardLeg) = rate?.takeIf { leg.done < leg.bytes }?.let { TransferMeter.timeLeft(((leg.bytes - leg.done) / it).toLong()) }

@Composable
private fun LegTone.color(): Color = when (this) {
    LegTone.Plain -> QeftoColors.Muted
    LegTone.Waits -> QeftoColors.Caution
    LegTone.Bad -> QeftoColors.Fault
    LegTone.Good -> QeftoColors.Success
}

// ---------------------------------------------------------------------------------------------------------------------
// The bar
// ---------------------------------------------------------------------------------------------------------------------

/** How many pieces a bar has at most on a card, and on an opened send. */
internal const val CARD_PIECES = 44
internal const val OPEN_PIECES = 60

/**
 * The widths of a bar's pieces in [room], each as wide as its weight but at least its [least]; when even those don't fit,
 * all in proportion.
 */
internal fun pieceWidths(weights: FloatArray, least: FloatArray, room: Float): FloatArray {
    val out = FloatArray(weights.size)
    val fixed = BooleanArray(weights.size)
    if (least.sum() >= room) { val all = least.sum(); return FloatArray(weights.size) { room * least[it] / all } }
    while (true) {
        var free = room; var weight = 0f
        for (i in weights.indices) if (fixed[i]) free -= least[i] else weight += weights[i]
        var again = false
        for (i in weights.indices) if (!fixed[i]) {
            out[i] = if (weight > 0f) free * weights[i] / weight else 0f
            if (out[i] < least[i]) { fixed[i] = true; out[i] = least[i]; again = true }
        }
        if (!again) return out
    }
}

/** Each piece's fill on its way to where it is now, so the bar flows between two looks at it. */
private class BarFlow(first: FloatArray) {
    private var from = first
    var to = first
        private set
    fun at(i: Int, t: Float): Float = to.getOrElse(i) { 0f }.let { end -> val start = from.getOrElse(i) { end }; start + (end - start) * t }
    fun turn(next: FloatArray, t: Float) {
        from = if (next.size == to.size) FloatArray(next.size) { at(it, t) } else next
        to = next
    }
}

/**
 * A send's bar: a piece for each file, as wide as the file is big ([pieces]), filled as far as it is. One that didn't go is
 * short and red, standing on the bar's foot.
 */
@Composable
internal fun PieceBar(leg: CardLeg, label: String, modifier: Modifier = Modifier, most: Int = CARD_PIECES, tall: Boolean = false) {
    val pieces = remember(leg.files, leg.part, most) {
        if (leg.files.isEmpty()) listOf(Piece(1f, leg.progress)) else pieces(leg.files, most).ifEmpty { listOf(Piece(1f, 0f)) }
    }
    val reduced = rememberReducedMotion()
    val t = remember { Animatable(1f) }
    val fills = remember(pieces) { FloatArray(pieces.size) { pieces[it].fill } }
    // The first look stands as it is; later ones flow on.
    val flow = remember { BarFlow(fills) }
    LaunchedEffect(fills) {
        if (flow.to === fills) return@LaunchedEffect
        flow.turn(fills, t.value)
        if (reduced) t.snapTo(1f) else { t.snapTo(0f); t.animateTo(1f, tween(BAR_MS, easing = LinearEasing)) }
    }
    val fill = Qefto.palette.accent
    val empty = Qefto.palette.ink.copy(alpha = 0.2f)
    val bad = QeftoColors.Fault
    val progress = leg.progress
    Box(modifier.fillMaxWidth().height(if (tall) 20.dp else 12.dp)
        .semantics { contentDescription = label; progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) }
        .drawWithCache {
            // With very many pieces the gaps give way before the pieces do.
            val gap = if (pieces.size < 2) 0f else minOf(2.dp.toPx(), size.width * 0.3f / (pieces.size - 1))
            val widths = pieceWidths(FloatArray(pieces.size) { pieces[it].weight }, FloatArray(pieces.size) { (if (pieces[it].failed) 8.dp else 3.dp).toPx() },
                size.width - gap * (pieces.size - 1))
            val end = CornerRadius(6.dp.toPx())
            val inner = CornerRadius(2.dp.toPx())
            var x = 0f
            val places = pieces.mapIndexed { i, piece ->
                val top = if (piece.failed) size.height * 0.4f else 0f
                Rect(x, top, x + widths[i], size.height).also { x = it.right + gap }
            }
            val shapes = places.mapIndexed { i, r ->
                val a = if (i == 0) end else inner; val b = if (i == places.lastIndex) end else inner
                Path().apply { addRoundRect(RoundRect(r, topLeft = a, topRight = b, bottomRight = b, bottomLeft = a)) }
            }
            onDrawBehind {
                scale(if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, 1f) {
                    shapes.forEachIndexed { i, shape ->
                        if (pieces[i].failed) { drawPath(shape, bad); return@forEachIndexed }
                        // More or fewer pieces than the last look: as they are, until the next step.
                        val f = if (flow.to.size == pieces.size) flow.at(i, t.value) else fills[i]
                        if (f >= 1f) { drawPath(shape, fill); return@forEachIndexed }
                        drawPath(shape, empty)
                        if (f > 0f) clipPath(shape) { drawRect(fill, places[i].topLeft, Size(places[i].width * f, places[i].height)) }
                    }
                }
            }
        })
}

private const val BAR_MS = 300

// ---------------------------------------------------------------------------------------------------------------------
// The card
// ---------------------------------------------------------------------------------------------------------------------

private val CARD_PADDING = PaddingValues(start = QeftoSpace.l, top = QeftoSpace.m, end = QeftoSpace.s, bottom = QeftoSpace.l)
private val QUIET_PADDING = PaddingValues(start = QeftoSpace.l, top = QeftoSpace.s, end = QeftoSpace.s, bottom = QeftoSpace.s)

/** One send. [open] shows its files; null when it has none to show. */
@Composable
internal fun SendCardView(card: SendCard, open: (() -> Unit)?) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val size = rememberSize()
    GlassPanel(spacing = 0.dp, contentPadding = if (card.quiet) QUIET_PADDING else CARD_PADDING) {
        Unfold(!card.quiet, gap = QeftoSpace.s, above = {
            // Without a button at its end, a long title keeps to the card's own edge.
            val button = !card.asks && (if (card.active) card.stop else card.retry || card.quiet)
            Row(Modifier.padding(end = if (button) 0.dp else QeftoSpace.s), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).heightIn(min = 48.dp)
                        .then(if (open != null) Modifier.qeftoClickable(label = tr("Show its files"), shape = RoundedCornerShape(QeftoRadius.media), onClick = open) else Modifier),
                    horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).background(QeftoColors.Well, CircleShape), contentAlignment = Alignment.Center) {
                        QeftoIcon(card.kind.icon, null, size = 20.dp, tint = QeftoColors.White)
                        // rc34 (N-308): with several accounts, whose it is; its name is in the line.
                        val account = (card.from as? CardFrom.CloudRows)?.account?.takeIf { card.account.isNotEmpty() }
                        if (account != null) {
                            val owner = remember(account) { dev.nostafobic.qefto.cloud.Cloud.of(context, account) }
                            Box(Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp)) { MiniAvatar(owner.profile.collectAsState().value, accountColour(account)) }
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
                        QeftoText(card.title, style = Qefto.type.headline, maxLines = if (card.quiet) 1 else 3)
                        Note(cardLine(card, size, ::overAt))
                    }
                }
                when {
                    card.asks -> Unit
                    card.active -> if (card.stop) PlainIconButton(R.drawable.ic_stop, tr("Stop {}", card.title), {
                        TransferActions.stop(context, card)
                        toast.show(stopWords(card))
                    }, tint = QeftoColors.White)
                    card.retry -> GlassButton(tr("Retry"), { TransferActions.retry(card) }, Modifier.padding(end = QeftoSpace.s), icon = R.drawable.ic_reset)
                    card.quiet -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        DrawnCheck(true, Modifier.size(22.dp), color = QeftoColors.Mint, ink = QeftoColors.Background, label = trAs("Done", tr("Completed")))
                    }
                }
            }
        }) {
            Column(Modifier.padding(end = QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                card.legs.forEach { leg -> androidx.compose.runtime.key(leg.id) { LegView(card, leg, named = card.legs.size > 1) } }
                if (card.asks) AnswerRow(card, card.legs.first().files.filter { it.asks }.mapTo(HashSet()) { it.id })
            }
        }
    }
}

internal fun stopWords(card: SendCard) = when (card.side) {
    CardSide.Receiving -> tr("Stopped. What arrived is in Received")
    CardSide.Sending -> tr("Stopped. What arrived stays there")
    else -> tr("Stopped. What was done stays done")
}

/** A card's way to one device: its name when there are several, the bar, how it stands and what didn't go. */
@Composable
private fun LegView(card: SendCard, leg: CardLeg, named: Boolean) {
    val size = rememberSize()
    val words = legWords(card, leg, left(rememberRate(leg.id, leg), leg), size)
    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs + 2.dp)) {
        if (named) Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
            QeftoText(leg.name, Modifier.weight(1f), style = Qefto.type.label, maxLines = 1)
            if (words.percent.isNotEmpty()) QeftoText(words.percent, style = Qefto.type.label)
        }
        // The words' gap comes with the bar, so there's one gap and not two while there's no bar.
        Column {
            Unfold(leg.at != LegAt.Declined && (leg.at != LegAt.Asks || leg.done > 0), gap = 0.dp) {
                PieceBar(leg, if (named) leg.name else card.title); Spacer(Modifier.height(QeftoSpace.xs + 2.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                Note(words.text, words.tone.color(), Modifier.weight(1f))
                if (!named && words.percent.isNotEmpty()) QeftoText(words.percent, style = Qefto.type.label)
            }
        }
        failWords(leg).let { if (it.isNotEmpty()) Note(it, QeftoColors.Fault) }
    }
}

/** Decline and Accept: [picked] files of what's asked (all of them, unless some were left out). */
@Composable
private fun AnswerRow(card: SendCard, picked: Set<String>, counted: Boolean = false, answered: () -> Unit = {}) = ButtonRow {
    GlassButton(tr("Decline"), { TransferActions.answer(card, emptySet()); answered() }, Modifier.weight(1f))
    GlassButton(if (counted) tr("Accept {}", picked.size) else tr("Accept"), { TransferActions.answer(card, picked); answered() }, Modifier.weight(1f),
        icon = R.drawable.ic_download, kind = ButtonKind.Primary, enabled = picked.isNotEmpty())
}

/** The cards of a list, what needs you first, and under "Finished" those that are over, with Clear. */
internal fun LazyListScope.sendCards(cards: List<SendCard>, open: (SendCard) -> (() -> Unit)?, finished: Boolean = true) {
    val (over, going) = cards.partition { it.rank == 3 }
    items(going, key = { it.id }, contentType = { "send" }) { card -> Box(Modifier.animateItem()) { SendCardView(card, open(card)) } }
    if (over.isEmpty()) return
    if (finished) item(key = "finished") {
        Box(Modifier.animateItem()) {
            GroupHead(tr("Finished"), over.size) { GlassButton(tr("Clear"), { TransferActions.clear(over) }, kind = ButtonKind.Quiet) }
        }
    }
    items(over, key = { it.id }, contentType = { "send" }) { card -> Box(Modifier.animateItem()) { SendCardView(card, open(card)) } }
}

/** A group's name and count, and what can be done with all of it. */
@Composable
internal fun GroupHead(title: String, count: Int, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) = Row(
    modifier.fillMaxWidth().heightIn(min = 40.dp), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.CenterVertically,
) {
    QeftoText(title, Modifier.semantics { heading() }, style = Qefto.type.headline)
    QeftoText(num("$count"), Modifier.weight(1f), style = Qefto.type.label, color = QeftoColors.Muted)
    action?.invoke()
}

// ---------------------------------------------------------------------------------------------------------------------
// A send, opened
// ---------------------------------------------------------------------------------------------------------------------

/**
 * A page that lists cards ([list], which gets what a tap on one does): the tapped one opens over it with its files, and Back
 * returns. A card with a page of its own goes there with [go].
 */
@Composable
internal fun CardPages(cards: List<SendCard>, go: (Destination) -> Unit, list: @Composable (open: (SendCard) -> (() -> Unit)?) -> Unit) {
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val card = cards.firstOrNull { it.id == opened }
    // Cleared or gone: its page goes with it, as it last was.
    val last = remember { arrayOf<SendCard?>(null) }
    if (card != null) last[0] = card
    LaunchedEffect(opened, card == null) { if (card == null) opened = null }
    BackHandler(opened != null) { opened = null }
    PageSwitch(opened, label = "Send", forward = { _, to -> to != null }) { id ->
        val shown = if (id == null) null else cards.firstOrNull { it.id == id } ?: last[0]
        if (shown == null) list { one ->
            val home = one.home
            if (home != null) ({ go(home) }) else if (one.legs.any { it.files.isNotEmpty() }) ({ opened = one.id }) else null
        }
        else CompositionLocalProvider(LocalPageHeader provides null) { OpenedSend(shown) { opened = null } }
    }
}

private enum class Group { Failed, Now, Next, Done }

/** A row of an opened send's files: a group's head, or a file. */
private sealed interface FileRow { val key: String }
private data class HeadRow(val group: Group, val count: Int, val more: Boolean, val all: Boolean) : FileRow { override val key get() = "head-$group" }
private data class OneRow(val file: CardFile) : FileRow { override val key get() = file.id }

private const val FIRST = 3

/** One send's page: how far it is, and its files: what didn't go, now, next, done. */
@Composable
internal fun OpenedSend(card: SendCard, back: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val size = rememberSize()
    var to by rememberSaveable(card.id) { mutableStateOf(card.legs.first().id) }
    val leg = card.legs.firstOrNull { it.id == to } ?: card.legs.first()
    // The groups shown whole, and the files asked about that are left out.
    val whole = remember(card.id) { mutableStateMapOf<Group, Boolean>() }
    val out = remember(card.id) { mutableStateMapOf<String, Boolean>() }
    val rate = rememberRate(leg.id, leg)
    // What's asked: all of it, unless an older Qefto sends its files a few at a time.
    val asked = remember(leg.files, card.asks) { if (card.asks) leg.files.filter { it.asks } else emptyList() }
    val rows = remember(leg.files, whole.toMap(), card.asks) { if (card.asks) asked.map(::OneRow) else fileRows(leg.files, whole) }
    val picked = asked.filter { out[it.id] != true }.mapTo(HashSet()) { it.id }
    QeftoLazyPage {
        item(key = "title") {
            LargeTitle(card.title, listOfNotNull(cardLine(card.copy(over = 0), size, ::overAt).substringBefore(" · ").ifBlank { null },
                (if (leg.count == 1) tr("1 file") else tr("{} files", leg.count)) + if (leg.bytes > 0) ", " + size(leg.bytes) else "").joinToString(" · "), onBack = back)
        }
        if (card.legs.size > 1) item(key = "devices") { GlassSegmented(card.legs.map { it.id to it.name }, leg.id, { to = it }, Modifier.fillMaxWidth()) }
        item(key = "bar") {
            GlassPanel(spacing = QeftoSpace.m) {
                val words = legWords(card, leg, null, size)
                if (leg.at != LegAt.Asks) PieceBar(leg, card.title, most = OPEN_PIECES, tall = true)
                Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
                        QeftoText(words.text, Modifier.weight(1f), style = Qefto.type.body, color = if (words.tone == LegTone.Plain) QeftoColors.White else words.tone.color())
                        if (words.percent.isNotEmpty()) QeftoText(words.percent, style = Qefto.type.headline)
                    }
                    if (leg.at == LegAt.Going && !leg.out) TransferMeter.line(rate, leg.done, leg.bytes) { size(it) }?.let { Note(it) }
                }
                if (card.asks) AnswerRow(card, picked, counted = picked.size < asked.size)
                else if (leg.at.active && card.stop) GlassButton(tr("Stop"), { TransferActions.stop(context, card, leg); toast.show(stopWords(card)) }, Modifier.fillMaxWidth(),
                    icon = R.drawable.ic_stop, kind = ButtonKind.Danger)
                else if (!card.active) ButtonRow {
                    if (card.retry) GlassButton(tr("Retry"), { TransferActions.retry(card, leg) }, Modifier.weight(1f), icon = R.drawable.ic_reset)
                    GlassButton(tr("Clear"), { TransferActions.clear(listOf(card)) }, Modifier.weight(1f), kind = ButtonKind.Quiet)
                }
            }
        }
        if (card.asks) item(key = "picked") {
            GroupHead(tr("Files"), asked.size) { if (picked.size < asked.size) Note(tr("{} of {} picked", picked.size, asked.size)) }
        }
        cardItems(rows, key = { it.key }) { row ->
            Box(Modifier.clip(LocalCardSpot.current!!.shape).background(Qefto.palette.surface).padding(horizontal = if (card.asks) QeftoSpace.xs else QeftoSpace.l)) {
                when (row) {
                    is HeadRow -> FileHead(row, card, leg) { whole[row.group] = !row.all }
                    is OneRow -> if (card.asks) TickRow(row.file.name, size(row.file.size), ToggleableState(out[row.file.id] != true), { out[row.file.id] = out[row.file.id] != true }, lines = 1, quiet = true) {
                        FilePicture(card, row.file)
                    } else FileLine(card, leg, row.file, size)
                }
            }
        }
    }
}

private fun fileRows(files: List<CardFile>, whole: Map<Group, Boolean>): List<FileRow> {
    val by = files.groupBy { when (it.at) { FileAt.Failed -> Group.Failed; FileAt.Now -> Group.Now; FileAt.Next -> Group.Next; FileAt.Done -> Group.Done; FileAt.Out -> null } }
    return Group.entries.flatMap { group ->
        val list = by[group].orEmpty()
        val first = if (group == Group.Done) 0 else FIRST
        val all = whole[group] == true
        if (list.isEmpty()) emptyList() else listOf(HeadRow(group, list.size, list.size > first, all)) + (if (all) list else list.take(first)).map(::OneRow)
    }
}

@Composable
private fun FileHead(row: HeadRow, card: SendCard, leg: CardLeg, toggle: () -> Unit) = GroupHead(when (row.group) {
    Group.Failed -> tr("Didn't go")
    Group.Now -> tr("Now")
    Group.Next -> when (leg.at) { LegAt.Stopped -> tr("Not sent").takeIf { card.kind == JobKind.Send } ?: tr("Not done"); LegAt.Declined -> tr("Files"); else -> tr("Next") }
    // "Done" is a button's word in Bangla.
    Group.Done -> trAs("Done", tr("Completed"))
}, row.count, Modifier.padding(top = QeftoSpace.xs)) {
    if (row.more) GlassButton(if (row.all) tr("Show fewer") else if (row.group == Group.Done) tr("Show") else tr("Show all"), toggle, kind = ButtonKind.Quiet)
}

/** One file: its picture, name, and its size, how far it is or why it didn't go. */
@Composable
private fun FileLine(card: SendCard, leg: CardLeg, file: CardFile, size: (Long) -> String) {
    val toast = LocalToast.current
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = QeftoSpace.xs + 2.dp), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m), verticalAlignment = Alignment.CenterVertically) {
        FilePicture(card, file)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            QeftoText(file.name, style = Qefto.type.body, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.MiddleEllipsis)
            when {
                file.at == FileAt.Failed -> Note(told(file.why).ifBlank { tr("It didn't go") }, QeftoColors.Fault)
                file.at == FileAt.Now && file.size > 0 -> Note(tr("{} of {}", size(file.done), size(file.size)))
                file.note.isNotBlank() -> Note(told(file.note))
                file.size > 0 -> Note(size(file.size))
            }
        }
        if (TransferActions.canLeaveOut(card, leg, file)) {
            val going = file.at == FileAt.Now
            PlainIconButton(if (going) R.drawable.ic_stop else R.drawable.ic_close, if (going) tr("Stop {}", file.name) else tr("Leave out {}", file.name), {
                TransferActions.leaveOut(card, file)
                toast.show(tr("{} is left out", file.name))
            })
        }
    }
}

/** A file's picture when it's at hand, else its kind's icon. */
@Composable
private fun FilePicture(card: SendCard, file: CardFile) {
    val context = LocalContext.current
    val kind = remember(file.name, file.folder) { if (file.folder) dev.nostafobic.qefto.files.FileKind.Folder else PhoneFiles.kind(file.name) }
    val picture by produceState<Bitmap?>(null, card.id, file.id, file.at == FileAt.Done) { TransferActions.picture(context, card, file)?.let { value = it } }
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(QeftoColors.Well), contentAlignment = Alignment.Center) {
        picture?.let { FadeInImage(it, Modifier.fillMaxSize()) } ?: QeftoIcon(fileKindIcon(kind), null, size = 20.dp, tint = QeftoColors.Silver)
    }
}
