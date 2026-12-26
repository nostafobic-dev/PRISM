package dev.nostafobic.qefto.design

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import android.view.WindowManager

// ---------------------------------------------------------------------------------------------
// Panels and text
// ---------------------------------------------------------------------------------------------

/** A glass card holding a column of content. */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    spacing: Dp = QeftoSpace.m,
    contentPadding: PaddingValues = PaddingValues(QeftoSpace.l),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.entrance().fillMaxWidth().glass(RoundedCornerShape(QeftoRadius.card), Qefto.glass).padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) { content() }
}

@Composable
fun SectionTitle(text: String, detail: String? = null, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
        QeftoText(text, style = Qefto.type.headline, modifier = Modifier.semantics { heading() })
        if (!detail.isNullOrBlank()) QeftoText(detail, style = Qefto.type.callout, color = QeftoColors.Muted)
    }
}

/** A secondary line of text; hidden when blank. */
@Composable
fun Note(text: String, color: Color = QeftoColors.Muted, modifier: Modifier = Modifier) {
    if (text.isNotBlank()) QeftoText(text, modifier, style = Qefto.type.callout, color = color)
}

/** What a [StatusNote] says: something went wrong, or something to watch out for. */
enum class StatusTone { Error, Warning }

/** An error line: the theme's error colour after a red mark (beta80; rc7: it no longer shakes). Hidden when blank. */
@Composable
fun ErrorNote(text: String, modifier: Modifier = Modifier) = StatusNote(text, StatusTone.Error, modifier)

/** A warning line: the theme's caution colour after a warning mark (beta80). Hidden when blank. */
@Composable
fun WarningNote(text: String, modifier: Modifier = Modifier) = StatusNote(text, StatusTone.Warning, modifier)

/**
 * beta80 (owner: the wrong phone number's error "is normal colour… make a custom coloured text for every theme"): a
 * status line that can't be missed in any theme: a drawn mark (a red circle with "!" for errors, a caution triangle for
 * warnings) and the text in the theme's error or caution colour, a little bolder than a note.
 */
@Composable
fun StatusNote(text: String, tone: StatusTone, modifier: Modifier = Modifier) {
    if (text.isBlank()) return
    val p = Qefto.palette
    val colour = if (tone == StatusTone.Error) p.fault else p.caution
    Row(modifier.semantics(mergeDescendants = true) {
        contentDescription = if (tone == StatusTone.Error) tr("Error: {}", text) else tr("Warning: {}", text)
    }, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s), verticalAlignment = Alignment.Top) {
        val mark = if (tone == StatusTone.Error) p.critical else p.caution
        val glyph = if (tone == StatusTone.Error || mark.luminance() < 0.5f) Color.White else Color(0xFF14110A)
        androidx.compose.foundation.Canvas(Modifier.padding(top = 2.dp).size(17.dp)) {
            val w = size.width
            if (tone == StatusTone.Error) drawCircle(mark)
            else {
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w / 2f, w * 0.06f); lineTo(w * 0.98f, w * 0.92f); lineTo(w * 0.02f, w * 0.92f); close()
                }
                drawPath(path, mark, style = androidx.compose.ui.graphics.drawscope.Fill)
                drawPath(path, mark, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.12f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
            val stroke = w * 0.13f
            val top = if (tone == StatusTone.Error) w * 0.26f else w * 0.36f
            val bottom = if (tone == StatusTone.Error) w * 0.58f else w * 0.66f
            drawLine(glyph, androidx.compose.ui.geometry.Offset(w / 2f, top), androidx.compose.ui.geometry.Offset(w / 2f, bottom), stroke,
                cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawCircle(glyph, stroke * 0.6f, androidx.compose.ui.geometry.Offset(w / 2f, if (tone == StatusTone.Error) w * 0.76f else w * 0.8f))
        }
        QeftoText(text, Modifier.weight(1f, fill = false), style = Qefto.type.callout.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
            color = colour)
    }
}

@Composable
fun GlassDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(QeftoColors.Line))
}

