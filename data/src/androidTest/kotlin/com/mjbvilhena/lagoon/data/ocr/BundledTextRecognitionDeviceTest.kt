package com.mjbvilhena.lagoon.data.ocr

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/**
 * Real bundled OCR on an English sample. The gate initializes ML Kit once.
 * A second `MlKit.initialize` throws on ML Kit common 18.11.0.
 * Production acceptance stays off.
 *
 * Run: `./gradlew :data:connectedDebugAndroidTest`
 * This library test does not run against the minified release app.
 */
@RunWith(AndroidJUnit4::class)
class BundledTextRecognitionDeviceTest {
    @Test
    fun bundledModelReadsAnEnglishSample() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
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
