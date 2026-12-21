package dev.nostafobic.qefto.design

import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.launch

/**
 * rc5 (owner's item 7: "I didn't like these type of pop ups … Can you make it like a slide? With a frosted glass bg
 * effect"; chose "all of them", and in the landscape player "right side panel"): every pop-up is a sheet in its own
 * window. It rises from the bottom as a floating card with a handle (rc7, owner: no frosted glass but the notification's:
 * the card is solid and the app behind is only shaded, not blurred); drag it down by its top, or pull the content down
 * from its top, and let go past a quarter (or flick) to close it; a tap outside or Back closes it too. In a landscape
 * window it slides in from the right instead: full height, about 40 % of the width, and drags away to the right.
 *
 * rc11 (owner: "instead of theme preset background, use a blur background there, with increased blur effect. Make the
 * same change for all pop up windows … Keep the button colour, when they are selected"; answers in N-272: pop-ups
 * float, light glass in light themes): a card floating [SHEET_GAP] from the screen's edges, every corner round
 * ([SHEET_RADIUS]); Android blurs the app behind the window ([SHEET_BLUR], growing as the card comes up) where the
 * phone allows it ([sheetBlur]); the app is shaded outside the card only, and the card is glass over the blur
 * ([sheetGlass]) with the words in the theme's ink, its quieter greys raised to read on glass ([glassPalette]); chips,
 * fields and wells on it are see-through ([LocalOnGlass]). Without the blur (battery saver, some phones, Android 11)
 * the card is the theme's surface, nearly solid, over the shade.
 *
 * [title] null leaves the heading out (menus). [actions] sit in a row at the bottom, at its end.
 *
 * rc16: [sectioned] for a pop-up made of section cards ([SectionCard]): the cards come closer to its edges
 * ([SHEET_SECTIONED_SIDE]), since each has its own padding; the title stays where every pop-up's is.
 *
 * 2.1.0 rc3 list, part 4 (owner's item 2, recordings 12-18-09 and 12-20-03; N-336): QEFTO blurs what's under a
 * pop-up itself ([OwnBlur]), all the time, instead of asking Android to blur behind the window: Android's blur was gone
 * for good once QEFTO had been left and come back to, flashed off and on round another app opened over QEFTO (a folder
 * picker), and cut off at once when a pop-up over another one closed (You popped in sharp). What's blurred is the page,
 * or the pop-up under this one ([SheetStack]: About over You blurs You, which keeps the page blurred), as far as the
 * card has come up, so closing hands the sharp picture back smoothly. Its content scrolls with soft edges ([softEdges],
 * item 4).
 */
