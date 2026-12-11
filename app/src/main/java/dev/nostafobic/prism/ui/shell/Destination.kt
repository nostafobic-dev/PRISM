package dev.nostafobic.prism.ui.shell

import androidx.annotation.DrawableRes
import dev.nostafobic.prism.R

/**
 * PRISM's sides (N-39): like the faces of a prism, each is its own small app with its own tabs and settings.
 * The top bar's side button turns between them.
 */
enum class Side(val key: String, val title: String, val tagline: String, @param:DrawableRes val icon: Int) {
    Media("media", "Media", "Download, queue and play", R.drawable.ic_download),
    Hub("hub", "Hub", "Share with devices nearby", R.drawable.ic_hub),
    Cloud("cloud", "Cloud", "Your Telegram, encrypted", R.drawable.ic_cloud),
    Files("files", "Files", "Manage and clean this phone", R.drawable.ic_folder);

    val tabs: List<Destination> get() = Destination.entries.filter { it.side == this }
    val home: Destination get() = tabs.first()

    companion object {
        fun of(key: String?): Side = entries.firstOrNull { it.key == key } ?: Media
    }
}

/** Every tab of every side, in the order the tab bar shows them. */
enum class Destination(val route: String, val label: String, @param:DrawableRes val icon: Int, val side: Side) {
    Download("download", "Download", R.drawable.ic_download, Side.Media),
    Queue("queue", "Queue", R.drawable.ic_queue, Side.Media),
    Library("library", "Library", R.drawable.ic_library, Side.Media),
    MediaSettings("media-settings", "Settings", R.drawable.ic_settings, Side.Media),

    Hub("hub", "Hub", R.drawable.ic_hub, Side.Hub),
    HubShare("hub-share", "Share", R.drawable.ic_share, Side.Hub),
    // beta59 (owner): Broadcast took the Devices tab's place; devices and remote access moved into the Hub tab.
    HubBroadcast("hub-broadcast", "Broadcast", R.drawable.ic_cast, Side.Hub),
    // beta94 (owner: the Glass tab bar squeezed five tabs; "put the clipboard tab in share tab"): Clipboard is Share's third view.
    HubSettings("hub-settings", "Settings", R.drawable.ic_settings, Side.Hub),

    Cloud("cloud", "Files", R.drawable.ic_cloud, Side.Cloud),
    CloudSearch("cloud-search", "Search", R.drawable.ic_search, Side.Cloud),
    CloudBackup("cloud-backup", "Backup", R.drawable.ic_backup, Side.Cloud),
    CloudSettings("cloud-settings", "Settings", R.drawable.ic_settings, Side.Cloud),

    Files("files", "Browse", R.drawable.ic_folder, Side.Files),
    FilesSearch("files-search", "Search", R.drawable.ic_search, Side.Files),
    FilesClean("files-clean", "Clean", R.drawable.ic_clean, Side.Files),
    FilesApps("files-apps", "Apps", R.drawable.ic_apps, Side.Files),
    FilesSettings("files-settings", "Settings", R.drawable.ic_settings, Side.Files);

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
