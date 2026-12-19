package com.mjbvilhena.lagoon.domain.item

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemTrashTest {
    @Test
    fun undoEndingMovesTheItemToTrashAndWritesNoTombstoneFields() {
        val item = sample().copy(userEditedAt = 1_500L, updatedAt = 1_500L)
        val trashed = moveToTrash(item, endedAt = 4_000L)
        assertTrue(trashed.inTrash)
        assertEquals(4_000L, trashed.trashedAt)
        assertEquals(4_000L, trashed.trashChangedAt)
        assertEquals(4_000L, trashed.updatedAt)
        assertEquals(1_500L, trashed.userEditedAt)
        assertEquals(item.title, trashed.title)
        assertEquals(item.sensitive, trashed.sensitive)
    }

    @Test
    fun restoreClearsTrashAndLeavesOtherFields() {
        val trashed =
            moveToTrash(
                sample().copy(sensitive = true, userEditedAt = 1_500L, updatedAt = 1_500L, reminder = LocalSchedule("2026-12-01", 9, 0)),
                endedAt = 4_000L,
            )
        val restored = restoreFromTrash(trashed, restoredAt = 5_000L)
        assertFalse(restored.inTrash)
        assertNull(restored.trashedAt)
        assertEquals(5_000L, restored.trashChangedAt)
        assertEquals(5_000L, restored.updatedAt)
        assertEquals(1_500L, restored.userEditedAt)
        assertTrue(restored.sensitive)
        assertEquals(trashed.title, restored.title)
        assertEquals(trashed.body, restored.body)
        assertEquals(trashed.reminder, restored.reminder)
        assertEquals(trashed.lastSavedAt, restored.lastSavedAt)
    }

    @Test
    fun daysLeftRoundUpAndTheDeadlineShowsNoCount() {
        val trashedAt = 1_000L
        assertEquals(30, trashDaysLeft(trashedAt, trashedAt))
        assertEquals(1, trashDaysLeft(trashedAt, trashDeadline(trashedAt) - 1L))
        assertEquals(1, trashDaysLeft(trashedAt, trashDeadline(trashedAt) - TRASH_DAY_MS))
        assertEquals(2, trashDaysLeft(trashedAt, trashDeadline(trashedAt) - TRASH_DAY_MS - 1L))
        assertNull(trashDaysLeft(trashedAt, trashDeadline(trashedAt)))
        assertNull(trashDaysLeft(trashedAt, trashDeadline(trashedAt) + 1L))
        assertTrue(trashHasEnded(moveToTrash(sample(), endedAt = trashedAt), trashDeadline(trashedAt)))
        assertFalse(trashHasEnded(moveToTrash(sample(), endedAt = trashedAt), trashDeadline(trashedAt) - 1L))
    }

    @Test
    fun aLockedSensitiveTrashRowHidesTheTitleUntilUnlock() {
        val item = moveToTrash(sample().copy(sensitive = true, title = "Gate code"), endedAt = 2_000L)
        val locked = trashRow(item, now = 2_000L, sensitiveUnlocked = false, typeLabel = "Note")
        assertEquals(SENSITIVE, locked.title)
        assertTrue(locked.sensitiveNeutral)
        assertEquals("30 days left", locked.daysLabel)
        val open = trashRow(item, now = 2_000L, sensitiveUnlocked = true, typeLabel = "Note")
        assertEquals("Gate code", open.title)
        assertFalse(open.sensitiveNeutral)
        assertFalse(trashActionAllowed(item, sensitiveUnlocked = false))
        assertTrue(trashActionAllowed(item, sensitiveUnlocked = true))
        assertTrue(trashActionAllowed(item.copy(sensitive = false), sensitiveUnlocked = false))
    }

    @Test
    fun aLaterUserEditClearsTrashAndLeavesTrashChangedAt() {
        val trashed = moveToTrash(sample(), endedAt = 4_000L)
        val edited =
            applyUserEdit(
                trashed,
                UserFieldEdit("Edited", "body", emptyList(), emptyList(), null, null, emptyList(), false),
                now = 5_000L,
            )
        assertFalse(edited.inTrash)
        assertNull(edited.trashedAt)
        assertEquals(4_000L, edited.trashChangedAt)
        assertEquals(5_000L, edited.userEditedAt)
        assertEquals("Edited", edited.title)
    }

    @Test
    fun togglingTheSensitiveMarkIsAUserEditThatLeavesTrash() {
        val trashed = moveToTrash(sample().copy(sensitive = true), endedAt = 4_000L)
        val toggled = toggleSensitive(trashed, now = 6_000L)
        assertFalse(toggled.sensitive)
        assertFalse(toggled.inTrash)
        assertNull(toggled.trashedAt)
        assertEquals(4_000L, toggled.trashChangedAt)
        assertEquals(6_000L, toggled.userEditedAt)
    }

    @Test
    fun aSystemWriteLeavesTrashAndUserEditedAt() {
        val trashed = moveToTrash(sample().copy(userEditedAt = 1_500L, updatedAt = 1_500L), endedAt = 4_000L)
        val written = applySystemWrite(trashed, now = 7_000L) { it.copy(ocrText = "ocr") }
        assertTrue(written.inTrash)
        assertEquals(4_000L, written.trashedAt)
        assertEquals(4_000L, written.trashChangedAt)
        assertEquals(1_500L, written.userEditedAt)
        assertEquals("ocr", written.ocrText)
        assertEquals(7_000L, written.updatedAt)
    }

    private fun sample(): Item = createItem(ItemIds(), ItemType.NOTE, "Kept", "body", now = 1_000L, draw = { "kept" })
}
