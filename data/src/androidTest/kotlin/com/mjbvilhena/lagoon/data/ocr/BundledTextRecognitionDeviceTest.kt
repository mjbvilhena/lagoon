package com.mjbvilhena.lagoon.data.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.mlkit.common.MlKit
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/**
 * Real bundled OCR on an English sample. This test initializes ML Kit itself.
 * Production acceptance stays off.
 *
 * Run: `./gradlew :data:connectedDebugAndroidTest`
 */
@RunWith(AndroidJUnit4::class)
class BundledTextRecognitionDeviceTest {
    @Test
    fun bundledModelReadsAnEnglishSample() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        MlKit.initialize(context)
        val gate =
            MlKitGate(
                context,
                com.mjbvilhena.lagoon.domain.ocr
                    .OcrAcceptance { true },
            )
        val text = MlKitTextRecognizer(gate).recognize(englishPng())
        assertTrue(text.contains("Harbour", ignoreCase = true))
    }

    private fun englishPng(): ByteArray {
        val bitmap = Bitmap.createBitmap(640, 160, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint =
            Paint().apply {
                color = Color.BLACK
                textSize = 64f
                isAntiAlias = true
            }
        canvas.drawText("Harbour", 40f, 100f, paint)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        return out.toByteArray()
    }
}