/** Icon + title + description, for empty lists and gated pages. */
@Composable
fun EmptyState(@DrawableRes icon: Int, title: String, detail: String, modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(vertical = QeftoSpace.xxl, horizontal = QeftoSpace.l),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
        Box(Modifier.size(88.dp).floating().glass(CircleShape, Qefto.glass), contentAlignment = Alignment.Center) {
            QeftoIcon(icon, null, size = 34.dp, tint = QeftoColors.White)
        }
        QeftoText(title, Modifier.padding(top = QeftoSpace.s), style = Qefto.type.title, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        QeftoText(detail, style = Qefto.type.body, color = QeftoColors.Muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (action != null) Box(Modifier.padding(top = QeftoSpace.m)) { action() }
    }
}

// ---------------------------------------------------------------------------------------------
// Buttons
// ---------------------------------------------------------------------------------------------

/**
 * What a button does, which decides how it looks (beta80, owner: borders on every button looked "messy … differentiate
 * them by their action"; chose "by action, few borders" and "marker" links).
 */
enum class ButtonKind {
    /** The main action: filled in the theme's accent; greyed out until it can be used. */
    Primary,
    /** Another action (Copy, Sort again, Clear finished…): a soft tint of the theme's text colour, no border. */
    Secondary,
    /** Risky (Stop, Delete, Sign out…): the theme's error colour on a faint tint of it. */
    Danger,
    /** Leaving or keeping things as they are (Cancel, Close, Not now, Keep): plain text with its icon. */
    Quiet,
    /** Reading something or another way in (Read the full policy, Recovery key, Forgot it?): a marker-pen link. */
    Link,
    /** Switching how something is done (Phone keyboard, Use PIN instead, Select all): a small chip. */
    Chip,
}

/**
 * Content-sized button. [ButtonKind.Primary] is the call to action in the theme's bold colour; use
 * `Modifier.fillMaxWidth()` only for the single main action of a screen. 2.1.0 buttons (N-340): pills in
 * frosted glass ([ButtonGlass.kt]), a press that tints and ripples instead of rc6's squish, beta27's ring and the pop.
 */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    kind: ButtonKind = ButtonKind.Secondary,
    enabled: Boolean = true,
    fx: QeftoFx? = null,
    /** N-354: a send-like button's answer ([SentFx.sent]): the sweep over the pill and the check with its word. */
    sent: SentFx? = null,
    /** 2.1.0 (371, N-372): how far the button is lit up, 0 to 1, read as it's drawn: a tip's, after a tap beside it. */
    lit: (() -> Float)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val press = rememberButtonPress(source)
    val view = LocalView.current
    val palette = Qefto.palette
    // While it shows "Sent" it keeps its colours (the clipboard's Send is empty again by then) and can't be tapped.
    val showingSent = sent?.showing == true
    val looksEnabled = enabled || showingSent
    val shape = when (kind) {
        ButtonKind.Chip -> ChipShape
        ButtonKind.Quiet, ButtonKind.Link -> RoundedCornerShape(QeftoRadius.buttonCompact)
        else -> RoundedCornerShape(QeftoRadius.button)
    }
    val content = when {
        !looksEnabled -> QeftoColors.Faint
        // The calmer night (N-361): the main action's fill is [QeftoPalette.primaryFill].
        kind == ButtonKind.Primary -> QeftoColors.OnPrimaryFill
        kind == ButtonKind.Danger -> QeftoColors.Fault
        kind == ButtonKind.Chip -> QeftoColors.Silver
        else -> QeftoColors.White
    }
    // beta79 gave every button an edge; beta80 (owner: "putting a border on every icon feels messy") tells them apart by
    // what they do instead: a fill for the main action, glass for others, a red tint for risky ones, plain text for
    // leaving, a marker stroke for links and a small chip for switches. 2.1.0: the glass has a hairline that catches the
    // light at the top; the fill has no edge on any theme (the owner's rc5 list, item 4; rc3 list part 7 had one).
    val tone = when (kind) {
        ButtonKind.Primary -> ButtonTone.Accent
        ButtonKind.Secondary, ButtonKind.Chip -> ButtonTone.Glass
        ButtonKind.Danger -> ButtonTone.Danger
        ButtonKind.Quiet, ButtonKind.Link -> ButtonTone.Plain
    }
    val small = kind == ButtonKind.Chip || kind == ButtonKind.Link || kind == ButtonKind.Quiet
    // N-344 (the owner: "the 'Got it' button feels too big … slim and compact them"): drawn 40 dp tall (44 across its
    // card, 34 in a tip) in the middle of the 48 dp that still takes the tap; the Chip kind keeps its 36 dp.
    val size = LocalButtonSize.current
    Row(
        modifier
            .heightIn(min = MinTouch)
            // rc6 (owner's item 10): a light tick on every tap, unless the action buzzes its own way.
            .clickable(interactionSource = source, indication = null, enabled = enabled && !showingSent, role = Role.Button) { QeftoHaptics.tapped(view, onClick) }
            .then(if (kind == ButtonKind.Chip) Modifier else Modifier.slimButton(size, press))
            .buttonSurface(tone, shape, press, looksEnabled)
            .then(if (lit != null) Modifier.buttonLit(shape, lit) else Modifier)
            .buttonFeedback(press, shape, if (kind == ButtonKind.Primary) QeftoColors.OnPrimaryFill else if (kind == ButtonKind.Danger) QeftoColors.Fault else QeftoColors.White)
            .then(if (fx != null) Modifier.qeftoFx(fx, shape) else Modifier)
            .then(if (sent != null) Modifier.qeftoFx(sent.fx, shape, button = if (tone == ButtonTone.Accent) palette.primaryFill else null) else Modifier)
            .padding(horizontal = if (small) minOf(QeftoSpace.m, size.side) else size.side, vertical = if (kind == ButtonKind.Chip) QeftoSpace.s + 2.dp else QeftoSpace.xs),
        horizontalArrangement = Arrangement.spacedBy(if (kind == ButtonKind.Chip) QeftoSpace.xs + 2.dp else QeftoSpace.s, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (kind == ButtonKind.Link) {
            val marker = markerColour(palette)
            // 2.1.1: as the other buttons' ([IconAndWord]): the icon goes before a word is cut, and a [ButtonRow] asks for all of it.
            androidx.compose.ui.layout.Layout(content = {
                if (icon != null) QeftoIcon(icon, null, size = 18.dp, tint = if (enabled) marker else QeftoColors.Faint)
                MarkerText(text, marker, source, enabled)
            }, measurePolicy = remember { IconAndWordPolicy(QeftoSpace.s) })
        } else if (sent != null) SentLabel(text, icon, sent, content, kind)
        else ButtonLabel(text, icon, content, kind)
    }
}

@Composable
private fun ButtonLabel(text: String, @DrawableRes icon: Int?, content: Color, kind: ButtonKind) = IconAndWord(
    icon, text, content, if (kind == ButtonKind.Chip) Qefto.type.caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) else Qefto.type.label,
    side = if (kind == ButtonKind.Chip) 16.dp else 18.dp, gap = if (kind == ButtonKind.Chip) QeftoSpace.xs + 2.dp else QeftoSpace.s)

/**
 * A button's icon beside its word. Where the two don't fit (a narrow phone, larger text), the word alone: "Scan QR …"
 * said less than the icon it stood beside (the checkup's E21).
 */
@Composable
internal fun IconAndWord(@DrawableRes icon: Int?, word: String, color: Color, style: androidx.compose.ui.text.TextStyle, side: Dp, gap: Dp) {
    androidx.compose.ui.layout.Layout(content = {
        if (icon != null) QeftoIcon(icon, null, size = side, tint = color)
        QeftoText(word, style = style, color = color, maxLines = 1)
    }, measurePolicy = remember(gap) { IconAndWordPolicy(gap) })
}

/** At the least it needs its whole word (a [ButtonRow] asks); the icon goes first. */
private class IconAndWordPolicy(private val gap: Dp) : androidx.compose.ui.layout.MeasurePolicy {
    override fun androidx.compose.ui.layout.IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<androidx.compose.ui.layout.IntrinsicMeasurable>, height: Int) =
        measurables.last().maxIntrinsicWidth(height)

    override fun androidx.compose.ui.layout.MeasureScope.measure(measurables: List<androidx.compose.ui.layout.Measurable>, constraints: androidx.compose.ui.unit.Constraints): androidx.compose.ui.layout.MeasureResult {
        val c = constraints
        val wordPart = measurables.last()
        if (measurables.size == 1) return wordPart.measure(c).let { word -> layout(word.width, word.height) { word.place(0, 0) } }
        val between = gap.roundToPx()
        val glyph = measurables[0].measure(androidx.compose.ui.unit.Constraints())
        val fits = glyph.width + between + wordPart.maxIntrinsicWidth(c.maxHeight) <= c.maxWidth
        val before = if (fits) glyph.width + between else 0
        val label = wordPart.measure(androidx.compose.ui.unit.Constraints(maxWidth = if (c.hasBoundedWidth) c.maxWidth - before else c.maxWidth))
        val h = maxOf(c.minHeight, glyph.height, label.height)
        return layout(maxOf(c.minWidth, before + label.width), h) {
            if (fits) glyph.place(0, ((h - glyph.height) / 2f).roundToInt())
            label.place(before, ((h - label.height) / 2f).roundToInt())
        }
    }
}

/**
 * N-354 (5): the label and, over it, a drawn check with [SentFx.word], crossfading on unslop's curve. Both stay laid
 * out, so the button keeps its width; only the one shown is read out (the word politely, as it appears).
 */
@Composable
private fun SentLabel(text: String, @DrawableRes icon: Int?, sent: SentFx, content: Color, kind: ButtonKind) {
    val reduced = rememberReducedMotion()
    val showing = sent.showing
    val done = androidx.compose.animation.core.animateFloatAsState(if (showing) 1f else 0f,
        androidx.compose.animation.core.tween(if (reduced) 0 else SENT_FADE_MS, easing = QeftoEase), label = "Sent")
    val gap = if (kind == ButtonKind.Chip) QeftoSpace.xs + 2.dp else QeftoSpace.s
    Box(contentAlignment = Alignment.Center) {
        Row(
            Modifier.graphicsLayer { alpha = 1f - done.value }.then(if (showing) Modifier.clearAndSetSemantics { } else Modifier),
            horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically,
        ) { ButtonLabel(text, icon, content, kind) }
        Row(
            Modifier.graphicsLayer { alpha = done.value }
                .then(if (showing) Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite } else Modifier.clearAndSetSemantics { }),
            horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically,
        ) {
            DrawnCheck(showing, Modifier.size(if (kind == ButtonKind.Chip) 16.dp else 18.dp), circle = false, color = content, label = null)
            ButtonLabel(sent.word, null, content, kind)
        }
    }
}

/** The Chip kind: drawn 36 dp tall inside the 48 dp it can be tapped in, with a compact button's corners. */
internal val ChipShape = InsetRoundedShape(QeftoRadius.buttonCompact, 6.dp)

