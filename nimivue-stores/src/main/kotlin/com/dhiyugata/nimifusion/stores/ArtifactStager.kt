package com.dhiyugata.nimifusion.stores

import com.dhiyugata.nimifusion.runtime.ExtensionMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class PreparedExtension(val selection: ExtensionSelection, val review: ApkReview, val file: File)

/** Owns only a private staging directory. No path in it is ever passed to an extension class loader. */
class ArtifactStager(private val root: File, private val http: StoreHttp, private val inspector: ApkInspector,
    private val registry: StoreRegistry, private val ownPackage: String) {
    suspend fun stage(selection: ExtensionSelection, progress: (Long, Long?) -> Unit = { _, _ -> }): PreparedExtension = withContext(Dispatchers.IO) {
        registry.requireCurrent(selection.store)
        demand(selection.extension.apiLevel in ExtensionMetadata.supportedApiLevels && !selection.extension.isTorrent, StoreError.INVALID_APK)
        check(root.isDirectory || root.mkdirs())
        val partial = File.createTempFile("review-", ".part", root)
        val ready = File(root, partial.name.removeSuffix(".part") + ".apk")
        var keep = false
        try {
            partial.outputStream().use { output ->
                val result = http.transfer(StoreUrls.secure(selection.extension.apkUrl), ExtensionMetadata.MAX_APK_BYTES, output, progress)
                output.fd.sync()
                demand(result.size == partial.length(), StoreError.INVALID_APK)
            }
            check(partial.setReadOnly())
            val review = inspector.inspect(partial)
            demand(review.artifact.apkSha256 == fileDigest(partial) && review.versionName == selection.extension.versionName && !review.isTorrent &&
                StoreInstallPolicy.matches(selection.extension, ownPackage, review.artifact, review.apiLevel, review.signingHistory, selection.store.publisherSha256), StoreError.INVALID_APK)
            registry.requireCurrent(selection.store)
            check(partial.renameTo(ready))
            keep = true
            PreparedExtension(selection, review, ready)
        } finally {
            partial.setWritable(true); partial.delete()
            if (!keep) { ready.setWritable(true); ready.delete() }
        }
    }
    suspend fun validate(prepared: PreparedExtension) = withContext(Dispatchers.IO) {
        registry.requireCurrent(prepared.selection.store)
        requireOwned(prepared.file)
        demand(!prepared.file.canWrite(), StoreError.INVALID_APK)
        val actual = inspector.inspect(prepared.file)
        demand(!actual.isTorrent && actual.versionName == prepared.selection.extension.versionName &&
            actual == prepared.review && actual.artifact.apkSha256 == fileDigest(prepared.file), StoreError.INVALID_APK)
        demand(StoreInstallPolicy.matches(prepared.selection.extension, ownPackage, actual.artifact, actual.apiLevel,
            actual.signingHistory, prepared.selection.store.publisherSha256), StoreError.INVALID_APK)
    }
    fun discard(prepared: PreparedExtension) {
        requireOwned(prepared.file)
        prepared.file.setWritable(true); prepared.file.delete()
    }
    fun cleanupExpired(now: Long = System.currentTimeMillis()) {
        root.listFiles().orEmpty().filter { it.isFile && it.name.startsWith("review-") &&
            it.extension in setOf("apk", "part") && now - it.lastModified() > 24 * 60 * 60 * 1000L &&
            it.canonicalFile.parentFile == root.canonicalFile }.forEach { it.setWritable(true); it.delete() }
    }
    private fun requireOwned(file: File) {
        demand(file.canonicalFile.parentFile == root.canonicalFile && file.name.startsWith("review-") && file.extension == "apk", StoreError.INVALID_APK)
    }
}
