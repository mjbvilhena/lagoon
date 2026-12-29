package com.mjbvilhena.lagoon.domain.preview

import java.net.InetAddress
import java.net.URI

private val LOCAL_SUFFIXES = listOf(".local", ".lan", ".internal")

/** True when a preview fetch must not use this URL host. */
fun skippedUrlHost(host: String?): Boolean {
    val cleaned = cleanHost(host) ?: return true
    if (ipLiteralBytes(cleaned) != null) {
        return true
    }
    if (!cleaned.contains('.')) {
        return true
    }
    val folded = cleaned.lowercase()
    return LOCAL_SUFFIXES.any { folded.endsWith(it) }
}

/**
 * True when a resolved or connected address is not a public unicast host.
 * Public addresses reached through a DNS name are allowed. An IP literal in
 * the URL is already refused by [skippedUrlHost].
 */
fun skippedNetworkAddress(address: ByteArray): Boolean {
    if (address.size == 4) {
        return skippedIpv4(address)
    }
    if (address.size != 16) {
        return true
    }
    if (ipv4Mapped(address)) {
        return skippedIpv4(address.copyOfRange(12, 16))
    }
    if (address.all { it == 0.toByte() }) {
        return true
    }
    if (loopbackV6(address) || uniqueLocal(address) || linkLocalV6(address) || multicastV6(address)) {
        return true
    }
    return false
}

fun hostOf(url: String): String? =
    try {
        cleanHost(URI(url).host)
    } catch (_: Exception) {
        null
    }

fun schemeOf(url: String): String? =
    try {
        URI(url).scheme?.lowercase()
    } catch (_: Exception) {
        null
    }

fun allowedPreviewScheme(url: String): Boolean {
    val scheme = schemeOf(url) ?: return false
    return scheme == "http" || scheme == "https"
}

/** `http` becomes `https`. Any other scheme is unchanged. */
fun httpsPreviewUrl(url: String): String? {
    val parsed =
        try {
            URI(url)
        } catch (_: Exception) {
            return null
        }
    val scheme = parsed.scheme?.lowercase() ?: return null
    if (scheme != "http" && scheme != "https") {
        return null
    }
    if (scheme == "https") {
        return url
    }
    return URI(
        "https",
        parsed.userInfo,
        parsed.host,
        parsed.port,
        parsed.path,
        parsed.query,
        parsed.fragment,
    ).toString()
}

fun ipLiteralBytes(host: String): ByteArray? {
    val cleaned = cleanHost(host) ?: return null
    if (!looksLikeIpLiteral(cleaned)) {
        return null
    }
    return try {
        InetAddress.getByName(cleaned).address
    } catch (_: Exception) {
        null
    }
}

internal fun cleanHost(host: String?): String? {
    val trimmed = host?.trim()?.trim('.') ?: return null
    if (trimmed.isEmpty()) {
        return null
    }
    return if (trimmed.startsWith('[') && trimmed.endsWith(']')) {
        trimmed.substring(1, trimmed.length - 1)
    } else {
        trimmed
    }
}

private fun looksLikeIpLiteral(host: String): Boolean {
    if (host.contains(':')) {
        return true
    }
    val parts = host.split('.')
    return parts.size == 4 && parts.all { part -> part.isNotEmpty() && part.all(Char::isDigit) }
}

private fun skippedIpv4(address: ByteArray): Boolean {
    val a = address[0].toInt() and 0xff
    val b = address[1].toInt() and 0xff
    if (a == 0 || a == 10 || a == 127) {
        return true
    }
    if (a == 169 && b == 254) {
        return true
    }
    if (a == 172 && b in 16..31) {
        return true
    }
    if (a == 192 && b == 168) {
        return true
    }
    if (a == 100 && b in 64..127) {
        return true
    }
    if (a in 224..239) {
        return true
    }
    return false
}

private fun ipv4Mapped(address: ByteArray): Boolean {
    for (index in 0 until 10) {
        if (address[index] != 0.toByte()) {
            return false
        }
    }
    return address[10] == 0xff.toByte() && address[11] == 0xff.toByte()
}

private fun loopbackV6(address: ByteArray): Boolean {
    for (index in 0 until 15) {
        if (address[index] != 0.toByte()) {
            return false
        }
    }
    return address[15] == 1.toByte()
}

private fun uniqueLocal(address: ByteArray): Boolean = (address[0].toInt() and 0xfe) == 0xfc

private fun linkLocalV6(address: ByteArray): Boolean {
    val first = address[0].toInt() and 0xff
    val second = address[1].toInt() and 0xff
    return first == 0xfe && (second and 0xc0) == 0x80
}

private fun multicastV6(address: ByteArray): Boolean = (address[0].toInt() and 0xff) == 0xff
