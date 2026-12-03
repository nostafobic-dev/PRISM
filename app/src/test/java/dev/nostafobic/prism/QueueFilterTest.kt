package dev.nostafobic.prism

import org.junit.Assert.assertEquals
import org.junit.Test

class QueueFilterTest {
    private val plan = DownloadPlan("https://x.example/v", "t", "", false, "mp4", 1080, "", "", emptyList(), Destination())
    private val jobs = JobState.entries.associateWith { DownloadJob(plan = plan, state = it) }

    private fun shown(filter: QueueFilter) = JobState.entries.filter { filter.matches(jobs.getValue(it)) }.toSet()

    @Test fun exactlyThreeFiltersAndActiveIsTheDefault() {
        assertEquals(listOf("Active", "Done", "Failed"), QueueFilter.entries.map { it.label })
        assertEquals(QueueFilter.ACTIVE, QueueFilter.named(null))
        // A filter saved by beta04 ("ALL") must not crash or hide everything.
        assertEquals(QueueFilter.ACTIVE, QueueFilter.named("ALL"))
        assertEquals(QueueFilter.DONE, QueueFilter.named("DONE"))
    }

    @Test fun everyStateIsReachableFromExactlyOneFilter() {
        assertEquals(setOf(JobState.QUEUED, JobState.DOWNLOADING, JobState.PROCESSING), shown(QueueFilter.ACTIVE))
        assertEquals(setOf(JobState.DONE), shown(QueueFilter.DONE))
        assertEquals(setOf(JobState.FAILED, JobState.CANCELLED), shown(QueueFilter.FAILED))
        JobState.entries.forEach { state -> assertEquals("$state", 1, QueueFilter.entries.count { it.matches(jobs.getValue(state)) }) }
    }

    @Test fun scheduledJobsAreActive() {
        val scheduled = DownloadJob(plan = plan.copy(notBefore = Long.MAX_VALUE, wifiOnly = true))
        assertEquals(true, QueueFilter.ACTIVE.matches(scheduled))
    }
}
