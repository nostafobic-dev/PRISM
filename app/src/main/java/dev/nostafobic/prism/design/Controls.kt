package dev.nostafobic.prism.design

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
import androidx.compose.ui.semantics.semantics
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
    spacing: Dp = PrismSpace.m,
    contentPadding: PaddingValues = PaddingValues(PrismSpace.l),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.entrance().fillMaxWidth().glass(RoundedCornerShape(PrismRadius.card), Prism.glass).padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String, detail: String? = null, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
        PrismText(text, style = Prism.type.headline, modifier = Modifier.semantics { heading() })
        if (!detail.isNullOrBlank()) PrismText(detail, style = Prism.type.callout, color = PrismColors.Muted)
    }
}

/** A secondary line of text; hidden when blank. */
@Composable
fun Note(text: String, color: Color = PrismColors.Muted, modifier: Modifier = Modifier) {
    if (text.isNotBlank()) PrismText(text, modifier, style = Prism.type.callout, color = color)
}

/** What a [StatusNote] says: something went wrong, or something to watch out for. */
enum class StatusTone { Error, Warning }

/** An error line: the theme's error colour after a red mark (beta80); shakes a little when it changes. Hidden when blank. */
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
    val p = Prism.palette
    val colour = if (tone == StatusTone.Error) p.fault else p.caution
    val shake = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    val reduced = rememberReducedMotion()
    androidx.compose.runtime.LaunchedEffect(text) {
        if (tone == StatusTone.Error && !reduced) for (x in listOf(6f, -5f, 3f, -2f, 0f))
            shake.animateTo(x, androidx.compose.animation.core.spring(dampingRatio = 0.4f, stiffness = 2200f))
    }
    Row(modifier.graphicsLayer { translationX = shake.value * density }.semantics(mergeDescendants = true) {
        contentDescription = (if (tone == StatusTone.Error) "Error: " else "Warning: ") + text
    }, horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.Top) {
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
        PrismText(text, Modifier.weight(1f, fill = false), style = Prism.type.callout.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
            color = colour)
    }
}

@Composable
fun GlassDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(PrismColors.Line))
}

