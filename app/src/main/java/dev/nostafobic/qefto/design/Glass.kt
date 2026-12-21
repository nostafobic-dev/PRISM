package dev.nostafobic.qefto.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap

/**
 * How a glass surface is rendered.
 *
 * - [Static]: tinted gradient + rim + specular sheen. Cheap, works everywhere.
 * - [Backdrop]: real blur/refraction of the content behind the surface (milestone M1, see ROADMAP).
 */
enum class GlassQuality { Static, Backdrop }

/**
 * Glass appearance. [intensity] follows the iOS-27-style "clear ↔ tinted" slider:
 * 0 = clear (content behind shows most), 1 = tinted (most opaque, best legibility).
 */
@Immutable
data class GlassStyle(
    val intensity: Float = 0.5f,
    val quality: GlassQuality = GlassQuality.Static,
) {
    companion object {
        val Clear = GlassStyle(intensity = 0f)
        val Default = GlassStyle(intensity = 0.5f)
        val Tinted = GlassStyle(intensity = 1f)
    }
}

/**
 * A QEFTO surface on any shape (beta08, N-37): solid, like the cards in the owner's references. [GlassStyle.Tinted]
 * (intensity 1) means a *well* (icon circles, tracks, selected states); anything else is a card. Dark theme adds a
 * hairline so cards don't melt into the background. The name stays `glass` so every screen picks the new look up.
 * rc7 (owner: frosted glass everywhere "isn't a good idea"): rc5's frosted cards, wells and chips are solid again.
 * rc27: a card is [raised] out of the page ([raisedCard]); controls that only borrow the card's colour (chips, icon
 * buttons, fields, the selection and Send bars that float over the list, the QR code's frame, the sides hint over its
 * shade) pass `raised = false` and stay as before: no shadow, nothing showing through.
 * rc28 (owner: "in the default dark mode, the options buttons are less blurry, and on the other theme, they are full
 * blurry that a user can't see the background texture through them. So, make every theme's options buttons like the
 * default dark theme"): a [button] tile (the kinds, Hub's tiles, the albums) is raised the way Dark raises it in every
 * theme, in the theme's own colours: the weave shows through it, quieter, never frosted ([SurfaceKind.Glass]'s cards
 * frost it) or nearly covered ([SurfaceKind.Flat]'s). Other cards keep their theme's kind.
 */
