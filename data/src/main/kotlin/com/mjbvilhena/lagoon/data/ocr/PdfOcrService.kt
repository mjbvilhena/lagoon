package com.mjbvilhena.lagoon.data.ocr

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.Parcel
import com.mjbvilhena.lagoon.domain.ocr.OCR_PAGE_CAP
import com.mjbvilhena.lagoon.domain.ocr.OcrRenderBudget
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

/**
 * PDF rendering runs in an isolated process. The service is not exported.
 * PDF bytes and page images travel on a memory-backed descriptor.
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
                return try {
                    val pdf = PdfMemory.readFrom(data, Int.MAX_VALUE)
                    val pagesLeft = data.readInt().coerceIn(0, OCR_PAGE_CAP)
                    val bytesLeft = data.readLong().coerceIn(0, OCR_IMAGE_BYTE_CAP_LONG)
                    PDFBoxResourceLoader.init(applicationContext)
                    val budget = OcrRenderBudget(pagesLeft = pagesLeft, bytesLeft = bytesLeft)
                    val pages =
                        if (Build.VERSION.SDK_INT >= 30) {
                            PlatformPdfPages.pages(pdf, budget)
                        } else {
                            PdfBoxPages().pages("pdf", pdf, budget)
                        }
                    reply?.writeNoException()
                    PdfMemory.of(encodePages(pages)).writeTo(reply ?: Parcel.obtain())
                    true
                } catch (error: Exception) {
                    reply?.writeException(error)
                    true
                }
            }
        }

    override fun onBind(intent: Intent?): IBinder = binder

    companion object {
        const val DESCRIPTOR = "com.mjbvilhena.lagoon.data.ocr.PdfOcrService"
        const val RENDER = IBinder.FIRST_CALL_TRANSACTION
        private const val OCR_IMAGE_BYTE_CAP_LONG = 20_000_000L
    }
}
