package dev.nostafobic.qefto

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import dev.nostafobic.qefto.cloud.Cloud
import dev.nostafobic.qefto.cloud.CloudService
import dev.nostafobic.qefto.cloud.CloudTransfer
import dev.nostafobic.qefto.cloud.settle
import dev.nostafobic.qefto.files.FileJobService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

/**
 * 376 (N-382), the owner's crash in 375 while looking at cloud photos and deleting others: "Context.startForegroundService()
 * did not then call Service.startForeground()". Every photo that's fetched starts the cloud's service, and the last one
 * to finish stopped it whatever else was asked. A start Android had taken but not handed over yet was lost with it, and
 * Android closes an app for that. [Android] keeps Android's side of it: a service that stops for the start it knows
 * ([Service.stopSelf] with its id) stays when a newer one is on its way.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ServiceStopTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val cloud get() = Cloud.get(app)

    @Before fun start() {
        runCatching { WorkManager.getInstance(app) }.onFailure { WorkManager.initialize(app, Configuration.Builder().build()) }
        cloud.transferState.value = emptyList(); idle()
    }

    @After fun end() { cloud.transferState.value = emptyList(); idle() }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun photo(id: String, state: CloudTransfer.State) = CloudTransfer(id, "$id.jpg", upload = false, total = 10, state = state)

    /** Android's own count for one service: the starts it took, those handed over, and whether the service is still up. */
    private inner class Android<T : Service>(val service: ServiceController<T>) {
        private var taken = 0
        private var waiting = 0
        private var seen = 0
        var up = true
            private set

        fun take() { taken++; waiting++ }

        fun hand(intent: Intent? = null) {
            waiting--
            service.withIntent(intent ?: Intent()).startCommand(0, taken - waiting)
            look()
        }

        /** What a stop the service asked for does. */
        fun look() {
            idle()
            val shadow = shadowOf(service.get())
            if (!shadow.isStoppedBySelf) return
            val id = shadow.stopSelfId
            assertFalse("it stopped whatever was asked (start $taken, $waiting not handed over): Android closes Qefto", id == 0)
            if (id == seen) return
            seen = id
            if (id == taken) { assertEquals("a start was lost", 0, waiting); up = false }
        }
    }

    @Test fun aPhotoAskedForAsTheLastOneEndsIsntLostWithTheService() {
        val android = Android(Robolectric.buildService(CloudService::class.java).create())
        cloud.transferState.value = listOf(photo("a", CloudTransfer.State.Running))
        android.take(); android.hand()
        assertTrue(android.up)
        // The next photo is asked for, and Android has yet to hand its start over when the first one ends.
        android.take()
        cloud.transferState.value = listOf(photo("a", CloudTransfer.State.Done))
        android.look()
        assertTrue("the service waits for the start that's coming", android.up)
        cloud.transferState.value = listOf(photo("a", CloudTransfer.State.Done), photo("b", CloudTransfer.State.Running))
        android.hand()
        assertTrue(android.up)
        assertEquals(781, shadowOf(android.service.get()).lastForegroundNotificationId)
        cloud.transferState.value = emptyList()
        android.look()
        assertFalse("it goes once nothing moves", android.up)
    }

    @Test fun aStartHandedOverWhenAllIsDoneDoesntLeaveTheNoticeUp() {
        val android = Android(Robolectric.buildService(CloudService::class.java).create())
        cloud.transferState.value = listOf(photo("a", CloudTransfer.State.Running))
        android.take(); android.hand()
        android.take()
        cloud.transferState.value = emptyList()
        android.look()
        assertTrue(android.up)
        // Its photo was in the cache already, or gone: nothing moves any more, and nothing will say so again.
        android.hand()
        assertFalse(android.up)
    }

    @Test fun theLastTransferEndingAsksAndroidForNothing() {
        while (shadowOf(app).nextStartedService != null) Unit
        cloud.settle()
        assertNull("a stop sent as a start of its own could pass a newer start", shadowOf(app).nextStartedService)
    }

    @Test fun cancelLeavesAStartOnItsWayAlone() {
        val android = Android(Robolectric.buildService(CloudService::class.java).create())
        cloud.transferState.value = listOf(photo("a", CloudTransfer.State.Running))
        android.take(); android.hand()
        android.take(); android.take()
        android.hand(Intent("dev.nostafobic.qefto.cloud.STOP_ALL"))
        assertTrue(android.up)
        android.hand()
        assertFalse(android.up)
    }

    @Test fun downloadsAndFileJobsStopTheSameWay() {
        for (type in listOf(DownloadService::class.java, FileJobService::class.java)) {
            val android = Android(Robolectric.buildService(type).create())
            // Nothing to do, so each ends as soon as it's handed its start, with the next one already taken.
            android.take(); android.take()
            android.hand()
            assertTrue(type.simpleName, android.up)
            android.hand()
            assertFalse(type.simpleName, android.up)
        }
    }

    @Test fun aFileJobsCancelWithNothingLeftDoesntKeepItsServiceUp() {
        val android = Android(Robolectric.buildService(FileJobService::class.java).create())
        android.take(); android.take()
        android.hand()
        assertTrue(android.up)
        android.hand(Intent("dev.nostafobic.qefto.files.CANCEL"))
        assertFalse(android.up)
    }

    @Test fun androidsTimeLimitEndsTheServicesInsteadOfQefto() {
        cloud.transferState.value = listOf(photo("a", CloudTransfer.State.Running))
        val android = Android(Robolectric.buildService(CloudService::class.java).create())
        android.take(); android.hand()
        assertTrue(android.up)
        android.service.get().onTimeout(1, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        android.look()
        assertFalse(android.up)
    }
}
