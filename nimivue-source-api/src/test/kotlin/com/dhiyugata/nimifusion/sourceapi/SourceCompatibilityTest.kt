package com.dhiyugata.nimifusion.sourceapi

import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.model.*
import eu.kanade.tachiyomi.animesource.model.SerializableVideo.Companion.serialize
import eu.kanade.tachiyomi.animesource.model.SerializableVideo.Companion.toVideoList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Headers
import org.junit.Assert.*
import org.junit.Test
import rx.Observable

@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
class SourceCompatibilityTest {
    private class LegacyCatalogue : AnimeCatalogueSource {
        override val id = 14L
        override val name = "Fixture"
        override val lang = "en"
        override val supportsLatest = true
        override fun fetchPopularAnime(page: Int) = Observable.just(AnimesPage(listOf(SAnime.create().apply { title = "Page $page"; url = "/$page" }), false))
        override fun fetchLatestUpdates(page: Int) = fetchPopularAnime(page)
        override fun fetchSearchAnime(page: Int, query: String, filters: AnimeFilterList) = fetchPopularAnime(page)
        override suspend fun getAnimeDetails(anime: SAnime) = SAnime.create().apply { title = "Updated"; url = anime.url }
        override suspend fun getEpisodeList(anime: SAnime) = listOf(SEpisode.create().apply { name = "Episode"; url = "/episode" })
    }

    @Test fun legacyRxCatalogueBridgesToSuspendApi() = runBlocking {
        assertEquals("Page 2", LegacyCatalogue().getPopularAnime(2).animes.single().title)
    }

    @Test fun combinedUpdatePreservesUnrequestedValues() = runBlocking {
        val anime = SAnime.create().apply { title = "Existing"; url = "/anime" }
        val episodes = listOf(SEpisode.create())
        val update = LegacyCatalogue().getAnimeEpisodeUpdate(anime, episodes, false, false)
        assertSame(anime, update.anime)
        assertSame(episodes, update.episodes)
    }

    @Test fun combinedUpdateFetchesLegacyDetailsAndEpisodes() = runBlocking {
        val update = LegacyCatalogue().getAnimeEpisodeUpdate(SAnime.create().apply { url = "/anime" }, emptyList(), true, true)
        assertEquals("Updated", update.anime.title)
        assertEquals("Episode", update.episodes.single().name)
    }

    @Test fun absentHosterImplementationFailsWithoutRecursion() = runBlocking {
        try { LegacyCatalogue().getHosterList(SEpisode.create()); fail("Expected unsupported operation") }
        catch (_: UnsupportedOperationException) { }
    }

    @Test fun embeddedHosterVideosArePreserved() = runBlocking {
        val videos = listOf(Video(videoUrl = "https://media.invalid/video", memo = JsonObject(emptyMap())))
        val hoster = Hoster(videoList = videos, memo = JsonObject(emptyMap()))
        assertSame(videos, LegacyCatalogue().getVideoList(hoster))
    }

    @Test fun legacyVideoConstructorPreservesPageAndMediaUrls() {
        val video = Video("https://page.invalid/watch", "720p", "https://media.invalid/video", null as Headers?, emptyList(), emptyList())
        assertEquals("https://page.invalid/watch", video.url)
        assertEquals("https://media.invalid/video", video.videoUrl)
        assertEquals("720p", video.quality)
    }

    @Test fun api17SerializationRetainsPlaybackRequirements() {
        val video = Video(videoUrl = "https://media.invalid/video", videoTitle = "Fixture",
            headers = Headers.Builder().add("Referer", "https://page.invalid/").build(),
            subtitleTracks = listOf(Track("https://media.invalid/sub.vtt", "en")),
            audioTracks = listOf(Track("https://media.invalid/audio", "ja")),
            timestamps = listOf(TimeStamp(0.0, 12.0, "Intro", ChapterType.Opening)),
            mpvArgs = listOf("option" to "value"), internalData = "fixture", initialized = true,
            memo = JsonObject(mapOf("fixture" to JsonPrimitive(17))))
        val restored = listOf(video).serialize().toVideoList().single()
        assertEquals(video, restored)
    }

    @Test fun localServerRequirementsIncludeExternalTracks() {
        val video = Video(videoUrl = "https://media.invalid/video",
            subtitleTracks = listOf(Track("http://localhost:1/sub.vtt", "en")), memo = JsonObject(emptyMap()))
        assertTrue(video.usesHttpServer())
        assertEquals("http://localhost:8123/sub.vtt", video.copyHttpServer(8123).subtitleTracks.single().url)
        assertFalse(video.copyHttpServer(8123).usesHttpServer())
    }
}
