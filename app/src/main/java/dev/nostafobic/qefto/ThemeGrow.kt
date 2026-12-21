package dev.nostafobic.qefto

import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import dev.nostafobic.qefto.design.QeftoHaptics
import dev.nostafobic.qefto.design.QeftoLook
import kotlin.math.roundToInt

/*
 * 2.1.0 rc3 list part 6 (the owner's item 13 and Q9: "the picked card bounces to the middle of the page and grows into
 * the new theme, like the side change's grow"; "You comes back after the grow"; N-338). Picking a theme in You → Themes
 * that shows now:
 *
 *  1. Lift: a window of its own over everything ([ThemeGrowWindow]) draws the picked card where it was, and You slides
 *     away under it with its own close ([dev.nostafobic.qefto.design.LocalSheetClose]), handing the page back sharp;
 *     the card springs to the middle of the screen, a little past and back ([THEME_GROW_LIFT] times its size).
 *  2. Grow: a picture of the page in the old theme is taken ([themeGrowFrame]), the new theme goes on under it, and the
 *     card opens over the screen as a hole in that picture, the new theme showing live inside it, on the side change's
 *     curve and time ([SIDES_GROW_MS]); the card's face fades as it opens.
 *  3. The app icon is offered over the page, if it would have been. You stays closed (the owner after rc10: "after
 *     changing theme, the "You" section appears again. It shouldn't"; N-338 brought it back where it was scrolled to).
 *
 * Nothing grows with Android's animations off, for a theme of the other half (it doesn't show now: the toast says when
 * it will), or for the theme already on: the theme is just set, as before.
 */

/** What the theme grow needs while it runs; one per frame (AppChrome), handed to You → Themes by [LocalThemeGrow]. */
@Stable
internal class ThemeGrow {
    /** The theme being grown into, while it runs. */
    var look by mutableStateOf<QeftoLook?>(null)
        private set
    /** The picked card on screen, in px. */
    var from by mutableStateOf(Rect.Zero)
        private set
    /** The page in the old theme, outside the opening card (null until it's taken, or if it can't be). */
    var old by mutableStateOf<ImageBitmap?>(null)
        internal set
    /** The frame is drawn through [frame] while this is on, so its picture can be taken ([themeGrowFrame]). */
    internal var recording by mutableStateOf(false)
    internal var frame: GraphicsLayer? = null
    /** The frame's top-left on screen, px. */
    internal var frameAt = Offset.Zero
    private var iconOffer: String? = null
    private var apply: (() -> Unit)? = null
    private var closeYou: () -> Unit = {}

    val running: Boolean get() = look != null

    /** Grows from the card at [from] (screen px) into [look]; [apply] sets it, [closeYou] closes You with its move. */
    fun start(look: QeftoLook, from: Rect, apply: () -> Unit, closeYou: () -> Unit, iconOffer: String?) {
        if (running) return
        this.from = from
        this.apply = apply
        this.closeYou = closeYou
        this.iconOffer = iconOffer
        recording = true
        this.look = look
    }

    internal fun closeYou() = closeYou.invoke()

    /** Sets the theme, once. */
    internal fun applyNow() { apply?.invoke(); apply = null }

    /** The theme's app icon to offer once the grow is done, once. */
    fun takeIconOffer(): String? = iconOffer.also { iconOffer = null }

    internal fun finish() {
        applyNow()
        recording = false
        old = null
        look = null
    }
}

internal val LocalThemeGrow = staticCompositionLocalOf<ThemeGrow?> { null }

/** The frame (everything under You), drawn through a layer while a theme grow wants its picture. */
internal fun Modifier.themeGrowFrame(grow: ThemeGrow): Modifier = composed {
    val frame = rememberGraphicsLayer()
    grow.frame = frame
    val view = LocalView.current
    onGloballyPositioned { c -> grow.frameAt = c.positionInWindow() + screenOrigin(view) }
        .drawWithContent {
            if (grow.recording) {
                frame.record { this@drawWithContent.drawContent() }
                drawLayer(frame)
            } else drawContent()
        }
}

private fun screenOrigin(view: android.view.View): Offset {
    val at = IntArray(2)
    view.getLocationOnScreen(at)
    return Offset(at[0].toFloat(), at[1].toFloat())
}

/** 2.1.0 rc3 list part 6: how much bigger the card is in the middle of the screen than in You. */
internal const val THEME_GROW_LIFT = 1.6f

/**
 * Where the card (and the hole it opens) is on a [screen]: [lift] 0 is the picked card [from], 1 the middle at
 * [THEME_GROW_LIFT] times its size (N-354: its spring no longer carries it past); [open] 0 is there, 1 the whole
 * screen.
 */
internal fun themeGrowRect(from: Rect, screen: Size, lift: Float, open: Float): Rect {
    val w = from.width * THEME_GROW_LIFT
    val h = from.height * THEME_GROW_LIFT
    val middle = Rect(Offset((screen.width - w) / 2f, (screen.height - h) / 2f), Size(w, h))
    val lifted = lerp(from, middle, lift)
    return lerp(lifted, Rect(Offset.Zero, screen), open)
}

/** The card's corner at [open]: the preview's, grown with the card, going square as it fills the screen. */
internal fun themeGrowCorner(from: Rect, rect: Rect, open: Float, preview: Float): Float {
    val scale = if (from.width > 0f) (rect.width / from.width).coerceAtMost(THEME_GROW_LIFT * 1.2f) else 1f
    return preview * scale * (1f - open)
}

