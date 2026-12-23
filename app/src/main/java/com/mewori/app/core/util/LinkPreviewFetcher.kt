package com.mewori.app.core.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.Inet6Address
import java.net.InetAddress
import java.net.Socket
import java.net.URL
import java.nio.charset.Charset
import java.util.Locale
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class LinkPreviewData(
    val url: String,
    val siteName: String,
    val title: String,
    val description: String? = null,
    val imageBitmap: Bitmap? = null,
)

internal data class ParsedLinkMetadata(
    val siteName: String?,
    val title: String?,
    val description: String?,
    val imageUrl: String?,
)

object LinkPreviewFetcher {

    private val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val ipv4LiteralRegex = Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""")
    private val metaTagRegex = Regex("""<meta\b[^>]*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val linkTagRegex = Regex("""<link\b[^>]*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val attrRegex = Regex(
        """([a-zA-Z_:][-a-zA-Z0-9_:.]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'=<>`]+))""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val titleTagRegex = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val numericEntityRegex = Regex("""&#(x?[0-9a-fA-F]+);""")

    private const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val MAX_REDIRECTS = 5
    private const val MAX_HTML_CHARS = 262_144
    private const val MAX_IMAGE_BYTES = 4 * 1024 * 1024

    private val cache = object : LruCache<String, LinkPreviewData>(4 * 1024) {
        override fun sizeOf(key: String, value: LinkPreviewData): Int {
            val bitmapKb = (value.imageBitmap?.allocationByteCount ?: 0) / 1024
            return (bitmapKb + 8).coerceAtLeast(8)
        }
    }

    fun extractUrls(text: String, maxCount: Int = 3): List<String> {
        if (text.isBlank()) return emptyList()
        return urlRegex.findAll(text)
            .map { sanitizeExtractedUrl(it.value) }
            .filter { it.length > 8 }
            .distinct()
            .take(maxCount)
            .toList()
    }

    internal fun sanitizeExtractedUrl(raw: String): String {
        var result = raw
        while (result.isNotEmpty()) {
            val last = result.last()
            when {
                last in charArrayOf('.', ',', ';', '!', '?', ':') -> {
                    result = result.dropLast(1)
                }
                last == ')' && result.count { it == ')' } > result.count { it == '(' } -> {
                    result = result.dropLast(1)
                }
                last == ']' && result.count { it == ']' } > result.count { it == '[' } -> {
                    result = result.dropLast(1)
                }
                else -> break
            }
        }
        return result
    }

    internal fun normalizePreviewFetchUrl(url: String): String {
        return if (url.startsWith("http://", ignoreCase = true)) {
            "https://${url.substring(7)}"
        } else {
            url
        }
    }

    suspend fun fetchPreview(
        url: String,
        allowNetwork: Boolean,
    ): LinkPreviewData {
        val host = runCatching { Uri.parse(url).host.orEmpty().removePrefix("www.") }
            .getOrDefault("")
            .ifBlank { url }
        val fallback = LinkPreviewData(
            url = url,
            siteName = host,
            title = host,
            description = url,
        )
        if (!allowNetwork) return fallback
        cache.get(url)?.let { return it }

        val fetched = withContext(Dispatchers.IO) {
            runCatching {
                val (finalUrl, html) = fetchHtmlWithRedirects(url) ?: return@runCatching null
                val meta = parseHtmlMetadata(html, finalUrl)
                val resolvedHost = runCatching { Uri.parse(finalUrl).host.orEmpty().removePrefix("www.") }
                    .getOrDefault(host)
                    .ifBlank { host }

                val bitmap = meta.imageUrl?.let { downloadPreviewBitmap(it, referer = finalUrl) }

                LinkPreviewData(
                    url = url,
                    siteName = (meta.siteName ?: resolvedHost).trim().ifBlank { resolvedHost },
                    title = (meta.title ?: resolvedHost).trim().ifBlank { resolvedHost },
                    description = meta.description?.trim()?.takeIf { it.isNotBlank() },
                    imageBitmap = bitmap,
                )
            }.getOrNull()
        }

        if (fetched != null) {
            cache.put(url, fetched)
            return fetched
        }
        return fallback
    }

    internal fun parseHtmlMetadata(html: String, baseUrl: String): ParsedLinkMetadata {
        val metaMap = LinkedHashMap<String, String>()
        for (tagMatch in metaTagRegex.findAll(html)) {
            val attrs = parseAttributes(tagMatch.value)
            val key = (attrs["property"] ?: attrs["name"] ?: attrs["itemprop"])
                ?.lowercase(Locale.ROOT)
                ?.trim()
                ?: continue
            val content = attrs["content"]?.trim() ?: continue
            if (content.isNotEmpty() && !metaMap.containsKey(key)) {
                metaMap[key] = decodeHtmlEntities(content)
            }
        }

        val siteName = metaMap["og:site_name"]
            ?: metaMap["application-name"]
            ?: metaMap["twitter:site"]?.removePrefix("@")

        val title = metaMap["og:title"]
            ?: metaMap["twitter:title"]
            ?: extractHtmlTitle(html)

        val description = metaMap["og:description"]
            ?: metaMap["twitter:description"]
            ?: metaMap["description"]

        val rawImage = metaMap["og:image:secure_url"]
            ?: metaMap["og:image"]
            ?: metaMap["og:image:url"]
            ?: metaMap["twitter:image:src"]
            ?: metaMap["twitter:image"]
            ?: metaMap["image"]
            ?: extractLinkImageSrc(html)

        val resolvedImage = rawImage
            ?.takeIf { it.isNotBlank() && !it.startsWith("data:", ignoreCase = true) }
            ?.let { resolveUrl(baseUrl, it) }

        return ParsedLinkMetadata(
            siteName = siteName?.takeIf { it.isNotBlank() },
            title = title?.takeIf { it.isNotBlank() },
            description = description?.takeIf { it.isNotBlank() },
            imageUrl = resolvedImage,
        )
    }

    private fun parseAttributes(tag: String): Map<String, String> {
        val result = HashMap<String, String>(4)
        for (match in attrRegex.findAll(tag)) {
            val key = match.groupValues[1].lowercase(Locale.ROOT)
            val value = match.groupValues[2].ifEmpty {
                match.groupValues[3].ifEmpty { match.groupValues[4] }
            }
            if (value.isNotEmpty()) {
                result[key] = value
            }
        }
        return result
    }

    private fun extractLinkImageSrc(html: String): String? {
        for (tagMatch in linkTagRegex.findAll(html)) {
            val attrs = parseAttributes(tagMatch.value)
            val rel = attrs["rel"]?.lowercase(Locale.ROOT) ?: continue
            if (rel == "image_src" || rel == "apple-touch-icon") {
                val href = attrs["href"]?.trim()
                if (!href.isNullOrBlank()) return decodeHtmlEntities(href)
            }
        }
        return null
    }

    private fun extractHtmlTitle(html: String): String? {
        val match = titleTagRegex.find(html)?.groupValues?.getOrNull(1)
        return match?.let { decodeHtmlEntities(it) }?.takeIf { it.isNotBlank() }
    }

    internal fun isPublicAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress ||
            address.isLoopbackAddress ||
            address.isLinkLocalAddress ||
            address.isSiteLocalAddress ||
            address.isMulticastAddress
        ) {
            return false
        }
        val bytes = address.address
        if (bytes.size == 4) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            val b2 = bytes[2].toInt() and 0xFF
            if (b0 == 0) return false // 0.0.0.0/8
            if (b0 == 100 && (b1 and 0xC0) == 64) return false // 100.64.0.0/10 CGNAT
            if (b0 == 192 && b1 == 0 && b2 == 0) return false // 192.0.0.0/24
            if (b0 == 198 && (b1 == 18 || b1 == 19)) return false // 198.18.0.0/15
            if (b0 >= 240) return false // 240.0.0.0/4 reserved / broadcast
        } else if (bytes.size == 16) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            val b2 = bytes[2].toInt() and 0xFF
            val b3 = bytes[3].toInt() and 0xFF
            val b4 = bytes[4].toInt() and 0xFF
            val b5 = bytes[5].toInt() and 0xFF
            if ((b0 and 0xFE) == 0xFC) return false // fc00::/7 IPv6 ULA
            // ::/96 deprecated IPv4-compatible IPv6 (e.g., ::127.0.0.1)
            val first12Zero = (0 until 12).all { bytes[it].toInt() == 0 }
            if (first12Zero) return false
            // ::ffff:0:0:0/96 IPv4-translated
            val ipv4Translated = (0 until 8).all { bytes[it].toInt() == 0 } &&
                (bytes[8].toInt() and 0xFF) == 0xFF &&
                (bytes[9].toInt() and 0xFF) == 0xFF &&
                bytes[10].toInt() == 0 &&
                bytes[11].toInt() == 0
            if (ipv4Translated) return false
            // 64:ff9b::/96 (NAT64 well-known): validate embedded IPv4 destination so IPv6-only
            // cellular networks (DNS64/NAT64) keep working for public IPv4 sites while blocking private IPv4.
            // 64:ff9b:1::/48 (RFC 8215 local-use NAT64) stays unconditionally blocked.
            if (b0 == 0x00 && b1 == 0x64 && b2 == 0xFF && b3 == 0x9B) {
                val isWellKnownNat64 = (4 until 12).all { bytes[it].toInt() == 0 }
                if (isWellKnownNat64) {
                    val embeddedIpv4 = InetAddress.getByAddress(bytes.copyOfRange(12, 16))
                    return isPublicAddress(embeddedIpv4)
                }
                val isLocalNat64 = b4 == 0x00 && b5 == 0x01
                if (isLocalNat64) return false
            }
            // 100::/64 Discard-only
            if (b0 == 0x01 && b1 == 0x00 && (2 until 8).all { bytes[it].toInt() == 0 }) return false
            // 2001:0000::/32 Teredo, 2001:0002::/48 Benchmarking, 2001:0010::/28 & 2001:0020::/28 ORCHID, 2001:0db8::/32 Docs
            if (b0 == 0x20 && b1 == 0x01) {
                if (b2 == 0x00 && b3 == 0x00) return false
                if (b2 == 0x00 && b3 == 0x02 && b4 == 0x00 && b5 == 0x00) return false
                if (b2 == 0x00 && (b3 and 0xF0) == 0x10) return false
                if (b2 == 0x00 && (b3 and 0xF0) == 0x20) return false
                if (b2 == 0x0D && b3 == 0xB8) return false
            }
            // 2002::/16 6to4
            if (b0 == 0x20 && b1 == 0x02) return false
        }
        return true
    }

    internal data class ResolvedPublicTarget(
        val url: URL,
        val originalHost: String,
        val pinnedAddress: InetAddress,
    )

    internal fun isIpLiteral(host: String): Boolean {
        val stripped = host.trim('[', ']')
        return ipv4LiteralRegex.matches(stripped) || stripped.contains(':')
    }

    internal fun resolveSafePublicTarget(urlString: String): ResolvedPublicTarget? {
        val parsed = runCatching { URL(urlString) }.getOrNull() ?: return null
        val scheme = parsed.protocol.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return null
        val host = parsed.host
        if (host.isNullOrBlank()) return null
        val lookupHost = normalizeSniHost(host) ?: host
        val addresses = runCatching { InetAddress.getAllByName(lookupHost) }.getOrNull() ?: return null
        if (addresses.isEmpty() || !addresses.all { isPublicAddress(it) }) return null
        val preferred = addresses.firstOrNull { it !is Inet6Address } ?: addresses.first()
        return ResolvedPublicTarget(url = parsed, originalHost = host, pinnedAddress = preferred)
    }

    internal fun buildPinnedIpUrl(originalUrl: URL, pinnedAddress: InetAddress): URL {
        val ipLiteral = pinnedAddress.hostAddress?.substringBefore('%').orEmpty()
        val formattedHost = if (pinnedAddress is Inet6Address || ipLiteral.contains(':')) {
            "[$ipLiteral]"
        } else {
            ipLiteral
        }
        return URL(originalUrl.protocol, formattedHost, originalUrl.port, originalUrl.file)
    }

    internal fun isSafePublicUrl(urlString: String): Boolean {
        return resolveSafePublicTarget(urlString) != null
    }

    private fun openPinnedConnection(target: ResolvedPublicTarget): HttpURLConnection {
        val pinnedUrl = buildPinnedIpUrl(target.url, target.pinnedAddress)
        val asciiHost = normalizeSniHost(target.originalHost)
        val effectiveHost = asciiHost ?: target.originalHost
        val conn = (pinnedUrl.openConnection() as HttpURLConnection).apply {
            connectTimeout = 5500
            readTimeout = 5500
            instanceFollowRedirects = false
            val hostHeader = if (target.url.port != -1 && target.url.port != target.url.defaultPort) {
                "$effectiveHost:${target.url.port}"
            } else {
                effectiveHost
            }
            setRequestProperty("Host", hostHeader)
            setRequestProperty("User-Agent", BROWSER_USER_AGENT)
        }
        if (conn is HttpsURLConnection) {
            if (asciiHost != null) {
                conn.sslSocketFactory = SniPinnedSslSocketFactory(
                    sniHost = asciiHost,
                    delegate = HttpsURLConnection.getDefaultSSLSocketFactory(),
                )
            }
            conn.hostnameVerifier = HostnameVerifier { _, session ->
                HttpsURLConnection.getDefaultHostnameVerifier().verify(effectiveHost, session)
            }
        }
        return conn
    }

    internal fun normalizeSniHost(host: String): String? {
        val trimmed = host.trim().trimEnd('.')
        if (trimmed.isEmpty() || isIpLiteral(trimmed)) return null
        val ascii = runCatching { java.net.IDN.toASCII(trimmed) }.getOrNull()?.trimEnd('.')
        return ascii?.takeIf { it.isNotEmpty() && !isIpLiteral(it) }
    }

    private class SniPinnedSslSocketFactory(
        private val sniHost: String,
        private val delegate: SSLSocketFactory,
    ) : SSLSocketFactory() {
        override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
        override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

        private fun applySni(socket: Socket): Socket {
            if (socket is SSLSocket) {
                val params = socket.sslParameters
                params.serverNames = listOf(SNIHostName(sniHost))
                socket.sslParameters = params
            }
            return socket
        }

        override fun createSocket(s: Socket, host: String, port: Int, autoClose: Boolean): Socket =
            applySni(delegate.createSocket(s, sniHost, port, autoClose))

        override fun createSocket(host: String, port: Int): Socket =
            applySni(delegate.createSocket(host, port))

        override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
            applySni(delegate.createSocket(host, port, localHost, localPort))

        override fun createSocket(host: InetAddress, port: Int): Socket =
            applySni(delegate.createSocket(host, port))

        override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
            applySni(delegate.createSocket(address, port, localAddress, localPort))
    }

    private fun fetchHtmlWithRedirects(startUrl: String): Pair<String, String>? {
        var currentUrl = normalizePreviewFetchUrl(startUrl)
        repeat(MAX_REDIRECTS + 1) {
            val target = resolveSafePublicTarget(currentUrl) ?: return null
            val conn = openPinnedConnection(target).apply {
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                setRequestProperty("Accept-Language", Locale.getDefault().toLanguageTag() + ",en;q=0.8")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location") ?: return null
                    currentUrl = normalizePreviewFetchUrl(resolveUrl(currentUrl, location))
                    return@repeat
                }
                if (code !in 200..299) return null

                val contentType = conn.contentType.orEmpty()
                if (contentType.isNotBlank() &&
                    !contentType.contains("html", ignoreCase = true) &&
                    !contentType.contains("xml", ignoreCase = true) &&
                    !contentType.contains("text/", ignoreCase = true)
                ) {
                    return null
                }

                val charset = parseCharset(contentType)
                val sb = StringBuilder()
                BufferedReader(InputStreamReader(conn.inputStream, charset)).use { reader ->
                    val buffer = CharArray(4096)
                    var total = 0
                    while (total < MAX_HTML_CHARS) {
                        val read = reader.read(buffer)
                        if (read <= 0) break
                        sb.append(buffer, 0, read)
                        total += read
                        val searchStart = (total - read - 7).coerceAtLeast(0)
                        if (sb.indexOf("</head>", startIndex = searchStart, ignoreCase = true) >= 0) {
                            break
                        }
                    }
                }
                return currentUrl to sb.toString()
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    private fun parseCharset(contentType: String): Charset {
        val match = Regex("""charset=([^\s;]+)""", RegexOption.IGNORE_CASE).find(contentType)
        val name = match?.groupValues?.getOrNull(1)?.trim('"', '\'')
        return if (!name.isNullOrBlank()) {
            runCatching { Charset.forName(name) }.getOrDefault(Charsets.UTF_8)
        } else {
            Charsets.UTF_8
        }
    }

    private fun resolveUrl(baseUrl: String, candidate: String): String {
        return runCatching { URL(URL(baseUrl), candidate).toString() }.getOrDefault(candidate)
    }

    private fun downloadPreviewBitmap(imageUrl: String, referer: String): Bitmap? {
        return runCatching {
            var currentUrl = normalizePreviewFetchUrl(imageUrl)
            repeat(MAX_REDIRECTS + 1) {
                val target = resolveSafePublicTarget(currentUrl) ?: return@runCatching null
                val conn = openPinnedConnection(target).apply {
                    setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                    setRequestProperty("Referer", referer)
                }
                try {
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val location = conn.getHeaderField("Location") ?: return@runCatching null
                        currentUrl = normalizePreviewFetchUrl(resolveUrl(currentUrl, location))
                        return@repeat
                    }
                    if (code !in 200..299) return@runCatching null
                    val contentLength = conn.contentLength
                    if (contentLength > MAX_IMAGE_BYTES) return@runCatching null

                    val bytes = conn.inputStream.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            total += r
                            if (total > MAX_IMAGE_BYTES) return@runCatching null
                            out.write(buf, 0, r)
                        }
                        out.toByteArray()
                    }
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                    var sample = 1
                    while ((bounds.outWidth / sample) > 720 || (bounds.outHeight / sample) > 720) {
                        sample *= 2
                    }
                    return@runCatching BitmapFactory.decodeByteArray(
                        bytes,
                        0,
                        bytes.size,
                        BitmapFactory.Options().apply {
                            inSampleSize = sample
                            inPreferredConfig = Bitmap.Config.RGB_565
                        },
                    )
                } finally {
                    conn.disconnect()
                }
            }
            null
        }.getOrNull()
    }

    internal fun decodeHtmlEntities(raw: String): String {
        val withNumeric = numericEntityRegex.replace(raw) { match ->
            val token = match.groupValues[1]
            val codePoint = if (token.startsWith("x", ignoreCase = true)) {
                token.substring(1).toIntOrNull(16)
            } else {
                token.toIntOrNull(10)
            }
            if (codePoint != null && Character.isValidCodePoint(codePoint)) {
                String(Character.toChars(codePoint))
            } else {
                match.value
            }
        }
        return withNumeric
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
            .replace("&laquo;", "«")
            .replace("&raquo;", "»")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
