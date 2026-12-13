package dev.nostafobic.prism

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.nostafobic.prism.design.ButtonKind
import dev.nostafobic.prism.design.GlassButton
import dev.nostafobic.prism.design.GlassDialog
import dev.nostafobic.prism.design.LocalToast
import dev.nostafobic.prism.design.Note
import dev.nostafobic.prism.design.Prism
import dev.nostafobic.prism.design.PrismColors
import dev.nostafobic.prism.design.PrismLook
import dev.nostafobic.prism.design.PrismLooks
import dev.nostafobic.prism.design.PrismSpace
import dev.nostafobic.prism.design.PrismText
import dev.nostafobic.prism.design.prismClickable

/**
 * beta85 (owner: "add theme matching app icon … get them from" the intros; "confirm before changing the icon. If user
 * wants to skip, keep the current icon"; "keep a button in the setting to restore default icon"; chose: offered when
 * a theme is picked plus a picker, following the theme you pick, changed without closing PRISM). Each theme's icon is a
 * launcher alias of [PrismActivity] in the manifest; one is enabled at a time. Light's is the default icon, under the
 * old launcher name .MainActivity, so a home-screen icon from before beta85 keeps working.
 */
internal object AppIcons {
    const val DEFAULT = "light"
    /** Every theme's key, Light (the default icon) first. */
    val keys: List<String> = listOf(DEFAULT) + PrismLooks.all.map { it.key }.filter { it != DEFAULT }

    /** The launcher alias that shows [key]'s icon. */
    fun alias(key: String): String = "dev.nostafobic.prism." + if (key == DEFAULT) "MainActivity" else "Icon" + key.replaceFirstChar(Char::uppercase)

    private fun enabled(context: Context, key: String): Boolean =
        when (context.packageManager.getComponentEnabledSetting(ComponentName(context, alias(key)))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> key == DEFAULT // as in the manifest: only the default is on
            else -> false
        }

    /** The icon the launcher shows now. */
    fun current(context: Context): String = keys.firstOrNull { it != DEFAULT && enabled(context, it) } ?: DEFAULT

