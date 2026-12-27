package com.dhiyugata.nimifusion.stores

import java.io.ByteArrayOutputStream
import java.io.OutputStream

internal val pinA = "a".repeat(64)
internal val pinB = "b".repeat(64)
internal const val index = "https://example.invalid/repo/index.json"
internal fun modern(pin: String = pinA, extra: String = "\"extensionList\":{\"extensions\":[]}") =
    """{"name":"Fixture","signingKey":"$pin",$extra}""".toByteArray()
internal fun legacy(pin: String = pinA, redirect: String? = null) =
    """{${redirect?.let { "\"index_v2\":\"$it\"," }.orEmpty()}"meta":{"name":"Fixture","signingKeyFingerprint":"$pin"}}""".toByteArray()
internal fun entry(pkg: String = "org.example.extension", digest: String? = null) =
    """{"name":"Fixture","packageName":"$pkg","extensionLib":"14.0","versionCode":7,"versionName":"14.7","resources":{"apkUrl":"apk/fixture.apk"${digest?.let { ",\"sha256\":\"$it\"" }.orEmpty()}}} """
internal class MemoryPersistence : StorePersistence {
    var data: String? = null
    var fail = false
    override fun read() = data
    override fun write(value: String): Boolean { if (fail) return false; data = value; return true }
}
internal class FixtureHttp(val data: MutableMap<String, ByteArray>) : StoreHttp {
    val requests = mutableListOf<String>()
    override suspend fun transfer(url: String, maxBytes: Long, output: OutputStream, progress: (Long, Long?) -> Unit): TransferResult {
        requests += url
        val bytes = checkNotNull(data[url]) { "Unexpected fixture URL" }
        demand(bytes.size <= maxBytes, StoreError.TOO_LARGE)
        output.write(bytes)
        return TransferResult(url, bytes.size.toLong())
    }
}
// Independent minimal protobuf writer for golden wire messages; never uses the production serializers.
internal fun proto(vararg fields: Pair<Int, ByteArray>): ByteArray {
    val out = ByteArrayOutputStream()
    fun varint(value: Int) { var v = value; while (v >= 128) { out.write((v and 127) or 128); v = v ushr 7 }; out.write(v) }
    for ((number, value) in fields) { varint((number shl 3) or 2); varint(value.size); out.write(value) }
    return out.toByteArray()
}
