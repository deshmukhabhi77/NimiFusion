package com.dhiyugata.nimifusion.runtime

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.*
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import rx.Observable
import java.util.concurrent.atomic.AtomicBoolean

@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
class NimivueBrowserTest {
    private val source = SourceDescriptor(SourceKey(packageName = "org.example.fixture", sourceId = 1), "Fixture", "en", 17)
    private fun anime(url: String = "/title") = SAnime.create().apply { this.url = url; title = "Same title" }
    private fun episode() = SEpisode.create().apply { url = "/ep1"; name = "Episode one"; memo = buildJsonObject { put("token", "opaque") } }
    private open class Fixture : AnimeHttpSource() {
        override val name = "Fixture"
        override val lang = "en"
        override val supportsLatest = false
        override val baseUrl = "https://example.invalid"
    }
    private fun browser(api: AnimeSource, seen: MutableList<SourceKey> = mutableListOf()) = NimivueBrowser(object : BrowserSourceAccess {
        override suspend fun <T> use(key: SourceKey, operation: suspend (AnimeSource) -> T): T { seen += key; return operation(api) }
    })

    @Test fun api14UsesRxDetailAndEpisodeMethods() = runBlocking {
        val api = object : Fixture() {
            override fun fetchAnimeDetails(anime: SAnime) = Observable.just(anime.apply { description = "Legacy" })
            override fun fetchEpisodeList(anime: SAnime) = Observable.just(listOf(episode()))
        }
        val details = browser(api).details(AnimeEntry.from(source.copy(apiLevel = 14), anime()))
        assertEquals("Legacy", details.anime.description)
        assertEquals(1, details.episodes.size)
    }
    @Test fun api16UsesSuspendDetailAndEpisodeMethods() = runBlocking {
        val api = object : Fixture() {
            override suspend fun getAnimeDetails(anime: SAnime) = anime.apply { description = "Suspend16" }
            override suspend fun getEpisodeList(anime: SAnime) = listOf(episode())
        }
        assertEquals("Suspend16", browser(api).details(AnimeEntry.from(source.copy(apiLevel = 16), anime())).anime.description)
    }
    @Test fun api17UsesCombinedUpdateAndKeepsOriginalUrl() = runBlocking {
        val api = object : Fixture() {
            override suspend fun getAnimeEpisodeUpdate(anime: SAnime, episodes: List<SEpisode>, fetchDetails: Boolean, fetchEpisodes: Boolean) =
                SAnimeEpisodeUpdate(SAnime.create().apply { title = "Updated"; memo = buildJsonObject { put("id", 42) } }, listOf(episode()))
        }
        val result = browser(api).details(AnimeEntry.from(source, anime()))
        assertEquals("/title", result.anime.url)
        assertEquals("Updated", result.anime.title)
        assertEquals(42, result.anime.memo["id"]!!.jsonPrimitive.int)
        assertEquals("opaque", result.episodes.single().episode.memo["token"]!!.jsonPrimitive.content)
        assertEquals(source.key, result.episodes.single().source)
        assertEquals("/title", result.episodes.single().animeUrl)
    }
    @Test fun seasonsUseCombinedUpdateAndRetainSourceIdentity() = runBlocking {
        val api = object : Fixture() {
            override suspend fun getAnimeSeasonUpdate(anime: SAnime, seasons: List<SAnime>, fetchDetails: Boolean, fetchSeasons: Boolean) =
                SAnimeSeasonUpdate(anime, listOf(anime("/season1"), anime("/season2")))
        }
        val result = browser(api).details(AnimeEntry.from(source, anime().apply { fetch_type = FetchType.Seasons }))
        assertEquals(2, result.seasons.size)
        assertTrue(result.seasons.all { it.source == source })
        assertTrue(result.episodes.isEmpty())
    }
    @Test fun api16SeasonsUseLegacySuspendMethod() = runBlocking {
        val api = object : Fixture() {
            override suspend fun getAnimeDetails(anime: SAnime) = anime
            override suspend fun getSeasonList(anime: SAnime) = listOf(anime("/season"))
        }
        assertEquals("/season", browser(api).details(AnimeEntry.from(source.copy(apiLevel = 16), anime().apply { fetch_type = FetchType.Seasons })).seasons.single().url)
    }
    @Test fun searchPassesPageQueryAndSourceFilters() = runBlocking {
        val expectedFilters = AnimeFilterList()
        val api = object : Fixture() {
            override fun getFilterList() = expectedFilters
            override suspend fun getSearchAnime(page: Int, query: String, filters: AnimeFilterList): AnimesPage {
                assertEquals(2, page); assertEquals("query", query); assertSame(expectedFilters, filters)
                return AnimesPage(listOf(anime()), true)
            }
        }
        val result = browser(api).page(source, BrowseMode.SEARCH, 2, "query")
        assertEquals(2, result.page); assertTrue(result.hasNext)
    }
    @Test fun duplicateUrlsAreRemovedButEqualTitlesAreKept() = runBlocking {
        val api = object : Fixture() { override suspend fun getPopularAnime(page: Int) = AnimesPage(listOf(anime("/1"), anime("/1"), anime("/2")), false) }
        assertEquals(listOf("/1", "/2"), browser(api).page(source, BrowseMode.POPULAR).entries.map { it.url })
    }
    @Test fun eachOperationUsesFullBackendPackageAndSourceKey() = runBlocking {
        val seen = mutableListOf<SourceKey>()
        val api = object : Fixture() { override suspend fun getPopularAnime(page: Int) = AnimesPage(emptyList(), false) }
        val browser = browser(api, seen)
        browser.page(source, BrowseMode.POPULAR)
        browser.page(source.copy(key = source.key.copy(packageName = "org.other.fixture")), BrowseMode.POPULAR)
        assertNotEquals(seen[0], seen[1]); assertEquals("nimivue", seen[0].backend)
    }
    @Test fun savedEntryRoundTripPreservesSourceAndMemo() {
        val original = AnimeEntry.from(source, anime().apply { memo = buildJsonObject { put("secret", "opaque") }; fetch_type = FetchType.Seasons })
        val decoded = Json.decodeFromString<AnimeEntry>(Json.encodeToString(original))
        assertEquals(original, decoded); assertEquals(original.memo, decoded.toSource().memo)
    }
    @Test fun unsupportedLatestDoesNotCallExtensionLatest() = runBlocking {
        try { browser(Fixture()).page(source, BrowseMode.LATEST); fail() } catch (_: IllegalArgumentException) { }
    }
    @Test fun oversizedPagesAndInvalidPageNumbersAreRejected() = runBlocking {
        val api = object : Fixture() { override suspend fun getPopularAnime(page: Int) = AnimesPage(List(501) { anime() }, true) }
        for (page in listOf(0, 1, 10001)) {
            try { browser(api).page(source, BrowseMode.POPULAR, page); fail() } catch (_: IllegalArgumentException) { }
        }
    }
    @Test fun cancellingLegacySearchUnsubscribesRxRequest() = runBlocking {
        val unsubscribed = AtomicBoolean(false)
        val started = CompletableDeferred<Unit>()
        val api = object : Fixture() {
            override fun fetchSearchAnime(page: Int, query: String, filters: AnimeFilterList): Observable<AnimesPage> =
                Observable.never<AnimesPage>().doOnSubscribe { started.complete(Unit) }.doOnUnsubscribe { unsubscribed.set(true) }
        }
        val job = launch { browser(api).page(source.copy(apiLevel = 14), BrowseMode.SEARCH, query = "pending") }
        withTimeout(5000) { started.await() }
        job.cancelAndJoin()
        assertTrue(unsubscribed.get())
    }
}
