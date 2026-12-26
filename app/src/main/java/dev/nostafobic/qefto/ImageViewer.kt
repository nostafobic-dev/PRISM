package dev.nostafobic.qefto

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.nostafobic.qefto.design.buttonClickable
import dev.nostafobic.qefto.design.ButtonKind
import dev.nostafobic.qefto.design.GlassButton
import dev.nostafobic.qefto.design.GlassDialog
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.PagePlace
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoHaptics
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoSpinner
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.qeftoClickable
import androidx.compose.foundation.clickable
import dev.nostafobic.qefto.design.rememberReducedMotion
import dev.nostafobic.qefto.design.timeText
import dev.nostafobic.qefto.design.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * One picture in the viewer (beta26): how to load it (at most [maxPx] on its longer side) and what can be done with it.
 * A null action isn't offered.
 */
internal class ViewerItem(
    val key: String,
    val name: String,
    val date: Long,
    val load: suspend (maxPx: Int) -> Bitmap?,
    val share: (() -> Unit)? = null,
    val openElsewhere: (() -> Unit)? = null,
    val save: (() -> Unit)? = null,
    /** Deletes it; returns whether it worked, null when it was stopped. */
    val delete: (suspend () -> Boolean?)? = null,
    /** 2.2.1: the small picture its tile shows. It's opened with that, at once, and [load]'s takes its place. */
    val preview: (suspend () -> Bitmap?)? = null,
)

/** What the viewer shows, where it opened from, and where each picture sits in the page behind it. */
@Stable
internal class ImageViewerState {
    var items by mutableStateOf<List<ViewerItem>>(emptyList())
        private set
    var start by mutableIntStateOf(0)
        private set
    var open by mutableStateOf(false)
    var session by mutableIntStateOf(0)
        private set
    /** The page behind tells where picture [key] is on screen, if it can (to grow out of it and back into it). */
    var boundsOf: (String) -> Rect? = { null }
        private set
    /** 375 (N-381): the page it opened from; a closing picture goes with it when that page leaves. */
    internal var page: PagePlace? = null
        private set
    /** Runs after a picture was deleted here, so the page behind can refresh. */
    var deleted: (String) -> Unit = {}
        private set
    /**
     * 2.0.1 part 5 (item 21, owner: "make QEFTO's animation exactly like" the gallery's): the picture on screen, from
     * the moment it's drawn until it has landed back in its tile. The grid leaves that tile empty meanwhile (an empty
     * block in the page's background) and keeps it in view ([ViewerFollow] in MediaGrid.kt).
     */
    var showing by mutableStateOf<String?>(null)
        internal set

    fun show(items: List<ViewerItem>, start: Int, boundsOf: (String) -> Rect?, page: PagePlace? = null, deleted: (String) -> Unit = {}) {
        if (items.isEmpty()) return
        this.items = items; this.start = start.coerceIn(0, items.lastIndex); this.boundsOf = boundsOf; this.page = page; this.deleted = deleted
        session++
        open = true
    }

    internal fun drop(key: String) {
        items = items.filter { it.key != key }
        deleted(key)
        if (items.isEmpty()) open = false
    }
}

internal val LocalImageViewer = staticCompositionLocalOf<ImageViewerState?> { null }

/** The viewer opened from anywhere inside QeftoApp. */
@Composable
internal fun rememberImageViewer(): ImageViewerState = LocalImageViewer.current ?: remember { ImageViewerState() }

/** Decodes a picture with its EXIF turn applied, no larger than [maxPx] on its longer side. */
internal fun decodePicture(file: File, maxPx: Int): Bitmap? = runCatching {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
        val w = info.size.width; val h = info.size.height
        val scale = min(1f, maxPx.toFloat() / max(w, h))
        if (scale < 1f) decoder.setTargetSize(max(1, (w * scale).toInt()), max(1, (h * scale).toInt()))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
}.getOrNull()

