package dev.nostafobic.qefto.design

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/*
 * beta70 (owner: "I like the current motion, animation and tab bar, the overall design too. So keep them all. Make
 * options for motion animation, icons, tab bars like themes"). Three choices beside the themes, each defaulting to
 * what QEFTO has always had: how things move, which icons it draws, and which tab bar it shows. They're chosen in
 * You → Style and work with any theme.
 */

/**
 * How QEFTO moves. Every press, entrance, pulse, pop, page change and tab change reads its springs and timings from
 * here, so one choice changes the feel everywhere. [Classic] is QEFTO's motion until beta69, unchanged.
 */
enum class MotionStyle(
    val key: String,
    val label: String,
    val mood: String,
    /** How much deeper (or shallower) presses sink than Classic. */
    val depthScale: Float,
    val pressStiffness: Float,
    val releaseDamping: Float,
    val releaseStiffness: Float,
    /** Rows and cards arriving: stagger, spring and how far they rise. */
    val entranceStepMs: Long,
    val entranceDamping: Float,
    val entranceStiffness: Float,
    val entranceRiseDp: Float,
    /** The ring around a released control. */
    val pulseMs: Int,
    /** An icon's pop: where it starts and how it springs back. */
    val popFrom: Float,
    val popDamping: Float,
    val popStiffness: Float,
    /** Pages sliding side by side. */
    val pageDamping: Float,
    val pageStiffness: Float,
    /** The tab bar's active tab and its icon. */
    val tabDamping: Float,
    val tabStiffness: Float,
) {
    Classic("classic", "Classic", "QEFTO's own: quick, a light bounce",
        1f, 1_600f, 0.48f, 520f, 45, 0.86f, 300f, 18f, 460, 0.82f, 0.38f, 520f, 1f, 340f, 0.78f, 420f),
    Playful("playful", "Playful", "Bouncy, a deeper press, springs that overshoot",
        1.6f, 1_400f, 0.32f, 420f, 60, 0.6f, 260f, 28f, 560, 0.7f, 0.28f, 420f, 0.78f, 300f, 0.52f, 360f),
    Calm("calm", "Calm", "Slow and soft, nothing bounces",
        0.55f, 900f, 0.95f, 240f, 75, 1f, 140f, 12f, 720, 0.94f, 0.9f, 240f, 1f, 190f, 1f, 200f),
    Crisp("crisp", "Crisp", "Fast and precise, settles at once",
        0.8f, 2_600f, 0.82f, 1_000f, 26, 1f, 650f, 10f, 300, 0.9f, 0.75f, 900f, 1f, 620f, 0.92f, 820f),
    Electric("electric", "Electric", "Snappy with a jolt, quick springs that buzz",
        1.35f, 2_800f, 0.26f, 950f, 22, 0.48f, 720f, 22f, 280, 0.68f, 0.24f, 950f, 0.72f, 520f, 0.42f, 900f);

    fun <T> release(): FiniteAnimationSpec<T> = spring(dampingRatio = releaseDamping, stiffness = releaseStiffness)
    fun <T> press(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = pressStiffness)
    fun <T> entrance(): FiniteAnimationSpec<T> = spring(dampingRatio = entranceDamping, stiffness = entranceStiffness)
    fun <T> pop(): FiniteAnimationSpec<T> = spring(dampingRatio = popDamping, stiffness = popStiffness)
    fun <T> page(): FiniteAnimationSpec<T> = spring(dampingRatio = pageDamping, stiffness = pageStiffness)
    fun <T> tab(): FiniteAnimationSpec<T> = spring(dampingRatio = tabDamping, stiffness = tabStiffness)

    /** rc30: the same springs for a scale or a 0…1 share of a long way, settling to [FINE_SETTLE] (no last-frame jump). */
    fun fineRelease(): SpringSpec<Float> = fineSpring(releaseDamping, releaseStiffness)
    fun finePress(): SpringSpec<Float> = fineSpring(1f, pressStiffness)
    fun fineEntrance(): SpringSpec<Float> = fineSpring(entranceDamping, entranceStiffness)
    fun finePop(): SpringSpec<Float> = fineSpring(popDamping, popStiffness)
    fun finePage(): SpringSpec<Float> = fineSpring(pageDamping, pageStiffness)
    fun fineTab(): SpringSpec<Float> = fineSpring(tabDamping, tabStiffness)

    /** A pressed control's resting scale for a [depth] tuned for Classic. */
    fun depth(depth: Float): Float = (1f - (1f - depth) * depthScale).coerceIn(0.8f, 1.05f)

    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Classic }
}

