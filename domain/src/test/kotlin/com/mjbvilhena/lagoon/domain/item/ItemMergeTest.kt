package com.mjbvilhena.lagoon.domain.item

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemMergeTest {
    @Test
    fun aLaterUserEditThanTrashChangedAtClearsTrashAndKeepsTheEdit() {
        val trashed = installed(moveToTrash(sample("phone-b"), endedAt = 4_000L), "b")
        val edited =
            installed(
                applyUserEdit(
                    sample("phone-a"),
                    UserFieldEdit("From A", "edited", emptyList(), listOf("ferry"), null, null, emptyList(), true),
                    now = 5_000L,
                ),
                "a",
            )
        val merged = mergeItems(trashed, edited)
        assertEquals("From A", merged.title)
        assertEquals("edited", merged.body)
        assertEquals(listOf("ferry"), merged.tags)
        assertTrue(merged.sensitive)
        assertEquals(5_000L, merged.userEditedAt)
        assertFalse(merged.inTrash)
        assertNull(merged.trashedAt)
        assertEquals(4_000L, merged.trashChangedAt)
    }

    @Test
    fun equalUserEditedAtAndTrashChangedAtUsesTheLowerInstallId() {
        val trashFromB = installed(moveToTrash(sample("b"), endedAt = 4_000L).copy(userEditedAt = 4_000L), "b")
        val editFromA =
            installed(
                sample("a").copy(
                    title = "Edited",
                    userEditedAt = 4_000L,
                    updatedAt = 4_000L,
                    inTrash = false,
                ),
                "a",
            )
        val editWins = mergeItems(trashFromB, editFromA)
        assertFalse(editWins.inTrash)
        assertNull(editWins.trashedAt)
        assertEquals("Edited", editWins.title)
        assertEquals(4_000L, editWins.trashChangedAt)

        val trashFromA = installed(moveToTrash(sample("a"), endedAt = 4_000L).copy(userEditedAt = 4_000L, title = "Kept"), "a")
        val editFromB =
            installed(
                sample("b").copy(title = "Edited", userEditedAt = 4_000L, updatedAt = 4_000L),
                "b",
            )
        val trashWins = mergeItems(trashFromA, editFromB)
        assertTrue(trashWins.inTrash)
        assertEquals(4_000L, trashWins.trashedAt)
        assertEquals(4_000L, trashWins.trashChangedAt)
        assertEquals("Kept", trashWins.title)
    }

    @Test
    fun aSystemWriteLeavesTrashFieldsAndUserEditedAt() {
        val trashed = moveToTrash(sample("item").copy(userEditedAt = 1_500L, updatedAt = 1_500L), endedAt = 4_000L)
        val system =
            applySystemWrite(trashed, now = 8_000L) { it.copy(ocrText = "recognised", snapshotText = "page") }
        val merged = mergeItems(installed(trashed, "a"), installed(system, "a"))
        assertTrue(merged.inTrash)
        assertEquals(4_000L, merged.trashedAt)
        assertEquals(4_000L, merged.trashChangedAt)
        assertEquals(1_500L, merged.userEditedAt)
        assertEquals("recognised", merged.ocrText)
        assertEquals("page", merged.snapshotText)
        assertEquals(8_000L, merged.updatedAt)
    }

    @Test
    fun anOlderUserEditStaysInTrashAndKeepsItsFields() {
        val trashed = installed(moveToTrash(sample("b").copy(title = "Original"), endedAt = 6_000L), "b")
        val older =
            installed(
                applyUserEdit(
                    sample("a"),
                    UserFieldEdit("Older edit", "kept body", emptyList(), listOf("home"), null, null, emptyList(), false),
                    now = 5_000L,
                ),
                "a",
            )
        val merged = mergeItems(trashed, older)
        assertTrue(merged.inTrash)
        assertEquals(6_000L, merged.trashedAt)
        assertEquals(6_000L, merged.trashChangedAt)
        assertEquals("Older edit", merged.title)
        assertEquals("kept body", merged.body)
        assertEquals(listOf("home"), merged.tags)
        assertEquals(5_000L, merged.userEditedAt)
        val restored = restoreFromTrash(merged, restoredAt = 7_000L)
        assertEquals("Older edit", restored.title)
        assertEquals("kept body", restored.body)
        assertFalse(restored.inTrash)
    }

    @Test
    fun inTrashMergesByLaterTrashChangedAtAndUpdatedAtDoesNotDecide() {
        val restored =
            installed(
                restoreFromTrash(moveToTrash(sample("a"), endedAt = 4_000L), restoredAt = 8_000L)
                    .copy(updatedAt = 8_000L),
                "a",
            )
        val staleTrash =
            installed(
                moveToTrash(sample("b"), endedAt = 4_000L).copy(updatedAt = 9_000L, ocrText = "late ocr"),
                "b",
            )
        val merged = mergeItems(restored, staleTrash)
        assertFalse(merged.inTrash)
        assertNull(merged.trashedAt)
        assertEquals(8_000L, merged.trashChangedAt)
        assertEquals("late ocr", merged.ocrText)
    }

    @Test
    fun equalTrashChangedAtUsesTheLowerInstallId() {
        val restoreA = installed(restoreFromTrash(moveToTrash(sample("a"), endedAt = 3_000L), restoredAt = 5_000L), "a")
        val trashB = installed(moveToTrash(sample("b"), endedAt = 5_000L), "b")
        val restoreWins = mergeItems(restoreA, trashB)
        assertFalse(restoreWins.inTrash)
        assertEquals(5_000L, restoreWins.trashChangedAt)

        val trashA = installed(moveToTrash(sample("a"), endedAt = 5_000L), "a")
        val restoreB = installed(restoreFromTrash(moveToTrash(sample("b"), endedAt = 3_000L), restoredAt = 5_000L), "b")
        val trashWins = mergeItems(trashA, restoreB)
        assertTrue(trashWins.inTrash)
        assertEquals(5_000L, trashWins.trashedAt)
        assertEquals(5_000L, trashWins.trashChangedAt)
    }

    @Test
    fun aBackgroundWriteDoesNotSetTrashChangedAtSoALaterTrashRecordWins() {
        val live = sample("a")
        val background = applySystemWrite(live, now = 9_000L) { it.copy(ocrText = "ocr") }
        assertNull(background.trashChangedAt)
        val trashed = moveToTrash(sample("b"), endedAt = 4_000L)
        val merged = mergeItems(installed(background, "a"), installed(trashed, "b"))
        assertTrue(merged.inTrash)
        assertEquals(4_000L, merged.trashChangedAt)
        assertEquals("ocr", merged.ocrText)
        assertEquals(9_000L, merged.updatedAt)
    }

    @Test
    fun togglingSensitiveOnAMergeSetsUserEditedAt() {
        val trashed = installed(moveToTrash(sample("b").copy(sensitive = false), endedAt = 4_000L), "b")
        val toggled = installed(toggleSensitive(sample("a"), now = 5_000L), "a")
        val merged = mergeItems(trashed, toggled)
        assertTrue(merged.sensitive)
        assertEquals(5_000L, merged.userEditedAt)
        assertFalse(merged.inTrash)
        assertEquals(4_000L, merged.trashChangedAt)
    }

    private fun sample(
        @Suppress("UNUSED_PARAMETER") id: String,
    ): Item = createItem(ItemIds(), ItemType.NOTE, "Kept", "body", now = 1_000L, draw = { "same" })

    private fun installed(
        item: Item,
        installId: String,
    ): InstalledItem = InstalledItem(item, installId)
}
