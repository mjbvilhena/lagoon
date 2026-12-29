package com.mjbvilhena.lagoon.data.preview

import com.mjbvilhena.lagoon.domain.preview.PreviewFetchResult
import com.mjbvilhena.lagoon.domain.preview.PreviewFetcher
import com.mjbvilhena.lagoon.domain.preview.allowedPreviewScheme
import com.mjbvilhena.lagoon.domain.preview.hostOf
import com.mjbvilhena.lagoon.domain.preview.httpsPreviewUrl
import com.mjbvilhena.lagoon.domain.preview.skippedNetworkAddress
import com.mjbvilhena.lagoon.domain.preview.skippedUrlHost
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocketFactory

const val PREVIEW_USER_AGENT = "LagoonPreview"

const val PREVIEW_MAX_REDIRECTS = 5

const val PREVIEW_TIMEOUT_MS = 15_000

const val PREVIEW_MAX_BYTES = 10 * 1024 * 1024

fun interface HostLookup {
    fun resolve(host: String): List<ByteArray>
}

object SystemHostLookup : HostLookup {
    override fun resolve(host: String): List<ByteArray> =
        try {
            InetAddress.getAllByName(host).map { it.address }
        } catch (_: Exception) {
            emptyList()
        }
}

data class PreviewHop(
    val status: Int,
    val location: String?,
    val body: ByteArray,
    val peerAddresses: List<ByteArray>,
    val requestHeaders: Map<String, String>,
)

fun interface PreviewHopClient {
    fun hop(
        url: String,
        timeoutMs: Int,
    ): PreviewHop
}

/**
 * US-79 fetch. No cookies, no Referer, no Authorization, no JavaScript.
 * `http` is upgraded to `https` and a failed upgrade is not retried as `http`.
 */
class SafePreviewFetch(
    private val lookup: HostLookup = SystemHostLookup,
    private val hops: PreviewHopClient = HttpPreviewHopClient(),
    private val clock: () -> Long = { System.currentTimeMillis() },
) : PreviewFetcher {
    override fun fetch(url: String): PreviewFetchResult {
        val started = clock()
        var current = url
        var redirects = 0
        while (true) {
            val remaining = PREVIEW_TIMEOUT_MS - (clock() - started).toInt()
            if (remaining <= 0) {
                return PreviewFetchResult(ok = false)
            }
            val prepared = prepare(current) ?: return PreviewFetchResult(ok = false)
            val hop =
                try {
                    hops.hop(prepared, remaining)
                } catch (_: Exception) {
                    return PreviewFetchResult(ok = false)
                }
            if (hop.peerAddresses.isEmpty() || hop.peerAddresses.any(::skippedNetworkAddress)) {
                return PreviewFetchResult(ok = false)
            }
            if (hop.status in 300..399) {
                if (redirects >= PREVIEW_MAX_REDIRECTS) {
                    return PreviewFetchResult(ok = false)
                }
                val next = hop.location?.let { resolveRedirect(prepared, it) } ?: return PreviewFetchResult(ok = false)
                current = next
                redirects += 1
                continue
            }
            if (hop.status !in 200..299) {
                return PreviewFetchResult(ok = false)
            }
            if (hop.body.size > PREVIEW_MAX_BYTES) {
                return PreviewFetchResult(ok = false)
            }
            return PreviewFetchResult(ok = true, body = hop.body, finalUrl = prepared)
        }
    }

    private fun prepare(url: String): String? {
        if (!allowedPreviewScheme(url)) {
            return null
        }
        val https = httpsPreviewUrl(url) ?: return null
        if (schemeIsHttp(https)) {
            return null
        }
        val host = hostOf(https) ?: return null
        if (skippedUrlHost(host)) {
            return null
        }
        val resolved = lookup.resolve(host)
        if (resolved.isEmpty() || resolved.any(::skippedNetworkAddress)) {
            return null
        }
        return https
    }
}

