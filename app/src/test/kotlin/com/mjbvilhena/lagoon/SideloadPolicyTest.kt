package com.mjbvilhena.lagoon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SideloadPolicyTest {
    @Test
    fun policyFileNamesTheDebugBuildAndTheUnpublishedRecord() {
        val root = File(requiredProperty("repoRoot"))
        val policy = File(root, "docs/product/sideload-signing-policy.md").readText()
        val record = File(root, "docs/product/sideload-release-record.md").readText()
        assertTrue(policy.contains("com.mjbvilhena.lagoon"))
        assertTrue(policy.contains(".debug"))
        assertTrue(policy.contains("com.mjbvilhena.lagoon.debug"))
        assertTrue(policy.contains("no self-updater") || policy.contains("No self-updater"))
        assertTrue(policy.contains("No signed release has been verified.") || policy.contains("no signed release has been verified"))
        assertTrue(record.contains("| Certificate SHA-256 | unpublished |"))
        assertTrue(record.contains("| APK SHA-256 | unpublished |"))
        assertFalse(HEX64.containsMatchIn(record))
        val debugId = packageName(apkIn(requiredProperty("debugApkDir")))
        assertTrue(debugId, debugId.endsWith(".debug"))
        assertEquals("com.mjbvilhena.lagoon.debug", debugId)
        val releaseId = packageName(apkIn(requiredProperty("releaseApkDir")))
        assertEquals("com.mjbvilhena.lagoon", releaseId)
    }

    @Test
    fun unpublishedRecordDoesNotVerifyTheReleaseApk() {
        val root = File(requiredProperty("repoRoot"))
        val apk = apkIn(requiredProperty("releaseApkDir"))
        val process =
            ProcessBuilder(
                "python3",
                "scripts/ci/verify_sideload_release.py",
                "--apk",
                apk.absolutePath,
            ).directory(root)
                .redirectErrorStream(true)
                .start()
        val output = process.inputStream.bufferedReader().readText()
        val code = process.waitFor()
        assertEquals(output, 0, code)
        assertTrue(output, output.contains("No signed release has been verified."))
        assertTrue(output, output.contains("not the verified sideload release"))
        assertFalse(output, output.contains("matches the published certificate SHA-256"))
    }

    @Test
    fun sideloadReleaseSelfTestCoversThrowawayKeyAndMismatches() {
        val root = File(requiredProperty("repoRoot"))
        val apk = apkIn(requiredProperty("releaseApkDir"))
        val process =
            ProcessBuilder(
                "python3",
                "scripts/ci/verify_sideload_release.py",
                "--self-test",
                "--apk",
                apk.absolutePath,
            ).directory(root)
                .redirectErrorStream(true)
                .start()
        val output = process.inputStream.bufferedReader().readText()
        val code = process.waitFor()
        assertEquals(output, 0, code)
        assertTrue(output, output.contains("sideload release self-test passed"))
    }

    @Test
    fun theAppHasNoSelfUpdater() {
        val dump = dumpManifest(apkIn(requiredProperty("releaseApkDir")))
        assertFalse(
            "REQUEST_INSTALL_PACKAGES must be absent\n$dump",
            dump.contains("android.permission.REQUEST_INSTALL_PACKAGES"),
        )
        assertFalse(
            "REQUEST_DELETE_PACKAGES must be absent\n$dump",
            dump.contains("android.permission.REQUEST_DELETE_PACKAGES"),
        )
        val root = File(requiredProperty("repoRoot"))
        val sources =
            listOf(File(root, "app/src/main"), File(root, "ui/src/main"), File(root, "data/src/main"))
                .flatMap { dir -> dir.walkTopDown().filter { it.extension == "kt" }.toList() }
        sources.forEach { file ->
            val text = file.readText()
            INSTALL_MARKERS.forEach { marker ->
                assertFalse("${file.path} contains $marker", text.contains(marker))
            }
        }
    }

    private fun dumpManifest(apk: File): String {
        val process =
            ProcessBuilder(
                aapt2().absolutePath,
                "dump",
                "xmltree",
                apk.absolutePath,
                "--file",
                "AndroidManifest.xml",
            ).redirectErrorStream(true).start()
        val text = process.inputStream.bufferedReader().readText()
        val code = process.waitFor()
        check(code == 0) { "aapt2 dump failed ($code)\n$text" }
        return text
    }

    private fun packageName(apk: File): String {
        val process =
            ProcessBuilder(aapt2().absolutePath, "dump", "packagename", apk.absolutePath)
                .redirectErrorStream(true)
                .start()
        val text =
            process.inputStream
                .bufferedReader()
                .readText()
                .trim()
        val code = process.waitFor()
        check(code == 0) { "aapt2 packagename failed ($code)\n$text" }
        return text
    }

    private fun aapt2(): File {
        val sdk = File(requiredProperty("androidSdk"))
        val tools = File(sdk, "build-tools")
        val exe =
            tools
                .listFiles()
                ?.filter { it.isDirectory }
                ?.sortedBy { it.name }
                ?.lastOrNull()
                ?.resolve("aapt2")
        check(exe != null && exe.canExecute()) { "aapt2 missing under $tools" }
        return exe
    }

    private fun requiredProperty(name: String): String = System.getProperty(name) ?: error("missing $name")

    private fun apkIn(dirPath: String): File {
        val dir = File(dirPath)
        val apk =
            dir
                .listFiles()
                ?.filter { it.isFile && it.extension == "apk" }
                ?.sortedBy { it.name }
                ?.firstOrNull()
        check(apk != null) { "no apk in $dirPath" }
        return apk
    }

    companion object {
        private val HEX64 = Regex("""\b[0-9a-fA-F]{64}\b""")

        private val INSTALL_MARKERS =
            listOf(
                "REQUEST_INSTALL_PACKAGES",
                "REQUEST_DELETE_PACKAGES",
                "ACTION_INSTALL_PACKAGE",
                "PackageInstaller",
                "application/vnd.android.package-archive",
            )
    }
}
