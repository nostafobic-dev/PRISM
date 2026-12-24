package dev.nostafobic.qefto

import dev.nostafobic.qefto.design.SectionLabel
import dev.nostafobic.qefto.design.QeftoIcon
import dev.nostafobic.qefto.design.GlassDivider
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Spacer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.nostafobic.qefto.design.LocalToast
import dev.nostafobic.qefto.design.Note
import dev.nostafobic.qefto.design.Qefto
import dev.nostafobic.qefto.design.QeftoColors
import dev.nostafobic.qefto.design.QeftoLook
import dev.nostafobic.qefto.design.QeftoLooks
import dev.nostafobic.qefto.design.QeftoSpace
import dev.nostafobic.qefto.design.QeftoText
import dev.nostafobic.qefto.design.qeftoClickable
import dev.nostafobic.qefto.design.tr

/*
 * The theme picker. beta65 showed a big card per theme; beta66 (owner: "taking so much space and looks messy... add
 * mini options to select, no need for big full preview and the explanation") made each theme a small chip. The top
 * bar's Day / Night / Auto picks between the day theme and the night theme chosen here.
 *
 * rc16 (owner: "you've made the theme icons so small that it's overlapping the text and colour inside the icon", with
 * an example of day and night previews): eight chips shared one row, so on a narrower sheet each was about 35 dp with
 * a 15 sp "Aa" and a fixed pill inside, which ran into each other (more so with larger text). Each theme is now a
 * small preview of its screen, four to a row: its page colour, "Aa" in its display face and title colour, and a
 * little tab bar in its card colour with its accent. Everything inside is sized from the preview's own height (the
 * text too, whatever the phone's text size), so nothing can overlap at any width. The chosen one has a ring and a
 * check in its corner; the chosen theme's name stands beside the row's label.
 */

@Composable
internal fun ThemeGallery(store: GrabStore, prefs: Preferences) {
    val toast = LocalToast.current
    val view = androidx.compose.ui.platform.LocalView.current
    val context = androidx.compose.ui.platform.LocalContext.current
    // beta85 (owner): picking a theme offers its app icon too; Keep current leaves the icon as it is.
    var offerIcon by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    offerIcon?.let { key -> AppIconDialog(key) { offerIcon = null } }
    val phoneDark = androidx.compose.foundation.isSystemInDarkTheme()
    // 2.1.0 rc3 list part 6 (item 13, N-338): a theme that shows now grows out of its card (ThemeGrow.kt), and the icon
    // is offered over the page after it (ThemeGrowHost; after rc10 You no longer comes back).
    val grow = LocalThemeGrow.current
    val closeYou = dev.nostafobic.qefto.design.LocalSheetClose.current
    val reduced = dev.nostafobic.qefto.design.rememberReducedMotion()
    val faces = remember { mutableMapOf<String, androidx.compose.ui.geometry.Rect>() }
    fun pick(look: QeftoLook) {
        // beta87: while the icon follows Day and Night by itself, it isn't offered (it follows the theme on screen).
        // 2.0.1 (owner): nor for the half that isn't on screen (a day theme picked at night, in Auto or in Night).
        val showsNow = themeShowsNow(prefs.theme, look.dark, phoneDark)
        val shown = if (look.dark) prefs.nightLook else prefs.dayLook
        val face = faces[look.key]
        val grows = grow != null && closeYou != null && face != null && showsNow && !reduced && look.key != shown && !grow.running
        AppIcons.load(context)
        val offer = if (showsNow && !AppIcons.following && look.key != AppIcons.current(context)) look.key else null
        if (!grows && offer != null) offerIcon = offer
        dev.nostafobic.qefto.design.QeftoHaptics.select(view)
        // 2.0.1 (owner): Day or Night chosen at the top stays; picking the other half's theme no longer switches to it.
        val apply = { store.setPreferences { p -> if (look.dark) p.copy(nightLook = look.key) else p.copy(dayLook = look.key) } }
        if (grows) grow!!.start(look, face!!, apply, closeYou!!, offer) else apply()
        if (!showsNow) toast.show(when (prefs.theme) {
            "system" -> if (look.dark) tr("{} is your night theme. It shows when the phone is in dark mode.", tr(look.name))
                else tr("{} is your day theme. It shows when the phone is in light mode.", tr(look.name))
            else -> if (look.dark) tr("{} is your night theme. It shows when you pick Night at the top right.", tr(look.name))
                else tr("{} is your day theme. It shows when you pick Day at the top right.", tr(look.name))
        })
    }
    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.m)) {
        // Each preview's place on screen (this window's top-left added), for the grow's card.
        val origin = remember { IntArray(2) }
        val placed: (QeftoLook, androidx.compose.ui.layout.LayoutCoordinates) -> Unit = { look, c ->
            view.getLocationOnScreen(origin)
            faces[look.key] = c.boundsInWindow().translate(origin[0].toFloat(), origin[1].toFloat())
        }
        ThemeGrid(tr("Day theme"), R.drawable.ic_sun, QeftoLooks.light, prefs.dayLook, placed, ::pick)
        GlassDivider()
        ThemeGrid(tr("Night theme"), R.drawable.ic_moon, QeftoLooks.dark, prefs.nightLook, placed, ::pick)
        Note(tr("Day, Night or Auto: the switch at the top right. Video always plays on black."))
    }
}

