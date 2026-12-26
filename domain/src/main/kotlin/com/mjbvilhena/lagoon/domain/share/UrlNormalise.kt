package com.mjbvilhena.lagoon.domain.share

import java.net.URI

private val TRACKING_NAMES = setOf("fbclid", "gclid", "mc_eid", "igshid")

private val YOUTUBE_HOSTS =
    setOf(
        "youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtu.be",
    )

/**
 * Match form for a repeat link. Scheme, a leading `www.`, a trailing slash,
 * the fragment, host case, and the named tracking parameters are ignored.
 * Any other query parameter stays, so an order id or a booking id is a
 * different item. The stored source URL is not rewritten.
 */
fun normaliseUrl(url: String): String {
    val parsed =
        try {
            URI(url.trim())
        } catch (_: Exception) {
            return url.trim().lowercase()
        }
    val host = normalisedHost(parsed.host) ?: return url.trim().lowercase()
    val path = normalisedPath(parsed.path)
    val query = remainingQuery(parsed.rawQuery, host)
    val user = parsed.userInfo?.let { "$it@" }.orEmpty()
    val port = if (parsed.port >= 0) ":${parsed.port}" else ""
    return buildString {
        append("https://")
        append(user)
        append(host)
        append(port)
        append(path)
        if (!query.isNullOrEmpty()) {
            append('?')
            append(query)
        }
    }
}

fun sameNormalisedUrl(
    left: String?,
    right: String?,
): Boolean {
    if (left.isNullOrBlank() || right.isNullOrBlank()) {
        return false
    }
    return normaliseUrl(left) == normaliseUrl(right)
}

private fun normalisedHost(host: String?): String? {
    val lowered = host?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
    return if (lowered.startsWith("www.")) lowered.removePrefix("www.") else lowered
}

private fun normalisedPath(path: String?): String {
    val raw = path.orEmpty()
    if (raw.isEmpty() || raw == "/") {
        return ""
    }
    return raw.trimEnd('/')
}

private fun remainingQuery(
    rawQuery: String?,
    host: String,
): String? {
    if (rawQuery.isNullOrEmpty()) {
        return null
    }
    val kept =
        rawQuery.split('&').filter { pair ->
            pair.isNotEmpty() && !trackingParam(pair.substringBefore('='), host)
        }
    return kept.takeIf { it.isNotEmpty() }?.joinToString("&")
}

private fun trackingParam(
    name: String,
    host: String,
): Boolean {
    val key = name.lowercase()
    if (key.startsWith("utm_")) {
        return true
    }
    if (key in TRACKING_NAMES) {
        return true
    }
    return key == "si" && host in YOUTUBE_HOSTS
}
