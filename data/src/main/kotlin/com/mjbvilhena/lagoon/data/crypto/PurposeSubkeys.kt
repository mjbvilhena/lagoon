package com.mjbvilhena.lagoon.data.crypto

import com.mjbvilhena.lagoon.domain.vault.ROOT_KEY_BYTES
import com.mjbvilhena.lagoon.domain.vault.wipe
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * HKDF-SHA256 from the Argon2id root, one 32-byte result per purpose.
 * The salt is empty, which RFC 5869 defines as 32 zero bytes. The info is the
 * purpose label below, UTF-8. A subkey is not written to disk.
 *
 * ADR-0006 names the four purposes and does not name these info bytes.
 * They are `database`, `files`, `records`, and `zip`.
 */
enum class SubkeyPurpose(
    val info: String,
) {
    DATABASE("database"),
    FILES("files"),
    RECORDS("records"),
    ZIP("zip"),
}

fun purposeSubkey(
    root: ByteArray,
    purpose: SubkeyPurpose,
): ByteArray {
    require(root.size == ROOT_KEY_BYTES)
    return hkdfSha256(root, purpose.info.toByteArray(Charsets.UTF_8), ROOT_KEY_BYTES)
}

private fun hkdfSha256(
    ikm: ByteArray,
    info: ByteArray,
    length: Int,
): ByteArray {
    val salt = ByteArray(32)
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(salt, "HmacSHA256"))
    val prk = mac.doFinal(ikm)
    try {
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        val out = ByteArray(length)
        var previous = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            mac.reset()
            mac.update(previous)
            mac.update(info)
            mac.update(counter.toByte())
            previous = mac.doFinal()
            val take = minOf(previous.size, length - offset)
            previous.copyInto(out, offset, 0, take)
            offset += take
            counter += 1
        }
        return out
    } finally {
        prk.wipe()
    }
}