/** rc16: one half of the picker: its label with the chosen theme's name, then the previews, [themeColumns] to a row. */
@Composable
private fun ThemeGrid(label: String, icon: Int, looks: List<QeftoLook>, chosen: String,
    placed: (QeftoLook, androidx.compose.ui.layout.LayoutCoordinates) -> Unit, pick: (QeftoLook) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(QeftoSpace.s)) {
        SectionLabel(label, looks.firstOrNull { it.key == chosen }?.name?.let { tr(it) } ?: "", icon)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = QeftoSpace.s
            val columns = themeColumns(maxWidth, gap)
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                looks.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEach { look -> ThemeChip(look, look.key == chosen, Modifier.weight(1f), onFace = { placed(look, it) }) { pick(look) } }
                        // A short last row keeps the same widths.
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** rc16: four previews to a row, or three where four would be narrower than [THEME_PREVIEW_MIN]. */
internal fun themeColumns(width: Dp, gap: Dp): Int = if ((width - gap * 3) / 4 >= THEME_PREVIEW_MIN) 4 else 3

/** rc16: the narrowest a theme preview may get, and its width to its height. */
internal val THEME_PREVIEW_MIN = 56.dp
internal const val THEME_PREVIEW_RATIO = 1.4f

/**
 * One theme as a small preview of its screen (rc16): its page colour, "Aa" in its display face and title colour, and
 * a little tab bar in its card colour with its accent, all sized from the preview's height. Chosen: a check in its corner
 * (in the theme's own accent, so it reads on the preview) and, since the owner's ask after rc15 (N-363: every choice
 * filled with the theme's colour, no white ring), the preview a little smaller on a plate of the app's theme colour,
 * as the chosen app icon sits on one ([IconCell]).
 */
@Composable
internal fun ThemeChip(look: QeftoLook, chosen: Boolean, modifier: Modifier = Modifier,
    onFace: ((androidx.compose.ui.layout.LayoutCoordinates) -> Unit)? = null, onClick: () -> Unit) {
    val p = look.palette
    val ring by animateFloatAsState(if (chosen) 1f else 0f, spring(dampingRatio = 1f, stiffness = 600f), label = "Chosen")
    val outer = RoundedCornerShape(THEME_PREVIEW_CORNER + 3.dp)
    val inner = RoundedCornerShape(THEME_PREVIEW_CORNER)
    val plate = QeftoColors.Accent
    val line = QeftoColors.Line
    Box(
        modifier
            .aspectRatio(THEME_PREVIEW_RATIO)
            .qeftoClickable(label = tr("Use {}", tr(look.name)), shape = outer, onClick = onClick)
            .semantics { selected = chosen; contentDescription = "${tr(look.name)}. ${tr(look.mood)}" }
            // N-363: the chosen one's plate, the theme's colour, fades in round the preview as the preview settles smaller.
            .drawBehind {
                if (ring > 0.01f) drawRoundRect(plate.copy(alpha = ring.coerceIn(0f, 1f)),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius((THEME_PREVIEW_CORNER + 3.dp).toPx()))
            }
            .padding(3.dp)
            .graphicsLayer { val s = 0.96f - (0.96f - THEME_CHOSEN_SCALE) * ring; scaleX = s; scaleY = s }
            // 2.1.0 rc3 list part 6: where the preview itself is on screen, for the theme grow's card.
            .then(if (onFace != null) Modifier.onGloballyPositioned(onFace) else Modifier)
            .clip(inner)
            .background(p.background)
            .border(1.dp, line.copy(alpha = 0.6f), inner),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val h = maxHeight
            ThemeFaceMarks(look, maxWidth, h)
            // The chosen one's check, inside the corner so the corner can't cut it.
            if (ring > 0.01f) {
                val badge = (h * 0.3f).coerceIn(14.dp, 20.dp)
                Box(Modifier.align(Alignment.TopEnd).padding(top = h * 0.1f, end = h * 0.1f).size(badge)
                    .graphicsLayer { val s = ring.coerceIn(0f, 1.1f); scaleX = s; scaleY = s }
                    .clip(CircleShape).background(p.accent).border(1.dp, p.background, CircleShape), contentAlignment = Alignment.Center) {
                    QeftoIcon(R.drawable.ic_check, null, size = badge * 0.68f, tint = p.onAccent)
                }
            }
        }
    }
}

