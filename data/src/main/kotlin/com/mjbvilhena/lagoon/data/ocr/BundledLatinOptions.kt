package com.mjbvilhena.lagoon.data.ocr

import com.google.mlkit.vision.text.TextRecognizerOptionsInterface
import java.util.concurrent.Executor

/**
 * Latin options for the bundled model. The thin Play services artifact that
 * normally ships `TextRecognizerOptions` stays off the classpath.
 * Constants match `play-services-mlkit-text-recognition` 19.0.1 and 19.0.2
 * thick-client values. The published default executor is null.
 */
object BundledLatinOptions : TextRecognizerOptionsInterface {
    override fun getLoggingEventId(): Int = 24317

    override fun getLoggingLanguageOption(): Int = TextRecognizerOptionsInterface.LATIN

    override fun getConfigLabel(): String = "taser_tflite_gocrlatin_mbv2_scriptid_aksara_layout_gcn_mobile"

    override fun getLanguageHint(): String = "en"

    override fun getLoggingLibraryName(): String = "text-recognition"

    override fun getLoggingLibraryNameForOptionalModule(): String = "optional-module-text-latin"

    override fun getModuleId(): String = "com.google.mlkit.dynamite.text.latin"

    override fun getExecutor(): Executor? = null

    override fun getIsThickClient(): Boolean = true

    override fun equals(other: Any?): Boolean = other is BundledLatinOptions || other === this

    override fun hashCode(): Int = getConfigLabel().hashCode()
}
