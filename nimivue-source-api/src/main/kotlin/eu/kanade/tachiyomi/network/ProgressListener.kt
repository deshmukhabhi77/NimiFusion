// NimiFusion: reviewed compatibility port; see docs/nimifusion/RUNTIME.md.
package eu.kanade.tachiyomi.network

interface ProgressListener {
    fun update(bytesRead: Long, contentLength: Long, done: Boolean)
}
