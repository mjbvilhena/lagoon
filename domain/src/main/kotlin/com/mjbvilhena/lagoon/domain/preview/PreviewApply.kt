package com.mjbvilhena.lagoon.domain.preview

import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.applySystemWrite

/** A finished preview fetch is a system write. It does not set userEditedAt. */
fun applyPreviewFetch(
    item: Item,
    fetched: Boolean,
    now: Long,
): Item =
    applySystemWrite(item, now) { current ->
        current.copy(foggyPreview = !fetched)
    }
