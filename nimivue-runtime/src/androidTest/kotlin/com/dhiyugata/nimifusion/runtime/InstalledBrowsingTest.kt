package com.dhiyugata.nimifusion.runtime

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InstalledBrowsingTest {
    private fun exercise(level: Int) = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as Application
        instrumentation.uiAutomation.adoptShellPermissionIdentity("android.permission.QUERY_ALL_PACKAGES")
        try {
            val runtime = NimivueRuntime.create(app, true)!!
            val packageName = "org.nimifusion.fixture.api$level"
            val prefs = app.getSharedPreferences("nimivue_fixture_runtime_test", 0)
            prefs.edit().remove(packageName).commit()
            runtime.revoke(packageName)
            val unapproved = runtime.load(packageName)
            assertTrue("Installed unapproved APK must not execute", unapproved is ExtensionLoadResult.ReviewRequired)
            assertEquals(0, prefs.getInt(packageName, 0))
            val review = ExtensionReviews(app).inspect(packageName)
            assertEquals(level, review.candidate.apiLevel)
            assertEquals(review.candidate.artifact.signerSha256, review.signingHistory.single())
            ExtensionReviews(app).approve(review)
            val loaded = runtime.load(packageName) as ExtensionLoadResult.Loaded
            assertEquals(1, prefs.getInt(packageName, 0))
            assertEquals(2, loaded.sources.size)
            val source = loaded.sources.single { it.key.sourceId == level.toLong() }
            runtime.withSource(source.key) { assertNotSame(it.javaClass.classLoader, eu.kanade.tachiyomi.animesource.AnimeSource::class.java.classLoader) }
            val browser = NimivueBrowser(runtime)
            val page = browser.page(source, BrowseMode.POPULAR)
            assertEquals("Popular 1", page.entries.single().title)
            assertTrue(page.hasNext)
            assertFalse(browser.page(source, BrowseMode.POPULAR, 2).hasNext)
            assertEquals("Fixture query", browser.page(source, BrowseMode.SEARCH, query = "Fixture query").entries.single().title)
            assertEquals("Latest", browser.page(source, BrowseMode.LATEST).entries.single().title)
            val details = browser.details(page.entries.single())
            assertEquals("Details$level", details.anime.description)
            assertEquals("Fixture episode", details.episodes.single().episode.name)
            assertEquals(source.key, details.episodes.single().source)
            runtime.revoke(packageName)
            try { browser.page(source, BrowseMode.POPULAR); fail("Revoked approval must invalidate a loaded source") }
            catch (_: IllegalStateException) { }
            assertTrue(runtime.load(packageName) is ExtensionLoadResult.ReviewRequired)
        } finally { instrumentation.uiAutomation.dropShellPermissionIdentity() }
    }
    @Test fun installedApi14() { exercise(14) }
    @Test fun installedApi16() { exercise(16) }
    @Test fun installedApi17() { exercise(17) }
}
