package com.mjbvilhena.lagoon.domain.topic

import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TopicPolicyTest {
    @Test
    fun aSensitiveItemIsExcludedAndAJobWaitsForQuickAdd() {
        val ordinary = sample(sensitive = false)
        val sensitive = sample(sensitive = true)
        assertTrue(maySendTopicCall(ordinary))
        assertFalse(maySendTopicCall(sensitive))
        assertFalse(topicJobMayStart(quickAddOpen = true))
        assertTrue(topicJobMayStart(quickAddOpen = false))
        val jobs = MemoryTopicJobs()
        considerTopicJob(ordinary, jobs, quickAddOpen = true)
        assertFalse(jobs.queued(ordinary.id.value))
        considerTopicJob(ordinary, jobs, quickAddOpen = false)
        assertTrue(jobs.queued(ordinary.id.value))
        considerTopicJob(sensitive, jobs, quickAddOpen = false)
        assertFalse(jobs.queued(sensitive.id.value))
    }

    @Test
    fun markingSensitiveLaterCancelsTheQueuedJobAndSaysSentContentCannotBeRecalled() {
        val item = sample(sensitive = false)
        val jobs = MemoryTopicJobs()
        jobs.queue(item.id.value)
        jobs.markSent(item.id.value)
        jobs.queue(item.id.value)
        val marked = markSensitiveLater(item.copy(sensitive = true), jobs)
        assertTrue(marked.cancelledQueuedJob)
        assertFalse(jobs.queued(item.id.value))
        assertEquals(CONTENT_ALREADY_SENT, marked.notice)
        val neverSent = MemoryTopicJobs()
        neverSent.queue("other")
        val quiet = markSensitiveLater(item.copy(id = item.id, sensitive = true), neverSent)
        assertNull(quiet.notice)
    }

    private fun sample(sensitive: Boolean) =
        createItem(
            ItemIds(emptySet()),
            ItemType.NOTE,
            "Ferry",
            "body",
            now = 1_000L,
            draw = { if (sensitive) "secret" else "open" },
            sensitive = sensitive,
        )
}
