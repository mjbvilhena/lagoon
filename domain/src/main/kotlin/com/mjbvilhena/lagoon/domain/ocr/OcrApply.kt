package com.mjbvilhena.lagoon.domain.ocr

import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.applySystemWrite

fun applyOcrText(
    item: Item,
    text: String?,
    now: Long,
): Item =
    applySystemWrite(item, now) { current ->
        current.copy(ocrText = text)
    }

fun detailOcrStatus(
    item: Item,
    stored: OcrStatus,
): OcrStatus {
    if (!needsOcr(item)) {
        return OcrStatus.NONE
    }
    if (stored != OcrStatus.NONE) {
        return stored
    }
    return if (item.ocrText.isNullOrEmpty()) OcrStatus.NONE else OcrStatus.DONE
}
