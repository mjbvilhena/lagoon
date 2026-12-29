package com.mjbvilhena.lagoon.domain.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class PreviewHostTest {
    @Test
    fun ipLiteralsAndLocalNamesAreSkipped() {
        listOf(
            "127.0.0.1",
            "10.0.0.1",
            "192.168.1.9",
            "172.16.0.1",
            "169.254.1.1",
            "100.64.0.1",
            "0.0.0.0",
            "224.0.0.1",
            "8.8.8.8",
            "::1",
            "[::1]",
            "fc00::1",
            "fe80::1",
            "ff02::1",
            "::",
            "::ffff:127.0.0.1",
            "localhost",
            "printer",
            "nas.local",
            "files.lan",
            "db.internal",
        ).forEach { host ->
            assertTrue(host, skippedUrlHost(host))
        }
        assertFalse(skippedUrlHost("example.com"))
        assertFalse(skippedUrlHost("news.example.com"))
    }

    @Test
    fun resolvedPrivateLoopbackLinkLocalCgnatAndMulticastAreSkipped() {
        skippedV4("10.1.2.3")
        skippedV4("172.16.0.1")
        skippedV4("172.31.255.1")
        skippedV4("192.168.0.1")
        skippedV4("127.0.0.1")
        skippedV4("127.1.2.3")
        skippedV4("169.254.10.1")
        skippedV4("100.64.1.1")
        skippedV4("100.127.0.1")
        skippedV4("0.0.0.0")
        skippedV4("0.1.2.3")
        skippedV4("224.0.0.1")
        skippedV4("239.1.1.1")
        assertFalse(skippedNetworkAddress(InetAddress.getByName("8.8.8.8").address))
        assertFalse(skippedNetworkAddress(InetAddress.getByName("1.1.1.1").address))
    }

    @Test
    fun ipv6UlaLinkLocalMulticastUnspecifiedAndMappedFormsAreSkipped() {
        skippedV6("::1")
        skippedV6("::")
        skippedV6("fc00::1")
        skippedV6("fd12:3456:789a::1")
        skippedV6("fe80::1")
        skippedV6("ff02::1")
        skippedV6("::ffff:10.0.0.1")
        skippedV6("::ffff:192.168.1.1")
        skippedV6("::ffff:127.0.0.1")
        skippedV6("::ffff:169.254.1.1")
        skippedV6("::ffff:100.64.0.1")
        skippedV6("::ffff:0.0.0.0")
        skippedV6("::ffff:224.0.0.1")
        assertFalse(skippedNetworkAddress(InetAddress.getByName("2001:4860:4860::8888").address))
    }

    @Test
    fun onlyHttpAndHttpsAreAllowedAndHttpUpgrades() {
        assertTrue(allowedPreviewScheme("https://example.com/a"))
        assertTrue(allowedPreviewScheme("http://example.com/a"))
        assertFalse(allowedPreviewScheme("ftp://example.com/a"))
        assertFalse(allowedPreviewScheme("file:///tmp/a"))
        assertFalse(allowedPreviewScheme("javascript:alert(1)"))
        assertEquals("https://example.com/a", httpsPreviewUrl("http://example.com/a"))
        assertEquals("https://example.com/a", httpsPreviewUrl("https://example.com/a"))
        assertNull(httpsPreviewUrl("ftp://example.com/a"))
    }

    private fun skippedV4(host: String) {
        assertTrue(host, skippedNetworkAddress(InetAddress.getByName(host).address))
    }

    private fun skippedV6(host: String) {
        assertTrue(host, skippedNetworkAddress(InetAddress.getByName(host).address))
    }
}
