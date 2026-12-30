package com.mjbvilhena.lagoon.data.ocr

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Parcel
import com.mjbvilhena.lagoon.domain.ocr.OcrRenderBudget
import com.mjbvilhena.lagoon.domain.ocr.PdfPages
import com.mjbvilhena.lagoon.domain.ocr.RenderedPage
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Asks the isolated renderer for page images. A failed bind does not render in the app process. */
class IsolatedPdfPages(
    private val context: Context,
) : PdfPages {
    override fun pages(
        attachmentId: String,
        pdf: ByteArray,
        budget: OcrRenderBudget,
    ): List<RenderedPage> {
        val latch = CountDownLatch(1)
        var binder: IBinder? = null
        var bindFailure: String? = null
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

                override fun onBindingDied(name: ComponentName?) {
                    bindFailure = "the PDF renderer died"
                    latch.countDown()
                }

                override fun onNullBinding(name: ComponentName?) {
                    bindFailure = "the PDF renderer returned no binding"
                    latch.countDown()
                }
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
            if (!latch.await(20, TimeUnit.SECONDS)) {
                throw IllegalStateException("the PDF renderer timed out")
            }
            bindFailure?.let { throw IllegalStateException(it) }
            val ready = binder ?: throw IllegalStateException("the PDF renderer did not start")
            transact(ready, pdf, budget)
        } catch (error: IOException) {
            throw IllegalStateException("the PDF renderer failed", error)
        } finally {
            context.unbindService(connection)
        }
    }

    private fun transact(
        binder: IBinder,
        pdf: ByteArray,
        budget: OcrRenderBudget,
    ): List<RenderedPage> {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        var handedOff = false
        try {
            data.writeInterfaceToken(PdfOcrService.DESCRIPTOR)
            PdfMemory.of(pdf).writeTo(data)
            data.writeInt(budget.pagesLeft)
            data.writeLong(budget.bytesLeft)
            val finished = CountDownLatch(1)
            var failure: Throwable? = null
            var pages: List<RenderedPage>? = null
            val cap = replyByteCap(budget.bytesLeft)
            Thread {
                try {
                    binder.transact(PdfOcrService.RENDER, data, reply, 0)
                    reply.readException()
                    pages = decodePages(PdfMemory.readFrom(reply, cap))
                } catch (error: Throwable) {
                    failure = error
                } finally {
                    data.recycle()
                    reply.recycle()
                    finished.countDown()
                }
            }.start()
            handedOff = true
            if (!finished.await(60, TimeUnit.SECONDS)) {
                throw IllegalStateException("the PDF renderer timed out")
            }
            failure?.let { throw it }
            return pages ?: throw IllegalStateException("the PDF renderer returned no pages")
        } finally {
            if (!handedOff) {
                data.recycle()
                reply.recycle()
            }
        }
    }
}
