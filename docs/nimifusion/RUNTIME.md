# Nimivue compatibility spike

This increment adds an Android source API and a dormant installed-extension runtime. This original increment does not enable a second browsing tab or playback adapter. The subsequent [store milestone](STORES.md) implements the store manager, reviewed downloader and Android installer handoff without activating source execution. `NIMIVUE_EXTENSIONS_ENABLED` remains false in every app variant. The host boundary returns before setting up services while that flag is false.

## Reviewed source

The selected donor is Nimivue-Development commit `19a4a194a79678bb23b01abc7183b8c808cee8c4` (reviewed build 2018). Only selected anime API, HTTP/Rx utilities and notices are ported. No private Git history, app database, updater, credentials, manga reader, MPV/native player or torrent engine is imported. `runtime-source-map.json` records original blob identities and destination paths. The donor NOTICE and Apache-2.0 text are retained in the app's license assets; the root GPL-3.0 host license remains unchanged.

The `eu.kanade.tachiyomi.animesource`, network and utility JVM names are preserved. Legacy Video constructors, the API-16 hidden constructor/copy overloads, Rx methods, API-17 memo models, hosters, lazy-video fields, external tracks, timestamps and capability arguments remain available. Consumer keep rules protect these names in future shrinking builds. Release shrinking itself remains disabled in the host and has not been validated by this spike.

Android actual/expect helpers are combined into an Android-only library. The Compose stability annotation is omitted from the filter-list model to keep this API independent of the donor UI toolkit. HTTP-server logging uses Android logging. Two recursive catalogue defaults now fail explicitly for missing hoster support or return embedded hoster videos. The Rx helper explicitly aliases its coroutine bridge.

## Runtime boundary

The loader accepts a package name, not an APK path. Android's package manager must identify it as an installed anime extension with a supported manifest API generation (14, 16 or 17). Split APKs, missing metadata, multiple signers, writable APKs, zero/oversized files and incompatible APIs are rejected. Hashing is cancellable and bounded to 64 MiB; this is an initial compatibility limit, not a universal extension-size guarantee.

Execution approval binds the package name, version code, current signing-certificate SHA-256 and exact installed APK SHA-256. Approval is persisted only through an explicit review method after re-reading the installed candidate. Updates or changed bytes/signers require review again. Review-required results do not construct a class loader or source. Revocation removes the current registry entry. Private-file and Shizuku installation are absent.

Source/factory construction preserves the shared API class identity through a parent-owned namespace list; extension implementation/dependency classes use child-first loading. The instantiated entry point must belong to the extension loader. Unknown types, duplicate IDs within one extension and empty/oversized source lists are rejected. Registry identity contains backend, package and source ID. Installed identity and approval are revalidated before handing a source to a caller; current hashing is intentionally conservative and should be profiled before introducing a cache.

The runtime provides Application, JSON and network services through the donor-compatible Injekt API. Standard preference APIs retain their key strings while using a `nimivue_` storage prefix. The HTTP client has its own bounded disk cache and timeouts. Cookies use Android's persistent WebView cookie manager, shared with WebViews in this app; there is no per-extension cookie sandbox. The `cloudflareClient` getter is only a compatibility alias to the regular client. Automatic challenge handling, donor DNS preferences and JavaScript/torrent services are not implemented.

These modules run trusted code in the host process and under host permissions. Class loaders and review records provide organization and execution policy, not security isolation or crash containment. Uncooperative extension code cannot be reliably stopped with coroutine cancellation. Uninstall/update lifecycle notifications, operation cancellation during revocation and resource ownership still need device integration before enabling the feature.

## Dependency changes

New Java/Kotlin dependencies are RxJava 1.3.8, the donor's patched Injekt revision `91edab2317`, NanoHTTPD 2.3.1 and kotlinx-serialization-json-okio 1.11.0. Existing host versions of OkHttp 5.3.2, Jsoup, serialization, coroutines and preferences are reused. The donor's OkHttp 5.4.0, Conscrypt 2.5.3 and native-player dependencies are not adopted. Injekt's MIT text and NanoHTTPD's BSD text are included with the donor notices. RxJava is Apache-2.0. A full combined native/license audit remains the release gate documented in the main plan.

## Verification and remaining gates

The new targeted suite contains 25 tests, in addition to the 43 host regressions. Tests cover legacy Rx/suspend catalogue behavior, absent hoster behavior, preservation of playback metadata, local-server capability markers, HTTP cancellation/response ownership, artifact approval invalidation, source keys, manifest validation, factory construction and duplicate source rejection.

Three binary probes compile against minimal historical Video constructor declarations and then execute the resulting probe bytecode against the real ported API, without shipping the compile-only stubs in the runtime class path. These exercise API-14, API-16 and API-17 model constructor descriptors. They are not complete real-extension compatibility tests or Android DEX-loading tests.

The original runtime gate has 68 regressions; the subsequent store milestone adds 43, for a current total of 111. CI must pass the full regression gate, build debug and unsigned release APKs, and confirm the same 44 baseline native entries. The store parsers, publisher/artifact review UI and Android installation handoff are now implemented in the store milestone. Before enabling the backend, complete Android installation tests, extension lifecycle observers, real APK fixtures for each API generation on Android, preference/cookie persistence, source diagnostics and the browsing adapter. Before playback, implement capability-aware Media3 conversion and complete signed-device/lock-unlock/Play Protect checks.
