package com.mjbvilhena.lagoon.domain.search

import com.mjbvilhena.lagoon.domain.item.SENSITIVE

const val NOTHING_MATCHED = "Nothing matched."

const val SEARCH_MARK_START = "\u0001"

const val SEARCH_MARK_END = "\u0002"

/**
 * US-50 weights. Snapshot text is weight 1, the same as body.
 * The data layer receives these numbers and does not choose them.
 */
data class SearchWeights(
    val title: Double,
    val tags: Double,
    val note: Double,
    val body: Double,
    val extracted: Double,
    val ocr: Double,
    val snapshot: Double,
)

val SEARCH_WEIGHTS =
    SearchWeights(
        title = 10.0,
        tags = 5.0,
        note = 3.0,
        body = 1.0,
        extracted = 1.0,
        ocr = 1.0,
        snapshot = 1.0,
    )

data class SearchMatch(
    val itemId: String,
    val score: Double,
    val phrase: Boolean,
    val lastSavedAt: Long,
    val sensitive: Boolean,
    val inTrash: Boolean,
    val matchedFields: Set<String> = emptySet(),
)

/** Marker characters bracket each matched word. They are not shown. */
data class MarkedText(
    val title: String,
    val snippet: String,
)

data class TextSpan(
    val start: Int,
    val end: Int,
)

data class SearchRow(
    val itemId: String,
    val title: String,
    val titleSpans: List<TextSpan>,
    val snippet: String,
    val snippetSpans: List<TextSpan>,
    val sensitiveNeutral: Boolean = false,
)

sealed class SearchPresentation {
    data object Home : SearchPresentation()

    data object Miss : SearchPresentation()

    data class Hits(
        val rows: List<SearchRow>,
    ) : SearchPresentation()
}

/**
 * The index behind search. Weights and which rows are visible stay in this layer.
 * A sensitive row is not decorated: [marked] is only called for rows this layer keeps.
 */
interface SearchIndex {
    fun match(
        words: List<String>,
        weights: SearchWeights,
    ): List<SearchMatch>

    fun marked(
        itemId: String,
        words: List<String>,
    ): MarkedText
}

private val WORD = Regex("\\p{L}+|\\p{N}+")

/** Letters and digits only. `"`, `-`, `*`, and operator words stay words, not syntax. */
fun searchWords(query: String): List<String> = WORD.findAll(query).map { it.value }.toList()

fun ftsMatch(words: List<String>): String = words.joinToString(" OR ") { word -> "\"$word\"*" }

fun ftsPhrase(words: List<String>): String? {
    if (words.size < 2) {
        return null
    }
    return "\"" + words.joinToString(" ") + "\""
}

fun plainAndSpans(marked: String): Pair<String, List<TextSpan>> {
    val plain = StringBuilder()
    val spans = ArrayList<TextSpan>()
    var index = 0
    while (index < marked.length) {
        if (marked.startsWith(SEARCH_MARK_START, index)) {
            val end = marked.indexOf(SEARCH_MARK_END, index + SEARCH_MARK_START.length)
            if (end < 0) {
                plain.append(marked.substring(index))
                break
            }
            val start = plain.length
            plain.append(marked.substring(index + SEARCH_MARK_START.length, end))
            if (plain.length > start) {
                spans.add(TextSpan(start, plain.length))
            }
            index = end + SEARCH_MARK_END.length
        } else {
            plain.append(marked[index])
            index += 1
        }
    }
    return plain.toString() to spans
}

private val NON_TAG_FIELDS = setOf("title", "note", "body", "extracted", "ocr", "snapshot")

/** A locked sensitive item is returned only when the match is on a tag and on no other field. */
fun lockedSensitiveTagHit(match: SearchMatch): Boolean =
    match.sensitive &&
        "tags" in match.matchedFields &&
        match.matchedFields.none { field -> field in NON_TAG_FIELDS }

/**
 * Empty and whitespace queries follow the home list. Any other query is a search.
 * Trash stays out. A locked sensitive item is a tag-only neutral row. After the
 * session unlock, a sensitive item is decorated like an ordinary item.
 */
fun presentSearch(
    query: String,
    index: SearchIndex,
    sensitiveUnlocked: Boolean = false,
): SearchPresentation {
    if (query.trim().isEmpty()) {
        return SearchPresentation.Home
    }
    val words = searchWords(query)
    if (words.isEmpty()) {
        return SearchPresentation.Miss
    }
    val visible =
        index
            .match(words, SEARCH_WEIGHTS)
            .filter { match ->
                !match.inTrash &&
                    (
                        !match.sensitive ||
                            sensitiveUnlocked ||
                            lockedSensitiveTagHit(match)
                    )
            }.sortedWith(SEARCH_ORDER)
    if (visible.isEmpty()) {
        return SearchPresentation.Miss
    }
    return SearchPresentation.Hits(
        visible.map { match ->
            if (match.sensitive && !sensitiveUnlocked) {
                SearchRow(
                    itemId = match.itemId,
                    title = SENSITIVE,
                    titleSpans = emptyList(),
                    snippet = "",
                    snippetSpans = emptyList(),
                    sensitiveNeutral = true,
                )
            } else {
                val marked = index.marked(match.itemId, words)
                val title = plainAndSpans(marked.title)
                val snippet = plainAndSpans(marked.snippet)
                val snippetText = snippet.first.ifEmpty { title.first }
                val snippetSpans = if (snippet.first.isEmpty()) title.second else snippet.second
                SearchRow(
                    itemId = match.itemId,
                    title = title.first,
                    titleSpans = title.second,
                    snippet = snippetText,
                    snippetSpans = snippetSpans,
                )
            }
        },
    )
}

private val SEARCH_ORDER =
    compareBy<SearchMatch> { it.score }
        .thenByDescending { it.phrase }
        .thenByDescending { it.lastSavedAt }
        .thenBy { it.itemId }
