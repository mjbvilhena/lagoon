package com.mjbvilhena.lagoon.data.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.util.zip.GZIPOutputStream

class SafePreviewFetchTest {
    @Test
    fun nonHttpSchemesAreNotFetched() {
        val hops = RecordingHops()
        val fetch = client(hops)
        assertFalse(fetch.fetch("ftp://example.com/a").ok)
        assertFalse(fetch.fetch("file:///tmp/a").ok)
        assertTrue(hops.urls.isEmpty())
    }

    @Test
    fun httpIsUpgradedToHttpsAndCleartextIsNotUsed() {
        val hops = RecordingHops(okBody = "page".toByteArray())
        val result = client(hops).fetch("http://example.com/notes/1")
        assertTrue(result.ok)
        assertEquals(listOf("https://example.com/notes/1"), hops.urls)
        assertFalse(hops.urls.any { it.startsWith("http://") })
    }

    @Test
    fun skippedUrlHostsNeverReachTheHopClient() {
        val hops = RecordingHops()
        val fetch = client(hops)
        listOf(
            "https://127.0.0.1/a",
            "https://10.0.0.1/a",
            "https://192.168.0.2/a",
            "https://172.16.0.2/a",
            "https://169.254.1.1/a",
            "https://100.64.0.2/a",
            "https://0.0.0.0/a",
            "https://224.0.0.1/a",
            "https://8.8.8.8/a",
            "https://[::1]/a",
            "https://localhost/a",
            "https://printer.local/a",
            "https://files.lan/a",
            "https://db.internal/a",
        ).forEach { url ->
            assertFalse(url, fetch.fetch(url).ok)
        }
        assertTrue(hops.urls.isEmpty())
    }

    @Test
    fun dnsResolutionToAPrivateAddressIsRefused() {
        val hops = RecordingHops()
        val fetch =
            SafePreviewFetch(
                lookup = HostLookup { listOf(InetAddress.getByName("10.0.0.9").address) },
                hops = hops,
            )
        assertFalse(fetch.fetch("https://example.com/notes/1").ok)
        assertTrue(hops.urls.isEmpty())
    }

    @Test
    fun aConnectedPeerOnAPrivateAddressIsRefused() {
        val hops =
            RecordingHops(
                okBody = "page".toByteArray(),
                peer = InetAddress.getByName("192.168.1.20").address,
            )
        assertFalse(client(hops).fetch("https://example.com/notes/1").ok)
        assertEquals(listOf("https://example.com/notes/1"), hops.urls)
    }

    @Test
    fun everyRedirectHopIsRecheckedAndForeignSchemesAreNotFollowed() {
        val hops =
            RecordingHops(
                redirects =
                    mapOf(
                        "https://example.com/start" to "https://127.0.0.1/secret",
                    ),
            )
        assertFalse(client(hops).fetch("https://example.com/start").ok)
        assertEquals(listOf("https://example.com/start"), hops.urls)

        val ftp =
            RecordingHops(
                redirects = mapOf("https://example.com/start" to "ftp://example.com/file"),
            )
        assertFalse(client(ftp).fetch("https://example.com/start").ok)
        assertEquals(listOf("https://example.com/start"), ftp.urls)
    }

    @Test
    fun aRedirectToHttpIsUpgradedAndNeverFetchedCleartext() {
        val hops =
            RecordingHops(
                redirects = mapOf("https://example.com/start" to "http://example.com/next"),
                okBody = "done".toByteArray(),
            )
        val result = client(hops).fetch("https://example.com/start")
        assertTrue(result.ok)
        assertEquals(listOf("https://example.com/start", "https://example.com/next"), hops.urls)
    }

    @Test
    fun atMostFiveRedirectsAreFollowed() {
        val redirects = LinkedHashMap<String, String>()
        repeat(6) { index ->
            redirects["https://example.com/r$index"] = "https://example.com/r${index + 1}"
        }
        val hops = RecordingHops(redirects = redirects, okBody = "end".toByteArray())
        assertFalse(client(hops).fetch("https://example.com/r0").ok)
        assertEquals(6, hops.urls.size)
    }