/** Icon + title + description, for empty lists and gated pages. */
@Composable
fun EmptyState(@DrawableRes icon: Int, title: String, detail: String, modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(vertical = PrismSpace.xxl, horizontal = PrismSpace.l),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        Box(Modifier.size(88.dp).floating().glass(CircleShape, Prism.glass), contentAlignment = Alignment.Center) {
            PrismIcon(icon, null, size = 34.dp, tint = PrismColors.White)
        }
        PrismText(title, Modifier.padding(top = PrismSpace.s), style = Prism.type.title, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        PrismText(detail, style = Prism.type.body, color = PrismColors.Muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (action != null) Box(Modifier.padding(top = PrismSpace.m)) { action() }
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
 * Content-sized glass button. [ButtonKind.Primary] is the polished silver call to action; use
 * `Modifier.fillMaxWidth()` only for the single main action of a screen.
 */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    kind: ButtonKind = ButtonKind.Secondary,
    enabled: Boolean = true,
    fx: PrismFx? = null,
) {
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(PrismRadius.control)
    val palette = Prism.palette
    val content = when {
        !enabled -> PrismColors.Faint
        kind == ButtonKind.Primary -> PrismColors.OnAccent
        kind == ButtonKind.Danger -> PrismColors.Fault
        kind == ButtonKind.Chip -> PrismColors.Silver
        else -> PrismColors.White
    }
    // beta79 gave every button an edge; beta80 (owner: "putting a border on every icon feels messy") tells them apart by
    // what they do instead, with no borders: a fill for the main action, a soft tint for others, a red tint for risky
    // ones, plain text for leaving, a marker stroke for links and a small chip for switches.
    val surface = when (kind) {
        ButtonKind.Primary -> Modifier.clip(shape).background(if (enabled) PrismColors.Accent else PrismColors.Well, shape)
        ButtonKind.Secondary -> Modifier.clip(shape).background(palette.ink.copy(alpha = (if (palette.dark) 0.1f else 0.065f) * (if (enabled) 1f else 0.6f)), shape)
        ButtonKind.Danger -> Modifier.clip(shape).background(PrismColors.Fault.copy(alpha = if (enabled) 0.14f else 0.05f), shape)
        ButtonKind.Quiet, ButtonKind.Link -> Modifier.clip(shape)
        // The chip is drawn 36 dp tall inside the 48 dp it can be tapped in.
        ButtonKind.Chip -> Modifier.clip(shape).drawBehind {
            val inset = 6.dp.toPx()
            drawRoundRect(palette.well, androidx.compose.ui.geometry.Offset(0f, inset), androidx.compose.ui.geometry.Size(size.width, size.height - 2 * inset),
                androidx.compose.ui.geometry.CornerRadius((size.height - 2 * inset) / 2))
        }
    }
    val small = kind == ButtonKind.Chip || kind == ButtonKind.Link || kind == ButtonKind.Quiet
    Row(
        modifier
            .heightIn(min = MinTouch)
            .tapPulse(source, shape)
            .liquidPress(source)
            .then(surface)
            .then(if (fx != null) Modifier.prismFx(fx, shape) else Modifier)
            .clickable(interactionSource = source, indication = PressIndication, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (small) PrismSpace.m else PrismSpace.l, vertical = PrismSpace.s + 2.dp),
        horizontalArrangement = Arrangement.spacedBy(if (kind == ButtonKind.Chip) PrismSpace.xs + 2.dp else PrismSpace.s, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (kind == ButtonKind.Link) {
            val marker = markerColour(palette)
            if (icon != null) PrismIcon(icon, null, size = 18.dp, tint = if (enabled) marker else PrismColors.Faint)
            MarkerText(text, marker, source, enabled)
        } else {
            if (icon != null) PrismIcon(icon, null, size = if (kind == ButtonKind.Chip) 16.dp else 18.dp, tint = content)
            PrismText(text, style = if (kind == ButtonKind.Chip) Prism.type.caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                else Prism.type.label, color = content, maxLines = 1)
        }
    }
}

/**
 * A link's words over a marker-pen stroke (beta80, owner's idea: "mark it by changing its colour … a marker style
 * button"): the stroke covers the lower half of the words and fills them while pressed. Read in draw, so a press
 * doesn't recompose the button.
 */
@Composable
private fun MarkerText(text: String, marker: Color, source: MutableInteractionSource, enabled: Boolean) {
    val pressed by source.collectIsPressedAsState()
    val fill = androidx.compose.animation.core.animateFloatAsState(if (pressed) 1f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 900f), label = "Marker")
    val dark = Prism.palette.dark
    PrismText(text, Modifier.drawBehind {
        if (!enabled) return@drawBehind
        val f = fill.value
        // Like a highlighter drawn across the words' lower half, a little past both ends.
        val top = size.height * (0.4f - 0.32f * f)
        val pad = 4.dp.toPx()
        drawRoundRect(marker.copy(alpha = (if (dark) 0.4f else 0.32f) + 0.12f * f), androidx.compose.ui.geometry.Offset(-pad, top),
            androidx.compose.ui.geometry.Size(size.width + 2 * pad, size.height * 0.9f - top), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
    }, style = Prism.type.label, color = if (enabled) PrismColors.White else PrismColors.Faint, maxLines = 1)
}

/** Round glass icon button with an accessible label. */
@Composable
fun GlassIconButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, tint: Color = PrismColors.White) {
    // beta27: a ring ripples out and the icon pops when it's tapped, so it's clear the tap did something.
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.size(MinTouch).tapPulse(source).liquidPress(source, 0.9f)
            .clickable(source, remember { ShapedPressIndication(CircleShape) }, enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick)
            .clip(CircleShape).glass(CircleShape, Prism.glass)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { PrismIcon(icon, null, size = 20.dp, tint = if (enabled) tint else PrismColors.Faint, modifier = Modifier.tapPop(source)) }
}

/**
 * The floating round button for a page's main action (beta59: Share › Receive's "+", to send files back while
 * receiving). 56 dp, the accent colour, a soft shadow, and the same tap ring and pop as the other buttons.
 */
@Composable
fun GlassFab(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.size(56.dp).tapPulse(source, CircleShape).liquidPress(source, 0.9f)
            .shadow(14.dp, CircleShape, clip = false)
            .clip(CircleShape).background(PrismColors.Accent, CircleShape)
            .clickable(source, remember { ShapedPressIndication(CircleShape) }, onClickLabel = label, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { PrismIcon(icon, null, size = 24.dp, tint = PrismColors.OnAccent, modifier = Modifier.tapPop(source)) }
}

/**
 * An icon button without a circle around it (beta11), for icons inside a field: paste, clear. Same 48 dp touch
 * target and press shade as [GlassIconButton].
 */
@Composable
fun PlainIconButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = PrismColors.Muted,
    enabled: Boolean = true) {
    Box(
        modifier.size(MinTouch).prismClickable(enabled, label = label, depth = 0.88f, shape = CircleShape, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { PrismIcon(icon, null, size = 20.dp, tint = tint) }
}

// ---------------------------------------------------------------------------------------------
// Toggle
// ---------------------------------------------------------------------------------------------

/** Glass switch. Turning it on plays a refraction bloom and the spectrum lights the track. */
@Composable
fun GlassToggle(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val fx = rememberPrismFx()
    val view = LocalView.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    // Pressed, the knob stretches like a drop of liquid (iOS 27), towards where it's about to go.
    val stretch by animateDpAsState(if (pressed && enabled) 6.dp else 0.dp, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium), label = "Stretch")
    val target = if (checked) 22.dp else 2.dp
    val knob by animateDpAsState(target, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow), label = "Knob")
    // beta78 (owner: polish the controls): the track's colour flows over instead of flipping, and the knob stretches as
    // it travels, like a drop pulled along, then overshoots a touch and settles.
    val track by animateColorAsState(if (checked) PrismColors.Accent else PrismColors.Well, spring(stiffness = Spring.StiffnessMediumLow), label = "Track")
    val knobFill by animateColorAsState(if (checked) PrismColors.OnAccent else knobColor(), label = "Knob fill")
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .size(52.dp, 32.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(track, shape)
            .prismFx(fx, shape)
            .toggleable(checked, enabled = enabled, role = Role.Switch, interactionSource = source, indication = null) {
                if (it) fx.bloom()
                PrismHaptics.toggle(view, it)
                onChange(it)
            },
    ) {
        val pill = RoundedCornerShape(50)
        // How much longer the knob is: pressed, and while it travels (up to 9 dp half-way), centred on where it is.
        fun travel() = 9.dp * (1f - kotlin.math.abs((target - knob).value - 10f) / 10f).coerceIn(0f, 1f)
        Box(
            Modifier.offset { IntOffset((knob - (if (checked) stretch else 0.dp) - travel() / 2).roundToPx(), 2.dp.roundToPx()) }
                .layout { m, _ ->
                    val w = (28.dp + stretch + travel()).roundToPx()
                    val h = 28.dp.roundToPx()
                    val placed = m.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                    layout(w, h) { placed.place(0, 0) }
                }
                .shadow(if (checked) 0.dp else 2.dp, pill, clip = false)
                .background(knobFill, pill),
        )
    }
}

/** A labelled row with a [GlassToggle]; the whole row is the touch target. */
@Composable
fun ToggleRow(title: String, detail: String?, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = MinTouch),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
            PrismText(title, style = Prism.type.body)
            if (!detail.isNullOrBlank()) Note(detail)
        }
        GlassToggle(checked, onChange)
    }
}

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
    textStyle: androidx.compose.ui.text.TextStyle = Prism.type.body,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(PrismSpace.xs + 2.dp)) {
        if (label != null) PrismText(label, style = Prism.type.caption, color = PrismColors.Muted)
        val shape = if (singleLine) RoundedCornerShape(PrismRadius.control) else RoundedCornerShape(20.dp)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            textStyle = textStyle.copy(color = if (enabled) PrismColors.White else PrismColors.Muted),
            cursorBrush = SolidColor(PrismColors.Cyan),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            modifier = Modifier.fillMaxWidth().semantics { if (label != null) contentDescription = label },
            decorationBox = { field ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape)
                        .background(PrismColors.Surface)
                        .border(1.dp, if (isError) PrismColors.Fault else PrismColors.Line, shape)
                        .padding(horizontal = PrismSpace.m),
                    horizontalArrangement = Arrangement.spacedBy(PrismSpace.s + 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (leading != null) PrismIcon(leading, null, size = 19.dp, tint = PrismColors.Muted)
                    Box(Modifier.weight(1f).padding(vertical = PrismSpace.m)) {
                        if (value.isEmpty()) PrismText(placeholder, style = textStyle, color = PrismColors.Faint, maxLines = 1)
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
    /** The finger is on it: the highlight follows the finger and squishes a little. */
    internal var dragging by mutableStateOf(false)
    internal val squish = androidx.compose.animation.core.Animatable(0f)
    val position get() = at.value
}

/** How a segmented highlight travels: a quick spring that settles with a hint of give. */
private val SegmentSpring = spring<Float>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)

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
 * switch … in the segmented control bars") drag the highlight along and let go over one: it follows the finger,
 * squishes a little while held, ticks as it passes each option and springs into place.
 */
@Composable
fun <T> GlassSegmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    lens: SegmentLens? = null,
) {
    val shape = RoundedCornerShape(PrismRadius.control)
    val view = LocalView.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val own = rememberSegmentLens(index)
    val l = lens ?: own
    val latestSelected = androidx.compose.runtime.rememberUpdatedState(selected)
    val latestSelect = androidx.compose.runtime.rememberUpdatedState(onSelect)
    val latestOptions = androidx.compose.runtime.rememberUpdatedState(options)
    BoxWithConstraints(modifier.height(44.dp).glass(shape, GlassStyle.Tinted).padding(4.dp)) {
        val slot = maxWidth / options.size.coerceAtLeast(1)
        // While it travels the lens stretches a little in the direction of travel, then settles (liquid glass); held, it
        // squishes.
        Box(Modifier.offset { IntOffset((slot * l.at.value).roundToPx(), 0) }.width(slot).fillMaxHeight()
            .graphicsLayer {
                val travel = if (l.dragging) 0f else kotlin.math.abs(index - l.at.value).coerceAtMost(1f)
                val held = l.squish.value
                scaleX = 1f + 0.18f * travel + 0.06f * held; scaleY = 1f - 0.08f * travel - 0.1f * held
            }
            .shadow(1.dp, RoundedCornerShape(50), clip = false)
            .background(PrismColors.Surface, RoundedCornerShape(50)))
        Row(Modifier.fillMaxSize().selectableGroup().pointerInput(options.size, enabled) {
            if (!enabled) return@pointerInput
            val n = latestOptions.value.size
            if (n < 2) return@pointerInput
            val slotPx = size.width.toFloat() / n
            var near = -1
            fun settle(to: Int) {
                l.dragging = false
                scope.launch { l.squish.animateTo(0f, if (reduced) androidx.compose.animation.core.snap() else spring(dampingRatio = 0.5f, stiffness = 600f)) }
                scope.launch { l.at.animateTo(to.toFloat(), if (reduced) androidx.compose.animation.core.snap() else SegmentSpring) }
            }
            detectHorizontalDragGestures(
                onDragStart = {
                    l.dragging = true
                    near = kotlin.math.round(l.at.value).toInt()
                    scope.launch { l.at.stop(); l.squish.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 700f)) }
                },
                onDragEnd = {
                    val now = latestOptions.value
                    val to = kotlin.math.round(l.at.value).toInt().coerceIn(0, now.lastIndex)
                    settle(to)
                    if (now[to].first != latestSelected.value) { PrismHaptics.select(view); latestSelect.value(now[to].first) }
                },
                onDragCancel = {
                    settle(latestOptions.value.indexOfFirst { it.first == latestSelected.value }.coerceAtLeast(0))
                },
            ) { change, dx ->
                change.consume()
                val next = (l.at.value + dx / slotPx).coerceIn(0f, (n - 1).toFloat())
                scope.launch { l.at.snapTo(next) }
                val nearest = kotlin.math.round(next).toInt()
                if (nearest != near) { PrismHaptics.tick(view); near = nearest }
            }
        }) {
            options.forEachIndexed { i, (key, label) ->
                val active = key == selected
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .selectable(active, enabled = enabled, role = Role.Tab, interactionSource = null, indication = null) {
                            if (!active) PrismHaptics.select(view)
                            onSelect(key)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    // beta78: the label lights up as the highlight comes over it (dragged or sliding), read when drawn.
                    PrismText(label, style = Prism.type.label, color = PrismColors.Muted, maxLines = 1)
                    PrismText(label, Modifier.graphicsLayer { alpha = (1f - kotlin.math.abs(l.at.value - i)).coerceIn(0f, 1f) },
                        style = Prism.type.label, color = PrismColors.White, maxLines = 1)
                }
            }
        }
    }
}

