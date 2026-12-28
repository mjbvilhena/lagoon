package com.mjbvilhena.lagoon.domain.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {
    @Test
    fun operatorsAreWordsAndABlankQueryIsTheHomeList() {
        assertEquals(listOf("AND", "NEAR"), searchWords("\" - * AND NEAR"))
        assertEquals(listOf("cafe", "caf"), searchWords("cafe caf"))
        assertTrue(searchWords("*\"-").isEmpty())
        assertEquals("\"AND\"* OR \"NEAR\"*", ftsMatch(searchWords("AND NEAR")))
        assertEquals("\"sunday boat\"", ftsPhrase(listOf("sunday", "boat")))
        assertEquals(null, ftsPhrase(listOf("alpha")))
        assertTrue(presentSearch("   ", index()) is SearchPresentation.Home)
        assertTrue(presentSearch("*\"-", index()) is SearchPresentation.Miss)
    }

    @Test
    fun aHigherScoreBeatsRecencyAndAPhraseOnlyBreaksATie() {
        val olderTitle =
            hit("title", score = -10.0, phrase = false, saved = 1L)
        val newerBody =
            hit("body", score = -1.0, phrase = true, saved = 9L)
        val phrase =
            hit("phrase", score = -3.0, phrase = true, saved = 2L)
        val scattered =
            hit("scattered", score = -3.0, phrase = false, saved = 8L)
        val rows = present(olderTitle, newerBody, phrase, scattered)
        assertEquals(listOf("title", "phrase", "scattered", "body"), rows)
    }

    @Test
    fun theSameMatchesKeepTheSameOrder() {
        val first = hit("b", score = -2.0, phrase = false, saved = 5L)
        val second = hit("a", score = -2.0, phrase = false, saved = 5L)
        val once = present(first, second)
        val twice = present(second, first)
        assertEquals(once, twice)
        assertEquals(listOf("a", "b"), once)
    }

    @Test
    fun sensitiveAndTrashRowsAreNotDecorated() {
        val marked = mutableListOf<String>()
        val index =
            FakeIndex(
                listOf(
                    hit("secret", score = -20.0, phrase = false, saved = 9L, sensitive = true),
                    hit("gone", score = -20.0, phrase = false, saved = 9L, inTrash = true),
                    hit("kept", score = -1.0, phrase = false, saved = 1L),
                ),
                onMarked = { id -> marked.add(id) },
            )
        val presentation = presentSearch("kept", index)
        val hits = presentation as SearchPresentation.Hits
        assertEquals(listOf("kept"), hits.rows.map { it.itemId })
        assertEquals(listOf("kept"), marked)
        assertEquals("kept", hits.rows.single().title)
        assertEquals(listOf(TextSpan(0, 4)), hits.rows.single().snippetSpans)
        assertTrue(
            hits.rows
                .single()
                .snippet
                .contains("kept"),
        )
    }

    @Test
    fun noVisibleRowSaysNothingMatched() {
        val presentation = presentSearch("missing", index(hit("secret", -5.0, false, 1L, sensitive = true)))
        assertTrue(presentation is SearchPresentation.Miss)
        assertEquals("Nothing matched.", NOTHING_MATCHED)
    }

    @Test
    fun aLockedSensitiveTagWordReturnsTheNeutralRowAndOtherWordsReturnNothing() {
        val tagged =
            hit(
                "secret",
                score = -5.0,
                phrase = false,
                saved = 1L,
                sensitive = true,
                matchedFields = setOf("tags"),
            )
        val titled =
            hit(
                "secret",
                score = -10.0,
                phrase = false,
                saved = 1L,
                sensitive = true,
                matchedFields = setOf("title"),
            )
        val tagHits = presentSearch("home", index(tagged)) as SearchPresentation.Hits
        assertEquals(listOf("secret"), tagHits.rows.map { it.itemId })
        assertTrue(tagHits.rows.single().sensitiveNeutral)
        assertEquals("Sensitive", tagHits.rows.single().title)
        assertEquals("", tagHits.rows.single().snippet)
        assertTrue(
            tagHits.rows
                .single()
                .titleSpans
                .isEmpty(),
        )
        assertTrue(
            tagHits.rows
                .single()
                .snippetSpans
                .isEmpty(),
        )
        assertTrue(presentSearch("gate", index(titled)) is SearchPresentation.Miss)
        val unlocked = presentSearch("gate", index(titled), sensitiveUnlocked = true) as SearchPresentation.Hits
        assertEquals("secret", unlocked.rows.single().title)
        assertFalse(unlocked.rows.single().sensitiveNeutral)
    }

    @Test
    fun markersBecomeSpansAndThePlainTextDropsThem() {
        val parsed = plainAndSpans("aa${SEARCH_MARK_START}boat${SEARCH_MARK_END} bb")
        assertEquals("aaboat bb", parsed.first)
        assertEquals(listOf(TextSpan(2, 6)), parsed.second)
        assertFalse(parsed.first.contains(SEARCH_MARK_START))
    }

    private fun present(vararg matches: SearchMatch): List<String> {
        val presentation = presentSearch("alpha", index(*matches))
        return (presentation as SearchPresentation.Hits).rows.map { it.itemId }
    }

    private fun index(vararg matches: SearchMatch): FakeIndex = FakeIndex(matches.toList())

    private fun hit(
        id: String,
        score: Double,
        phrase: Boolean,
        saved: Long,
        sensitive: Boolean = false,
        inTrash: Boolean = false,
        matchedFields: Set<String> = emptySet(),
    ): SearchMatch =
        SearchMatch(
            itemId = id,
            score = score,
            phrase = phrase,
            lastSavedAt = saved,
            sensitive = sensitive,
            inTrash = inTrash,
            matchedFields = matchedFields,
        )
}

private class FakeIndex(
    private val matches: List<SearchMatch>,
    private val onMarked: (String) -> Unit = {},
) : SearchIndex {
    override fun match(
        words: List<String>,
        weights: SearchWeights,
    ): List<SearchMatch> {
        assertEquals(SEARCH_WEIGHTS, weights)
        return matches
    }

    override fun marked(
        itemId: String,
        words: List<String>,
    ): MarkedText {
        onMarked(itemId)
        return MarkedText(
            title = "$SEARCH_MARK_START$itemId$SEARCH_MARK_END",
            snippet = "",
        )
    }
}
