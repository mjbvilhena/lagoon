package com.mjbvilhena.lagoon.data.ocr

import org.junit.Assert.assertThrows
import org.junit.Test
import java.nio.ByteBuffer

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

    private fun pageReply(
        count: Int,
        image: ByteArray,
    ): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val data = java.io.DataOutputStream(out)
        data.writeInt(count)
        if (count == 1) {
            data.writeInt(0)
            data.writeInt(0)
            data.writeInt(0)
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
