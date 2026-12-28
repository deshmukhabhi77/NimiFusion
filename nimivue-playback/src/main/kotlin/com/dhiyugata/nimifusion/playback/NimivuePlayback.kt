package com.dhiyugata.nimifusion.playback

import com.dhiyugata.nimifusion.runtime.*
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.*
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import tachiyomi.core.common.util.lang.awaitSingle
import java.util.UUID

enum class PlaybackProblem { NO_STREAMS, UNSUPPORTED_REQUIREMENTS, INVALID_STREAM, ARTIFACT_CHANGED }
class PlaybackFailure(val problem: PlaybackProblem) : IllegalStateException(problem.name)
enum class StreamKind { VIDEO, HLS, DASH }
data class PlaybackTrack(val url: String, val language: String)
class PlaybackSession internal constructor(val episode: EpisodeEntry, val source: SourceDescriptor, val artifact: ExtensionArtifact)
class HosterChoice internal constructor(val session: PlaybackSession, val name: String, internal val hoster: Hoster)
class VideoChoice internal constructor(val session: PlaybackSession, val name: String, val preferred: Boolean, internal val video: Video)

/** Host-owned immutable media snapshot; never serialized into Android intents or backups. */
class PlaybackPlan internal constructor(
    val session: PlaybackSession,
    val url: String,
    val name: String,
    val kind: StreamKind,
    val resolution: Int?,
    val headers: Map<String, String>,
    val subtitles: List<PlaybackTrack>,
    val audio: List<PlaybackTrack>,
    val timestamps: List<TimeStamp>,
) {
    val token: String = UUID.randomUUID().toString()
    override fun toString() = "NimivuePlaybackPlan(${kind.name})"
}

class NimivuePlayback(
    private val access: BrowserSourceAccess,
    private val identity: suspend (SourceKey) -> ExtensionArtifact,
) {
    constructor(runtime: NimivueRuntime) : this(runtime, runtime::approvedArtifact)

    @Suppress("DEPRECATION")
    suspend fun hosters(source: SourceDescriptor, episode: EpisodeEntry): List<HosterChoice> = withContext(Dispatchers.IO) {
        require(source.key == episode.source && source.apiLevel in ExtensionMetadata.supportedApiLevels)
        val copy = episode.copy(episode = SEpisode.create().apply { copyFrom(episode.episode) })
        val session = PlaybackSession(copy, source, identity(source.key))
        request(session) { api ->
            val hosts = if (source.apiLevel == 14) listOf(Hoster(videoList = api.fetchVideoList(copy.episode).awaitSingle()))
                else api.getHosterList(copy.episode)
            require(hosts.size <= 128) { "Too many hosters" }
            if (hosts.isEmpty()) throw PlaybackFailure(PlaybackProblem.NO_STREAMS)
            hosts.mapIndexed { index, host ->
                HosterChoice(session, host.hosterName.takeUnless { it.isBlank() || it == Hoster.NO_HOSTER_LIST } ?: "${index + 1}", host)
            }
        }
    }

    suspend fun videos(host: HosterChoice): List<VideoChoice> = request(host.session) { api ->
        val cached = host.hoster.videoList
        val videos = if (!host.hoster.lazy && cached != null) cached
            else api.getVideoList(host.hoster)
        require(videos.size <= 256) { "Too many streams" }
        if (videos.isEmpty()) throw PlaybackFailure(PlaybackProblem.NO_STREAMS)
        videos.mapIndexed { index, video -> VideoChoice(host.session, video.videoTitle.ifBlank { "${index + 1}" }, video.preferred, video) }
            .sortedByDescending { it.preferred }
    }

    @Suppress("DEPRECATION")
    suspend fun resolve(choice: VideoChoice): PlaybackPlan = request(choice.session) { api ->
        val original = choice.video
        val resolved = if (choice.session.source.apiLevel == 14) {
            if (original.videoUrl.isBlank() || original.videoUrl == "null") {
                val http = api as? AnimeHttpSource ?: throw PlaybackFailure(PlaybackProblem.UNSUPPORTED_REQUIREMENTS)
                original.copy(videoUrl = http.getVideoUrl(original))
            } else original
        } else (api as? AnimeHttpSource)?.let { it.resolveVideo(original) ?: throw PlaybackFailure(PlaybackProblem.NO_STREAMS) } ?: original
        plan(choice.session, resolved)
    }

    suspend fun verify(session: PlaybackSession) = request(session) { Unit }

    private suspend fun <T> request(session: PlaybackSession, block: suspend (AnimeSource) -> T): T = withContext(Dispatchers.IO) {
        withTimeout(45_000) {
            if (identity(session.source.key) != session.artifact) throw PlaybackFailure(PlaybackProblem.ARTIFACT_CHANGED)
            val result = access.use(session.source.key, block)
            if (identity(session.source.key) != session.artifact) throw PlaybackFailure(PlaybackProblem.ARTIFACT_CHANGED)
            result
        }
    }

    companion object {
        internal fun plan(session: PlaybackSession, video: Video): PlaybackPlan {
            if (video.usesHttpServer() || video.mpvArgs.isNotEmpty() || video.ffmpegStreamArgs.isNotEmpty() || video.ffmpegVideoArgs.isNotEmpty())
                throw PlaybackFailure(PlaybackProblem.UNSUPPORTED_REQUIREMENTS)
            val url = mediaUrl(video.videoUrl)
            val kind = when (url.toHttpUrlOrNull()!!.encodedPath.substringAfterLast('.').lowercase()) {
                "m3u8" -> StreamKind.HLS
                "mpd" -> StreamKind.DASH
                else -> StreamKind.VIDEO
            }
            require(video.subtitleTracks.size <= 64 && video.audioTracks.size <= 32 && video.timestamps.size <= 512)
            val headers = video.headers?.toMap().orEmpty()
            require(headers.size <= 64 && headers.entries.sumOf { it.key.length + it.value.length } <= 32_768)
            return PlaybackPlan(session, url, video.videoTitle, kind, video.resolution, headers.toMap(),
                video.subtitleTracks.map { PlaybackTrack(mediaUrl(it.url), it.lang) }.distinct(),
                video.audioTracks.map { PlaybackTrack(mediaUrl(it.url), it.lang) }.distinct(), video.timestamps.toList())
        }
        private fun mediaUrl(value: String): String {
            val url = value.toHttpUrlOrNull() ?: throw PlaybackFailure(PlaybackProblem.INVALID_STREAM)
            if (url.username.isNotEmpty() || url.password.isNotEmpty() || url.fragment != null || (url.host == "localhost" && url.port == 1))
                throw PlaybackFailure(PlaybackProblem.INVALID_STREAM)
            return url.toString()
        }
    }
}