/** Content-sized selectable chip for multi-select sets (subtitle tracks, filters). */
@Composable
fun GlassChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val shape = RoundedCornerShape(PrismRadius.chip)
    val tint by animateColorAsState(if (selected) PrismColors.OnAccent else PrismColors.White, label = "Chip")
    val source = remember { MutableInteractionSource() }
    val view = LocalView.current
    Row(
        modifier
            .heightIn(min = 36.dp)
            .liquidPress(source)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(if (selected) PrismColors.Accent else PrismColors.Surface, shape)
            .then(if (!selected && Prism.palette.dark) Modifier.border(1.dp, PrismColors.Line, shape) else Modifier)
            .selectable(selected, enabled = enabled, role = Role.Checkbox, interactionSource = source, indication = PressIndication) {
                PrismHaptics.tick(view); onClick()
            }
            .padding(horizontal = PrismSpace.m, vertical = PrismSpace.xs + 2.dp),
        horizontalArrangement = Arrangement.spacedBy(PrismSpace.xs + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PrismText(text, style = Prism.type.label, color = tint, maxLines = 1)
    }
}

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
    val shape = RoundedCornerShape(PrismRadius.control)
    val view = LocalView.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(PrismSpace.xs + 2.dp)) {
        PrismText(label, style = Prism.type.caption, color = PrismColors.Muted)
        Box {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .prismClickable(enabled, Role.DropdownList, "Choose $label", PrismMotion.PressDepthLarge, shape = shape) { open = true }
                    .glass(shape, Prism.glass)
                    .padding(horizontal = PrismSpace.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PrismText(items.firstOrNull { it.first == value }?.second ?: value, Modifier.weight(1f),
                    style = Prism.type.body, maxLines = 1, color = if (enabled) PrismColors.White else PrismColors.Faint)
                PrismIcon(dev.nostafobic.prism.R.drawable.ic_chevron, null, size = 18.dp, tint = PrismColors.Muted,
                    modifier = Modifier.graphicsLayer { rotationZ = 90f })
            }
            if (open) Popup(
                alignment = Alignment.TopStart,
                offset = IntOffset(0, 0),
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = true),
            ) {
                val appear = remember { androidx.compose.animation.core.Animatable(0f) }
                val reduced = rememberReducedMotion()
                LaunchedEffect(Unit) { if (reduced) appear.snapTo(1f) else appear.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 700f)) }
                Column(
                    Modifier.widthIn(min = 200.dp, max = 340.dp).heightIn(max = 380.dp)
                        // Menus grow out of the field that opened them.
                        .graphicsLayer {
                            val t = appear.value
                            alpha = t.coerceIn(0f, 1f); scaleX = 0.9f + 0.1f * t; scaleY = 0.86f + 0.14f * t
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha // beta37: keeps the shadow whole while it fades in
                        }
                        .shadow(12.dp, RoundedCornerShape(22.dp), clip = false)
                        .glass(RoundedCornerShape(22.dp), Prism.glass, solid = true)
                        .verticalScroll(rememberScrollState()).padding(PrismSpace.xs),
                ) {
                    items.forEach { (key, title) ->
                        val active = key == value
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = MinTouch).clip(RoundedCornerShape(16.dp))
                                .then(if (active) Modifier.background(PrismColors.Well) else Modifier)
                                .selectable(active, role = Role.RadioButton) { PrismHaptics.select(view); open = false; onChoice(key) }
                                .padding(horizontal = PrismSpace.m),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(PrismSpace.s),
                        ) {
                            PrismText(title, Modifier.weight(1f), style = Prism.type.body, maxLines = 1)
                            if (active) PrismIcon(dev.nostafobic.prism.R.drawable.ic_check, null, size = 18.dp, tint = PrismColors.Cyan)
                        }
                    }
                }
            }
        }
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
    val accent = PrismColors.Accent
    Box(
        modifier.fillMaxWidth().height(6.dp).clip(shape).background(PrismColors.Well)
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

/** beta89: how a progress bar follows [target]: critically damped (never overshoots), stiffer near the end. */
internal fun progressSpring(target: Float) =
    spring<Float>(dampingRatio = 1f, stiffness = 140f + 1500f * target * target * target)

/** Glass slider for 0..1 values (glass intensity). */
@Composable
fun GlassSlider(value: Float, onChange: (Float) -> Unit, label: String, modifier: Modifier = Modifier,
    onRelease: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(50)
    var touching by remember { mutableStateOf(false) }
    val grow by animateFloatAsState(if (touching) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium), label = "Thumb")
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
                    if ((v == 0f || v == 1f) && v != last) PrismHaptics.tick(view)
                    last = v
                    onChange(v)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val track = maxWidth
        Box(Modifier.fillMaxWidth().height(8.dp).graphicsLayer { scaleY = 1f + 0.35f * grow }.clip(shape).background(PrismColors.Well))
        Box(Modifier.width(track * value).height(8.dp).graphicsLayer { scaleY = 1f + 0.35f * grow; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }
            .clip(shape).background(PrismColors.Accent))
        Box(Modifier.offset(x = (track - 26.dp) * value).size(26.dp)
            .graphicsLayer { val s = 1f + 0.22f * grow; scaleX = s; scaleY = s; shadowElevation = 6f * grow; this.shape = CircleShape; clip = false }
            .background(PrismColors.Surface, CircleShape)
            .border(1.dp, PrismColors.Line, CircleShape))
    }
}