/** How much of the card's face shows at [open]: all of it until the card opens, gone by a third of the way. */
internal fun themeGrowFace(open: Float): Float = (1f - open / THEME_GROW_FACE_GONE).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

/** 2.1.0 rc3 list part 6: how far the card has opened when its face has faded. */
internal const val THEME_GROW_FACE_GONE = 0.34f

/** 2.1.0 rc3 list part 6: the longest the picture of the old theme may take (a frame or two on a phone). */
internal const val THEME_GROW_PICTURE_MS = 400L

/** The lift's spring: to the middle (N-354: no longer a little past and back). */
internal val ThemeLiftSpring = spring<Float>(dampingRatio = 1f, stiffness = 300f)

/**
 * The theme grow's window while it runs ([ThemeGrowWindow]), then the new theme's app icon offered over the page, if
 * it would have been. You stays closed (the owner after rc10).
 */
@Composable
internal fun ThemeGrowHost(grow: ThemeGrow) {
    var offer by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    if (grow.running) ThemeGrowWindow(grow) { offer = grow.takeIconOffer() }
    offer?.let { key -> AppIconDialog(key) { offer = null } }
}

/**
 * The theme grow's window over everything (QEFTO's frame and You): runs the lift and the grow, then says it's [done].
 * Drawing: [ThemeGrowScene].
 */
@Composable
internal fun ThemeGrowWindow(grow: ThemeGrow, done: () -> Unit) {
    val look = grow.look ?: return
    val view = LocalView.current
    val lift = remember { Animatable(0f) }
    val open = remember { Animatable(0f) }
    // Should the frame leave mid-grow (the activity goes), the theme is still set.
    DisposableEffect(Unit) { onDispose { grow.applyNow() } }
    Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
        dismissOnBackPress = false, dismissOnClickOutside = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) {
            window?.apply {
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setDimAmount(0f)
                setWindowAnimations(0)
            }
        }
        val here = LocalView.current
        LaunchedEffect(Unit) {
            // The card is on screen over its place in You before You moves.
            withFrameNanos {}; withFrameNanos {}
            grow.closeYou()
            lift.animateTo(1f, ThemeLiftSpring)
            // The page in the old theme, then the new theme under it, a frame after the picture is up.
            // (Without it, or if it takes too long, the new theme comes on at once and the card still opens.)
            grow.old = runCatching { kotlinx.coroutines.withTimeoutOrNull(THEME_GROW_PICTURE_MS) { grow.frame?.toImageBitmap() } }.getOrNull()
            withFrameNanos {}; withFrameNanos {}
            grow.applyNow()
            withFrameNanos {}; withFrameNanos {}
            open.animateTo(1f, tween(SIDES_GROW_MS, easing = SidesGrowEasing))
            QeftoHaptics.land(view)
            done()
            withFrameNanos {}
            grow.finish()
        }
        ThemeGrowScene(look, grow.from, grow.old, grow.frameAt, { lift.value }, { open.value }, origin = { screenOrigin(here) })
    }
}

/**
 * One frame of the theme grow, over a window ([ThemeGrowWindow]; tests draw it alone): the page in the old theme
 * ([old], drawn at [oldAt] on screen) with the card's hole in it once [open] starts, and the card's face, sized and
 * placed by [lift] and [open] (read while laying out and drawing). [origin]: this window's top-left on screen.
 */
@Composable
internal fun ThemeGrowScene(look: QeftoLook, from: Rect, old: ImageBitmap?, oldAt: Offset, lift: () -> Float, open: () -> Float,
    origin: () -> Offset = { Offset.Zero }) {
    val density = LocalDensity.current
    val preview = with(density) { THEME_PREVIEW_CORNER.toPx() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screen = with(density) { Size(maxWidth.toPx(), maxHeight.toPx()) }
        fun card(): Rect = themeGrowRect(from.translate(-origin()), screen, lift(), open())
        // The old theme's page round the opening card (nothing before the card opens: the page itself is there).
        if (old != null) Canvas(Modifier.fillMaxSize()) {
            val o = open()
            val r = card()
            val corner = themeGrowCorner(from, r, o, preview)
            val hole = Path().apply { addRoundRect(RoundRect(r, CornerRadius(corner))) }
            clipPath(hole, ClipOp.Difference) {
                // Whole pixels, so the picture sits exactly on the page it was taken from.
                val at = oldAt - origin()
                drawImage(old, topLeft = Offset(at.x.roundToInt().toFloat(), at.y.roundToInt().toFloat()))
            }
        }
        // The card's face, measured once at its size in the middle and scaled to where the card is.
        val faceW = from.width * THEME_GROW_LIFT
        val faceH = from.height * THEME_GROW_LIFT
        if (faceW > 0f && faceH > 0f) {
            val faceShape = RoundedCornerShape(with(density) { (preview * THEME_GROW_LIFT).toDp() })
            Box(
                Modifier
                    .layout { measurable, _ ->
                        val placeable = measurable.measure(Constraints.fixed(faceW.roundToInt(), faceH.roundToInt()))
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            val r = card()
                            placeable.placeWithLayer((r.center.x - faceW / 2f).roundToInt(), (r.center.y - faceH / 2f).roundToInt()) {
                                val s = minOf(r.width / faceW, r.height / faceH)
                                scaleX = s; scaleY = s
                                alpha = themeGrowFace(open())
                            }
                        }
                    }
                    .clip(faceShape)
                    .background(look.palette.background)
                    .border(1.dp, look.palette.ink.copy(alpha = 0.12f), faceShape),
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) { ThemeFaceMarks(look, maxWidth, maxHeight) }
            }
        }
    }
}
