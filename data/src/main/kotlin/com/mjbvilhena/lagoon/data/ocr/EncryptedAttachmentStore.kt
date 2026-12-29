package com.mjbvilhena.lagoon.data.ocr

import com.mjbvilhena.lagoon.data.crypto.ContainerKind
import com.mjbvilhena.lagoon.data.crypto.InstallIdFile
import com.mjbvilhena.lagoon.data.crypto.VaultFileStream
import com.mjbvilhena.lagoon.domain.ocr.AttachmentBytes
import com.mjbvilhena.lagoon.domain.vault.VaultKeySetup
import java.io.File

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
        return keys.withRoot { root ->
            VaultFileStream.open(root, file.readBytes())
        }
    }

    override fun write(
        attachmentId: String,
        bytes: ByteArray,
    ) {
        val header = keys.storedHeader() ?: return
        directory.mkdirs()
        keys.withRoot { root ->
            val sealed =
                VaultFileStream.seal(
                    root,
                    header,
                    installIds.getOrCreate(),
                    ContainerKind.ATTACHMENT,
                    bytes,
                )
            file(attachmentId).writeBytes(sealed)
        }
    }

    private fun file(attachmentId: String): File {
        require(attachmentId.matches(SAFE_ID)) { "attachment id" }
        return File(directory, attachmentId)
    }

    private companion object {
        val SAFE_ID = Regex("[A-Za-z0-9._-]+")
    }
}
