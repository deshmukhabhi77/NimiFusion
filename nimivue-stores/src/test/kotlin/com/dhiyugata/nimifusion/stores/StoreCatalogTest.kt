package com.dhiyugata.nimifusion.stores

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class StoreCatalogTest {
    @Test fun legacyIndexStartsWithPublisherMetadata() = runBlocking {
        val root = "https://example.invalid/repo/repo.json"
        val http = FixtureHttp(mutableMapOf(root to legacy(), "https://example.invalid/repo/index.min.json" to "[]".toByteArray()))
        val client = StoreCatalogClient(http)
        val preview = client.preview("https://example.invalid/repo/index.min.json")
        assertEquals(root, http.requests.single())
        assertTrue(client.catalog(preview.enroll()).extensions.isEmpty())
    }
    @Test fun migrationRetainsSamePublisher() = runBlocking {
        val http = FixtureHttp(mutableMapOf(index to legacy(redirect = "v2.pb"), "https://example.invalid/repo/v2.pb" to modern()))
        assertEquals(pinA, StoreCatalogClient(http).preview(index).publisherSha256)
    }
    @Test fun migrationCannotReplacePublisher() = runBlocking {
        val http = FixtureHttp(mutableMapOf(index to legacy(redirect = "v2.json"), "https://example.invalid/repo/v2.json" to modern(pinB)))
        try { StoreCatalogClient(http).preview(index); fail("Publisher change must fail") }
        catch (failure: StoreFailure) { assertEquals(StoreError.PUBLISHER_CHANGED, failure.code) }
    }
    @Test fun refreshCannotSilentlyRepinStore() = runBlocking {
        val http = FixtureHttp(mutableMapOf(index to modern()))
        val client = StoreCatalogClient(http)
        val saved = client.preview(index).enroll()
        http.data[index] = modern(pinB)
        try { client.catalog(saved); fail("Publisher change must fail") }
        catch (failure: StoreFailure) { assertEquals(StoreError.PUBLISHER_CHANGED, failure.code) }
        assertEquals(pinA, saved.publisherSha256)
    }
    @Test fun missingPublisherRequiresExplicitIndependentPin() = runBlocking {
        val client = StoreCatalogClient(FixtureHttp(mutableMapOf(index to legacy("NO_SIGNING_KEY"))))
        try { client.preview(index); fail("Missing pin must fail") } catch (failure: StoreFailure) { assertEquals(StoreError.MISSING_PUBLISHER, failure.code) }
        assertEquals(pinB, client.preview(index, pinB.uppercase()).publisherSha256)
    }
    @Test fun fetchesRelativeSeparateListing() = runBlocking {
        val http = FixtureHttp(mutableMapOf(index to modern(extra = "\"extensionListUrl\":\"list.json\""),
            "https://example.invalid/repo/list.json" to "{\"extensions\":[]}".toByteArray()))
        val client = StoreCatalogClient(http)
        assertTrue(client.catalog(client.preview(index).enroll()).extensions.isEmpty())
        assertEquals("https://example.invalid/repo/list.json", http.requests.last())
    }
    @Test fun metadataRedirectLoopIsBounded() = runBlocking {
        val http = FixtureHttp(mutableMapOf(index to legacy(redirect = index)))
        try { StoreCatalogClient(http).preview(index); fail("Loop must fail") } catch (_: StoreFailure) { }
        assertEquals(1, http.requests.size)
    }
}
