package com.mjbvilhena.lagoon.data.item

import com.mjbvilhena.lagoon.data.search.IndexedFields
import com.mjbvilhena.lagoon.data.search.ItemFts
import com.mjbvilhena.lagoon.domain.item.AttachmentRef
import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.ItemId
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.LocalSchedule
import com.mjbvilhena.lagoon.domain.item.PendingDelete
import com.mjbvilhena.lagoon.domain.item.PersonalNote
import com.mjbvilhena.lagoon.domain.item.Tombstone
import com.mjbvilhena.lagoon.domain.item.decodeFired
import com.mjbvilhena.lagoon.domain.item.encodeFired
import com.mjbvilhena.lagoon.domain.item.moveToTrash
import com.mjbvilhena.lagoon.domain.item.pendingTrashInstant
import com.mjbvilhena.lagoon.domain.item.restoreFromTrash
import com.mjbvilhena.lagoon.domain.item.tombstoneFor
import com.mjbvilhena.lagoon.domain.item.trashHasEnded
import com.mjbvilhena.lagoon.domain.item.trashItems
import com.mjbvilhena.lagoon.domain.ocr.applyOcrText
import com.mjbvilhena.lagoon.domain.search.MarkedText
import com.mjbvilhena.lagoon.domain.search.SearchIndex
import com.mjbvilhena.lagoon.domain.search.SearchMatch
import com.mjbvilhena.lagoon.domain.search.SearchWeights