/** The rectangle [aspect] fills when it covers [box] (the grid's centre crop). */
private fun cover(box: Rect, aspect: Float): Rect {
    val w: Float; val h: Float
    if (box.width / box.height > aspect) { w = box.width; h = box.width / aspect } else { h = box.height; w = box.height * aspect }
    return Rect(box.center.x - w / 2f, box.center.y - h / 2f, box.center.x + w / 2f, box.center.y + h / 2f)
}

private fun lerpRect(a: Rect, b: Rect, t: Float) = Rect(lerp(a.left, b.left, t), lerp(a.top, b.top, t), lerp(a.right, b.right, t), lerp(a.bottom, b.bottom, t))

/**
 * QEFTO's own picture viewer (beta26, owner: like Google Photos, so nobody leaves QEFTO to see a photo). Black, full
 * screen; the picture grows out of its tile (same crop, corners easing out) and goes back into it when closed. Swipe
 * sideways between pictures; pinch or double-tap to zoom, drag to look around while zoomed; swipe down to close. A tap
 * shows or hides the bars: back, the date and name above; Share, Open in another app and Delete (or Save) below.
 */
@Composable
internal fun ImageViewer(state: ImageViewerState) {
    val appear = remember { Animatable(0f) }
    val drop = remember { Animatable(0f) }
    val reduced = rememberReducedMotion()
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var chrome by remember { mutableStateOf(true) }
    var zoomedPage by remember { mutableIntStateOf(-1) }
    var closingTo by remember { mutableStateOf<Rect?>(null) }
    // 375 (N-381, the owner's recording: Back twice, quickly, and the photo stayed a moment on the page that came): the
    // picture is drawn over the whole app, so when its page leaves while it closes, it goes with that page ([away]).
    var closedAt by remember { mutableStateOf<Offset?>(null) }
    var pageGone by remember { mutableStateOf(false) }
    /** How far the page has gone since Back; null once there's no page left to land in. */
    fun away(): Offset? {
        val was = closedAt
        if (state.open || was == null) return Offset.Zero
        val page = state.page ?: return Offset.Zero
        return if (page.shown() > 0f) page.corner()?.minus(was) else null
    }
    /** How much of the page is still here (1: it isn't leaving), for the black and the bars. */
    fun staying(width: Float): Float = away()?.let { (1f - abs(it.x) / width.coerceAtLeast(1f)).coerceIn(0f, 1f) } ?: 0f
    var asking by remember { mutableStateOf<ViewerItem?>(null) }
    val loaded = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    // 2.2.1: the ones that are whole (or can't be had): the pictures beside the one on screen are fetched only then, so a
    // photo from the cloud has the connection to itself.
    val whole = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    val toast = dev.nostafobic.qefto.design.LocalToast.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(state.open, state.session) {
        if (state.open) {
            // 2.2.1: opened from a search, the keyboard stood over the lower half of the picture.
            focus.clearFocus(); keyboard?.hide()
            // After rc10: a page zoomed when the last opening closed (Back closes while zoomed) no longer stops the swipe.
            chrome = true; drop.snapTo(0f); closingTo = null; closedAt = null; pageGone = false; zoomedPage = -1
            appear.snapTo(0f)
            // Grow once the first picture is decoded (a large photo can take a moment), so it never pops in afterwards.
            val first = state.items.getOrNull(state.start)?.key
            kotlinx.coroutines.withTimeoutOrNull(450) { androidx.compose.runtime.snapshotFlow { loaded[first] == true }.first { it } }
            appear.animateTo(1f, if (reduced) tween(0) else dev.nostafobic.qefto.design.fineSpring(dampingRatio = 1f, stiffness = 280f))
        } else {
            // Landed: the tile takes the picture's place in the frame the viewer stops drawing it ([LANDED]). The owner
            // after rc10 saw the blink: the tile came back only once the spring had settled, ~220 ms after the picture
            // had gone, an empty spot meanwhile.
            appear.animateTo(0f, if (reduced) tween(0) else dev.nostafobic.qefto.design.fineSpring(dampingRatio = 1f, stiffness = 340f)) {
                if (away() == null) pageGone = true
                if (value <= LANDED || pageGone) state.showing = null
            }
            state.showing = null
            drop.snapTo(0f)
        }
    }
    val visible by remember { derivedStateOf { state.open || (appear.value > LANDED && !pageGone) } }
    if (!visible) return
    val items = state.items
    val pager = rememberPagerState(initialPage = state.start) { items.size }
    LaunchedEffect(state.session) { pager.scrollToPage(state.start) }
    // Light status bar icons over black, and no bars at all while the picture is on its own.
    DisposableEffect(state.open, chrome) {
        val window = (view.context as? android.app.Activity)?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val wasLight = bars?.isAppearanceLightStatusBars
        if (state.open) {
            bars?.isAppearanceLightStatusBars = false
            bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (chrome) bars?.show(WindowInsetsCompat.Type.systemBars()) else bars?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            bars?.show(WindowInsetsCompat.Type.systemBars())
            if (wasLight != null) bars?.isAppearanceLightStatusBars = wasLight
        }
    }
    fun close() {
        val item = items.getOrNull(pager.currentPage)
        closingTo = item?.let { state.boundsOf(it.key) }
        closedAt = state.page?.corner()
        state.open = false
    }
    // item 21: Back lands the picture in its tile too (it only faded before).
    BackHandler(state.open) { close() }
    val current = items.getOrNull(pager.currentPage)
    // item 21: the tile behind empties once this picture is drawn (not before, so a slow picture leaves no hole).
    LaunchedEffect(state.session) {
        androidx.compose.runtime.snapshotFlow { state.items.getOrNull(pager.currentPage)?.key?.takeIf { state.open && loaded[it] == true } }
            .collect { key -> if (key != null) state.showing = key }
    }

    Box(Modifier.fillMaxSize()) {
        // item 21: pulling down lets the page show through sooner (fully by a third of the screen), as the gallery does.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = (appear.value * (1f - (drop.value * PULL_CLEAR).coerceAtMost(1f)) * staying(size.width)).coerceIn(0f, 1f) }.background(Color.Black))
        // Moved while drawing, after every page's layer has moved in this frame, so the two never drift apart.
        HorizontalPager(pager, Modifier.fillMaxSize().graphicsLayer { alpha = if (state.open) 1f else (state.page?.shown?.invoke() ?: 1f).coerceIn(0f, 1f) }
            .drawWithContent {
                appear.value // the page's place is no state: this redraws with each frame of the closing
                val by = away() ?: return@drawWithContent
                translate(by.x, by.y) { this@drawWithContent.drawContent() }
            }, beyondViewportPageCount = 1, userScrollEnabled = zoomedPage != pager.currentPage,
            key = { items.getOrNull(it)?.key ?: it }) { page ->
            val item = items.getOrNull(page) ?: return@HorizontalPager
            // A picture counts as drawn only while its page is here. The owner after rc10: the page beside the last
            // opening still counted, so opening it emptied its tile and started growing before it was decoded again,
            // and it popped in half grown.
            androidx.compose.runtime.DisposableEffect(item.key) { onDispose { loaded.remove(item.key); whole.remove(item.key) } }
            val opening = page == state.start
            ZoomablePicture(item, appear = { appear.value }, drop = { drop.value },
                from = { if (state.open) (if (opening) state.boundsOf(item.key) else null) else closingTo.takeIf { page == pager.currentPage } },
                onTap = { chrome = !chrome },
                onZoom = { zoomed -> zoomedPage = if (zoomed) page else if (zoomedPage == page) -1 else zoomedPage },
                onDrop = { amount -> scope.launch { drop.snapTo(amount) } },
                onDropEnd = { far -> if (far) close() else scope.launch { drop.animateTo(0f, spring(dampingRatio = 1f, stiffness = 420f)) } },
                onLoaded = { loaded[item.key] = true },
                turn = { androidx.compose.runtime.snapshotFlow { page == pager.currentPage || whole[state.items.getOrNull(pager.currentPage)?.key] == true }.first { it } },
                grown = { if (opening) androidx.compose.runtime.snapshotFlow { appear.value > GROWN || !state.open }.first { it } },
                onWhole = { whole[item.key] = true })
        }
        // The bars.
        val barAlpha = remember { Animatable(1f) }
        LaunchedEffect(chrome) { barAlpha.animateTo(if (chrome) 1f else 0f, tween(180)) }
        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth()
            .graphicsLayer { alpha = barAlpha.value * appear.value * (1f - drop.value * 2f).coerceIn(0f, 1f) * staying(size.width) }
            .background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent)))
            .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = QeftoSpace.s, vertical = QeftoSpace.xs),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
            ViewerKey(R.drawable.ic_chevron_back, tr("Close"), null) { close() }
            Column(Modifier.weight(1f)) {
                QeftoText(current?.let { dateLine(it.date) }.orEmpty(), style = Qefto.type.headline, color = Color.White, maxLines = 1)
                QeftoText(current?.name.orEmpty(), style = Qefto.type.caption, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
            }
            if (items.size > 1) QeftoText("${pager.currentPage + 1} / ${items.size}", style = Qefto.type.caption, color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.padding(end = QeftoSpace.s))
        }
        if (current != null) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .graphicsLayer { alpha = barAlpha.value * appear.value * (1f - drop.value * 2f).coerceIn(0f, 1f) * staying(size.width) }
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000))))
            .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = QeftoSpace.l, vertical = QeftoSpace.s),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            current.share?.let { ViewerKey(R.drawable.ic_share, tr("Share"), tr("Share"), it) }
            current.openElsewhere?.let { ViewerKey(R.drawable.ic_link, tr("Open in another app"), tr("Open in…"), it) }
            current.save?.let { ViewerKey(R.drawable.ic_download, tr("Save to phone"), tr("Save"), it) }
            current.delete?.let { ViewerKey(R.drawable.ic_trash, tr("Delete"), tr("Delete")) { asking = current } }
        }
    }
    asking?.let { item ->
        GlassDialog({ asking = null }, tr("Delete this picture?"), actions = {
            GlassButton(tr("Cancel"), { asking = null }, icon = dev.nostafobic.qefto.R.drawable.ic_close, kind = ButtonKind.Quiet)
            GlassButton(tr("Delete"), {
                asking = null
                scope.launch {
                    // 2.2.1: one that couldn't be deleted says so; nothing happened.
                    when (item.delete?.invoke()) {
                        true -> { QeftoHaptics.confirm(view); state.drop(item.key) }
                        false -> toast.show(tr("Couldn't delete {}.", item.name), error = true)
                        null -> Unit
                    }
                }
            }, kind = ButtonKind.Danger)
        }) { Note(tr("It's deleted for good.")) }
    }
}

