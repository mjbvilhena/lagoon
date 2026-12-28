package com.mjbvilhena.lagoon.data.cache

import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbnailCacheTest {
    @Test
    fun cachesNeverWriteOrRetainASensitiveThumbnail() {
        val cache = DerivedImageCache()
        val ordinary =
            createItem(ItemIds(emptySet()), ItemType.IMAGE, "Photo", "", now = 1L, draw = { "img" })
        val sensitive = ordinary.copy(id = ordinary.id, sensitive = true)
        assertTrue(cache.put(ordinary, byteArrayOf(1, 2, 3)))
        assertArrayEquals(byteArrayOf(1, 2, 3), cache.get("img"))
        cache.retainOrdinary(listOf(sensitive))
        assertFalse(cache.contains("img"))
        assertFalse(cache.put(sensitive, byteArrayOf(9, 9, 9)))
        assertNull(cache.get("img"))
        assertFalse(cache.contains("img"))
    }
}
