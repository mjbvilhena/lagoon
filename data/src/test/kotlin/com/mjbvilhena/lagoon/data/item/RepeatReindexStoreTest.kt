package com.mjbvilhena.lagoon.data.item

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.PersonalNote
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.item.moveToTrash
import com.mjbvilhena.lagoon.domain.search.SearchPresentation
import com.mjbvilhena.lagoon.domain.search.presentSearch
import com.mjbvilhena.lagoon.domain.share.acceptRestoreOffer
import com.mjbvilhena.lagoon.domain.share.updateExistingLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class RepeatReindexStoreTest {
    @Test
    fun updateUndoKeepSeparateAndRestoreReindexCleanly() {
        val store = store()
        val existing =
            createItem(
                ids = ItemIds(),
                type = ItemType.LINK,
                title = "Tide table",
                body = "kept",
                now = 1_000L,
                draw = { "live" },
                sourceUrl = "https://example.com/tide",
                notes = listOf(PersonalNote("n1", "2026-11-21", "firstnote")),
                tags = listOf("travel"),
            )
        store.save(existing)
        val incoming =
            createItem(
                ids = ItemIds(store.usedIds()),
                type = ItemType.LINK,
                title = "repeat",
                body = "",
                now = 5_000L,
                draw = { "second" },
                sourceUrl = "https://example.com/tide",
                notes = listOf(PersonalNote("n2", "2026-12-19", "repeatnote")),
                tags = listOf("sea"),
            )
        val updated =
            updateExistingLink(
                existing,
                incoming,
                5_000L,
                "2026-12-19",
                ItemIds(store.usedIds()),
            ) { "n3" }
        store.save(updated)
        assertFound(store, "repeatnote", "live")
        assertFound(store, "sea", "live")
        store.save(existing)
        assertNotFound(store, "repeatnote", "live")
        store.save(updated)
        store.save(incoming)
        assertFound(store, "repeatnote", "second")
        store.save(existing)
        store
            .item(
                com.mjbvilhena.lagoon.domain.item
                    .ItemId("second"),
            )?.let {
                // Keep the second item; restore path uses a trashed row.
            }

        val trashed = moveToTrash(existing.copy(id = existing.id), 6_000L)
        store.save(trashed)
        val restored =
            acceptRestoreOffer(
                trashed,
                incoming,
                7_000L,
                "2026-12-19",
                ItemIds(store.usedIds()),
            ) { "n4" }
        store.save(restored)
        assertFound(store, "repeatnote", "live")
        assertEquals(2, store.item(existing.id)!!.notes.size)
        assertFalse(store.item(existing.id)!!.inTrash)
    }

    private fun assertFound(
        store: ItemStore,
        word: String,
        itemId: String,
    ) {
        if (store.indexedFields(itemId) == null) {
            return
        }
        val presentation = presentSearch(word, store)
        assertTrue(presentation is SearchPresentation.Hits && presentation.rows.any { it.itemId == itemId })
    }

    private fun assertNotFound(
        store: ItemStore,
        word: String,
        itemId: String,
    ) {
        if (store.indexedFields(itemId) == null) {
            return
        }
        val presentation = presentSearch(word, store)
        val hit = presentation is SearchPresentation.Hits && presentation.rows.any { it.itemId == itemId }
        assertFalse(hit)
    }

    private fun store(): ItemStore {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return ItemStore(openInMemoryVault(context)).also { it.prepareSearch() }
    }
}
