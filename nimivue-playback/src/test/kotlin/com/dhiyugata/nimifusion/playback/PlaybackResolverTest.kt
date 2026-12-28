package com.dhiyugata.nimifusion.playback

import com.dhiyugata.nimifusion.runtime.*
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.*
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import kotlinx.coroutines.*
import okhttp3.Headers
import org.junit.Assert.*
import org.junit.Test
import rx.Observable

@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
class PlaybackResolverTest {
    private val source = SourceDescriptor(SourceKey(packageName = "org.example.fixture", sourceId = 17), "Fixture", "en", 17)
    private val episode = EpisodeEntry(source.key, "/anime", SEpisode.create().apply { url = "/ep"; name = "Episode" })
    private var artifact = ExtensionArtifact(source.key.packageName, 1, "a".repeat(64), "b".repeat(64))
    private open class Fixture : AnimeHttpSource() {
        override val name = "Fixture"
        override val lang = "en"
        override val supportsLatest = false
        override val baseUrl = "https://fixture.invalid"
        override suspend fun getHosterList(episode: SEpisode) = listOf(Hoster(videoList = listOf(Video(videoUrl = "https://cdn.invalid/video.mp4", videoTitle = "720p"))))
    }
    private fun resolver(api: AnimeSource) = NimivuePlayback(object : BrowserSourceAccess {
        override suspend fun <T> use(key: SourceKey, operation: suspend (AnimeSource) -> T): T { assertEquals(source.key, key); return operation(api) }
    }, { artifact })
    private suspend fun choice(api: Fixture = Fixture(), level: Int = 17): Pair<NimivuePlayback, VideoChoice> {
        val r = resolver(api)
        return r to r.videos(r.hosters(source.copy(apiLevel = level), episode).single()).first()
    }
    private fun problem(expected: PlaybackProblem, block: suspend () -> Unit) = runBlocking {
        try { block(); fail("Expected $expected") } catch (failure: PlaybackFailure) { assertEquals(expected, failure.problem) }
    }
    @Test fun api14UsesLegacyVideosAndLazyUrlResolution() = runBlocking {
        val api = object : Fixture() {
            override fun fetchVideoList(episode: SEpisode) = Observable.just(listOf(Video(url = "/page", quality = "Legacy", videoUrl = null, subtitleTracks = emptyList())))
            override suspend fun getVideoUrl(video: Video) = "https://cdn.invalid/legacy.mp4"
        }
        val (r, c) = choice(api, 14)
        assertEquals("https://cdn.invalid/legacy.mp4", r.resolve(c).url)
    }
    @Test fun embeddedHosterVideosDoNotFetchHosterAgain() = runBlocking {
        val api = object : Fixture() { override suspend fun getVideoList(hoster: Hoster): List<Video> = error("Embedded list must be used") }
        val (r, c) = choice(api)
        assertEquals(StreamKind.VIDEO, r.resolve(c).kind)
    }
    @Test fun lazyHosterMustCallSourceEvenWithAnEmbeddedList() = runBlocking {
        val api = object : Fixture() {
            override suspend fun getHosterList(episode: SEpisode) = listOf(Hoster(videoList = listOf(Video()), lazy = true))
            override suspend fun getVideoList(hoster: Hoster) = listOf(Video(videoUrl = "https://cdn.invalid/fresh.m3u8"))
        }
        val (r, c) = choice(api, 16)
        assertEquals(StreamKind.HLS, r.resolve(c).kind)
    }
    @Test fun resolveVideoCanReplaceHeadersAndMetadata() = runBlocking {
        val api = object : Fixture() {
            override suspend fun resolveVideo(video: Video) = video.copy(videoUrl = "https://cdn.invalid/v.mpd?token=opaque", headers = Headers.headersOf("User-Agent", "Fixture", "Referer", "https://site.invalid"), resolution = 1080,
                subtitleTracks = listOf(Track("https://cdn.invalid/sub.vtt", "en")), audioTracks = listOf(Track("https://cdn.invalid/a.m4a", "ja")))
        }
        val (r, c) = choice(api)
        val p = r.resolve(c)
        assertEquals(StreamKind.DASH, p.kind); assertEquals(1080, p.resolution)
        assertEquals("Fixture", p.headers["User-Agent"]); assertEquals("en", p.subtitles.single().language); assertEquals("ja", p.audio.single().language)
        assertEquals(episode.animeUrl, p.session.episode.animeUrl)
    }
    @Test fun preferredVideosAreFirstWithoutDiscardingOtherQualities() = runBlocking {
        val api = object : Fixture() { override suspend fun getHosterList(episode: SEpisode) = listOf(Hoster(videoList = listOf(Video(videoTitle = "A"), Video(videoTitle = "B", preferred = true)))) }
        val r = resolver(api)
        assertEquals(listOf("B", "A"), r.videos(r.hosters(source, episode).single()).map { it.name })
    }
    @Test fun packageUpdateInvalidatesEarlierChoices() {
        problem(PlaybackProblem.ARTIFACT_CHANGED) { val (r,c) = choice(); artifact = artifact.copy(versionCode = 2); r.resolve(c) }
    }
    @Test fun packageUpdateDuringResolveRejectsReturnedUrl() {
        problem(PlaybackProblem.ARTIFACT_CHANGED) {
            val api = object : Fixture() { override suspend fun resolveVideo(video: Video): Video { artifact = artifact.copy(apkSha256 = "c".repeat(64)); return video } }
            val (r,c) = choice(api); r.resolve(c)
        }
    }
    @Test fun emptyHostersProduceTypedFailure() { problem(PlaybackProblem.NO_STREAMS) { resolver(object : Fixture() { override suspend fun getHosterList(episode: SEpisode) = emptyList<Hoster>() }).hosters(source, episode) } }
    @Test fun emptyVideosProduceTypedFailure() { problem(PlaybackProblem.NO_STREAMS) { choice(object : Fixture() { override suspend fun getHosterList(episode: SEpisode) = listOf(Hoster(videoList = emptyList())) }) } }
    @Test fun nullResolvedVideoProducesTypedFailure() { problem(PlaybackProblem.NO_STREAMS) { val (r,c) = choice(object : Fixture() { override suspend fun resolveVideo(video: Video): Video? = null }); r.resolve(c) } }
    @Test fun mpvAndFfmpegRequirementsAreNotSilentlyDropped() {
        for (unsupported in listOf(Video(mpvArgs = listOf("x" to "y")), Video(ffmpegStreamArgs = listOf("x" to "y")), Video(ffmpegVideoArgs = listOf("x" to "y"))))
            problem(PlaybackProblem.UNSUPPORTED_REQUIREMENTS) { val (r,c) = choice(object : Fixture() { override suspend fun resolveVideo(video: Video) = unsupported }); r.resolve(c) }
    }
    @Test fun sourceManagedLocalServerIsRejected() { problem(PlaybackProblem.UNSUPPORTED_REQUIREMENTS) { val (r,c) = choice(object : Fixture() { override suspend fun resolveVideo(video: Video) = video.copy(videoUrl = "http://localhost:1/video") }); r.resolve(c) } }
    @Test fun nonHttpAndCredentialUrlsAreRejected() {
        for (url in listOf("", "null", "file:///sdcard/video.mp4", "content://private/video", "https://user:pass@host.invalid/video", "https://host.invalid/video#fragment"))
            problem(PlaybackProblem.INVALID_STREAM) { val (r,c) = choice(object : Fixture() { override suspend fun resolveVideo(video: Video) = video.copy(videoUrl = url) }); r.resolve(c) }
    }
    @Test fun mediaKindsIgnoreSignedQueryAndCase() = runBlocking {
        for ((url,kind) in listOf("https://cdn.invalid/V.M3U8?x=1" to StreamKind.HLS, "https://cdn.invalid/v.MPD?x=1" to StreamKind.DASH)) {
            val (r,c) = choice(object : Fixture() { override suspend fun resolveVideo(video: Video) = video.copy(videoUrl = url) }); assertEquals(kind, r.resolve(c).kind)
        }
    }
    @Test fun episodeSourceMismatchIsRejected() = runBlocking {
        try { resolver(Fixture()).hosters(source.copy(key = source.key.copy(packageName = "org.other.fixture")), episode); fail() } catch (_: IllegalArgumentException) { }
    }
    @Test fun cancellingResolutionCancelsSourceWork() = runBlocking {
        val started = CompletableDeferred<Unit>(); val stopped = CompletableDeferred<Unit>()
        val (r,c) = choice(object : Fixture() { override suspend fun resolveVideo(video: Video): Video { started.complete(Unit); try { awaitCancellation() } finally { stopped.complete(Unit) } } })
        val job = launch { r.resolve(c) }; withTimeout(5000) { started.await() }; job.cancelAndJoin(); assertTrue(stopped.isCompleted)
    }
}