/**
 * A link's words over a marker-pen stroke (beta80, owner's idea: "mark it by changing its colour … a marker style
 * button"): the stroke covers the lower half of the words and fills them while pressed. Read in draw, so a press
 * doesn't recompose the button. 2.1.0 (N-340): it fills on the buttons' press timing, without a bounce.
 */
@Composable
private fun MarkerText(text: String, marker: Color, source: MutableInteractionSource, enabled: Boolean) {
    val pressed by source.collectIsPressedAsState()
    val fill = androidx.compose.animation.core.animateFloatAsState(if (pressed) 1f else 0f,
        androidx.compose.animation.core.tween(if (pressed) BUTTON_PRESS_IN_MS else BUTTON_PRESS_OUT_MS, easing = ButtonEase), label = "Marker")
    val dark = Qefto.palette.dark
    QeftoText(text, Modifier.drawBehind {
        if (!enabled) return@drawBehind
        val f = fill.value
        // Like a highlighter drawn across the words' lower half, a little past both ends.
        val top = size.height * (0.4f - 0.32f * f)
        val pad = 4.dp.toPx()
        drawRoundRect(marker.copy(alpha = (if (dark) 0.4f else 0.32f) + 0.12f * f), androidx.compose.ui.geometry.Offset(-pad, top),
            androidx.compose.ui.geometry.Size(size.width + 2 * pad, size.height * 0.9f - top), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
    }, style = Qefto.type.label, color = if (enabled) QeftoColors.White else QeftoColors.Faint, maxLines = 1)
}

/**
 * rc37 (owner: an Albums option "next to the PHOTOS text"): the wide sibling of [GlassIconButton], the same glass and
 * press with an icon and a word, for a page's way somewhere else beside its title.
 */
@Composable
fun GlassPillButton(@DrawableRes icon: Int, text: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = QeftoColors.White) {
    val source = remember { MutableInteractionSource() }
    val press = rememberButtonPress(source)
    val view = LocalView.current
    val shape = RoundedCornerShape(QeftoRadius.button)
    Row(
        modifier.heightIn(min = MinTouch)
            .clickable(source, null, onClickLabel = text, role = Role.Button) { QeftoHaptics.tapped(view, onClick) }
            // N-344: drawn 40 dp tall in the 48 dp that takes the tap, as GlassButton.
            .slimButton(LocalButtonSize.current, press)
            .buttonSurface(ButtonTone.Glass, shape, press)
            .buttonFeedback(press, shape, tint)
            .padding(start = QeftoSpace.m, end = QeftoSpace.l),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QeftoIcon(icon, null, size = 20.dp, tint = tint)
        QeftoText(text, style = Qefto.type.label, color = tint, maxLines = 1)
    }
}

/** Glass icon button with an accessible label: a 48 dp circle (N-340's rounded square until the owner's rc5 list). */
@Composable
fun GlassIconButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, tint: Color = QeftoColors.White) {
    val source = remember { MutableInteractionSource() }
    val press = rememberButtonPress(source)
    val view = LocalView.current
    val shape = RoundedCornerShape(QeftoRadius.iconButton)
    val ink = if (enabled) tint else Qefto.palette.faint
    Box(
        modifier.size(MinTouch)
            .buttonSurface(ButtonTone.Glass, shape, press, enabled)
            .buttonFeedback(press, shape, ink)
            .clickable(source, null, enabled = enabled, onClickLabel = label, role = Role.Button) { QeftoHaptics.tapped(view, onClick) }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        // rc37: a play triangle sits in the middle of the circle by its own measure (PlayGlyph).
        val shift = if (icon == dev.nostafobic.qefto.R.drawable.ic_play) Modifier.offset(x = 20.dp * playGlyphShift(LocalIconStyle.current)) else Modifier
        QeftoIcon(icon, null, size = 20.dp, tint = ink, modifier = shift)
    }
}

/**
 * The floating button for a page's main action (beta59: Share › Receive's "+", to send files back while receiving).
 * 56 dp, the accent colour. 2.1.0 (N-340): a restrained shadow that lowers while held (was
 * 14 dp); a circle ([QeftoRadius.fab]; N-340's rounded square until the owner's rc5 list).
 */
@Composable
fun GlassFab(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val press = rememberButtonPress(source)
    val view = LocalView.current
    val shape = RoundedCornerShape(QeftoRadius.fab)
    Box(
        modifier.size(56.dp)
            .buttonShadow(shape, FAB_SHADOW_BLUR, FAB_SHADOW_DROP, FAB_SHADOW, press)
            .buttonSurface(ButtonTone.Accent, shape, press, raised = false)
            .buttonFeedback(press, shape, QeftoColors.OnPrimaryFill)
            .clickable(source, null, onClickLabel = label, role = Role.Button) { QeftoHaptics.tapped(view, onClick) }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { QeftoIcon(icon, null, size = 24.dp, tint = QeftoColors.OnPrimaryFill) }
}

/**
 * An icon button without a surface (beta11), for icons inside a field: paste, clear. Same 48 dp touch target; the
 * press tints a circle round the icon.
 */
@Composable
fun PlainIconButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = QeftoColors.Muted,
    enabled: Boolean = true) {
    Box(
        modifier.size(MinTouch).buttonClickable(RoundedCornerShape(QeftoRadius.iconButton), label = label, ink = tint, enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { QeftoIcon(icon, null, size = 20.dp, tint = tint) }
}

// ---------------------------------------------------------------------------------------------
// Toggle
// ---------------------------------------------------------------------------------------------

/**
 * Glass switch. N-349 (the owner after rc7: the buttons "still feel like an air bubble"): the knob slides across on the
 * buttons' curve in [TOGGLE_MS] and the track's colour changes with it; beta78's liquid knob (it stretched like a drop
 * while pressed and travelling, then overshot and settled) and the rainbow bloom on turning it on are gone.
 */
@Composable
fun GlassToggle(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val view = LocalView.current
    val source = remember { MutableInteractionSource() }
    val reduced = rememberReducedMotion()
    val move: androidx.compose.animation.core.AnimationSpec<Dp> =
        if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(TOGGLE_MS, easing = ButtonEase)
    val knob by animateDpAsState(if (checked) 22.dp else 2.dp, move, label = "Knob")
    val track by animateColorAsState(if (checked) QeftoColors.Accent else QeftoColors.Well,
        androidx.compose.animation.core.tween(if (reduced) 0 else TOGGLE_MS, easing = ButtonEase), label = "Track")
    val knobFill by animateColorAsState(if (checked) QeftoColors.OnAccent else knobColor(),
        androidx.compose.animation.core.tween(if (reduced) 0 else TOGGLE_MS, easing = ButtonEase), label = "Knob fill")
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .size(52.dp, 32.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(track, shape)
            // The bold track has no edge when on (the owner's rc5 list, item 4; N-339 had one on the night sets).
            .toggleable(checked, enabled = enabled, role = Role.Switch, interactionSource = source, indication = null) {
                QeftoHaptics.toggle(view, it)
                onChange(it)
            },
    ) {
        val pill = RoundedCornerShape(50)
        Box(
            Modifier.offset { IntOffset(knob.roundToPx(), 2.dp.roundToPx()) }
                .size(28.dp)
                // N-349: a hairline shadow while off (was 2 dp), none on the bold track.
                .shadow(if (checked) 0.dp else 1.dp, pill, clip = false)
                .background(knobFill, pill),
        )
    }
}

/** N-349: how long the switch's knob takes across (unslop's 120–180 ms for toggles, a touch longer for its 20 dp). */
internal const val TOGGLE_MS = 200

/** A labelled row with a [GlassToggle]; the whole row is the touch target. rc16: [icon] leads it, as in a [SectionCard]. */
@Composable
fun ToggleRow(title: String, detail: String?, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null) {
    Row(
        modifier.fillMaxWidth().heightIn(min = MinTouch),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Beside the title, not halfway down a long detail.
        if (icon != null) QeftoIcon(icon, null, Modifier.align(if (detail.isNullOrBlank()) Alignment.CenterVertically else Alignment.Top).padding(top = QeftoSpace.xxs),
            size = 20.dp, tint = QeftoColors.Silver)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            QeftoText(title, style = Qefto.type.body)
            if (!detail.isNullOrBlank()) Note(detail)
        }
        GlassToggle(checked, onChange)
    }
}

/**
 * rc29 (owner, of the Save location sheet: "a poorly organized button structure", its choices stacked as buttons of
 * three widths): one choice of a few, as a full-width row: its icon in a round well, its name and a line under it, and
 * a round mark at its end, filled and ticked for the one in use. [opens]: choosing it goes through another step first
 * (Android's folder picker, a typed path), shown by a chevron until it's the one in use. Put the rows in a
 * `Column(Modifier.selectableGroup())` so TalkBack reads them as one set.
 */
@Composable
fun ChoiceRow(@DrawableRes icon: Int, title: String, detail: String?, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier,
    opens: Boolean = false) {
    val shape = RoundedCornerShape(QeftoRadius.control)
    Row(
        modifier.fillMaxWidth().heightIn(min = CHOICE_ROW_HEIGHT)
            .then(if (selected) Modifier.glass(shape, GlassStyle.Tinted, raised = false) else Modifier)
            .qeftoClickable(role = Role.RadioButton, label = title, shape = shape, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = QeftoSpace.s, vertical = QeftoSpace.xs),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(QeftoColors.Well), contentAlignment = Alignment.Center) {
            QeftoIcon(icon, null, size = 20.dp, tint = QeftoColors.White)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            QeftoText(title, style = Qefto.type.headline)
            if (!detail.isNullOrBlank()) Note(detail)
        }
        when {
            selected -> Box(Modifier.size(CHOICE_MARK).clip(CircleShape).background(QeftoColors.Accent), contentAlignment = Alignment.Center) {
                QeftoIcon(dev.nostafobic.qefto.R.drawable.ic_check, null, size = 14.dp, tint = QeftoColors.OnAccent)
            }
            opens -> QeftoIcon(dev.nostafobic.qefto.R.drawable.ic_chevron, null, size = 18.dp, tint = QeftoColors.Muted)
            else -> Box(Modifier.size(CHOICE_MARK).border(2.dp, QeftoColors.Muted, CircleShape))
        }
    }
}