// ---------------------------------------------------------------------------------------------
// Dialog
// ---------------------------------------------------------------------------------------------

/**
 * Glass sheet in its own window. The window behind is blurred by the system compositor where the
 * device supports cross-window blur, so it costs no extra app rendering.
 */
@Composable
fun GlassDialog(
    onDismiss: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) {
            window?.let {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    it.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    it.attributes = it.attributes.apply { blurBehindRadius = 48 }
                    it.setDimAmount(0.35f)
                } else it.setDimAmount(0.6f) // no cross-window blur before Android 12: a deeper dim instead
            }
        }
        val appear = remember { androidx.compose.animation.core.Animatable(0f) }
        val reduced = rememberReducedMotion()
        // beta89 (owner): opened by a tap, the sheet grows out of where the finger was (the button), else rises as before.
        val tap = remember { TapOrigin.recent() }
        var card by remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
        LaunchedEffect(Unit) {
            if (reduced) appear.snapTo(1f)
            else appear.animateTo(1f, if (tap != null) spring(dampingRatio = 0.78f, stiffness = 420f) else spring(dampingRatio = 0.8f, stiffness = 600f))
        }
        Column(
            modifier.padding(PrismSpace.l).widthIn(max = 520.dp).fillMaxWidth()
                .screenBounds { card = it }
                .noteTaps()
                // Sheets rise and settle with a soft spring.
                .graphicsLayer {
                    val t = appear.value
                    val from = TapOrigin.origin(tap, card)
                    if (from != null) {
                        alpha = (t * 1.8f).coerceIn(0f, 1f); val s = 0.25f + 0.75f * t; scaleX = s; scaleY = s
                        transformOrigin = from
                    } else {
                        alpha = t.coerceIn(0f, 1f); val s = 0.92f + 0.08f * t; scaleX = s; scaleY = s
                        translationY = (1f - t) * 24.dp.toPx()
                    }
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha // beta37: keeps the shadow whole while it fades in
                }
                .shadow(24.dp, RoundedCornerShape(PrismRadius.sheet), clip = false)
                .glass(RoundedCornerShape(PrismRadius.sheet), Prism.glass, solid = true)
                .padding(PrismSpace.xl),
            verticalArrangement = Arrangement.spacedBy(PrismSpace.m),
        ) {
            PrismText(title, style = Prism.type.title, modifier = Modifier.semantics { heading() })
            // beta53: the scroll area reaches into the gaps above and below it, so a tap's ring on its first or last
            // control isn't cut off (the owner's copy button).
            Column(
                Modifier.weight(1f, fill = false).bleedVertical(PulseRoom).verticalScroll(rememberScrollState()).padding(vertical = PulseRoom),
                verticalArrangement = Arrangement.spacedBy(PrismSpace.m),
                content = content,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PrismSpace.s, Alignment.End),
                verticalAlignment = Alignment.CenterVertically) { actions() }
        }
    }
}

