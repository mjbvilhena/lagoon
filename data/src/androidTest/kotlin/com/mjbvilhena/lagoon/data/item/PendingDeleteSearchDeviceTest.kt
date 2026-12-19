package com.mjbvilhena.lagoon.data.item

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.search.SearchPresentation
import com.mjbvilhena.lagoon.domain.search.presentSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PendingDeleteSearchDeviceTest {
    private val root = ByteArray(32) { index -> (index + 11).toByte() }

    @Test
    fun searchHidesAPendingDeleteAndUndoFindsTheTitleAndBodyAgain() {
        withStore("pending-search-undo.db") { store ->
            val item = saved(store)
            assertTrue("undo-search" in ids(presentSearch("FerryTitleZZ", store)))
            assertTrue("undo-search" in ids(presentSearch("FerryBodyZZ", store)))
            assertEquals("FerryTitleZZ", store.indexedFields(item.id.value)?.title)
            assertEquals("FerryBodyZZ", store.indexedFields(item.id.value)?.body)

            store.storePendingDelete(item.id, confirmationEndedAt = null)
            assertFalse(store.item(item.id)!!.inTrash)
            assertEquals("FerryTitleZZ", store.indexedFields(item.id.value)?.title)
            assertEquals("FerryBodyZZ", store.indexedFields(item.id.value)?.body)
            assertTrue(presentSearch("FerryTitleZZ", store) is SearchPresentation.Miss)
            assertTrue(presentSearch("FerryBodyZZ", store) is SearchPresentation.Miss)

            store.clearPendingDelete(item.id)
            assertEquals("FerryTitleZZ", store.indexedFields(item.id.value)?.title)
            assertEquals("FerryBodyZZ", store.indexedFields(item.id.value)?.body)
            assertTrue("undo-search" in ids(presentSearch("FerryTitleZZ", store)))
            assertTrue("undo-search" in ids(presentSearch("FerryBodyZZ", store)))
        }
    }

    @Test
    fun confirmationKeepsTheIndexRowUntilTombstoneAndSearchDoesNotFindTheItem() {
        withStore("pending-search-confirm.db") { store ->
            val item = saved(store)
            store.storePendingDelete(item.id, confirmationEndedAt = 4_000L)
            store.finishPendingDeletes(openedAt = 9_000L)
            val loaded = store.item(item.id)!!
            assertTrue(loaded.inTrash)
            assertEquals(4_000L, loaded.trashedAt)
            assertEquals("FerryTitleZZ", store.indexedFields(item.id.value)?.title)
            assertEquals("FerryBodyZZ", store.indexedFields(item.id.value)?.body)
            assertTrue(presentSearch("FerryTitleZZ", store) is SearchPresentation.Miss)
            assertTrue(presentSearch("FerryBodyZZ", store) is SearchPresentation.Miss)
        }
    }

    @Test
    fun aKillDuringTheUndoWindowFinishesTheDeleteAndSearchStaysEmpty() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "pending-search-kill.db"
        context.deleteDatabase(name)
        val first = openEncryptedVault(context, root, name)
        val store = ItemStore(first)
        val item = saved(store)
        store.storePendingDelete(item.id, confirmationEndedAt = null)
        assertTrue(presentSearch("FerryTitleZZ", store) is SearchPresentation.Miss)
        assertEquals("FerryTitleZZ", store.indexedFields(item.id.value)?.title)
        first.close()

        val reopened = openEncryptedVault(context, root.copyOf(), name)
        val again = ItemStore(reopened)
        again.finishPendingDeletes(openedAt = 9_000L)
        val loaded = again.item(item.id)!!
        assertTrue(loaded.inTrash)
        assertEquals(9_000L, loaded.trashedAt)
        assertEquals("FerryTitleZZ", again.indexedFields(item.id.value)?.title)
        assertEquals("FerryBodyZZ", again.indexedFields(item.id.value)?.body)
        assertTrue(presentSearch("FerryTitleZZ", again) is SearchPresentation.Miss)
        assertTrue(presentSearch("FerryBodyZZ", again) is SearchPresentation.Miss)
        reopened.close()
        context.deleteDatabase(name)
    }

    @Test
    fun aKillAfterTheConfirmationInstantKeepsSearchEmptyAtThatInstant() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "pending-search-ended.db"
        context.deleteDatabase(name)
        val first = openEncryptedVault(context, root, name)
        val store = ItemStore(first)
        val item = saved(store)
        store.storePendingDelete(item.id, confirmationEndedAt = 4_000L)
        first.close()

        val reopened = openEncryptedVault(context, root.copyOf(), name)
        val again = ItemStore(reopened)
        again.finishPendingDeletes(openedAt = 9_000L)
        val loaded = again.item(item.id)!!
        assertTrue(loaded.inTrash)
        assertEquals(4_000L, loaded.trashedAt)
        assertEquals("FerryTitleZZ", again.indexedFields(item.id.value)?.title)
        assertTrue(presentSearch("FerryTitleZZ", again) is SearchPresentation.Miss)
        assertTrue(presentSearch("FerryBodyZZ", again) is SearchPresentation.Miss)
        reopened.close()
        context.deleteDatabase(name)
    }

    private fun saved(store: ItemStore) =
        createItem(
            ids = ItemIds(store.usedIds()),
            type = ItemType.NOTE,
            title = "FerryTitleZZ",
            body = "FerryBodyZZ",
            now = 1_000L,
            draw = { "undo-search" },
        ).also { store.save(it) }

    private fun ids(presentation: SearchPresentation): List<String> =
        when (presentation) {
            is SearchPresentation.Hits -> presentation.rows.map { it.itemId }
            else -> emptyList()
        }

    private fun withStore(
        name: String,
        block: (ItemStore) -> Unit,
    ) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(name)
        val database = openEncryptedVault(context, root, name)
        try {
            block(ItemStore(database))
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
    }
}