fun Modifier.glass(shape: Shape, style: GlassStyle = GlassStyle.Default, solid: Boolean = false, raised: Boolean = true,
    button: Boolean = false,
    /** The calmer night (N-361): a control drawn as a block ([raised] false: a chip, a select) is the well at night. */
    control: Boolean = false): Modifier = composed {
    val p = LocalPalette.current
    val well = style.intensity >= 0.99f
    val fill = if (well) p.well else p.surface
    // rc11: on a pop-up's glass card ([LocalOnGlass]) a card shows the glass itself (as it showed the sheet's colour
    // before) and a well is a thin film of the ink, so nothing solid sits on the glass.
    if (LocalOnGlass.current && !solid) return@composed if (well) Modifier.clip(shape).background(p.well, shape) else Modifier.clip(shape)
    val card = raised && !well
    // 2.1.0 rc3 list part 7 (N-339): light cards on a dark page are the owner's colour, solid (over the dark page any
    // share of it would mix to a muddy tone), lit like a light theme's card and set on the page with the dark shadow.
    // Controls that only borrow the card's colour are a plain block of it. What's on them takes [OnCard].
    p.cards?.let { cards ->
        if (!well) return@composed if (card) Modifier.raisedCard(shape, cards, 1f, CARD_SHADOW_DARK)
            else Modifier.clip(shape).background(cards.surface, shape)
    }
    // The calmer night plan (the owner after rc14: the night sets' light cards "hurt the eyes in a dark environment"; N-359,
    // N-361): at night every card, tile and control is solid, a step of the page ([nightBlock]), as unslop draws depth on
    // dark: no shadow, no sheen, no weave through it (Dark's cards let it through at [CARD_FILL_DARK] until then).
    if (p.dark) return@composed if (well) Modifier.clip(shape).background(p.well, shape)
        else Modifier.nightBlock(shape, p, if (control && !raised) p.well else p.surface)
    if (button && card && !solid) return@composed Modifier.raisedCard(shape, p, buttonFill(p, LocalLook.current.key))
    when (LocalLook.current.surface) {
        SurfaceKind.Classic -> if (card) Modifier.raisedCard(shape, p, if (solid) 1f else if (p.dark) CARD_FILL_DARK else CARD_FILL_LIGHT)
            else Modifier.clip(shape).background(fill, shape).then(if (p.dark && !well) Modifier.border(1.dp, p.line, shape) else Modifier)
        // beta65: the bold themes' solid colour blocks, edge to edge, no outline. rc27: a card is raised like Light's
        // and Dark's, nearly solid ([CARD_FILL_FLAT]) so the block keeps its colour.
        SurfaceKind.Flat -> if (card) Modifier.raisedCard(shape, p, if (solid) 1f else CARD_FILL_FLAT)
            else Modifier.clip(shape).background(fill, shape)
        // beta65: tinted glass: the backdrop's glow shows through, with a thin light edge that fades downwards. Menus,
        // dialogs and notices ([solid]) stay opaque so their text reads over anything. rc21: the field frosts its
        // texture under a see-through card ([frostedSpot], [FrostedField]), so the texture doesn't show through sharp.
        // rc27: a card also sits on the page with the raised cards' soft shadow.
        SurfaceKind.Glass -> (if (solid) Modifier else Modifier.frostedSpot(shape))
            .then(if (card && !solid) Modifier.glassShadow(shape, CARD_SHADOW_BLUR, CARD_SHADOW_DROP, if (p.dark) CARD_SHADOW_DARK else CARD_SHADOW_LIGHT) else Modifier)
            .clip(shape).background(if (solid) fill else fill.copy(alpha = if (p.dark) 0.62f else 0.68f), shape)
            .border(1.dp, Brush.verticalGradient(listOf(p.ink.copy(alpha = if (p.dark) 0.18f else 0.12f), p.ink.copy(alpha = 0.03f))), shape)
    }
}

/**
 * The calmer night (N-359, N-361): a night card, tile or control: [fill] (a step of the page: [QeftoPalette.surface] for
 * cards, tiles and floating bars, [QeftoPalette.well] for buttons, fields and chips), solid, with a hairline of the words
 * at [NIGHT_HAIRLINE] all round. unslop (references/tokens.md › Depth): "Dark: surface steps plus a hairline".
 */
internal fun Modifier.nightBlock(shape: Shape, p: QeftoPalette, fill: Color): Modifier =
    this.clip(shape).background(fill, shape).border(1.dp, p.ink.copy(alpha = NIGHT_HAIRLINE), shape)

/** The calmer night: a night card's or button's hairline, the words at this share (unslop's `rgba(255,255,255,0.08)`). */
internal const val NIGHT_HAIRLINE = 0.08f

/**
 * rc27 (owner: the cards look cheap over the texture; "they need to seamlessly adopt the bg"): a Light or Dark card is
 * raised out of the page instead of pasted on it. It used to be an opaque slab of one grey with the same grey hairline
 * all round, which hid the page's weave where it lay. Now: the card's tone over the page at [CARD_FILL_DARK] or
 * [CARD_FILL_LIGHT], so the weave carries on through it, quieter (not blurred, so nothing has to follow the card as it
 * scrolls); light from above, a sheen at the top fading by the middle and an edge bright at the top that fades out
 * towards the bottom, where the uniform hairline was; and a soft shadow outside it ([glassShadow]) that sets it on the
 * page. The bold themes' cards ([SurfaceKind.Flat]) are made the same way, nearly solid. [fill] is how much of the card's
 * colour covers the page: 1 for solid cards (menus, dialogs, notices), so their words read over anything.
 */
private fun Modifier.raisedCard(shape: Shape, p: QeftoPalette, fill: Float,
    shadow: Color = if (p.dark) CARD_SHADOW_DARK else CARD_SHADOW_LIGHT): Modifier = this
    .glassShadow(shape, CARD_SHADOW_BLUR, CARD_SHADOW_DROP, shadow)
    .clip(shape)
    .background(p.surface.copy(alpha = fill), shape)
    .drawWithCache {
        val sheen = Brush.verticalGradient(0f to cardSheen(p), 0.5f to Color.Transparent)
        onDrawBehind { drawRect(sheen) }
    }
    .border(1.dp, litEdge(p), shape)

