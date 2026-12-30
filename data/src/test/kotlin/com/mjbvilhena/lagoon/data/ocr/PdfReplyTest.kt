package com.mjbvilhena.lagoon.data.ocr

import android.os.SharedMemory
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class PdfReplyTest {
    @Test
    fun oversizedAndMalformedRepliesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            decodePages(pageReply(count = OCR_REPLY_PAGE_CAP + 1, image = ByteArray(0)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            decodePages(pageReply(count = 1, image = ByteArray(OCR_REPLY_IMAGE_CAP + 1)))
        }
        assertThrows(Exception::class.java) {
            decodePages(byteArrayOf(0, 0, 0, 1, 0, 0))
        }
    }

    @Test
    fun anOversizedStreamIsRejectedBeforeTheBodyIsKept() {
        val cap = replyByteCap(20_000_000L)
        val declared = cap
        val header = ByteBuffer.allocate(4).putInt(declared).array()
        val stream = ByteArrayInputStream(header + ByteArray(declared.coerceAtMost(64)))
        assertThrows(IllegalArgumentException::class.java) {
            readBounded(stream, cap)
        }
    }

    @Test
    fun anOversizedSharedRegionIsRejectedBeforeThePayloadIsCopied() {
        val cap = 64
        val memory = SharedMemory.create("oversized", cap + 8)
        try {
            assertThrows(IllegalArgumentException::class.java) {
                PdfMemory.readSharedMemory(memory, cap)
            }
        } finally {
            memory.close()
        }
    }

    @Test
    fun aLongReplyWithinThePageBoundDecodes() {
        val packed = pageReply(count = 501, image = ByteArray(0))
        val pages = decodePages(packed)
        org.junit.Assert.assertEquals(501, pages.size)
    }

    private fun pageReply(
        count: Int,
        image: ByteArray,
    ): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val data = java.io.DataOutputStream(out)
        data.writeInt(count)
        repeat(count) { index ->
            data.writeInt(index)
            data.writeInt(0)
            data.writeInt(1)
            data.writeInt(image.size)
            data.write(image)
        }
        data.flush()
        return out.toByteArray()
    }

    @Test
    fun aNegativeLengthPrefixIsRejected() {
        val packed = ByteBuffer.allocate(4).putInt(-1).array()
        assertThrows(IllegalArgumentException::class.java) {
            decodePages(packed)
        }
    }
}