/** rc29: a [ChoiceRow]'s least height and its round mark. */
val CHOICE_ROW_HEIGHT = 60.dp
val CHOICE_MARK = 22.dp

// ---------------------------------------------------------------------------------------------
// Text field
// ---------------------------------------------------------------------------------------------

@Composable
fun GlassField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    @DrawableRes leading: Int? = null,
    trailing: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    textStyle: androidx.compose.ui.text.TextStyle = Qefto.type.body,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs + 2.dp)) {
        if (label != null) QeftoText(label, style = Qefto.type.caption, color = QeftoColors.Muted)
        val shape = if (singleLine) RoundedCornerShape(QeftoRadius.control) else RoundedCornerShape(20.dp)
        val onGlass = LocalOnGlass.current
        val inField = Qefto.palette
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            textStyle = textStyle.copy(color = if (enabled) inField.ink else inField.muted),
            cursorBrush = SolidColor(inField.blue),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            modifier = Modifier.fillMaxWidth().semantics { if (label != null) contentDescription = label },
            decorationBox = { field ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape)
                        // rc11: on a pop-up's glass, a film of the ink instead of a solid field. The calmer night (N-361): a
                        // field at night is the well, one step above its card, with the night hairline.
                        .background(if (onGlass || inField.dark) QeftoColors.Well else QeftoColors.Surface)
                        .border(1.dp, if (isError) inField.fault else if (inField.dark && !onGlass) inField.ink.copy(alpha = NIGHT_HAIRLINE) else inField.line, shape)
                        .padding(horizontal = QeftoSpace.m),
                    horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s + 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (leading != null) QeftoIcon(leading, null, size = 19.dp, tint = QeftoColors.Muted)
                    Box(Modifier.weight(1f).padding(vertical = QeftoSpace.m)) {
                        // The calmer night (N-362): at night the hint is the muted words (4.5:1 on the well; faint is 3:1).
                        if (value.isEmpty()) QeftoText(placeholder, style = textStyle, color = if (inField.dark) QeftoColors.Muted else QeftoColors.Faint, maxLines = 1)
                        field()
                    }
                    trailing?.invoke()
                }
            },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Choices
// ---------------------------------------------------------------------------------------------

/**
 * Where a segmented switch's highlight is, in slots (0 = the first option). Its owner keeps it when the switch is drawn
 * anew, as SubTabs does for each view, so the highlight keeps sliding. beta78: it can be dragged.
 */
@androidx.compose.runtime.Stable
class SegmentLens internal constructor(start: Float) {
    internal val at = androidx.compose.animation.core.Animatable(start)
    /** The finger is on it: the highlight follows the finger. */
    internal var dragging by mutableStateOf(false)
    val position get() = at.value
}

/**
 * How a segmented highlight travels. beta98 (owner: taps should "follow the moving effects … everywhere"): at the Motion
 * style's tab speed. 2.1.0 buttons (N-340: no bounce): critically damped, so it glides into place without overshooting.
 */
private val SegmentSpring get() = fineSpring(dampingRatio = 1f, stiffness = QeftoStyle.motion.tabStiffness)

/** A [SegmentLens] that slides to [index] whenever it changes (and isn't being dragged). */
@Composable
fun rememberSegmentLens(index: Int): SegmentLens {
    val lens = remember { SegmentLens(index.toFloat()) }
    val reduced = rememberReducedMotion()
    LaunchedEffect(index) { if (!lens.dragging) lens.at.animateTo(index.toFloat(), if (reduced) androidx.compose.animation.core.snap() else SegmentSpring) }
    return lens
}

/**
 * Segmented glass control for either/or choices (Video/Audio, Send/Receive). Tap an option, or (beta78, owner: "swipe to
 * switch … in the segmented control bars") drag the highlight along and let go over one: it follows the finger, ticks
 * as it passes each option and glides into place. A pill ([QeftoRadius.button]) with a pill highlight inside it (N-340's
 * rounded rectangles went with the owner's rc5 list, item 1); the highlight no longer stretches or squishes (rc's liquid
 * glass, N-340), and an option shows no press tint (item 6, Q4: the highlight sliding over is the answer).
 */
@Composable
fun <T> GlassSegmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    lens: SegmentLens? = null,
    // rc8 (owner: "mark receive button too"): options with something new running or waiting, a red dot by the label.
    dots: Set<T> = emptySet(),
) {
    val shape = RoundedCornerShape(QeftoRadius.button)
    val own = rememberSegmentLens(options.indexOfFirst { it.first == selected }.coerceAtLeast(0))
    BoxWithConstraints(modifier.height(44.dp).glass(shape, GlassStyle.Tinted).padding(SEGMENT_INSET)) {
        val slot = maxWidth / options.size.coerceAtLeast(1)
        // 2.1.1: words wider than their share (five of them, a narrow phone, larger text) are all set a little smaller
        // together; the last one was cut ("Playl…").
        val said = fitted(options.map { it.second }, Qefto.type.label, slot - if (dots.isEmpty()) SEGMENT_GAP else SEGMENT_DOT)
        Segments(options, selected, onSelect, List(options.size) { slot }, 44.dp - SEGMENT_INSET * 2, said, enabled, lens ?: own, dots)
    }
}

