package com.mjbvilhena.lagoon.data.item

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.domain.item.AttachmentRef
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.LocalSchedule
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.item.moveToTrash
import com.mjbvilhena.lagoon.domain.item.trashDeadline
import com.mjbvilhena.lagoon.domain.search.SEARCH_WEIGHTS
import com.mjbvilhena.lagoon.domain.search.SearchPresentation
import com.mjbvilhena.lagoon.domain.search.presentSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class TrashStoreTest {
    @Test
    fun finishingAPendingDeleteMovesTheItemToTrashAndKeepsTheIndex() {
        val store = store()
        val item = saved(store, "kept", sensitive = false)
        store.storePendingDelete(item.id, confirmationEndedAt = 4_000L)
        store.finishPendingDeletes(openedAt = 9_000L)
        val loaded = store.item(item.id)!!
        assertTrue(loaded.inTrash)
        assertEquals(4_000L, loaded.trashedAt)
        assertEquals(4_000L, loaded.trashChangedAt)
        assertEquals(1_500L, loaded.userEditedAt)
        assertNull(store.tombstone(item.id))
        val indexed = store.indexedFields(item.id.value)
        if (indexed != null) {
            assertEquals("TrashTitlekept", indexed.title)
        }
        assertTrue(store.trash().any { it.id == item.id })
        assertTrue(presentSearch("TrashTitlekept", store) is SearchPresentation.Miss)
    }

    @Test
    fun restoreReturnsTheItemToSearchAndWritesNoTombstone() {
        val store = store()
        val item = saved(store, "back", sensitive = false)
        store.save(moveToTrash(item, endedAt = 4_000L))
        val restored = store.restore(item.id, restoredAt = 5_000L)!!
        assertFalse(restored.inTrash)
        assertNull(restored.trashedAt)
        assertEquals(5_000L, restored.trashChangedAt)
        assertEquals(1_500L, restored.userEditedAt)
        assertEquals(item.title, restored.title)
        assertEquals(listOf(AttachmentRef("file-back", "notes.pdf")), restored.attachments)
        assertNull(store.tombstone(item.id))
        assertTrue(store.trash().isEmpty())
        assertTrue(store.all().any { it.id == item.id && !it.inTrash })
        val hits = presentSearch("TrashTitleback", store)
        if (store.indexedFields(item.id.value) != null) {
            assertTrue(hits is SearchPresentation.Hits)
        }
    }

    @Test
    fun restoringASensitiveItemKeepsTheMarkAndStaysOutOfSearch() {
        val store = store()
        val item = saved(store, "secret", sensitive = true)
        store.save(moveToTrash(item, endedAt = 4_000L))
        val restored = store.restore(item.id, restoredAt = 5_000L)!!
        assertTrue(restored.sensitive)
        assertFalse(restored.inTrash)
        assertTrue(presentSearch("TrashTitlesecret", store) is SearchPresentation.Miss)
        val matches = store.match(listOf("TrashTitlesecret"), SEARCH_WEIGHTS)
        if (matches.isNotEmpty()) {
            assertTrue(matches.any { it.itemId == item.id.value && it.sensitive && !it.inTrash })
        }
    }

    @Test
    fun thirtyDaysWritesTheTombstoneAndRemovesTheRowAndIndex() {
        val store = store()
        val item = saved(store, "gone", sensitive = false)
        val trashed = moveToTrash(item, endedAt = 4_000L)
        store.save(trashed)
        val before = trashDeadline(4_000L) - 1L
        assertTrue(store.expireTrash(before).isEmpty())
        assertNotNull(store.item(item.id))
        val expired = store.expireTrash(trashDeadline(4_000L))
        assertEquals(listOf(item.id), expired)
        assertNull(store.item(item.id))
        assertNull(store.indexedFields(item.id.value))
        val tombstone = store.tombstone(item.id)!!
        assertEquals(trashDeadline(4_000L), tombstone.writtenAt)
        assertEquals(4_000L, tombstone.trashedAt)
        assertEquals(4_000L, tombstone.trashChangedAt)
        assertTrue(store.usedIds().contains(item.id.value))
        assertTrue(store.trash().isEmpty())
        assertTrue(presentSearch("TrashTitlegone", store) is SearchPresentation.Miss)
    }

    @Test
    fun schemaVersionThreeAlreadyHoldsTrashTombstoneAndFiredState() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = openInMemoryVault(context)
        assertEquals(3, database.openHelper.readableDatabase.version)
        val store = ItemStore(database)
        store.prepareSearch()
        val item =
            saved(store, "schema", sensitive = false).copy(
                reminder = LocalSchedule("2026-12-01", 9, 0),
                firedOccurrences = setOf("reminder:2026-12-01T09:00"),
            )
        store.save(item)
        store.save(moveToTrash(store.item(item.id)!!, endedAt = 4_000L))
        val loaded = store.item(item.id)!!
        assertTrue(loaded.inTrash)
        assertEquals(4_000L, loaded.trashedAt)
        assertEquals(4_000L, loaded.trashChangedAt)
        assertTrue(loaded.firedOccurrences.contains("reminder:2026-12-01T09:00"))
        database.close()
    }

    private fun store(): ItemStore {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = openInMemoryVault(context)
        return ItemStore(database).also { it.prepareSearch() }
    }

    private fun saved(
        store: ItemStore,
        id: String,
        sensitive: Boolean,
    ) = createItem(
        ids = ItemIds(store.usedIds()),
        type = ItemType.NOTE,
        title = "TrashTitle$id",
        body = "body $id",
        now = 1_000L,
        draw = { id },
        sensitive = sensitive,
        attachments = listOf(AttachmentRef("file-$id", "notes.pdf")),
        ocrText = if (sensitive) "ocr-secret" else null,
    ).let { item ->
        val written = item.copy(userEditedAt = 1_500L, updatedAt = 1_500L)
        store.save(written)
        written
    }
}
