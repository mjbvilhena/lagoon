package com.mjbvilhena.lagoon.data.ocr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.mjbvilhena.lagoon.domain.ocr.TextRecognizer
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Bundled Latin model. Image bytes stay in memory. */
class MlKitTextRecognizer(
    private val gate: MlKitGate,
) : TextRecognizer {
    override fun recognize(image: ByteArray): String {
        if (!gate.ensureInitialized()) {
            throw IllegalStateException("ML Kit is not started")
        }
        val bitmap = decodeBounded(image) ?: return ""
        val recognizer = TextRecognition.getClient(BundledLatinOptions)
        val task = recognizer.process(InputImage.fromBitmap(bitmap, 0))
        return try {
            Tasks.await(task, 30, TimeUnit.SECONDS).text.orEmpty()
        } catch (timeout: TimeoutException) {
            task.addOnCompleteListener {
                recognizer.close()
                bitmap.recycle()
            }
            throw IllegalStateException("text recognition timed out", timeout)
        } finally {
            if (task.isComplete) {
                recognizer.close()
                bitmap.recycle()
            }
        }
    }

    private fun decodeBounded(image: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(image, 0, image.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null
        }
        var sample = 1
        while (bounds.outWidth / sample > MAX_EDGE || bounds.outHeight / sample > MAX_EDGE) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(image, 0, image.size, options)
    }

    private companion object {
        const val MAX_EDGE = 2048
    }
}
