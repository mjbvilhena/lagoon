package com.mjbvilhena.lagoon.data.ocr

import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.ItemId
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.ocr.AttachmentBytes
import com.mjbvilhena.lagoon.domain.ocr.OcrAcceptance
import com.mjbvilhena.lagoon.domain.ocr.OcrPage
import com.mjbvilhena.lagoon.domain.ocr.OcrRenderBudget
import com.mjbvilhena.lagoon.domain.ocr.OcrStatus
import com.mjbvilhena.lagoon.domain.ocr.OcrStatusStore
import com.mjbvilhena.lagoon.domain.ocr.PdfPages
import com.mjbvilhena.lagoon.domain.ocr.RenderedPage
import com.mjbvilhena.lagoon.domain.ocr.TextRecognizer
import com.mjbvilhena.lagoon.domain.ocr.needsOcr
import com.mjbvilhena.lagoon.domain.ocr.planOcr
import com.mjbvilhena.lagoon.domain.ocr.recognizedText

class OcrJob(
    private val store: ItemStore,
    private val attachments: AttachmentBytes,
    private val recognizer: TextRecognizer,
    private val pdfPages: PdfPages,
    private val acceptance: OcrAcceptance,
    private val statuses: OcrStatusStore,
    private val clock: () -> Long,
) {
    fun run(itemId: String): OcrStatus {
        val item = store.item(ItemId(itemId)) ?: return OcrStatus.NONE
        if (!needsOcr(item) || item.inTrash) {
            return OcrStatus.NONE
        }
        if (!acceptance.accepted()) {
            return statuses.status(itemId)
        }
        writeStatus(itemId, OcrStatus.PENDING)
        return try {
            finish(item)
        } catch (error: Exception) {
            writeStatus(itemId, OcrStatus.FAILED)
            if (permanent(error)) {
                throw PermanentOcrFailure(error)
            }
            OcrStatus.FAILED
        } catch (_: OutOfMemoryError) {
            writeStatus(itemId, OcrStatus.FAILED)
            OcrStatus.FAILED
        }
    }

    private fun writeStatus(
        itemId: String,
        status: OcrStatus,
    ) {
        if (store.item(ItemId(itemId)) == null) {
            statuses.clear(itemId)
            return
        }
        statuses.setStatus(itemId, status)
    }

    private fun finish(item: Item): OcrStatus {
        val rendered = renderedPages(item)
        val pages = pagesOf(item, rendered)
        val plan = planOcr(pages)
        val parts =
            plan.recognize.map { page ->
                val image = imageOf(page, rendered)
                if (image.isEmpty()) {
                    ""
                } else {
                    recognizer.recognize(image)
                }
            }
        val text = recognizedText(parts)
        if (!acceptance.accepted()) {
            return statuses.status(item.id.value)
        }
        val written = store.saveOcrText(item.id, text, clock())
        if (written == null) {
            statuses.clear(item.id.value)
            return OcrStatus.NONE
        }
        val status =
            if (plan.notRecognized.isNotEmpty()) {
                OcrStatus.NOT_RECOGNIZED
            } else {
                OcrStatus.DONE
            }
        writeStatus(written.id.value, status)
        return status
    }

    private fun renderedPages(item: Item): Map<String, List<RenderedPage>> {
        val budget = OcrRenderBudget()
        return item.attachments
            .mapNotNull { attachment ->
                val bytes = attachments.read(attachment.id) ?: return@mapNotNull null
                if (item.type == ItemType.PDF || attachment.displayName.endsWith(".pdf", ignoreCase = true)) {
                    attachment.id to pdfPages.pages(attachment.id, bytes, budget)
                } else {
                    null
                }
            }.toMap()
    }

    private fun pagesOf(
        item: Item,
        rendered: Map<String, List<RenderedPage>>,
    ): List<OcrPage> {
        val budget = OcrRenderBudget()
        return item.attachments.flatMap { attachment ->
            val bytes = attachments.read(attachment.id) ?: return@flatMap emptyList()
            val pdf = rendered[attachment.id]
            if (pdf != null) {
                pdf.map { page ->
                    OcrPage(
                        attachmentId = attachment.id,
                        pageIndex = page.pageIndex,
                        imageBytes = page.image.size,
                        hasTextLayer = page.hasTextLayer,
                        skippedByCap = page.skippedByCap,
                    )
                }
            } else {
                val skipped = !budget.canRender(bytes.size)
                if (!skipped) {
                    budget.take(1, bytes.size)
                }
                listOf(
                    OcrPage(
                        attachmentId = attachment.id,
                        pageIndex = 0,
                        imageBytes = bytes.size,
                        hasTextLayer = false,
                        skippedByCap = skipped,
                    ),
                )
            }
        }
    }

    private fun imageOf(
        page: OcrPage,
        rendered: Map<String, List<RenderedPage>>,
    ): ByteArray {
        val pdf = rendered[page.attachmentId]
        if (pdf != null) {
            return pdf.firstOrNull { it.pageIndex == page.pageIndex }?.image ?: ByteArray(0)
        }
        return attachments.read(page.attachmentId) ?: ByteArray(0)
    }

    private fun permanent(error: Exception): Boolean = error is IllegalArgumentException || error is PermanentOcrFailure
}

class PermanentOcrFailure(
    cause: Throwable,
) : RuntimeException(cause)