/**
 * Buttons side by side, sharing the width equally (beta55, owner: rows of buttons of different widths wrapped onto
 * extra lines and looked untidy). Give each button `Modifier.weight(1f)`; keep labels short so they fit.
 */
@Composable
fun ButtonRow(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PrismSpace.s), verticalAlignment = Alignment.CenterVertically,
        content = content)
}

/** Small spacer helper for readability in screens. */
@Composable
fun Gap(height: Dp) = Spacer(Modifier.height(height))

// ---------------------------------------------------------------------------------------------
// Range slider (trim / cut)
// ---------------------------------------------------------------------------------------------

/**
 * Two-handle glass slider for a 0..1 range. Drag either handle (the nearer one moves); the selected
 * span is lit. [track] draws behind the span, e.g. a strip of video frames. [invert] lights the outside
 * instead (Cut mode: the lit part is what gets removed).
 */
@Composable
fun GlassRangeSlider(
    start: Float,
    end: Float,
    onChange: (Float, Float) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    invert: Boolean = false,
    track: @Composable () -> Unit = {},
) {
    val shape = RoundedCornerShape(16.dp)
    var dragging by remember { mutableStateOf(0) }
    BoxWithConstraints(
        modifier.fillMaxWidth().height(64.dp)
            .semantics { contentDescription = "$label from ${(start * 100).toInt()}% to ${(end * 100).toInt()}%" }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { at ->
                        val x = (at.x / size.width).coerceIn(0f, 1f)
                        dragging = if (kotlin.math.abs(x - start) <= kotlin.math.abs(x - end)) 1 else 2
                    },
                    onDragEnd = { dragging = 0 },
                    onDragCancel = { dragging = 0 },
                ) { change, _ ->
                    val x = (change.position.x / size.width).coerceIn(0f, 1f)
                    if (dragging == 1) onChange(x.coerceAtMost(end - 0.002f).coerceAtLeast(0f), end)
                    else if (dragging == 2) onChange(start, x.coerceAtLeast(start + 0.002f).coerceAtMost(1f))
                }
            },
    ) {
        val width = maxWidth
        Box(Modifier.fillMaxSize().clip(shape).background(PrismColors.Well)) { track() }
        val lit = Brush.horizontalGradient(listOf(PrismColors.Cyan.copy(alpha = 0.28f), PrismColors.Violet.copy(alpha = 0.28f)))
        val dim = Color(0x99000000)
        if (invert) {
            Box(Modifier.offset(x = width * start).width(width * (end - start)).fillMaxHeight().background(lit)
                .border(2.dp, PrismColors.Fault.copy(alpha = 0.8f)))
        } else {
            Box(Modifier.width(width * start).fillMaxHeight().background(dim, RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)))
            Box(Modifier.offset(x = width * end).width(width * (1 - end)).fillMaxHeight().background(dim, RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)))
            Box(Modifier.offset(x = width * start).width(width * (end - start)).fillMaxHeight().border(2.dp, androidx.compose.ui.graphics.SolidColor(PrismColors.Accent), androidx.compose.ui.graphics.RectangleShape))
        }
        listOf(start, end).forEach { at ->
            Box(Modifier.offset(x = (width * at) - 7.dp).width(14.dp).fillMaxHeight().padding(vertical = 4.dp)
                .background(PrismColors.Surface, RoundedCornerShape(7.dp))
                .border(1.dp, PrismColors.Line, RoundedCornerShape(7.dp)))
        }
    }
}