/**
 * 2.2.1: a page's views ([PageViews]) as a slim switch, [TABS_TALL] tall and [MinTouch] to the finger, which takes no more
 * room than it draws. As wide as its words, for a place beside the title; or [wide], the whole row in equal parts, where
 * they don't fit there. The highlight slides and can be dragged as [GlassSegmented]'s.
 */
@Composable
internal fun ViewTabs(views: PageViews, modifier: Modifier = Modifier, wide: Boolean = false) {
    val shape = RoundedCornerShape(TABS_TALL / 2)
    val options = views.names.mapIndexed { i, name -> i to name }
    Box(modifier.then(if (wide) Modifier.fillMaxWidth() else Modifier.width(viewTabsWidth(views))).layout { part, c ->
        val over = (MinTouch - TABS_TALL).roundToPx()
        val p = part.measure(c.copy(minHeight = MinTouch.roundToPx(), maxHeight = MinTouch.roundToPx()))
        layout(p.width, p.height - over) { p.place(0, -over / 2) }
    }, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(TABS_TALL).glass(shape, GlassStyle.Tinted))
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = TABS_INSET)) {
            val widths = if (wide) List(options.size) { maxWidth / options.size } else tabWidths(views)
            val said = if (wide) fitted(views.names, Qefto.type.label, maxWidth / options.size - if (views.dots.isEmpty()) SEGMENT_GAP else SEGMENT_DOT) else Qefto.type.label
            Segments(options, views.index, views.pick, widths, TABS_TALL - TABS_INSET * 2, said, true, views.lens, views.dots)
        }
    }
}

/** A page's views, for the switch in its title ([ViewTabs]): their [names], the one that shows, and [pick] for another. */
@androidx.compose.runtime.Stable
class PageViews internal constructor(internal val names: List<String>, internal val index: Int, internal val lens: SegmentLens, internal val dots: Set<Int>, internal val pick: (Int) -> Unit)

@Composable
fun <T> pageViews(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, dots: Set<T> = emptySet()): PageViews {
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val lens = rememberSegmentLens(index)
    val names = options.map { it.second }
    val marked = options.indices.filterTo(HashSet()) { options[it].first in dots }
    val pick by androidx.compose.runtime.rememberUpdatedState { i: Int -> onSelect(options[i].first) }
    // The same one until something of it changes, so a page that's drawn often (a queue's progress) leaves its title alone.
    return remember(names, index, marked, lens) { PageViews(names, index, lens, marked) { pick(it) } }
}

/** How wide each view's part is: its word and [TABS_SIDE] beside it, with room for a dot where there can be one. */
@Composable
private fun tabWidths(views: PageViews): List<Dp> {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val style = Qefto.type.label
    return remember(views.names, views.dots, style, density) {
        views.names.mapIndexed { i, name ->
            with(density) { measurer.measure(name, style.forText(name), maxLines = 1).size.width.toDp() } + TABS_SIDE * 2 + if (i in views.dots) SEGMENT_DOT else 0.dp
        }
    }
}

/** How wide [ViewTabs] is beside a title. */
@Composable
internal fun viewTabsWidth(views: PageViews): Dp = tabWidths(views).fold(TABS_INSET * 2) { all, one -> all + one }

private val TABS_TALL = 36.dp
private val TABS_INSET = 3.dp
private val TABS_SIDE = 12.dp

/**
 * What [GlassSegmented] and [ViewTabs] share: the options side by side, each as wide as its [widths], [tall] to the eye and
 * as tall as the place to the finger, and the highlight that goes from one to the next, growing or narrowing on the way.
 */
@Composable
private fun <T> androidx.compose.foundation.layout.BoxScope.Segments(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, widths: List<Dp>, tall: Dp,
    said: androidx.compose.ui.text.TextStyle, enabled: Boolean, l: SegmentLens, dots: Set<T>) {
    val lit = RoundedCornerShape(tall / 2)
    val view = LocalView.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    val latestSelected = androidx.compose.runtime.rememberUpdatedState(selected)
    val latestSelect = androidx.compose.runtime.rememberUpdatedState(onSelect)
    val latestOptions = androidx.compose.runtime.rememberUpdatedState(options)
    val latestWidths = androidx.compose.runtime.rememberUpdatedState(widths)
    /** Between option [at] and the next: how wide the highlight is, and where it starts. */
    fun wide(at: Float): Dp { val w = latestWidths.value; val i = at.toInt().coerceIn(0, w.lastIndex); return w[i] + (w[(i + 1).coerceAtMost(w.lastIndex)] - w[i]) * (at - i).coerceIn(0f, 1f) }
    fun start(at: Float): Dp { val w = latestWidths.value; val i = at.toInt().coerceIn(0, w.lastIndex); return w.take(i).fold(0.dp) { a, b -> a + b } + w[i] * (at - i).coerceIn(0f, 1f) }
    // The calmer night (N-359, N-361): at night the highlight is the selection's toned bold colour with its dark words,
    // flat (the card's colour would sit a step below the well it slides in).
    val night = Qefto.palette.dark
    Box(Modifier.align(Alignment.CenterStart).layout { part, _ ->
        val at = l.at.value
        val p = part.measure(androidx.compose.ui.unit.Constraints.fixed(wide(at).roundToPx(), tall.roundToPx()))
        layout(p.width, p.height) { p.place(start(at).roundToPx(), 0) }
    }.then(if (night) Modifier else Modifier.shadow(1.dp, lit, clip = false))
        .background(if (night) QeftoColors.Accent else QeftoColors.Surface, lit))
    Row(Modifier.fillMaxSize().selectableGroup().pointerInput(options.size, enabled) {
        if (!enabled) return@pointerInput
        val n = latestOptions.value.size
        if (n < 2) return@pointerInput
        var near = -1
        fun settle(to: Int) {
            l.dragging = false
            scope.launch { l.at.animateTo(to.toFloat(), if (reduced) androidx.compose.animation.core.snap() else SegmentSpring) }
        }
        detectHorizontalDragGestures(
            onDragStart = {
                l.dragging = true
                near = kotlin.math.round(l.at.value).toInt()
                scope.launch { l.at.stop() }
            },
            onDragEnd = {
                val now = latestOptions.value
                val to = kotlin.math.round(l.at.value).toInt().coerceIn(0, now.lastIndex)
                settle(to)
                if (now[to].first != latestSelected.value) { QeftoHaptics.select(view); latestSelect.value(now[to].first) }
            },
            onDragCancel = {
                settle(latestOptions.value.indexOfFirst { it.first == latestSelected.value }.coerceAtLeast(0))
            },
        ) { change, dx ->
            change.consume()
            val next = (l.at.value + dx / wide(l.at.value).toPx().coerceAtLeast(1f)).coerceIn(0f, (n - 1).toFloat())
            scope.launch { l.at.snapTo(next) }
            val nearest = kotlin.math.round(next).toInt()
            if (nearest != near) { QeftoHaptics.tick(view); near = nearest }
        }
    }) {
        options.forEachIndexed { i, (key, label) ->
            val active = key == selected
            // rc6 (owner's item 10): a tap on the chosen one still ticks. 2.1.0 (N-340): no squish; the owner's rc5
            // list (item 6, Q4): no press tint (beside the highlight it touched it), only a keyboard focus ring.
            val press = remember { MutableInteractionSource() }
            val feedback = rememberButtonPress(press)
            Box(
                Modifier.weight(widths[i].value.coerceAtLeast(1f)).fillMaxHeight()
                    .selectable(active, enabled = enabled, role = Role.Tab, interactionSource = press, indication = null) {
                        if (!active) QeftoHaptics.select(view) else QeftoHaptics.tap(view)
                        onSelect(key)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxWidth().height(tall).buttonFeedback(feedback, lit, QeftoColors.White, touch = false))
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        // beta78: the label lights up as the highlight comes over it (dragged or sliding), read when drawn.
                        QeftoText(label, style = said, color = QeftoColors.Muted, maxLines = 1)
                        QeftoText(label, Modifier.graphicsLayer { alpha = (1f - kotlin.math.abs(l.at.value - i)).coerceIn(0f, 1f) },
                            style = said, color = if (night) QeftoColors.OnAccent else Qefto.palette.ink, maxLines = 1)
                    }
                    if (key in dots) Box(Modifier.padding(start = 5.dp).size(7.dp)
                        .semantics { contentDescription = tr("something new") }
                        .background(QeftoColors.Critical, androidx.compose.foundation.shape.CircleShape))
                }
            }
        }
    }
}

