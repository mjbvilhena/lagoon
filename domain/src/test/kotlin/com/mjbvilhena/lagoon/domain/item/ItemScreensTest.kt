package com.mjbvilhena.lagoon.domain.item

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemScreensTest {
    @Test
    fun homeIsNewestLastSavedAndHidesTrash() {
        val older = sample("older", lastSaved = 1_000L)
        val newer = sample("newer", lastSaved = 3_000L)
        val trashed = moveToTrash(sample("gone", lastSaved = 9_000L), endedAt = 9_500L)
        val rows = homeItems(listOf(older, trashed, newer))
        assertEquals(listOf("newer", "older"), rows.map { it.id.value })
    }

    @Test
    fun homeSortsByLastSavedAndNotByCreatedAt() {
        val createdLaterSavedEarlier =
            sample("created-later", lastSaved = 2_000L).copy(createdAt = 8_000L)
        val createdEarlierSavedLater =
            sample("saved-later", lastSaved = 5_000L).copy(createdAt = 1_000L)
        val rows = homeItems(listOf(createdLaterSavedEarlier, createdEarlierSavedLater))
        assertEquals(listOf("saved-later", "created-later"), rows.map { it.id.value })
    }

    @Test
    fun homeIsEmptyWhenEveryItemIsInTrash() {
        val first = moveToTrash(sample("one", lastSaved = 1_000L), endedAt = 2_000L)
        val second = moveToTrash(sample("two", lastSaved = 3_000L), endedAt = 4_000L)
        assertTrue(homeItems(listOf(first, second)).isEmpty())
        assertTrue(homeItems(emptyList()).isEmpty())
    }

    @Test
    fun aNewSaveIsFirstAndAnEditDoesNotMoveTheRow() {
        val older = sample("older", lastSaved = 1_000L)
        val newer = sample("newer", lastSaved = 3_000L)
        val saved = sample("fresh", lastSaved = 4_000L)
        assertEquals("fresh", homeItems(listOf(older, newer, saved)).first().id.value)
        val edited =
            editItem(
                older,
                title = "Older edited",
                body = "changed",
                notes = emptyList(),
                tags = emptyList(),
                now = 9_000L,
            ) as EditResult.Saved
        val afterEdit = homeItems(listOf(edited.item, newer, saved))
        assertEquals(listOf("fresh", "newer", "older"), afterEdit.map { it.id.value })
        assertEquals(1_000L, edited.item.lastSavedAt)
        assertEquals(1_000L, edited.item.createdAt)
    }

    @Test
    fun anEditDoesNotMoveLastSavedAndAnEmptyTitleIsRefused() {
        val item = sample("kept", lastSaved = 1_000L)
        val refused = editItem(item, title = "  ", body = "x", notes = emptyList(), tags = emptyList(), now = 5_000L)
        assertTrue(refused is EditResult.TitleRequired)
        val saved =
            editItem(
                item,
                title = "Kept",
                body = "changed",
                notes = addNote(emptyList(), "n1", "2026-11-21", "why"),
                tags = listOf("ferry"),
                now = 4_000L,
            ) as EditResult.Saved
        assertEquals(1_000L, saved.item.lastSavedAt)
        assertEquals(1_000L, saved.item.createdAt)
        assertEquals(saved.item.updatedAt, saved.item.userEditedAt)
        val editedNote = replaceNoteText(saved.item.notes, "n1", "still why")
        assertEquals("2026-11-21", editedNote.single().writtenOn)
        val withToday = addNote(editedNote, "n2", "2026-11-22", "more")
        assertEquals("2026-11-22", withToday.last().writtenOn)
        assertEquals("n1", editedNote.single().id)
    }

    @Test
    fun anEmptyTitleDoesNotRunCreateTimeAutoTitle() {
        val item = sample("kept", lastSaved = 1_000L).copy(title = "Stored title", body = "First line of the body")
        val refused = editItem(item, title = "", body = item.body, notes = emptyList(), tags = emptyList(), now = 5_000L)
        assertTrue(refused is EditResult.TitleRequired)
        assertEquals("Stored title", item.title)
    }

    @Test
    fun anOrdinaryDetailShowsStoredFieldsAndOmitsEmptyOnes() {
        val item =
            sample("open", lastSaved = 1_000L).copy(
                type = ItemType.LINK,
                title = "Harbour chart",
                body = "Sunday boat",
                sourceUrl = "https://example.com/harbour",
                notes = listOf(PersonalNote("n1", "2026-11-21", "why")),
                tags = listOf("ferry"),
                attachments = listOf(AttachmentRef("a1", "chart.pdf")),
                sourceDomain = "example.com",
                sendingApp = "Messages",
                ocrText = "ocr words",
                snapshotText = "snapshot words",
                reminder = LocalSchedule("2026-12-21", 9, 0),
                foggyPreview = true,
            )
        val shown = detailContent(item, sensitiveUnlocked = false)
        assertTrue(shown.shown)
        assertEquals("Harbour chart", shown.title)
        assertEquals("Sunday boat", shown.body)
        assertEquals("https://example.com/harbour", shown.sourceUrl)
        assertEquals("why", shown.notes.single().text)
        assertEquals(listOf("ferry"), shown.tags)
        assertEquals("chart.pdf", shown.attachments.single().displayName)
        assertEquals(1_000L, shown.lastSavedAt)
        assertEquals("example.com", shown.sourceDomain)
        assertEquals("Messages", shown.sendingApp)
        assertEquals("ocr words", shown.ocrText)
        assertEquals("snapshot words", shown.snapshotText)
        assertEquals("2026-12-21", shown.reminder?.date)
        assertTrue(shown.foggyPreview)

        val sparse = detailContent(sample("sparse", lastSaved = 2_000L), sensitiveUnlocked = false)
        assertTrue(sparse.shown)
        assertEquals("Title", sparse.title)
        assertEquals("body", sparse.body)
        assertTrue(sparse.notes.isEmpty())
        assertTrue(sparse.tags.isEmpty())
        assertTrue(sparse.attachments.isEmpty())
        assertNull(sparse.sourceUrl)
        assertNull(sparse.ocrText)
        assertNull(sparse.snapshotText)
        assertNull(sparse.reminder)
        assertNull(sparse.expiry)
        assertFalse(sparse.foggyPreview)
    }

    @Test
    fun aLockedSensitiveDetailShowsNothing() {
        val item =
            sample("secret", lastSaved = 1_000L).copy(
                sensitive = true,
                type = ItemType.LINK,
                title = "HiddenTitle",
                body = "HiddenBody",
                sourceUrl = "https://secret.example/hidden",
                notes = listOf(PersonalNote("n1", "2026-11-21", "HiddenNote")),
                tags = listOf("hiddentag"),
                attachments = listOf(AttachmentRef("a1", "HiddenFile.pdf")),
                sourceDomain = "secret.example",
                sendingApp = "HiddenApp",
                ocrText = "HiddenOcr",
                snapshotText = "HiddenSnapshot",
                reminder = LocalSchedule("2026-12-21", 9, 0),
                foggyPreview = true,
            )
        val locked = detailContent(item, sensitiveUnlocked = false)
        assertFalse(locked.shown)
        assertEquals("", locked.title)
        assertEquals("", locked.body)
        assertTrue(locked.notes.isEmpty())
        assertTrue(locked.tags.isEmpty())
        assertTrue(locked.attachments.isEmpty())
        assertNull(locked.lastSavedAt)
        assertNull(locked.sourceUrl)
        assertNull(locked.sourceDomain)
        assertNull(locked.sendingApp)
        assertNull(locked.ocrText)
        assertNull(locked.snapshotText)
        assertNull(locked.reminder)
        assertNull(locked.expiry)
        assertFalse(locked.foggyPreview)
        val unlocked = detailContent(item, sensitiveUnlocked = true)
        assertTrue(unlocked.shown)
        assertEquals("HiddenTitle", unlocked.title)
        val open = detailContent(item.copy(sensitive = false), sensitiveUnlocked = false)
        assertTrue(open.shown)
        assertEquals("HiddenTitle", open.title)
    }

    private fun sample(
        id: String,
        lastSaved: Long,
    ): Item = createItem(ItemIds(), ItemType.NOTE, "Title", "body", now = lastSaved, draw = { id })
}