@Composable
fun QeftoSheet(
    onDismiss: () -> Unit,
    title: String?,
    modifier: Modifier = Modifier,
    actions: (@Composable () -> Unit)? = null,
    sectioned: Boolean = false,
    /** 2.1.0 rc3 list part 6: where its content is scrolled, for a pop-up that comes back where it was (You after a theme grow). */
    scroll: androidx.compose.foundation.ScrollState? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dismiss by rememberUpdatedState(onDismiss)
    // rc11: the app's own window, whose brightness behind the card is checked ([behindLight]).
    val host = LocalView.current
    val shown = remember { Animatable(0f) }
    var pull by remember { mutableFloatStateOf(0f) }
    var extent by remember { mutableFloatStateOf(0f) }
    val closing = remember { booleanArrayOf(false) }
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()
    fun close() {
        if (closing[0]) return
        closing[0] = true
        scope.launch {
            if (!reduced) shown.animateTo(0f, tween(200, easing = FastOutLinearInEasing))
            dismiss()
        }
    }
    // rc28: no pop-up window over the app lock's cover; it comes back once QEFTO is unlocked.
    if (LocalCovered.current) return
    Dialog(onDismissRequest = { close() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) { window?.let { sheetWindow(it) } }
        val view = LocalView.current
        // rc11: the app behind blurred, as far as the card has come up. Part 4 (item 2, N-336): QEFTO blurs it itself
        // ([OwnBlur]), the page or the pop-up under this one ([SheetStack]); nothing waits on Android to redraw a blur.
        val blurred = sheetBlur(window)
        val under = SheetStack.under(host, view)
        androidx.compose.runtime.DisposableEffect(view) {
            SheetStack.opened(view, host)
            onDispose { SheetStack.closed(view) }
        }
        // Closed by a button (its window goes at once) or left for another pop-up under it: its blur eases away.
        androidx.compose.runtime.DisposableEffect(under) { onDispose { OwnBlur.release(under, view) } }
        LaunchedEffect(under, blurred) {
            if (!blurred) return@LaunchedEffect
            val full = with(view.resources.displayMetrics) { SHEET_BLUR.value * density }
            var last = -1
            snapshotFlow { (full * shown.value.coerceIn(0f, 1f) * (1f - pull / extent.coerceAtLeast(1f)).coerceIn(0f, 1f)).toInt() }.collect { r ->
                if (kotlin.math.abs(r - last) >= 2 || r == 0) { last = r; OwnBlur.set(under, view, r) }
            }
        }
        LaunchedEffect(Unit) {
            if (reduced) shown.snapTo(1f) else shown.animateTo(1f, fineSpring(dampingRatio = 1f, stiffness = 360f))
        }
        val density = LocalDensity.current
        val flick = with(density) { 1_200.dp.toPx() }
        suspend fun settle(velocity: Float) {
            if (pull > extent * 0.25f || velocity > flick) { QeftoHaptics.tick(view); close() }
            else animate(pull, 0f, animationSpec = spring(dampingRatio = 1f, stiffness = 500f)) { v, _ -> pull = v }
        }
        // Pulling the content down from its top moves the sheet; pushing it back up first returns the sheet.
        val pulling = remember {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (available.y < 0f && pull > 0f) { val used = maxOf(available.y, -pull); pull += used; return Offset(0f, used) }
                    return Offset.Zero
                }
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (available.y > 0f && source == NestedScrollSource.UserInput) { pull += available.y; return Offset(0f, available.y) }
                    return Offset.Zero
                }
                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (pull <= 0f) return Velocity.Zero
                    settle(available.y)
                    return available
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = maxWidth > maxHeight
            val gap = with(density) { SHEET_GAP.toPx() * 2 }
            // 2.1.0 rc3 list part 7 (N-339): a pop-up is a card: in a theme whose cards are light on a dark page it is the
            // card's colour with the card's words ([OnCard]), its shade outside still the dark page's.
            val page = Qefto.palette
            val palette = page.card
            // rc11: where the card is laid out (before it slides), so the shade leaves it out wherever it is.
            val card = remember { arrayOf(androidx.compose.ui.geometry.Rect.Zero) }
            fun away() = (1f - shown.value) * (extent + gap) + pull
            // The shade behind. rc11: outside the card only, so the card's glass shows the blur unshaded.
            val shade = when {
                !blurred -> SHEET_SHADE
                page.dark -> SHEET_SHADE_DARK
                else -> SHEET_SHADE_LIGHT
            }
            Box(Modifier.fillMaxSize()
                .graphicsLayer { alpha = (shown.value * (1f - pull / extent.coerceAtLeast(1f))).coerceIn(0f, 1f) }
                .drawBehind {
                    val box = card[0].let { if (side) it.translate(away(), 0f) else it.translate(0f, away()) }
                    val hole = Path().apply {
                        addRoundRect(androidx.compose.ui.geometry.RoundRect(box, androidx.compose.ui.geometry.CornerRadius(SHEET_RADIUS.toPx())))
                    }
                    clipPath(hole, androidx.compose.ui.graphics.ClipOp.Difference) { drawRect(Color.Black.copy(alpha = shade)) }
                }
                .pointerInput(Unit) { detectTapGestures { close() } })
            val shape = RoundedCornerShape(SHEET_RADIUS)
            // rc11: how dark the glass must be under a dark theme's white words, band by band from the card's top, from how
            // bright the app is behind each band.
            val wanted = if (blurred && palette.dark) behindLight(host, card) else NO_FILM
            val films = List(SHEET_BANDS) { i ->
                androidx.compose.animation.core.animateFloatAsState(wanted[i], androidx.compose.animation.core.tween(240), label = "Sheet film")
            }
            val handleInk = palette.ink.copy(alpha = if (blurred) 0.32f else 0.18f)
            val drag = rememberDraggableState { d -> pull = (pull + d).coerceAtLeast(0f) }
            val handle = Modifier.draggable(drag, if (side) Orientation.Horizontal else Orientation.Vertical, onDragStopped = { v -> settle(v) })
            Column(
                (if (side) Modifier.align(Alignment.CenterEnd).fillMaxHeight().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.statusBars))
                    .padding(SHEET_GAP).width((maxWidth * 0.4f).coerceIn(320.dp, 480.dp))
                else Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(SHEET_GAP).widthIn(max = 560.dp).fillMaxWidth())
                    .then(modifier)
                    .onSizeChanged { extent = (if (side) it.width else it.height).toFloat() }
                    .onPlaced { card[0] = it.boundsInRoot() }
                    .graphicsLayer {
                        val away = away()
                        if (side) translationX = away else translationY = away
                    }
                    .then(if (side) handle else Modifier)
                    .nestedScroll(pulling)
                    // rc11.1 (owner's shot): Android's elevation shadow showed as a box inside the glass; glass gets one outside it only.
                    .then(if (blurred) Modifier.glassShadow(shape, 22.dp, 8.dp, Color(0x38000000))
                        else Modifier.shadow(28.dp, shape, clip = false, ambientColor = Color(0x33000000), spotColor = Color(0x44000000)))
                    .sheetGlass(shape, blurred, palette, { i -> films[i].value }, Qefto.glass, tinted = page.cards != null)
                    // rc18 (N-286): a faint copy of the theme's texture on the glass.
                    .faintTexture(shape)
                    .then(if (side) Modifier.drawWithContent {
                        drawContent()
                        val w = 5.dp.toPx(); val h = 36.dp.toPx()
                        drawRoundRect(handleInk, Offset(QeftoSpace.s.toPx() - w / 2, (size.height - h) / 2), androidx.compose.ui.geometry.Size(w, h),
                            androidx.compose.ui.geometry.CornerRadius(w / 2))
                    } else Modifier)
                    .semantics { if (title != null) paneTitle = title }
                    .padding(start = if (sectioned) SHEET_SECTIONED_SIDE else QeftoSpace.xl, end = if (sectioned) SHEET_SECTIONED_SIDE else QeftoSpace.xl,
                        bottom = QeftoSpace.l),
                verticalArrangement = Arrangement.spacedBy(QeftoSpace.m),
            ) {
                // rc11: on the glass, the theme's quieter greys are raised so they read over whatever is blurred behind.
                OnCard { CompositionLocalProvider(LocalPalette provides if (blurred) glassPalette(palette) else palette, LocalOnGlass provides true) {
                // The handle and the title: drag here to close.
                Column(Modifier.fillMaxWidth().then(if (side) Modifier else handle).padding(top = QeftoSpace.s), verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
                    // In landscape the handle stands on its left edge instead (it drags away to the right).
                    if (!side) Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 5.dp).background(handleInk, RoundedCornerShape(50)))
                    else androidx.compose.foundation.layout.Spacer(Modifier.size(1.dp, QeftoSpace.s))
                    if (title != null) QeftoText(title, style = Qefto.type.title, modifier = Modifier
                        .padding(start = if (sectioned) QeftoSpace.xl - SHEET_SECTIONED_SIDE else 0.dp).semantics { heading() })
                }
                // beta53: the scroll area reaches into the gaps above and below it, so a tap's ring on its first or last
                // control isn't cut off. rc3: the page's insets for the pull mark don't apply in a sheet. Part 4 (item 4):
                // it goes soft at its top and bottom while there's more to scroll, instead of being cut by a line.
                // 2.1.0 rc3 list part 6: what's in it can close it with its own move ([LocalSheetClose]).
                CompositionLocalProvider(LocalPullInset provides 0.dp, LocalPullBottomInset provides 0.dp, LocalSheetClose provides { close() }) {
                    val scroll = scroll ?: rememberScrollState()
                    Column(
                        Modifier.weight(1f, fill = false).bleedVertical(PulseRoom).softEdges(scroll).verticalScroll(scroll).padding(vertical = PulseRoom),
                        verticalArrangement = Arrangement.spacedBy(QeftoSpace.m),
                        content = content,
                    )
                }
                if (actions != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically) { actions() }
                } }
            }
        }
    }
}

