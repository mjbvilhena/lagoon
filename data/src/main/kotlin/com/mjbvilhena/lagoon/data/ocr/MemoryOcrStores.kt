package com.mjbvilhena.lagoon.data.ocr

import com.mjbvilhena.lagoon.domain.ocr.AttachmentBytes
import com.mjbvilhena.lagoon.domain.ocr.OcrAcceptance
import com.mjbvilhena.lagoon.domain.ocr.OcrScheduler
import com.mjbvilhena.lagoon.domain.ocr.OcrStatus
import com.mjbvilhena.lagoon.domain.ocr.OcrStatusStore

class MemoryOcrAcceptance(
    private var accepted: Boolean = false,
) : OcrAcceptance {
    override fun accepted(): Boolean = accepted

    fun setAccepted(value: Boolean) {
        accepted = value
    }
}

class MemoryOcrStatusStore : OcrStatusStore {
    private val statuses = mutableMapOf<String, OcrStatus>()

    override fun status(itemId: String): OcrStatus = statuses[itemId] ?: OcrStatus.NONE

    override fun setStatus(
        itemId: String,
        status: OcrStatus,
    ) {
        statuses[itemId] = status
    }

    override fun clear(itemId: String) {
        statuses.remove(itemId)
    }

    override fun clearAll() {
        statuses.clear()
    }
}

class MemoryAttachmentBytes : AttachmentBytes {
    private val files = mutableMapOf<String, ByteArray>()

    override fun read(attachmentId: String): ByteArray? = files[attachmentId]?.copyOf()

    override fun write(
        attachmentId: String,
        bytes: ByteArray,
    ) {
        files[attachmentId] = bytes.copyOf()
    }

    override fun delete(attachmentId: String) {
        files.remove(attachmentId)
    }

    override fun deleteAll() {
        files.clear()
    }
}

class RecordingOcrScheduler : OcrScheduler {
    val queued = mutableListOf<String>()
    var cancelled = false

    override fun enqueue(itemId: String) {
        queued += itemId
    }

    override fun cancelAll() {
        cancelled = true
        queued.clear()
    }
}
