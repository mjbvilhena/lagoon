package com.mjbvilhena.lagoon.domain.share

import com.mjbvilhena.lagoon.domain.item.Item
import com.mjbvilhena.lagoon.domain.item.applySystemWrite
import java.net.URI

const val TITLE_CAP = 120

/**
 * Shared title order: share subject, then a title he typed, then the page
 * title or the file name, then leftover text, then host and path.
 * Host only when the link is token-looking.
 */
fun fillTitle(
    subject: String? = null,
    typedTitle: String? = null,
    pageTitle: String? = null,
    fileName: String? = null,
    leftover: String? = null,
    url: String? = null,
): String {
    suppliedTitle(subject)?.let { return it }
    suppliedTitle(typedTitle)?.let { return it }
    suppliedTitle(pageTitle)?.let { return it.take(TITLE_CAP) }
    fileTitle(fileName)?.let { return it }
    leftoverTitle(leftover)?.let { return it }
    if (url != null) {
        return hostAndPathTitle(url)
    }
    return ""
}

/** The file's display name, including its final extension, capped at 120 characters. */
fun fileTitle(displayName: String?): String? {
    val name = displayName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return name.take(TITLE_CAP)
}

fun hostAndPathTitle(url: String): String {
    val parsed =
        try {
            URI(url)
        } catch (_: Exception) {
            return url.take(TITLE_CAP)
        }
    if (isTokenLooking(url)) {
        return parsed.host.orEmpty()
    }
    val normalised =
        try {
            URI(normaliseUrl(url))
        } catch (_: Exception) {
            parsed
        }
    val host = normalised.host.orEmpty().ifEmpty { parsed.host.orEmpty() }
    val path = normalised.path.orEmpty().trimEnd('/')
    return if (path.isEmpty()) host else host + path
}

/**
 * A page title or a file name fills an empty title. A subject or a title he
 * typed stays. Leftover text yields, and the leftover note is unchanged.
 */
fun applyArrivedTitle(
    item: Item,
    now: Long,
    pageTitle: String? = null,
    fileName: String? = null,
): Item {
    val arrived = suppliedTitle(pageTitle)?.take(TITLE_CAP) ?: fileTitle(fileName) ?: return item
    if (!titleMayFill(item)) {
        return item
    }
    if (item.title == arrived) {
        return item
    }
    return applySystemWrite(item, now) { current -> current.copy(title = arrived) }
}

internal fun titleMayFill(item: Item): Boolean {
    val leftover = item.notes.firstOrNull()?.text
    if (leftoverTitle(leftover) == item.title) {
        return true
    }
    val url = item.sourceUrl ?: return item.title.isBlank()
    return item.title == hostAndPathTitle(url) || item.title.isBlank()
}

private fun suppliedTitle(value: String?): String? = value?.trim()?.takeIf { it.isNotEmpty() }

private fun leftoverTitle(leftover: String?): String? =
    leftover
        ?.lineSequence()
        ?.firstOrNull()
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?.take(TITLE_CAP)
