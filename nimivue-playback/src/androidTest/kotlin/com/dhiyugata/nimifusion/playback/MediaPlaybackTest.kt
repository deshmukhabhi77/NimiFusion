package com.dhiyugata.nimifusion.playback

import android.app.Application
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.video.PlaceholderSurface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dhiyugata.nimifusion.runtime.*
import eu.kanade.tachiyomi.network.AndroidCookieJar
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.runBlocking
import okhttp3.CookieJar
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@UnstableApi
@RunWith(AndroidJUnit4::class)
class MediaPlaybackTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val app get() = instrumentation.targetContext.applicationContext as Application
    private val requests = CopyOnWriteArrayList<Pair<String, Map<String, String>>>()
    private fun server(): NanoHTTPD = object : NanoHTTPD("127.0.0.1", 0) {
        override fun serve(session: IHTTPSession): Response {
            requests += session.uri to session.headers.toMap()
            if (session.headers["x-fixture"] != "nimifusion-test" || session.headers["user-agent"] != "FixtureUA" || session.headers["referer"] != "https://fixture.invalid/")
                return newFixedLengthResponse(Response.Status.FORBIDDEN, "text/plain", "Missing fixture headers")
            val path = session.uri.removePrefix("/")
            if (path.contains("..")) return newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "Invalid fixture")
            val bytes = try { instrumentation.context.assets.open("generated/$path").use { it.readBytes() } }
                catch (_: Exception) { return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Missing fixture") }
            val start = session.headers["range"]?.removePrefix("bytes=")?.substringBefore('-')?.toIntOrNull() ?: 0
            if (start !in bytes.indices) return newFixedLengthResponse(Response.Status.RANGE_NOT_SATISFIABLE, "text/plain", "Invalid range")
            val mime = when (path.substringAfterLast('.')) { "m3u8" -> "application/vnd.apple.mpegurl"; "mpd" -> "application/dash+xml"; "ts" -> "video/mp2t"; "vtt" -> "text/vtt"; "m4a" -> "audio/mp4"; else -> "video/mp4" }
            return newFixedLengthResponse(if (start > 0) Response.Status.PARTIAL_CONTENT else Response.Status.OK, mime, ByteArrayInputStream(bytes, start, bytes.size - start), (bytes.size - start).toLong()).apply {
                addHeader("Accept-Ranges", "bytes")
                if (start > 0) addHeader("Content-Range", "bytes $start-${bytes.lastIndex}/${bytes.size}")
            }
        }
    }.apply { start(NanoHTTPD.SOCKET_READ_TIMEOUT, false) }

    private fun exercise(level: Int) = runBlocking {
        instrumentation.uiAutomation.adoptShellPermissionIdentity("android.permission.QUERY_ALL_PACKAGES")
        val server = server()
        var transport: NimivueTransport? = null
        var player: ExoPlayer? = null
        var surface: PlaceholderSurface? = null
        try {
            val base = "http://127.0.0.1:${server.listeningPort}"
            app.getSharedPreferences("nimivue_fixture_playback", 0).edit().putString("base", base).commit()
            val runtime = NimivueRuntime.create(app, true)!!
            val pkg = "org.nimifusion.fixture.api$level"
            val reviews = ExtensionReviews(app)
            reviews.approve(reviews.inspect(pkg))
            val loaded = runtime.load(pkg) as ExtensionLoadResult.Loaded
            val source = loaded.sources.first()
            val browser = NimivueBrowser(runtime)
            val entry = browser.page(source, BrowseMode.POPULAR).entries.first()
            val episode = browser.details(entry).episodes.first()
            val playback = NimivuePlayback(runtime)
            val plan = playback.resolve(playback.videos(playback.hosters(source, episode).first()).first())
            val rendered = CountDownLatch(1)
            val error = AtomicReference<PlaybackException?>()
            instrumentation.runOnMainSync {
                val cookies = AndroidCookieJar()
                android.webkit.CookieManager.getInstance().setCookie(base, "fixture_cookie=present; Path=/")
                android.webkit.CookieManager.getInstance().flush()
                transport = NimivueTransport(plan, cookies)
                surface = PlaceholderSurface.newInstanceV17(app, false)
                player = ExoPlayer.Builder(app).build().apply {
                    setVideoSurface(surface)
                    addListener(object : Player.Listener {
                        override fun onRenderedFirstFrame() { rendered.countDown() }
                        override fun onPlayerError(failure: PlaybackException) { error.set(failure); rendered.countDown() }
                    })
                    val factory = DefaultMediaSourceFactory(transport!!.factory())
                    val item = MediaItem.Builder().setUri(plan.url).setMimeType(when (plan.kind) { StreamKind.HLS -> MimeTypes.APPLICATION_M3U8; StreamKind.DASH -> MimeTypes.APPLICATION_MPD; else -> MimeTypes.VIDEO_MP4 })
                    if (plan.subtitles.isNotEmpty()) item.setSubtitleConfigurations(plan.subtitles.map { MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(it.url)).setMimeType(MimeTypes.TEXT_VTT).setLanguage(it.language).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build() })
                    val main = factory.createMediaSource(item.build())
                    val audio = plan.audio.firstOrNull()?.let { factory.createMediaSource(MediaItem.Builder().setUri(it.url).setMimeType(MimeTypes.AUDIO_MP4).build()) }
                    setMediaSource(if (audio == null) main else MergingMediaSource(main, audio))
                    trackSelectionParameters = trackSelectionParameters.buildUpon().setPreferredTextLanguage("en").build()
                    prepare(); playWhenReady = true
                }
            }
            assertTrue("A decoded frame must render for API $level", rendered.await(30, TimeUnit.SECONDS))
            error.get()?.let { throw AssertionError("Media3 failed", it) }
            instrumentation.runOnMainSync {
                assertNotNull(player!!.videoFormat)
                assertEquals(128, player!!.videoFormat!!.width)
                player!!.seekTo(1200)
                assertTrue(player!!.currentPosition >= 1000)
                if (level == 14) assertTrue(player!!.currentTracks.groups.any { it.type == C.TRACK_TYPE_AUDIO })
            }
            assertTrue(requests.any { it.first.endsWith(when (level) { 14 -> ".mp4"; 16 -> ".ts"; else -> ".m4s" }) })
            assertTrue(requests.all { it.second["cookie"]?.contains("fixture_cookie=present") == true })
            if (level == 14) { assertTrue(requests.any { it.first == "/sub.vtt" }); assertTrue(requests.any { it.first == "/audio.m4a" }) }
            runtime.revoke(pkg)
            try { playback.verify(plan.session); fail("Revocation must block a subsequent playback start") } catch (_: IllegalStateException) { }
        } finally {
            instrumentation.runOnMainSync { player?.release(); surface?.release(); transport?.close() }
            server.stop()
            instrumentation.uiAutomation.dropShellPermissionIdentity()
        }
    }
    @Test fun api14Mp4WithSubtitlesAudioCookiesAndSeek() { exercise(14) }
    @Test fun api16HlsWithHeadersCookiesAndSeek() { exercise(16) }
    @Test fun api17DashWithHeadersCookiesAndSeek() { exercise(17) }
    @Test fun redirectedRequestsDoNotLeakExplicitCredentials() {
        val seen = AtomicReference<Map<String, String>>()
        val target = object : NanoHTTPD("127.0.0.1", 0) {
            override fun serve(session: IHTTPSession): Response { seen.set(session.headers.toMap()); return newFixedLengthResponse("ok") }
        }.apply { start(NanoHTTPD.SOCKET_READ_TIMEOUT, false) }
        val source = object : NanoHTTPD("127.0.0.1", 0) {
            override fun serve(session: IHTTPSession): Response = newFixedLengthResponse(Response.Status.REDIRECT, "text/plain", "redirect").apply { addHeader("Location", "http://127.0.0.1:${target.listeningPort}/target") }
        }.apply { start(NanoHTTPD.SOCKET_READ_TIMEOUT, false) }
        try {
            val descriptor = SourceDescriptor(SourceKey(packageName = "org.example.fixture", sourceId = 1), "Fixture", "en", 17)
            val episode = EpisodeEntry(descriptor.key, "/anime", eu.kanade.tachiyomi.animesource.model.SEpisode.create().apply { url = "/ep"; name = "Fixture" })
            val session = PlaybackSession(episode, descriptor, ExtensionArtifact(descriptor.key.packageName, 1, "a".repeat(64), "b".repeat(64)))
            val plan = NimivuePlayback.plan(session, eu.kanade.tachiyomi.animesource.model.Video(videoUrl = "http://127.0.0.1:${source.listeningPort}/start", headers = okhttp3.Headers.headersOf("Authorization", "Bearer private", "Cookie", "private=value", "User-Agent", "FixtureUA")))
            NimivueTransport(plan, CookieJar.NO_COOKIES).use { transport ->
                transport.client.newCall(Request.Builder().url(plan.url).build()).execute().use { assertEquals(200, it.code) }
            }
            assertNull(seen.get()["authorization"]); assertNull(seen.get()["cookie"]); assertEquals("FixtureUA", seen.get()["user-agent"])
        } finally { source.stop(); target.stop() }
    }
}
