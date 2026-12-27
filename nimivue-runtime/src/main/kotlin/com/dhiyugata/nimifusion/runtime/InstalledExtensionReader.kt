package com.dhiyugata.nimifusion.runtime

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.ensureActive
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

internal data class InstalledExtension(val candidate: ExtensionCandidate, val apkPath: String, val signingHistory: List<String>)

/** Reads only packages installed through Android; never accepts a downloaded path. */
internal class InstalledExtensionReader(private val context: Context) {
    @Suppress("DEPRECATION")
    suspend fun read(packageName: String): InstalledExtension {
        val flags = PackageManager.GET_CONFIGURATIONS or PackageManager.GET_META_DATA or
            if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val info = if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else context.packageManager.getPackageInfo(packageName, flags)
        require(info.packageName == packageName)
        require(info.reqFeatures.orEmpty().any { it.name == "tachiyomi.animeextension" })
        val app = requireNotNull(info.applicationInfo)
        require(app.splitSourceDirs.isNullOrEmpty()) { "Split extension packages are unsupported" }
        val metadata = requireNotNull(app.metaData)
        val api = requireNotNull(ExtensionMetadata.apiLevel(metadata.getInt("aniyomix.extensionLib"), info.versionName))
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            val signing = requireNotNull(info.signingInfo)
            require(!signing.hasMultipleSigners())
            signing.apkContentsSigners.toList()
        } else info.signatures.orEmpty().toList()
        val signer = signatures.single()
        val history = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.signingCertificateHistory?.toList().orEmpty() else signatures
        val file = File(requireNotNull(app.sourceDir))
        require(file.isFile && !file.canWrite()) { "An installed, read-only APK is required" }
        val size = file.length()
        require(size in 1..ExtensionMetadata.MAX_APK_BYTES)
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                coroutineContext.ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= ExtensionMetadata.MAX_APK_BYTES && total <= size)
                digest.update(buffer, 0, count)
            }
        }
        require(total == size && file.length() == size)
        fun ByteArray.hex() = joinToString("") { "%02x".format(it.toInt() and 0xff) }
        val artifact = ExtensionArtifact(packageName, PackageInfoCompat.getLongVersionCode(info),
            MessageDigest.getInstance("SHA-256").digest(signer.toByteArray()).hex(), digest.digest().hex())
        return InstalledExtension(
            ExtensionCandidate(artifact,
                metadata.getString("aniyomix.name") ?: context.packageManager.getApplicationLabel(app).toString(),
                api, ExtensionMetadata.entryPoints(packageName, metadata.getString("tachiyomi.animeextension.class")),
                metadata.getInt("aniyomix.contentWarning") > 0 || metadata.getInt("tachiyomi.animeextension.nsfw") == 1,
                metadata.getBoolean("aniyomix.torrent") || metadata.getInt("tachiyomi.animeextension.torrent") == 1),
            file.absolutePath, history.map { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).hex() },
        )
    }
}
