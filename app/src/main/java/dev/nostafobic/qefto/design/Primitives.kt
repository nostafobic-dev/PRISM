package dev.nostafobic.qefto.design

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.Modifier.Node
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun QeftoText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    textAlign: TextAlign = TextAlign.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    /** rc7: told how the text was laid out (whether it was cut short, for the notice card's arrow). */
    onTextLayout: ((androidx.compose.ui.text.TextLayoutResult) -> Unit)? = null,
    /** rc25 (N-297): a colour read when the text is drawn, over [color]: an animated colour redraws it, nothing recomposes. */
    tint: ColorProducer? = null,
) {
    val resolved = if (color.isSpecified) color else style.color.takeOrElse { LocalContentColor.current }
    // 2.1.1 (N-387): a text with Bangla in it, whatever the language (a file's name too), has its own letters and voice.
    if (hasBangla(text)) {
        BasicText(
            text = remember(text) { spokenBangla(text) },
            modifier = modifier,
            style = style.merge(TextStyle(color = resolved, textAlign = textAlign)).forText(text),
            onTextLayout = onTextLayout,
            maxLines = maxLines,
            overflow = overflow,
            color = tint,
        )
        return
    }
    BasicText(
        text = text,
        modifier = modifier,
        style = style.merge(TextStyle(color = resolved, textAlign = textAlign)),
        onTextLayout = onTextLayout,
        maxLines = maxLines,
        overflow = overflow,
        color = tint,
    )
}

@Composable
fun QeftoIcon(
    @DrawableRes icon: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = LocalContentColor.current,
    /** 2.1.0 part 4 (N8): the selected tab's icon, filled ([PhosphorIcons.filled]). */
    filled: Boolean = false,
) {
    // beta70: the icon style chosen in You → Style (QEFTO's own, or Phosphor's in five weights).
    val style = LocalIconStyle.current
    Image(
        painter = painterResource(if (filled) PhosphorIcons.filled(icon, style) else PhosphorIcons.of(icon, style)),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(tint),
    )
}

/**
 * rc25 (N-297): an icon whose colour is read when it's drawn, so an animated tint (the tab bar's) redraws it each frame
 * instead of recomposing it.
 */
@Composable
fun QeftoIcon(
    @DrawableRes icon: Int,
    contentDescription: String?,
    tint: ColorProducer,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    filled: Boolean = false,
) {
    val style = LocalIconStyle.current
    val painter = painterResource(if (filled) PhosphorIcons.filled(icon, style) else PhosphorIcons.of(icon, style))
    Box(
        modifier
            .size(size)
            .then(if (contentDescription == null) Modifier else Modifier.semantics { this.contentDescription = contentDescription; role = Role.Image })
            .drawBehind { with(painter) { draw(this@drawBehind.size, colorFilter = ColorFilter.tint(tint())) } },
    )
}

/**
 * Default press feedback: a soft white wash instead of Material's ripple, filling the clickable's bounds.
 * QeftoFx (docs/DESIGN.md) layers richer motion on top of this later.
 */
val PressIndication: IndicationNodeFactory = ShapedPressIndication(RectangleShape)

/**
 * The press wash drawn in [shape], for round or rounded surfaces whose clip comes after the clickable: the wash
 * then never shows as a square around a circle button or past a card's corners (seen on the dark theme).
 */
class ShapedPressIndication(private val shape: Shape) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource, shape)
    override fun equals(other: Any?) = other is ShapedPressIndication && other.shape == shape
    override fun hashCode() = shape.hashCode()

    private class PressNode(private val source: InteractionSource, private val shape: Shape) : Node(), DrawModifierNode {
        private var pressed = false

        override fun onAttach() {
            coroutineScope.launch {
                source.interactions.collect { interaction ->
                    val next = when (interaction) {
                        is PressInteraction.Press -> true
                        is PressInteraction.Release, is PressInteraction.Cancel -> false
                        else -> pressed
                    }
                    if (next != pressed) {
                        pressed = next
                        invalidateDraw()
                    }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            if (!pressed) return
            if (shape === RectangleShape) drawRect(Wash)
            else drawOutline(shape.createOutline(size, layoutDirection, this), Wash)
        }
    }

    private companion object {
        val Wash = Color.White.copy(alpha = 0.08f)
    }
}
