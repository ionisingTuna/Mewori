package com.mewori.app.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class LinkPreviewFetcherTest {

    @Test
    fun parseHtmlMetadata_extractsOpenGraphAndResolvesRelativeImage() {
        val html = """
            <html>
              <head>
                <meta property="og:site_name" content="GitHub" />
                <meta content="tempestian/Mewori &amp; Planner" property="og:title" />
                <meta property="og:description" content="Local-first planner &#8212; zero tracking." />
                <meta property="og:image" content="/assets/preview.png" />
              </head>
            </html>
        """.trimIndent()

        val meta = LinkPreviewFetcher.parseHtmlMetadata(html, "https://github.com/tempestian/Mewori")
        assertEquals("GitHub", meta.siteName)
        assertEquals("tempestian/Mewori & Planner", meta.title)
        assertEquals("Local-first planner — zero tracking.", meta.description)
        assertEquals("https://github.com/assets/preview.png", meta.imageUrl)
    }

    @Test
    fun parseHtmlMetadata_fallsBackToTwitterAndTitleTags() {
        val html = """
            <html>
              <head>
                <title>Example Page &#x2013; Notes</title>
                <meta name="twitter:description" content="Fast summary here" />
                <meta name="twitter:image:src" content="https://cdn.example.com/thumb.jpg" />
                <meta name="twitter:site" content="@mewori" />
              </head>
            </html>
        """.trimIndent()

        val meta = LinkPreviewFetcher.parseHtmlMetadata(html, "https://example.com/post")
        assertEquals("mewori", meta.siteName)
        assertEquals("Example Page – Notes", meta.title)
        assertEquals("Fast summary here", meta.description)
        assertEquals("https://cdn.example.com/thumb.jpg", meta.imageUrl)
    }

    @Test
    fun isPublicAddress_blocksPrivateLoopbackLinkLocalCgnatAndUla() {
        val blocked = listOf(
            "127.0.0.1",
            "10.0.0.1",
            "172.16.0.1",
            "192.168.1.10",
            "169.254.169.254",
            "100.64.0.1",
            "0.0.0.0",
            "::1",
            "fc00::1",
            "fd12:3456:789a::1",
            "fe80::1",
        )
        blocked.forEach { ip ->
            assertFalse("Expected $ip to be blocked", LinkPreviewFetcher.isPublicAddress(InetAddress.getByName(ip)))
        }
        assertTrue(LinkPreviewFetcher.isPublicAddress(InetAddress.getByName("8.8.8.8")))
        assertTrue(LinkPreviewFetcher.isPublicAddress(InetAddress.getByName("1.1.1.1")))
    }

    @Test
    fun isSafePublicUrl_blocksNonHttpSchemesAndLocalTargets() {
        assertFalse(LinkPreviewFetcher.isSafePublicUrl("file:///etc/passwd"))
        assertFalse(LinkPreviewFetcher.isSafePublicUrl("ftp://example.com/file"))
        assertFalse(LinkPreviewFetcher.isSafePublicUrl("http://127.0.0.1:8080/admin"))
        assertFalse(LinkPreviewFetcher.isSafePublicUrl("http://169.254.169.254/latest/meta-data/"))
        assertFalse(LinkPreviewFetcher.isSafePublicUrl("http://192.168.0.1/"))
        assertTrue(LinkPreviewFetcher.isSafePublicUrl("https://1.1.1.1/"))
    }

    @Test
    fun extractUrls_preservesBalancedParenthesesAndStripsOuterEnclosingDelimiters() {
        val text = """
            Wiki: https://en.wikipedia.org/wiki/Kotlin_(programming_language)
            Wrapped: (see https://en.wikipedia.org/wiki/Android_(operating_system)).
            Markdown: [docs](https://example.com/path_(1)/page)
        """.trimIndent()

        assertEquals(
            listOf(
                "https://en.wikipedia.org/wiki/Kotlin_(programming_language)",
                "https://en.wikipedia.org/wiki/Android_(operating_system)",
                "https://example.com/path_(1)/page",
            ),
            LinkPreviewFetcher.extractUrls(text, maxCount = 5),
        )
    }

    @Test
    fun normalizePreviewFetchUrl_upgradesCleartextHttpToHttps() {
        assertEquals(
            "https://example.com/article?a=1",
            LinkPreviewFetcher.normalizePreviewFetchUrl("http://example.com/article?a=1"),
        )
        assertEquals(
            "https://example.com/secure",
            LinkPreviewFetcher.normalizePreviewFetchUrl("https://example.com/secure"),
        )
    }

    @Test
    fun buildPinnedIpUrl_pinsValidatedIpv4AndIpv6AddressesWithoutSecondDnsLookup() {
        val original = java.net.URL("https://example.com:8443/post?id=7")
        val v4Pinned = LinkPreviewFetcher.buildPinnedIpUrl(original, InetAddress.getByName("93.184.216.34"))
        assertEquals("https://93.184.216.34:8443/post?id=7", v4Pinned.toString())

        val v6Pinned = LinkPreviewFetcher.buildPinnedIpUrl(
            java.net.URL("https://example.com/wiki"),
            InetAddress.getByName("2606:4700:4700::1111"),
        )
        assertEquals("https://[2606:4700:4700:0:0:0:0:1111]/wiki", v6Pinned.toString())

        assertTrue(LinkPreviewFetcher.isIpLiteral("1.1.1.1"))
        assertTrue(LinkPreviewFetcher.isIpLiteral("2606:4700::1111"))
        assertFalse(LinkPreviewFetcher.isIpLiteral("example.com"))
    }
}
