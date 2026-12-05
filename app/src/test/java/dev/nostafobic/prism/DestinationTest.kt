package dev.nostafobic.prism

import dev.nostafobic.prism.ui.shell.Destination
import dev.nostafobic.prism.ui.shell.Side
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
        // beta59: the Devices tab became part of the Hub tab.
        assertEquals(Destination.Hub, Destination.fromRoute("hub-devices"))
    }

    @Test fun everySideHasItsOwnTabsEndingInSettings() {
        assertEquals(listOf("download", "queue", "library", "media-settings"), Side.Media.tabs.map { it.route })
        assertEquals(listOf("hub", "hub-share", "hub-broadcast", "hub-clipboard", "hub-settings"), Side.Hub.tabs.map { it.route })
        assertEquals(listOf("cloud", "cloud-search", "cloud-backup", "cloud-settings"), Side.Cloud.tabs.map { it.route })
        assertEquals(listOf("files", "files-search", "files-clean", "files-apps", "files-settings"), Side.Files.tabs.map { it.route })
        Side.entries.forEach { side ->
            assertEquals(side.tabs.first(), side.home)
            assertEquals("Settings", side.tabs.last().label)
        }
        assertEquals(Side.Media, Side.of("nope"))
    }

    @Test fun queueAndLibraryLookDifferent() {
        assert(Destination.Queue.icon != Destination.Library.icon)
    }

    @Test fun pickerRequestSurvivesEncoding() {
        val request = PickerRequest(send = false, private = true, recipient = "")
        assertEquals(request, PickerRequest.decode(request.encode()))
        assertEquals(null, PickerRequest.decode(null))
    }
}