/** A glass slider for any numeric range, with its value shown beside the label. */
@Composable
fun ValueSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, text: (Float) -> String,
    onChange: (Float) -> Unit, modifier: Modifier = Modifier, step: Float = 0f) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrismText(label, Modifier.weight(1f), style = Prism.type.body)
            PrismText(text(value), style = Prism.type.caption, color = PrismColors.Muted)
        }
        val span = range.endInclusive - range.start
        GlassSlider((value - range.start) / span, { f ->
            var v = range.start + f * span
            if (step > 0f) v = (kotlin.math.round((v - range.start) / step) * step + range.start)
            onChange(v.coerceIn(range.start, range.endInclusive))
        }, label)
    }
}

/** The toggle knob when off: white on light, a light grey on dark. */
@Composable
private fun knobColor() = if (Prism.palette.dark) PrismColors.Silver else PrismColors.Surface


// ---------------------------------------------------------------------------------------------
// Compact menu (beta25)
// ---------------------------------------------------------------------------------------------

/** One line of a [GlassMenu]. */
class MenuItem(@DrawableRes val icon: Int, val label: String, val danger: Boolean = false, val onClick: () -> Unit)

/**
 * A small floating menu (beta25: the owner wanted menus that don't cover the screen). It opens out of its corner,
 * [alignment] of the screen, just above the bottom bar, as a narrow glass card with one row per item. Tapping
 * outside or Back closes it.
 */