    /** Goes up with every change, so screens showing the icon read it again (a change can come from another screen). */
    var changes by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    /**
     * Shows [key]'s icon in the launcher instead of the current one, without closing PRISM (DONT_KILL_APP). The new
     * alias is turned on before the old one goes off, so there's never no icon at all. The default's state is put
     * back to the manifest's ("default") rather than forced, so Restore leaves the app exactly as installed.
     */
    fun apply(context: Context, key: String) {
        require(key in keys) { "No app icon for $key" }
        val pm = context.packageManager
        fun set(k: String, on: Boolean) {
            val manifest = k == DEFAULT
            val state = when {
                on == manifest -> PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                on -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            pm.setComponentEnabledSetting(ComponentName(context, alias(k)), state, PackageManager.DONT_KILL_APP)
        }
        set(key, true)
        keys.filter { it != key }.forEach { set(it, false) }
        changes++
        PrismLog.i("icon", "App icon: $key")
    }

    /** Each icon's tile colour and its mark (the adaptive icon's two layers), for drawing it inside PRISM. */
    val tiles = mapOf(
        "light" to R.color.prism_icon_tile, "dark" to R.color.prism_icon_tile_dark,
        "crema" to R.color.prism_icon_tile_crema, "linen" to R.color.prism_icon_tile_linen, "matcha" to R.color.prism_icon_tile_matcha,
        // rc12 (N-276)
        "zest" to R.color.prism_icon_tile_zest, "murano" to R.color.prism_icon_tile_murano, "pitlane" to R.color.prism_icon_tile_pitlane,
        "gallery" to R.color.prism_icon_tile_gallery,
        // rc19 (N-287)
        "obsidian" to R.color.prism_icon_tile_obsidian, "velvet" to R.color.prism_icon_tile_velvet, "tide" to R.color.prism_icon_tile_tide,
        "aurora" to R.color.prism_icon_tile_aurora, "indigo" to R.color.prism_icon_tile_indigo, "cognac" to R.color.prism_icon_tile_cognac,
        "slate" to R.color.prism_icon_tile_slate,
    )
    val marks = mapOf(
        "light" to R.drawable.ic_prism_launcher, "dark" to R.drawable.ic_prism_launcher_dark,
        "crema" to R.drawable.ic_prism_launcher_crema, "linen" to R.drawable.ic_prism_launcher_linen, "matcha" to R.drawable.ic_prism_launcher_matcha,
        "zest" to R.drawable.ic_prism_launcher_zest, "murano" to R.drawable.ic_prism_launcher_murano, "pitlane" to R.drawable.ic_prism_launcher_pitlane,
        "gallery" to R.drawable.ic_prism_launcher_gallery,
        "obsidian" to R.drawable.ic_prism_launcher_obsidian, "velvet" to R.drawable.ic_prism_launcher_velvet, "tide" to R.drawable.ic_prism_launcher_tide,
        "aurora" to R.drawable.ic_prism_launcher_aurora, "indigo" to R.drawable.ic_prism_launcher_indigo, "cognac" to R.drawable.ic_prism_launcher_cognac,
        "slate" to R.drawable.ic_prism_launcher_slate,
    )

    fun name(key: String): String = PrismLooks.of(key).name

    // ---- beta87: the icon and Day / Night ------------------------------------------------------------------------
    // Owner (recording: Day at the top turned PRISM to the day theme but the Kiln icon stayed): "while switching to
    // light mode pop up a confirmation. And in the system default mode, it'll ask to change the app icon automatically
    // or not." Chose: ask on a Day/Night tap (with "every time"); choosing Auto asks once whether it should follow;
    // an automatic change happens while PRISM is open (Android doesn't tell a closed app the phone went dark).

    private const val PREFS = "prism.icons"
    private const val FOLLOW = "follow"
    private var loaded = false

    /** Whether the icon follows the theme on screen by itself (day theme's icon by day, night theme's by night). */
    var following by androidx.compose.runtime.mutableStateOf(false)
        private set

    fun load(context: Context) {
        if (loaded) return
        following = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(FOLLOW, false)
        loaded = true
        runCatching { moveOffRetired(context) }
    }

    /**
     * rc12: the icons of themes removed since (Sorbet, Polar, Afterhours, Signal; rc19: Kiln, Voltage, Modena, Grove,
     * Fizz; [PrismLooks.retired]). Their launcher
     * aliases stay in the manifest, off, showing the icon of the theme that replaces each one, so a phone that used one
     * never loses PRISM from its launcher; at the next start PRISM turns on that theme's icon and the old alias off.
     */
    internal fun moveOffRetired(context: Context) {
        val pm = context.packageManager
        PrismLooks.retired.forEach { (old, now) ->
            val gone = ComponentName(context, "dev.nostafobic.prism.Icon" + old.replaceFirstChar(Char::uppercase))
            if (pm.getComponentEnabledSetting(gone) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return@forEach
            apply(context, now)
            pm.setComponentEnabledSetting(gone, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            PrismLog.i("icon", "App icon: $old was removed, now $now")
        }
    }

    fun setFollowing(context: Context, on: Boolean) {
        load(context)
        following = on
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(FOLLOW, on).apply()
    }

    /** A question waiting to be shown: the icon of a theme just put on screen, or whether to follow day and night. */
    sealed interface Question {
        data class Match(val key: String) : Question
        data object Follow : Question
    }

    var question by androidx.compose.runtime.mutableStateOf<Question?>(null)

    /**
     * The top bar's Day, Night or Auto was tapped ([theme] "light", "dark" or "system"); [dayLook] and [nightLook] are
     * the chosen themes. Day or Night: if the icon doesn't match the theme now showing, ask (unless it follows by itself,
     * which then changes it). Auto: ask once whether the icon should follow day and night.
     */
    fun themeChosen(context: Context, theme: String, dayLook: String, nightLook: String) {
        load(context)
        if (following) return
        question = when (theme) {
            "light", "dark" -> (if (theme == "light") dayLook else nightLook).takeIf { it != current(context) }?.let { Question.Match(it) }
            else -> Question.Follow
        }
    }
}

/**
 * The icon's questions and its following (beta87), for the app's root: [shown] is the theme on screen now. While the
 * icon follows, it's changed to [shown]'s as soon as that changes (or when PRISM opens after the phone switched).
 */
@Composable
internal fun AppIconPrompts(shown: String, dayLook: String, nightLook: String) {
    val context = LocalContext.current
    val toast = LocalToast.current
    androidx.compose.runtime.LaunchedEffect(Unit) { AppIcons.load(context) }
    androidx.compose.runtime.LaunchedEffect(shown, AppIcons.following) {
        if (AppIcons.following && AppIcons.current(context) != shown) {
            AppIcons.apply(context, shown)
            toast.show("App icon now matches ${AppIcons.name(shown)}.")
        }
    }
    when (val q = AppIcons.question) {
        is AppIcons.Question.Match -> AppIconDialog(q.key, every = true) { AppIcons.question = null }
        AppIcons.Question.Follow -> AppIconFollowDialog(dayLook, nightLook) { AppIcons.question = null }
        null -> {}
    }
}

/** Choosing Auto (beta87): should the icon follow day and night by itself? Yes turns it on; Not now leaves it. */
@Composable
internal fun AppIconFollowDialog(dayLook: String, nightLook: String, done: () -> Unit) {
    val context = LocalContext.current
    GlassDialog(done, "Change the app icon with day and night?", actions = {
        GlassButton("Not now", done, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton("Yes, follow", { AppIcons.setFollowing(context, true); done() }, kind = ButtonKind.Primary)
    }) {
        // beta98 (owner: the sun, dot and moon emoji looked "very unprofessional"; chose one morphing tile).
        DayNightTile(dayLook, nightLook, 96.dp, Modifier.fillMaxWidth())
        Note("In Auto, PRISM follows the phone's dark mode. The icon can follow it too: your day theme's icon by day and your night theme's by night. It changes while PRISM is open, so after the phone switches it catches up when you next open PRISM. Turn it off any time in You → App icon.")
    }
}

/**
 * beta98: one app icon turning from the day theme's to the night theme's and back, as the phone does at dusk and dawn:
 * the night icon rises over the day one from the lower left, a soft line (the horizon) sweeping across the tile, with
 * Day and Night under it lighting in turn. No sun or moon. With reduced motion it shows the two halves, still.
 */
@Composable
internal fun DayNightTile(dayLook: String, nightLook: String, size: Dp, modifier: Modifier = Modifier) {
    val reduced = dev.nostafobic.prism.design.rememberReducedMotion()
    val turn = androidx.compose.animation.core.rememberInfiniteTransition(label = "Day and night")
    val night by turn.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(
        androidx.compose.animation.core.keyframes {
            durationMillis = 5_600
            0f at 0; 0f at 1_000 using androidx.compose.animation.core.FastOutSlowInEasing
            1f at 2_400; 1f at 3_800 using androidx.compose.animation.core.FastOutSlowInEasing
            0f at 5_200
        }), label = "Night")
    val t = if (reduced) 0.5f else night
    val shape = RoundedCornerShape(size * 0.26f)
    androidx.compose.foundation.layout.Column(modifier, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        Box(Modifier.size(size).clip(shape)
            .semantics { contentDescription = "The app icon: ${AppIcons.name(dayLook)} by day, ${AppIcons.name(nightLook)} by night" }) {
            AppIconImage(dayLook, size)
            // The night icon inside a circle growing from the lower left corner; its edge is the horizon.
            AppIconImage(nightLook, size, Modifier.drawWithContent {
                val r = t * size.toPx() * 1.5f
                if (r <= 0f) return@drawWithContent
                val circle = androidx.compose.ui.graphics.Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset(0f, this@drawWithContent.size.height), r))
                }
                clipPath(circle) { this@drawWithContent.drawContent() }
            })
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                val r = t * this.size.width * 1.5f
                val glow = (kotlin.math.sin(t * Math.PI).toFloat()).coerceIn(0f, 1f)
                if (glow > 0.02f) drawCircle(Color.White.copy(alpha = 0.55f * glow), r, androidx.compose.ui.geometry.Offset(0f, this.size.height),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.l), verticalAlignment = Alignment.CenterVertically) {
            PrismText("Day", style = Prism.type.label, color = if (t < 0.5f) PrismColors.White else PrismColors.Faint)
            PrismText("Night", style = Prism.type.label, color = if (t >= 0.5f) PrismColors.White else PrismColors.Faint)
        }
    }
}

