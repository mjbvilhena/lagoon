package com.mjbvilhena.lagoon

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class BundledTextRecognitionTest {
    @Test
    fun releaseDependenciesKeepTheBundledModelAndDropTheThinArtifact() {
        val root = File(System.getProperty("repoRoot") ?: error("missing repoRoot"))
        val data = File(root, "data/build.gradle.kts").readText()
        val build = File(root, "build.gradle.kts").readText()
        assertTrue(data.contains("com.google.mlkit:text-recognition:16.0.1"))
        assertTrue(data.contains("exclude(group = \"com.google.android.gms\", module = \"play-services-mlkit-text-recognition\")"))
        assertTrue(build.contains("play-services-mlkit-text-recognition"))
        assertFalse(data.contains("firebase-analytics"))
        assertFalse(data.contains("crashlytics"))
        val apkDir = File(System.getProperty("releaseApkDir") ?: error("missing releaseApkDir"))
        val apk =
            apkDir.listFiles()?.first { it.extension == "apk" }
                ?: error("no release apk")
        ZipFile(apk).use { zip ->
            val names = zip.entries().toList().map { it.name }
            assertTrue(names.any { it.contains("mlkit-google-ocr-models") })
            assertTrue(names.any { it.endsWith("libmlkit_google_ocr_pipeline.so") })
            assertFalse(names.any { it == "play-services-mlkit-text-recognition.properties" })
            assertFalse(names.any { it.contains("play-services-mlkit-text-recognition/") })
        }
        val manifest = File(root, "data/src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("com.google.mlkit.common.internal.MlKitInitProvider"))
        assertTrue(manifest.contains("tools:node=\"remove\""))
        val dataManifest = File(root, "data/src/main/AndroidManifest.xml").readText()
        assertTrue(dataManifest.contains("androidx.work.impl.diagnostics.DiagnosticsReceiver"))
        assertTrue(dataManifest.contains("TransportBackendDiscovery"))
        val isolated = File(root, "data/src/main/kotlin/com/mjbvilhena/lagoon/data/ocr/IsolatedPdfPages.kt").readText()
        val service = File(root, "data/src/main/kotlin/com/mjbvilhena/lagoon/data/ocr/PdfOcrService.kt").readText()
        assertFalse(isolated.contains("writeByteArray"))
        assertFalse(service.contains("writeByteArray"))
        assertTrue(isolated.contains("SharedMemory") || isolated.contains("PdfMemory"))
        val appManifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        assertFalse(appManifest.contains("PdfOcrService"))
        assertTrue(
            File(root, "data/src/main/AndroidManifest.xml").readText().contains("isolatedProcess"),
        )
        val production = File(root, "app/src/main/kotlin/com/mjbvilhena/lagoon/LagoonApplication.kt").readText()
        assertTrue(production.contains("IsolatedPdfPages"))
        assertFalse(production.contains("PdfBoxPages"))
    }
}
