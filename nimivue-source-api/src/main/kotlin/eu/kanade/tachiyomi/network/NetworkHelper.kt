package eu.kanade.tachiyomi.network

import android.content.Context
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.io.Closeable
import java.io.File
import java.util.concurrent.TimeUnit

/** NimiFusion service implementation; public getters retain the donor's JVM types. */
class NetworkHelper(context: Context) : Closeable {
    val cookieJar = AndroidCookieJar()
    private val cache = Cache(File(context.cacheDir, "nimivue-http"), 5L * 1024 * 1024)
    val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .cache(cache)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(2, TimeUnit.MINUTES)
        .addInterceptor { chain ->
            val request = chain.request()
            chain.proceed(if (request.header("User-Agent") == null) {
                request.newBuilder().header("User-Agent", defaultUserAgentProvider()).build()
            } else request)
        }
        .build()

    @Deprecated("Compatibility alias; no automatic challenge handling is installed")
    val cloudflareClient: OkHttpClient = client

    fun defaultUserAgentProvider(): String = "NimiFusion/0.1 (Android)"

    override fun close() {
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
        cache.close()
    }
}
