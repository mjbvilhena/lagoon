package com.mjbvilhena.lagoon.data.ocr

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * PdfBox runs in an isolated process. The service is not exported.
 * PDF bytes and page images travel on pipes, not as a vault path and not in a Parcel.
 */
class PdfOcrService : Service() {
    private val binder =
        object : Binder() {
            override fun onTransact(
                code: Int,
                data: Parcel,
                reply: Parcel?,
                flags: Int,
            ): Boolean {
                if (code != RENDER) {
                    return super.onTransact(code, data, reply, flags)
                }
                data.enforceInterface(DESCRIPTOR)
                val input =
                    data.readFileDescriptor()
                        ?: throw IllegalStateException("the PDF pipe is missing")
                val pdf =
                    try {
                        ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.dup(input.fileDescriptor)).use { stream ->
                            DataInputStream(stream).use { dataIn ->
                                val size = dataIn.readInt()
                                if (size < 0) {
                                    ByteArray(0)
                                } else {
                                    ByteArray(size).also { dataIn.readFully(it) }
                                }
                            }
                        }
                    } finally {
                        input.close()
                    }
                PDFBoxResourceLoader.init(applicationContext)
                val pages = PdfBoxPages().pages("pdf", pdf)
                val pipe = ParcelFileDescriptor.createPipe()
                Thread {
                    ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]).use { stream ->
                        DataOutputStream(stream).use { out ->
                            out.writeInt(pages.size)
                            pages.forEach { page ->
                                out.writeInt(page.pageIndex)
                                out.writeInt(if (page.hasTextLayer) 1 else 0)
                                out.writeInt(page.image.size)
                                out.write(page.image)
                            }
                        }
                    }
                }.start()
                reply?.writeNoException()
                reply?.writeFileDescriptor(pipe[0].fileDescriptor)
                pipe[0].close()
                return true
            }
        }

    override fun onBind(intent: Intent?): IBinder = binder

    companion object {
        const val DESCRIPTOR = "com.mjbvilhena.lagoon.data.ocr.PdfOcrService"
        const val RENDER = IBinder.FIRST_CALL_TRANSACTION
    }
}

internal fun writePdfPipe(pdf: ByteArray): ParcelFileDescriptor {
    val pipe = ParcelFileDescriptor.createPipe()
    Thread {
        ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]).use { stream ->
            val out = DataOutputStream(stream)
            out.writeInt(pdf.size)
            out.write(pdf)
            out.flush()
        }
    }.start()
    return pipe[0]
}

internal fun readPagesPipe(descriptor: ParcelFileDescriptor): ByteArray =
    ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { stream ->
        val buffer = ByteArrayOutputStream()
        stream.copyTo(buffer)
        buffer.toByteArray()
    }