/**
 * 2.1.0 rc3 list part 6: closes the [QeftoSheet] this is read in with its own move (it slides away and hands the page
 * back sharp, as a pull down does), then calls its onDismiss. Null outside a pop-up.
 */
val LocalSheetClose = staticCompositionLocalOf<(() -> Unit)?> { null }

/** rc11: true on a pop-up's glass card, where chips, fields, wells and cards are see-through ([glass], [GlassChoiceChip]). */
val LocalOnGlass = staticCompositionLocalOf { false }

/**
 * rc28: QEFTO is covered by the app lock. A pop-up is a window of its own, above the lock cover, so [QeftoSheet] (and
 * the QR scanner) leave theirs out while this is true and show it again, as it was, once QEFTO is unlocked.
 */
val LocalCovered = compositionLocalOf { false }

/** rc16: how far a [QeftoSheet]'s section cards stand from its edges (other pop-ups keep [QeftoSpace.xl]). */
internal val SHEET_SECTIONED_SIDE = QeftoSpace.m
/** rc11: the floating card's corners and its gap from the screen's edges (and above the navigation bar). */
internal val SHEET_RADIUS = 28.dp
internal val SHEET_GAP = 16.dp
/** rc11: how far Android blurs the app behind a pop-up (rc5's was 64 px, about 21 dp). */
internal val SHEET_BLUR = 48.dp
/** rc11: the shade over the blurred app outside the card, in dark and light themes. */
internal const val SHEET_SHADE_DARK = 0.5f
internal const val SHEET_SHADE_LIGHT = 0.3f
/**
 * rc11, measured on the owner's example (dark: the page outside about half as bright as inside, which keeps its hue):
 * white over the blur inside a dark theme's card, and a light theme's card. The light card's dark words read over
 * anything; the dark card's white ones get a black film under the white when the app behind is bright ([behindLight]).
 */