class ItemStore(
    private val database: VaultDatabase,
) : SearchIndex {
    private val fts = ItemFts(database)

    fun save(item: Item) {
        val dao = database.items()
        database.runInTransaction {
            dao.insertItem(item.toEntity())
            dao.deleteNotes(item.id.value)
            dao.deleteTags(item.id.value)
            dao.deleteAttachments(item.id.value)
            if (item.notes.isNotEmpty()) {
                dao.insertNotes(item.notes.map { it.toEntity(item.id.value) })
            }
            if (item.tags.isNotEmpty()) {
                dao.insertTags(item.tags.map { ItemTagEntity(item.id.value, it) })
            }
            if (item.attachments.isNotEmpty()) {
                dao.insertAttachments(item.attachments.map { it.toEntity(item.id.value) })
            }
            fts.replace(item)
        }
    }

    fun trash(): List<Item> = trashItems(all())

    /**
     * Restore writes no tombstone. The FTS row stayed while the item was in trash.
     */
    fun restore(
        id: ItemId,
        restoredAt: Long,
    ): Item? {
        val current = item(id) ?: return null
        if (!current.inTrash) {
            return current
        }
        val restored = restoreFromTrash(current, restoredAt)
        save(restored)
        return restored
    }

    /**
     * After 30 × 24 hours in trash, write the tombstone and run the US-13 cleanup:
     * remove the item row, the FTS5 row, and child rows. The reminder cancel is
     * the caller's alarm port.
     */
    fun expireTrash(now: Long): List<ItemId> {
        val expired = all().filter { trashHasEnded(it, now) }
        expired.forEach { item -> permanentlyDelete(item, now) }
        return expired.map { it.id }
    }

    fun permanentlyDelete(
        item: Item,
        writtenAt: Long,
    ) {
        val tombstone = tombstoneFor(item, writtenAt)
        database.runInTransaction {
            saveTombstone(tombstone)
            fts.remove(item.id.value)
            database.items().deleteItem(item.id.value)
        }
    }

    internal fun prepareSearch() {
        if (!fts.ensureTables()) {
            return
        }
        val indexed = fts.indexedIds()
        all().filter { item -> item.id.value !in indexed }.forEach { item -> fts.replace(item) }
    }

    internal fun indexedFields(itemId: String): IndexedFields? = fts.indexedFields(itemId)

    override fun match(
        words: List<String>,
        weights: SearchWeights,
    ): List<SearchMatch> {
        if (fts.ready()) {
            return fts.match(words, weights)
        }
        return fallbackMatch(words, weights)
    }

    override fun marked(
        itemId: String,
        words: List<String>,
    ): MarkedText {
        if (fts.ready()) {
            return fts.marked(itemId, words)
        }
        return fallbackMarked(itemId, words)
    }

    /**
     * Robolectric's SQLite has no FTS5 module. Device search still uses FTS5.
     * This scan keeps the same fields and the domain weights when the module is absent.
     */
    private fun fallbackMatch(
        words: List<String>,
        weights: SearchWeights,
    ): List<SearchMatch> {
        if (words.isEmpty()) {
            return emptyList()
        }
        val pending = pendingDeletes().map { it.itemId.value }.toSet()
        return all().mapNotNull { item ->
            if (item.id.value in pending) {
                return@mapNotNull null
            }
            val fields = fieldsOf(item)
            val matched = matchedFallbackFields(fields, words)
            if (matched.isEmpty()) {
                return@mapNotNull null
            }
            var score = 0.0
            if ("title" in matched) score -= weights.title
            if ("tags" in matched) score -= weights.tags
            if ("note" in matched) score -= weights.note
            if ("body" in matched) score -= weights.body
            if ("extracted" in matched) score -= weights.extracted
            if ("ocr" in matched) score -= weights.ocr
            if ("snapshot" in matched) score -= weights.snapshot
            SearchMatch(
                itemId = item.id.value,
                score = score,
                phrase = phraseHit(fields, words),
                lastSavedAt = item.lastSavedAt,
                sensitive = item.sensitive,
                inTrash = item.inTrash,
                matchedFields = matched,
            )
        }
    }

    private fun fallbackMarked(
        itemId: String,
        words: List<String>,
    ): MarkedText {
        val item = item(ItemId(itemId)) ?: return MarkedText("", "")
        return MarkedText(
            title = markWords(item.title, words),
            snippet = markWords(item.body.ifEmpty { item.title }, words),
        )
    }

    private fun fieldsOf(item: Item): Map<String, String> =
        mapOf(
            "title" to item.title,
            "tags" to item.tags.joinToString(" "),
            "note" to item.notes.joinToString("\n") { note -> note.text },
            "body" to item.body,
            "extracted" to item.extractedText.orEmpty(),
            "ocr" to item.ocrText.orEmpty(),
            "snapshot" to item.snapshotText.orEmpty(),
        )

    private fun matchedFallbackFields(
        fields: Map<String, String>,
        words: List<String>,
    ): Set<String> =
        fields
            .filter { (_, text) -> words.any { word -> fieldHasPrefix(text, word) } }
            .keys

    private fun phraseHit(
        fields: Map<String, String>,
        words: List<String>,
    ): Boolean {
        if (words.size < 2) {
            return false
        }
        val phrase = words.joinToString(" ")
        return fields.values.any { text -> text.contains(phrase, ignoreCase = true) }
    }

    private fun fieldHasPrefix(
        text: String,
        word: String,
    ): Boolean =
        com.mjbvilhena.lagoon.domain.search
            .searchWords(text)
            .any { token -> token.startsWith(word, ignoreCase = true) }

    private fun markWords(
        text: String,
        words: List<String>,
    ): String {
        var marked = text
        words.forEach { word ->
            val regex = Regex("(?i)\\b(${Regex.escape(word)}\\w*)")
            marked =
                regex.replace(marked) { match ->
                    com.mjbvilhena.lagoon.domain.search.SEARCH_MARK_START +
                        match.value +
                        com.mjbvilhena.lagoon.domain.search.SEARCH_MARK_END
                }
        }
        return marked
    }

    /**
     * The pending row is committed on its own, before any trash write.
     * A crash after this returns leaves the row and does not move the item.
     */
    fun storePendingDelete(
        itemId: ItemId,
        confirmationEndedAt: Long?,
    ) {
        database.items().insertPendingDelete(
            PendingDeleteEntity(
                itemId = itemId.value,
                confirmationEndedAt = confirmationEndedAt,
            ),
        )
    }

    fun clearPendingDelete(itemId: ItemId) {
        database.items().deletePendingDelete(itemId.value)
    }

    fun pendingDeletes(): List<PendingDelete> =
        database.items().pendingDeletes().map { row ->
            PendingDelete(
                itemId = ItemId(row.itemId),
                confirmationEndedAt = row.confirmationEndedAt,
            )
        }

    /**
     * Finishes each stored pending delete. An item already in trash is left
     * as it was, and the pending row is removed. The search index row is not
     * removed: that cleanup waits for the tombstone, which this method does not write.
     * Search hides a pending-delete item and a trashed item. Undo clears the
     * pending row, so search finds the item again from the index row that stayed.
     */
    fun finishPendingDeletes(openedAt: Long) {
        pendingDeletes().forEach { pending ->
            val current = item(pending.itemId)
            if (current == null || current.inTrash) {
                clearPendingDelete(pending.itemId)
                return@forEach
            }
            val endedAt = pendingTrashInstant(pending.confirmationEndedAt, openedAt)
            save(moveToTrash(current, endedAt))
            clearPendingDelete(pending.itemId)
        }
    }

    fun saveTombstone(tombstone: Tombstone) {
        database.items().insertTombstone(
            TombstoneEntity(
                itemId = tombstone.itemId.value,
                writtenAt = tombstone.writtenAt,
                trashedAt = tombstone.trashedAt,
                trashChangedAt = tombstone.trashChangedAt,
            ),
        )
    }

    fun item(id: ItemId): Item? = database.items().item(id.value)?.toItem()

    fun all(): List<Item> = database.items().all().map { it.toItem() }

    fun tombstone(id: ItemId): Tombstone? {
        val row = database.items().tombstone(id.value) ?: return null
        return Tombstone(
            itemId = ItemId(row.itemId),
            writtenAt = row.writtenAt,
            trashedAt = row.trashedAt,
            trashChangedAt = row.trashChangedAt,
        )
    }

    fun usedIds(): Set<String> = database.items().usedIds().toSet()

    fun ocrStatus(itemId: String): String? = database.items().ocrStatus(itemId)

    fun setOcrStatus(
        itemId: String,
        status: String,
    ) {
        database.items().insertOcrStatus(OcrStatusEntity(itemId, status))
    }

    fun clearOcrStatus(itemId: String) {
        database.items().deleteOcrStatus(itemId)
    }

    fun clearAllOcrStatus() {
        database.items().deleteAllOcrStatus()
    }

    /**
     * Writes OCR text onto the current row only. A missing or trashed item is left unchanged.
     * The search index is replaced in the same transaction.
     */
    fun saveOcrText(
        itemId: ItemId,
        text: String?,
        now: Long,
    ): Item? {
        var written: Item? = null
        database.runInTransaction {
            val current = item(itemId) ?: return@runInTransaction
            if (current.inTrash) {
                return@runInTransaction
            }
            val updated = applyOcrText(current, text, now)
            save(updated)
            written = updated
        }
        return written
    }
}