private fun dateLine(time: Long): String {
    if (time <= 0) return ""
    val day = dayTitle(time)
    val clock = timeText(time)
    return "$day · $clock"
}

@Composable
private fun ViewerKey(@DrawableRes icon: Int, label: String, caption: String?, onClick: () -> Unit) {
    // 2.1.0 buttons (N-340): a tap tints the key's pill (beta27's ring, the squish and the pop are gone).
    val view = LocalView.current
    Column(Modifier.heightIn(min = 52.dp)
        .buttonClickable(RoundedCornerShape(dev.nostafobic.qefto.design.QeftoRadius.button), label = label, ink = Color.White, haptic = false) { QeftoHaptics.tick(view); onClick() }
        .padding(horizontal = QeftoSpace.m, vertical = QeftoSpace.xs), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        QeftoIcon(icon, null, size = 22.dp, tint = Color.White)
        if (caption != null) QeftoText(caption, style = Qefto.type.caption, color = Color.White.copy(alpha = 0.85f), maxLines = 1)
    }
}

/**
 * One picture: drawn by hand so the opening and closing can morph it between its tile and the screen, and so zoom and
 * pan stay in one place. Taps go to [onTap]; a double tap zooms in on that spot (or back out); pinch zooms; while
 * zoomed one finger looks around; otherwise a vertical drag pulls it down to close, and sideways belongs to the pager.
 */
