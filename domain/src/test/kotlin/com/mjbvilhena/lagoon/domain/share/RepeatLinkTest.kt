package com.mjbvilhena.lagoon.domain.share

import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.item.ItemType
import com.mjbvilhena.lagoon.domain.item.PersonalNote
import com.mjbvilhena.lagoon.domain.item.createItem
import com.mjbvilhena.lagoon.domain.item.moveToTrash
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepeatLinkTest {
    @Test
    fun trackingDifferencesAreTheSameItemAndTheFirstUrlStays() {
        val first = "https://Example.com/tide/"
        val variants =
            listOf(
                "http://example.com/tide",
                "https://www.example.com/tide",
                "https://example.com/tide#section",
                "https://example.com/tide?utm_source=news",
                "https://example.com/tide?utm_campaign=a&utm_medium=b",
                "https://example.com/tide?fbclid=abc",
                "https://example.com/tide?gclid=abc",
                "https://example.com/tide?mc_eid=abc",
                "https://example.com/tide?igshid=abc",
                "https://www.youtube.com/watch?v=abc&si=track",
            )
        variants.forEach { second ->
            if (second.contains("youtube")) {
                assertEquals(
                    normaliseUrl("https://www.youtube.com/watch?v=abc"),
                    normaliseUrl(second),
                )
            } else {
                assertEquals(normaliseUrl(first), normaliseUrl(second))
            }
        }
        val existing = link("one", first, tags = listOf("travel"), body = "kept")
        val incoming = link("two", "http://www.example.com/tide/?utm_source=x", tags = listOf("sea"), leftover = "again")
        val updated =
            updateExistingLink(
                existing,
                incoming,
                5_000L,
                "2026-12-19",
                ItemIds(setOf("one", "two")),
            ) { "note-2" }
        assertEquals(first, updated.sourceUrl)
        assertEquals("kept", updated.body)
        assertEquals("one-title", updated.title)
        assertEquals(listOf("travel", "sea"), updated.tags)
        assertEquals(5_000L, updated.lastSavedAt)
        assertEquals(1_000L, updated.createdAt)
        assertEquals("again", updated.notes.last().text)
        assertEquals("2026-12-19", updated.notes.last().writtenOn)
    }

    @Test
    fun otherQueryParametersStayDistinct() {
        assertFalse(sameNormalisedUrl("https://example.com/order?id=1", "https://example.com/order?id=2"))
        assertFalse(sameNormalisedUrl("https://example.com/book?booking=aa", "https://example.com/book?booking=bb"))
        assertFalse(sameNormalisedUrl("https://example.com/watch?v=one&si=x", "https://example.com/watch?v=two&si=x"))
        val matches = matchRepeat(listOf(link("one", "https://example.com/order?id=1")), "https://example.com/order?id=2")
        assertTrue(routeRepeat(matches) is RepeatRoute.StoreNew)
    }

    @Test
    fun oneLiveMatchUpdatesAndIgnoresATrashedTwin() {
        val live = link("live", "https://example.com/tide")
        val trashed = moveToTrash(link("trash", "https://www.example.com/tide/"), 2_000L)
        val route = routeRepeat(matchRepeat(listOf(live, trashed), "http://example.com/tide"))
        assertTrue(route is RepeatRoute.UpdateOne)
        assertEquals("live", (route as RepeatRoute.UpdateOne).item.id.value)
    }

    @Test
    fun twoLiveMatchesAskAndTwoTrashedMatchesAsk() {
        val live =
            routeRepeat(
                matchRepeat(
                    listOf(link("a", "https://example.com/tide"), link("b", "https://www.example.com/tide/")),
                    "https://example.com/tide",
                ),
            )
        assertTrue(live is RepeatRoute.PickLive)
        val trashed =
            routeRepeat(
                matchRepeat(
                    listOf(
                        moveToTrash(link("t1", "https://example.com/old"), 2_000L),
                        moveToTrash(link("t2", "https://example.com/old/"), 2_000L),
                    ),
                    "https://example.com/old",
                ),
            )
        assertTrue(trashed is RepeatRoute.PickTrashed)
    }

    @Test
    fun oneTrashedMatchOffersRestore() {
        val route =
            routeRepeat(
                matchRepeat(
                    listOf(moveToTrash(link("t1", "https://example.com/old"), 2_000L)),
                    "https://example.com/old",
                ),
            )
        assertTrue(route is RepeatRoute.OfferRestore)
    }

    @Test
    fun previewStaysUntilAFetchSuppliesIt() {
        val existing =
            link("one", "https://example.com/tide").copy(snapshotText = "old preview", foggyPreview = true)
        val incoming =
            link("two", "https://example.com/tide").copy(snapshotText = "new preview", foggyPreview = false)
        val updated =
            updateExistingLink(existing, incoming, 5_000L, "2026-12-19", ItemIds(setOf("one"))) { "n" }
        assertEquals("old preview", updated.snapshotText)
        assertTrue(updated.foggyPreview)
        val refreshed =
            applyFetchedPreview(
                updated,
                RepeatPreview(snapshotText = "fetched", foggyPreview = false),
                6_000L,
            )
        assertEquals("fetched", refreshed.snapshotText)
        assertFalse(refreshed.foggyPreview)
        assertEquals(existing.snapshotText, updated.snapshotText)
    }

    @Test
    fun acceptedRestoreKeepsTheNoteAndTagsWithoutUserEditedAt() {
        val trashed =
            moveToTrash(
                link("t1", "https://example.com/old", tags = listOf("travel"), leftover = "first").copy(
                    lastSavedAt = 1_000L,
                    userEditedAt = 1_500L,
                    snapshotText = "kept preview",
                ),
                2_000L,
            )
        val incoming = link("two", "https://example.com/old", tags = listOf("sea"), leftover = "second note")
        val restored =
            acceptRestoreOffer(
                trashed,
                incoming,
                9_000L,
                "2026-12-19",
                ItemIds(setOf("t1")),
            ) { "note-new" }
        assertFalse(restored.inTrash)
        assertEquals(9_000L, restored.trashChangedAt)
        assertEquals(1_500L, restored.userEditedAt)
        assertEquals(1_000L, restored.lastSavedAt)
        assertEquals("kept preview", restored.snapshotText)
        assertEquals(listOf("travel", "sea"), restored.tags)
        assertEquals("second note", restored.notes.last().text)
        assertEquals("note-new", restored.notes.last().id)
        assertEquals("2026-12-19", restored.notes.last().writtenOn)
        assertEquals(trashed.title, restored.title)
        assertEquals(trashed.createdAt, restored.createdAt)
    }

    @Test
    fun sensitivePickerAndRestoreRowsAreNeutralUntilUnlock() {
        val item = link("secret", "https://example.com/secret").copy(sensitive = true, title = "Gate code")
        val locked = pickerRow(item, sensitiveUnlocked = false, typeLabel = "Link")
        assertTrue(locked.sensitiveNeutral)
        assertEquals("Sensitive", locked.title)
        val open = pickerRow(item, sensitiveUnlocked = true, typeLabel = "Link")
        assertFalse(open.sensitiveNeutral)
        assertEquals("Gate code", open.title)
        val offer = restoreOffer(item, sensitiveUnlocked = false)
        assertTrue(offer.sensitiveNeutral)
        assertEquals("Sensitive", offer.title)
        assertEquals("Gate code", restoreOffer(item, sensitiveUnlocked = true).title)
    }

    private fun link(
        id: String,
        url: String,
        tags: List<String> = emptyList(),
        body: String = "",
        leftover: String? = null,
    ): Item =
        createItem(
            ids = ItemIds(),
            type = ItemType.LINK,
            title = "$id-title",
            body = body,
            now = 1_000L,
            draw = { id },
            sourceUrl = url,
            notes = leftover?.let { listOf(PersonalNote("$id-note", "2026-11-21", it)) }.orEmpty(),
            tags = tags,
        )
}
