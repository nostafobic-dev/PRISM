package dev.nostafobic.qefto

import dev.nostafobic.qefto.ui.shell.Destination
import dev.nostafobic.qefto.ui.shell.Side
import org.junit.Assert.assertEquals
import org.junit.Test

class DestinationTest {
    @Test fun routesAreUnique() {
        val routes = Destination.entries.map { it.route }
        assertEquals(routes.size, routes.toSet().size)
    }

    @Test fun unknownOrMissingRouteFallsBackToStart() {
        assertEquals(Destination.Start, Destination.fromRoute(null))
        assertEquals(Destination.Start, Destination.fromRoute("nope"))
        assertEquals(Destination.Hub, Destination.fromRoute("hub"))
        assertEquals(Destination.HubShare, Destination.fromRoute("hub-clipboard")) // beta94: the old Clipboard tab opens Share
        // beta59: the Devices tab became part of the Hub tab.
        assertEquals(Destination.Hub, Destination.fromRoute("hub-devices"))
    }

    /** N-367 (the checkup's E11): Settings is one page opened from You, not a tab; each side still has its own way in. */
    @Test fun everySideHasItsOwnTabsAndItsPartOfTheSettings() {
        assertEquals(listOf("download", "queue", "library"), Side.Media.tabs.map { it.route })
        assertEquals(listOf("hub", "hub-share", "hub-broadcast"), Side.Hub.tabs.map { it.route }) // beta94: Clipboard is in Share
        assertEquals(listOf("cloud", "cloud-search", "cloud-backup"), Side.Cloud.tabs.map { it.route })
        assertEquals(listOf("files", "files-search", "files-clean", "files-apps"), Side.Files.tabs.map { it.route })
        Side.entries.forEach { side ->
            assertEquals(side.tabs.first(), side.home)
            assertEquals("Settings", side.settings.label)
            assertEquals("a place saved by an older build still opens", side.settings, Destination.fromRoute("${side.key}-settings"))
        }
        assertEquals(Side.Media, Side.of("nope"))
    }

    @Test fun queueAndLibraryLookDifferent() {
        assert(Destination.Queue.icon != Destination.Library.icon)
    }
}
