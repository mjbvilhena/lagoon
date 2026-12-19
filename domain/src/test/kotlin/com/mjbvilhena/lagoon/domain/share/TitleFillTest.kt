package com.mjbvilhena.lagoon.domain.share

import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.PersonalNote
import com.mjbvilhena.lagoon.domain.item.createItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleFillTest {
    @Test
    fun aPageTitleFillsAnEmptyTitle() {
        val item = link(title = "example.com/notes/1", url = "https://example.com/notes/1")
        val filled = applyArrivedTitle(item, now = 2_000L, pageTitle = "Harbour notes")
        assertEquals("Harbour notes", filled.title)
        assertEquals(item.createdAt, filled.createdAt)
        assertEquals(item.lastSavedAt, filled.lastSavedAt)
    }

    @Test
    fun noPageTitleUsesHostAndPathOfTheNormalisedUrl() {
        assertEquals(
            "example.com/notes/1",
            fillTitle(url = "https://WWW.Example.com/notes/1/"),
        )
        assertEquals("example.com", fillTitle(url = "https://example.com/"))
    }

    @Test
    fun aTokenLookingLinkUsesTheHostOnly() {
        assertEquals(
            "example.com",
            fillTitle(url = "https://example.com/reset?access_token=abc"),
        )
        assertTrue(isTokenLooking("https://example.com/reset?access_token=abc"))
    }

    @Test
    fun aFileNameKeepsItsFinalExtensionAndCapsAt120() {
        assertEquals("photo.jpg", fileTitle("photo.jpg"))
        assertEquals("scan.PDF", fillTitle(fileName = "scan.PDF"))
        val long = "a".repeat(130) + ".png"
        assertEquals(120, fileTitle(long)!!.length)
        assertEquals(long.take(120), fillTitle(fileName = long))
    }

    @Test
    fun aTypedTitleOrShareSubjectStaysWhenEnrichmentOrAFileNameArrives() {
        val subject = link(title = "Tide", url = "https://example.com/notes/1")
        assertEquals("Tide", applyArrivedTitle(subject, 2_000L, pageTitle = "Harbour notes").title)
        val typed = link(title = "My title", url = "https://example.com/notes/1")
        assertEquals("My title", applyArrivedTitle(typed, 2_000L, fileName = "photo.jpg").title)
        assertEquals(
            "Subject",
            fillTitle(
                subject = "Subject",
                typedTitle = "Typed",
                pageTitle = "Page",
                leftover = "Left",
                url = "https://example.com/a",
            ),
        )
        assertEquals(
            "Typed",
            fillTitle(typedTitle = "Typed", pageTitle = "Page", leftover = "Left", url = "https://example.com/a"),
        )
    }

    @Test
    fun leftoverTextYieldsToAPageTitleAndStaysInTheNote() {
        val item =
            link(
                title = "See tomorrow",
                url = "https://example.com/harbour",
                notes = listOf(PersonalNote("n1", "2026-11-21", "See tomorrow")),
            )
        val filled = applyArrivedTitle(item, 2_000L, pageTitle = "Harbour chart")
        assertEquals("Harbour chart", filled.title)
        assertEquals("See tomorrow", filled.notes.single().text)
        val fromFile = applyArrivedTitle(item, 2_000L, fileName = "chart.pdf")
        assertEquals("chart.pdf", fromFile.title)
        assertEquals("See tomorrow", fromFile.notes.single().text)
    }

    @Test
    fun titleOrderPrefersPageThenLeftoverThenHostAndPath() {
        assertEquals(
            "Page",
            fillTitle(pageTitle = "Page", leftover = "Left", url = "https://example.com/a"),
        )
        assertEquals(
            "Left",
            fillTitle(leftover = "Left", url = "https://example.com/a"),
        )
        assertEquals("photo.jpg", fillTitle(fileName = "photo.jpg", leftover = "Left"))
    }

    private fun link(
        title: String,
        url: String,
        notes: List<PersonalNote> = emptyList(),
    ) = createItem(
        ids = ItemIds(),
        type = ItemType.LINK,
        title = title,
        body = "",
        now = 1_000L,
        draw = { "item" },
        sourceUrl = url,
        notes = notes,
    )
}
