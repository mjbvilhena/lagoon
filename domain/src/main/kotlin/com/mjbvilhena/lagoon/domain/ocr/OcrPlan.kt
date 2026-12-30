package com.mjbvilhena.lagoon.domain.ocr

import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.ItemType

const val OCR_PAGE_CAP = 50

const val OCR_IMAGE_BYTE_CAP = 20_000_000L

const val OCR_PENDING = "pending"

const val OCR_FAILED = "failed"

const val OCR_RETRY = "Retry"

const val OCR_NOT_RECOGNIZED = "not recognized"

enum class OcrStatus {
    NONE,
    PENDING,
    FAILED,
    DONE,
    NOT_RECOGNIZED,
}

data class OcrPage(
    val attachmentId: String,
    val pageIndex: Int,
    val imageBytes: Int,
    val hasTextLayer: Boolean,
    val skippedByCap: Boolean = false,
)

data class OcrPlan(
    val recognize: List<OcrPage>,
    val skippedTextLayer: List<OcrPage>,
    val notRecognized: List<OcrPage>,
)

fun needsOcr(item: Item): Boolean =
    item.attachments.isNotEmpty() &&
        (item.type == ItemType.IMAGE || item.type == ItemType.PDF || item.attachments.isNotEmpty())

/**
 * Pages with a text layer stay with US-04 and are not recognized again.
 * The job stops at 50 pages and 20 MB of image bytes. The rest is not recognized.
 */
fun planOcr(pages: List<OcrPage>): OcrPlan {
    val recognize = mutableListOf<OcrPage>()
    val skipped = mutableListOf<OcrPage>()
    val leftover = mutableListOf<OcrPage>()
    var usedPages = 0
    var usedBytes = 0L
    var capped = false
    pages.forEach { page ->
        if (page.hasTextLayer) {
            skipped += page
            return@forEach
        }
        val nextBytes = usedBytes + page.imageBytes.coerceAtLeast(0)
        if (page.skippedByCap || capped || usedPages >= OCR_PAGE_CAP || nextBytes > OCR_IMAGE_BYTE_CAP) {
            capped = true
            leftover += page
            return@forEach
        }
        recognize += page
        usedPages += 1
        usedBytes = nextBytes
    }
    return OcrPlan(recognize = recognize, skippedTextLayer = skipped, notRecognized = leftover)
}

fun recognizedText(parts: List<String>): String? {
    val text =
        parts
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    return text.takeIf { it.isNotEmpty() }
}

fun interface TextRecognizer {
    fun recognize(image: ByteArray): String
}

interface OcrAcceptance {
    fun accepted(): Boolean
}

interface AttachmentBytes {
    fun read(attachmentId: String): ByteArray?

    fun write(
        attachmentId: String,
        bytes: ByteArray,
    )

    fun delete(attachmentId: String) = Unit

    fun deleteAll() = Unit
}

interface OcrScheduler {
    fun enqueue(itemId: String)

    fun cancelAll() = Unit
}

interface OcrStatusStore {
    fun status(itemId: String): OcrStatus

    fun setStatus(
        itemId: String,
        status: OcrStatus,
    )

    fun clear(itemId: String) = Unit

    fun clearAll() = Unit
}

fun interface PdfPages {
    fun pages(
        attachmentId: String,
        pdf: ByteArray,
        budget: OcrRenderBudget,
    ): List<RenderedPage>
}

data class RenderedPage(
    val pageIndex: Int,
    val image: ByteArray,
    val hasTextLayer: Boolean,
    val skippedByCap: Boolean = false,
)

/** Remaining scanned pages and image bytes the renderer may still produce. */
class OcrRenderBudget(
    var pagesLeft: Int = OCR_PAGE_CAP,
    var bytesLeft: Long = OCR_IMAGE_BYTE_CAP,
) {
    fun canRender(imageBytes: Int): Boolean = pagesLeft > 0 && imageBytes.toLong() <= bytesLeft

    fun take(
        pages: Int,
        imageBytes: Int,
    ) {
        pagesLeft -= pages
        bytesLeft -= imageBytes.toLong().coerceAtLeast(0)
    }
}
