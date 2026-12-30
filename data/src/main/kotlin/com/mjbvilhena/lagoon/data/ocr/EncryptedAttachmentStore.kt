package com.mjbvilhena.lagoon.data.ocr

import com.mjbvilhena.lagoon.data.crypto.ContainerKind
import com.mjbvilhena.lagoon.data.crypto.InstallIdFile
import com.mjbvilhena.lagoon.data.crypto.VaultFileStream
import com.mjbvilhena.lagoon.domain.ocr.AttachmentBytes
import com.mjbvilhena.lagoon.domain.vault.VaultKeySetup
import java.io.File
import java.io.FileOutputStream

/** Attachment bytes stay in the encrypted vault. Nothing is left as plaintext. */
class EncryptedAttachmentStore(
    private val directory: File,
    private val keys: VaultKeySetup,
    private val installIds: InstallIdFile,
) : AttachmentBytes {
    override fun read(attachmentId: String): ByteArray? {
        val file = file(attachmentId)
        if (!file.isFile) {
            return null
        }
        keys.storedHeader() ?: throw IllegalStateException("the vault header is missing")
        return keys.withRoot { root ->
            VaultFileStream.open(root, file.readBytes())
        } ?: throw IllegalStateException("the vault key is missing")
    }

    override fun write(
        attachmentId: String,
        bytes: ByteArray,
    ) {
        val header = keys.storedHeader() ?: throw IllegalStateException("the vault header is missing")
        directory.mkdirs()
        val sealed =
            keys.withRoot { root ->
                VaultFileStream.seal(
                    root,
                    header,
                    installIds.getOrCreate(),
                    ContainerKind.ATTACHMENT,
                    bytes,
                )
            } ?: throw IllegalStateException("the vault header is missing")
        val target = file(attachmentId)
        val temporary = File(directory, "$attachmentId.tmp")
        FileOutputStream(temporary).use { stream ->
            stream.write(sealed)
            stream.fd.sync()
        }
        if (!temporary.renameTo(target)) {
            temporary.delete()
            throw IllegalStateException("the attachment did not save")
        }
    }

    override fun delete(attachmentId: String) {
        file(attachmentId).delete()
        File(directory, "$attachmentId.tmp").delete()
    }

    override fun deleteAll() {
        directory.listFiles()?.forEach { it.delete() }
    }

    private fun file(attachmentId: String): File {
        require(attachmentId != "." && attachmentId != "..") { "attachment id" }
        require(attachmentId.matches(SAFE_ID)) { "attachment id" }
        return File(directory, attachmentId)
    }

    private companion object {
        val SAFE_ID = Regex("[A-Za-z0-9._-]+")
    }
}
