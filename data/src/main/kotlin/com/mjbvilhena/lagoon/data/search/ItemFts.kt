package com.mjbvilhena.lagoon.data.search

import android.database.SQLException
import com.mjbvilhena.lagoon.data.item.VaultDatabase
import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.search.MarkedText
import com.mjbvilhena.lagoon.domain.search.SEARCH_MARK_END
import com.mjbvilhena.lagoon.domain.search.SEARCH_MARK_START
import com.mjbvilhena.lagoon.domain.search.SearchMatch
import com.mjbvilhena.lagoon.domain.search.SearchWeights
import com.mjbvilhena.lagoon.domain.search.ftsMatch
import com.mjbvilhena.lagoon.domain.search.ftsPhrase

internal const val ITEM_FTS = "item_fts"

internal const val ITEM_FTS_ID = "item_fts_id"

/**
 * FTS5 inside the vault database. On the encrypted opener that database is the
 * SQLCipher file. There is no second index file. `temp_store` stays MEMORY on that opener.
 * The item id is not an indexed column.
 */
private const val CREATE_FTS =
    "CREATE VIRTUAL TABLE IF NOT EXISTS $ITEM_FTS USING fts5(" +
        "title, tags, note, body, extracted, ocr, snapshot, " +
        "tokenize = 'unicode61 remove_diacritics 2')"

private const val CREATE_ID =
    "CREATE TABLE IF NOT EXISTS $ITEM_FTS_ID (" +
        "item_id TEXT NOT NULL PRIMARY KEY, fts_rowid INTEGER NOT NULL)"

internal data class IndexedFields(
    val title: String,
    val tags: String,
    val note: String,
    val body: String,
    val extracted: String,
    val ocr: String,
    val snapshot: String,
)

