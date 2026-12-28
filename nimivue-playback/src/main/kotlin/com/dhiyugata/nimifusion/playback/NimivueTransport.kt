package com.dhiyugata.nimifusion.playback

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import eu.kanade.tachiyomi.network.AndroidCookieJar
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Applies to each actual network exchange, including redirected manifests/segments and sidecar tracks. */
object StreamHeaderPolicy {
    private val privateHeaders = setOf("cookie", "authorization", "proxy-authorization")
    private val transportHeaders = setOf("host", "connection", "content-length", "range", "accept-encoding", "transfer-encoding")
    fun sameOrigin(first: HttpUrl, second: HttpUrl) = first.scheme == second.scheme && first.host == second.host && first.port == second.port
    fun headers(origin: HttpUrl, target: HttpUrl, supplied: Map<String, String>): Map<String, String> = supplied.filterKeys {
        it.lowercase() !in transportHeaders && (sameOrigin(origin, target) || it.lowercase() !in privateHeaders)
    }
}

/** Dedicated HTTP transport; no Nimiflow account interceptors, Cronet, or media-byte disk cache. */
@UnstableApi
class NimivueTransport(plan: PlaybackPlan, private val cookies: CookieJar = AndroidCookieJar()) : java.io.Closeable {
    private val origin = plan.url.toHttpUrl()
    private val supplied = plan.headers.toMap()
    val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookies)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addNetworkInterceptor { chain ->
            val request = chain.request()
            if (origin.isHttps && !request.url.isHttps) throw java.io.IOException("HTTPS media cannot downgrade to HTTP")
            val headers = StreamHeaderPolicy.headers(origin, request.url, supplied)
            val builder = request.newBuilder()
            listOf("Cookie", "Authorization", "Proxy-Authorization").forEach(builder::removeHeader)
            headers.forEach { (name, value) -> builder.header(name, value) }
            if (headers.keys.none { it.equals("Cookie", true) }) {
                val cookie = cookies.loadForRequest(request.url).joinToString("; ") { "${it.name}=${it.value}" }
                if (cookie.isNotBlank()) builder.header("Cookie", cookie)
            }
            chain.proceed(builder.build())
        }.build()

    fun factory(): HttpDataSource.Factory = OkHttpDataSource.Factory(client).setUserAgent("NimiFusion/0.1 (Android)")
    override fun close() {
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
        client.dispatcher.executorService.shutdown()
    }
}
