package dev.nostafobic.prism

import org.junit.Assert.assertEquals
import org.junit.Test

class PrismIntroTest {
    private val events = mutableListOf<String>()
    private val handoff = IntroHandoff({ events.add("prepare") }, { events.add("finish") })

    @Test fun normalCompletionRevealsPreparedAppOnce() {
        handoff.prepare()
        handoff.prepare()
        handoff.finish()
        handoff.finish()
        assertEquals(listOf("prepare", "finish"), events)
    }

    @Test fun decoderFailureStillOpensAppAndIgnoresLateEvents() {
        handoff.finish()
        handoff.prepare()
        handoff.finish()
        assertEquals(listOf("prepare", "finish"), events)
    }

    @Test fun replacingActivityDiscardsItsPendingDecoderCallbacks() {
        handoff.dispose()
        handoff.prepare()
        handoff.finish()
        assertEquals(emptyList<String>(), events)
    }
}