private fun schemeIsHttp(url: String): Boolean =
    try {
        URI(url).scheme.equals("http", ignoreCase = true)
    } catch (_: Exception) {
        true
    }

internal fun resolveRedirect(
    current: String,
    location: String,
): String? =
    try {
        URI(current).resolve(location).toString()
    } catch (_: Exception) {
        null
    }

class HttpPreviewHopClient : PreviewHopClient {
    override fun hop(
        url: String,
        timeoutMs: Int,
    ): PreviewHop {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = timeoutMs
        connection.readTimeout = timeoutMs
        connection.useCaches = false
        connection.doInput = true
        connection.setRequestProperty("User-Agent", PREVIEW_USER_AGENT)
        connection.setRequestProperty("Accept-Encoding", "gzip, deflate")
        val peers = ArrayList<ByteArray>()
        if (connection is HttpsURLConnection) {
            connection.sslSocketFactory = PeerRecordingSslSocketFactory(HttpsURLConnection.getDefaultSSLSocketFactory(), peers)
        }
        connection.connect()
        val status = connection.responseCode
        val location = connection.getHeaderField("Location")
        val encoding = connection.contentEncoding
        val raw = if (status in 200..299) connection.inputStream else connection.errorStream
        val body =
            if (raw == null) {
                ByteArray(0)
            } else {
                readCapped(decoded(raw, encoding), PREVIEW_MAX_BYTES)
            }
        val headers =
            mapOf(
                "User-Agent" to (connection.getRequestProperty("User-Agent") ?: ""),
                "Cookie" to (connection.getRequestProperty("Cookie") ?: ""),
                "Referer" to (connection.getRequestProperty("Referer") ?: ""),
                "Authorization" to (connection.getRequestProperty("Authorization") ?: ""),
            )
        connection.disconnect()
        return PreviewHop(
            status = status,
            location = location,
            body = body,
            peerAddresses = peers,
            requestHeaders = headers,
        )
    }
}

internal fun decoded(
    raw: InputStream,
    encoding: String?,
): InputStream {
    val folded = encoding?.lowercase().orEmpty()
    return when {
        folded.contains("gzip") -> GZIPInputStream(raw)
        folded.contains("deflate") -> InflaterInputStream(raw)
        else -> raw
    }
}

internal fun readCapped(
    stream: InputStream,
    cap: Int,
): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8_192)
    var total = 0
    while (true) {
        val read = stream.read(buffer)
        if (read < 0) {
            break
        }
        total += read
        if (total > cap) {
            throw PreviewLimitExceeded()
        }
        out.write(buffer, 0, read)
    }
    return out.toByteArray()
}

internal class PreviewLimitExceeded : RuntimeException()

internal class PeerRecordingSslSocketFactory(
    private val delegate: SSLSocketFactory,
    private val peers: MutableList<ByteArray>,
) : SSLSocketFactory() {
    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites

    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

    override fun createSocket(
        socket: java.net.Socket,
        host: String,
        port: Int,
        autoClose: Boolean,
    ): java.net.Socket = record(delegate.createSocket(socket, host, port, autoClose))

    override fun createSocket(
        host: String,
        port: Int,
    ): java.net.Socket = record(delegate.createSocket(host, port))

    override fun createSocket(
        host: String,
        port: Int,
        localHost: InetAddress,
        localPort: Int,
    ): java.net.Socket = record(delegate.createSocket(host, port, localHost, localPort))

    override fun createSocket(
        address: InetAddress,
        port: Int,
    ): java.net.Socket = record(delegate.createSocket(address, port))

    override fun createSocket(
        address: InetAddress,
        port: Int,
        localAddress: InetAddress,
        localPort: Int,
    ): java.net.Socket = record(delegate.createSocket(address, port, localAddress, localPort))

    private fun record(socket: java.net.Socket): java.net.Socket {
        socket.inetAddress?.address?.let(peers::add)
        return socket
    }
}
