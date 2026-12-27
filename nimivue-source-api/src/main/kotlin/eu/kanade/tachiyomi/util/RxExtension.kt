// NimiFusion: reviewed Android compatibility port; see docs/nimifusion/RUNTIME.md.
package eu.kanade.tachiyomi.util

import rx.Observable
import tachiyomi.core.common.util.lang.awaitSingle as awaitRxSingle

suspend fun <T> Observable<T>.awaitSingle(): T = awaitRxSingle()
