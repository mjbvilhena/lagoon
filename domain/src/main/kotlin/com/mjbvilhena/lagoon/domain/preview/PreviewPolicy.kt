package com.mjbvilhena.lagoon.domain.preview

import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.share.isTokenLooking

const val PREVIEW_ASK = "Enable the preview for this link?"

const val PREVIEW_YES = "Yes"

const val PREVIEW_NO = "No"

const val FETCH_PREVIEW = "Fetch preview"

const val PREVIEW_IMAGE = "Preview"

enum class PreviewChoice {
    UNANSWERED,
    DECLINED,
    CONFIRMED,
}

interface PreviewChoices {
    fun choice(itemId: String): PreviewChoice

    fun setChoice(
        itemId: String,
        choice: PreviewChoice,
    )
}

class MemoryPreviewChoices : PreviewChoices {
    private val stored = LinkedHashMap<String, PreviewChoice>()

    override fun choice(itemId: String): PreviewChoice = stored[itemId] ?: PreviewChoice.UNANSWERED

    override fun setChoice(
        itemId: String,
        choice: PreviewChoice,
    ) {
        stored[itemId] = choice
    }
}

data class PreviewFetchResult(
    val ok: Boolean,
    val body: ByteArray = ByteArray(0),
    val finalUrl: String? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PreviewFetchResult) return false
        return ok == other.ok && body.contentEquals(other.body) && finalUrl == other.finalUrl
    }

    override fun hashCode(): Int {
        var result = ok.hashCode()
        result = 31 * result + body.contentHashCode()
        result = 31 * result + (finalUrl?.hashCode() ?: 0)
        return result
    }
}

fun interface PreviewFetcher {
    fun fetch(url: String): PreviewFetchResult
}

object RefusingPreviewFetcher : PreviewFetcher {
    override fun fetch(url: String): PreviewFetchResult = PreviewFetchResult(ok = false)
}

fun previewStartsFoggy(
    url: String?,
    sensitive: Boolean,
): Boolean {
    if (sensitive) {
        return true
    }
    if (url.isNullOrBlank()) {
        return false
    }
    if (!allowedPreviewScheme(url) || httpsPreviewUrl(url) == null) {
        return true
    }
    if (isTokenLooking(url)) {
        return true
    }
    return skippedUrlHost(hostOf(url))
}

fun previewConfirmed(
    item: Item,
    choice: PreviewChoice,
): Boolean = choice == PreviewChoice.CONFIRMED || !needsPreviewConfirm(item)

fun needsPreviewConfirm(item: Item): Boolean {
    val url = item.sourceUrl ?: return false
    return item.type == ItemType.LINK && isTokenLooking(url)
}

/**
 * Automatic enrichment, snapshot, and preview stay off until the token-looking
 * confirm, and they never run for a sensitive item.
 */
fun mayAutoFetchPreview(
    item: Item,
    choice: PreviewChoice,
    quickAddOpen: Boolean,
): Boolean {
    if (quickAddOpen) {
        return false
    }
    return mayFetchPreview(item, choice, userRequested = false)
}

fun mayFetchPreview(
    item: Item,
    choice: PreviewChoice,
    userRequested: Boolean,
): Boolean {
    if (item.sensitive || item.inTrash || item.type != ItemType.LINK) {
        return false
    }
    val url = item.sourceUrl ?: return false
    if (url.isBlank()) {
        return false
    }
    if (userRequested) {
        return true
    }
    return previewConfirmed(item, choice)
}

fun enrichmentMayStart(
    item: Item,
    choice: PreviewChoice,
    quickAddOpen: Boolean,
): Boolean = mayAutoFetchPreview(item, choice, quickAddOpen)

fun snapshotMayStart(
    item: Item,
    choice: PreviewChoice,
    quickAddOpen: Boolean,
): Boolean = mayAutoFetchPreview(item, choice, quickAddOpen)

fun askEnablePreview(
    item: Item,
    choice: PreviewChoice,
): Boolean =
    item.foggyPreview &&
        !item.sensitive &&
        needsPreviewConfirm(item) &&
        choice == PreviewChoice.UNANSWERED

fun showFetchPreview(
    item: Item,
    choice: PreviewChoice,
): Boolean {
    if (!item.foggyPreview || item.sensitive || item.type != ItemType.LINK) {
        return false
    }
    if (askEnablePreview(item, choice)) {
        return true
    }
    return true
}