internal const val SHEET_VEIL_DARK = 0.12f
internal const val SHEET_VEIL_LIGHT = 0.66f
/** 2.1.0 rc3 list part 7: a light-card theme's pop-up glass: its card colour over the blur, enough for its dark words. */
internal const val SHEET_VEIL_CARDS = 0.86f
/** rc11: the dark card's film: at least this, and at most [SHEET_FILM_MAX]; [SHEET_FILM_UNKNOWN] when the app can't be read. */
internal const val SHEET_FILM_MIN = 0.18f
internal const val SHEET_FILM_MAX = 0.78f
internal const val SHEET_FILM_UNKNOWN = 0.45f
/** rc11: the brightest the dark card's glass may get (sRGB 0–255): white words read at about 6:1 on it, its greys at 4.5:1. */
internal const val SHEET_GLASS_MAX = 96f

/**
 * rc11: the pop-up card's glass: over Android's blur, a dark theme's card is a film of black (band [i] from the top as
 * thick as [film] of i, blended between bands) under [SHEET_VEIL_DARK] white, a light theme's [SHEET_VEIL_LIGHT]
 * white; then a hairline of light round the edge, brighter at the top. Without the blur, the theme's surface, solid as
 * before.
 */
internal fun Modifier.sheetGlass(shape: Shape, blurred: Boolean, p: QeftoPalette, film: (Int) -> Float, style: GlassStyle,
    /** 2.1.0 rc3 list part 7: [p] is a light card's on a dark page: the glass is the card's colour, not white. */
    tinted: Boolean = false): Modifier =
    if (!blurred) this.glass(shape, style, solid = true, raised = false) else this.drawWithCache {
        val outline = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
        val rim = Brush.verticalGradient(if (p.dark) listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.08f))
            else listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.45f)))
        val line = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx() * 2f)
        onDrawBehind {
            if (p.dark) {
                drawPath(outline, Brush.verticalGradient(*Array(SHEET_BANDS) { i -> (i + 0.5f) / SHEET_BANDS to Color.Black.copy(alpha = film(i)) },
                    startY = 0f, endY = size.height))
                drawPath(outline, Color.White.copy(alpha = SHEET_VEIL_DARK))
            } else drawPath(outline, if (tinted) p.surface.copy(alpha = SHEET_VEIL_CARDS) else Color.White.copy(alpha = SHEET_VEIL_LIGHT))
            clipPath(outline) { drawPath(outline, rim, style = line) }
        }
    }

/**
 * rc11: the theme's palette on the glass card: its quieter greys (secondary, muted, faint) and lines become the ink at
 * set strengths, and wells a thin film of it, so they read over whatever the blur shows.
 */
internal fun glassPalette(p: QeftoPalette): QeftoPalette = p.copy(
    secondary = p.ink.copy(alpha = if (p.dark) 0.9f else 0.82f),
    muted = p.ink.copy(alpha = if (p.dark) 0.8f else 0.7f),
    faint = p.ink.copy(alpha = if (p.dark) 0.5f else 0.42f),
    line = p.ink.copy(alpha = if (p.dark) 0.2f else 0.14f),
    well = p.ink.copy(alpha = if (p.dark) 0.12f else 0.07f),
)

