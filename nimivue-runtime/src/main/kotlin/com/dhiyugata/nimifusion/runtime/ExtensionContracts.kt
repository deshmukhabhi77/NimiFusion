package com.dhiyugata.nimifusion.runtime

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.AnimeSourceFactory
import kotlinx.serialization.Serializable

@Serializable
data class ExtensionArtifact(
    val packageName: String,
    val versionCode: Long,
    val signerSha256: String,
    val apkSha256: String,
) {
    init {
        require(packageName.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")))
        require(versionCode > 0)
        require(signerSha256.matches(Regex("[0-9a-f]{64}")))
        require(apkSha256.matches(Regex("[0-9a-f]{64}")))
    }
}

data class ExtensionCandidate(
    val artifact: ExtensionArtifact,
    val displayName: String,
    val apiLevel: Int,
    val entryPoints: List<String>,
    val isNsfw: Boolean,
    val isTorrent: Boolean,
)

object ExtensionMetadata {
    val supportedApiLevels: Set<Int> = setOf(14, 16, 17)
    const val MAX_APK_BYTES = 64L * 1024 * 1024
    const val MAX_SOURCES = 128

    fun apiLevel(metadata: Int, versionName: String?): Int? {
        val value = if (metadata != 0) metadata.toString() else versionName?.substringBeforeLast('.')
        return when (value) {
            "14", "14.0" -> 14
            "16", "16.0" -> 16
            "17", "17.0" -> 17
            else -> null
        }
    }

    fun entryPoints(packageName: String, metadata: String?): List<String> {
        require(!metadata.isNullOrBlank()) { "Missing source classes" }
        val classes = metadata.split(';').map { name ->
            val trimmed = name.trim()
            if (trimmed.startsWith('.')) packageName + trimmed else trimmed
        }
        require(classes.size in 1..MAX_SOURCES && classes.distinct().size == classes.size)
        require(classes.all { it.matches(Regex("[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)+")) })
        return classes
    }
}

@Serializable
data class SourceKey(val backend: String = "nimivue", val packageName: String, val sourceId: Long)
@Serializable
data class SourceDescriptor(val key: SourceKey, val name: String, val lang: String, val apiLevel: Int, val supportsLatest: Boolean = false)

/** Pure class-resolution boundary, also exercised by local fixtures without executing APKs. */
internal object SourceInstantiator {
    fun instantiate(classes: List<String>, loader: ClassLoader): List<AnimeSource> {
        val sources = classes.flatMap { name ->
            val type = Class.forName(name, false, loader)
            require(type.classLoader === loader) { "Source must belong to its extension class loader" }
            when (val instance = type.getDeclaredConstructor().newInstance()) {
                is AnimeSource -> listOf(instance)
                is AnimeSourceFactory -> instance.createSources()
                else -> error("Entry point is not a source or source factory")
            }
        }
        require(sources.size in 1..ExtensionMetadata.MAX_SOURCES)
        require(sources.map { it.id }.distinct().size == sources.size) { "Duplicate source IDs in extension" }
        return sources
    }
}
