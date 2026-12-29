package com.mjbvilhena.lagoon.data.ocr

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import com.mjbvilhena.lagoon.domain.ocr.PdfPages
import com.mjbvilhena.lagoon.domain.ocr.RenderedPage
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Asks the isolated PdfBox service for page images. A failed bind does not run PdfBox in the app process. */
class IsolatedPdfPages(
    private val context: Context,
) : PdfPages {
    override fun pages(
        attachmentId: String,
        pdf: ByteArray,
    ): List<RenderedPage> {
        val latch = CountDownLatch(1)
        var binder: IBinder? = null
        val connection =
            object : ServiceConnection {
                override fun onServiceConnected(
                    name: ComponentName?,
                    service: IBinder?,
                ) {
                    binder = service
                    latch.countDown()
                }

                override fun onServiceDisconnected(name: ComponentName?) = Unit
            }
        val bound =
            context.bindService(
                Intent(context, PdfOcrService::class.java),
                connection,
                Context.BIND_AUTO_CREATE,
            )
        if (!bound) {
            throw IllegalStateException("the PDF renderer did not start")
        }
        return try {
            if (!latch.await(20, TimeUnit.SECONDS) || binder == null) {
                throw IllegalStateException("the PDF renderer did not start")
            } else {
                transact(binder ?: throw IllegalStateException("the PDF renderer did not start"), pdf)
            }
        } finally {
            context.unbindService(connection)
        }
    }

    private fun transact(
        binder: IBinder,
        pdf: ByteArray,
    ): List<RenderedPage> {
        val input = writePdfPipe(pdf)
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(PdfOcrService.DESCRIPTOR)
            data.writeFileDescriptor(input.fileDescriptor)
            binder.transact(PdfOcrService.RENDER, data, reply, 0)
            reply.readException()
            val output =
                reply.readFileDescriptor()
                    ?: throw IllegalStateException("the PDF renderer returned no pages")
            val packed =
                try {
                    readPagesPipe(ParcelFileDescriptor.dup(output.fileDescriptor))
                } finally {
                    output.close()
                }
            return decodePages(packed)
        } finally {
            input.close()
            data.recycle()
            reply.recycle()
        }
    }

    private fun decodePages(packed: ByteArray): List<RenderedPage> {
        DataInputStream(ByteArrayInputStream(packed)).use { input ->
            val count = input.readInt()
            return (0 until count).map {
                val pageIndex = input.readInt()
                val hasTextLayer = input.readInt() == 1
                val size = input.readInt()
                val image = if (size <= 0) ByteArray(0) else ByteArray(size).also { input.readFully(it) }
                RenderedPage(pageIndex = pageIndex, image = image, hasTextLayer = hasTextLayer)
            }
        }
    }
}