/**
 * rc11: whether what's under this pop-up is blurred: Android 12+ (the first with render effects), a phone not low on
 * RAM, and Android's own switch for blurs on (off in battery saver, or where the phone turns blurs off). Part 4: read
 * once as the pop-up opens, so it never changes while it's open (rc11 followed Android's changes, and QEFTO blurs it
 * itself now, so a change while QEFTO is away has nothing to undo). 2.1.0 (N-341): and the effects not at Basic.
 */
@Composable
private fun sheetBlur(window: Window?): Boolean {
    if (SheetBlurForTests.off) return false
    if (SheetBlurForTests.on) return true
    val context = androidx.compose.ui.platform.LocalContext.current
    // 2.1.0 (N-341): not at Basic effects, where nothing blurs live.
    val live = LocalEffects.current.liveBlur
    return remember(window) {
        live && window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && liveBlurSupported(context) && window.windowManager.isCrossWindowBlurEnabled
    }
}

/** Tests: draw the pop-up's glass as if what's under it were blurred ([on]), or as if it can't be ([off]). */
internal object SheetBlurForTests { @Volatile var on = false; @Volatile var off = false }

/**
 * Part 4 (N-336): the pop-ups open over each activity, oldest first, so a new one knows what's under it: the newest one
 * opened before it over the same activity, or else the page ([host], the view it was opened from).
 */
internal object SheetStack {
    private class Open(val view: android.view.View, val activity: android.app.Activity?)
    private val open = androidx.compose.runtime.mutableStateListOf<Open>()

    fun opened(view: android.view.View, host: android.view.View) { if (open.none { it.view === view }) open += Open(view, activityOf(host)) }
    fun closed(view: android.view.View) { open.removeAll { it.view === view } }

    /** 2.1.0 (owner after rc13): whether a pop-up is open now (tips wait for it to close). */
    val showing: Boolean get() = open.isNotEmpty()

    /** What the pop-up drawn in [me] blurs: the newest pop-up below it over [host]'s activity, or [host]. */
    fun under(host: android.view.View, me: android.view.View): android.view.View {
        val activity = activityOf(host)
        val mine = open.indexOfFirst { it.view === me }
        val below = if (mine >= 0) open.subList(0, mine) else open
        return below.lastOrNull { it.activity === activity }?.view ?: host
    }

    private fun activityOf(view: android.view.View): android.app.Activity? =
        generateSequence(view.context) { (it as? android.content.ContextWrapper)?.baseContext }.filterIsInstance<android.app.Activity>().firstOrNull()
}

/**
 * Part 4 (N-336): QEFTO's own blur of a view under a pop-up (the page's, or a pop-up's below another), set by each
 * pop-up over it ([set] with its radius in px, 0 to take its part away); the view is blurred by the largest. A render
 * effect on the view, so it stays on whatever happens to QEFTO's window (it's left for another app and comes back, a
 * picker opens over it).
 */
internal object OwnBlur {
    private val radii = java.util.WeakHashMap<android.view.View, HashMap<Any, Int>>()

