package dev.nostafobic.prism

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Audit F-05: stopping the hub cancels every hub-started job without blocking the caller. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HubLifecycleTest {
    @Test fun closeCancelsTrackedJobsAndReturnsImmediately() {
        val runtime = HubRuntime(RuntimeEnvironment.getApplication(), port = 0)
        val cancelled = mutableListOf<String>()
        val doneA = runtime.register("download-a") { cancelled += "a" }
        runtime.register("convert-b") { cancelled += "b" }
        doneA()
        val started = System.nanoTime()
        runtime.close()
        assertTrue((System.nanoTime() - started) / 1_000_000 < 500)
        assertEquals(listOf("b"), cancelled)
        runtime.close()
        assertEquals(listOf("b"), cancelled)
    }

    @Test fun jobsRegisteredAfterCloseAreCancelledAtOnce() {
        val runtime = HubRuntime(RuntimeEnvironment.getApplication(), port = 0)
        runtime.close()
        var stopped = false
        runtime.register("late") { stopped = true }
        assertTrue(stopped)
    }
}
