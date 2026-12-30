package com.mjbvilhena.lagoon.data.ocr

import com.google.mlkit.vision.text.TextRecognizerOptionsInterface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledLatinOptionsTest {
    @Test
    fun optionsAreAStableThickClientSingletonWithThePublishedLatinConstants() {
        assertSame(BundledLatinOptions, BundledLatinOptions)
        assertEquals(BundledLatinOptions, BundledLatinOptions)
        assertEquals(24317, BundledLatinOptions.getLoggingEventId())
        assertEquals(TextRecognizerOptionsInterface.LATIN, BundledLatinOptions.getLoggingLanguageOption())
        assertEquals(
            "taser_tflite_gocrlatin_mbv2_scriptid_aksara_layout_gcn_mobile",
            BundledLatinOptions.getConfigLabel(),
        )
        assertEquals("en", BundledLatinOptions.getLanguageHint())
        assertEquals("text-recognition", BundledLatinOptions.getLoggingLibraryName())
        assertEquals("optional-module-text-latin", BundledLatinOptions.getLoggingLibraryNameForOptionalModule())
        assertEquals("com.google.mlkit.dynamite.text.latin", BundledLatinOptions.getModuleId())
        assertNull(BundledLatinOptions.getExecutor())
        assertTrue(BundledLatinOptions.getIsThickClient())
    }
}
