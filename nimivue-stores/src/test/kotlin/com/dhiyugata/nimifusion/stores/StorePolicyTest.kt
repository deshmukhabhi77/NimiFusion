package com.dhiyugata.nimifusion.stores

import com.dhiyugata.nimifusion.runtime.ExtensionArtifact
import org.junit.Assert.*
import org.junit.Test

class StorePolicyTest {
    private val selected = StoreExtension("org.example.extension", "Fixture", 7, "14.7", 14, "https://example.invalid/apk", pinB)
    private val artifact = ExtensionArtifact(selected.packageName, 7, pinA, pinB)
    @Test fun urlsRejectDowngradesCredentialsAndFragments() {
        for (url in listOf("http://example.invalid/", "https://user:pass@example.invalid/", "https://example.invalid/#fragment", "file:///tmp/index")) {
            try { StoreUrls.secure(url); fail(url) } catch (_: StoreFailure) { }
        }
    }
    @Test fun fingerprintsNormalizeWithoutTrustingMalformedValues() {
        assertEquals(pinA, StoreUrls.fingerprint("AA:".repeat(31) + "AA"))
        assertNull(StoreUrls.fingerprint("bad"))
    }
    @Test fun registryRoundTripPreservesPublisherEnrollment() {
        val persistence = MemoryPersistence()
        val saved = StoreRegistry(persistence).add(StorePreview(index, "Fixture", pinA))
        assertEquals(saved, StoreRegistry(persistence).stores().single())
    }
    @Test fun removalAndReenrollmentInvalidatesOldSelections() {
        val registry = StoreRegistry(MemoryPersistence())
        val old = registry.add(StorePreview(index, "Fixture", pinA))
        registry.remove(old)
        val new = registry.add(StorePreview(index, "Fixture", pinA))
        assertNotEquals(old.enrollmentId, new.enrollmentId)
        try { registry.requireCurrent(old); fail("Stale selection must fail") } catch (_: StoreFailure) { }
    }
    @Test fun duplicateEnrollmentDoesNotOverwritePin() {
        val registry = StoreRegistry(MemoryPersistence())
        registry.add(StorePreview(index, "Fixture", pinA))
        try { registry.add(StorePreview(index, "Other", pinB)); fail("Duplicate must fail") } catch (_: StoreFailure) { }
        assertEquals(pinA, registry.stores().single().publisherSha256)
    }
    @Test fun installBindsPackageVersionApiSignerAndDigest() {
        fun matches(a: ExtensionArtifact = artifact, api: Int = 14, pin: String = pinA) = StoreInstallPolicy.matches(selected, "org.host.app", a, api, listOf(pinA), pin)
        assertTrue(matches())
        assertFalse(matches(artifact.copy(packageName = "org.other.extension")))
        assertFalse(matches(artifact.copy(versionCode = 8)))
        assertFalse(matches(artifact.copy(apkSha256 = pinA)))
        assertFalse(matches(api = 17))
        assertFalse(matches(pin = pinB))
        assertFalse(StoreInstallPolicy.matches(selected, selected.packageName, artifact, 14, listOf(pinA), pinA))
    }
    @Test fun rotationRequiresPinnedCertificateInPlatformHistory() {
        val rotated = artifact.copy(signerSha256 = pinB)
        assertTrue(StoreInstallPolicy.matches(selected, "org.host", rotated, 14, listOf(pinA, pinB), pinA))
        assertFalse(StoreInstallPolicy.matches(selected, "org.host", rotated, 14, listOf(pinB), pinA))
    }
    @Test fun failedPersistenceDoesNotPublishEnrollment() {
        val persistence = MemoryPersistence().apply { fail = true }
        val registry = StoreRegistry(persistence)
        try { registry.add(StorePreview(index, "Fixture", pinA)); fail("Write must fail") } catch (_: IllegalStateException) { }
        assertTrue(registry.stores().isEmpty())
    }
    @Test fun malformedSavedPinsAreNotSilentlyAccepted() {
        val persistence = MemoryPersistence().apply { data = """[{"indexUrl":"$index","name":"x","publisherSha256":"bad","enrollmentId":"id"}]""" }
        try { StoreRegistry(persistence).stores(); fail("Bad saved pin must fail") } catch (_: Exception) { }
    }
}
