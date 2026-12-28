package com.lagradost.cloudstream3.ui.nimivue

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import com.dhiyugata.nimifusion.playback.*
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.newAudioFile
import com.lagradost.cloudstream3.newSubtitleFile
import com.lagradost.cloudstream3.ui.player.*
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.Closeable

@Suppress("DEPRECATION")
@UnstableApi
class NimivuePlayerLink(val plan: PlaybackPlan, val transport: NimivueTransport) : ExtractorLink(
    source = "nimivue:${plan.session.source.key.packageName}:${plan.session.source.key.sourceId}",
    name = plan.name.ifBlank { plan.session.episode.episode.name },
    url = plan.url, referer = "", quality = plan.resolution ?: 0,
    type = when (plan.kind) { StreamKind.HLS -> ExtractorLinkType.M3U8; StreamKind.DASH -> ExtractorLinkType.DASH; StreamKind.VIDEO -> ExtractorLinkType.VIDEO },
) {
    override fun toString() = "NimivuePlayerLink(${type.name})"
}

/** One explicitly selected episode/quality. Null host IDs prevent writes to Nimiflow's integer-keyed history. */
@UnstableApi
class NimivuePlayerGenerator(
    private val playback: NimivuePlayback,
    private val plan: PlaybackPlan,
    title: String,
    private val audioIndex: Int = -1,
) : VideoGenerator<ExtractorUri>(listOf(ExtractorUri(
    uri = Uri.parse(plan.url), name = plan.session.episode.episode.name, headerName = title, tvType = TvType.Anime,
))), Closeable {
    private val transport = NimivueTransport(plan)
    override val hasCache = false
    override val canSkipLoading = false
    override fun getId(index: Int): Int? = null

    override suspend fun generateLinks(clearCache: Boolean, sourceTypes: Set<ExtractorLinkType>, callback: (Pair<ExtractorLink?, ExtractorUri?>) -> Unit,
        subtitleCallback: (SubtitleData) -> Unit, offset: Int, isCasting: Boolean): Boolean {
        require(offset == 0 && !isCasting) { "This preview supports in-app playback of the selected episode" }
        playback.verify(plan.session)
        currentCoroutineContext().ensureActive()
        val link = NimivuePlayerLink(plan, transport)
        require(link.type in sourceTypes)
        link.audioTracks = plan.audio.getOrNull(audioIndex)?.let { listOf(newAudioFile(it.url)) }.orEmpty()
        val subtitles = plan.subtitles.map { PlayerSubtitleHelper.getSubtitleData(newSubtitleFile(it.language, it.url)) }
        currentCoroutineContext().ensureActive()
        subtitles.forEach(subtitleCallback)
        callback(link to null)
        return true
    }
    override fun close() = transport.close()
}
