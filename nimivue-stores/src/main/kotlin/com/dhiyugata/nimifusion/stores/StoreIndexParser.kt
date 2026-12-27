package com.dhiyugata.nimifusion.stores

import com.dhiyugata.nimifusion.runtime.ExtensionMetadata
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.protobuf.ProtoBuf
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream

internal data class ParsedStore(val name: String, val advertisedPin: String?, val redirect: String? = null,
    val listUrl: String? = null, val legacy: Boolean = false, val extensions: List<StoreExtension>? = null)

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
internal object StoreIndexParser {
    const val MAX_INDEX_BYTES = 8 * 1024 * 1024
    private val json = Json { ignoreUnknownKeys = true }

    fun unpack(raw: ByteArray): ByteArray {
        demand(raw.size <= MAX_INDEX_BYTES, StoreError.TOO_LARGE)
        demand(raw.isNotEmpty(), StoreError.INVALID_INDEX)
        if (raw.size < 2 || raw[0] != 0x1f.toByte() || raw[1] != 0x8b.toByte()) return raw
        return GZIPInputStream(ByteArrayInputStream(raw)).use { input ->
            val output = ByteArrayOutputStream()
            val chunk = ByteArray(16 * 1024)
            while (true) {
                val count = input.read(chunk)
                if (count < 0) break
                demand(output.size() + count <= MAX_INDEX_BYTES, StoreError.TOO_LARGE)
                output.write(chunk, 0, count)
            }
            output.toByteArray()
        }
    }
    private fun jsonText(bytes: ByteArray): String? {
        val offset = if (bytes.size >= 3 && bytes[0] == 0xef.toByte() && bytes[1] == 0xbb.toByte() && bytes[2] == 0xbf.toByte()) 3 else 0
        var start = offset
        while (start < bytes.size) {
            val b = bytes[start].toInt()
            if (b != 9 && b != 10 && b != 13 && b != 32) break
            start++
        }
        val first = bytes.getOrNull(start)
        if (first != '{'.code.toByte() && first != '['.code.toByte()) return null
        var depth = 0; var string = false; var escape = false
        for (i in offset until bytes.size) {
            val c = bytes[i].toInt().toChar()
            if (string) {
                if (escape) escape = false else if (c == '\\') escape = true else if (c == '"') string = false
            } else when (c) {
                '"' -> string = true
                '{', '[' -> { depth++; demand(depth <= 64, StoreError.INVALID_INDEX) }
                '}', ']' -> { depth--; demand(depth >= 0, StoreError.INVALID_INDEX) }
            }
        }
        demand(depth == 0 && !string, StoreError.INVALID_INDEX)
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .decode(java.nio.ByteBuffer.wrap(bytes, offset, bytes.size - offset)).toString()
    }
    fun metadata(raw: ByteArray, baseUrl: String): ParsedStore {
        val bytes = unpack(raw)
        val text = textOrProto(bytes)
        if (text != null) try { return jsonMetadata(text, baseUrl) } catch (failure: Exception) {
            if (bytes.firstOrNull() != 0x0a.toByte()) throw failure
        }
        val store = ProtoBuf.decodeFromByteArray(WireStore.serializer(), bytes)
        return converted(store, baseUrl)
    }
    private fun jsonMetadata(text: String, baseUrl: String): ParsedStore {
            demand(text.trimStart().startsWith('{'), StoreError.INVALID_INDEX)
            if ("meta" in json.parseToJsonElement(text).jsonObject) {
                val legacy = json.decodeFromString<WireLegacyRepo>(text)
                return ParsedStore(validName(legacy.meta.name), legacy.meta.signingKeyFingerprint,
                    redirect = legacy.indexV2?.let { StoreUrls.resolve(baseUrl, it) }, legacy = true,
                    listUrl = StoreUrls.resolve(baseUrl, "index.min.json"))
            }
            return converted(json.decodeFromString<WireStore>(text), baseUrl)
    }
    // Protobuf field 1 starts with a newline byte. A 123-byte first value can resemble JSON's opening brace.
    private fun textOrProto(bytes: ByteArray): String? = try { jsonText(bytes) } catch (failure: Exception) {
        if (bytes.firstOrNull() == 0x0a.toByte()) null else throw failure
    }
    private fun converted(store: WireStore, baseUrl: String) = ParsedStore(validName(store.name), store.signingKey,
            listUrl = store.extensionListUrl?.let { StoreUrls.resolve(baseUrl, it) },
            extensions = store.extensionList?.let { convert(it, baseUrl) })
    fun extensions(raw: ByteArray, baseUrl: String, legacy: Boolean): List<StoreExtension> {
        if (!legacy && raw.isEmpty()) return emptyList()
        val bytes = unpack(raw)
        val text = textOrProto(bytes)
        if (legacy) {
            demand(text != null, StoreError.INVALID_INDEX)
            return validate(json.decodeFromString<List<WireLegacyExtension>>(text!!).map { item ->
                demand(item.apk.matches(Regex("[A-Za-z0-9_.-]+\\.apk")), StoreError.INVALID_INDEX)
                StoreExtension(item.pkg, validName(item.name.removePrefix("Aniyomi: ")), item.code, item.version,
                    ExtensionMetadata.apiLevel(0, item.version) ?: -1, StoreUrls.resolve(baseUrl, "apk/${item.apk}"),
                    checkedDigest(item.sha256), listOf(item.lang), item.nsfw > 0)
            })
        }
        val list = if (text != null) try { json.decodeFromString<WireStore.ExtensionList>(text) } catch (failure: Exception) {
            if (bytes.firstOrNull() != 0x0a.toByte()) throw failure
            ProtoBuf.decodeFromByteArray(WireStore.ExtensionList.serializer(), bytes)
        } else ProtoBuf.decodeFromByteArray(WireStore.ExtensionList.serializer(), bytes)
        return convert(list, baseUrl)
    }
    private fun convert(list: WireStore.ExtensionList, baseUrl: String) = validate(list.extensions.map { item ->
        demand(item.sources.size <= 128, StoreError.INVALID_INDEX)
        StoreExtension(item.packageName, validName(item.name), item.versionCode, item.versionName,
            ExtensionMetadata.apiLevel(0, "${item.extensionLib}.0") ?: -1,
            StoreUrls.resolve(baseUrl, item.resources.apkUrl), checkedDigest(item.resources.sha256),
            item.sources.map { it.language }.distinct(), item.contentWarning >= WireStore.ContentWarning.MIXED, item.isTorrent)
    })
    private fun validate(items: List<StoreExtension>): List<StoreExtension> {
        demand(items.size <= 10_000 && items.map { it.packageName }.distinct().size == items.size, StoreError.INVALID_INDEX)
        items.forEach {
            demand(it.packageName.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")) && it.versionCode > 0 &&
                it.versionName.isNotBlank() && it.versionName.length <= 100, StoreError.INVALID_INDEX)
        }
        return items
    }
    private fun checkedDigest(value: String?): String? = value?.let {
        StoreUrls.fingerprint(it) ?: throw StoreFailure(StoreError.INVALID_INDEX)
    }
    private fun validName(value: String): String { demand(value.isNotBlank() && value.length <= 200, StoreError.INVALID_INDEX); return value }
}