/**
 * rc28: how much of a [glass] button tile's colour covers the page in every theme: Dark's (and Light's) share, or more
 * where a theme's quietest words would read below 4.5:1 over its texture's darkest or lightest grain ([BUTTON_FILL_FLOOR]).
 */
internal fun buttonFill(p: QeftoPalette, look: String = ""): Float =
    maxOf(if (p.dark) CARD_FILL_DARK else CARD_FILL_LIGHT, BUTTON_FILL_FLOOR[look] ?: 0f)

/** rc28: a theme whose muted grey needs more of its card under a button tile to keep 4.5:1 (`Rc28Test`); Gallery's
 * linen needed 87 % until 2.1.0 removed it (N-338). Every theme now reads at Dark's share. */
internal val BUTTON_FILL_FLOOR = emptyMap<String, Float>()

/** rc27: the top of a raised card, catching the light. */
internal fun cardSheen(p: QeftoPalette): Color = if (p.dark) p.ink.copy(alpha = 0.045f) else Color.White.copy(alpha = 0.35f)

/** rc27: a raised card's edge, bright where the light falls and fading out towards the bottom. */
internal fun litEdge(p: QeftoPalette): Brush = if (p.dark)
    Brush.verticalGradient(0f to p.ink.copy(alpha = 0.16f), 0.45f to p.ink.copy(alpha = 0.06f), 1f to p.ink.copy(alpha = 0.025f))
else Brush.verticalGradient(0f to Color.White, 0.5f to p.ink.copy(alpha = 0.03f), 1f to p.ink.copy(alpha = 0.07f))

/** rc27: how much of a raised card's colour covers the page under it; the rest is the page's weave showing through. */
internal const val CARD_FILL_DARK = 0.72f
internal const val CARD_FILL_LIGHT = 0.8f
internal const val CARD_FILL_FLAT = 0.9f
internal val CARD_SHADOW_BLUR = 12.dp
internal val CARD_SHADOW_DROP = 4.dp
internal val CARD_SHADOW_DARK = Color(0x73000000)
internal val CARD_SHADOW_LIGHT = Color(0x14000000)

/**
 * rc11.1 (owner's shot: "the box shaped white border inside the pop up window … fix it where it exists"): a soft shadow
 * drawn only outside [shape], for surfaces you can see through (glass pop-ups, the frosted tab bar, the notice card,
 * the selection and Send bars in glass themes). Android's elevation shadow ([androidx.compose.ui.draw.shadow]) takes
 * any shape as solid and leaves out what it thinks is hidden under it, a square box inset from the corners, so through
 * glass it showed as a darker frame round a lighter box. This one is drawn once, small, at [SHADOW_SCALE] (a shadow is
 * soft anyway), with [blur] of softness, [drop] lower than the shape, nothing inside it, and redrawn only when the
 * shape's size changes.
 */
fun Modifier.glassShadow(shape: Shape, blur: androidx.compose.ui.unit.Dp, drop: androidx.compose.ui.unit.Dp, color: Color,
    /** rc26: how much of it shows, read at draw (a press fading it in), so it never recomposes anything. */
    alpha: (() -> Float)? = null): Modifier = this.drawWithCache {
    val r = blur.toPx(); val dy = drop.toPx()
    val margin = r * 2f + dy
    val key = Shadows.Key(shape, size.width.toInt(), size.height.toInt(), layoutDirection, density, r, dy, color.toArgb())
    // rc30: a press's shadow is made the first time it shows, not with the card.
    var image: ImageBitmap? = if (alpha == null) Shadows.get(key, this) else null
    onDrawBehind {
        val shown = alpha?.invoke()?.coerceIn(0f, 1f) ?: 1f
        if (shown <= 0.004f) return@onDrawBehind
        val made = image ?: Shadows.get(key, this@drawWithCache).also { image = it }
        drawImage(made, dstOffset = androidx.compose.ui.unit.IntOffset(-margin.toInt(), -margin.toInt()),
            dstSize = androidx.compose.ui.unit.IntSize((size.width + margin * 2f).toInt(), (size.height + margin * 2f).toInt()),
            alpha = shown, filterQuality = FilterQuality.Low)
    }
}

