package com.dhiyugata.nimifusion.stores

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Network access is explicit; creating this client never refreshes stores or initializes the extension runtime. */
class StoreCatalogClient(private val http: StoreHttp = HttpsStoreHttp()) {
    private data class Resolved(val preview: StorePreview, val metadata: ParsedStore)
    private suspend fun bytes(url: String): Pair<ByteArray, String> {
        val output = ByteArrayOutputStream()
        val transfer = http.transfer(StoreUrls.secure(url), StoreIndexParser.MAX_INDEX_BYTES.toLong(), output)
        return output.toByteArray() to transfer.finalUrl
    }
    private suspend fun resolve(indexUrl: String, expectedPublisher: String?): Resolved {
        val original = StoreUrls.index(indexUrl)
        var pin = expectedPublisher?.takeIf { it.isNotBlank() }?.let {
            StoreUrls.fingerprint(it) ?: throw StoreFailure(StoreError.MISSING_PUBLISHER)
        }
        var next = original
        val visited = mutableSetOf<String>()
        repeat(5) {
            demand(visited.add(next), StoreError.INVALID_INDEX)
            val (payload, actual) = bytes(next)
            val metadata = StoreIndexParser.metadata(payload, actual)
            pin = StoreUrls.publisher(metadata.advertisedPin, pin)
            if (metadata.redirect != null) { next = metadata.redirect; return@repeat }
            return Resolved(StorePreview(original, metadata.name, pin ?: throw StoreFailure(StoreError.MISSING_PUBLISHER)), metadata)
        }
        throw StoreFailure(StoreError.INVALID_INDEX)
    }
    suspend fun preview(indexUrl: String, expectedPublisher: String? = null): StorePreview = withContext(Dispatchers.IO) {
        resolve(indexUrl, expectedPublisher).preview
    }
    suspend fun verifyPublisher(store: SavedStore) = withContext(Dispatchers.IO) {
        demand(resolve(store.indexUrl, store.publisherSha256).preview.publisherSha256 == store.publisherSha256, StoreError.PUBLISHER_CHANGED)
    }
    suspend fun catalog(store: SavedStore): CatalogSnapshot = withContext(Dispatchers.IO) {
        val resolved = resolve(store.indexUrl, store.publisherSha256)
        val metadata = resolved.metadata
        val extensions = if (metadata.listUrl != null) {
            val (payload, actual) = bytes(metadata.listUrl)
            StoreIndexParser.extensions(payload, actual, metadata.legacy)
        } else metadata.extensions ?: throw StoreFailure(StoreError.INVALID_INDEX)
        CatalogSnapshot(store, extensions)
    }
}
