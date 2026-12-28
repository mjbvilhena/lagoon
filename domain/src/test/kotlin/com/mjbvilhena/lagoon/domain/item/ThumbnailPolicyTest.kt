package com.mjbvilhena.lagoon.domain.item

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbnailPolicyTest {
    @Test
    fun aSensitiveItemIsNotCached() {
        val ordinary =
            createItem(ItemIds(emptySet()), ItemType.IMAGE, "Photo", "", now = 1L, draw = { "img" })
        val sensitive = ordinary.copy(sensitive = true)
        assertTrue(mayCacheThumbnail(ordinary))
        assertFalse(mayCacheThumbnail(sensitive))
    }
}
