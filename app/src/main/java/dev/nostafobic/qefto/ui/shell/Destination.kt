package dev.nostafobic.qefto.ui.shell

import androidx.annotation.DrawableRes
import dev.nostafobic.qefto.R
import dev.nostafobic.qefto.design.msg
import dev.nostafobic.qefto.design.tr

/**
 * QEFTO's sides (N-39): like the faces of a qefto, each is its own small app with its own tabs and settings.
 * The top bar's side button turns between them.
 */
enum class Side(val key: String, private val called: String, private val line: String, @param:DrawableRes val icon: Int) {
    Media("media", msg("Media"), msg("Download, queue and play"), R.drawable.ic_download),
    Hub("hub", msg("Hub"), msg("Share with devices nearby"), R.drawable.ic_hub),
    Cloud("cloud", msg("Cloud"), msg("Your Telegram, encrypted"), R.drawable.ic_cloud),
    Files("files", msg("Files"), msg("Manage and clean this phone"), R.drawable.ic_folder);

    /** Its name and what it's for, in the chosen language. */
    val title: String get() = tr(called)
    val tagline: String get() = tr(line)

    val tabs: List<Destination> get() = Destination.entries.filter { it.side == this && it.tab }
    val home: Destination get() = tabs.first()
    /** This side's part of the one Settings page (N-367), opened over its tabs. */
    val settings: Destination get() = Destination.entries.first { it.side == this && !it.tab && !it.transfers }
    /** The one Transfers page (N-407), opened over this side's tabs from the top bar's marks. */
    val transfers: Destination get() = Destination.entries.first { it.side == this && it.transfers }

    companion object {
        fun of(key: String?): Side = entries.firstOrNull { it.key == key } ?: Media
    }
}

/**
 * Every tab of every side, in the order the tab bar shows them. The checkup's E11 (N-367): Settings isn't a tab any more
 * ([tab] false) but one page with the four sides' settings behind a switch, opened from You; each side keeps its own way
 * in (a tip, the account card, a place saved by an older build), which opens the page at that side.
 */
enum class Destination(val route: String, private val called: String, @param:DrawableRes val icon: Int, val side: Side, val tab: Boolean = true) {
    Download("download", msg("Download"), R.drawable.ic_download, Side.Media),
    Queue("queue", msg("Queue"), R.drawable.ic_queue, Side.Media),
    Library("library", msg("Library"), R.drawable.ic_library, Side.Media),
    MediaSettings("media-settings", msg("Settings"), R.drawable.ic_settings, Side.Media, tab = false),
    // 2.1.1 (N-407): everything on its way, on every side; as Settings, each side has its way in, so Back returns there.
    MediaTransfers("media-transfers", msg("Transfers"), R.drawable.ic_transfers, Side.Media, tab = false),

    Hub("hub", msg("Hub"), R.drawable.ic_hub, Side.Hub),
    HubShare("hub-share", msg("Share"), R.drawable.ic_share, Side.Hub),
    // beta59 (owner): Broadcast took the Devices tab's place; devices and remote access moved into the Hub tab.
    HubBroadcast("hub-broadcast", msg("Broadcast"), R.drawable.ic_cast, Side.Hub),
    // beta94 (owner: the Glass tab bar squeezed five tabs; "put the clipboard tab in share tab"): Clipboard is Share's third view.
    HubSettings("hub-settings", msg("Settings"), R.drawable.ic_settings, Side.Hub, tab = false),
    HubTransfers("hub-transfers", msg("Transfers"), R.drawable.ic_transfers, Side.Hub, tab = false),

    // The checkup's E6: it was "Files", which is also the name of a side.
    Cloud("cloud", msg("Cloud"), R.drawable.ic_cloud, Side.Cloud),
    CloudSearch("cloud-search", msg("Search"), R.drawable.ic_search, Side.Cloud),
    CloudBackup("cloud-backup", msg("Backup"), R.drawable.ic_backup, Side.Cloud),
    CloudSettings("cloud-settings", msg("Settings"), R.drawable.ic_settings, Side.Cloud, tab = false),
    CloudTransfers("cloud-transfers", msg("Transfers"), R.drawable.ic_transfers, Side.Cloud, tab = false),

    Files("files", msg("Browse"), R.drawable.ic_folder, Side.Files),
    FilesSearch("files-search", msg("Search"), R.drawable.ic_search, Side.Files),
    FilesClean("files-clean", msg("Clean"), R.drawable.ic_clean, Side.Files),
    FilesApps("files-apps", msg("Apps"), R.drawable.ic_apps, Side.Files),
    FilesSettings("files-settings", msg("Settings"), R.drawable.ic_settings, Side.Files, tab = false),
    FilesTransfers("files-transfers", msg("Transfers"), R.drawable.ic_transfers, Side.Files, tab = false);

    /** One of the ways into the Transfers page. */
    val transfers: Boolean get() = route.endsWith("-transfers")

    /** Its name in the chosen language. */
    val label: String get() = tr(called)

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
