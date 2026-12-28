package com.dhiyugata.nimifusion.stores

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import com.dhiyugata.nimifusion.runtime.ExtensionReviews
import com.dhiyugata.nimifusion.runtime.InstalledExtensionReview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class InstalledStoreReview(val selection: ExtensionSelection, val installed: InstalledExtensionReview, val expectedApk: String? = null)

class NimivueStores private constructor(private val context: Context) {
    val registry = StoreRegistry.android(context)
    private val http = HttpsStoreHttp()
    private val client = StoreCatalogClient(http)
    private val reviews = ExtensionReviews(context)
    private val stager = ArtifactStager(File(context.cacheDir, "nimivue-install"), http, AndroidApkInspector(context), registry, context.packageName)
    private val bindings = context.getSharedPreferences("nimivue_store_reviews_v1", Context.MODE_PRIVATE)
    private val mutations = Mutex()

    suspend fun stores() = withContext(Dispatchers.IO) { stager.cleanupExpired(); registry.stores() }
    suspend fun preview(url: String, pin: String?) = client.preview(url, pin)
    suspend fun add(preview: StorePreview) = withContext(Dispatchers.IO) { mutations.withLock { registry.add(preview) } }
    suspend fun remove(store: SavedStore) = withContext(Dispatchers.IO) {
        mutations.withLock {
            registry.requireCurrent(store)
            bindings.getStringSet(store.enrollmentId, emptySet()).orEmpty().forEach { reviews.revoke(it) }
            registry.remove(store)
            check(bindings.edit().remove(store.enrollmentId).commit())
        }
    }
    suspend fun catalog(store: SavedStore): CatalogSnapshot = withContext(Dispatchers.IO) {
        registry.requireCurrent(store)
        client.catalog(store).also { registry.requireCurrent(store) }
    }
    private suspend fun current(selection: ExtensionSelection) = withContext(Dispatchers.IO) {
        registry.requireCurrent(selection.store)
        client.verifyPublisher(selection.store)
        registry.requireCurrent(selection.store)
    }
    suspend fun stage(selection: ExtensionSelection, progress: (Long, Long?) -> Unit): PreparedExtension {
        current(selection)
        return stager.stage(selection, progress)
    }
    suspend fun installedReview(selection: ExtensionSelection, expectedApk: String? = null): InstalledStoreReview {
        current(selection)
        val installed = reviews.inspect(selection.extension.packageName)
        demand(!installed.candidate.isTorrent && installed.candidate.artifact.signerSha256 in installed.signingHistory && selection.store.publisherSha256 in installed.signingHistory &&
            installed.candidate.artifact.packageName == selection.extension.packageName &&
            (expectedApk == null || installed.candidate.artifact.apkSha256 == expectedApk), StoreError.INVALID_APK)
        return InstalledStoreReview(selection, installed, expectedApk)
    }
    suspend fun approve(review: InstalledStoreReview) = withContext(Dispatchers.IO) {
        mutations.withLock {
            demand(installedReview(review.selection, review.expectedApk) == review, StoreError.STALE_SELECTION)
            // Bind before approving; a crash may leave an extra revocation record, never an untracked approval.
            val packages = bindings.getStringSet(review.selection.store.enrollmentId, emptySet()).orEmpty() + review.installed.candidate.artifact.packageName
            check(bindings.edit().putStringSet(review.selection.store.enrollmentId, packages).commit())
            reviews.approve(review.installed)
        }
    }
    suspend fun revoke(packageName: String) = reviews.revoke(packageName)

    /** Metadata only: discovering approved packages never initializes extension code or contacts stores. */
    suspend fun approvedPackages(): List<String> = withContext(Dispatchers.IO) {
        mutations.withLock {
            registry.stores().flatMap { store ->
                bindings.getStringSet(store.enrollmentId, emptySet()).orEmpty().mapNotNull { packageName ->
                    try {
                        val review = reviews.inspect(packageName)
                        packageName.takeIf { store.publisherSha256 in review.signingHistory && reviews.isApproved(review.candidate.artifact) }
                    } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                    catch (_: Exception) { null }
                }
            }.distinct().sorted()
        }
    }
    fun discard(prepared: PreparedExtension) = stager.discard(prepared)

    /** Returns a foreground, user-confirmed platform installer intent. Success is verified separately from installed bytes. */
    @Suppress("DEPRECATION")
    suspend fun installerIntent(prepared: PreparedExtension): Intent = withContext(Dispatchers.IO) {
        current(prepared.selection)
        stager.validate(prepared)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", prepared.file)
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = ClipData.newRawUri("Extension APK", uri)
        val system = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).firstOrNull {
            it.activityInfo.applicationInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        } ?: throw StoreFailure(StoreError.NO_INSTALLER)
        intent.component = ComponentName(system.activityInfo.packageName, system.activityInfo.name)
        intent
    }
    companion object {
        @Volatile private var instance: NimivueStores? = null
        fun get(context: Context): NimivueStores = instance ?: synchronized(this) {
            instance ?: NimivueStores(context.applicationContext).also { instance = it }
        }
    }
}
