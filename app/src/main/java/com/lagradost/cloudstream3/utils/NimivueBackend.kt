package com.lagradost.cloudstream3.utils

import android.app.Application
import com.dhiyugata.nimifusion.runtime.NimivueRuntime
import com.lagradost.cloudstream3.BuildConfig

/** Host boundary; intentionally unused by startup until store/review UI and device checks exist. */
internal object NimivueBackend {
    fun create(application: Application): NimivueRuntime? =
        NimivueRuntime.create(application, BuildConfig.NIMIVUE_EXTENSIONS_ENABLED)
}
