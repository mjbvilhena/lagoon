package com.mjbvilhena.lagoon.data.ocr

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.data.item.openInMemoryVault
import com.mjbvilhena.lagoon.domain.item.AttachmentRef
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.ocr.OcrStatus
import com.mjbvilhena.lagoon.domain.ocr.PdfPages
import com.mjbvilhena.lagoon.domain.ocr.RenderedPage
import com.mjbvilhena.lagoon.domain.ocr.TextRecognizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class OcrJobTest {
    @Test
    fun englishTextIsStoredAndAnEmptyImageInventsNothing() {
        val env = env()
        env.acceptance.setAccepted(true)
        env.bytes.write("img", byteArrayOf(1, 2, 3))
        env.store.save(image("photo", "img"))
        env.recognizer.next = "Harbour office"
        assertEquals(OcrStatus.DONE, env.job.run("photo"))
        assertEquals(
            "Harbour office",
            env.store
                .item(
                    com.mjbvilhena.lagoon.domain.item
                        .ItemId("photo"),
                )!!
                .ocrText,
        )
        assertTrue(
            env.store
                .match(
                    listOf("Harbour"),
                    com.mjbvilhena.lagoon.domain.search.SEARCH_WEIGHTS,
                ).any { it.itemId == "photo" },
        )

        env.bytes.write("blank", byteArrayOf(9))
        env.store.save(image("empty", "blank"))
        env.recognizer.next = "   "
        assertEquals(OcrStatus.DONE, env.job.run("empty"))
        assertNull(
            env.store
                .item(
                    com.mjbvilhena.lagoon.domain.item
                        .ItemId("empty"),
                )!!
                .ocrText,
        )
        assertEquals(
            "empty",
            env.store
                .item(
                    com.mjbvilhena.lagoon.domain.item
                        .ItemId("empty"),
                )!!
                .id.value,
        )
    }

    @Test
    fun eachAttachmentIsProcessedAndCapsMarkTheRestNotRecognized() {
        val env = env()
        env.acceptance.setAccepted(true)
        env.bytes.write("one", byteArrayOf(1))
        env.bytes.write("two", byteArrayOf(2))
        val item =
            createItem(
                ItemIds(emptySet()),
                ItemType.IMAGE,
                "Two",
                "",
                now = 1L,
                draw = { "two-files" },
                attachments = listOf(AttachmentRef("one", "one.jpg"), AttachmentRef("two", "two.jpg")),
            )
        env.store.save(item)
        env.recognizer.answers = mutableListOf("first", "second")
        assertEquals(OcrStatus.DONE, env.job.run("two-files"))
        assertEquals("first\nsecond", env.store.item(item.id)!!.ocrText)

        val many =
            createItem(
                ItemIds(env.store.usedIds()),
                ItemType.PDF,
                "Scan",
                "",
                now = 2L,
                draw = { "scan" },
                attachments = listOf(AttachmentRef("pdf", "scan.pdf")),
            )
        env.store.save(many)
        env.bytes.write("pdf", byteArrayOf(3))
        env.pdf.pages =
            (0 until 52).map { index ->
                RenderedPage(index, byteArrayOf(index.toByte()), hasTextLayer = false)
            }
        env.recognizer.next = "page"
        env.recognizer.answers = null
        env.recognizer.calls = 0
        assertEquals(OcrStatus.NOT_RECOGNIZED, env.job.run("scan"))
        assertEquals(50, env.recognizer.calls)
    }

    @Test
    fun aTextLayerPdfIsNotRecognizedAgain() {
        val env = env()
        env.acceptance.setAccepted(true)
        val item =
            createItem(
                ItemIds(emptySet()),
                ItemType.PDF,
                "Text pdf",
                "",
                now = 1L,
                draw = { "text-pdf" },
                extractedText = "already extracted",
                attachments = listOf(AttachmentRef("pdf", "notes.pdf")),
            )
        env.store.save(item)
        env.bytes.write("pdf", byteArrayOf(1))
        env.pdf.pages =
            listOf(
                RenderedPage(0, ByteArray(0), hasTextLayer = true),
                RenderedPage(1, ByteArray(0), hasTextLayer = true),
            )
        env.recognizer.next = "should not run"
        assertEquals(OcrStatus.DONE, env.job.run("text-pdf"))
        assertEquals(0, env.recognizer.calls)
        assertNull(env.store.item(item.id)!!.ocrText)
        assertEquals("already extracted", env.store.item(item.id)!!.extractedText)
    }

    @Test
    fun mixedPdfPagesSkipTheTextLayer() {
        val env = env()
        env.acceptance.setAccepted(true)
        val item =
            createItem(
                ItemIds(emptySet()),
                ItemType.PDF,
                "Mixed",
                "",
                now = 1L,
                draw = { "mixed" },
                attachments = listOf(AttachmentRef("pdf", "mixed.pdf")),
            )
        env.store.save(item)
        env.bytes.write("pdf", byteArrayOf(1))
        env.pdf.pages =
            listOf(
                RenderedPage(0, ByteArray(0), hasTextLayer = true),
                RenderedPage(1, byteArrayOf(7), hasTextLayer = false),
            )
        env.recognizer.next = "scanned page"
        assertEquals(OcrStatus.DONE, env.job.run("mixed"))
        assertEquals(1, env.recognizer.calls)
        assertEquals("scanned page", env.store.item(item.id)!!.ocrText)
    }

    @Test
    fun withoutAcceptanceOcrDoesNotRunAndFailureKeepsTheItem() {
        val env = env()
        env.bytes.write("img", byteArrayOf(1))
        env.store.save(image("photo", "img"))
        env.recognizer.next = "secret"
        assertEquals(OcrStatus.NONE, env.job.run("photo"))
        assertEquals(0, env.recognizer.calls)
        assertNull(
            env.store
                .item(
                    com.mjbvilhena.lagoon.domain.item
                        .ItemId("photo"),
                )!!
                .ocrText,
        )

        env.acceptance.setAccepted(true)
        env.recognizer.fail = true
        assertEquals(OcrStatus.FAILED, env.job.run("photo"))
        assertEquals(
            "photo",
            env.store
                .item(
                    com.mjbvilhena.lagoon.domain.item
                        .ItemId("photo"),
                )!!
                .id.value,
        )
        env.recognizer.fail = false
        env.recognizer.next = "retry text"
        assertEquals(OcrStatus.DONE, env.job.run("photo"))
        assertEquals(
            "retry text",
            env.store
                .item(
                    com.mjbvilhena.lagoon.domain.item
                        .ItemId("photo"),
                )!!
                .ocrText,
        )
    }

    @Test
    fun finishingOcrKeepsAConcurrentEditSensitiveMarkAndTrash() {
        val env = env()
        env.acceptance.setAccepted(true)
        env.bytes.write("img", byteArrayOf(1))
        val item = image("photo", "img")
        env.store.save(item)
        env.recognizer.onRecognize = {
            val current = env.store.item(item.id)!!
            env.store.save(current.copy(title = "Edited", sensitive = true))
        }
        env.recognizer.next = "Harbour"
        assertEquals(OcrStatus.DONE, env.job.run("photo"))
        val stored = env.store.item(item.id)!!
        assertEquals("Edited", stored.title)
        assertTrue(stored.sensitive)
        assertEquals("Harbour", stored.ocrText)
        assertTrue(env.store.match(listOf("Harbour"), com.mjbvilhena.lagoon.domain.search.SEARCH_WEIGHTS).any { it.itemId == "photo" })

        env.recognizer.onRecognize = {
            val current = env.store.item(item.id)!!
            env.store.save(
                com.mjbvilhena.lagoon.domain.item
                    .moveToTrash(current, endedAt = 9L),
            )
        }
        env.recognizer.next = "should not land"
        assertEquals(OcrStatus.NONE, env.job.run("photo"))
        val trashed = env.store.item(item.id)!!
        assertTrue(trashed.inTrash)
        assertEquals("Harbour", trashed.ocrText)

        env.store.permanentlyDelete(trashed, writtenAt = 10L)
        env.recognizer.onRecognize = {}
        assertEquals(OcrStatus.NONE, env.job.run("photo"))
        assertNull(env.store.item(item.id))
    }

    @Test
    fun permanentDeleteDuringOcrLeavesNoStatusRow() {
        val env = env()
        env.acceptance.setAccepted(true)
        env.bytes.write("img", byteArrayOf(1))
        val item = image("photo", "img")
        env.store.save(item)
        env.recognizer.onRecognize = {
            val current = env.store.item(item.id)!!
            val trashed =
                com.mjbvilhena.lagoon.domain.item
                    .moveToTrash(current, endedAt = 7L)
            env.store.save(trashed)
            env.store.permanentlyDelete(trashed, writtenAt = 8L)
        }
        env.recognizer.next = "Harbour"
        assertEquals(OcrStatus.NONE, env.job.run("photo"))
        assertNull(env.store.item(item.id))
        assertNull(env.store.ocrStatus("photo"))
        assertEquals(OcrStatus.NONE, env.statuses.status("photo"))
    }

    @Test
    fun workManagerInputHasTheItemIdOnly() {
        val data =
            androidx.work.Data
                .Builder()
                .putString(OcrWorker.ITEM_ID, "photo")
                .build()
        assertEquals("photo", data.getString(OcrWorker.ITEM_ID))
        assertFalse(data.keyValueMap.keys.any { it.contains("ocr", ignoreCase = true) && it != OcrWorker.ITEM_ID })
        assertTrue(data.keyValueMap.size == 1)
    }

    private fun image(
        id: String,
        attachmentId: String,
    ) = createItem(
        ItemIds(emptySet()),
        ItemType.IMAGE,
        "Photo",
        "",
        now = 1L,
        draw = { id },
        attachments = listOf(AttachmentRef(attachmentId, "photo.jpg")),
    )

    private fun env(): Env {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = ItemStore(openInMemoryVault(context))
        val bytes = MemoryAttachmentBytes()
        val acceptance = MemoryOcrAcceptance()
        val statuses = MemoryOcrStatusStore()
        val recognizer = FakeRecognizer()
        val pdf = FakePdfPages()
        val job =
            OcrJob(
                store = store,
                attachments = bytes,
                recognizer = recognizer,
                pdfPages = pdf,
                acceptance = acceptance,
                statuses = statuses,
                clock = { 5L },
            )
        return Env(store, bytes, acceptance, statuses, recognizer, pdf, job)
    }

    private class Env(
        val store: ItemStore,
        val bytes: MemoryAttachmentBytes,
        val acceptance: MemoryOcrAcceptance,
        val statuses: MemoryOcrStatusStore,
        val recognizer: FakeRecognizer,
        val pdf: FakePdfPages,
        val job: OcrJob,
    )

    private class FakeRecognizer : TextRecognizer {
        var next: String = ""
        var answers: MutableList<String>? = null
        var calls: Int = 0
        var fail: Boolean = false
        var onRecognize: () -> Unit = {}

        override fun recognize(image: ByteArray): String {
            calls += 1
            onRecognize()
            if (fail) {
                throw IllegalStateException("recognizer failed")
            }
            val queued = answers
            return if (queued != null && queued.isNotEmpty()) queued.removeAt(0) else next
        }
    }

    private class FakePdfPages : PdfPages {
        var pages: List<RenderedPage> = emptyList()

        override fun pages(
            attachmentId: String,
            pdf: ByteArray,
            budget: com.mjbvilhena.lagoon.domain.ocr.OcrRenderBudget,
        ): List<RenderedPage> = pages
    }
}
