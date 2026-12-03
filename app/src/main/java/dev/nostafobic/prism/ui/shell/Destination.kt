package dev.nostafobic.prism.ui.shell

import androidx.annotation.DrawableRes
import dev.nostafobic.prism.R

/** Top-level sections. Tabs appear in this order; Settings opens from the top bar. */
enum class Destination(val route: String, val label: String, @param:DrawableRes val icon: Int, val tab: Boolean = true) {
    Download("download", "Download", R.drawable.ic_download),
    Queue("queue", "Queue", R.drawable.ic_queue),
    Library("library", "Library", R.drawable.ic_library),
    Cloud("cloud", "Cloud", R.drawable.ic_cloud),
    Hub("hub", "Hub", R.drawable.ic_hub),
    Settings("settings", "Settings", R.drawable.ic_settings, tab = false);

    companion object {
        val Start = Download
        val tabs = entries.filter { it.tab }
        fun fromRoute(route: String?): Destination = entries.firstOrNull { it.route == route } ?: Start
    }
}
