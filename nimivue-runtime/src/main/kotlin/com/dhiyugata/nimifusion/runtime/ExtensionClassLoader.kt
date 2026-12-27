package com.dhiyugata.nimifusion.runtime

import dalvik.system.PathClassLoader

/** Child-first dependencies, with host-owned API identities always supplied by the parent. */
internal class ExtensionClassLoader(path: String, parent: ClassLoader) : PathClassLoader(path, null, parent) {
    override fun loadClass(name: String, resolve: Boolean): Class<*> {
        if (parentOwned(name)) return super.loadClass(name, resolve)
        synchronized(this) {
            val type = findLoadedClass(name) ?: try { findClass(name) } catch (_: ClassNotFoundException) {
                super.loadClass(name, false)
            }
            if (resolve) resolveClass(type)
            return type
        }
    }

    companion object {
        private val parentPrefixes = listOf("java.", "javax.", "android.", "androidx.", "kotlin.", "kotlinx.",
            "eu.kanade.tachiyomi.animesource.", "eu.kanade.tachiyomi.network.", "eu.kanade.tachiyomi.util.",
            "tachiyomi.core.common.", "mihon.core.common.", "uy.kohesive.injekt.", "dev.mihon.injekt.",
            "okhttp3.", "okio.", "rx.", "org.jsoup.", "fi.iki.elonen.")
        internal fun parentOwned(name: String): Boolean = parentPrefixes.any(name::startsWith)
    }
}
