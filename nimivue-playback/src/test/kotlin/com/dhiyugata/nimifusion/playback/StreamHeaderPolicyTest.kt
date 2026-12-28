package com.dhiyugata.nimifusion.playback

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test

class StreamHeaderPolicyTest {
    private val origin = "https://video.invalid/a.m3u8".toHttpUrl()
    private val headers = mapOf("Cookie" to "secret", "aUtHoRiZaTiOn" to "Bearer secret", "Proxy-Authorization" to "secret", "User-Agent" to "UA", "Referer" to "https://site.invalid", "X-Source" to "opaque")
    @Test fun sameOriginSegmentsKeepCredentials() { assertEquals(headers, StreamHeaderPolicy.headers(origin, "https://video.invalid/segment1.ts".toHttpUrl(), headers)) }
    @Test fun crossHostRedirectsRemoveCredentials() { assertEquals(setOf("User-Agent", "Referer", "X-Source"), StreamHeaderPolicy.headers(origin, "https://other.invalid/segment".toHttpUrl(), headers).keys) }
    @Test fun crossPortRedirectsRemoveCredentials() { assertFalse(StreamHeaderPolicy.headers(origin, "https://video.invalid:8443/segment".toHttpUrl(), headers).containsKey("Cookie")) }
    @Test fun schemeChangeIsNotSameOrigin() { assertFalse(StreamHeaderPolicy.sameOrigin(origin, "http://video.invalid/segment".toHttpUrl())) }
    @Test fun explicitDefaultPortMatchesOrigin() { assertTrue(StreamHeaderPolicy.sameOrigin(origin, "https://video.invalid:443/segment".toHttpUrl())) }
    @Test fun transportOwnsRangeAndConnectionHeaders() {
        val got = StreamHeaderPolicy.headers(origin, origin, headers + mapOf("Range" to "bytes=0-", "Host" to "other.invalid", "Connection" to "close", "Content-Length" to "4", "Accept-Encoding" to "gzip"))
        assertEquals(headers, got)
    }
}
