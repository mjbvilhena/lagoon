package com.mjbvilhena.lagoon.data.capture

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.mjbvilhena.lagoon.domain.share.IMAGE_BYTE_CAP
import com.mjbvilhena.lagoon.domain.share.ShareInput
import com.mjbvilhena.lagoon.domain.share.refusedUri
import com.mjbvilhena.lagoon.domain.share.uriParts
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * Reads a share URI for intake. A `file` URI and Lagoon's own FileProvider URI
 * are refused without opening the stream. An image is measured by counting
 * bytes from the content stream. Nothing is written to disk.
 */
class ShareIntake(
    private val context: Context,
) {
    fun resolve(input: ShareInput): ShareInput {
        val stream = input.streamUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val textUri = uriParts(input.text)
        val scheme = stream?.scheme ?: input.streamScheme ?: textUri?.first
        val authority = stream?.authority ?: input.streamAuthority ?: textUri?.second
        val refused = refusedUri(scheme, authority, input.ownFileProviderAuthorities)
        val image = input.mimeType?.startsWith("image/") == true
        val size =
            when {
                refused -> input.streamSizeBytes
                input.streamSizeBytes != null -> input.streamSizeBytes
                image && stream != null -> measure(stream)
                else -> input.streamSizeBytes
            }
        val displayName =
            input.fileDisplayName
                ?: stream?.takeUnless { refused }?.let { displayName(it) }
        return input.copy(
            streamScheme = scheme,
            streamAuthority = authority,
            streamSizeBytes = size,
            fileDisplayName = displayName,
        )
    }

    fun readBytes(
        uriValue: String?,
        mimeType: String? = null,
        ownFileProviderAuthorities: Set<String> = ownAuthorities(),
    ): ByteArray? {
        val uri = uriValue?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return null
        if (refusedUri(uri.scheme, uri.authority, ownFileProviderAuthorities)) {
            return null
        }
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                if (mimeType?.startsWith("image/") == true) {
                    readCapped(stream, IMAGE_BYTE_CAP)
                } else {
                    stream.readBytes()
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun ownAuthorities(): Set<String> {
        val appId = context.packageName
        val base = appId.removeSuffix(".debug")
        return setOf("$appId.fileprovider", "$base.fileprovider")
    }

    private fun readCapped(
        stream: InputStream,
        cap: Long,
    ): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) {
                break
            }
            total += read
            if (total > cap) {
                return null
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun displayName(uri: Uri): String? {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            return null
        }
        return try {
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (!cursor.moveToFirst()) {
                        return null
                    }
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index < 0) {
                        null
                    } else {
                        cursor.getString(index)
                    }
                }
        } catch (_: Exception) {
            null
        }
    }

    private fun measure(uri: Uri): Long? {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            return null
        }
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) {
                        break
                    }
                    total += read
                    if (total > IMAGE_BYTE_CAP) {
                        return total
                    }
                }
                total
            }
        } catch (_: Exception) {
            null
        }
    }
}
