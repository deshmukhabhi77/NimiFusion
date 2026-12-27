package com.dhiyugata.nimifusion.stores

import com.dhiyugata.nimifusion.runtime.ExtensionArtifact
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.UUID

enum class StoreError { INVALID_URL, INVALID_INDEX, TOO_LARGE, NETWORK, PUBLISHER_CHANGED, MISSING_PUBLISHER, STORE_REMOVED, INVALID_APK, STALE_SELECTION, NO_INSTALLER }
class StoreFailure(val code: StoreError) : Exception(code.name)
internal fun demand(condition: Boolean, code: StoreError) { if (!condition) throw StoreFailure(code) }

object StoreUrls {
    fun secure(value: String): String {
        demand(value.length <= 8192, StoreError.INVALID_URL)
        val url = value.trim().toHttpUrlOrNull() ?: throw StoreFailure(StoreError.INVALID_URL)
        demand(url.isHttps && url.username.isEmpty() && url.password.isEmpty() && url.fragment == null, StoreError.INVALID_URL)
        return url.toString()
    }
    fun index(value: String): String {
        val url = secure(value).toHttpUrlOrNull()!!
        return if (url.encodedPath.endsWith("/index.min.json")) resolve(url.toString(), "repo.json") else url.toString()
    }
    fun resolve(base: String, reference: String): String = secure(
        secure(base).toHttpUrlOrNull()!!.resolve(reference)?.toString() ?: throw StoreFailure(StoreError.INVALID_URL))
    fun fingerprint(value: String?): String? = value?.trim()?.replace(":", "")?.lowercase()
        ?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
    internal fun publisher(advertised: String?, expected: String?): String? {
        val advertisedPin = fingerprint(advertised)
        demand(advertised.isNullOrBlank() || advertised == "NO_SIGNING_KEY" || advertised.startsWith("NOFINGERPRINT-") || advertisedPin != null, StoreError.MISSING_PUBLISHER)
        if (expected != null && advertisedPin != null) demand(expected == advertisedPin, StoreError.PUBLISHER_CHANGED)
        return expected ?: advertisedPin
    }
}

@Serializable
data class SavedStore(val indexUrl: String, val name: String, val publisherSha256: String, val enrollmentId: String) {
    init {
        require(indexUrl == StoreUrls.index(indexUrl))
        require(StoreUrls.fingerprint(publisherSha256) == publisherSha256)
        require(name.isNotBlank() && name.length <= 200)
        require(enrollmentId.isNotBlank())
    }
}
data class StorePreview(val indexUrl: String, val name: String, val publisherSha256: String) {
    fun enroll() = SavedStore(indexUrl, name, publisherSha256, UUID.randomUUID().toString())
}
@Serializable
data class StoreExtension(
    val packageName: String, val name: String, val versionCode: Long, val versionName: String,
    val apiLevel: Int, val apkUrl: String, val apkSha256: String? = null,
    val languages: List<String> = emptyList(), val isNsfw: Boolean = false, val isTorrent: Boolean = false,
)
data class CatalogSnapshot(val store: SavedStore, val extensions: List<StoreExtension>)
data class ExtensionSelection(val store: SavedStore, val extension: StoreExtension)

object StoreInstallPolicy {
    fun matches(selected: StoreExtension, ownPackage: String, artifact: ExtensionArtifact, api: Int, history: List<String>, pin: String): Boolean =
        !selected.isTorrent && artifact.packageName == selected.packageName && artifact.packageName != ownPackage &&
            !artifact.packageName.startsWith("com.dhiyugata.nimifusion") && artifact.versionCode == selected.versionCode &&
            api in com.dhiyugata.nimifusion.runtime.ExtensionMetadata.supportedApiLevels &&
            api == selected.apiLevel && artifact.signerSha256 in history && pin in history &&
            (selected.apkSha256 == null || selected.apkSha256 == artifact.apkSha256)
}