    fun set(view: android.view.View, by: Any, radius: Int) {
        val parts = radii.getOrPut(view) { HashMap() }
        val before = parts.values.maxOrNull() ?: 0
        if (radius > 0) parts[by] = radius else parts.remove(by)
        val now = parts.values.maxOrNull() ?: 0
        if (parts.isEmpty()) radii.remove(view)
        if (now == before || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        view.setRenderEffect(if (now <= 0) null else
            android.graphics.RenderEffect.createBlurEffect(now.toFloat(), now.toFloat(), android.graphics.Shader.TileMode.CLAMP))
    }

    /**
     * [by]'s part of [view]'s blur eased away over [SHEET_HAND_BACK_MS] (Android's animation speed applies), for a pop-up
     * gone without its closing move (a button closed it): the page or the pop-up under it comes back into focus.
     */
    fun release(view: android.view.View, by: Any) {
        val from = radii[view]?.get(by) ?: return
        if (from <= 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) { set(view, by, 0); return }
        android.animation.ValueAnimator.ofInt(from, 0).apply {
            duration = SHEET_HAND_BACK_MS
            interpolator = android.view.animation.PathInterpolator(0.4f, 0f, 1f, 1f)
            addUpdateListener { set(view, by, it.animatedValue as Int) }
            start()
        }
    }

    /** How far [view] is blurred now, in px (tests). */
    fun radius(view: android.view.View): Int = radii[view]?.values?.maxOrNull() ?: 0
}

/**
 * rc11: how thick the dark card's black film must be over what's behind it, in [SHEET_BANDS] bands from its top: the
 * app's window under the [card] is read small (each pixel about 10 dp), averaged over about the blur's reach, and each
 * band's brightest patch decides its film, so the glass stays at most [SHEET_GLASS_MAX] there (white words at about
 * 6:1) while bands over a dark part keep the owner's example's lighter glass. Read again every [SHEET_LOOK_MS] while
 * open (a video changes); [SHEET_FILM_UNKNOWN] where it can't be read (a secure screen).
 */
@Composable
private fun behindLight(host: android.view.View, card: Array<androidx.compose.ui.geometry.Rect>): FloatArray {
    var film by remember { androidx.compose.runtime.mutableStateOf(FloatArray(SHEET_BANDS) { SHEET_FILM_UNKNOWN }) }
    LaunchedEffect(host) {
        val activity = generateSequence(host.context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>().firstOrNull() ?: return@LaunchedEffect
        while (true) {
            val box = card[0]
            if (box.width > 1f && box.height > 1f) {
                val area = android.graphics.Rect(box.left.toInt(), box.top.toInt(), box.right.toInt(), box.bottom.toInt())
                val step = 10f * host.resources.displayMetrics.density
                val w = (area.width() / step).toInt().coerceIn(4, 64); val h = (area.height() / step).toInt().coerceIn(4, 96)
                val small = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
                val result = kotlinx.coroutines.suspendCancellableCoroutine<Int> { done ->
                    runCatching {
                        android.view.PixelCopy.request(activity.window, area, small, { done.resumeWith(Result.success(it)) },
                            android.os.Handler(android.os.Looper.getMainLooper()))
                    }.onFailure { done.resumeWith(Result.success(-1)) }
                }
                film = if (result == android.view.PixelCopy.SUCCESS)
                    brightestBands(small, (SHEET_BLUR.value / 10f).toInt().coerceAtLeast(1), SHEET_BANDS).map(::filmFor).toFloatArray()
                    else FloatArray(SHEET_BANDS) { SHEET_FILM_UNKNOWN }
                small.recycle()
            }
            kotlinx.coroutines.delay(SHEET_LOOK_MS)
        }
    }
    return film
}

internal const val SHEET_LOOK_MS = 1_500L

/** Part 4: how long the blur under a pop-up takes to ease away when the pop-up is gone without its closing move. */
internal const val SHEET_HAND_BACK_MS = 200L

/** rc11: how many bands, top to bottom, the dark card's film is worked out for. */
internal const val SHEET_BANDS = 8
private val NO_FILM = FloatArray(SHEET_BANDS)

/**
 * The brightest patch of [b] (sRGB 0–255) in each of [bands] bands from its top, each pixel averaged with those up to
 * [reach] away, as the blur mixes them.
 */
internal fun brightestBands(b: android.graphics.Bitmap, reach: Int, bands: Int): FloatArray {
    val w = b.width; val h = b.height
    val lum = FloatArray(w * h)
    for (y in 0 until h) for (x in 0 until w) {
        val c = b.getPixel(x, y)
        lum[y * w + x] = 0.2126f * ((c shr 16) and 255) + 0.7152f * ((c shr 8) and 255) + 0.0722f * (c and 255)
    }
    val top = FloatArray(bands)
    for (y in 0 until h) for (x in 0 until w) {
        var sum = 0f; var n = 0
        for (dy in -reach..reach) for (dx in -reach..reach) {
            val xx = x + dx; val yy = y + dy
            if (xx in 0 until w && yy in 0 until h) { sum += lum[yy * w + xx]; n++ }
        }
        val band = (y * bands / h).coerceIn(0, bands - 1)
        top[band] = maxOf(top[band], sum / n)
    }
    return top
}

/** The dark card's black film over a patch of brightness [bright] (sRGB 0–255) that keeps its glass at [SHEET_GLASS_MAX]. */
internal fun filmFor(bright: Float): Float {
    val room = SHEET_GLASS_MAX - 255f * SHEET_VEIL_DARK
    val keep = if (bright <= 1f) 1f else room / (bright * (1f - SHEET_VEIL_DARK))
    return (1f - keep).coerceIn(SHEET_FILM_MIN, SHEET_FILM_MAX)
}

/** How dark the shade behind a sheet is (rc7: nothing behind is blurred any more, so a little deeper than rc5's; rc11: where Android can't blur it). */
internal const val SHEET_SHADE = 0.42f

/** The sheet's window: no dim of its own (the sheet draws its shade, and QEFTO blurs what's under it: [OwnBlur]). */
private fun sheetWindow(window: Window) {
    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    window.setDimAmount(0f)
}
