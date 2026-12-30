package com.mjbvilhena.lagoon.domain.ocr

import com.mjbvilhena.lagoon.domain.item.AttachmentRef
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrPlanTest {
    @Test
    fun eachAttachmentAndScannedPageIsPlannedUntilTheCaps() {
        val pages =
            (0 until 52).map { index ->
                OcrPage("a1", index, imageBytes = 100, hasTextLayer = false)
            } + OcrPage("a2", 0, imageBytes = 100, hasTextLayer = false)
        val plan = planOcr(pages)
        assertEquals(50, plan.recognize.size)
        assertEquals(3, plan.notRecognized.size)
        assertTrue(plan.skippedTextLayer.isEmpty())
    }

    @Test
    fun twentyMegabytesStopsFurtherImageBytes() {
        val pages =
            listOf(
                OcrPage("a1", 0, imageBytes = 12_000_000, hasTextLayer = false),
                OcrPage("a1", 1, imageBytes = 9_000_000, hasTextLayer = false),
                OcrPage("a2", 0, imageBytes = 1, hasTextLayer = false),
            )
        val plan = planOcr(pages)
        assertEquals(listOf(0), plan.recognize.map { it.pageIndex })
        assertEquals(2, plan.notRecognized.size)
    }

    @Test
    fun aTextLayerPageIsNotRecognizedAgain() {
        val pages =
            listOf(
                OcrPage("pdf", 0, imageBytes = 10, hasTextLayer = true),
                OcrPage("pdf", 1, imageBytes = 10, hasTextLayer = false),
            )
        val plan = planOcr(pages)
        assertEquals(listOf(0), plan.skippedTextLayer.map { it.pageIndex })
        assertEquals(listOf(1), plan.recognize.map { it.pageIndex })
    }

    @Test
    fun emptyRecognitionInventsNoText() {
        assertNull(recognizedText(emptyList()))
        assertNull(recognizedText(listOf("  ", "")))
        assertEquals("Harbour", recognizedText(listOf(" Harbour ")))
    }

    @Test
    fun applyingRecognizedTextIsASystemWrite() {
        val item =
            createItem(
                ItemIds(emptySet()),
                ItemType.IMAGE,
                "Photo",
                "",
                now = 1_000L,
                attachments = listOf(AttachmentRef("a1", "photo.jpg")),
            )
        val written = applyOcrText(item, "Harbour", now = 2_000L)
        assertEquals("Harbour", written.ocrText)
        assertEquals(item.userEditedAt, written.userEditedAt)
        assertEquals(item.lastSavedAt, written.lastSavedAt)
        val blank = applyOcrText(item, recognizedText(listOf("")), now = 3_000L)
        assertNull(blank.ocrText)
    }
}
