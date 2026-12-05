package com.mjbvilhena.lagoon.data.item

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mjbvilhena.lagoon.data.crypto.FileVaultKeyStore
import com.mjbvilhena.lagoon.domain.item.ItemId
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.vault.PersistedVaultKey
import com.mjbvilhena.lagoon.domain.vault.VaultHeader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class EncryptedVaultDeviceTest {
    private val root = ByteArray(32) { index -> (index + 8).toByte() }

    @Test
    fun anOrdinaryItemSavesAndOpensOnTheEncryptedFile() {
        val context = context()
        val name = "ordinary.db"
        context.deleteDatabase(name)
        val database = openEncryptedVault(context, root, name)
        val item =
            createItem(
                ids = ItemIds(emptySet()),
                type = ItemType.NOTE,
                title = "Kept",
                body = "body text",
                now = 20L,
                draw = { "kept" },
            )
        ItemStore(database).save(item)
        assertEquals(VAULT_GENERATION, database.vaultGeneration())
        assertEquals("2", database.pragma("temp_store"))
        assertEquals("1", database.pragma("cipher_use_hmac"))
        assertTrue(database.pragma("cipher_version").isNotEmpty())
        assertFalse(database.pragma("kdf_iter") == "1")
        database.close()
        val file = context.getDatabasePath(name)
        assertFalse(file.isPlaintextSqlite())
        assertTrue(siblingFiles(file).none { it.isPlaintextSqlite() })
        val reopened = openEncryptedVault(context, root.copyOf(), name)
        assertEquals("Kept", ItemStore(reopened).item(ItemId("kept"))?.title)
        assertEquals("body text", ItemStore(reopened).item(ItemId("kept"))?.body)
        reopened.close()
        val wrong = root.copyOf()
        wrong[1] = (wrong[1].toInt() xor 0x7f).toByte()
        var wrongFailed = false
        try {
            val opened = openEncryptedVault(context, wrong, name)
            try {
                opened.openHelper.writableDatabase.query("SELECT count(*) FROM item")
            } finally {
                opened.close()
            }
        } catch (_: Exception) {
            wrongFailed = true
        }
        assertTrue(wrongFailed)
        var frameworkFailed = false
        try {
            val plain = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
            try {
                plain.rawQuery("SELECT count(*) FROM item", null).use { cursor ->
                    if (!cursor.moveToFirst()) {
                        throw IllegalStateException("framework sqlite returned no row")
                    }
                }
            } finally {
                plain.close()
            }
        } catch (_: Exception) {
            frameworkFailed = true
        }
        assertTrue(frameworkFailed)
        assertFalse(file.isPlaintextSqlite())
    }

    @Test
    fun inMemoryRowsAreNotCopied() {
        val context = context()
        val memory = openInMemoryVault(context)
        val item =
            createItem(
                ids = ItemIds(emptySet()),
                type = ItemType.NOTE,
                title = "Debug row",
                body = "not on disk",
                now = 5L,
                draw = { "debug" },
            )
        ItemStore(memory).save(item)
        memory.close()
        context.deleteDatabase("empty-generation.db")
        val encrypted = openEncryptedVault(context, root, "empty-generation.db")
        assertNull(ItemStore(encrypted).item(ItemId("debug")))
        assertEquals(0, ItemStore(encrypted).all().size)
        assertEquals(VAULT_GENERATION, encrypted.vaultGeneration())
        encrypted.close()
    }

    @Test
    fun openingTheVaultDoesNotRewriteSlice1KeyFiles() {
        val context = context()
        val directory = File(context.filesDir, "vault-key-device")
        val store = FileVaultKeyStore(directory)
        val header = VaultHeader.floor(ByteArray(16) { 2 })
        store.write(PersistedVaultKey(header, byteArrayOf(1, 2, 3), byteArrayOf(4, 5)))
        val before = store.storedBytes().map { it.copyOf() }
        context.deleteDatabase("beside-key.db")
        val database = openEncryptedVault(context, root, "beside-key.db")
        database.close()
        val after = store.storedBytes()
        assertEquals(before.size, after.size)
        before.zip(after).forEach { (left, right) ->
            assertTrue(left.contentEquals(right))
        }
    }

    private fun context() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun VaultDatabase.pragma(name: String): String {
        openHelper.writableDatabase.query("PRAGMA $name").use { cursor ->
            assertTrue(cursor.moveToFirst())
            return cursor.getString(0)
        }
    }

    private fun siblingFiles(database: File): List<File> {
        val parent = database.parentFile ?: return emptyList()
        return parent.listFiles()?.filter { it.name.startsWith(database.name) && it != database }.orEmpty()
    }
}
