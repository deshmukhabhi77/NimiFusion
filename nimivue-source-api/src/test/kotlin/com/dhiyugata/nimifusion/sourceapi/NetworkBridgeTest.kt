package com.dhiyugata.nimifusion.sourceapi

import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.*
import okio.Buffer
import okio.ForwardingSource
import okio.Timeout
import okio.buffer
import org.junit.Assert.*
import org.junit.Test
import kotlin.reflect.KClass

class NetworkBridgeTest {
    private class Body : ResponseBody() {
        var closed = false
        private val content = object : ForwardingSource(Buffer().writeUtf8("fixture")) {
            override fun close() { closed = true; super.close() }
        }.buffer()
        override fun contentType(): MediaType? = null
        override fun contentLength() = 7L
        override fun source() = content
    }
    private class FixtureCall(val response: Response? = null) : Call {
        var cancelled = false
        lateinit var callback: Callback
        override fun request() = Request.Builder().url("https://example.invalid/").build()
        override fun execute(): Response = checkNotNull(response)
        override fun enqueue(responseCallback: Callback) {
            callback = responseCallback
            response?.let { callback.onResponse(this, it) }
        }
        override fun cancel() { cancelled = true }
        override fun isExecuted() = false
        override fun isCanceled() = cancelled
        override fun timeout() = Timeout.NONE
        override fun clone(): Call = FixtureCall(response)
        override fun <T : Any> tag(type: KClass<T>): T? = null
        override fun <T> tag(type: Class<out T>): T? = null
        override fun <T : Any> tag(type: KClass<T>, computeIfAbsent: () -> T): T = computeIfAbsent()
        override fun <T : Any> tag(type: Class<T>, computeIfAbsent: () -> T): T = computeIfAbsent()
    }
    private fun response(body: Body, code: Int) = Response.Builder()
        .request(Request.Builder().url("https://example.invalid/").build())
        .protocol(Protocol.HTTP_1_1).code(code).message("fixture").body(body).build()

    @Test fun failedHttpResponseIsClosed() = runBlocking {
        val body = Body()
        try { FixtureCall(response(body, 503)).awaitSuccess(); fail("Expected HTTP failure") }
        catch (_: HttpException) { }
        assertTrue(body.closed)
    }
    @Test fun cancellationCancelsCallAndClosesLateResponse() = runBlocking {
        val call = FixtureCall()
        val job = launch(start = CoroutineStart.UNDISPATCHED) { call.await() }
        job.cancelAndJoin()
        assertTrue(call.cancelled)
        val body = Body()
        call.callback.onResponse(call, response(body, 200))
        assertTrue(body.closed)
    }
    @Test fun successfulResponseRemainsOwnedByCaller() = runBlocking {
        val body = Body()
        val result = FixtureCall(response(body, 200)).awaitSuccess()
        assertFalse(body.closed)
        result.close()
        assertTrue(body.closed)
    }
}
