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
 */
class PdfBoxPages : PdfPages {
    override fun pages(
        attachmentId: String,
        pdf: ByteArray,
        budget: OcrRenderBudget,
    ): List<RenderedPage> {
        PDDocument.load(pdf).use { document ->
            if (document.isEncrypted && document.currentAccessPermission?.canExtractContent() != true) {
                throw IllegalArgumentException("the PDF needs a password")
            }
            val renderer = PDFRenderer(document)
            return (0 until document.numberOfPages).map { index ->
                val stripper =
                    PDFTextStripper().apply {
                        startPage = index + 1
                        endPage = index + 1
                    }
                val layer = stripper.getText(document).orEmpty().trim()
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

    private fun png(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }
}