/** [key]'s app icon as the launcher draws it: the tile (a rounded square here) and the mark over it. */
@Composable
internal fun AppIconImage(key: String, size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(size * 0.26f)
    Box(modifier.size(size).clip(shape).background(colorResource(AppIcons.tiles.getValue(key))), contentAlignment = Alignment.Center) {
        // The layer is 108 dp with the visible part the inner 72: shown 1.5 times bigger, it fills the tile as on the home screen.
        Image(painterResource(AppIcons.marks.getValue(key)), null, Modifier.fillMaxSize().scale(1.5f))
    }
}

/**
 * Asks before the icon changes (owner: "confirm before changing the icon"): the current and the new icon side by side,
 * what happens to the home screen, Keep current and Change icon. [done] closes it either way.
 */
@Composable
internal fun AppIconDialog(key: String, every: Boolean = false, done: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val now = remember { AppIcons.current(context) }
    val restoring = key == AppIcons.DEFAULT
    // beta87: asked after a Day / Night tap, it can be told to do this every time (the icon then follows by itself).
    var always by remember { mutableStateOf(false) }
    GlassDialog(done, if (restoring) "Restore the default icon?" else "Use the ${AppIcons.name(key)} icon too?", actions = {
        GlassButton("Keep current", done, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(if (restoring) "Restore" else "Change icon", {
            // An icon chosen by hand stays: following would change it straight back.
            if (!every && AppIcons.following) AppIcons.setFollowing(context, false)
            AppIcons.apply(context, key)
            if (every && always) AppIcons.setFollowing(context, true)
            done()
            toast.show(if (restoring) "PRISM has its default icon again." else "PRISM's icon is now ${AppIcons.name(key)}.")
        }, kind = ButtonKind.Primary)
    }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PrismSpace.l, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically) {
            AppIconImage(now, 56.dp)
            PrismText("→", style = Prism.type.title, color = PrismColors.Muted)
            AppIconImage(key, 64.dp)
        }
        Note("PRISM stays open and the new icon shows in a few seconds. Some launchers take the old one off the home screen: add PRISM again from the app drawer. Change it back any time in You → App icon.")
        if (every) dev.nostafobic.prism.design.ToggleRow("Do this every time", "Change the icon with Day and Night by itself, without asking.", always, { always = it })
    }
}

