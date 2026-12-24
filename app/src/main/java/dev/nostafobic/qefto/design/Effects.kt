package dev.nostafobic.qefto.design

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/*
 * 2.1.0 adaptive effect quality (the owner's prompt, docs/redesign/ADAPTIVE-QUALITY-PROMPT.md; N-341): the design kit's
 * side. The kit never looks at the phone itself: the engine (`EffectQuality` in the app package) decides the level and
 * hands it to [QeftoEffects]; [QeftoTheme] passes it down as [LocalEffects], and the drawing reads what it may do from
 * [Effects]. The level is independent of the theme: every theme draws at every level, from its own colours.
 */

/** How much of QEFTO's costly drawing is on, lowest first (the prompt's BASIC, BALANCED, HIGH). */
enum class EffectLevel(val key: String, private val called: String) {
    Basic("basic", msg("Basic")), Balanced("balanced", msg("Balanced")), High("high", msg("High"));

    val label: String get() = tr(called)

    /** One step lower, or this at [Basic]. */
    fun lower(): EffectLevel = entries.getOrElse(ordinal - 1) { this }
    /** One step higher, or this at [High]. */
    fun higher(): EffectLevel = entries.getOrElse(ordinal + 1) { this }

    companion object {
        fun of(key: String?): EffectLevel? = entries.firstOrNull { it.key == key }
        fun min(a: EffectLevel, b: EffectLevel): EffectLevel = if (a <= b) a else b
    }
}

/**
 * What each level draws. Interaction feedback (the press tint, the ripple, the focus ring), type, icons and contrast
 * are the same at every level; only the effects that cost the GPU change.
 *
 * - [EffectLevel.High]: everything the phone supports: a button over the app's recorded screen (the top bar's) blurs it
 *   for real, the frosted weave under glass buttons, the top light, a main action's shadow, and the light and shadow
 *   easing down while a button is held.
 * - [EffectLevel.Balanced]: one blur instead of one per button: the top bar's buttons sit over the scroll edge's blur
 *   that's already there; the weave is the pre-blurred tile; the light and the shadow stay but no longer move while held.
 *   N-366: the scroll edge and the soft edges of boxes that scroll are drawn from one blurred copy instead of four and
 *   three ([edgeSteps]), so a scroll no longer costs nearly as much as at High.
 * - [EffectLevel.Basic]: no live blur anywhere (the floating bars, the scroll edge, notices and pop-ups take the solid
 *   glass Android 11 and low-RAM phones get, [GlassQuality.Static]); glass buttons are the theme's surface nearly solid
 *   ([BUTTON_FROST_BASIC]) with their hairline; no top light, no shadows; no weave on the page (N-367).
 */
@Immutable
class Effects private constructor(val level: EffectLevel) {
    /** A button floating over the app's recorded screen blurs what's behind it ([buttonSurface]'s `live`). */
    val buttonBlur: Boolean get() = level == EffectLevel.High
    /** The weave under a glass button on the glass themes, frosted with the pre-blurred tile ([frostedSpot]). */
    val frostedWeave: Boolean get() = level != EffectLevel.Basic
    /** The top light along a button's edge. */
    val highlight: Boolean get() = level != EffectLevel.Basic
    /** A main action's shadow (the FAB's too). */
    val shadow: Boolean get() = level != EffectLevel.Basic
    /** The top light dims and the shadow lowers while a button is held (decorative transitions). */
    val heldDepth: Boolean get() = level == EffectLevel.High
    /** The scroll edge and boxes' soft edges blur in steps, several copies each (ScrollEdge.kt); else from one copy. */
    val edgeSteps: Boolean get() = level == EffectLevel.High
    /** The app's live blur: the floating bars, the scroll edge under the top bar, the notice card, pop-ups, the sides. */
    val liveBlur: Boolean get() = level != EffectLevel.Basic
    /** The page's weave (Textures.kt); N-367 (the owner's yes to Q1): at Basic the page is its plain colour. */
    val weave: Boolean get() = level != EffectLevel.Basic

    override fun equals(other: Any?) = other is Effects && other.level == level
    override fun hashCode() = level.hashCode()
    override fun toString() = "Effects(${level.key})"

    companion object {
        val High = Effects(EffectLevel.High)
        val Balanced = Effects(EffectLevel.Balanced)
        val Basic = Effects(EffectLevel.Basic)
        fun of(level: EffectLevel): Effects = when (level) {
            EffectLevel.High -> High
            EffectLevel.Balanced -> Balanced
            EffectLevel.Basic -> Basic
        }
    }
}

/** The effects the drawing below may use. High where nothing set a level (tests, previews). */
val LocalEffects = compositionLocalOf { Effects.High }

/**
 * The level the whole app draws at, set by the engine (and by tests); [QeftoTheme] follows it. Only the level that's
 * shown lives here: how it was chosen (Auto or locked) is the engine's.
 */
object QeftoEffects {
    private val state = MutableStateFlow(EffectLevel.High)
    val current: StateFlow<EffectLevel> = state.asStateFlow()
    val level: EffectLevel get() = state.value

    fun set(level: EffectLevel) {
        state.value = level
        // N-367: no page draws the weave at Basic, so its memory goes back.
        if (!Effects.of(level).weave) Textures.letGo()
    }
}