internal fun VaultDatabase.prepareSearch() {
    ItemStore(this).prepareSearch()
}

private fun Item.toEntity(): ItemEntity =
    ItemEntity(
        id = id.value,
        type = type.name,
        title = title,
        body = body,
        sourceUrl = sourceUrl,
        createdAt = createdAt,
        updatedAt = updatedAt,
        lastSavedAt = lastSavedAt,
        inTrash = inTrash,
        trashedAt = trashedAt,
        trashChangedAt = trashChangedAt,
        reminderDate = reminder?.date,
        reminderHour = reminder?.hour,
        reminderMinute = reminder?.minute,
        expiryDate = expiry?.date,
        expiryHour = expiry?.hour,
        expiryMinute = expiry?.minute,
        userEditedAt = userEditedAt,
        sensitive = sensitive,
        firedOccurrences = encodeFired(firedOccurrences),
        sourceDomain = sourceDomain,
        sendingApp = sendingApp,
        ocrText = ocrText,
        snapshotText = snapshotText,
        extractedText = extractedText,
        foggyPreview = foggyPreview,
    )

private fun PersonalNote.toEntity(itemId: String): PersonalNoteEntity =
    PersonalNoteEntity(id = id, itemId = itemId, writtenOn = writtenOn, text = text)

private fun AttachmentRef.toEntity(itemId: String): AttachmentEntity = AttachmentEntity(id = id, itemId = itemId, displayName = displayName)

private fun ItemWithChildren.toItem(): Item {
    val row = item
    return Item(
        id = ItemId(row.id),
        type = ItemType.valueOf(row.type),
        title = row.title,
        body = row.body,
        sourceUrl = row.sourceUrl,
        notes = notes.map { PersonalNote(it.id, it.writtenOn, it.text) },
        tags = tags.map { it.name },
        sensitive = row.sensitive,
        createdAt = row.createdAt,
        updatedAt = row.updatedAt,
        userEditedAt = row.userEditedAt,
        lastSavedAt = row.lastSavedAt,
        inTrash = row.inTrash,
        trashedAt = row.trashedAt,
        trashChangedAt = row.trashChangedAt,
        reminder = schedule(row.reminderDate, row.reminderHour, row.reminderMinute),
        expiry = schedule(row.expiryDate, row.expiryHour, row.expiryMinute),
        firedOccurrences = decodeFired(row.firedOccurrences),
        sourceDomain = row.sourceDomain,
        sendingApp = row.sendingApp,
        ocrText = row.ocrText,
        snapshotText = row.snapshotText,
        extractedText = row.extractedText,
        attachments = attachments.map { AttachmentRef(it.id, it.displayName) },
        foggyPreview = row.foggyPreview,
    )
}

private fun schedule(
    date: String?,
    hour: Int?,
    minute: Int?,
): LocalSchedule? {
    if (date == null || hour == null || minute == null) {
        return null
    }
    return LocalSchedule(date, hour, minute)
}