/** Content-sized selectable chip for multi-select sets (subtitle tracks, filters). */
@Composable
fun GlassChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    // 2.1.0 buttons (N-340): a pill, the chosen one solid in the theme's bold colour, the others glass.
    val shape = RoundedCornerShape(QeftoRadius.buttonCompact)
    val onGlass = LocalOnGlass.current
    val tint by animateColorAsState(if (selected) QeftoColors.OnAccent else QeftoColors.White, label = "Chip")
    val source = remember { MutableInteractionSource() }
    val press = rememberButtonPress(source)
    val view = LocalView.current
    Row(
        modifier
            .heightIn(min = 36.dp)
            .alpha(if (enabled) 1f else 0.45f)
            // rc11 (owner's example): on a pop-up's glass, an unchosen chip is only an outline; the chosen one keeps the
            // theme's accent.
            .then(when {
                // The calmer night (N-361): the selection is the (toned) bold colour.
                selected -> Modifier.buttonSurface(ButtonTone.Chosen, shape, press)
                onGlass -> Modifier.border(CHIP_OUTLINE, Qefto.palette.ink.copy(alpha = CHIP_OUTLINE_INK), shape)
                else -> Modifier.buttonSurface(ButtonTone.Glass, shape, press)
            })
            .buttonFeedback(press, shape, tint)
            .selectable(selected, enabled = enabled, role = Role.Checkbox, interactionSource = source, indication = null) {
                QeftoHaptics.tick(view); onClick()
            }
            .padding(horizontal = QeftoSpace.m, vertical = QeftoSpace.xs + 2.dp),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QeftoText(text, style = Qefto.type.label, color = tint, maxLines = 1)
    }
}

/** 2.1.0 buttons (N-340): how far a segmented switch's highlight sits inside its track. */
internal val SEGMENT_INSET = 4.dp

/** 2.1.1: the least room between two words of a segmented switch, what a red dot takes beside one, and how small its words may get to fit. */
private val SEGMENT_GAP = 2.dp
private val SEGMENT_DOT = 12.dp

/**
 * 2.1.1: [style] for [words] that each stand on one line in a place [room] wide: as it is, or all of them a little smaller
 * together where the widest wouldn't fit (Bangla's are longer; a narrow phone, larger text), down to [least] of the size.
 */
@Composable
internal fun fitted(words: List<String>, style: androidx.compose.ui.text.TextStyle, room: Dp, least: Float = 0.7f): androidx.compose.ui.text.TextStyle {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val wide = with(density) { room.toPx() }
    return remember(words, style, density, wide, least) {
        var share = 1f
        // Again after the first: with larger text Android enlarges small letters more than big ones.
        for (again in 0..2) {
            val said = style.copy(fontSize = style.fontSize * share)
            val widest = words.maxOfOrNull { measurer.measure(it, said.forText(it), maxLines = 1).size.width } ?: 0
            if (widest <= wide || share <= least) break
            share = (share * wide / widest * 0.98f).coerceAtLeast(least)
        }
        if (share == 1f) style else style.copy(fontSize = style.fontSize * share)
    }
}

/** rc11: an unchosen chip's outline on a pop-up's glass (owner's example, measured: about 1.5 dp, the ink at about 35 %). */
internal val CHIP_OUTLINE = 1.5.dp
internal const val CHIP_OUTLINE_INK = 0.35f

/** A labelled glass dropdown (replaces Material menus). */
@Composable
fun GlassSelect(
    label: String,
    value: String,
    items: List<Pair<String, String>>,
    onChoice: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(QeftoRadius.control)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(QeftoSpace.xs + 2.dp)) {
        QeftoText(label, style = Qefto.type.caption, color = QeftoColors.Muted)
        Box {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .qeftoClickable(enabled, Role.DropdownList, tr("Choose {}", label), shape = shape) { open = true }
                    .glass(shape, Qefto.glass, raised = false, control = true)
                    // The checkup's E2: by day a picker has the text field's outline (at night [nightBlock]'s hairline).
                    .then(if (Qefto.palette.dark) Modifier else Modifier.border(1.dp, QeftoColors.Line, shape))
                    .padding(horizontal = QeftoSpace.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QeftoText(items.firstOrNull { it.first == value }?.second ?: value, Modifier.weight(1f),
                    style = Qefto.type.body, maxLines = 1, color = if (enabled) QeftoColors.White else QeftoColors.Faint)
                QeftoIcon(dev.nostafobic.qefto.R.drawable.ic_chevron, null, size = 18.dp, tint = QeftoColors.Muted,
                    modifier = Modifier.graphicsLayer { rotationZ = 90f })
            }
            if (open) ChoiceSheet(label, value, items, { open = false }, onChoice)
        }
    }
}

/** A choice from a short list, on the slide-up sheet (rc5, owner's item 7), the one in use ticked. [GlassSelect] and the lists' sort use it. */
@Composable
internal fun ChoiceSheet(title: String, value: String, items: List<Pair<String, String>>, close: () -> Unit, onChoice: (String) -> Unit) {
    val choose = { key: String -> close(); onChoice(key) }
    // 374: a long one (a broadcast's files, up to 500) makes only the rows in view, and opens at the one in use.
    if (items.size > LONG_CHOICE) {
        val at = items.indexOfFirst { it.first == value }.coerceAtLeast(0)
        val list = androidx.compose.foundation.lazy.rememberLazyListState((at - 2).coerceAtLeast(0))
        QeftoListSheet(close, title, list) {
            items(items.size, key = { items[it].first }) { ChoiceLine(items[it].second, items[it].first == value) { choose(items[it].first) } }
        }
    } else QeftoSheet(close, title) {
        Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            items.forEach { (key, name) -> ChoiceLine(name, key == value) { choose(key) } }
        }
    }
}

private const val LONG_CHOICE = 40

