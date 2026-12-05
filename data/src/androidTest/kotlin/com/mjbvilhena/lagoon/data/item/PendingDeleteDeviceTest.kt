package com.mjbvilhena.lagoon.data.item

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mjbvilhena.lagoon.data.crypto.SubkeyPurpose
import com.mjbvilhena.lagoon.domain.item.AttachmentRef
import com.mjbvilhena.lagoon.domain.item.ItemId
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PendingDeleteDeviceTest {
    private val root = ByteArray(32) { index -> (index + 8).toByte() }
    private val title = "PendingDeleteTitleZZ"

    @Test
    fun aPendingDeleteIsOnlyInsideTheEncryptedVault() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "pending-encrypted.db"
        context.deleteDatabase(name)
        val database = openEncryptedVault(context, root, name)
        val store = ItemStore(database)
        val item =
            createItem(
                ids = ItemIds(emptySet()),
                type = ItemType.NOTE,
                title = title,
                body = "body text",
                now = 1_000L,
                draw = { "pending" },
                attachments = listOf(AttachmentRef("file", "notes.pdf")),
            ).copy(userEditedAt = 1_500L, updatedAt = 1_500L)
        store.save(item)
        store.storePendingDelete(item.id, confirmationEndedAt = null)
        assertEquals(setOf("database", "files", "records", "zip"), SubkeyPurpose.entries.map { it.info }.toSet())
        assertEquals(title, store.indexedFields("pending")?.title)
        database.close()

        val file = context.getDatabasePath(name)
        assertFalse(file.isPlaintextSqlite())
        val siblings = siblingFiles(file)
        siblings.forEach { sibling ->
            assertFalse(sibling.name, sibling.isPlaintextSqlite())
            assertFalse(sibling.name, sibling.readBytes().toString(Charsets.ISO_8859_1).contains(title))
        }
        assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains(title))
        assertTrue(
            siblings.all { it.name == file.name + "-wal" || it.name == file.name + "-shm" || it.name == file.name + "-journal" },
        )

        val reopened = openEncryptedVault(context, root.copyOf(), name)
        val again = ItemStore(reopened)
        assertEquals(1, again.pendingDeletes().size)
        assertNull(again.pendingDeletes().single().confirmationEndedAt)
        assertFalse(again.item(ItemId("pending"))!!.inTrash)
        again.finishPendingDeletes(9_000L)
        val loaded = again.item(ItemId("pending"))!!
        assertTrue(loaded.inTrash)
        assertEquals(9_000L, loaded.trashedAt)
        assertEquals(9_000L, loaded.trashChangedAt)
        assertEquals(9_000L, loaded.updatedAt)
        assertEquals(1_500L, loaded.userEditedAt)
        assertEquals(listOf(AttachmentRef("file", "notes.pdf")), loaded.attachments)
        assertEquals(title, again.indexedFields("pending")?.title)
        assertNull(again.tombstone(ItemId("pending")))
        assertTrue(again.pendingDeletes().isEmpty())
        reopened.close()

        val confirmed = openEncryptedVault(context, root.copyOf(), name)
        val parked = ItemStore(confirmed)
        val second =
            createItem(
                ids = ItemIds(parked.usedIds()),
                type = ItemType.NOTE,
                title = title,
                body = "other",
                now = 2_000L,
                draw = { "ended" },
            ).copy(userEditedAt = 2_200L, updatedAt = 2_200L)
        parked.save(second)
        parked.storePendingDelete(second.id, confirmationEndedAt = 4_000L)
        confirmed.close()
        val finishedDatabase = openEncryptedVault(context, root.copyOf(), name)
        val finished = ItemStore(finishedDatabase)
        finished.finishPendingDeletes(9_000L)
        val ended = finished.item(ItemId("ended"))!!
        assertEquals(4_000L, ended.trashedAt)
        assertEquals(4_000L, ended.trashChangedAt)
        assertEquals(2_200L, ended.userEditedAt)
        assertTrue(finished.pendingDeletes().isEmpty())
        finishedDatabase.close()
        val after = context.getDatabasePath(name)
        assertFalse(after.isPlaintextSqlite())
        assertFalse(after.readBytes().toString(Charsets.ISO_8859_1).contains(title))
        siblingFiles(after).forEach { sibling ->
            assertFalse(sibling.isPlaintextSqlite())
            assertFalse(sibling.readBytes().toString(Charsets.ISO_8859_1).contains(title))
        }
    }

    private fun siblingFiles(database: File): List<File> {
        val parent = database.parentFile ?: return emptyList()
        return parent.listFiles()?.filter { it.name.startsWith(database.name) && it != database }.orEmpty()
    }
}
