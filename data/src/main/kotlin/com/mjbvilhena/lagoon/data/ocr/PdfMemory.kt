package com.mjbvilhena.lagoon.data.ocr

import android.os.Build
import android.os.MemoryFile
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.os.SharedMemory
import android.system.Os
import androidx.annotation.RequiresApi
import com.mjbvilhena.lagoon.domain.ocr.OCR_IMAGE_BYTE_CAP
import com.mjbvilhena.lagoon.domain.ocr.RenderedPage
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.FileDescriptor
import java.nio.ByteBuffer

internal const val OCR_REPLY_PAGE_CAP = 500

internal const val OCR_REPLY_IMAGE_CAP = OCR_IMAGE_BYTE_CAP.toInt()

/**
 * Memory-backed region. API 26 uses a memory file descriptor.
 * API 27 and newer use SharedMemory.
 */
internal class PdfMemory private constructor(
    private val bytes: ByteArray,
    private val release: () -> Unit,
) {
    fun close() = release()

    fun writeTo(parcel: Parcel) {
        if (Build.VERSION.SDK_INT >= 27) {
            writeShared(parcel)
        } else {
            val memory = MemoryFile("lagoon-pdf", bytes.size)
            memory.outputStream.use { it.write(bytes) }
            val descriptor = ParcelFileDescriptor.dup(memoryDescriptor(memory))
            parcel.writeInt(0)
            parcel.writeFileDescriptor(descriptor.fileDescriptor)
            descriptor.close()
            memory.close()
        }
    }

    @RequiresApi(27)
    private fun writeShared(parcel: Parcel) {
        val memory = SharedMemory.create("lagoon-pdf", bytes.size)
        val mapped = memory.mapReadWrite()
        mapped.put(bytes)
        SharedMemory.unmap(mapped)
        parcel.writeInt(1)
        parcel.writeParcelable(memory, 0)
        memory.close()
    }

    companion object {
        fun of(bytes: ByteArray): PdfMemory = PdfMemory(lengthPrefixed(bytes)) {}

        fun readFrom(
            parcel: Parcel,
            maxBytes: Int,
        ): ByteArray {
            val shared = parcel.readInt() == 1
            val raw =
                if (shared) {
                    if (Build.VERSION.SDK_INT < 27) {
                        throw IllegalStateException("SharedMemory needs API 27")
                    }
                    readShared(parcel)
                } else {
                    val descriptor =
                        parcel.readFileDescriptor()
                            ?: throw IllegalArgumentException("the PDF memory is missing")
                    try {
                        ParcelFileDescriptor
                            .AutoCloseInputStream(
                                ParcelFileDescriptor.dup(descriptor.fileDescriptor),
                            ).use { it.readBytes() }
                    } finally {
                        descriptor.close()
                    }
                }
            if (raw.size < 4) {
                throw IllegalArgumentException("the PDF reply is malformed")
            }
            val size = ByteBuffer.wrap(raw, 0, 4).int
            if (size < 0 || size > maxBytes || raw.size < 4 + size) {
                throw IllegalArgumentException("the PDF reply is too large")
            }
            return raw.copyOfRange(4, 4 + size)
        }

        @RequiresApi(27)
        @Suppress("DEPRECATION")
        private fun readShared(parcel: Parcel): ByteArray {
            val memory =
                parcel.readParcelable<SharedMemory>(SharedMemory::class.java.classLoader)
                    ?: throw IllegalArgumentException("the PDF memory is missing")
            return try {
                val mapped = memory.mapReadOnly()
                ByteArray(memory.size).also { mapped.get(it) }
            } finally {
                memory.close()
            }
        }
    }
}

internal fun encodePages(pages: List<RenderedPage>): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    DataOutputStream(out).use { data ->
        data.writeInt(pages.size)
        pages.forEach { page ->
            data.writeInt(page.pageIndex)
            data.writeInt(if (page.hasTextLayer) 1 else 0)
            data.writeInt(if (page.skippedByCap) 1 else 0)
            data.writeInt(page.image.size)
            data.write(page.image)
        }
    }
    return out.toByteArray()
}

internal fun decodePages(packed: ByteArray): List<RenderedPage> {
    DataInputStream(ByteArrayInputStream(packed)).use { input ->
        val count = input.readInt()
        if (count < 0 || count > OCR_REPLY_PAGE_CAP) {
            throw IllegalArgumentException("the PDF reply page count is out of range")
        }
        var total = 0L
        return (0 until count).map {
            val pageIndex = input.readInt()
            val hasTextLayer = input.readInt() == 1
            val skipped = input.readInt() == 1
            val size = input.readInt()
            if (pageIndex < 0 || size < 0 || size > OCR_REPLY_IMAGE_CAP) {
                throw IllegalArgumentException("the PDF reply is malformed")
            }
            total += size
            if (total > OCR_IMAGE_BYTE_CAP) {
                throw IllegalArgumentException("the PDF reply is too large")
            }
            val image = if (size == 0) ByteArray(0) else ByteArray(size).also { input.readFully(it) }
            RenderedPage(
                pageIndex = pageIndex,
                image = image,
                hasTextLayer = hasTextLayer,
                skippedByCap = skipped,
            )
        }
    }
}

private fun lengthPrefixed(bytes: ByteArray): ByteArray {
    val out = ByteArray(4 + bytes.size)
    ByteBuffer.wrap(out).putInt(bytes.size)
    System.arraycopy(bytes, 0, out, 4, bytes.size)
    return out
}

private fun memoryDescriptor(memory: MemoryFile): FileDescriptor {
    val method = MemoryFile::class.java.getDeclaredMethod("getFileDescriptor")
    method.isAccessible = true
    return method.invoke(memory) as FileDescriptor
}

@RequiresApi(30)
internal fun memfdPdf(pdf: ByteArray): ParcelFileDescriptor {
    val fd = Os.memfd_create("lagoon-pdf", 0)
    var written = 0
    while (written < pdf.size) {
        written += Os.write(fd, pdf, written, pdf.size - written)
    }
    Os.lseek(fd, 0, android.system.OsConstants.SEEK_SET)
    return ParcelFileDescriptor.dup(fd).also { Os.close(fd) }
}