@Composable
private fun ChoiceLine(name: String, active: Boolean, onClick: () -> Unit) {
    val view = LocalView.current
    // rc6 (owner's item 10) squished a choice under the finger; N-350: it tints and ripples as the
    // buttons do, and keeps its size.
    val press = remember { MutableInteractionSource() }
    val option = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = MinTouch).clip(option)
            .then(if (active) Modifier.background(QeftoColors.Well) else Modifier)
            .buttonFeedback(rememberButtonPress(press), option, QeftoColors.White)
            .selectable(active, role = Role.RadioButton, interactionSource = press, indication = null) { QeftoHaptics.select(view); onClick() }
            .padding(horizontal = QeftoSpace.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s),
    ) {
        QeftoText(name, Modifier.weight(1f), style = Qefto.type.body, maxLines = 1)
        if (active) QeftoIcon(dev.nostafobic.qefto.R.drawable.ic_check, null, size = 18.dp, tint = QeftoColors.Cyan)
    }
}

// ---------------------------------------------------------------------------------------------
// Progress and slider
// ---------------------------------------------------------------------------------------------

/** Glass progress track. `null` shows a slow shimmer (indeterminate). */
@Composable
fun GlassProgress(progress: Float?, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val shimmer = remember { androidx.compose.animation.core.Animatable(0f) }
    if (progress == null && !reduced) LaunchedEffect(Unit) {
        while (true) {
            shimmer.snapTo(0f)
            shimmer.animateTo(1f, androidx.compose.animation.core.tween(1400, easing = androidx.compose.animation.core.LinearEasing))
        }
    }
    // beta89 (owner, from the bucket list): drawn from the real progress, calm and smooth early on and quicker towards
    // the end (the spring stiffens as it nears 1), never ahead of it: no overshoot, and never past the real value.
    val target = (progress ?: 0f).coerceIn(0f, 1f)
    val shown by animateFloatAsState(target, progressSpring(target), label = "Progress")
    val shape = RoundedCornerShape(50)
    val accent = Qefto.palette.accent
    Box(
        modifier.fillMaxWidth().height(6.dp).clip(shape).background(QeftoColors.Well)
            .semantics { if (progress != null) progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) }
            .drawWithCache {
                val fill = androidx.compose.ui.graphics.SolidColor(accent)
                onDrawBehind {
                    if (progress != null) drawRect(fill, size = size.copy(width = size.width * minOf(shown, target)))
                    else {
                        val w = size.width * 0.35f
                        val x = -w + (size.width + w) * shimmer.value
                        drawRect(fill, topLeft = Offset(x, 0f), size = size.copy(width = w))
                    }
                }
            },
    )
}

/**
 * beta89: how a progress bar follows [target]: critically damped (never overshoots), stiffer near the end. rc30: settles
 * to FINE_SETTLE, so it doesn't jump the last 1 % of the track when it catches up.
 */
internal fun progressSpring(target: Float) = fineSpring(dampingRatio = 1f, stiffness = 140f + 1500f * target * target * target)

/** Glass slider for 0..1 values (glass intensity). */
@Composable
fun GlassSlider(value: Float, onChange: (Float) -> Unit, label: String, modifier: Modifier = Modifier,
    onRelease: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(50)
    var touching by remember { mutableStateOf(false) }
    val grow by animateFloatAsState(if (touching) 1f else 0f, spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium), label = "Thumb")
    val view = LocalView.current
    BoxWithConstraints(
        modifier.fillMaxWidth().height(MinTouch)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f, steps = 9)
                setProgress { onChange(it.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    touching = true
                    onChange((it.x / size.width).coerceIn(0f, 1f))
                    tryAwaitRelease()
                    touching = false
                    onRelease?.invoke()
                })
            }
            .pointerInput(Unit) {
                var last = -1f
                detectHorizontalDragGestures(
                    onDragStart = { touching = true },
                    onDragEnd = { touching = false; onRelease?.invoke() },
                    onDragCancel = { touching = false; onRelease?.invoke() },
                ) { change, _ ->
                    val v = (change.position.x / size.width).coerceIn(0f, 1f)
                    // A light tick when the thumb reaches either end.
                    if ((v == 0f || v == 1f) && v != last) QeftoHaptics.tick(view)
                    last = v
                    onChange(v)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val track = maxWidth
        Box(Modifier.fillMaxWidth().height(8.dp).graphicsLayer { scaleY = 1f + 0.35f * grow }.clip(shape).background(QeftoColors.Well))
        Box(Modifier.width(track * value).height(8.dp).graphicsLayer { scaleY = 1f + 0.35f * grow; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }
            .clip(shape).background(Qefto.palette.accent))
        Box(Modifier.offset(x = (track - 26.dp) * value).size(26.dp)
            .graphicsLayer { val s = 1f + 0.22f * grow; scaleX = s; scaleY = s; shadowElevation = 6f * grow; this.shape = CircleShape; clip = false }
            .background(QeftoColors.Surface, CircleShape)
            .border(1.dp, QeftoColors.Line, CircleShape))
    }
}

// ---------------------------------------------------------------------------------------------
// Dialog
// ---------------------------------------------------------------------------------------------

/**
 * A pop-up with a title, its content and its answers. rc5 (owner's item 7): a slide-up frosted sheet ([QeftoSheet]),
 * a right side panel in landscape; the app behind is blurred by the system where the phone allows it.
 */
@Composable
fun GlassDialog(
    onDismiss: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
    /** rc16: made of [SectionCard]s (see [QeftoSheet]). */
    sectioned: Boolean = false,
    /** 2.1.0 rc3 list part 6: see [QeftoSheet]. */
    scroll: androidx.compose.foundation.ScrollState? = null,
    content: @Composable ColumnScope.() -> Unit,
) = QeftoSheet(onDismiss, title, modifier, actions, sectioned, scroll, content)

/** 2.1.1: a narrow phone, or text so large that the screen holds as little: where a mark says less and a hint is shorter. */
@Composable
fun tightScreen(): Boolean = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp / it.fontScale < 330f }

/**
 * 2.1.1: [words] with [button] at the end of their row, or under them where less than [least] would be left for the words
 * (a narrow phone, larger text), so they never stand in a thin column.
 */
@Composable
fun WordsAndButton(least: androidx.compose.ui.unit.TextUnit, gap: Dp = QeftoSpace.m, words: @Composable () -> Unit, button: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout({ Box { words() }; Box { button() } }, Modifier.fillMaxWidth()) { (said, pressed), c ->
        val between = gap.roundToPx()
        val b = pressed.measure(androidx.compose.ui.unit.Constraints(maxWidth = c.maxWidth))
        val under = c.maxWidth - b.width - between < least.roundToPx()
        val w = said.measure(androidx.compose.ui.unit.Constraints.fixedWidth(if (under) c.maxWidth else c.maxWidth - b.width - between))
        val tall = if (under) w.height + between + b.height else maxOf(w.height, b.height)
        layout(c.maxWidth, tall) {
            w.placeRelative(0, if (under) 0 else (tall - w.height) / 2)
            b.placeRelative(c.maxWidth - b.width, if (under) tall - b.height else (tall - b.height) / 2)
        }
    }
}

/**
 * Buttons side by side, sharing the width equally (beta55, owner: rows of buttons of different widths wrapped onto
 * extra lines and looked untidy). Give each button `Modifier.weight(1f)`; keep labels short so they fit. 2.1.1: where a
 * word doesn't fit its share even without its icon (Bangla's are longer; a narrow phone, larger text), the buttons stand
 * two by two, an odd first one across, or one under another, so no word is cut.
 */