@Composable
private fun ZoomablePicture(item: ViewerItem, appear: () -> Float, drop: () -> Float, from: () -> Rect?, onTap: () -> Unit,
    onZoom: (Boolean) -> Unit, onDrop: (Float) -> Unit, onDropEnd: (Boolean) -> Unit, onLoaded: () -> Unit,
    turn: suspend () -> Unit, grown: suspend () -> Unit, onWhole: () -> Unit) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val maxPx = remember { (context.resources.displayMetrics.let { max(it.widthPixels, it.heightPixels) } * 1.6f).toInt().coerceAtMost(4096) }
    var failed by remember(item.key) { mutableStateOf(false) }
    // 2.2.1: whether the picture is still the tile's, and that long enough to say that the sharp one is on its way.
    var small by remember(item.key) { mutableStateOf(false) }
    var waiting by remember(item.key) { mutableStateOf(false) }
    LaunchedEffect(small) { if (small) { kotlinx.coroutines.delay(SHARPENING_MS); waiting = true } else waiting = false }
    val picture by produceState<Bitmap?>(null, item.key) {
        val first = item.preview?.let { preview -> launch { runCatching { preview() }.getOrNull()?.let { if (value == null) { value = it; small = true } } } }
        turn()
        val full = try { item.load(maxPx) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }
        if (full == null) failed = true
        else {
            first?.cancel()
            // Taken to the graphics chip ahead of its frame, and not while the picture is still growing: a big one stutters there.
            if (value != null) { full.prepareToDraw(); grown() }
            value = full
        }
        small = false
        onWhole()
    }
    val bitmap = remember(picture) { picture?.asImageBitmap() }
    LaunchedEffect(picture) { if (picture != null) onLoaded() }
    val zoom = remember { Animatable(1f) }
    val pan = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()
    var box by remember { mutableStateOf(Size.Zero) }
    var dragY by remember { mutableFloatStateOf(0f) }
    // item 21: a pull follows the finger sideways too.
    var dragX by remember { mutableFloatStateOf(0f) }
    val corner = with(density) { 12.dp.toPx() }
    fun fit(): Rect {
        val image = picture ?: return Rect.Zero
        val aspect = image.width.toFloat() / image.height
        val w: Float; val h: Float
        if (box.width / box.height > aspect) { h = box.height; w = h * aspect } else { w = box.width; h = w / aspect }
        return Rect((box.width - w) / 2f, (box.height - h) / 2f, (box.width + w) / 2f, (box.height + h) / 2f)
    }
    fun clampPan(p: Offset, z: Float): Offset {
        val f = fit()
        val maxX = max(0f, (f.width * z - box.width) / 2f)
        val maxY = max(0f, (f.height * z - box.height) / 2f)
        return Offset(p.x.coerceIn(-maxX, maxX), p.y.coerceIn(-maxY, maxY))
    }
    Box(Modifier.fillMaxSize().semantics { contentDescription = item.name }) {
        Canvas(Modifier.fillMaxSize()
            .onSizeChanged { box = Size(it.width.toFloat(), it.height.toFloat()) }
            .pointerInput(item.key) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { at ->
                        scope.launch {
                            if (zoom.value > 1.05f) {
                                launch { pan.animateTo(Offset.Zero, spring(dampingRatio = 1f, stiffness = 380f)) }
                                zoom.animateTo(1f, dev.nostafobic.qefto.design.fineSpring(dampingRatio = 1f, stiffness = 380f)); onZoom(false)
                            } else {
                                val target = 2.6f
                                val centre = Offset(size.width / 2f, size.height / 2f)
                                val goal = clampPan((at - centre) * (1f - target), target)
                                onZoom(true)
                                launch { pan.animateTo(goal, spring(dampingRatio = 1f, stiffness = 380f)) }
                                zoom.animateTo(target, dev.nostafobic.qefto.design.fineSpring(dampingRatio = 1f, stiffness = 380f))
                            }
                        }
                    },
                )
            }
            .pointerInput(item.key) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var mode = 0 // 0 undecided, 1 zoom/pan, 2 pull down, 3 the pager's
                    var total = Offset.Zero
                    dragY = 0f; dragX = 0f
                    val slop = viewConfiguration.touchSlop
                    val speed = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            if (mode != 1) { mode = 1; onZoom(true) }
                            val centre = Offset(size.width / 2f, size.height / 2f)
                            val change = event.calculateZoom()
                            val moved = event.calculatePan()
                            val focus = event.calculateCentroid() - centre
                            val z = (zoom.value * change).coerceIn(0.85f, 5f)
                            val p = (pan.value - focus) * (z / zoom.value) + focus + moved
                            scope.launch { zoom.snapTo(z); pan.snapTo(if (z >= 1f) clampPan(p, z) else p) }
                            event.changes.forEach { it.consume() }
                        } else if (pressed.size == 1) {
                            val change = pressed[0]
                            val delta = change.positionChange()
                            if (mode == 0) {
                                total += delta
                                if (total.getDistance() > slop) mode = when {
                                    zoom.value > 1.02f -> 1
                                    abs(total.y) > abs(total.x) -> 2
                                    else -> 3
                                }
                            }
                            when (mode) {
                                1 -> { scope.launch { pan.snapTo(clampPan(pan.value + delta, zoom.value)) }; change.consume() }
                                2 -> {
                                    dragY += delta.y; dragX += delta.x
                                    speed.addPosition(change.uptimeMillis, change.position)
                                    onDrop((dragY / size.height).coerceIn(0f, 1f) * if (dragY > 0) 1f else 0.3f)
                                    change.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    // A pull past an eighth of the screen closes, and so does a quick flick down.
                    if (mode == 2) onDropEnd(dragY > size.height * 0.12f || (dragY > 0f && speed.calculateVelocity().y > PULL_FLICK.toPx()))
                    if (zoom.value < 1f) scope.launch {
                        launch { pan.animateTo(Offset.Zero, spring(dampingRatio = 1f, stiffness = 400f)) }
                        zoom.animateTo(1f, dev.nostafobic.qefto.design.fineSpring(dampingRatio = 1f, stiffness = 400f)); onZoom(false)
                    } else if (zoom.value <= 1.02f) onZoom(false)
                }
            }) {
            val image = picture ?: return@Canvas
            val drawn = bitmap ?: return@Canvas
            val f = fit()
            val z = zoom.value
            val centre = Offset(size.width / 2f, size.height / 2f)
            var target = Rect(centre + (f.topLeft - centre) * z + pan.value, Size(f.width * z, f.height * z))
            // Pulling down: it follows the finger, both ways, and shrinks. item 21: the offset is read from the drop, so a
            // pull let go too early eases back with it (it stayed put and jumped home at the end before).
            val d = drop()
            if (d > 0f) {
                val s = 1f - PULL_SHRINK * d.coerceAtMost(1f)
                val held = (dragY / size.height).coerceAtLeast(0.0001f)
                val c = target.center + Offset(dragX * (d / held).coerceIn(0f, 1f), d * size.height)
                target = Rect(c.x - target.width * s / 2f, c.y - target.height * s / 2f, c.x + target.width * s / 2f, c.y + target.height * s / 2f)
            }
            val t = appear()
            val start = from()
            val aspect = image.width.toFloat() / image.height
            val dst: Rect
            val clip: Rect
            val radius: Float
            if (start != null) {
                dst = lerpRect(cover(start, aspect), target, t)
                clip = lerpRect(start, target, t)
                radius = corner * (1f - t)
            } else {
                val s = 0.88f + 0.12f * t
                dst = Rect(target.center.x - target.width * s / 2f, target.center.y - target.height * s / 2f, target.center.x + target.width * s / 2f, target.center.y + target.height * s / 2f)
                clip = dst
                radius = 0f
            }
            val path = Path().apply { addRoundRect(RoundRect(clip, CornerRadius(radius))) }
            clipPath(path) {
                drawImage(drawn, srcOffset = IntOffset.Zero, srcSize = IntSize(image.width, image.height),
                    dstOffset = IntOffset(dst.left.toInt(), dst.top.toInt()), dstSize = IntSize(dst.width.toInt().coerceAtLeast(1), dst.height.toInt().coerceAtLeast(1)),
                    alpha = if (start != null) 1f else t.coerceIn(0f, 1f))
            }
        }
        if (picture == null && !failed) QeftoSpinner(Modifier.align(Alignment.Center), size = 40.dp)
        // 2.2.1: over the picture, above the keys; a dark ground, so it's seen on a white one too.
        if (waiting || failed) Box(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = 88.dp)
            .graphicsLayer { alpha = appear() * (1f - drop() * 2f).coerceIn(0f, 1f) }
            .background(Color(0x99000000), RoundedCornerShape(dev.nostafobic.qefto.design.QeftoRadius.button)).padding(QeftoSpace.s)) {
            if (failed) QeftoText(tr("Couldn't open {}.", item.name), Modifier.padding(horizontal = QeftoSpace.s), style = Qefto.type.caption, color = Color.White, maxLines = 2)
            else QeftoSpinner(size = 22.dp)
        }
    }
}

