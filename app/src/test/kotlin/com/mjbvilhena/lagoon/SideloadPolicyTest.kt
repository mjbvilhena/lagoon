package com.mjbvilhena.lagoon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SideloadPolicyTest {
    @Test
    fun policyFileNamesTheDebugBuildAndTheRecord() {
        val root = File(requiredProperty("repoRoot"))
        val policy = File(root, "docs/product/sideload-signing-policy.md").readText()
        val record = File(root, "docs/product/sideload-release-record.md").readText()
        assertTrue(policy.contains("com.mjbvilhena.lagoon"))
        assertTrue(policy.contains(".debug"))
        assertTrue(policy.contains("com.mjbvilhena.lagoon.debug"))
        assertTrue(policy.contains("no self-updater") || policy.contains("No self-updater"))
        assertTrue(policy.contains("No signed release has been verified.") || policy.contains("no signed release has been verified"))
        assertTrue(policy.contains("publicly downloadable"))
        assertTrue(policy.contains("kept with the offline key"))
        assertRecordIsUnpublishedOrPublished(record)
        val debugId = packageName(apkIn(requiredProperty("debugApkDir")))
        assertTrue(debugId, debugId.endsWith(".debug"))
        assertEquals("com.mjbvilhena.lagoon.debug", debugId)
        val releaseId = packageName(apkIn(requiredProperty("releaseApkDir")))
        assertEquals("com.mjbvilhena.lagoon", releaseId)
    }

    @Test
    fun recordCheckDoesNotTreatTheCiApkAsTheSideloadRelease() {
        val root = File(requiredProperty("repoRoot"))
        val record = File(root, "docs/product/sideload-release-record.md").readText()
        assertRecordIsUnpublishedOrPublished(record)
        if (!recordIsUnpublished(record)) {
            return
        }
        val process =
            ProcessBuilder(
                "python3",
                "scripts/ci/verify_sideload_release.py",
            ).directory(root)
                .redirectErrorStream(true)
                .start()
        val output = process.inputStream.bufferedReader().readText()
        val code = process.waitFor()
        assertEquals(output, 0, code)
        assertTrue(output, output.contains("No signed release has been verified."))
        assertTrue(output, output.contains("not the sideload release"))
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
    fun policyStatesTheDeveloperVerificationClauses() {
        val root = File(requiredProperty("repoRoot"))
        val policy = File(root, "docs/product/sideload-signing-policy.md").readText()
        DEVELOPER_VERIFICATION_CLAUSES.forEach { clause ->
            assertTrue(clause, policy.contains(clause))
        }
        assertTrue(policy.contains("adb devices"))
        assertTrue(policy.contains("adb install <signed-release-apk>"))
        assertTrue(policy.contains("adb install -r <signed-release-apk>"))
        assertTrue(policy.contains("USB debugging"))
        assertTrue(policy.contains("Never uninstall Lagoon to get past a signature mismatch"))
        assertTrue(policy.contains("Turn USB debugging off when it is not in use"))
        assertFalse(policy.contains("limited-distribution"))
        assertFalse(policy.contains("limited distribution"))
        assertFalse(policy.contains("Register the package"))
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

    private fun recordField(
        record: String,
        field: String,
    ): String {
        val match =
            Regex("""^\|\s*${Regex.escape(field)}\s*\|\s*([^|]+?)\s*\|""", RegexOption.MULTILINE)
                .find(record)
        check(match != null) { "missing $field" }
        return match.groupValues[1].trim()
    }

    private fun recordIsUnpublished(record: String): Boolean =
        listOf(
            "Status",
            "Release tag",
            "Asset file name",
            "Certificate SHA-256",
            "APK SHA-256",
        ).all { recordField(record, it) == "unpublished" }

    private fun assertRecordIsUnpublishedOrPublished(record: String) {
        if (recordIsUnpublished(record)) {
            assertFalse(HEX64_IN_TEXT.containsMatchIn(record))
            return
        }
        assertEquals("published", recordField(record, "Status"))
        val tag = recordField(record, "Release tag")
        val asset = recordField(record, "Asset file name")
        val cert = recordField(record, "Certificate SHA-256")
        val apk = recordField(record, "APK SHA-256")
        assertTrue(tag, TAG.matches(tag))
        assertTrue(asset, ASSET.matches(asset))
        assertTrue(cert, HEX64.matches(cert))
        assertTrue(apk, HEX64.matches(apk))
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
        private val HEX64 = Regex("""^[0-9a-f]{64}$""")
        private val HEX64_IN_TEXT = Regex("""\b[0-9a-fA-F]{64}\b""")
        private val TAG = Regex("""^[A-Za-z0-9][A-Za-z0-9._-]{0,99}$""")
        private val ASSET = Regex("""^[A-Za-z0-9][A-Za-z0-9._-]{0,120}\.apk$""")

        private val INSTALL_MARKERS =
            listOf(
                "REQUEST_INSTALL_PACKAGES",
                "REQUEST_DELETE_PACKAGES",
                "ACTION_INSTALL_PACKAGE",
                "PackageInstaller",
                "application/vnd.android.package-archive",
            )

        private val DEVELOPER_VERIFICATION_CLAUSES =
            listOf(
                "Lagoon is installed and updated over ADB from a computer, and `com.mjbvilhena.lagoon` is not registered with Google",
                "https://developer.android.com/developer-verification/guides",
                "last updated 2026-11-30 UTC",
                "enforcement starts on 2026-09-30 in Brazil, Indonesia, Singapore, and Thailand",
                "those protections expand globally to all certified Android devices in 2027, which covers a device in Ireland",
                "The ADB workflow stays the same",
                "No developer account, identity check or payments profile is needed for this route",
                "If Google changes the ADB workflow, this choice is reviewed before the next release",
            )
    }
}