/**
 * rc30 (owner: "look for similar lags, stutter across the app"): [glassShadow]'s pictures, kept by what they look like.
 * Since rc27 every raised card made its own the first time it was drawn, a bitmap and a software blur on the UI thread,
 * and a card that lifts when pressed made a second one that shows only while held: a page made a dozen or more in its
 * first frame (as it starts to slide in) and a list one or two per row scrolled into view. Cards of one size (the
 * kinds, rows, albums) now share one picture, made once.
 */
internal object Shadows {
    data class Key(val shape: Shape, val width: Int, val height: Int, val direction: androidx.compose.ui.unit.LayoutDirection,
        val density: Float, val blur: Float, val drop: Float, val color: Int)

    /** About 6 MB: some forty full-width cards' shadows at [SHADOW_SCALE]. */
    private val made = object : android.util.LruCache<Key, ImageBitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: Key, value: ImageBitmap) = value.width * value.height * 4
    }

    /** How many pictures were made (for tests). */
    @Volatile internal var count = 0

    fun get(key: Key, density: androidx.compose.ui.unit.Density): ImageBitmap = made.get(key) ?: make(key, density).also { made.put(key, it) }

    private fun make(key: Key, density: androidx.compose.ui.unit.Density): ImageBitmap {
        count++
        val r = key.blur; val dy = key.drop
        val margin = r * 2f + dy
        val w = ((key.width + margin * 2f) * SHADOW_SCALE).toInt().coerceAtLeast(1)
        val h = ((key.height + margin * 2f) * SHADOW_SCALE).toInt().coerceAtLeast(1)
        val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val size = androidx.compose.ui.geometry.Size(key.width.toFloat(), key.height.toFloat())
        val outline = androidx.compose.ui.graphics.Path().apply { addOutline(key.shape.createOutline(size, key.direction, density)) }
        fun placed(down: Float) = android.graphics.Path(outline.asAndroidPath()).apply {
            transform(android.graphics.Matrix().apply { setTranslate(margin, margin + down); postScale(SHADOW_SCALE, SHADOW_SCALE) })
        }
        android.graphics.Canvas(bitmap).run {
            clipOutPath(placed(0f))
            drawPath(placed(dy), android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                this.color = key.color
                if (r > 0f) maskFilter = android.graphics.BlurMaskFilter(r * SHADOW_SCALE, android.graphics.BlurMaskFilter.Blur.NORMAL)
            })
        }
        return bitmap.asImageBitmap()
    }
}

/** rc11.1: how small [glassShadow] draws its shadow before stretching it out. */
internal const val SHADOW_SCALE = 0.25f

/** Small content-sized label: a short word gets a small box. */
@Composable
fun GlassChip(
    text: String,
    modifier: Modifier = Modifier,
    tint: Color = QeftoColors.Silver,
    leading: (@Composable () -> Unit)? = null,
) {
    // 2.1.0 rc3 list part 7: the chip is the card's colour, so its words take the card's colours.
    val ink = Qefto.palette.onCard(tint)
    Row(
        modifier
            .heightIn(min = 28.dp)
            .glass(RoundedCornerShape(QeftoRadius.chip), Qefto.glass, raised = false, control = true)
            .padding(horizontal = QeftoSpace.m - 2.dp, vertical = QeftoSpace.xs + 1.dp),
        horizontalArrangement = Arrangement.spacedBy(QeftoSpace.xs + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OnCard {
            leading?.invoke()
            QeftoText(text, style = Qefto.type.caption, color = ink, maxLines = 1)
        }
    }
}

/** Tiny status light used inside chips and tiles. */
@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(7.dp).background(color, CircleShape))
}

/**
 * The page behind every screen: the palette's page colour, flat. It used to be an ambient light field, two faint
 * spectrum glows on Dark (blue at the left, rose lower right) painted into a small bitmap; 2.1.0 part 2 (N2, N-326:
 * "remove the glows") took them out, so Light, Dark and the named themes all lie on a still page of one colour and
 * [spectrum] no longer changes it (kept so callers stay as they are).
 */
fun Modifier.qeftoField(@Suppress("UNUSED_PARAMETER") spectrum: Boolean): Modifier = composed {
    val p = LocalPalette.current
    Modifier.drawBehind { drawRect(p.background) }
}
