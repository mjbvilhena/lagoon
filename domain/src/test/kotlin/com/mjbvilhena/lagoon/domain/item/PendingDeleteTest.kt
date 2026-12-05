package com.mjbvilhena.lagoon.domain.item

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PendingDeleteTest {
    @Test
    fun aSnackbarKillUsesTheLaunchInstantAndAFinishedConfirmationKeepsItsInstant() {
        assertEquals(9_000L, pendingTrashInstant(confirmationEndedAt = null, openedAt = 9_000L))
        assertEquals(4_000L, pendingTrashInstant(confirmationEndedAt = 4_000L, openedAt = 9_000L))
    }

    @Test
    fun trashDoesNotChangeUserEditedAt() {
        val item =
            createItem(
                ids = ItemIds(),
                type = ItemType.NOTE,
                title = "Kept",
                body = "body",
                now = 1_000L,
                draw = { "kept" },
            ).copy(userEditedAt = 1_500L, updatedAt = 1_500L)
        val trashed = moveToTrash(item, endedAt = 4_000L)
        assertEquals(1_500L, trashed.userEditedAt)
        assertEquals(4_000L, trashed.trashedAt)
        assertEquals(4_000L, trashed.trashChangedAt)
        assertEquals(4_000L, trashed.updatedAt)
        assertEquals(item.lastSavedAt, trashed.lastSavedAt)
        val pending = PendingDelete(item.id, confirmationEndedAt = null)
        assertNull(pending.confirmationEndedAt)
        assertEquals(item.id, pending.itemId)
    }
}
