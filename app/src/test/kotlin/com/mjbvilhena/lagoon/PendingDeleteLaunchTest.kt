package com.mjbvilhena.lagoon

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.data.item.ItemStore
import com.mjbvilhena.lagoon.data.item.openInMemoryVault
import com.mjbvilhena.lagoon.domain.item.ItemId
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class PendingDeleteLaunchTest {
    @Test
    fun theNextSessionFinishesAKillDuringTheSnackbar() {
        val store = store()
        val item = save(store, "showing")
        store.storePendingDelete(item.id, confirmationEndedAt = null)
        val session = RoomVaultSession(store, readyTestKeys(), clock = { 9_000L })
        val loaded = session.item("showing")!!
        assertTrue(loaded.inTrash)
        assertEquals(9_000L, loaded.trashedAt)
        assertEquals(9_000L, loaded.trashChangedAt)
        assertEquals(9_000L, loaded.updatedAt)
        assertEquals(1_500L, loaded.userEditedAt)
        assertTrue(session.home().isEmpty())
        assertTrue(store.pendingDeletes().isEmpty())
    }

    @Test
    fun theNextSessionKeepsTheInstantTheConfirmationEnded() {
        val store = store()
        save(store, "ended")
        store.storePendingDelete(ItemId("ended"), confirmationEndedAt = 4_000L)
        val session = RoomVaultSession(store, readyTestKeys(), clock = { 9_000L })
        val loaded = session.item("ended")!!
        assertEquals(4_000L, loaded.trashedAt)
        assertEquals(4_000L, loaded.trashChangedAt)
        assertEquals(1_500L, loaded.userEditedAt)
        assertTrue(store.pendingDeletes().isEmpty())
    }

    @Test
    fun confirmWritesTheConfirmationInstantBeforeTheTrashWrite() {
        val store = store()
        save(store, "live")
        val session = RoomVaultSession(store, readyTestKeys(), clock = { 1L })
        session.beginDelete("missing")
        assertTrue(store.pendingDeletes().isEmpty())
        session.beginDelete("live")
        assertTrue(session.home().isEmpty())
        assertFalse(store.item(ItemId("live"))!!.inTrash)
        session.confirmDelete(6_000L)
        val loaded = store.item(ItemId("live"))!!
        assertTrue(loaded.inTrash)
        assertEquals(6_000L, loaded.trashedAt)
        assertEquals(6_000L, loaded.trashChangedAt)
        assertEquals(1_500L, loaded.userEditedAt)
        assertTrue(store.pendingDeletes().isEmpty())
    }

    @Test
    fun undoRemovesThePendingRow() {
        val store = store()
        save(store, "back")
        val session = RoomVaultSession(store, readyTestKeys(), clock = { 1L })
        session.beginDelete("back")
        session.undoDelete("back")
        assertFalse(session.item("back")!!.inTrash)
        assertTrue(session.home().any { it.id.value == "back" })
        val next = RoomVaultSession(store, readyTestKeys(), clock = { 9_000L })
        assertFalse(next.item("back")!!.inTrash)
    }

    private fun store(): ItemStore {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return ItemStore(openInMemoryVault(context))
    }

    private fun save(
        store: ItemStore,
        id: String,
    ) = createItem(
        ids = ItemIds(store.usedIds()),
        type = ItemType.NOTE,
        title = "Tide",
        body = "body",
        now = 1_000L,
        draw = { id },
    ).copy(userEditedAt = 1_500L, updatedAt = 1_500L).also { store.save(it) }
}
