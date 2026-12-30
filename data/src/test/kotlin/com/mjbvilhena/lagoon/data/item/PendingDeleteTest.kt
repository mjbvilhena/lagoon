package com.mjbvilhena.lagoon.data.item

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.data.crypto.SubkeyPurpose
import com.mjbvilhena.lagoon.domain.item.AttachmentRef
import com.mjbvilhena.lagoon.domain.item.ItemId
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.item.moveToTrash
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class PendingDeleteTest {
    @Test
    fun bothKillTimingsSurviveClosingTheDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "pending-delete"
        context.deleteDatabase(name)
        val first = openVault(context, name)
        val store = ItemStore(first)
        store.prepareSearch()
        val showing = saved(store, "showing", userEditedAt = 1_500L)
        val ended = saved(store, "ended", userEditedAt = 1_600L)
        store.storePendingDelete(showing.id, confirmationEndedAt = null)
        store.storePendingDelete(ended.id, confirmationEndedAt = 4_000L)
        assertFalse(store.item(showing.id)!!.inTrash)
        assertNull(store.item(showing.id)!!.trashedAt)
        assertNull(store.tombstone(showing.id))
        assertNull(store.tombstone(ended.id))
        assertEquals(setOf("database", "files", "records", "zip"), SubkeyPurpose.entries.map { it.info }.toSet())
        val indexedShowing = store.indexedFields(showing.id.value)
        first.close()

        val reopenedDatabase = openVault(context, name)
        val reopened = ItemStore(reopenedDatabase)
        reopened.prepareSearch()
        val stillPending = reopened.pendingDeletes().associateBy { it.itemId.value }
        assertNull(stillPending.getValue("showing").confirmationEndedAt)
        assertEquals(4_000L, stillPending.getValue("ended").confirmationEndedAt)
        assertFalse(reopened.item(showing.id)!!.inTrash)
        reopened.finishPendingDeletes(openedAt = 9_000L)
        reopenedDatabase.close()

        val finished = ItemStore(openVault(context, name))
        val shown = finished.item(showing.id)!!
        val confirmed = finished.item(ended.id)!!
        assertTrue(shown.inTrash)
        assertEquals(9_000L, shown.trashedAt)
        assertEquals(9_000L, shown.trashChangedAt)
        assertEquals(9_000L, shown.updatedAt)
        assertEquals(1_500L, shown.userEditedAt)
        assertEquals(showing.lastSavedAt, shown.lastSavedAt)
        assertEquals(listOf(AttachmentRef("file-showing", "notes.pdf")), shown.attachments)
        assertTrue(confirmed.inTrash)
        assertEquals(4_000L, confirmed.trashedAt)
        assertEquals(4_000L, confirmed.trashChangedAt)
        assertEquals(4_000L, confirmed.updatedAt)
        assertEquals(1_600L, confirmed.userEditedAt)
        assertTrue(finished.pendingDeletes().isEmpty())
        assertNull(finished.tombstone(showing.id))
        finished.prepareSearch()
        assertEquals(indexedShowing, finished.indexedFields(showing.id.value))
        context.deleteDatabase(name)
    }

    @Test
    fun undoDropsThePendingRowAndASecondOpenDoesNotTrashTheItem() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "pending-undo"
        context.deleteDatabase(name)
        val database = openVault(context, name)
        val store = ItemStore(database)
        val item = saved(store, "kept", userEditedAt = null)
        store.storePendingDelete(item.id, confirmationEndedAt = null)
        store.clearPendingDelete(item.id)
        database.close()
        val reopened = ItemStore(openVault(context, name))
        reopened.finishPendingDeletes(openedAt = 9_000L)
        val loaded = reopened.item(item.id)!!
        assertFalse(loaded.inTrash)
        assertNull(loaded.trashedAt)
        assertNull(loaded.trashChangedAt)
        assertEquals(item.updatedAt, loaded.updatedAt)
        assertTrue(reopened.pendingDeletes().isEmpty())
        context.deleteDatabase(name)
    }

    @Test
    fun aFinishedTrashWriteIsNotStampedAgain() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "pending-idempotent"
        context.deleteDatabase(name)
        val database = openVault(context, name)
        val store = ItemStore(database)
        val item = saved(store, "done", userEditedAt = 1_500L)
        store.save(moveToTrash(item, endedAt = 4_000L))
        store.storePendingDelete(item.id, confirmationEndedAt = 4_000L)
        database.close()
        val reopened = ItemStore(openVault(context, name))
        reopened.finishPendingDeletes(openedAt = 9_000L)
        val loaded = reopened.item(item.id)!!
        assertEquals(4_000L, loaded.trashedAt)
        assertEquals(4_000L, loaded.trashChangedAt)
        assertEquals(4_000L, loaded.updatedAt)
        assertEquals(1_500L, loaded.userEditedAt)
        assertTrue(reopened.pendingDeletes().isEmpty())
        context.deleteDatabase(name)
    }

    @Test
    fun aPendingDeleteForAMissingItemIsRefused() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = openInMemoryVault(context)
        val store = ItemStore(database)
        assertThrows(SQLiteConstraintException::class.java) {
            store.storePendingDelete(ItemId("missing"), confirmationEndedAt = null)
        }
        assertTrue(store.pendingDeletes().isEmpty())
        database.close()
    }

    private fun saved(
        store: ItemStore,
        id: String,
        userEditedAt: Long?,
    ) = createItem(
        ids = ItemIds(store.usedIds()),
        type = ItemType.NOTE,
        title = "PendingDeleteTitle$id",
        body = "body",
        now = 1_000L,
        draw = { id },
        attachments = listOf(AttachmentRef("file-$id", "notes.pdf")),
    ).let { item ->
        val written =
            if (userEditedAt == null) {
                item
            } else {
                item.copy(userEditedAt = userEditedAt, updatedAt = userEditedAt)
            }
        store.save(written)
        written
    }

    private fun openVault(
        context: Context,
        name: String,
    ): VaultDatabase = reopenedDatabase(context, name)

    private fun reopenedDatabase(
        context: Context,
        name: String,
    ): VaultDatabase =
        Room
            .databaseBuilder(context, VaultDatabase::class.java, name)
            .addMigrations(ITEM_MIGRATION_1_2, ITEM_MIGRATION_2_3, ITEM_MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()
}
