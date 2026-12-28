package com.mjbvilhena.lagoon.domain.topic

import com.mjbvilhena.lagoon.domain.item.Item

/** UX copy for an item that was already sent and is then marked sensitive. */
const val CONTENT_ALREADY_SENT = "Content already sent cannot be recalled."

/** Sensitive items are never sent. There is no per-item topics opt-out. */
fun maySendTopicCall(item: Item): Boolean = !item.sensitive && !item.inTrash

/**
 * A topic job waits until the quick-add row has closed, so a sensitive mark
 * on that row is seen first.
 */
fun topicJobMayStart(quickAddOpen: Boolean): Boolean = !quickAddOpen

interface TopicJobs {
    fun queued(itemId: String): Boolean

    fun queue(itemId: String)

    fun cancel(itemId: String)

    fun markSent(itemId: String)

    fun wasSent(itemId: String): Boolean
}

class MemoryTopicJobs : TopicJobs {
    private val queued = LinkedHashSet<String>()
    private val sent = LinkedHashSet<String>()

    override fun queued(itemId: String): Boolean = itemId in queued

    override fun queue(itemId: String) {
        queued.add(itemId)
    }

    override fun cancel(itemId: String) {
        queued.remove(itemId)
    }

    override fun markSent(itemId: String) {
        queued.remove(itemId)
        sent.add(itemId)
    }

    override fun wasSent(itemId: String): Boolean = itemId in sent
}

data class MarkedSensitive(
    val item: Item,
    val cancelledQueuedJob: Boolean,
    val notice: String?,
)

/**
 * Future topic calls stop. A queued job is cancelled and never sent.
 * Content already sent cannot be recalled.
 */
fun markSensitiveLater(
    item: Item,
    jobs: TopicJobs,
): MarkedSensitive {
    val cancelled = jobs.queued(item.id.value)
    jobs.cancel(item.id.value)
    val notice = if (jobs.wasSent(item.id.value)) CONTENT_ALREADY_SENT else null
    return MarkedSensitive(
        item = item,
        cancelledQueuedJob = cancelled,
        notice = notice,
    )
}

fun considerTopicJob(
    item: Item,
    jobs: TopicJobs,
    quickAddOpen: Boolean,
) {
    if (!topicJobMayStart(quickAddOpen)) {
        return
    }
    if (!maySendTopicCall(item)) {
        jobs.cancel(item.id.value)
        return
    }
    jobs.queue(item.id.value)
}