/**
 * rc30 (owner's recordings: "a tiny stutter before ending transition", the same in the storage bar): how near its
 * target a spring over a scale or a 0…1 share settles before it stops. Compose stops a spring once it is within 0.01
 * of its target and jumps the rest in one frame; on a share of a page's width, a sheet's height or a bar's track that
 * last 1 % was a 6–15 px jump at the very end (measured: 11 px on a push, 7 px on the storage bar), and on a pressed
 * card's scale it cut the springy release off mid-bounce (5 px at a full-width card's edges). 0.0002 of the way is
 * under half a pixel on any screen, so the move fades out into place. Distances in pixels or dp don't need it.
 */
const val FINE_SETTLE = 0.0002f

/** A spring for a scale or a 0…1 share of a long way that settles without a last-frame jump ([FINE_SETTLE]). */
fun fineSpring(dampingRatio: Float = 1f, stiffness: Float = androidx.compose.animation.core.Spring.StiffnessMedium): SpringSpec<Float> =
    spring(dampingRatio = dampingRatio, stiffness = stiffness, visibilityThreshold = FINE_SETTLE)

/**
 * Which icons QEFTO draws: its own, or Phosphor's in one of five weights (licenses/Phosphor-MIT.txt). 2.1.0 rc3 list,
 * item 7 (owner, N-332): no choice any more; the app draws Phosphor [Light] everywhere ([Fill] for the selected tab).
 * QEFTO's own stay for the notices ([LocalNotice]) and for icons Phosphor has no match for; the other weights are
 * here for the tests that compare them.
 */
enum class IconStyle(val key: String, val label: String) {
    Qefto("qefto", "QEFTO"), Light("light", "Light"), Regular("regular", "Regular"), Bold("bold", "Bold"),
    Fill("fill", "Fill"), Duotone("duotone", "Duotone");

    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Qefto }
}

/** Which tab bar the sides show. */
enum class BarStyle(val key: String, val label: String, val mood: String) {
    Glass("glass", "Glass", "The floating pill; the chosen tab grows with its name"),
    Meniscus("meniscus", "Meniscus", "A dark bar with a raised ball that rolls to the chosen tab");

    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } ?: Glass }
}

data class Styles(val motion: MotionStyle = MotionStyle.Classic, val icons: IconStyle = IconStyle.Light, val bar: BarStyle = BarStyle.Glass)

/**
 * The chosen styles for the whole app. The app's settings set them (GrabStore); [QeftoTheme] hands them to the screens,
 * and the motion helpers read [motion] as they animate.
 */
object QeftoStyle {
    private val state = MutableStateFlow(Styles())
    val current: StateFlow<Styles> = state.asStateFlow()
    val motion: MotionStyle get() = state.value.motion

    /** 2.1.0 rc3 list, item 7: the icons are always Phosphor Light; motion and the tab bar are You → Style's. */
    fun set(motion: String, bar: String) {
        state.value = Styles(MotionStyle.of(motion), IconStyle.Light, BarStyle.of(bar))
    }

    /** For previews and tests. */
    fun set(styles: Styles) { state.value = styles }
}

val LocalIconStyle = staticCompositionLocalOf { IconStyle.Light }
val LocalBarStyle = staticCompositionLocalOf { BarStyle.Glass }
val LocalMotionStyle = staticCompositionLocalOf { MotionStyle.Classic }
