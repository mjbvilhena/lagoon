package com.mjbvilhena.lagoon.data.ocr

import com.mjbvilhena.lagoon.data.crypto.AesGcmKeyCheck
import com.mjbvilhena.lagoon.data.crypto.InstallIdFile
import com.mjbvilhena.lagoon.domain.vault.Clock
import com.mjbvilhena.lagoon.domain.vault.CommonPasswordList
import com.mjbvilhena.lagoon.domain.vault.DeriveOutcome
import com.mjbvilhena.lagoon.domain.vault.KeyWrapper
import com.mjbvilhena.lagoon.domain.vault.PersistedVaultKey
import com.mjbvilhena.lagoon.domain.vault.RetryState
import com.mjbvilhena.lagoon.domain.vault.RootKeyDeriver
import com.mjbvilhena.lagoon.domain.vault.SALT_BYTES
import com.mjbvilhena.lagoon.domain.vault.SaltSource
import com.mjbvilhena.lagoon.domain.vault.VaultHeader
import com.mjbvilhena.lagoon.domain.vault.VaultKeySetup
import com.mjbvilhena.lagoon.domain.vault.VaultKeyStore
import com.mjbvilhena.lagoon.domain.vault.WrapInfo
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class EncryptedAttachmentStoreTest {
    @Test
    fun attachmentBytesStayCiphertextOnDisk() {
        val directory = Files.createTempDirectory("ocr-attach").toFile()
        val keys = readyKeys()
        val store =
            EncryptedAttachmentStore(
                directory,
                keys,
                InstallIdFile(File(directory, "install-id")),
            )
        val plain = "Harbour-plain-bytes".toByteArray()
        store.write("att1", plain)
        val onDisk = File(directory, "att1").readBytes()
        assertFalse(onDisk.contentEquals(plain))
        assertFalse(String(onDisk, Charsets.ISO_8859_1).contains("Harbour-plain-bytes"))
        assertArrayEquals(plain, store.read("att1"))
        assertTrue(directory.walkTopDown().none { it.name.endsWith(".png") || it.name.endsWith(".jpg") })
        assertTrue(directory.walkTopDown().none { it.name.endsWith(".tmp") })
    }

    @Test
    fun dotIdsAreRejectedAndAMissingHeaderFails() {
        val directory = Files.createTempDirectory("ocr-attach-bad").toFile()
        val store =
            EncryptedAttachmentStore(
                directory,
                readyKeys(),
                InstallIdFile(File(directory, "install-id")),
            )
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            store.write(".", byteArrayOf(1))
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            store.write("..", byteArrayOf(1))
        }
        val empty =
            EncryptedAttachmentStore(
                directory,
                emptyKeys(),
                InstallIdFile(File(directory, "install-id")),
            )
        org.junit.Assert.assertThrows(IllegalStateException::class.java) {
            empty.write("att1", byteArrayOf(1))
        }
    }

    private fun emptyKeys(): VaultKeySetup =
        VaultKeySetup(
            deriver = RootKeyDeriver { _, _ -> DeriveOutcome.Key(ByteArray(32) { 2 }) },
            wrapper = MemoryWrap(),
            check = AesGcmKeyCheck(),
            store = MemoryKeyStore(),
            passwords = CommonPasswordList { false },
            clock = Clock { 1L },
            salts = SaltSource { ByteArray(SALT_BYTES) { 4 } },
        )

    private fun readyKeys(): VaultKeySetup {
        val wrapper = MemoryWrap()
        val memory = MemoryKeyStore()
        val keys =
            VaultKeySetup(
                deriver = RootKeyDeriver { _, _ -> DeriveOutcome.Key(ByteArray(32) { 2 }) },
                wrapper = wrapper,
                check = AesGcmKeyCheck(),
                store = memory,
                passwords = CommonPasswordList { false },
                clock = Clock { 1L },
                salts = SaltSource { ByteArray(SALT_BYTES) { 4 } },
            )
        val header = VaultHeader.floor(ByteArray(SALT_BYTES) { 1 })
        val root = ByteArray(32) { 2 }
        wrapper.ensureWrappingKey()
        memory.write(PersistedVaultKey(header, wrapper.wrap(root), AesGcmKeyCheck().seal(root, header.encode())))
        return keys
    }

    private class MemoryWrap : KeyWrapper {
        private var lastRoot: ByteArray? = null
        private var alive = false

        override fun ensureWrappingKey(): WrapInfo {
            alive = true
            return WrapInfo(true, false, false, false)
        }

        override fun current(): WrapInfo? = if (alive) WrapInfo(true, false, false, false) else null

        override fun wrap(root: ByteArray): ByteArray {
            lastRoot = root.copyOf()
            return root.map { (it.toInt() xor 0x5a).toByte() }.toByteArray()
        }

        override fun unwrap(blob: ByteArray): ByteArray? {
            val root = lastRoot ?: return null
            val expected = root.map { (it.toInt() xor 0x5a).toByte() }.toByteArray()
            return if (blob.contentEquals(expected)) root.copyOf() else null
        }

        override fun deleteWrappingKey() {
            alive = false
            lastRoot = null
        }

        override fun present(): Boolean = alive
    }

    private class MemoryKeyStore : VaultKeyStore {
        private var record: PersistedVaultKey? = null
        private var retry = RetryState.CLEAR

        override fun read(): PersistedVaultKey? = record

        override fun write(record: PersistedVaultKey) {
            this.record = record
        }

        override fun readRetry(): RetryState = retry

        override fun writeRetry(state: RetryState) {
            retry = state
        }

        override fun storedBytes(): List<ByteArray> = emptyList()
    }
}
