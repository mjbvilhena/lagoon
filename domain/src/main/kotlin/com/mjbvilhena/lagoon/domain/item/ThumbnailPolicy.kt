package com.mjbvilhena.lagoon.domain.item

/** Caches never write or retain a thumbnail of a sensitive item. */
fun mayCacheThumbnail(item: Item): Boolean = !item.sensitive
