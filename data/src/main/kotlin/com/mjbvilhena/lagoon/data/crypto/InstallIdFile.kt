package com.mjbvilhena.lagoon.data.crypto

import java.io.File
import java.security.SecureRandom

/**
 * The install id bound into a file header. It is not a secret and it is not a sync client.
 */
class InstallIdFile(
    private val file: File,
    private val random: SecureRandom = SecureRandom(),
) {
    fun getOrCreate(): ByteArray {
        if (file.isFile) {
            val existing = file.readBytes()
            if (existing.size == 16) {
                return existing
            }
            throw IllegalStateException("install id file is not 16 bytes")
        }
        val created = ByteArray(16)
        random.nextBytes(created)
        file.parentFile?.mkdirs()
        file.writeBytes(created)
        return created.copyOf()
    }
}
