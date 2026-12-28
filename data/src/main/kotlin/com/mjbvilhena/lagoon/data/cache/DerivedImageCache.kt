package com.mjbvilhena.lagoon.data.cache

import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.mayCacheThumbnail

/**
 * In-memory thumbnail bytes. A sensitive item is never written and is dropped
 * if it was cached before the mark.
 */
class DerivedImageCache {
    private val bytes = LinkedHashMap<String, ByteArray>()

    fun put(
        item: Item,
        thumbnail: ByteArray,
    ): Boolean {
        if (!mayCacheThumbnail(item)) {
            bytes.remove(item.id.value)
            return false
        }
        bytes[item.id.value] = thumbnail.copyOf()
        return true
    }

    fun get(itemId: String): ByteArray? = bytes[itemId]?.copyOf()

    fun contains(itemId: String): Boolean = itemId in bytes

    fun evict(itemId: String) {
        bytes.remove(itemId)
    }

    fun retainOrdinary(items: List<Item>) {
        val allowed = items.filter(::mayCacheThumbnail).map { it.id.value }.toSet()
        bytes.keys.retainAll(allowed)
        items.filter { !mayCacheThumbnail(it) }.forEach { evict(it.id.value) }
    }
}
