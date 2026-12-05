package com.mjbvilhena.lagoon.data.crypto

import com.google.crypto.tink.AccessesPartialKey
import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.streamingaead.AesGcmHkdfStreamingKey
import com.google.crypto.tink.streamingaead.PredefinedStreamingAeadParameters
import com.google.crypto.tink.subtle.AesGcmHkdfStreaming
import com.google.crypto.tink.util.SecretBytes
import com.mjbvilhena.lagoon.domain.vault.ROOT_KEY_BYTES
import com.mjbvilhena.lagoon.domain.vault.VaultHeader
import com.mjbvilhena.lagoon.domain.vault.wipe
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * Object kinds from ADR-0006, plus `derived file`.
 * Derived files use the files subkey. ADR-0006's list does not name that label.
 * The database subkey is not a file kind.
 */
enum class ContainerKind(
    val label: String,
    val purpose: SubkeyPurpose,
) {
    RECORDS("records file", SubkeyPurpose.RECORDS),
    ATTACHMENT("attachment", SubkeyPurpose.FILES),
    DERIVED_FILE("derived file", SubkeyPurpose.FILES),
    ZIP_ENTRY("zip entry", SubkeyPurpose.ZIP),
}

const val TINK_CIPHERTEXT_SEGMENT = 1_048_576

const val TINK_HEADER_BYTES = 40

const val TINK_TAG_BYTES = 16

const val FIRST_PLAINTEXT_BYTES = TINK_CIPHERTEXT_SEGMENT - TINK_TAG_BYTES - TINK_HEADER_BYTES

const val LATER_PLAINTEXT_BYTES = TINK_CIPHERTEXT_SEGMENT - TINK_TAG_BYTES

class ContainerUnreadable : Exception("the file did not open")

object VaultFileStream {
    fun seal(
        root: ByteArray,
        header: VaultHeader,
        installId: ByteArray,
        kind: ContainerKind,
        plaintext: ByteArray,
    ): ByteArray {
        requireSegmentInRange(lastSegmentIndex(plaintext.size.toLong()))
        val clear = containerHeader(header, installId, kind)
        val subkey = purposeSubkey(root, kind.purpose)
        try {
            val tink = encrypt(subkey, clear, plaintext)
            return clear + tink
        } finally {
            subkey.wipe()
        }
    }

    fun open(
        root: ByteArray,
        bytes: ByteArray,
    ): ByteArray {
        val split = splitContainer(bytes) ?: throw ContainerUnreadable()
        val kind = kindOf(split.clear) ?: throw ContainerUnreadable()
        val subkey = purposeSubkey(root, kind.purpose)
        try {
            return decrypt(subkey, split.clear, split.tink)
        } finally {
            subkey.wipe()
        }
    }
}

fun lastSegmentIndex(plaintextLength: Long): Long {
    require(plaintextLength >= 0)
    if (plaintextLength <= FIRST_PLAINTEXT_BYTES) {
        return 0
    }
    val rest = plaintextLength - FIRST_PLAINTEXT_BYTES
    val full = rest / LATER_PLAINTEXT_BYTES
    val partial = if (rest % LATER_PLAINTEXT_BYTES == 0L) 0L else 1L
    return full + partial
}

fun requireSegmentInRange(segmentIndex: Long) {
    if (segmentIndex < 0 || segmentIndex >= 1L shl 32) {
        throw IllegalArgumentException("segment number is not strictly below 2^32")
    }
}

internal fun containerHeader(
    header: VaultHeader,
    installId: ByteArray,
    kind: ContainerKind,
): ByteArray {
    require(installId.size == 16)
    val kindBytes = kind.label.toByteArray(Charsets.UTF_8)
    require(kindBytes.size in 1..255)
    return header.encode() + installId + byteArrayOf(kindBytes.size.toByte()) + kindBytes
}

@AccessesPartialKey
private fun encrypt(
    ikm: ByteArray,
    associatedData: ByteArray,
    plaintext: ByteArray,
): ByteArray {
    val aead = streamingAead(ikm)
    val output = ByteArrayOutputStream()
    aead.newEncryptingStream(output, associatedData).use { stream ->
        stream.write(plaintext)
    }
    return output.toByteArray()
}

@AccessesPartialKey
private fun decrypt(
    ikm: ByteArray,
    associatedData: ByteArray,
    tink: ByteArray,
): ByteArray {
    val aead = streamingAead(ikm)
    return try {
        aead.newDecryptingStream(ByteArrayInputStream(tink), associatedData).use { stream ->
            stream.readBytes()
        }
    } catch (error: Exception) {
        throw ContainerUnreadable()
    }
}

@AccessesPartialKey
private fun streamingAead(ikm: ByteArray): StreamingAead {
    require(ikm.size == ROOT_KEY_BYTES)
    val parameters = PredefinedStreamingAeadParameters.AES256_GCM_HKDF_1MB
    val key =
        AesGcmHkdfStreamingKey.create(
            parameters,
            SecretBytes.copyFrom(ikm, InsecureSecretKeyAccess.get()),
        )
    return AesGcmHkdfStreaming.create(key)
}

private class Split(
    val clear: ByteArray,
    val tink: ByteArray,
)

private fun splitContainer(bytes: ByteArray): Split? {
    val size = clearHeaderSize(bytes) ?: return null
    if (bytes.size < size) {
        return null
    }
    return Split(bytes.copyOfRange(0, size), bytes.copyOfRange(size, bytes.size))
}

private fun clearHeaderSize(bytes: ByteArray): Int? {
    if (bytes.size < 10) {
        return null
    }
    val kdfLength = bytes[9].toInt() and 0xff
    val vaultHeader = 48 + kdfLength
    if (bytes.size < vaultHeader + 17) {
        return null
    }
    val kindLength = bytes[vaultHeader + 16].toInt() and 0xff
    val total = vaultHeader + 17 + kindLength
    if (kindLength == 0 || bytes.size < total) {
        return null
    }
    return total
}

private fun kindOf(clear: ByteArray): ContainerKind? {
    val size = clearHeaderSize(clear) ?: return null
    if (size != clear.size) {
        return null
    }
    val vaultHeader = 48 + (clear[9].toInt() and 0xff)
    if (VaultHeader.decode(clear.copyOfRange(0, vaultHeader)) == null) {
        return null
    }
    val kindLength = clear[vaultHeader + 16].toInt() and 0xff
    val label = clear.copyOfRange(vaultHeader + 17, vaultHeader + 17 + kindLength).toString(Charsets.UTF_8)
    return ContainerKind.entries.firstOrNull { it.label == label }
}
