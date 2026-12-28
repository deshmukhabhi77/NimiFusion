package com.dhiyugata.nimifusion.runtime

import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import tachiyomi.core.common.util.lang.awaitSingle

/** Every operation must revalidate the installed APK and its exact approval. */
interface BrowserSourceAccess {
    suspend fun <T> use(key: SourceKey, operation: suspend (AnimeSource) -> T): T
}

@Serializable
data class AnimeEntry(
    val source: SourceDescriptor,
    val url: String,
    val title: String,
    val thumbnail: String? = null,
    val background: String? = null,
    val artist: String? = null,
    val author: String? = null,
    val status: Int = SAnime.UNKNOWN,
    val description: String? = null,
    val genre: String? = null,
    val updateStrategy: AnimeUpdateStrategy = AnimeUpdateStrategy.ALWAYS_UPDATE,
    val fetchType: FetchType = FetchType.Episodes,
    val seasonNumber: Double = -1.0,
    val initialized: Boolean = false,
    val memo: JsonObject = JsonObject(emptyMap()),
) {
    fun toSource(): SAnime = SAnime.create().also {
        it.url = url; it.title = title; it.thumbnail_url = thumbnail; it.background_url = background
        it.artist = artist; it.author = author; it.status = status; it.description = description
        it.genre = genre; it.update_strategy = updateStrategy; it.fetch_type = fetchType
        it.season_number = seasonNumber; it.initialized = initialized; it.memo = memo
    }
    companion object {
        fun from(source: SourceDescriptor, anime: SAnime, fallback: AnimeEntry? = null) = AnimeEntry(
            source, fallback?.url ?: anime.url.also { require(it.isNotBlank()) },
            runCatching { anime.title }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallback?.title.orEmpty(),
            anime.thumbnail_url ?: fallback?.thumbnail, anime.background_url ?: fallback?.background,
            anime.artist, anime.author, anime.status, anime.description, anime.genre, anime.update_strategy,
            anime.fetch_type, anime.season_number, anime.initialized, anime.memo,
        )
    }
}

data class EpisodeEntry(val source: SourceKey, val animeUrl: String, val episode: SEpisode)
data class BrowsePage(val entries: List<AnimeEntry>, val hasNext: Boolean, val page: Int)
data class BrowseDetails(val anime: AnimeEntry, val seasons: List<AnimeEntry>, val episodes: List<EpisodeEntry>)
enum class BrowseMode { POPULAR, LATEST, SEARCH }

/** No player, network client, library or download state is shared with Nimiflow here. */
class NimivueBrowser(private val access: BrowserSourceAccess) {
    suspend fun page(source: SourceDescriptor, mode: BrowseMode, page: Int = 1, query: String = ""): BrowsePage = request(source) { api ->
        require(page in 1..10000 && query.length <= 512)
        val result = when (mode) {
            BrowseMode.POPULAR -> api.getPopularAnime(page)
            BrowseMode.LATEST -> {
                require(api.supportsLatest) { "This source does not support latest updates" }
                api.getLatestUpdates(page)
            }
            BrowseMode.SEARCH -> api.getSearchAnime(page, query, api.getFilterList())
        }
        require(result.animes.size <= 500) { "Source returned too many titles" }
        BrowsePage(result.animes.map { AnimeEntry.from(source, it) }.distinctBy { it.url }, result.hasNextPage, page)
    }

    @Suppress("DEPRECATION")
    suspend fun details(entry: AnimeEntry): BrowseDetails = request(entry.source) { api ->
        val input = entry.toSource()
        if (entry.fetchType == FetchType.Seasons) {
            require(entry.source.apiLevel >= 16)
            val update = if (entry.source.apiLevel >= 17) api.getAnimeSeasonUpdate(input, emptyList(), true, true)
                else SAnimeSeasonUpdate(api.getAnimeDetails(input), api.getSeasonList(input))
            require(update.seasons.size <= 500)
            BrowseDetails(AnimeEntry.from(entry.source, update.anime, entry),
                update.seasons.map { AnimeEntry.from(entry.source, it) }.distinctBy { it.url }, emptyList())
        } else {
            val update = when {
                entry.source.apiLevel >= 17 -> api.getAnimeEpisodeUpdate(input, emptyList(), true, true)
                entry.source.apiLevel == 16 -> SAnimeEpisodeUpdate(api.getAnimeDetails(input), api.getEpisodeList(input))
                else -> SAnimeEpisodeUpdate(api.fetchAnimeDetails(input).awaitSingle(), api.fetchEpisodeList(input).awaitSingle())
            }
            require(update.episodes.size <= 10000) { "Source returned too many episodes" }
            BrowseDetails(AnimeEntry.from(entry.source, update.anime, entry), emptyList(),
                update.episodes.map {
                    require(it.url.isNotBlank())
                    EpisodeEntry(entry.source.key, entry.url, SEpisode.create().apply { copyFrom(it) })
                }.distinctBy { it.episode.url })
        }
    }

    private suspend fun <T> request(source: SourceDescriptor, block: suspend (AnimeSource) -> T): T = withContext(Dispatchers.IO) {
        require(source.apiLevel in ExtensionMetadata.supportedApiLevels)
        withTimeout(30_000) { access.use(source.key, block) }
    }
}
