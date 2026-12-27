package com.lagradost.cloudstream3.utils

import com.lagradost.cloudstream3.BuildConfig
import com.lagradost.cloudstream3.ui.settings.GithubReleases
import com.lagradost.cloudstream4.viewmodels.NoUpdateAvailableException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test

class NimiFusionFoundationTest {
    @Test fun usesIndependentApplicationIdentity() {
        val suffix = if (BuildConfig.DEBUG) ".debug" else ""
        assertEquals("com.dhiyugata.nimifusion$suffix", BuildConfig.APPLICATION_ID)
        assertEquals("0.1.0-alpha01", BuildConfig.VERSION_NAME)
        assertEquals(1, BuildConfig.VERSION_CODE)
    }

    @Test fun unfinishedExtensionBackendIsDisabled() {
        assertFalse(BuildConfig.NIMIVUE_EXTENSIONS_ENABLED)
    }

    @Test fun appUpdateDiscoveryStopsBeforeAnyNetworkRequest() = runBlocking {
        assertFalse(BuildConfig.APP_UPDATES_ENABLED)
        try {
            GithubReleases.getRelease(
                GithubReleases.APK_USERNAME, GithubReleases.APK_REPOSITORY, false,
                GithubReleases.APK_PRERELEASE, GithubReleases.APK_CONTENT_TYPE,
            )
            fail("The foundation build must not search for app updates")
        } catch (_: NoUpdateAvailableException) {
            // The disabled channel returns before constructing a network request.
        }
    }
}