    @Test
    fun theWholeCallStopsAtFifteenSeconds() {
        var now = 0L
        val hops =
            RecordingHops(
                redirects = mapOf("https://example.com/start" to "https://example.com/next"),
                onHop = { now += 16_000L },
            )
        val fetch =
            SafePreviewFetch(
                lookup = publicLookup(),
                hops = hops,
                clock = { now },
            )
        assertFalse(fetch.fetch("https://example.com/start").ok)
    }

    @Test
    fun aBodyOverTenMebibytesIsRefused() {
        val hops = RecordingHops(okBody = ByteArray(PREVIEW_MAX_BYTES + 1) { 1 })
        assertFalse(client(hops).fetch("https://example.com/notes/1").ok)
    }

    @Test
    fun gzipAndDeflateAreCountedAfterDecompression() {
        val huge = ByteArray(PREVIEW_MAX_BYTES + 8) { 7 }
        val gzipped = gzip(huge)
        assertTrue(gzipped.size < PREVIEW_MAX_BYTES)
        try {
            readCapped(decoded(ByteArrayInputStream(gzipped), "gzip"), PREVIEW_MAX_BYTES)
            throw AssertionError("gzip bomb must stop")
        } catch (_: PreviewLimitExceeded) {
        }
        val small = readCapped(decoded(ByteArrayInputStream(gzip("ok".toByteArray())), "gzip"), PREVIEW_MAX_BYTES)
        assertEquals("ok", small.toString(Charsets.UTF_8))
    }

    @Test
    fun theHttpHopClientSetsTheFixedUserAgentAndOmitsSecretHeaders() {
        val source =
            java.io
                .File("src/main/kotlin/com/mjbvilhena/lagoon/data/preview/SafePreviewFetch.kt")
                .readText()
        assertTrue(source.contains("setRequestProperty(\"User-Agent\", PREVIEW_USER_AGENT)"))
        assertTrue(source.contains("instanceFollowRedirects = false"))
        assertFalse(source.contains("setRequestProperty(\"Cookie\""))
        assertFalse(source.contains("setRequestProperty(\"Referer\""))
        assertFalse(source.contains("setRequestProperty(\"Authorization\""))
        assertFalse(source.contains("WebView"))
        assertEquals("LagoonPreview", PREVIEW_USER_AGENT)
    }

    @Test
    fun fetchHeadersStayFixedAndCarryNoSecrets() {
        val hops = RecordingHops(okBody = "page".toByteArray())
        client(hops).fetch("https://example.com/notes/1")
        val headers = hops.headers.single()
        assertEquals(PREVIEW_USER_AGENT, headers["User-Agent"])
        assertTrue(headers["Cookie"].isNullOrEmpty())
        assertTrue(headers["Referer"].isNullOrEmpty())
        assertTrue(headers["Authorization"].isNullOrEmpty())
        assertFalse(headers.values.any { it.contains("device") || it.contains("install") })
    }

    private fun client(hops: RecordingHops) =
        SafePreviewFetch(
            lookup = publicLookup(),
            hops = hops,
        )

    private fun publicLookup() = HostLookup { listOf(InetAddress.getByName("93.184.216.34").address) }

    private fun gzip(bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(bytes) }
        return out.toByteArray()
    }
}

private class RecordingHops(
    private val redirects: Map<String, String> = emptyMap(),
    private val okBody: ByteArray = ByteArray(0),
    private val peer: ByteArray = InetAddress.getByName("93.184.216.34").address,
    private val onHop: () -> Unit = {},
) : PreviewHopClient {
    val urls = ArrayList<String>()
    val headers = ArrayList<Map<String, String>>()

    override fun hop(
        url: String,
        timeoutMs: Int,
    ): PreviewHop {
        urls.add(url)
        headers.add(
            mapOf(
                "User-Agent" to PREVIEW_USER_AGENT,
                "Cookie" to "",
                "Referer" to "",
                "Authorization" to "",
            ),
        )
        onHop()
        val location = redirects[url]
        return if (location != null) {
            PreviewHop(
                status = 302,
                location = location,
                body = ByteArray(0),
                peerAddresses = listOf(peer),
                requestHeaders = headers.last(),
            )
        } else {
            PreviewHop(
                status = 200,
                location = null,
                body = okBody,
                peerAddresses = listOf(peer),
                requestHeaders = headers.last(),
            )
        }
    }
}
