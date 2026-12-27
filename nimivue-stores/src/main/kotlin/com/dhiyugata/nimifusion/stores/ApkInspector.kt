package com.dhiyugata.nimifusion.stores

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.dhiyugata.nimifusion.runtime.ExtensionArtifact
import com.dhiyugata.nimifusion.runtime.ExtensionMetadata
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.security.MessageDigest

data class ApkReview(val artifact: ExtensionArtifact, val apiLevel: Int, val signingHistory: List<String>,
    val versionName: String, val permissions: List<String>, val isTorrent: Boolean)
fun interface ApkInspector { suspend fun inspect(file: File): ApkReview }

internal suspend fun fileDigest(file: File): String {
    demand(file.isFile && file.length() in 1..ExtensionMetadata.MAX_APK_BYTES, StoreError.INVALID_APK)
    val size = file.length(); var read = 0L
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            read += count
            demand(read <= size && read <= ExtensionMetadata.MAX_APK_BYTES, StoreError.INVALID_APK)
            digest.update(buffer, 0, count)
        }
    }
    demand(read == size && file.length() == size, StoreError.INVALID_APK)
    return digest.digest().hex()
}
internal fun ByteArray.hex() = joinToString("") { "%02x".format(it.toInt() and 0xff) }

/** Metadata-only parse; Android's installer subsequently verifies the APK. This never loads its code. */
class AndroidApkInspector(private val context: Context) : ApkInspector {
    @Suppress("DEPRECATION")
    override suspend fun inspect(file: File): ApkReview {
        val flags = PackageManager.GET_META_DATA or PackageManager.GET_CONFIGURATIONS or PackageManager.GET_PERMISSIONS or
            if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val info = context.packageManager.getPackageArchiveInfo(file.absolutePath, flags) ?: throw StoreFailure(StoreError.INVALID_APK)
        val app = info.applicationInfo ?: throw StoreFailure(StoreError.INVALID_APK)
        demand(app.splitSourceDirs.isNullOrEmpty() && info.reqFeatures.orEmpty().any { it.name == "tachiyomi.animeextension" }, StoreError.INVALID_APK)
        val metadata = app.metaData ?: throw StoreFailure(StoreError.INVALID_APK)
        val api = ExtensionMetadata.apiLevel(metadata.getInt("aniyomix.extensionLib"), info.versionName) ?: throw StoreFailure(StoreError.INVALID_APK)
        ExtensionMetadata.entryPoints(info.packageName, metadata.getString("tachiyomi.animeextension.class"))
        val current = if (Build.VERSION.SDK_INT >= 28) {
            val signing = info.signingInfo ?: throw StoreFailure(StoreError.INVALID_APK)
            demand(!signing.hasMultipleSigners(), StoreError.INVALID_APK)
            signing.apkContentsSigners.toList()
        } else info.signatures.orEmpty().toList()
        demand(current.size == 1, StoreError.INVALID_APK)
        val history = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.signingCertificateHistory?.toList().orEmpty().ifEmpty { current } else current
        fun hash(signature: android.content.pm.Signature) = MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).hex()
        val artifact = ExtensionArtifact(info.packageName, PackageInfoCompat.getLongVersionCode(info), hash(current.single()), fileDigest(file))
        return ApkReview(artifact, api, history.map(::hash), info.versionName.orEmpty(), info.requestedPermissions.orEmpty().toList(),
            metadata.getBoolean("aniyomix.torrent") || metadata.getInt("tachiyomi.animeextension.torrent") == 1)
    }
}
