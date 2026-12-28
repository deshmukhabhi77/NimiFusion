package org.nimifusion.fixture

import android.app.Application
import eu.kanade.tachiyomi.animesource.AnimeSourceFactory
import eu.kanade.tachiyomi.animesource.model.*
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import rx.Observable
import okhttp3.Headers
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Entirely local test data. No permissions, URLs to real services, media, or network requests. */
class FixtureFactory : AnimeSourceFactory {
    init {
        val prefs = Injekt.get<Application>().getSharedPreferences("fixture_runtime_test", 0)
        val key = BuildConfig.APPLICATION_ID
        check(prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).commit())
    }
    override fun createSources() = listOf(create(BuildConfig.EXTENSION_API.toLong()), create(BuildConfig.EXTENSION_API + 100L))
    private fun create(id: Long) = when (BuildConfig.EXTENSION_API) {
        14 -> Legacy14(id)
        16 -> Legacy16(id)
        else -> Modern17(id)
    }
}

private fun title(value: String = "Fixture title") = SAnime.create().apply { url = "/fixture"; title = value }
private fun fixtureEpisodes() = listOf(SEpisode.create().apply { url = "/fixture/episode1"; name = "Fixture episode" })
private fun mediaBase(): String = Injekt.get<Application>().getSharedPreferences("fixture_playback", 0)
    .getString("base", "https://fixture.invalid")!!
private fun mediaHeaders() = Headers.headersOf("X-Fixture", "nimifusion-test", "User-Agent", "FixtureUA", "Referer", "https://fixture.invalid/")
@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
open class Legacy14(override val id: Long) : AnimeHttpSource() {
    override val name = "Fixture $id"
    override val lang = "en"
    override val supportsLatest = true
    override val baseUrl = "https://fixture.invalid"
    override fun fetchPopularAnime(page: Int) = Observable.just(AnimesPage(listOf(title("Popular $page")), page == 1))
    override fun fetchLatestUpdates(page: Int) = Observable.just(AnimesPage(listOf(title("Latest")), false))
    override fun fetchSearchAnime(page: Int, query: String, filters: AnimeFilterList) = Observable.just(AnimesPage(listOf(title(query)), false))
    override fun fetchAnimeDetails(anime: SAnime) = Observable.just(anime.apply { description = "Details14" })
    override fun fetchEpisodeList(anime: SAnime) = Observable.just(fixtureEpisodes())
    override fun fetchVideoList(episode: SEpisode) = Observable.just(listOf(Video("/fixture/page", "Fixture MP4", null, mediaHeaders(),
        subtitleTracks = listOf(Track("${mediaBase()}/sub.vtt", "en")), audioTracks = listOf(Track("${mediaBase()}/audio.m4a", "en")))))
    override suspend fun getVideoUrl(video: Video) = "${mediaBase()}/fixture.mp4"
}
@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
open class Legacy16(id: Long) : Legacy14(id) {
    override suspend fun getAnimeDetails(anime: SAnime) = anime.apply { description = "Details16" }
    override suspend fun getEpisodeList(anime: SAnime) = fixtureEpisodes()
    override suspend fun getHosterList(episode: SEpisode) = listOf(Hoster(hosterName = "Fixture server", internalData = "opaque", lazy = true))
    override suspend fun getVideoList(hoster: Hoster) = listOf(Video(videoTitle = "Fixture stream", headers = mediaHeaders()))
    override suspend fun resolveVideo(video: Video) = video.copy(videoUrl = "${mediaBase()}/fixture.m3u8", initialized = true)
}
class Modern17(id: Long) : Legacy16(id) {
    override suspend fun resolveVideo(video: Video) = video.copy(videoUrl = "${mediaBase()}/fixture.mpd", initialized = true)
    override suspend fun getAnimeEpisodeUpdate(anime: SAnime, episodes: List<SEpisode>, fetchDetails: Boolean, fetchEpisodes: Boolean) =
        SAnimeEpisodeUpdate(anime.apply { description = "Details17" }, fixtureEpisodes())
}
