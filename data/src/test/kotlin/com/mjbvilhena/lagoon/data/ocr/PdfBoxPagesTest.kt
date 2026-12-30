package com.mjbvilhena.lagoon.data.ocr

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.domain.ocr.OcrRenderBudget
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class PdfBoxPagesTest {
    @Before
    fun loadPdfBox() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PDFBoxResourceLoader.init(context)
    }

    @Test
    fun aLongTextLayerPdfIsReturnedWithoutFailingTheReplyCap() {
        val pages = PdfBoxPages().pages("pdf", textPdf(501), OcrRenderBudget())
        assertEquals(501, pages.size)
        assertTrue(pages.all { it.hasTextLayer })
        assertFalse(pages.any { it.skippedByCap })
    }

    @Test
    fun pagesPastTheScanCapAreMarkedNotRecognized() {
        val pages = PdfBoxPages().pages("pdf", blankPdf(51), OcrRenderBudget())
        assertEquals(51, pages.size)
        assertTrue(pages.count { it.image.isNotEmpty() } <= 50)
        assertTrue(pages.any { it.skippedByCap })
        assertTrue(pages.last().skippedByCap)
    }

    @Test
    fun anOwnerPasswordPdfOpensAndRenders() {
        val pages = PdfBoxPages().pages("pdf", ownerPasswordPdf(), OcrRenderBudget())
        assertEquals(1, pages.size)
        assertTrue(pages.single().hasTextLayer || pages.single().image.isNotEmpty())
    }

    private fun textPdf(count: Int): ByteArray =
        pdf(count) { document, page, index ->
            PDPageContentStream(document, page).use { stream ->
                stream.beginText()
                stream.setFont(PDType1Font.HELVETICA, 12f)
                stream.newLineAtOffset(40f, 700f)
                stream.showText("Harbour $index")
                stream.endText()
            }
        }

    private fun blankPdf(count: Int): ByteArray = pdf(count) { _, _, _ -> }

    private fun ownerPasswordPdf(): ByteArray {
        val document = PDDocument()
        val page = PDPage()
        document.addPage(page)
        PDPageContentStream(document, page).use { stream ->
            stream.beginText()
            stream.setFont(PDType1Font.HELVETICA, 12f)
            stream.newLineAtOffset(40f, 700f)
            stream.showText("Harbour")
            stream.endText()
        }
        val permission = AccessPermission()
        permission.setCanExtractContent(false)
        document.protect(StandardProtectionPolicy("owner-secret", "", permission))
        return save(document)
    }

    private fun pdf(
        count: Int,
        write: (PDDocument, PDPage, Int) -> Unit,
    ): ByteArray {
        val document = PDDocument()
        repeat(count) { index ->
            val page = PDPage()
            document.addPage(page)
            write(document, page, index)
        }
        return save(document)
    }

    private fun save(document: PDDocument): ByteArray {
        val out = ByteArrayOutputStream()
        document.use { it.save(out) }
        return out.toByteArray()
    }
}
