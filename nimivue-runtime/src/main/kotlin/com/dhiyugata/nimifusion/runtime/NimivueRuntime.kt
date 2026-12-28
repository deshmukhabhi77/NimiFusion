package com.dhiyugata.nimifusion.runtime

import android.app.Application
import dev.mihon.injekt.patchInjekt
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.api.addSingletonFactory
import java.lang.reflect.InvocationTargetException

sealed interface ExtensionLoadResult {
    data class Loaded(val candidate: ExtensionCandidate, val sources: List<SourceDescriptor>) : ExtensionLoadResult
    data class ReviewRequired(val candidate: ExtensionCandidate) : ExtensionLoadResult
    data class Rejected(val reason: Reason) : ExtensionLoadResult
    enum class Reason { INVALID_PACKAGE, CONTENT_DISABLED, UNSUPPORTED_TORRENT, INCOMPATIBLE_SOURCE }
}

/** Installed-source runtime. The host controls preview activation; playback routing is separate. */
class NimivueRuntime private constructor(private val app: Application) : BrowserSourceAccess {
    private val reader = InstalledExtensionReader(app)
    private val approvals = ArtifactApprovalStore(app)
    private val mutex = Mutex()
    private val loaded = mutableMapOf<String, Pair<ExtensionCandidate, List<AnimeSource>>>()

    suspend fun inspect(packageName: String): ExtensionCandidate = withContext(Dispatchers.IO) {
        reader.read(packageName).candidate
    }

    /** Call only after the user reviews the displayed candidate; this method never downloads/installs. */
    suspend fun approveReviewedArtifact(candidate: ExtensionCandidate) = withContext(Dispatchers.IO) {
        mutex.withLock {
            require(reader.read(candidate.artifact.packageName).candidate == candidate) { "Artifact changed during review" }
            approvals.approve(candidate.artifact)
            loaded.remove(candidate.artifact.packageName)
        }
    }

    suspend fun revoke(packageName: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            approvals.revoke(packageName)
            loaded.remove(packageName)
            Unit
        }
    }

    suspend fun load(packageName: String, allowNsfw: Boolean = false): ExtensionLoadResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            // Discard stale instances before every attempt, including rejected package updates.
            loaded.remove(packageName)
            val installed = try { reader.read(packageName) } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                return@withLock ExtensionLoadResult.Rejected(ExtensionLoadResult.Reason.INVALID_PACKAGE)
            }
            val candidate = installed.candidate
            if (candidate.isTorrent) return@withLock ExtensionLoadResult.Rejected(ExtensionLoadResult.Reason.UNSUPPORTED_TORRENT)
            if (candidate.isNsfw && !allowNsfw) return@withLock ExtensionLoadResult.Rejected(ExtensionLoadResult.Reason.CONTENT_DISABLED)
            if (!approvals.isApproved(candidate.artifact)) return@withLock ExtensionLoadResult.ReviewRequired(candidate)
            val sources = try {
                val loader = ExtensionClassLoader(installed.apkPath, app.classLoader)
                SourceInstantiator.instantiate(candidate.entryPoints, loader)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: InvocationTargetException) {
                (failure.cause as? CancellationException)?.let { throw it }
                return@withLock ExtensionLoadResult.Rejected(ExtensionLoadResult.Reason.INCOMPATIBLE_SOURCE)
            } catch (_: LinkageError) {
                return@withLock ExtensionLoadResult.Rejected(ExtensionLoadResult.Reason.INCOMPATIBLE_SOURCE)
            } catch (_: Exception) {
                return@withLock ExtensionLoadResult.Rejected(ExtensionLoadResult.Reason.INCOMPATIBLE_SOURCE)
            }
            val descriptors = try {
                // Re-check package identity after constructors/factories, before publishing instances.
                if (reader.read(packageName).candidate != candidate) {
                    return@withLock ExtensionLoadResult.Rejected(ExtensionLoadResult.Reason.INVALID_PACKAGE)
                }
                sources.map { source ->
                    SourceDescriptor(SourceKey(packageName = packageName, sourceId = source.id), source.name, source.lang, candidate.apiLevel, source.supportsLatest)
                }
            } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) {
                return@withLock ExtensionLoadResult.Rejected(ExtensionLoadResult.Reason.INCOMPATIBLE_SOURCE)
            }
            loaded[packageName] = candidate to sources
            ExtensionLoadResult.Loaded(candidate, descriptors)
        }
    }

    /** Revalidate installed identity and approval before and after a browsing operation. */
    suspend fun <T> withSource(key: SourceKey, operation: suspend (AnimeSource) -> T): T = withContext(Dispatchers.IO) {
        require(key.backend == "nimivue")
        val (candidate, source) = mutex.withLock {
            val (candidate, sources) = checkNotNull(loaded[key.packageName]) { "Extension is not loaded" }
            val installed = try { reader.read(key.packageName).candidate } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                loaded.remove(key.packageName)
                throw failure
            }
            if (installed != candidate || !approvals.isApproved(candidate.artifact)) {
                loaded.remove(key.packageName)
                error("Extension changed; review and reload are required")
            }
            candidate to sources.single { it.id == key.sourceId }
        }
        val result = operation(source)
        mutex.withLock {
            val installed = reader.read(key.packageName).candidate
            if (installed != candidate || !approvals.isApproved(candidate.artifact)) {
                loaded.remove(key.packageName)
                error("Extension changed during request; review and reload are required")
            }
        }
        result
    }

    override suspend fun <T> use(key: SourceKey, operation: suspend (AnimeSource) -> T): T = withSource(key, operation)

    /** Snapshot identity only after the loaded source and its approval have been validated. */
    suspend fun approvedArtifact(key: SourceKey): ExtensionArtifact = withSource(key) { inspect(key.packageName).artifact }

    companion object {
        @Volatile private var instance: NimivueRuntime? = null

        /** A false host feature flag returns before touching preferences, WebView, networking or DI. */
        fun create(app: Application, enabled: Boolean): NimivueRuntime? {
            if (!enabled) return null
            return instance ?: synchronized(this) {
                instance ?: run {
                    patchInjekt()
                    Injekt.addSingleton<Application>(SourceApplication(app))
                    Injekt.addSingletonFactory<NetworkHelper> { NetworkHelper(app) }
                    Injekt.addSingleton(Json { ignoreUnknownKeys = true; explicitNulls = false })
                    NimivueRuntime(app).also { instance = it }
                }
            }
        }
    }
}

/** Preserve extension preference-key ABI while storing its values under a backend prefix. */
private class SourceApplication(private val host: Application) : Application() {
    init { attachBaseContext(host) }
    override fun getSharedPreferences(name: String, mode: Int): android.content.SharedPreferences =
        host.getSharedPreferences("nimivue_$name", mode)
}
