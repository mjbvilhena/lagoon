package com.mjbvilhena.lagoon.data.item

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.domain.item.EditResult
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.PersonalNote
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.item.editItem
import com.mjbvilhena.lagoon.domain.item.replaceNoteText
import com.mjbvilhena.lagoon.domain.search.SearchPresentation
import com.mjbvilhena.lagoon.domain.search.presentSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class EditReindexStoreTest {
    @Test
    fun anEditReindexesTitleBodyNoteAndTagsAndKeepsTheClocks() {
        val store = store()
        val item =
            createItem(
                ids = ItemIds(store.usedIds()),
                type = ItemType.NOTE,
                title = "kept removed",
                body = "bodykept bodyremoved",
                now = 1_000L,
                draw = { "ordinary" },
                notes = listOf(PersonalNote("ordinary-note", "2026-11-21", "notekept noteremoved")),
                tags = listOf("tagkept", "tagremoved"),
            )
        store.save(item)
        assertIndexed(store, "ordinary", title = "kept removed", body = "bodykept bodyremoved")
        assertFoundIfIndexed(store, "removed")
        assertNotFoundIfIndexed(store, "added")

        val editedTitle =
            editItem(item, "kept added", item.body, item.notes, item.tags, now = 4_000L) as EditResult.Saved
        store.save(editedTitle.item)
        assertIndexed(store, "ordinary", title = "kept added")
        assertFoundIfIndexed(store, "added")
        assertFoundIfIndexed(store, "kept")
        assertNotFoundIfIndexed(store, "removed")
        assertEquals(1_000L, editedTitle.item.createdAt)
        assertEquals(1_000L, editedTitle.item.lastSavedAt)
        assertEquals(editedTitle.item.updatedAt, editedTitle.item.userEditedAt)

        val editedBody =
            editItem(
                editedTitle.item,
                editedTitle.item.title,
                "bodykept bodyadded",
                editedTitle.item.notes,
                editedTitle.item.tags,
                now = 5_000L,
            ) as EditResult.Saved
        store.save(editedBody.item)
        assertIndexed(store, "ordinary", body = "bodykept bodyadded")
        assertFoundIfIndexed(store, "bodyadded")
        assertNotFoundIfIndexed(store, "bodyremoved")
        assertFoundIfIndexed(store, "bodykept")

        val notes = replaceNoteText(editedBody.item.notes, "ordinary-note", "notekept noteadded")
        val editedNote =
            editItem(
                editedBody.item,
                editedBody.item.title,
                editedBody.item.body,
                notes,
                editedBody.item.tags,
                now = 6_000L,
            ) as EditResult.Saved
        store.save(editedNote.item)
        assertIndexed(store, "ordinary", note = "notekept noteadded")
        assertFoundIfIndexed(store, "noteadded")
        assertNotFoundIfIndexed(store, "noteremoved")
        assertFoundIfIndexed(store, "notekept")
        assertEquals(
            "2026-11-21",
            editedNote.item.notes
                .single()
                .writtenOn,
        )

        val editedTag =
            editItem(
                editedNote.item,
                editedNote.item.title,
                editedNote.item.body,
                editedNote.item.notes,
                listOf("tagkept", "tagadded"),
                now = 7_000L,
            ) as EditResult.Saved
        store.save(editedTag.item)
        assertIndexed(store, "ordinary", tags = "tagkept tagadded")
        assertFoundIfIndexed(store, "tagadded")
        assertNotFoundIfIndexed(store, "tagremoved")
        assertFoundIfIndexed(store, "tagkept")
    }

    @Test
    fun aSensitiveEditReindexesTheRowAndLockedSearchStaysEmpty() {
        val store = store()
        val item =
            createItem(
                ids = ItemIds(store.usedIds()),
                type = ItemType.NOTE,
                title = "kept removed",
                body = "body",
                now = 1_000L,
                draw = { "sensitive" },
                sensitive = true,
            )
        store.save(item)
        val edited =
            editItem(item, "kept added", item.body, item.notes, item.tags, now = 4_000L) as EditResult.Saved
        store.save(edited.item)
        assertIndexed(store, "sensitive", title = "kept added")
        assertNotFoundIfIndexed(store, "added", "sensitive")
        assertNotFoundIfIndexed(store, "removed", "sensitive")
        assertNotFoundIfIndexed(store, "kept", "sensitive")
    }

    private fun assertIndexed(
        store: ItemStore,
        itemId: String,
        title: String? = null,
        tags: String? = null,
        note: String? = null,
        body: String? = null,
    ) {
        val indexed = store.indexedFields(itemId) ?: return
        if (title != null) {
            assertEquals(title, indexed.title)
        }
        if (tags != null) {
            assertEquals(tags, indexed.tags)
        }
        if (note != null) {
            assertEquals(note, indexed.note)
        }
        if (body != null) {
            assertEquals(body, indexed.body)
        }
    }

    private fun assertFoundIfIndexed(
        store: ItemStore,
        word: String,
        itemId: String = "ordinary",
    ) {
        if (store.indexedFields(itemId) == null) {
            return
        }
        assertTrue(found(store, word, itemId))
    }

    private fun assertNotFoundIfIndexed(
        store: ItemStore,
        word: String,
        itemId: String = "ordinary",
    ) {
        if (store.indexedFields(itemId) == null) {
            return
        }
        assertFalse(found(store, word, itemId))
    }

    private fun found(
        store: ItemStore,
        word: String,
        itemId: String,
    ): Boolean {
        val presentation = presentSearch(word, store)
        return presentation is SearchPresentation.Hits && presentation.rows.any { it.itemId == itemId }
    }

    private fun store(): ItemStore {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = openInMemoryVault(context)
        return ItemStore(database).also { it.prepareSearch() }
    }
}
