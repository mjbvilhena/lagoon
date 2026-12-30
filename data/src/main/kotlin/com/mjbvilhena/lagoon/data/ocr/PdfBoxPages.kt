package com.mjbvilhena.lagoon.data.ocr

import android.graphics.Bitmap
import com.mjbvilhena.lagoon.domain.ocr.OcrRenderBudget
import com.mjbvilhena.lagoon.domain.ocr.PdfPages
import com.mjbvilhena.lagoon.domain.ocr.RenderedPage
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayOutputStream

/**
 * Reads PDF pages from memory. A page with a text layer is not rendered for OCR.
 * Rendering stops at the remaining page and byte budget. No plaintext file is written.
 * A PDF that opens with an empty password is rendered. No password is requested or stored.
 */
class PdfBoxPages : PdfPages {
    override fun pages(
        attachmentId: String,
        pdf: ByteArray,
        budget: OcrRenderBudget,
    ): List<RenderedPage> {
        PDDocument.load(pdf).use { document ->
            val renderer = PDFRenderer(document)
            return boundedPages(document.numberOfPages) { index ->
                val layer = textLayer(document, index)
                if (layer.isNotEmpty()) {
                    RenderedPage(pageIndex = index, image = ByteArray(0), hasTextLayer = true)
                } else if (budget.pagesLeft <= 0 || budget.bytesLeft <= 0) {
                    RenderedPage(
                        pageIndex = index,
                        image = ByteArray(0),
                        hasTextLayer = false,
                        skippedByCap = true,
                    )
                } else {
                    val bitmap = renderer.renderImage(index)
                    val image = png(bitmap)
                    bitmap.recycle()
                    if (!budget.canRender(image.size)) {
                        RenderedPage(
                            pageIndex = index,
                            image = ByteArray(0),
                            hasTextLayer = false,
                            skippedByCap = true,
                        )
                    } else {
                        budget.take(1, image.size)
                        RenderedPage(pageIndex = index, image = image, hasTextLayer = false)
                    }
                }
            }
        }
    }

    private fun textLayer(
        document: PDDocument,
        index: Int,
    ): String =
        try {
            val stripper =
                PDFTextStripper().apply {
                    startPage = index + 1
                    endPage = index + 1
                }
            stripper.getText(document).orEmpty().trim()
        } catch (_: Exception) {
            ""
        }

    private fun png(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }
}

internal fun boundedPages(
    pageCount: Int,
    render: (Int) -> RenderedPage,
): List<RenderedPage> {
    if (pageCount <= OCR_REPLY_PAGE_CAP) {
        return (0 until pageCount).map(render)
    }
    val kept = (0 until OCR_REPLY_PAGE_CAP - 1).map(render)
    return kept +
        RenderedPage(
            pageIndex = OCR_REPLY_PAGE_CAP - 1,
            image = ByteArray(0),
            hasTextLayer = false,
            skippedByCap = true,
        )
}
