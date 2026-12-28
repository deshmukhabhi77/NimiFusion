package com.lagradost.cloudstream3.utils

import android.app.Application
import com.dhiyugata.nimifusion.runtime.NimivueRuntime
import com.lagradost.cloudstream3.BuildConfig

/** Build-gated host boundary; opening the preview tab controls initialization, never app startup. */
internal object NimivueBackend {
    fun create(application: Application): NimivueRuntime? =
        NimivueRuntime.create(application, BuildConfig.NIMIVUE_EXTENSIONS_ENABLED)
}
