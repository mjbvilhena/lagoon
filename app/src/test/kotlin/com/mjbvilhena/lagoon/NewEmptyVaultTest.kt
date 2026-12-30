package com.mjbvilhena.lagoon

import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.data.item.openInMemoryVault
import com.mjbvilhena.lagoon.data.ocr.MemoryAttachmentBytes
import com.mjbvilhena.lagoon.data.ocr.MemoryOcrStatusStore
import com.mjbvilhena.lagoon.data.ocr.RecordingOcrScheduler
import com.mjbvilhena.lagoon.domain.item.AttachmentRef
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.ocr.OcrStatus
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class NewEmptyVaultTest {
    @Test
    fun unchangedNewEmptyVaultKeepsAttachmentsAndOcrStatus() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = ItemStore(openInMemoryVault(context))
        val attachments = MemoryAttachmentBytes()
        val statuses = MemoryOcrStatusStore()
        val scheduler = RecordingOcrScheduler()
        val item =
            createItem(
                ids = ItemIds(emptySet()),
                type = ItemType.IMAGE,
                title = "Photo",
                body = "",
                now = 1L,
                draw = { "photo" },
                attachments = listOf(AttachmentRef("img", "photo.jpg")),
            )
        store.save(item)
        attachments.write("img", byteArrayOf(9, 8, 7))
        statuses.setStatus("photo", OcrStatus.PENDING)
        scheduler.enqueue("photo")
        val session =
            RoomVaultSession(
                store,
                readyTestKeys(),
                attachments = attachments,
                ocrStatuses = statuses,
                ocrScheduler = scheduler,
            )

        session.newEmptyVault()

        assertArrayEquals(byteArrayOf(9, 8, 7), attachments.read("img"))
        assertEquals(OcrStatus.PENDING, statuses.status("photo"))
        assertEquals(listOf("photo"), scheduler.queued)
        assertEquals("photo", store.item(item.id)!!.id.value)
    }
}
