package dev.nostafobic.qefto.ui.shell

import androidx.annotation.DrawableRes
import dev.nostafobic.qefto.R

/**
 * QEFTO's sides (N-39): like the faces of a qefto, each is its own small app with its own tabs and settings.
 * The top bar's side button turns between them.
 */
enum class Side(val key: String, val title: String, val tagline: String, @param:DrawableRes val icon: Int) {
    Media("media", "Media", "Download, queue and play", R.drawable.ic_download),
    Hub("hub", "Hub", "Share with devices nearby", R.drawable.ic_hub),
    Cloud("cloud", "Cloud", "Your Telegram, encrypted", R.drawable.ic_cloud),
    Files("files", "Files", "Manage and clean this phone", R.drawable.ic_folder);

    val tabs: List<Destination> get() = Destination.entries.filter { it.side == this && it.tab }
    val home: Destination get() = tabs.first()
    /** This side's part of the one Settings page (N-367), opened over its tabs. */
    val settings: Destination get() = Destination.entries.first { it.side == this && !it.tab }

    companion object {
        fun of(key: String?): Side = entries.firstOrNull { it.key == key } ?: Media
    }
}

/**
 * Every tab of every side, in the order the tab bar shows them. The checkup's E11 (N-367): Settings isn't a tab any more
 * ([tab] false) but one page with the four sides' settings behind a switch, opened from You; each side keeps its own way
 * in (a tip, the account card, a place saved by an older build), which opens the page at that side.
 */
enum class Destination(val route: String, val label: String, @param:DrawableRes val icon: Int, val side: Side, val tab: Boolean = true) {
    Download("download", "Download", R.drawable.ic_download, Side.Media),
    Queue("queue", "Queue", R.drawable.ic_queue, Side.Media),
    Library("library", "Library", R.drawable.ic_library, Side.Media),
    MediaSettings("media-settings", "Settings", R.drawable.ic_settings, Side.Media, tab = false),

    Hub("hub", "Hub", R.drawable.ic_hub, Side.Hub),
    HubShare("hub-share", "Share", R.drawable.ic_share, Side.Hub),
    // beta59 (owner): Broadcast took the Devices tab's place; devices and remote access moved into the Hub tab.
    HubBroadcast("hub-broadcast", "Broadcast", R.drawable.ic_cast, Side.Hub),
    // beta94 (owner: the Glass tab bar squeezed five tabs; "put the clipboard tab in share tab"): Clipboard is Share's third view.
    HubSettings("hub-settings", "Settings", R.drawable.ic_settings, Side.Hub, tab = false),

    // The checkup's E6: it was "Files", which is also the name of a side.
    Cloud("cloud", "Cloud", R.drawable.ic_cloud, Side.Cloud),
    CloudSearch("cloud-search", "Search", R.drawable.ic_search, Side.Cloud),
    CloudBackup("cloud-backup", "Backup", R.drawable.ic_backup, Side.Cloud),
    CloudSettings("cloud-settings", "Settings", R.drawable.ic_settings, Side.Cloud, tab = false),

    Files("files", "Browse", R.drawable.ic_folder, Side.Files),
    FilesSearch("files-search", "Search", R.drawable.ic_search, Side.Files),
    FilesClean("files-clean", "Clean", R.drawable.ic_clean, Side.Files),
    FilesApps("files-apps", "Apps", R.drawable.ic_apps, Side.Files),
    FilesSettings("files-settings", "Settings", R.drawable.ic_settings, Side.Files, tab = false);

    companion object {
        val Start = Download
        /** The Devices tab (before beta59) is now part of the Hub tab; the Clipboard tab (before beta94) part of Share. */
        fun fromRoute(route: String?): Destination = when (route) {
            "hub-devices" -> Hub
            "hub-clipboard" -> HubShare
            else -> entries.firstOrNull { it.route == route } ?: Start
        }
    }
}
