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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import dev.nostafobic.prism.design.SectionTitle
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
        "light" to R.color.prism_icon_tile, "dark" to R.color.prism_icon_tile_dark, "sorbet" to R.color.prism_icon_tile_sorbet,
        "crema" to R.color.prism_icon_tile_crema, "linen" to R.color.prism_icon_tile_linen, "matcha" to R.color.prism_icon_tile_matcha,
        "kiln" to R.color.prism_icon_tile_kiln, "polar" to R.color.prism_icon_tile_polar, "afterhours" to R.color.prism_icon_tile_afterhours,
        "signal" to R.color.prism_icon_tile_signal, "voltage" to R.color.prism_icon_tile_voltage,
    )
    val marks = mapOf(
        "light" to R.drawable.ic_prism_launcher, "dark" to R.drawable.ic_prism_launcher_dark, "sorbet" to R.drawable.ic_prism_launcher_sorbet,
        "crema" to R.drawable.ic_prism_launcher_crema, "linen" to R.drawable.ic_prism_launcher_linen, "matcha" to R.drawable.ic_prism_launcher_matcha,
        "kiln" to R.drawable.ic_prism_launcher_kiln, "polar" to R.drawable.ic_prism_launcher_polar, "afterhours" to R.drawable.ic_prism_launcher_afterhours,
        "signal" to R.drawable.ic_prism_launcher_signal, "voltage" to R.drawable.ic_prism_launcher_voltage,
    )

    fun name(key: String): String = PrismLooks.of(key).name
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
internal fun AppIconDialog(key: String, done: () -> Unit) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val now = remember { AppIcons.current(context) }
    val restoring = key == AppIcons.DEFAULT
    GlassDialog(done, if (restoring) "Restore the default icon?" else "Use the ${AppIcons.name(key)} icon too?", actions = {
        GlassButton("Keep current", done, icon = R.drawable.ic_close, kind = ButtonKind.Quiet)
        GlassButton(if (restoring) "Restore" else "Change icon", {
            AppIcons.apply(context, key)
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
    }
}

/** You → App icon: the icon now, every theme's icon to pick from, and Restore default icon. */
@Composable
internal fun AppIconSettings() {
    val context = LocalContext.current
    var asking by remember { mutableStateOf<String?>(null) }
    // Read again after any change (here, or offered with a theme), so the chosen one moves.
    val current = remember(AppIcons.changes) { AppIcons.current(context) }
    SectionTitle("App icon", if (current == AppIcons.DEFAULT) "Default" else AppIcons.name(current))
    Column(verticalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
        listOf(PrismLooks.light, PrismLooks.dark).forEach { looks ->
            Row(horizontalArrangement = Arrangement.spacedBy(PrismSpace.s)) {
                looks.forEach { look: PrismLook ->
                    val chosen = look.key == current
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                        // The one in use has a ring, as the chosen theme chips do.
                        .then(if (chosen) Modifier.border(2.dp, PrismColors.White, RoundedCornerShape(14.dp)) else Modifier)
                        .prismClickable(label = "${look.name} icon", shape = RoundedCornerShape(14.dp)) { if (!chosen) asking = look.key }
                        .semantics { selected = chosen; contentDescription = "${look.name} icon" + if (chosen) ", in use" else "" },
                        contentAlignment = Alignment.Center) {
                        AppIconImage(look.key, if (chosen) 44.dp else 38.dp)
                    }
                }
            }
        }
    }
    if (current != AppIcons.DEFAULT) GlassButton("Restore default icon", { asking = AppIcons.DEFAULT }, Modifier.fillMaxWidth(),
        icon = R.drawable.ic_reset, kind = ButtonKind.Secondary)
    asking?.let { key -> AppIconDialog(key) { asking = null } }
}