/**
 * What's on a theme's preview ([ThemeChip]; 2.1.0 rc3 list part 6: the theme grow's card too): "Aa" in its display face
 * and title colour, and a little tab bar in its card colour with its accent, all sized from the preview's [w] and [h].
 * Put it in a box of the theme's page colour.
 */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.ThemeFaceMarks(look: QeftoLook, w: Dp, h: Dp) {
    val p = look.palette
    val type = remember(look.type) { look.type.typography() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    // In dp, not sp: the phone's text size mustn't grow it past the preview.
    val glyph = with(density) { (h * 0.3f).toSp() }
    QeftoText("Aa", style = type.largeTitle.copy(fontSize = glyph, lineHeight = glyph, letterSpacing = 0.sp),
        color = p.ink, maxLines = 1, modifier = Modifier.align(Alignment.TopStart).padding(start = w * 0.1f, top = h * 0.12f))
    // A little tab bar: the card colour, the accent's pill, two quiet tabs.
    val bar = h * 0.28f
    Row(
        Modifier.align(Alignment.BottomCenter).padding(start = w * 0.09f, end = w * 0.09f, bottom = h * 0.12f).fillMaxWidth().height(bar)
            .clip(CircleShape).background(p.surface).border(0.5.dp, p.ink.copy(alpha = 0.12f), CircleShape).padding(bar * 0.2f),
        horizontalArrangement = Arrangement.spacedBy(bar * 0.3f), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(w * 0.3f).fillMaxHeight().clip(CircleShape).background(p.accent)
            .border(0.5.dp, p.ink.copy(alpha = if (p.accent.luminance() > 0.85f) 0.25f else 0f), CircleShape))
        Spacer(Modifier.weight(1f))
        repeat(2) { Box(Modifier.size(bar * 0.26f).clip(CircleShape).background(p.ink.copy(alpha = 0.45f))) }
    }
}

/** N-363: how big the chosen preview is on its plate (the chosen app icon's 0.84 would leave a band too wide here). */
internal const val THEME_CHOSEN_SCALE = 0.88f

/** rc16: a theme preview's corners. */
internal val THEME_PREVIEW_CORNER = 12.dp

/** 2.0.1: whether a day ([dark] false) or night theme is the one on screen with the top bar's [theme] choice. */
internal fun themeShowsNow(theme: String, dark: Boolean, phoneDark: Boolean): Boolean = when (theme) {
    "light" -> !dark
    "dark" -> dark
    else -> dark == phoneDark
}
