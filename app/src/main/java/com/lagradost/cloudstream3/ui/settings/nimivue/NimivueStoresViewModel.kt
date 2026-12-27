package com.lagradost.cloudstream3.ui.settings.nimivue

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dhiyugata.nimifusion.stores.*
import com.lagradost.cloudstream3.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class StoreUiState(
    val stores: List<SavedStore> = emptyList(), val catalog: CatalogSnapshot? = null,
    val busy: Boolean = false, val error: Int? = null, val message: Int? = null,
    val preview: StorePreview? = null, val prepared: PreparedExtension? = null,
    val installedReview: InstalledStoreReview? = null, val bytes: Long = 0, val total: Long? = null,
    val launchIntent: Intent? = null,
)

class NimivueStoresViewModel(application: Application) : AndroidViewModel(application) {
    private val manager = NimivueStores.get(application)
    private val mutable = MutableStateFlow(StoreUiState())
    val state = mutable.asStateFlow()
    private var operation: Job? = null
    private var openingSettings = false

    init { action { val stores = manager.stores(); mutable.update { it.copy(stores = stores) } } }

    private fun action(block: suspend () -> Unit) {
        if (operation?.isActive == true) return
        operation = viewModelScope.launch {
            mutable.update { it.copy(busy = true, error = null, message = null, bytes = 0, total = null) }
            try { block() }
            catch (cancel: CancellationException) { throw cancel }
            catch (failure: StoreFailure) { mutable.update { it.copy(error = failure.code.stringResource) } }
            catch (_: java.io.IOException) { mutable.update { it.copy(error = R.string.nimivue_error_network) } }
            catch (_: kotlinx.serialization.SerializationException) { mutable.update { it.copy(error = R.string.nimivue_error_index) } }
            catch (_: android.content.pm.PackageManager.NameNotFoundException) { mutable.update { it.copy(error = R.string.nimivue_error_installed) } }
            catch (_: Exception) { mutable.update { it.copy(error = R.string.nimivue_error_operation) } }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }
    fun preview(url: String, pin: String) = action {
        val preview = manager.preview(url, pin.ifBlank { null }); mutable.update { it.copy(preview = preview) }
    }
    fun dismissPreview() { mutable.update { it.copy(preview = null) } }
    fun add() {
        val preview = state.value.preview ?: return
        action {
            manager.add(preview)
            val stores = manager.stores()
            mutable.update { it.copy(preview = null, stores = stores, message = R.string.nimivue_store_added) }
        }
    }
    fun open(store: SavedStore) = action {
        val catalog = manager.catalog(store); mutable.update { it.copy(catalog = catalog) }
    }
    fun back(): Boolean {
        if (state.value.catalog == null) return false
        operation?.cancel()
        mutable.update { it.copy(catalog = null, error = null, message = null) }
        return true
    }
    fun remove(store: SavedStore) = action {
        manager.remove(store)
        val stores = manager.stores()
        mutable.update { it.copy(stores = stores, catalog = null, message = R.string.nimivue_store_removed) }
    }
    fun stage(extension: StoreExtension) {
        val store = state.value.catalog?.store ?: return
        action {
            val prepared = manager.stage(ExtensionSelection(store, extension)) { bytes, total -> mutable.update { it.copy(bytes = bytes, total = total) } }
            mutable.update { it.copy(prepared = prepared) }
        }
    }
    fun discard() {
        state.value.prepared?.let { runCatching { manager.discard(it) } }
        mutable.update { it.copy(prepared = null) }
    }
    fun install() {
        val prepared = state.value.prepared ?: return
        action {
            val app = getApplication<Application>()
            if (Build.VERSION.SDK_INT >= 26 && !app.packageManager.canRequestPackageInstalls()) {
                openingSettings = true
                mutable.update { it.copy(launchIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))) }
            } else {
                openingSettings = false
                val intent = manager.installerIntent(prepared)
                mutable.update { it.copy(launchIntent = intent) }
            }
        }
    }
    fun consumeLaunch() { mutable.update { it.copy(launchIntent = null) } }
    fun launchFailed() { mutable.update { it.copy(error = R.string.nimivue_error_installer) } }
    fun installerReturned() {
        if (openingSettings) { mutable.update { it.copy(message = R.string.nimivue_install_permission_return) }; return }
        val prepared = state.value.prepared ?: return
        action {
            val reviewed = manager.installedReview(prepared.selection, prepared.review.artifact.apkSha256)
            manager.discard(prepared)
            mutable.update { it.copy(prepared = null, installedReview = reviewed) }
        }
    }
    fun reviewInstalled(extension: StoreExtension) {
        val store = state.value.catalog?.store ?: return
        action {
            val review = manager.installedReview(ExtensionSelection(store, extension))
            mutable.update { it.copy(installedReview = review) }
        }
    }
    fun dismissInstalled() { mutable.update { it.copy(installedReview = null) } }
    fun approve() {
        val review = state.value.installedReview ?: return
        action {
            manager.approve(review)
            mutable.update { it.copy(installedReview = null, message = R.string.nimivue_trust_saved) }
        }
    }
    fun revoke() {
        val review = state.value.installedReview ?: return
        action {
            manager.revoke(review.installed.candidate.artifact.packageName)
            mutable.update { it.copy(installedReview = null, message = R.string.nimivue_trust_revoked) }
        }
    }
    fun cancel() { operation?.cancel() }
    override fun onCleared() { discard(); super.onCleared() }
}

private val StoreError.stringResource: Int get() = when (this) {
    StoreError.INVALID_URL -> R.string.nimivue_error_url
    StoreError.INVALID_INDEX -> R.string.nimivue_error_index
    StoreError.TOO_LARGE -> R.string.nimivue_error_size
    StoreError.NETWORK -> R.string.nimivue_error_network
    StoreError.PUBLISHER_CHANGED -> R.string.nimivue_error_publisher
    StoreError.MISSING_PUBLISHER -> R.string.nimivue_error_fingerprint
    StoreError.STORE_REMOVED, StoreError.STALE_SELECTION -> R.string.nimivue_error_stale
    StoreError.INVALID_APK -> R.string.nimivue_error_apk
    StoreError.NO_INSTALLER -> R.string.nimivue_error_installer
}
