package com.dhiyugata.nimifusion.runtime

import android.app.Application
import org.junit.Assert.*
import org.junit.Test

class ExtensionPolicyTest {
    private val artifact = ExtensionArtifact("org.example.extension", 1, "a".repeat(64), "b".repeat(64))

    @Test fun supportedManifestGenerationsAreExplicit() {
        for (level in listOf(14, 16, 17)) {
            assertEquals(level, ExtensionMetadata.apiLevel(level, "ignored"))
            assertEquals(level, ExtensionMetadata.apiLevel(0, "$level.0.1"))
        }
        for (version in listOf("15.1", "18.1", "14.5.1", "NaN", "garbage")) assertNull(ExtensionMetadata.apiLevel(0, version))
        assertNull(ExtensionMetadata.apiLevel(15, "14.1"))
    }
    @Test fun relativeManifestClassesResolveWithinPackage() {
        assertEquals(listOf("org.example.extension.Source", "org.other.Factory"), ExtensionMetadata.entryPoints(artifact.packageName, " .Source ; org.other.Factory "))
    }
    @Test fun malformedOrDuplicateManifestClassesAreRejected() {
        for (classes in listOf("", ".Source;", ".Source;.Source", "invalid/name", "org.example.123")) {
            try { ExtensionMetadata.entryPoints(artifact.packageName, classes); fail(classes) } catch (_: IllegalArgumentException) { }
        }
    }
    @Test fun approvalIdentityBindsPackageVersionSignerAndBytes() {
        val approval = ArtifactApprovals.encode(artifact)
        assertTrue(ArtifactApprovals.matches(approval, artifact))
        assertFalse(ArtifactApprovals.matches(approval, artifact.copy(packageName = "org.other.extension")))
        assertFalse(ArtifactApprovals.matches(approval, artifact.copy(versionCode = 2)))
        assertFalse(ArtifactApprovals.matches(approval, artifact.copy(signerSha256 = "c".repeat(64))))
        assertFalse(ArtifactApprovals.matches(approval, artifact.copy(apkSha256 = "d".repeat(64))))
        assertFalse(ArtifactApprovals.matches("malformed", artifact))
        assertFalse(ArtifactApprovals.matches("{}", artifact))
    }
    @Test fun malformedArtifactIdentityCannotBeApproved() {
        for (bad in listOf("", "ab", "A".repeat(64), "g".repeat(64))) {
            try { artifact.copy(apkSha256 = bad); fail(bad) } catch (_: IllegalArgumentException) { }
        }
    }
    @Test fun sourceKeysSeparatePackagesAndBackends() {
        val key = SourceKey(packageName = artifact.packageName, sourceId = 1)
        assertNotEquals(key, key.copy(packageName = "org.other.extension"))
        assertNotEquals(key, key.copy(backend = "nimiflow"))
    }
    @Test fun sharedApiClassesAreParentOwned() {
        for (type in listOf("eu.kanade.tachiyomi.animesource.AnimeSource", "okhttp3.Headers", "rx.Observable", "uy.kohesive.injekt.Injekt")) assertTrue(ExtensionClassLoader.parentOwned(type))
        assertFalse(ExtensionClassLoader.parentOwned("eu.kanade.tachiyomi.animeextension.en.fixture.Source"))
    }
    @Test fun disabledRuntimeReturnsBeforeUsingAndroidServices() {
        assertNull(NimivueRuntime.create(Application(), enabled = false))
    }
}