@Composable
fun GlassMenu(items: List<MenuItem>, onDismiss: () -> Unit, alignment: Alignment = Alignment.BottomEnd, bottom: Dp = 96.dp) {
    val view = LocalView.current
    val appear = remember { androidx.compose.animation.core.Animatable(0f) }
    // beta89 (owner): it grows out of the button that opened it (where the finger was), else out of its corner.
    val tap = remember { TapOrigin.recent() }
    var card by remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val reduced = rememberReducedMotion()
    LaunchedEffect(Unit) {
        PrismHaptics.pop(view)
        if (reduced) appear.snapTo(1f) else appear.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 520f))
    }
    androidx.compose.ui.window.Popup(
        alignment = alignment,
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true),
    ) {
        val shape = RoundedCornerShape(PrismRadius.card)
        Column(
            Modifier.navigationBarsPadding().padding(end = PrismSpace.l, start = PrismSpace.l, bottom = bottom).widthIn(min = 200.dp, max = 260.dp)
                .screenBounds { card = it }
                .noteTaps()
                .graphicsLayer {
                    val t = appear.value
                    val from = TapOrigin.origin(tap, card)
                    alpha = (t * if (from != null) 1.6f else 1f).coerceIn(0f, 1f)
                    val s = if (from != null) 0.3f + 0.7f * t else 0.7f + 0.3f * t; scaleX = s; scaleY = s
                    transformOrigin = from ?: androidx.compose.ui.graphics.TransformOrigin(if (alignment == Alignment.BottomStart) 0f else 1f, 1f)
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha // beta37: keeps the shadow whole while it fades in
                }
                .shadow(20.dp, shape, clip = false)
                .glass(shape, Prism.glass, solid = true)
                .padding(vertical = PrismSpace.xs),
        ) {
            items.forEachIndexed { i, item ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 46.dp)
                        .graphicsLayer {
                            // Rows follow the card in, one after another.
                            val t = ((appear.value - i * 0.06f) / 0.7f).coerceIn(0f, 1f)
                            alpha = t; translationY = (1f - t) * 8.dp.toPx()
                        }
                        .prismClickable(label = item.label, depth = PrismMotion.PressDepthLarge) { onDismiss(); item.onClick() }
                        .padding(horizontal = PrismSpace.l),
                    horizontalArrangement = Arrangement.spacedBy(PrismSpace.m),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PrismIcon(item.icon, null, size = 19.dp, tint = if (item.danger) PrismColors.Fault else PrismColors.Silver)
                    PrismText(item.label, style = Prism.type.body, color = if (item.danger) PrismColors.Fault else PrismColors.White, maxLines = 1)
                }
            }
        }
    }
}
