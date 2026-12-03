package dev.nostafobic.prism

import dev.nostafobic.prism.ui.shell.Destination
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
    }

    @Test fun tabsAreDownloadQueueLibraryVaultHub() {
        assertEquals(listOf("Download", "Queue", "Library", "Vault", "Hub"), Destination.tabs.map { it.label })
        assertEquals(Destination.Vault, Destination.fromRoute("vault"))
        // The removed Tools section must not be reachable, even from a route saved before the update.
        assertEquals(Destination.Start, Destination.fromRoute("tools"))
    }

    @Test fun pickerRequestSurvivesEncoding() {
        val request = PickerRequest(send = false, private = true, recipient = "")
        assertEquals(request, PickerRequest.decode(request.encode()))
        assertEquals(null, PickerRequest.decode(null))
    }
}
