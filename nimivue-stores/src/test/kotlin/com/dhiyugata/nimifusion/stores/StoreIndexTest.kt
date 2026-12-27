package com.dhiyugata.nimifusion.stores

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class StoreIndexTest {
    private fun gzip(bytes: ByteArray): ByteArray = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(bytes) } }.toByteArray()
    private fun reject(block: () -> Unit) { try { block(); fail("Expected rejection") } catch (_: Exception) { } }
    @Test fun parsesLegacyMetadataAndListing() {
        val metadata = StoreIndexParser.metadata(legacy(), "https://example.invalid/repo/repo.json")
        assertTrue(metadata.legacy)
        assertEquals(pinA, metadata.advertisedPin)
        val entries = StoreIndexParser.extensions("""[{"name":"Aniyomi: Fixture","pkg":"org.example.extension","apk":"fixture.apk","lang":"en","code":7,"version":"14.7"}]""".toByteArray(), "https://example.invalid/repo/index.min.json", true)
        assertEquals("https://example.invalid/repo/apk/fixture.apk", entries.single().apkUrl)
        assertEquals(14, entries.single().apiLevel)
    }
    @Test fun parsesModernJsonWithWhitespaceAndChecksum() {
        val parsed = StoreIndexParser.metadata("\n  ".toByteArray() + modern(extra = "\"extensionList\":{\"extensions\":[${entry(digest = pinB)}]}"), index)
        assertEquals(pinB, parsed.extensions!!.single().apkSha256)
    }
    @Test fun retainsMigrationTargetAndPublisher() {
        val parsed = StoreIndexParser.metadata(legacy(redirect = "index.pb"), "https://example.invalid/repo/repo.json")
        assertEquals("https://example.invalid/repo/index.pb", parsed.redirect)
        assertEquals(pinA, parsed.advertisedPin)
    }
    @Test fun parsesIndependentProtobufMetadataGolden() {
        val wire = proto(1 to "Fixture".toByteArray(), 3 to pinA.toByteArray(), 101 to byteArrayOf())
        val parsed = StoreIndexParser.metadata(wire, index)
        assertEquals("Fixture", parsed.name)
        assertTrue(parsed.extensions!!.isEmpty())
    }
    @Test fun protobufNameLengthCannotBeConfusedWithJsonBrace() {
        val wire = proto(1 to "x".repeat(123).toByteArray(), 3 to pinA.toByteArray(), 101 to byteArrayOf())
        assertEquals(123, StoreIndexParser.metadata(wire, index).name.length)
    }
    @Test fun parsesSeparateProtobufListGolden() {
        assertTrue(StoreIndexParser.extensions(byteArrayOf(), index, false).isEmpty())
        val resources = proto(1 to "apk/fixture.apk".toByteArray(), 3 to pinB.toByteArray())
        val source = proto(2 to "Fixture".toByteArray(), 3 to "ja".toByteArray()) + byteArrayOf(8, 1)
        val extension = proto(1 to "Fixture".toByteArray(), 2 to "org.example.extension".toByteArray(),
            3 to resources, 4 to "16.0".toByteArray(), 6 to "16.7".toByteArray(), 9 to source) + byteArrayOf(40, 7, 56, 3)
        val parsed = StoreIndexParser.extensions(proto(1 to extension), index, false).single()
        assertEquals("org.example.extension", parsed.packageName)
        assertEquals(16, parsed.apiLevel)
        assertEquals(pinB, parsed.apkSha256)
        assertEquals(listOf("ja"), parsed.languages)
        assertTrue(parsed.isNsfw)
    }
    @Test fun decompressesLegacyAndModernGzip() {
        assertEquals("Fixture", StoreIndexParser.metadata(gzip(modern()), index).name)
        assertTrue(StoreIndexParser.extensions(gzip("[]".toByteArray()), index, true).isEmpty())
    }
    @Test fun rejectsMalformedAndOversizedGzip() {
        reject { StoreIndexParser.metadata(byteArrayOf(0x1f, 0x8b.toByte(), 0), index) }
        reject { StoreIndexParser.metadata(gzip(ByteArray(StoreIndexParser.MAX_INDEX_BYTES + 1) { 32 }), index) }
    }
    @Test fun rejectsDeepAndOversizedJson() {
        reject { StoreIndexParser.metadata(("[".repeat(80) + "]".repeat(80)).toByteArray(), index) }
        reject { StoreIndexParser.metadata(ByteArray(StoreIndexParser.MAX_INDEX_BYTES + 1), index) }
    }
    @Test fun duplicatePackagesCannotProduceAmbiguousSelections() {
        reject { StoreIndexParser.metadata(modern(extra = "\"extensionList\":{\"extensions\":[${entry()},${entry()}]}"), index) }
    }
    @Test fun rejectsBadDigestAndLegacyPathTraversal() {
        reject { StoreIndexParser.metadata(modern(extra = "\"extensionList\":{\"extensions\":[${entry(digest = "bad")}]}"), index) }
        reject { StoreIndexParser.extensions("""[{"name":"x","pkg":"org.example.x","apk":"../other.apk","lang":"en","code":1,"version":"14.1"}]""".toByteArray(), index, true) }
    }
    @Test fun unknownApiIsVisibleButUnsupported() {
        val parsed = StoreIndexParser.metadata(modern(extra = "\"extensionList\":{\"extensions\":[${entry().replace("14.0", "20.0")}]}"), index)
        assertEquals(-1, parsed.extensions!!.single().apiLevel)
    }
}