/**
 * After rc10: how near its tile a closing picture is when the viewer stops drawing it and the tile takes over (a share
 * of the way; [dev.nostafobic.qefto.design.FINE_SETTLE], under half a pixel across a whole screen).
 */
private const val LANDED = dev.nostafobic.qefto.design.FINE_SETTLE
/** 2.2.1: how far an opening picture has grown when the sharp one may take its place. */
private const val GROWN = 0.99f
/** 2.2.1: how long the tile's picture stands before a small mark says that the sharp one is on its way. */
private const val SHARPENING_MS = 700L
/** item 21: how fast the black clears as a picture is pulled down (clear at 1 / this of the screen's height). */
private const val PULL_CLEAR = 3f
/** item 21: how much a pulled picture shrinks (at a full screen's pull). */
private const val PULL_SHRINK = 0.5f
/** item 21: a flick down this fast closes the picture, however short. */
private val PULL_FLICK = 900.dp

/** Opens [files] (phone pictures) in the viewer at [start]; [boundsOf] finds a picture's tile on [page], [changed] refreshes the page. */
internal fun ImageViewerState.showPhone(context: android.content.Context, files: List<File>, start: Int, boundsOf: (String) -> Rect?, page: PagePlace?, changed: () -> Unit) {
    show(files.map { file ->
        ViewerItem(file.path, file.name, file.lastModified(),
            load = { max -> withContext(Dispatchers.IO) { decodePicture(file, max) } },
            preview = { dev.nostafobic.qefto.files.PhoneFiles.keptThumbnail(context, file.path) },
            share = {
                val uri = GrabFiles.uriFor(context, file)
                runCatching {
                    context.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND)
                        .putExtra(android.content.Intent.EXTRA_STREAM, uri).setType(GrabFiles.mimeType(file.name))
                        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), tr("Share")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            },
            openElsewhere = { openElsewhere(context, GrabFiles.uriFor(context, file), file.name) },
            delete = { withContext(Dispatchers.IO) { dev.nostafobic.qefto.files.PhoneFiles.delete(context, file) } },
        )
    }, start, boundsOf, page) { changed() }
}

/** Another app of the user's choice for [uri], always asking which (QEFTO shows it itself otherwise). */
internal fun openElsewhere(context: android.content.Context, uri: android.net.Uri, name: String) {
    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, GrabFiles.mimeType(name))
        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(android.content.Intent.createChooser(intent, tr("Open with")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
