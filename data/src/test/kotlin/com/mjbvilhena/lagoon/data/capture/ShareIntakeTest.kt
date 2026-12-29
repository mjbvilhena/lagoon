package com.mjbvilhena.lagoon.data.capture

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.domain.item.ItemIds
import com.mjbvilhena.lagoon.domain.share.IMAGE_BYTE_CAP
import com.mjbvilhena.lagoon.domain.share.ShareDecision
import com.mjbvilhena.lagoon.domain.share.ShareInput
import com.mjbvilhena.lagoon.domain.share.decideShare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ShareIntakeTest {
    private lateinit var context: Context
    private lateinit var intake: ShareIntake

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        intake = ShareIntake(context)
        Robolectric.setupContentProvider(BytesProvider::class.java, "test.bytes")
        BytesProvider.payload = ByteArray(0)
        BytesProvider.opened = false
    }

    @Test
    fun aFileUriIsRefusedWithoutOpeningTheStream() {
        val resolved =
            intake.resolve(
                input(
                    mimeType = "image/jpeg",
                    streamUri = "file:///tmp/secret.jpg",
                ),
            )
        assertEquals("file", resolved.streamScheme)
        assertTrue(decide(resolved) is ShareDecision.Refuse)
        assertTrue(!BytesProvider.opened)
    }

    @Test
    fun lagoonsOwnFileProviderUriIsRefusedWithoutOpeningTheStream() {
        BytesProvider.payload = "provider-secret".toByteArray()
        val resolved =
            intake.resolve(
                input(
                    mimeType = "application/pdf",
                    streamUri = "content://com.mjbvilhena.lagoon.fileprovider/cache/doc.pdf",
                ),
            )
        assertEquals("com.mjbvilhena.lagoon.fileprovider", resolved.streamAuthority)
        assertTrue(decide(resolved) is ShareDecision.Refuse)
        assertTrue(!BytesProvider.opened)
    }

    @Test
    fun anImageOverTwentyMebibytesIsMeasuredAndRefused() {
        BytesProvider.payload = ByteArray((IMAGE_BYTE_CAP + 1).toInt()) { 7 }
        val before = snapshotFiles()
        val resolved =
            intake.resolve(
                input(
                    mimeType = "image/jpeg",
                    streamUri = "content://test.bytes/big.jpg",
                ),
            )
        assertEquals(IMAGE_BYTE_CAP + 1, resolved.streamSizeBytes)
        assertTrue(decide(resolved) is ShareDecision.Refuse)
        assertEquals(before, snapshotFiles())
    }

    @Test
    fun readBytesRefusesAFileUriAndLagoonsOwnFileProviderWithoutOpening() {
        BytesProvider.payload = "secret-image".toByteArray()
        assertEquals(null, intake.readBytes("file:///tmp/secret.jpg", "image/jpeg"))
        assertTrue(!BytesProvider.opened)
        assertEquals(
            null,
            intake.readBytes(
                "content://com.mjbvilhena.lagoon.fileprovider/cache/photo.jpg",
                "image/jpeg",
            ),
        )
        assertTrue(!BytesProvider.opened)
        val kept = intake.readBytes("content://test.bytes/photo.jpg", "image/jpeg")
        assertTrue(kept.contentEquals("secret-image".toByteArray()))
    }

    @Test
    fun anImageAtTheCapIsMeasuredAndIsNotOverTheCap() {
        BytesProvider.payload = ByteArray(IMAGE_BYTE_CAP.toInt()) { 3 }
        val resolved =
            intake.resolve(
                input(
                    mimeType = "image/png",
                    streamUri = "content://test.bytes/cap.png",
                ),
            )
        assertEquals(IMAGE_BYTE_CAP, resolved.streamSizeBytes)
    }

    private fun decide(input: ShareInput): ShareDecision = decideShare(input, ItemIds(), now = 1L, today = "2026-12-19") { "id" }

    private fun input(
        mimeType: String?,
        streamUri: String?,
        text: String? = null,
    ): ShareInput =
        ShareInput(
            mimeType = mimeType,
            text = text,
            subject = null,
            streamScheme = null,
            streamAuthority = null,
            streamSizeBytes = null,
            sendingApp = null,
            ownFileProviderAuthorities =
                setOf(
                    "com.mjbvilhena.lagoon.fileprovider",
                    "com.mjbvilhena.lagoon.debug.fileprovider",
                ),
            streamUri = streamUri,
        )

    private fun snapshotFiles(): Set<String> {
        val found = linkedSetOf<String>()
        listOf(context.filesDir, context.cacheDir, context.noBackupFilesDir).forEach { root ->
            if (!root.exists()) {
                return@forEach
            }
            root.walkTopDown().filter { it.isFile }.forEach { file ->
                found.add(file.absolutePath)
            }
        }
        return found
    }
}

class BytesProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = "application/octet-stream"

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = null

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    override fun openFile(
        uri: Uri,
        mode: String,
    ): ParcelFileDescriptor {
        opened = true
        val file = File.createTempFile("share-intake", ".bin")
        file.writeBytes(payload)
        file.deleteOnExit()
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    companion object {
        var payload: ByteArray = ByteArray(0)
        var opened: Boolean = false
    }
}
