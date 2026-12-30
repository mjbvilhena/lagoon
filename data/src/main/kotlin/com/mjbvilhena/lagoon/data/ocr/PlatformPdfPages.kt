package com.mjbvilhena.lagoon.data.ocr

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import androidx.annotation.RequiresApi
import com.mjbvilhena.lagoon.domain.ocr.OcrRenderBudget
import com.mjbvilhena.lagoon.domain.ocr.RenderedPage
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.ByteArrayOutputStream

/**
 * API 30 and newer. Text-layer extraction stays on PdfBox. Page images use
 * platform PdfRenderer on a memfd. Nothing is written to a file.
 */
internal object PlatformPdfPages {
    @RequiresApi(30)
    fun pages(
        pdf: ByteArray,
        budget: OcrRenderBudget,
    ): List<RenderedPage> {
        val layers = textLayers(pdf)
        val descriptor = memfdPdf(pdf)
        return try {
            PdfRenderer(descriptor).use { renderer ->
                boundedPages(renderer.pageCount) { index ->
                    if (layers.getOrElse(index) { false }) {
                        RenderedPage(pageIndex = index, image = ByteArray(0), hasTextLayer = true)
                    } else if (budget.pagesLeft <= 0 || budget.bytesLeft <= 0) {
                        RenderedPage(
                            pageIndex = index,
                            image = ByteArray(0),
                            hasTextLayer = false,
                            skippedByCap = true,
                        )
                    } else {
                        renderer.openPage(index).use { page ->
                            val bitmap = render(page)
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
        } catch (error: Exception) {
            if (opensWithoutPassword(pdf)) {
                PdfBoxPages().pages("pdf", pdf, budget)
            } else {
                throw error
            }
        } finally {
            descriptor.close()
        }
    }

    private fun opensWithoutPassword(pdf: ByteArray): Boolean =
        try {
            PDDocument.load(pdf).use { true }
        } catch (_: Exception) {
            false
        }

    private fun textLayers(pdf: ByteArray): List<Boolean> =
        PDDocument.load(pdf).use { document ->
            (0 until document.numberOfPages).map { index ->
                val stripper =
                    PDFTextStripper().apply {
                        startPage = index + 1
                        endPage = index + 1
                    }
                try {
                    stripper
                        .getText(document)
                        .orEmpty()
                        .trim()
                        .isNotEmpty()
                } catch (_: Exception) {
                    false
                }
            }
        }

    private fun render(page: PdfRenderer.Page): Bitmap {
        val width = page.width.coerceAtLeast(1)
        val height = page.height.coerceAtLeast(1)
        val scale = minOf(1f, 2048f / maxOf(width, height).toFloat())
        val bitmap =
            Bitmap.createBitmap(
                (width * scale).toInt().coerceAtLeast(1),
                (height * scale).toInt().coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        return bitmap
    }

    private fun png(bitmap: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }
}