/**
 * You → App icon: the icon now, every theme's icon to pick from, and Restore default icon.
 *
 * rc16 (owner's example of a sectioned "You" screen, "put the prism logo in the app icon"): the icon in use stands large
 * with its name and what it's doing, then a row of icons: the one in use, your day and night themes' (the likeliest
 * picks), then the rest, with "+9" opening every icon in place (the order is kept while You is open, so nothing jumps).
 * Each icon has a whole cell to itself, six to a row (five where six would be under 48 dp), so the touch area is never
 * smaller than Android asks (rc3's grid gave each about 35 dp).
 */
@Composable
internal fun AppIconSettings() {
    val context = LocalContext.current
    var asking by remember { mutableStateOf<String?>(null) }
    // Read again after any change (here, or offered with a theme), so the chosen one moves.
    val current = remember(AppIcons.changes) { AppIcons.current(context) }
    androidx.compose.runtime.LaunchedEffect(Unit) { AppIcons.load(context) }
    val prefs by GrabStore.get(context).settings.collectAsState()
    val looks = PrismLooks.light + PrismLooks.dark
    val order = remember { iconOrder(looks.map { it.key }, current, prefs.dayLook, prefs.nightLook) }
    var all by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // The icon in use, large.
    Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.l), verticalAlignment = Alignment.CenterVertically) {
        AppIconImage(current, 64.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PrismSpace.xxs)) {
            PrismText(if (current == AppIcons.DEFAULT) "PRISM" else AppIcons.name(current), style = Prism.type.headline)
            Note(when {
                AppIcons.following -> "${AppIcons.name(prefs.dayLook)} by day, ${AppIcons.name(prefs.nightLook)} by night"
                current == AppIcons.DEFAULT -> "The default icon, on your home screen"
                else -> "On your home screen"
            })
        }
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = iconColumns(maxWidth)
        // In whole pixels (rc12), so the cells can't overrun the row.
        val cell = with(androidx.compose.ui.platform.LocalDensity.current) { (maxWidth.roundToPx() / columns).toDp() }
        val shown = if (all) order else order.take(columns - 1)
        val tiles: List<String?> = shown + null // null: the "+9" / fewer cell
        Column(Modifier.animateContentSize(androidx.compose.animation.core.spring(dampingRatio = 0.9f, stiffness = 420f))) {
            tiles.chunked(columns).forEach { row ->
                Row {
                    row.forEach { key ->
                        if (key == null) MoreIcons(all, order.size - shown.size, order.size, cell) { all = !all }
                        else IconCell(key, key == current, cell) { if (key != current) asking = key }
                    }
                }
            }
        }
    }
    // beta87: the icon can follow Day and Night by itself (asked when Auto is chosen, or "every time" after a tap).
    dev.nostafobic.prism.design.GlassDivider()
    dev.nostafobic.prism.design.ToggleRow("Change with day and night", "Your day theme's icon by day, your night theme's by night, changed while PRISM is open.",
        AppIcons.following, { on -> AppIcons.setFollowing(context, on) }, icon = R.drawable.ic_theme_auto)
    if (current != AppIcons.DEFAULT) GlassButton("Restore default icon", { asking = AppIcons.DEFAULT }, Modifier.fillMaxWidth(),
        icon = R.drawable.ic_reset, kind = ButtonKind.Secondary)
    asking?.let { key -> AppIconDialog(key) { asking = null } }
}

