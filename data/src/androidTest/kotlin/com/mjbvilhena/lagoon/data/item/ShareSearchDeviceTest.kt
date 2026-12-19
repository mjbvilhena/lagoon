package com.mjbvilhena.lagoon.data.item

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.search.SearchPresentation
import com.mjbvilhena.lagoon.domain.search.presentSearch
import com.mjbvilhena.lagoon.domain.share.ShareDecision
import com.mjbvilhena.lagoon.domain.share.ShareInput
import com.mjbvilhena.lagoon.domain.share.decideShare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ShareSearchDeviceTest {
    private val root = ByteArray(32) { index -> (index + 5).toByte() }

    @Test
    fun sharedLinkAndNoteAreFoundInTheEncryptedFtsIndex() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "share-search.db"
        context.deleteDatabase(name)
        val database = openEncryptedVault(context, root, name)
        val store = ItemStore(database)
        val ids = ItemIds(store.usedIds())
        val draws = ArrayDeque(listOf("note-1", "link-1", "note-2"))
        val link =
            decideShare(
                share("See https://example.com/harbour kelpnote", subject = "Tideglass"),
                ids,
                now = 5_000L,
                today = "2026-12-19",
                draw = { draws.removeFirst() },
            ) as ShareDecision.Store
        store.save(link.item)
        val note =
            decideShare(
                share("Spring tide is on Mondaykelp."),
                ids,
                now = 6_000L,
                today = "2026-12-19",
                draw = { draws.removeFirst() },
            ) as ShareDecision.Store
        store.save(note.item)

        val noteHits = presentSearch("kelpnote", store) as SearchPresentation.Hits
        val bodyHits = presentSearch("Mondaykelp", store) as SearchPresentation.Hits
        val titleHits = presentSearch("Tideglass", store) as SearchPresentation.Hits
        val indexed = store.indexedFields(link.item.id.value)
        val file = databaseFile(database)
        database.close()

        assertEquals(link.item.id.value, noteHits.rows.single().itemId)
        assertEquals(note.item.id.value, bodyHits.rows.single().itemId)
        assertEquals(link.item.id.value, titleHits.rows.single().itemId)
        assertEquals("See kelpnote", indexed?.note)
        assertEquals("Tideglass", indexed?.title)
        assertFalse(file.isPlaintextSqlite())
        assertFalse(fileContains(file, "kelpnote"))
        assertFalse(fileContains(file, "Mondaykelp"))
        context.deleteDatabase(name)
    }

    private fun share(
        text: String,
        subject: String? = null,
    ): ShareInput =
        ShareInput(
            mimeType = "text/plain",
            text = text,
            subject = subject,
            streamScheme = null,
            streamAuthority = null,
            streamSizeBytes = null,
            sendingApp = null,
            ownFileProviderAuthorities = emptySet(),
        )

    private fun databaseFile(database: VaultDatabase): File {
        val path =
            database.openHelper.writableDatabase.query("PRAGMA database_list").use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getString(2)
            }
        return File(path)
    }

    private fun fileContains(
        file: File,
        needle: String,
    ): Boolean {
        val parent = file.parentFile ?: return file.readBytes().toString(Charsets.ISO_8859_1).contains(needle)
        return parent
            .listFiles()
            ?.filter { it.isFile && it.name.startsWith(file.name) }
            ?.any { candidate ->
                candidate.readBytes().toString(Charsets.ISO_8859_1).contains(needle)
            } ?: false
    }
}
