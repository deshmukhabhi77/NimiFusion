package com.dhiyugata.nimifusion.stores

import com.dhiyugata.nimifusion.runtime.ExtensionArtifact
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.OutputStream
import java.nio.file.Files

class ArtifactStagerTest {
    private val bytes = "local fixture APK metadata is supplied by an inspector double".toByteArray()
    private class Fixture {
        val root = Files.createTempDirectory("extension-stage").toFile()
        val registry = StoreRegistry(MemoryPersistence())
        val store = registry.add(StorePreview(index, "Fixture", pinA))
        val selection = ExtensionSelection(store, StoreExtension("org.example.extension", "Fixture", 7, "14.7", 14, "https://example.invalid/fixture.apk"))
        fun cleanup() { root.walkBottomUp().forEach { it.setWritable(true); it.delete() } }
    }
    private fun http(after: () -> Unit = {}) = object : StoreHttp {
        override suspend fun transfer(url: String, maxBytes: Long, output: OutputStream, progress: (Long, Long?) -> Unit): TransferResult {
            output.write(bytes); after(); return TransferResult(url, bytes.size.toLong())
        }
    }
    private fun inspector(packageName: String = "org.example.extension", signer: String = pinA) = ApkInspector { file ->
        ApkReview(ExtensionArtifact(packageName, 7, signer, fileDigest(file)), 14, listOf(signer), "14.7", emptyList(), false)
    }
    @Test fun successfulStagingPublishesOnlyReadOnlyApk() = runBlocking {
        val f = Fixture()
        try {
            val stager = ArtifactStager(f.root, http(), inspector(), f.registry, "org.host")
            val prepared = stager.stage(f.selection)
            assertEquals("apk", prepared.file.extension)
            assertEquals(1, f.root.listFiles()!!.size)
            assertArrayEquals(bytes, prepared.file.readBytes())
            stager.validate(prepared)
            stager.discard(prepared)
            assertTrue(f.root.listFiles()!!.isEmpty())
        } finally { f.cleanup() }
    }
    @Test fun wrongPackageIsRejectedAndRemoved() = runBlocking {
        val f = Fixture()
        try {
            try { ArtifactStager(f.root, http(), inspector("org.other.extension"), f.registry, "org.host").stage(f.selection); fail("Wrong package") }
            catch (failure: StoreFailure) { assertEquals(StoreError.INVALID_APK, failure.code) }
            assertTrue(f.root.listFiles()!!.isEmpty())
        } finally { f.cleanup() }
    }
    @Test fun wrongPublisherIsRejectedAndRemoved() = runBlocking {
        val f = Fixture()
        try {
            try { ArtifactStager(f.root, http(), inspector(signer = pinB), f.registry, "org.host").stage(f.selection); fail("Wrong signer") }
            catch (_: StoreFailure) { }
            assertTrue(f.root.listFiles()!!.isEmpty())
        } finally { f.cleanup() }
    }
    @Test fun expectedDigestMismatchIsRejected() = runBlocking {
        val f = Fixture()
        try {
            val selected = f.selection.copy(extension = f.selection.extension.copy(apkSha256 = pinB))
            try { ArtifactStager(f.root, http(), inspector(), f.registry, "org.host").stage(selected); fail("Wrong digest") }
            catch (_: StoreFailure) { }
            assertTrue(f.root.listFiles()!!.isEmpty())
        } finally { f.cleanup() }
    }
    @Test fun removalDuringDownloadInvalidatesArtifact() = runBlocking {
        val f = Fixture()
        try {
            try { ArtifactStager(f.root, http { f.registry.remove(f.store) }, inspector(), f.registry, "org.host").stage(f.selection); fail("Removed store") }
            catch (failure: StoreFailure) { assertEquals(StoreError.STORE_REMOVED, failure.code) }
            assertTrue(f.root.listFiles()!!.isEmpty())
        } finally { f.cleanup() }
    }
    @Test fun cancellationCleansPartialDownload() = runBlocking {
        val f = Fixture()
        val entered = CompletableDeferred<Unit>()
        val hanging = object : StoreHttp {
            override suspend fun transfer(url: String, maxBytes: Long, output: OutputStream, progress: (Long, Long?) -> Unit): TransferResult {
                output.write(bytes); entered.complete(Unit); awaitCancellation()
            }
        }
        try {
            val job = launch { ArtifactStager(f.root, hanging, inspector(), f.registry, "org.host").stage(f.selection) }
            withTimeout(5000) { entered.await() }
            job.cancelAndJoin()
            assertTrue(f.root.listFiles()!!.isEmpty())
        } finally { f.cleanup() }
    }
    @Test fun changedFileCannotPassPreInstallRevalidation() = runBlocking {
        val f = Fixture()
        try {
            val stager = ArtifactStager(f.root, http(), inspector(), f.registry, "org.host")
            val prepared = stager.stage(f.selection)
            prepared.file.setWritable(true); prepared.file.writeText("changed"); prepared.file.setReadOnly()
            try { stager.validate(prepared); fail("Changed bytes") } catch (_: StoreFailure) { }
        } finally { f.cleanup() }
    }
    @Test fun hostPackageCannotBeInstalledAsAnExtension() = runBlocking {
        val f = Fixture()
        try {
            try { ArtifactStager(f.root, http(), inspector(), f.registry, f.selection.extension.packageName).stage(f.selection); fail("Host package") }
            catch (_: StoreFailure) { }
            assertTrue(f.root.listFiles()!!.isEmpty())
        } finally { f.cleanup() }
    }
    @Test fun filesOutsideStagingDirectoryCannotBeSharedOrDeleted() = runBlocking {
        val f = Fixture()
        val outside = Files.createTempDirectory("outside-stage").toFile()
        try {
            val stager = ArtifactStager(f.root, http(), inspector(), f.registry, "org.host")
            val prepared = stager.stage(f.selection)
            val unrelated = File(outside, "review-unrelated.apk").apply { writeText("keep") }
            try { stager.validate(prepared.copy(file = unrelated)); fail("Wrong directory") } catch (_: StoreFailure) { }
            try { stager.discard(prepared.copy(file = unrelated)); fail("Wrong directory") } catch (_: StoreFailure) { }
            assertTrue(unrelated.exists())
        } finally { f.cleanup(); outside.deleteRecursively() }
    }
    @Test fun cleanupRemovesOnlyExpiredOwnedCandidates() {
        val f = Fixture()
        try {
            val now = System.currentTimeMillis()
            val expired = File(f.root, "review-old.apk").apply { writeText("old"); setLastModified(now - 48 * 60 * 60 * 1000L) }
            val unrelated = File(f.root, "keep.txt").apply { writeText("keep"); setLastModified(expired.lastModified()) }
            val recent = File(f.root, "review-new.apk").apply { writeText("new") }
            ArtifactStager(f.root, http(), inspector(), f.registry, "org.host").cleanupExpired(now)
            assertFalse(expired.exists())
            assertTrue(unrelated.exists())
            assertTrue(recent.exists())
        } finally { f.cleanup() }
    }
}
