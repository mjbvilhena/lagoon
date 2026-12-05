package com.mjbvilhena.lagoon.data.crypto

import com.google.crypto.tink.streamingaead.PredefinedStreamingAeadParameters
import com.mjbvilhena.lagoon.domain.vault.VaultHeader
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class VaultFileStreamTest {
    private val root = ByteArray(32) { index -> (index + 3).toByte() }
    private val header = VaultHeader.floor(ByteArray(16) { 9 })
    private val installId = ByteArray(16) { 4 }

    @Test
    fun templateIsTheOneMegabyteStream() {
        val parameters = PredefinedStreamingAeadParameters.AES256_GCM_HKDF_1MB
        assertEquals(TINK_CIPHERTEXT_SEGMENT, parameters.ciphertextSegmentSizeBytes)
        assertEquals(32, parameters.keySizeBytes)
    }

    @Test
    fun aWrittenFileIsATinkStreamAndASwappedHeaderDoesNotOpen() {
        val plaintext = "ordinary note".toByteArray()
        val sealed = VaultFileStream.seal(root, header, installId, ContainerKind.ATTACHMENT, plaintext)
        assertTrue(sealed.copyOf(7).contentEquals(byteArrayOf(0x4c, 0x41, 0x47, 0x4f, 0x4f, 0x4e, 0x00)))
        assertFalse(String(sealed.copyOf(15), Charsets.ISO_8859_1) == "SQLite format 3")
        assertArrayEquals(plaintext, VaultFileStream.open(root, sealed))
        val tampered = sealed.copyOf()
        tampered[20] = (tampered[20].toInt() xor 0x01).toByte()
        assertThrows(ContainerUnreadable::class.java) {
            VaultFileStream.open(root, tampered)
        }
        val other = root.copyOf()
        other[0] = (other[0].toInt() xor 0x01).toByte()
        assertThrows(ContainerUnreadable::class.java) {
            VaultFileStream.open(other, sealed)
        }
    }

    @Test
    fun eachFileKindRoundTripsAndTheDatabasePurposeIsNotAFileKind() {
        ContainerKind.entries.forEach { kind ->
            assertFalse(kind.purpose == SubkeyPurpose.DATABASE)
            val sealed = VaultFileStream.seal(root, header, installId, kind, byteArrayOf(1, 2, 3))
            assertArrayEquals(byteArrayOf(1, 2, 3), VaultFileStream.open(root, sealed))
        }
        val check = AesGcmKeyCheck().seal(root, header.encode())
        assertFalse(check.copyOf(7).contentEquals(byteArrayOf(0x4c, 0x41, 0x47, 0x4f, 0x4f, 0x4e, 0x00)))
    }

    @Test
    fun aFullFirstSegmentIs1048576CiphertextBytes() {
        val plaintext = ByteArray(FIRST_PLAINTEXT_BYTES) { 0x5a }
        val sealed = VaultFileStream.seal(root, header, installId, ContainerKind.DERIVED_FILE, plaintext)
        val clear = containerHeader(header, installId, ContainerKind.DERIVED_FILE)
        assertEquals(TINK_CIPHERTEXT_SEGMENT, sealed.size - clear.size)
        assertFalse(sealed.copyOfRange(clear.size, sealed.size).containsRun(0x5a, 32))
        assertArrayEquals(plaintext, VaultFileStream.open(root, sealed))
    }

    @Test
    fun aSegmentNumberOf2ToThe32IsRefused() {
        val later = LATER_PLAINTEXT_BYTES.toLong()
        val allowed = FIRST_PLAINTEXT_BYTES.toLong() + ((1L shl 32) - 1) * later
        val refused = allowed + 1
        requireSegmentInRange(lastSegmentIndex(allowed))
        assertThrows(IllegalArgumentException::class.java) {
            requireSegmentInRange(lastSegmentIndex(refused))
        }
    }

    @Test
    fun theSliceDoesNotLogOrBuildProducersOrWorkManagerInput() {
        val main = File("src/main/kotlin")
        val files = main.walk().filter { it.isFile && it.extension == "kt" }.toList()
        val names = files.map { it.name }
        listOf("Thumbnail", "PreviewProducer", "Snapshot", "Ocr", "WebView").forEach { token ->
            assertTrue(names.none { it.contains(token) })
        }
        val cryptoAndVault =
            files.filter { file ->
                val path = file.path.replace('\\', '/')
                path.contains("/crypto/") || path.endsWith("/EncryptedVault.kt")
            }
        cryptoAndVault.forEach { file ->
            val text = file.readText()
            assertFalse(text.contains("android.util.Log"))
            assertFalse(text.contains("androidx.work"))
            assertFalse(Regex("kdf_iter\\s*=").containsMatchIn(text))
        }
    }

    @Test
    fun installIdIsStableAndIsNotRewritten() {
        val directory = Files.createTempDirectory("install-id").toFile()
        val file = File(directory, "install-id")
        val store = InstallIdFile(file)
        val first = store.getOrCreate()
        val second = store.getOrCreate()
        assertArrayEquals(first, second)
        assertEquals(16, file.length())
    }

    private fun ByteArray.containsRun(
        byte: Byte,
        length: Int,
    ): Boolean {
        var run = 0
        for (value in this) {
            run = if (value == byte) run + 1 else 0
            if (run >= length) {
                return true
            }
        }
        return false
    }
}
