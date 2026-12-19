package com.mjbvilhena.lagoon

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.data.item.openInMemoryVault
import com.mjbvilhena.lagoon.domain.item.ItemId
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.search.SearchPresentation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class PendingDeleteSearchTest {
    @Test
    fun deleteHidesTheItemFromSearchUntilUndo() {
        val store = store()
        save(store)
        val session = RoomVaultSession(store, readyTestKeys(), clock = { 1L })
        session.beginDelete("undo-search")
        assertTrue(session.home().isEmpty())
        assertFalse(session.item("undo-search")!!.inTrash)
        assertTrue(session.search("FerryTitleZZ") is SearchPresentation.Miss)
        assertTrue(session.search("FerryBodyZZ") is SearchPresentation.Miss)

        session.undoDelete("undo-search")
        assertTrue(session.home().any { it.id.value == "undo-search" })
        assertFalse(session.item("undo-search")!!.inTrash)
    }

    @Test
    fun confirmationAndAKillFinishLeaveSearchEmpty() {
        val store = store()
        save(store)
        val session = RoomVaultSession(store, readyTestKeys(), clock = { 1L })
        session.beginDelete("undo-search")
        session.confirmDelete(6_000L)
        assertTrue(session.item("undo-search")!!.inTrash)
        assertTrue(session.search("FerryTitleZZ") is SearchPresentation.Miss)
        assertTrue(session.search("FerryBodyZZ") is SearchPresentation.Miss)

        val killed = store()
        save(killed)
        killed.storePendingDelete(ItemId("undo-search"), confirmationEndedAt = null)
        val next = RoomVaultSession(killed, readyTestKeys(), clock = { 9_000L })
        assertTrue(next.item("undo-search")!!.inTrash)
        assertEquals(9_000L, next.item("undo-search")!!.trashedAt)
        assertTrue(next.search("FerryTitleZZ") is SearchPresentation.Miss)
        assertTrue(next.search("FerryBodyZZ") is SearchPresentation.Miss)
    }

    private fun store(): ItemStore {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return ItemStore(openInMemoryVault(context))
    }

    private fun save(store: ItemStore) {
        store.save(
            createItem(
                ids = ItemIds(store.usedIds()),
                type = ItemType.NOTE,
                title = "FerryTitleZZ",
                body = "FerryBodyZZ",
                now = 1_000L,
                draw = { "undo-search" },
            ),
        )
    }
}
