// NimiFusion: reviewed Android compatibility port; see docs/nimifusion/RUNTIME.md.

sealed class Video

data class VideoUrl(val url: String) : Video()
