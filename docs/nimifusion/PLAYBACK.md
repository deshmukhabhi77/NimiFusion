# Nimivue playback preview

Prepared 28 December 2026. Nimivue episodes can now open the existing Nimiflow/Media3 player in an explicit `-PnimivuePreview=true` debug build. Normal builds and every release retain the disabled execution flag. No additional native player, codecs, updater or production key is introduced.

## Workflow

Install/review an extension through Nimivue stores, refresh the Nimivue tab, browse a title and tap an episode. Choose a server, then a stream quality. Confirm embedded/default audio or one of the source's external audio languages, then Play. The first external audio track is initially selected when available; embedded language/track selection remains in the player. Subtitles are passed to the existing subtitle selector. Returning from the player restores the browsing screen.

This increment plays one explicitly selected episode/quality. Persistent Nimivue history, cross-session resume, library entries, downloads, casting and next/previous episode generation are not implemented. Playback uses null host history IDs so it cannot overwrite Nimiflow's integer-keyed episode data. Existing player controls retain in-session seek/position handling. After process death, return to the source and select the episode again; signed stream URLs and credentials are never serialized into navigation arguments or saved state.

## Source resolution

`nimivue-playback` adapts API 14's Rx video list and legacy lazy URL resolver, API 16/17 hosters and embedded/lazy video lists, and the HTTP source's modern `resolveVideo` hook. Source-specific episode/hoster/video memo remains on the original API objects during resolution. The adapter checks loaded-source approval and exact installed artifact identity before and after operations, and again before handing a stream to the player. Updating/reviewing a different APK invalidates previously displayed stream choices.

Work runs on IO with a 45-second coroutine deadline. Cancellation and stale-request checks prevent late results from navigating or replacing the active dialog. Limits are 128 hosters, 256 video choices, 64 subtitles, 32 external audio tracks, 512 timestamp records and 32 KiB of supplied headers. As with browsing, trusted plugin code runs in the host process; cancellation cannot forcibly terminate a plugin blocking a thread.

HTTP(S) media, subtitle and external audio URLs are accepted. File/content/magnet URLs, URL credentials/fragments, source-managed localhost server placeholders, MPV arguments and FFmpeg arguments produce explicit unsupported/invalid messages. The adapter does not silently discard required player-engine options. MP4/progressive URLs and path-identified `.m3u8`/`.mpd` manifests are mapped to the corresponding host media type. Extensionless manifests requiring additional type detection, DRM/custom protocols, source-managed local servers, automatic challenge solving and custom source interceptors remain compatibility limits. Timestamp metadata is retained in the resolved plan but is not connected to the skip/chapter UI yet.

## Media transport and lifecycle

Only `NimivuePlayerLink` selects the new data-source factory in the player. Existing Nimiflow links retain their original client, provider interceptors, cache and Cronet path. Nimivue video/manifest/segment, subtitle and selected external audio requests use a dedicated OkHttp client with the existing Android WebView cookie jar. This shares this app's persistent cookie store, not a per-source sandbox. Source-specific custom OkHttp interceptors are not imported.

Source User-Agent, Referer and other ordinary headers apply to media requests. Explicit Cookie/Authorization/Proxy-Authorization headers are limited to the original stream origin, including scheme and port. Redirected requests and sidecar tracks on other origins get only cookies valid for their actual URL. The network interceptor applies this policy to each exchange. Range, Host, connection, length and encoding headers remain owned by the HTTP/media stack. HTTP-to-HTTPS redirects are supported; an HTTPS stream cannot downgrade to HTTP. There is no whole-stream call timeout, so long playback is not cut off after a fixed duration; stalled reads retain a 30-second timeout. No separate media-byte disk cache is added.

The generator revalidates its playback session before publishing links. Its client is closed and removed from the pending generator registry on normal player destruction, with configuration changes excluded; navigation failure also closes the pending generator. Already acquired playback is not an execution sandbox or a remote URL revocation service: stopping active playback remains the user's control, while subsequent source operations/playback starts revalidate trust.

## Verification

The unit regression gate adds 16 resolver tests and 6 header-policy tests to the existing 123. Cases cover legacy/modern/lazy resolution, source identity, artifact changes during and after selection, headers/tracks, media types, empty lists, unsupported options, invalid URLs and cancellation. Header tests cover same-origin segments, cross-host/port/scheme requests and transport-owned headers.

Android CI installs the three synthetic extension APKs and runs the existing browsing/trust tests. Four additional playback tests use locally generated original silent test video, silent AAC and a synthetic WebVTT file, without downloading media. The API 14/16/17 fixtures resolve MP4/HLS/DASH respectively. Media3 must decode and render a frame, expose the expected format and seek successfully. MP4 also exercises subtitle/external-audio requests. The local server rejects missing source headers and records cookie delivery. Another test verifies credential removal across an actual HTTP redirect. Results are recorded in CI and must not be inferred from test compilation.

These tests validate installed fixture execution and Media3/transport behavior, not every third-party extension or the complete phone UI. Physical Samsung A15/Android 17 fullscreen lock/unlock, background/foreground, decoder ownership, thermal/memory behavior, accessibility/TV focus, UI restoration and Play Protect results remain release gates. The 44 reviewed native-library entries must remain unchanged. See [ROADMAP.md](ROADMAP.md) for shared data and beta work.
