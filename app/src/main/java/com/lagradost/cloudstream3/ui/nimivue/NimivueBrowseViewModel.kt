package com.lagradost.cloudstream3.ui.nimivue

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.dhiyugata.nimifusion.runtime.*
import com.dhiyugata.nimifusion.playback.*
import com.dhiyugata.nimifusion.stores.NimivueStores
import com.lagradost.cloudstream3.BuildConfig
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json

data class BrowseUiState(
    val sources: List<SourceDescriptor> = emptyList(),
    val source: SourceDescriptor? = null,
    val titles: List<AnimeEntry> = emptyList(),
    val details: BrowseDetails? = null,
    val opening: AnimeEntry? = null,
    val query: String = "",
    val activeQuery: String = "",
    val mode: BrowseMode = BrowseMode.POPULAR,
    val page: Int = 0,
    val hasNext: Boolean = false,
    val busy: Boolean = false,
    val error: Boolean = false,
    val unavailablePackages: Int = 0,
    val hosters: List<HosterChoice> = emptyList(),
    val videos: List<VideoChoice> = emptyList(),
    val prepared: PlaybackPlan? = null,
    val playbackProblem: PlaybackProblem? = null,
)

class NimivueBrowseViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val runtime = NimivueRuntime.create(app, BuildConfig.NIMIVUE_EXTENSIONS_ENABLED)
    private val browser = runtime?.let(::NimivueBrowser)
    private val playback = runtime?.let(::NimivuePlayback)
    private val stores = NimivueStores.get(app)
    private val mutable = MutableStateFlow(BrowseUiState(query = saved["query"] ?: ""))
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var generation = 0L
    private var retry: (() -> Unit)? = null
    private val parents = ArrayDeque<AnimeEntry>()

    init { if (runtime != null) refreshSources(restore = true) }

    private fun task(retryAction: () -> Unit, block: suspend () -> Unit) {
        job?.cancel()
        val request = ++generation
        retry = retryAction
        mutable.update { it.copy(busy = true, error = false, playbackProblem = null) }
        job = viewModelScope.launch {
            try { block(); ensureActive() }
            catch (cancel: CancellationException) {
                if (cancel is TimeoutCancellationException && generation == request) mutable.update { it.copy(error = true) }
                else throw cancel
            }
            catch (failure: Exception) { if (generation == request) mutable.update { it.copy(error = true, playbackProblem = (failure as? PlaybackFailure)?.problem) } }
            catch (_: LinkageError) { if (generation == request) mutable.update { it.copy(error = true) } }
            finally { if (generation == request) mutable.update { it.copy(busy = false) } }
        }
    }

    fun refreshSources(restore: Boolean = false) {
        if (runtime == null) return
        task({ refreshSources(restore) }) {
            val available = mutableListOf<SourceDescriptor>()
            var failed = 0
            for (packageName in stores.approvedPackages()) {
                when (val result = runtime.load(packageName)) {
                    is ExtensionLoadResult.Loaded -> available += result.sources
                    else -> failed++
                }
            }
            currentCoroutineContext().ensureActive()
            val sources = available.distinctBy { it.key }.sortedWith(compareBy({ it.lang }, { it.name }, { it.key.packageName }))
            val source = if (restore) saved.get<String>("source")?.let { runCatching { Json.decodeFromString<SourceDescriptor>(it) }.getOrNull() }
                ?.let { old -> sources.singleOrNull { it == old } } else null
            mutable.value = BrowseUiState(sources = sources, unavailablePackages = failed, query = saved["query"] ?: "")
            if (source != null) {
                val entry = saved.get<String>("entry")?.let { runCatching { Json.decodeFromString<AnimeEntry>(it) }.getOrNull() }?.takeIf { it.source == source }
                val mode = saved.get<String>("mode")?.let { runCatching { BrowseMode.valueOf(it) }.getOrNull() } ?: BrowseMode.POPULAR
                val query = saved.get<String>("activeQuery") ?: ""
                mutable.update { it.copy(source = source, mode = mode, activeQuery = query) }
                if (entry != null) openTitle(entry) else loadPage(mode, submittedQuery = query)
            } else { saved.remove<String>("source"); saved.remove<String>("entry") }
        }
    }

    fun openSource(source: SourceDescriptor) {
        if (source !in mutable.value.sources) return
        parents.clear()
        saved["source"] = Json.encodeToString(source)
        saved.remove<String>("entry")
        mutable.update { BrowseUiState(sources = it.sources, source = source, query = it.query, unavailablePackages = it.unavailablePackages) }
        loadPage(BrowseMode.POPULAR)
    }

    fun query(value: String) { saved["query"] = value.take(512); mutable.update { it.copy(query = value.take(512)) } }
    fun search() = loadPage(if (mutable.value.query.isBlank()) BrowseMode.POPULAR else BrowseMode.SEARCH)
    fun loadPage(mode: BrowseMode = mutable.value.mode, more: Boolean = false, submittedQuery: String? = null) {
        val snapshot = mutable.value
        val source = snapshot.source ?: return
        if (more && (snapshot.busy || !snapshot.hasNext || snapshot.page >= 10000)) return
        val page = if (more) snapshot.page + 1 else 1
        val query = submittedQuery ?: if (more) snapshot.activeQuery else snapshot.query
        saved["mode"] = mode.name
        saved["activeQuery"] = query
        if (!more) mutable.update { it.copy(titles = emptyList(), details = null, opening = null, mode = mode, activeQuery = query, page = 0, hasNext = false) }
        task({ loadPage(mode, more, query) }) {
            val result = checkNotNull(browser).page(source, mode, page, query)
            currentCoroutineContext().ensureActive()
            mutable.update { it.copy(titles = (if (more) it.titles + result.entries else result.entries).distinctBy { entry -> entry.url }.take(5000),
                page = page, hasNext = result.hasNext && result.entries.isNotEmpty() && page < 10000 && it.titles.size + result.entries.size < 5000) }
        }
    }

    fun openTitle(entry: AnimeEntry, season: Boolean = false) {
        if (entry.source != mutable.value.source) return
        if (season) {
            if (parents.size >= 16 || parents.any { it.url == entry.url } || entry.url == mutable.value.opening?.url) return
            mutable.value.opening?.let { parents.addLast(it) }
        }
        val encoded = Json.encodeToString(entry)
        // Keep saved state comfortably below Android's transaction limit. Do not serialize extension classes.
        if (encoded.length <= 48_000) saved["entry"] = encoded else saved.remove<String>("entry")
        mutable.update { it.copy(opening = entry, details = null) }
        task({ openTitle(entry) }) {
            val detail = checkNotNull(browser).details(entry)
            currentCoroutineContext().ensureActive()
            mutable.update { it.copy(details = detail) }
        }
    }

    fun retry() { retry?.invoke() }
    fun episode(entry: EpisodeEntry) {
        val source = mutable.value.source ?: return
        if (entry !in mutable.value.details?.episodes.orEmpty()) return
        mutable.update { it.copy(hosters = emptyList(), videos = emptyList(), prepared = null) }
        task({ episode(entry) }) {
            val hosts = checkNotNull(playback).hosters(source, entry)
            currentCoroutineContext().ensureActive()
            mutable.update { it.copy(hosters = hosts) }
        }
    }
    fun hoster(host: HosterChoice) {
        if (host !in mutable.value.hosters) return
        task({ hoster(host) }) {
            val videos = checkNotNull(playback).videos(host)
            currentCoroutineContext().ensureActive()
            mutable.update { it.copy(videos = videos) }
        }
    }
    fun video(video: VideoChoice) {
        if (video !in mutable.value.videos) return
        task({ video(video) }) {
            val plan = checkNotNull(playback).resolve(video)
            currentCoroutineContext().ensureActive()
            mutable.update { it.copy(prepared = plan) }
        }
    }
    fun cancelPlayback() {
        job?.cancel(); generation++
        mutable.update { it.copy(hosters = emptyList(), videos = emptyList(), prepared = null, busy = false, error = false, playbackProblem = null) }
    }
    fun player(plan: PlaybackPlan, audioIndex: Int): NimivuePlayerGenerator {
        require(plan === mutable.value.prepared)
        val title = mutable.value.details?.anime?.title ?: mutable.value.opening?.title.orEmpty()
        val generator = NimivuePlayerGenerator(checkNotNull(playback), plan, title, audioIndex)
        return generator
    }
    fun back(): Boolean {
        val snapshot = mutable.value
        if (snapshot.hosters.isNotEmpty() || snapshot.videos.isNotEmpty() || snapshot.prepared != null) { cancelPlayback(); return true }
        if (snapshot.source == null) return false
        job?.cancel(); generation++
        if (snapshot.opening != null) {
            if (parents.isNotEmpty()) openTitle(parents.removeLast())
            else {
                saved.remove<String>("entry")
                mutable.update { it.copy(opening = null, details = null, busy = false, error = false) }
                if (snapshot.page == 0) loadPage(snapshot.mode, submittedQuery = snapshot.activeQuery)
            }
        } else {
            saved.remove<String>("source"); saved.remove<String>("entry")
            mutable.update { BrowseUiState(sources = it.sources, query = it.query, unavailablePackages = it.unavailablePackages) }
        }
        return true
    }
}