internal class ItemFts(
    private val database: VaultDatabase,
) {
    fun ensureTables(): Boolean {
        val db = database.openHelper.writableDatabase
        return try {
            db.execSQL(CREATE_FTS)
            db.execSQL(CREATE_ID)
            true
        } catch (error: SQLException) {
            if (error.message?.contains("no such module") == true) {
                false
            } else {
                throw error
            }
        }
    }

    fun indexedIds(): Set<String> {
        if (!ready()) {
            return emptySet()
        }
        val ids = HashSet<String>()
        database.openHelper.writableDatabase.query("SELECT item_id FROM $ITEM_FTS_ID").use { cursor ->
            while (cursor.moveToNext()) {
                ids.add(cursor.getString(0))
            }
        }
        return ids
    }

    fun remove(itemId: String) {
        val db = database.openHelper.writableDatabase
        if (!ready()) {
            return
        }
        db.query("SELECT fts_rowid FROM $ITEM_FTS_ID WHERE item_id = ?", arrayOf(itemId)).use { cursor ->
            if (cursor.moveToFirst()) {
                db.execSQL("DELETE FROM $ITEM_FTS WHERE rowid = ?", arrayOf(cursor.getLong(0)))
                db.execSQL("DELETE FROM $ITEM_FTS_ID WHERE item_id = ?", arrayOf(itemId))
            }
        }
    }

    fun replace(item: Item) {
        val db = database.openHelper.writableDatabase
        if (!ready()) {
            return
        }
        val id = item.id.value
        remove(id)
        val insert =
            db.compileStatement(
                "INSERT INTO $ITEM_FTS(title, tags, note, body, extracted, ocr, snapshot) VALUES (?,?,?,?,?,?,?)",
            )
        val values =
            arrayOf(
                item.title,
                item.tags.joinToString(" "),
                item.notes.joinToString("\n") { note -> note.text },
                item.body,
                item.extractedText.orEmpty(),
                item.ocrText.orEmpty(),
                item.snapshotText.orEmpty(),
            )
        values.forEachIndexed { index, value -> insert.bindString(index + 1, value) }
        val rowid = insert.executeInsert()
        check(rowid != -1L) { "the search index did not record a row" }
        db.execSQL("INSERT INTO $ITEM_FTS_ID(item_id, fts_rowid) VALUES (?, ?)", arrayOf<Any>(id, rowid))
    }

    fun indexedFields(itemId: String): IndexedFields? {
        if (!ready()) {
            return null
        }
        val sql =
            "SELECT title, tags, note, body, extracted, ocr, snapshot FROM $ITEM_FTS " +
                "JOIN $ITEM_FTS_ID AS id ON id.fts_rowid = $ITEM_FTS.rowid WHERE id.item_id = ?"
        database.openHelper.writableDatabase.query(sql, arrayOf(itemId)).use { cursor ->
            if (!cursor.moveToFirst()) {
                return null
            }
            return IndexedFields(
                title = cursor.getString(0),
                tags = cursor.getString(1),
                note = cursor.getString(2),
                body = cursor.getString(3),
                extracted = cursor.getString(4),
                ocr = cursor.getString(5),
                snapshot = cursor.getString(6),
            )
        }
    }

    fun match(
        words: List<String>,
        weights: SearchWeights,
    ): List<SearchMatch> {
        val safe = safeWords(words)
        if (safe.isEmpty() || !ready()) {
            return emptyList()
        }
        val bm25 =
            "bm25($ITEM_FTS, ${weights.title}, ${weights.tags}, ${weights.note}, " +
                "${weights.body}, ${weights.extracted}, ${weights.ocr}, ${weights.snapshot})"
        val sql =
            "SELECT id.item_id, $bm25, item.lastSavedAt, item.sensitive, item.inTrash " +
                "FROM $ITEM_FTS " +
                "JOIN $ITEM_FTS_ID AS id ON id.fts_rowid = $ITEM_FTS.rowid " +
                "JOIN item ON item.id = id.item_id " +
                "WHERE $ITEM_FTS MATCH ? " +
                "AND id.item_id NOT IN (SELECT itemId FROM pending_delete)"
        val db = database.openHelper.writableDatabase
        return try {
            val found = ArrayList<SearchMatch>()
            db.query(sql, arrayOf(ftsMatch(safe))).use { cursor ->
                while (cursor.moveToNext()) {
                    val itemId = cursor.getString(0)
                    found.add(
                        SearchMatch(
                            itemId = itemId,
                            score = cursor.getDouble(1),
                            phrase = false,
                            lastSavedAt = cursor.getLong(2),
                            sensitive = cursor.getInt(3) != 0,
                            inTrash = cursor.getInt(4) != 0,
                            matchedFields = matchedFields(itemId, safe),
                        ),
                    )
                }
            }
            val phrase = ftsPhrase(safe)
            if (phrase == null || found.isEmpty()) {
                found
            } else {
                val phraseIds = phraseIds(phrase)
                found.map { hit -> hit.copy(phrase = hit.itemId in phraseIds) }
            }
        } catch (_: SQLException) {
            emptyList()
        }
    }

    fun marked(
        itemId: String,
        words: List<String>,
    ): MarkedText {
        val safe = safeWords(words)
        if (safe.isEmpty() || !ready()) {
            return MarkedText("", "")
        }
        val sql =
            "SELECT highlight($ITEM_FTS, 0, ?, ?), snippet($ITEM_FTS, -1, ?, ?, ?, 8) " +
                "FROM $ITEM_FTS " +
                "JOIN $ITEM_FTS_ID AS id ON id.fts_rowid = $ITEM_FTS.rowid " +
                "WHERE id.item_id = ? AND $ITEM_FTS MATCH ?"
        val args =
            arrayOf(
                SEARCH_MARK_START,
                SEARCH_MARK_END,
                SEARCH_MARK_START,
                SEARCH_MARK_END,
                "…",
                itemId,
                ftsMatch(safe),
            )
        return try {
            database.openHelper.writableDatabase.query(sql, args).use { cursor ->
                if (!cursor.moveToFirst()) {
                    MarkedText("", "")
                } else {
                    MarkedText(
                        title = cursor.getString(0).orEmpty(),
                        snippet = cursor.getString(1).orEmpty(),
                    )
                }
            }
        } catch (_: SQLException) {
            MarkedText("", "")
        }
    }

    internal fun matchedFields(
        itemId: String,
        words: List<String>,
    ): Set<String> {
        val safe = safeWords(words)
        if (safe.isEmpty() || !ready()) {
            return emptySet()
        }
        val matched = LinkedHashSet<String>()
        FTS_COLUMNS.forEach { column ->
            val query = safe.joinToString(" OR ") { word -> "$column:\"$word\"*" }
            val sql =
                "SELECT 1 FROM $ITEM_FTS " +
                    "JOIN $ITEM_FTS_ID AS id ON id.fts_rowid = $ITEM_FTS.rowid " +
                    "WHERE id.item_id = ? AND $ITEM_FTS MATCH ?"
            try {
                database.openHelper.writableDatabase.query(sql, arrayOf(itemId, query)).use { cursor ->
                    if (cursor.moveToFirst()) {
                        matched.add(column)
                    }
                }
            } catch (_: SQLException) {
                return emptySet()
            }
        }
        return matched
    }

    private fun phraseIds(phrase: String): Set<String> {
        val sql =
            "SELECT id.item_id FROM $ITEM_FTS " +
                "JOIN $ITEM_FTS_ID AS id ON id.fts_rowid = $ITEM_FTS.rowid " +
                "WHERE $ITEM_FTS MATCH ?"
        val ids = HashSet<String>()
        database.openHelper.writableDatabase.query(sql, arrayOf(phrase)).use { cursor ->
            while (cursor.moveToNext()) {
                ids.add(cursor.getString(0))
            }
        }
        return ids
    }

    internal fun ready(): Boolean {
        database.openHelper.writableDatabase
            .query(
                "SELECT 1 FROM sqlite_master WHERE name = ? AND type = 'table'",
                arrayOf(ITEM_FTS),
            ).use { cursor ->
                return cursor.moveToFirst()
            }
    }
}

private val FTS_COLUMNS = listOf("title", "tags", "note", "body", "extracted", "ocr", "snapshot")

private fun safeWords(words: List<String>): List<String> =
    words.filter { word -> word.isNotEmpty() && word.all { character -> character.isLetterOrDigit() } }