@Composable
fun ButtonRow(modifier: Modifier = Modifier, gap: Dp = QeftoSpace.s, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    androidx.compose.ui.layout.Layout({ ButtonRowScope.content() }, modifier.fillMaxWidth()) { items, c ->
        val between = gap.roundToPx()
        val endless = androidx.compose.ui.unit.Constraints.Infinity
        val shares = items.map { (it.parentData as? ButtonShare)?.weight ?: 0f }
        /** The widths of [row]'s buttons side by side; null where a word would be cut. */
        fun widths(row: List<Int>): List<Int>? {
            val own = row.associateWith { if (shares[it] == 0f) items[it].maxIntrinsicWidth(endless) else 0 }
            var room = (c.maxWidth - between * (row.size - 1) - own.values.sum()).coerceAtLeast(0)
            var weight = row.sumOf { shares[it].toDouble() }
            return row.map { i ->
                if (shares[i] == 0f) return@map own.getValue(i)
                val wide = (room * shares[i] / weight).roundToInt()
                room -= wide; weight -= shares[i]
                if (items[i].minIntrinsicWidth(endless) > wide) return null
                wide
            }
        }
        /**
         * 2.2.1: where one word needs more than its equal share and lost its icon beside others that kept theirs (Wi-Fi in
         * Bangla), what the row has to spare is shared instead, so all of them keep it. Null when there's nothing to gain.
         */
        fun withIcons(row: List<Int>): List<Int>? {
            val needs = row.map { items[it].maxIntrinsicWidth(endless) }
            val spare = c.maxWidth - between * (row.size - 1) - needs.sum()
            val equal = widths(row)
            if (spare < 0 || row.any { shares[it] == 0f } || equal != null && equal.zip(needs).all { (has, need) -> has >= need }) return null
            return needs.mapIndexed { n, need -> need + spare / row.size + if (n < spare % row.size) 1 else 0 }
        }
        val all = items.indices.toList()
        val pairs = if (all.size % 2 == 1) listOf(all.take(1)) + all.drop(1).chunked(2) else all.chunked(2)
        val rows = sequenceOf(listOf(all), pairs).firstOrNull { rows -> rows.all { widths(it) != null || withIcons(it) != null } } ?: all.map { listOf(it) }
        val placed = rows.map { row ->
            (withIcons(row) ?: widths(row) ?: row.map { c.maxWidth }).zip(row) { wide, i -> items[i].measure(androidx.compose.ui.unit.Constraints(minWidth = if (shares[i] == 0f) 0 else wide, maxWidth = wide, maxHeight = c.maxHeight)) }
        }
        val heights = placed.map { row -> row.maxOfOrNull { it.height } ?: 0 }
        layout(c.maxWidth, (heights.sum() + between * (rows.size - 1).coerceAtLeast(0)).coerceAtLeast(c.minHeight)) {
            var y = 0
            placed.forEachIndexed { r, row ->
                var x = 0
                row.forEach { it.placeRelative(x, y + (heights[r] - it.height) / 2); x += it.width + between }
                y += heights[r] + between
            }
        }
    }
}

/** A button's share of its [ButtonRow]. */
private data class ButtonShare(val weight: Float) : androidx.compose.ui.layout.ParentDataModifier {
    override fun androidx.compose.ui.unit.Density.modifyParentData(parentData: Any?) = this@ButtonShare
}

private object ButtonRowScope : androidx.compose.foundation.layout.RowScope {
    override fun Modifier.weight(weight: Float, fill: Boolean) = then(ButtonShare(weight))
    override fun Modifier.align(alignment: Alignment.Vertical) = this
    override fun Modifier.alignBy(alignmentLine: androidx.compose.ui.layout.HorizontalAlignmentLine) = this
    override fun Modifier.alignBy(alignmentLineBlock: (androidx.compose.ui.layout.Measured) -> Int) = this
    override fun Modifier.alignByBaseline() = this
}

/**
 * 2.1.0 (371; the owner, of Playback: "the options on the top are positioned randomly … align them (2x2) and compact
 * them"): options two by two in columns of the same width, as wide together as the cards under them. A last one without a
 * partner takes the row. Where a label doesn't fit half the width on its line (larger text, a narrow side panel) they
 * all stand in one column, so no label is cut.
 */
@Composable
fun PairGrid(modifier: Modifier = Modifier, gap: Dp = QeftoSpace.s, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content, modifier.fillMaxWidth()) { items, c ->
        val between = gap.roundToPx()
        val width = c.maxWidth
        val half = (width - between) / 2
        val paired = items.size - items.size % 2
        val pairs = items.withIndex().none { (i, it) -> i < paired && it.maxIntrinsicWidth(androidx.compose.ui.unit.Constraints.Infinity) > half }
        val placed = items.mapIndexed { i, it ->
            val w = if (pairs && i < paired) half else width
            it.measure(androidx.compose.ui.unit.Constraints(minWidth = w, maxWidth = w))
        }
        val rows = placed.chunked(if (pairs) 2 else 1)
        val heights = rows.map { row -> row.maxOf { it.height } }
        layout(width, heights.sum() + between * (rows.size - 1).coerceAtLeast(0)) {
            var y = 0
            rows.forEachIndexed { r, row ->
                row.forEachIndexed { i, it -> it.placeRelative(if (i == 0) 0 else width - half, y + (heights[r] - it.height) / 2) }
                y += heights[r] + between
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Range slider (trim / cut)
// ---------------------------------------------------------------------------------------------

/** The toggle knob when off: white on light, a light grey on dark. */
@Composable
private fun knobColor() = if (Qefto.palette.dark) QeftoColors.Silver else QeftoColors.Surface


// ---------------------------------------------------------------------------------------------
// Compact menu (beta25)
// ---------------------------------------------------------------------------------------------

/** One line of a [GlassMenu]. */
class MenuItem(@DrawableRes val icon: Int, val label: String, val danger: Boolean = false, val onClick: () -> Unit)

/**
 * A short menu (beta25). rc5 (owner's item 7, "all of them"): the slide-up frosted sheet, one row per item, [title]
 * over them when given. [alignment] and [bottom] are kept for callers; the sheet sits at the bottom (the right in
 * landscape).
 */
@Composable
fun GlassMenu(items: List<MenuItem>, onDismiss: () -> Unit, alignment: Alignment = Alignment.BottomEnd, bottom: Dp = 96.dp, title: String? = null) {
    val view = LocalView.current
    LaunchedEffect(Unit) { QeftoHaptics.pop(view) }
    QeftoSheet(onDismiss, title) {
        Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.xxs)) {
            items.forEach { item ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(QeftoRadius.control))
                        .qeftoClickable(label = item.label, shape = RoundedCornerShape(QeftoRadius.control)) { onDismiss(); item.onClick() }
                        .padding(horizontal = QeftoSpace.m),
                    horizontalArrangement = Arrangement.spacedBy(QeftoSpace.m),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QeftoIcon(item.icon, null, size = 20.dp, tint = if (item.danger) QeftoColors.Fault else QeftoColors.Silver)
                    QeftoText(item.label, style = Qefto.type.body, color = if (item.danger) QeftoColors.Fault else QeftoColors.White, maxLines = 1)
                }
            }
        }
    }
}

/**
 * rc7 (owner: the series' back button was the same big round one that leaves the Videos page, though "they do
 * different jobs"): stepping back out of a series or set of movies to all videos, as a small chip above its title,
 * "‹ All videos": the kit's compact chip (36 dp drawn, 48 dp to tap), unlike the page's round back button.
 */
@Composable
fun SeriesBack(label: String = tr("All videos"), onClick: () -> Unit) =
    GlassButton(label, onClick, icon = dev.nostafobic.qefto.R.drawable.ic_chevron_back, kind = ButtonKind.Chip)
