package com.mjbvilhena.lagoon.data.item

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mjbvilhena.lagoon.data.search.ITEM_FTS
import com.mjbvilhena.lagoon.domain.item.EditResult
import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.PersonalNote
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.item.editItem
import com.mjbvilhena.lagoon.domain.item.moveToTrash
import com.mjbvilhena.lagoon.domain.item.replaceNoteText
import com.mjbvilhena.lagoon.domain.search.NOTHING_MATCHED
import com.mjbvilhena.lagoon.domain.search.SEARCH_MARK_END
import com.mjbvilhena.lagoon.domain.search.SEARCH_MARK_START
import com.mjbvilhena.lagoon.domain.search.SEARCH_WEIGHTS
import com.mjbvilhena.lagoon.domain.search.SearchMatch
import com.mjbvilhena.lagoon.domain.search.SearchPresentation
import com.mjbvilhena.lagoon.domain.search.presentSearch
import com.mjbvilhena.lagoon.domain.search.searchWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class EncryptedSearchDeviceTest {
    private val root = ByteArray(32) { index -> (index + 3).toByte() }

    @Test
    fun ordinaryFieldsMatchInsideTheEncryptedIndex() {
        withStore("fields.db") { store, database ->
            store.save(row("title", title = "alpha"))
            store.save(row("body", body = "alpha"))
            store.save(row("note", note = "alpha"))
            store.save(row("tag", tags = listOf("alpha")))
            store.save(row("extracted", extracted = "alpha"))
            store.save(row("ocr", ocr = "alpha"))
            store.save(row("snapshot", snapshot = "alpha"))
            val ids = ids(presentSearch("alpha", store))
            assertEquals(setOf("title", "body", "note", "tag", "extracted", "ocr", "snapshot"), ids.toSet())
            val row = (presentSearch("alpha", store) as SearchPresentation.Hits).rows.first { it.itemId == "title" }
            assertTrue(row.snippet.contains("alpha"))
            assertFalse(row.snippet.contains(SEARCH_MARK_START))
            assertFalse(row.snippet.contains(SEARCH_MARK_END))
            assertTrue(row.snippetSpans.isNotEmpty() || row.titleSpans.isNotEmpty())
            assertTrue(presentSearch("zzzz-no-such-word", store) is SearchPresentation.Miss)
            assertEquals("Nothing matched.", NOTHING_MATCHED)
            assertTrue(presentSearch("   ", store) is SearchPresentation.Home)
            assertTrue(presentSearch("*\"-", store) is SearchPresentation.Miss)
            store.save(row("andword", body = "and"))
            store.save(row("nearword", body = "near"))
            assertTrue(ids(presentSearch("* \" AND -", store)).contains("andword"))
            assertTrue("nearword" in ids(presentSearch("NEAR", store)))
            assertEquals("2", pragma(database, "temp_store"))
            val sql = masterSql(database, ITEM_FTS)
            assertTrue(sql.contains("fts5"))
            assertTrue(sql.contains("unicode61 remove_diacritics 2"))
        }
    }

    @Test
    fun weightsPhraseRecencyPrefixAndOrderHold() {
        withStore("rank.db") { store, _ ->
            store.save(row("title", title = "alpha", saved = 10L))
            store.save(row("tag", tags = listOf("alpha"), saved = 10L))
            store.save(row("body", body = "alpha", saved = 10L))
            val weighted = store.match(searchWords("alpha"), SEARCH_WEIGHTS).sortedBy { it.score }
            assertEquals(listOf("title", "tag", "body"), weighted.map { it.itemId })
            assertTrue(weighted[0].score < weighted[1].score)
            assertTrue(weighted[1].score < weighted[2].score)

            store.save(row("ocr", ocr = "alpha", saved = 20L))
            store.save(row("bodyeq", body = "alpha", saved = 20L))
            store.save(row("snap", snapshot = "alpha", saved = 20L))
            val equal = store.match(searchWords("alpha"), SEARCH_WEIGHTS).associateBy { it.itemId }
            assertEquals(equal.getValue("ocr").score, equal.getValue("bodyeq").score, 0.0)
            assertEquals(equal.getValue("snap").score, equal.getValue("bodyeq").score, 0.0)

            store.save(row("phrase", body = "sunday boat xxxxx xxxxx xxxxx xxxxx", saved = 30L))
            store.save(row("aaa", body = "sunday xxxxx xxxxx boat xxxxx xxxxx", saved = 30L))
            val phrase =
                store
                    .match(
                        searchWords("sunday boat"),
                        SEARCH_WEIGHTS,
                    ).filter { it.itemId == "phrase" || it.itemId == "aaa" }
            val phraseFirst =
                phrase.sortedWith(
                    compareBy<SearchMatch> { it.score }
                        .thenByDescending { it.phrase }
                        .thenByDescending { it.lastSavedAt }
                        .thenBy { it.itemId },
                )
            assertEquals("scores=$phrase", listOf("phrase", "aaa"), phraseFirst.map { it.itemId })
            assertTrue(phrase.first { it.itemId == "phrase" }.phrase)
            assertFalse(phrase.first { it.itemId == "aaa" }.phrase)

            store.save(row("older", body = "tieword", saved = 40L))
            store.save(row("newer", body = "tieword", saved = 50L))
            store.save(row("oldertitle", title = "tieword", saved = 1L))
            val ties = ids(presentSearch("tieword", store))
            assertEquals("oldertitle", ties.first())
            assertTrue(ties.indexOf("newer") < ties.indexOf("older"))

            store.save(row("cafe", title = "café"))
            assertTrue("cafe" in ids(presentSearch("cafe", store)))
            assertTrue("cafe" in ids(presentSearch("caf", store)))
            val once = ids(presentSearch("alpha", store))
            val twice = ids(presentSearch("alpha", store))
            assertEquals(once, twice)
        }
    }

    @Test
    fun anEditReindexesOrdinaryAndSensitiveRowsWithoutAPlaintextIndex() {
        val token = "VaultPlaintextSearchTokenQQ"
        withStore("edit.db") { store, database ->
            val ordinary =
                row(
                    "ordinary",
                    title = "kept removed",
                    body = "bodykept bodyremoved",
                    note = "notekept noteremoved",
                    tags = listOf("tagkept", "tagremoved"),
                )
            store.save(ordinary)
            assertTrue("ordinary" in ids(presentSearch("removed", store)))
            assertFalse("ordinary" in ids(presentSearch("added", store)))
            val editedTitle =
                editItem(ordinary, "kept added", ordinary.body, ordinary.notes, ordinary.tags, now = 80L) as EditResult.Saved
            store.save(editedTitle.item)
            assertTrue("ordinary" in ids(presentSearch("added", store)))
            assertTrue("ordinary" in ids(presentSearch("kept", store)))
            assertFalse("ordinary" in ids(presentSearch("removed", store)))

            val editedBody =
                editItem(
                    editedTitle.item,
                    editedTitle.item.title,
                    "bodykept bodyadded",
                    editedTitle.item.notes,
                    editedTitle.item.tags,
                    now = 81L,
                )
                    as EditResult.Saved
            store.save(editedBody.item)
            assertTrue("ordinary" in ids(presentSearch("bodyadded", store)))
            assertFalse("ordinary" in ids(presentSearch("bodyremoved", store)))
            assertTrue("ordinary" in ids(presentSearch("bodykept", store)))

            val notes = replaceNoteText(editedBody.item.notes, "ordinary-note", "notekept noteadded")
            val editedNote =
                editItem(
                    editedBody.item,
                    editedBody.item.title,
                    editedBody.item.body,
                    notes,
                    editedBody.item.tags,
                    now = 82L,
                ) as EditResult.Saved
            store.save(editedNote.item)
            assertTrue("ordinary" in ids(presentSearch("noteadded", store)))
            assertFalse("ordinary" in ids(presentSearch("noteremoved", store)))
            assertTrue("ordinary" in ids(presentSearch("notekept", store)))

            val editedTag =
                editItem(
                    editedNote.item,
                    editedNote.item.title,
                    editedNote.item.body,
                    editedNote.item.notes,
                    listOf("tagkept", "tagadded"),
                    now = 83L,
                )
                    as EditResult.Saved
            store.save(editedTag.item)
            assertTrue("ordinary" in ids(presentSearch("tagadded", store)))
            assertFalse("ordinary" in ids(presentSearch("tagremoved", store)))
            assertTrue("ordinary" in ids(presentSearch("tagkept", store)))

            val sensitive = row("sensitive", title = "kept removed", sensitive = true, saved = 90L)
            store.save(sensitive)
            assertEquals("kept removed", store.indexedFields("sensitive")?.title)
            assertFalse("sensitive" in ids(presentSearch("kept", store)))
            val editedSensitive =
                editItem(sensitive, "kept added", sensitive.body, sensitive.notes, sensitive.tags, now = 91L) as EditResult.Saved
            store.save(editedSensitive.item)
            assertEquals("kept added", store.indexedFields("sensitive")?.title)
            assertFalse("sensitive" in ids(presentSearch("added", store)))
            assertFalse("sensitive" in ids(presentSearch("removed", store)))

            val trashed = moveToTrash(editedTag.item, endedAt = 100L)
            store.save(trashed)
            assertFalse("ordinary" in ids(presentSearch("kept", store)))
            assertNotNull(store.indexedFields("ordinary"))

            store.save(row("token", title = token))
            val file = databaseFile(database)
            val siblings = siblingFiles(file)
            assertFalse(file.isPlaintextSqlite())
            siblings.forEach { sibling ->
                assertFalse(sibling.name, sibling.isPlaintextSqlite())
                assertFalse(sibling.name, sibling.readBytes().toString(Charsets.ISO_8859_1).contains(token))
            }
            assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains(token))
            assertTrue(siblings.all { it.name == file.name + "-wal" || it.name == file.name + "-shm" || it.name == file.name + "-journal" })
        }
    }

    private fun ids(presentation: SearchPresentation): List<String> =
        when (presentation) {
            is SearchPresentation.Hits -> presentation.rows.map { it.itemId }
            else -> emptyList()
        }

    private fun row(
        id: String,
        title: String = FILLER,
        body: String = FILLER,
        note: String = FILLER,
        tags: List<String> = listOf(FILLER),
        extracted: String = FILLER,
        ocr: String = FILLER,
        snapshot: String = FILLER,
        saved: Long = 1_000L,
        sensitive: Boolean = false,
    ): Item =
        createItem(
            ids = ItemIds(emptySet()),
            type = ItemType.NOTE,
            title = title,
            body = body,
            now = saved,
            draw = { id },
            notes = listOf(PersonalNote("$id-note", "2026-11-28", note)),
            tags = tags,
            sensitive = sensitive,
            ocrText = ocr,
            snapshotText = snapshot,
            extractedText = extracted,
        )

    private fun withStore(
        name: String,
        block: (ItemStore, VaultDatabase) -> Unit,
    ) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase(name)
        val database = openEncryptedVault(context, root, name)
        try {
            block(ItemStore(database), database)
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
    }

    private fun pragma(
        database: VaultDatabase,
        name: String,
    ): String {
        database.openHelper.writableDatabase.query("PRAGMA $name").use { cursor ->
            assertTrue(cursor.moveToFirst())
            return cursor.getString(0)
        }
    }

    private fun masterSql(
        database: VaultDatabase,
        table: String,
    ): String {
        database.openHelper.writableDatabase
            .query("SELECT sql FROM sqlite_master WHERE name = ?", arrayOf(table))
            .use { cursor ->
                assertTrue(cursor.moveToFirst())
                return cursor.getString(0)
            }
    }

    private fun databaseFile(database: VaultDatabase): File {
        val path =
            database.openHelper.writableDatabase.query("PRAGMA database_list").use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getString(2)
            }
        return File(path)
    }

    private fun siblingFiles(database: File): List<File> {
        val parent = database.parentFile ?: return emptyList()
        return parent.listFiles()?.filter { it.name.startsWith(database.name) && it != database }.orEmpty()
    }

    private companion object {
        const val FILLER = "xxxxx"
    }
}
