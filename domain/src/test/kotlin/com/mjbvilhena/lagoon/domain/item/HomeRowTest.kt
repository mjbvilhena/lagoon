package com.mjbvilhena.lagoon.domain.item

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeRowTest {
    @Test
    fun aLockedSensitiveRowShowsTypeAndSensitiveOnly() {
        val item = sample().copy(sensitive = true, title = "Gate code", sourceDomain = "secret.example")
        val row =
            homeRow(
                item,
                sensitiveUnlocked = false,
                typeLabel = "Note",
                savedDate = "2026-12-01",
                source = "secret.example",
            )
        assertTrue(row.sensitiveNeutral)
        assertEquals(SENSITIVE, row.title)
        assertEquals("Note", row.typeLabel)
        assertNull(row.savedDate)
        assertNull(row.source)
        assertNull(row.marker)
        assertFalse(row.title.contains("Gate"))
    }

    @Test
    fun anUnlockedSensitiveRowShowsTheTitle() {
        val item = sample().copy(sensitive = true, title = "Gate code")
        val row =
            homeRow(
                item,
                sensitiveUnlocked = true,
                typeLabel = "Note",
                savedDate = "2026-12-01",
                source = null,
            )
        assertFalse(row.sensitiveNeutral)
        assertEquals("Gate code", row.title)
        assertEquals("2026-12-01", row.savedDate)
    }

    private fun sample(): Item =
        createItem(
            ItemIds(emptySet()),
            ItemType.NOTE,
            "Ferry",
            "body",
            now = 1_000L,
            draw = { "note" },
        )
}
