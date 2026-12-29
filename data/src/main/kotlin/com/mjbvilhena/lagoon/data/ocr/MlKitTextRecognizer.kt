package com.mjbvilhena.lagoon.data.ocr

import android.graphics.BitmapFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.mjbvilhena.lagoon.domain.ocr.TextRecognizer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Bundled Latin model. Image bytes stay in memory. */
class MlKitTextRecognizer(
    private val gate: MlKitGate,
) : TextRecognizer {
    override fun recognize(image: ByteArray): String {
        if (!gate.ensureInitialized()) {
            throw IllegalStateException("ML Kit is not started")
        }
        val bitmap = BitmapFactory.decodeByteArray(image, 0, image.size) ?: return ""
        val recognizer = TextRecognition.getClient(BundledLatinOptions())
        val done = CountDownLatch(1)
        val text = AtomicReference("")
        val failure = AtomicReference<Exception?>(null)
        recognizer
            .process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { result ->
                text.set(result.text.orEmpty())
                done.countDown()
            }.addOnFailureListener { error ->
                failure.set(error)
                done.countDown()
            }
        val finished = done.await(30, TimeUnit.SECONDS)
        recognizer.close()
        bitmap.recycle()
        if (!finished) {
            throw IllegalStateException("text recognition timed out")
        }
        failure.get()?.let { throw it }
        return text.get()
    }
}
