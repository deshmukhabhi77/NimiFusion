package com.dhiyugata.nimifusion.stores

import eu.kanade.tachiyomi.network.await
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.OutputStream
import java.util.concurrent.TimeUnit

data class TransferResult(val finalUrl: String, val size: Long)
interface StoreHttp { suspend fun transfer(url: String, maxBytes: Long, output: OutputStream, progress: (Long, Long?) -> Unit = { _, _ -> }): TransferResult }

class HttpsStoreHttp(client: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).callTimeout(2, TimeUnit.MINUTES).build()) : StoreHttp {
    private val client = client.newBuilder().followRedirects(false).followSslRedirects(false)
        .cookieJar(okhttp3.CookieJar.NO_COOKIES).authenticator(okhttp3.Authenticator.NONE).build()

    @OptIn(InternalCoroutinesApi::class)
    override suspend fun transfer(url: String, maxBytes: Long, output: OutputStream, progress: (Long, Long?) -> Unit): TransferResult {
        var next = StoreUrls.secure(url)
        val visited = mutableSetOf<String>()
        repeat(5) {
            demand(visited.add(next), StoreError.NETWORK)
            val context = currentCoroutineContext()
            val call = client.newCall(Request.Builder().url(next).header("Accept-Encoding", "identity").header("User-Agent", "NimiFusion-Stores/0.1").build())
            val handle = context.job.invokeOnCompletion(onCancelling = true, invokeImmediately = true) { if (it != null) call.cancel() }
            try {
                call.await().use { response ->
                    if (response.code in setOf(301, 302, 303, 307, 308)) {
                        next = StoreUrls.resolve(next, response.header("Location") ?: throw StoreFailure(StoreError.NETWORK))
                        return@repeat
                    }
                    demand(response.isSuccessful, StoreError.NETWORK)
                    val length = response.body.contentLength().takeIf { it >= 0 }
                    demand(length == null || length <= maxBytes, StoreError.TOO_LARGE)
                    var count = 0L; var reported = 0L
                    response.body.byteStream().use { input ->
                        val chunk = ByteArray(64 * 1024)
                        while (true) {
                            context.ensureActive()
                            val read = input.read(chunk)
                            if (read < 0) break
                            count += read
                            demand(count <= maxBytes, StoreError.TOO_LARGE)
                            output.write(chunk, 0, read)
                            if (count - reported >= 256 * 1024) { progress(count, length); reported = count }
                        }
                    }
                    context.ensureActive()
                    demand(length == null || count == length, StoreError.NETWORK)
                    progress(count, length)
                    return TransferResult(next, count)
                }
            } finally { handle.dispose() }
        }
        throw StoreFailure(StoreError.NETWORK)
    }
}
