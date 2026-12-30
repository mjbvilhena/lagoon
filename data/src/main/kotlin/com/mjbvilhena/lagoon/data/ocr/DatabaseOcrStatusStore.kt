package com.mjbvilhena.lagoon.data.ocr

import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.domain.ocr.OcrStatus
import com.mjbvilhena.lagoon.domain.ocr.OcrStatusStore

/** OCR job state lives in the encrypted vault database. */
class DatabaseOcrStatusStore(
    private val store: () -> ItemStore,
) : OcrStatusStore {
    override fun status(itemId: String): OcrStatus {
        val stored = store().ocrStatus(itemId) ?: return OcrStatus.NONE
        return runCatching { OcrStatus.valueOf(stored) }.getOrDefault(OcrStatus.NONE)
    }

    override fun setStatus(
        itemId: String,
        status: OcrStatus,
    ) {
        store().setOcrStatus(itemId, status.name)
    }

    override fun clear(itemId: String) {
        store().clearOcrStatus(itemId)
    }

    override fun clearAll() {
        store().clearAllOcrStatus()
    }
}
