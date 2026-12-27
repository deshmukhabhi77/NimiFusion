package com.dhiyugata.nimifusion.stores

import kotlinx.coroutines.runBlocking
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class StoreHttpTest {
    private fun response(request: Request, code: Int = 200, body: ResponseBody = "ok".toResponseBody(), location: String? = null): Response =
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("fixture").code(code).body(body)
            .apply { location?.let { header("Location", it) } }.build()
    @Test fun followsOnlyValidatedHttpsRedirects() = runBlocking {
        val requests = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request(); requests += request.url.toString()
            assertEquals("identity", request.header("Accept-Encoding"))
            if (requests.size == 1) response(request, 302, location = "https://cdn.invalid/index") else response(request)
        }.build()
        val output = ByteArrayOutputStream()
        val result = HttpsStoreHttp(client).transfer(index, 8, output)
        assertEquals("ok", output.toString())
        assertEquals("https://cdn.invalid/index", result.finalUrl)
        assertEquals(2, requests.size)
    }
    @Test fun refusesRedirectDowngradeBeforeSendingRequest() = runBlocking {
        var requests = 0
        val client = OkHttpClient.Builder().addInterceptor { chain -> requests++; response(chain.request(), 302, location = "http://example.invalid/unsafe") }.build()
        try { HttpsStoreHttp(client).transfer(index, 8, ByteArrayOutputStream()); fail("Must reject HTTP") }
        catch (failure: StoreFailure) { assertEquals(StoreError.INVALID_URL, failure.code) }
        assertEquals(1, requests)
    }
    @Test fun declaredOversizeIsRejectedBeforeWriting() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain -> response(chain.request(), body = "123456".toResponseBody()) }.build()
        val output = ByteArrayOutputStream()
        try { HttpsStoreHttp(client).transfer(index, 4, output); fail("Too large") }
        catch (failure: StoreFailure) { assertEquals(StoreError.TOO_LARGE, failure.code) }
        assertEquals(0, output.size())
    }
    @Test fun streamingLimitAppliesWhenLengthUnknown() = runBlocking {
        val body = object : ResponseBody() {
            override fun contentType(): MediaType? = null
            override fun contentLength() = -1L
            override fun source() = Buffer().writeUtf8("123456")
        }
        val client = OkHttpClient.Builder().addInterceptor { response(it.request(), body = body) }.build()
        try { HttpsStoreHttp(client).transfer(index, 4, ByteArrayOutputStream()); fail("Too large") }
        catch (failure: StoreFailure) { assertEquals(StoreError.TOO_LARGE, failure.code) }
    }
    @Test fun redirectLoopHasBoundedRequests() = runBlocking {
        var requests = 0
        val client = OkHttpClient.Builder().addInterceptor { chain -> requests++; response(chain.request(), 302, location = index) }.build()
        try { HttpsStoreHttp(client).transfer(index, 4, ByteArrayOutputStream()); fail("Loop") } catch (_: StoreFailure) { }
        assertEquals(1, requests)
    }
}
