package com.dhiyugata.nimifusion.runtime

import eu.kanade.tachiyomi.animesource.AnimeSourceFactory
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import org.junit.Assert.*
import org.junit.Test

class SourceFactoryTest {
    class FixtureSource(private val number: Long = 14) : AnimeHttpSource() {
        override val id = number
        override val name = "Fixture $number"
        override val lang = "en"
        override val supportsLatest = false
        override val baseUrl = "https://example.invalid"
    }
    class Factory : AnimeSourceFactory {
        override fun createSources() = listOf(FixtureSource(14), FixtureSource(17))
    }
    class DuplicateFactory : AnimeSourceFactory {
        override fun createSources() = listOf(FixtureSource(), FixtureSource())
    }
    class WrongType

    @Test fun sourceFactoryCreatesDistinctSourceRegistryEntries() {
        val sources = SourceInstantiator.instantiate(listOf(Factory::class.java.name), Factory::class.java.classLoader!!)
        assertEquals(listOf(14L, 17L), sources.map { it.id })
    }
    @Test fun duplicateSourceIdsAreRejectedBeforeRegistration() {
        try {
            SourceInstantiator.instantiate(listOf(DuplicateFactory::class.java.name), DuplicateFactory::class.java.classLoader!!)
            fail("Duplicate IDs must not be registered")
        } catch (_: IllegalArgumentException) { }
    }
    @Test fun entryPointMustImplementSourceOrFactory() {
        try {
            SourceInstantiator.instantiate(listOf(WrongType::class.java.name), WrongType::class.java.classLoader!!)
            fail("Unexpected type must not be registered")
        } catch (_: IllegalStateException) { }
    }
}