/** rc16: one icon's cell: the icon, a ring round the one in use. */
@Composable
private fun IconCell(key: String, chosen: Boolean, cell: Dp, onClick: () -> Unit) {
    val tile = cell * 0.82f
    val corner = RoundedCornerShape(tile * (14f / 48f))
    Box(Modifier.size(cell)
        .prismClickable(label = "${AppIcons.name(key)} icon", shape = corner, onClick = onClick)
        .semantics { selected = chosen; contentDescription = "${AppIcons.name(key)} icon" + if (chosen) ", in use" else "" },
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(tile).then(if (chosen) Modifier.border(2.dp, PrismColors.White, corner) else Modifier), contentAlignment = Alignment.Center) {
            AppIconImage(key, tile * if (chosen) 0.84f else 1f)
        }
    }
}

/** rc16: the cell after the row: "+9" opens every icon; once open, a chevron folds them away again. */
@Composable
private fun MoreIcons(open: Boolean, hidden: Int, total: Int, cell: Dp, onClick: () -> Unit) {
    val tile = cell * 0.82f
    val corner = RoundedCornerShape(tile * (14f / 48f))
    val label = if (open) "Show fewer icons" else "Show all $total icons"
    Box(Modifier.size(cell).prismClickable(label = label, shape = corner, onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(tile).clip(corner).background(PrismColors.Well), contentAlignment = Alignment.Center) {
            if (open) dev.nostafobic.prism.design.PrismIcon(R.drawable.ic_chevron, null, size = tile * 0.42f, tint = PrismColors.White,
                modifier = Modifier.graphicsLayer { rotationZ = -90f })
            else PrismText("+$hidden", style = Prism.type.label, color = PrismColors.White)
        }
    }
}

/** rc16: the icons in the order shown: the one in use, the day and night themes', then the rest as the themes go. */
internal fun iconOrder(keys: List<String>, current: String, day: String, night: String): List<String> =
    (listOf(current, day, night).filter { it in keys } + keys).distinct()

/** rc16: six icons to a row, five where six cells would be under [MinTouch]. */
internal fun iconColumns(width: Dp): Int = if (width / 6 >= dev.nostafobic.prism.design.MinTouch) 6 else 5
