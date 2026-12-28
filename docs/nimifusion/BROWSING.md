# Nimivue browsing preview

Prepared 28 December 2026. The five top-level destinations are Nimiflow, Nimivue, Library, Downloads and Settings on phone and navigation rail. Nimiflow search remains available through its home search button and the existing search deep link. The two extension managers retain separate settings routes.

## Build and try

Normal debug and every release build keep `NIMIVUE_EXTENSIONS_ENABLED=false`. For an experimental debug build:

```sh
./gradlew -PnimivuePreview=true :app:assembleStableDebug
```

Successful CI runs also provide a `NimiFusion-browsing-preview-<commit>` artifact. This is a development APK with an ephemeral debug signing key, not a production release or OTA update. CI checks both generated flags: preview debug true, release false, with app updates false in both.

Install a source through Settings → Extensions → Nimivue stores and explicitly review/trust the installed APK. Open Nimivue and refresh its approved sources. The preview loads only packages whose exact installed APK is still approved and whose publisher matches a current store enrollment. It does not auto-approve already installed extensions. Unsupported/torrent and adult extensions are excluded. Removing a store or revoking trust prevents subsequent source operations; package/version/bytes changes require fresh approval. Discovery checks installed metadata without downloading indexes or executing source code.

Source selection exposes Popular, Latest when supported, source-scoped search, explicit pagination, title details, seasons, and episodes. The subsequent [playback adapter](PLAYBACK.md) lets episodes open server/quality/audio selection and the host player in the experimental debug build. This preview does not add Nimivue items to the host library or downloads.

## Compatibility and state

`NimivueBrowser` calls the runtime approval boundary before every operation. Runtime checks the installed identity again before returning a completed operation. All source calls run on IO with a 30-second coroutine deadline; the Rx bridge unsubscribes on cancellation. This cannot forcibly interrupt a trusted plugin blocking a thread or sandbox malicious code; extensions run in the host process with its permissions.

API 14 uses legacy Rx details/episodes, API 16 uses suspend details/episodes/seasons, and API 17 uses combined updates. Popular/latest/search use the compatible suspend entry points, including inherited legacy Rx bridges. Default source filters are supplied. Custom filter forms, source preference screens, automatic challenge handling and additional torrent/JavaScript services are not implemented; these sources may fail with a retryable message.

Identity includes backend, installed package, source ID and source URL; episode identity additionally retains its parent title URL. Titles with equal names and different URLs remain separate. Source-specific memo JSON survives title/episode conversion. Results are bounded to 500 entries per page, 5,000 loaded titles, 500 seasons and 10,000 episodes. Source URLs remain opaque identifiers, not navigation intents.

Changing requests cancels preceding work; cancelled/stale responses do not publish into the active screen. Android saved state records the selected source, submitted search/mode and a bounded serialized host-owned title snapshot, without extension class instances or APK paths. Restoration reloads approved installed sources before using the snapshot; listing/episode data is refetched after process recreation. Compose list state retains scrolling across tab switches and rotation. Back navigates from a season/title to its parent/list and then sources. Parent season history is bounded to 16 and is not persisted after process death.

## Validation and remaining gates

The regression gate adds 12 browsing tests to the existing 111. They exercise the three API generations, season routing, opaque memo preservation, source identity, search/filter forwarding, pagination bounds, duplicate handling, serialization and Rx cancellation. Navigation contracts preserve the five new menu entries, legacy search destination, home search access, existing artwork and store routes.

An isolated CI job builds three `testOnly` synthetic APK flavors, installs them on AOSP API 35, and checks unapproved-load rejection without constructor execution, explicit exact-artifact approval, a two-source factory, DEX class-loader separation, popular/latest/search/pagination/details/episodes and revocation. These fixtures are compiled against this port's API, with no real network/media or third-party extensions. They are not proof of historical binary compatibility for every extension. The fixture module is included only with `-PnimivueFixtures=true` and never becomes an app dependency. CI fails if any of its three Android tests is missing or skipped.

Actual Android results are recorded in the linked pull request/CI, not inferred from compiling the test APKs. Physical phone/TV rendering, accessibility/focus, installer/unknown-source permission round trips, package replacement while browsing, preference/cookie persistence, repeated rotation/process death, real-source compatibility and playback remain release gates. No Samsung reboot, Play Protect, production signing or OTA claim follows from this milestone. The player and the 44 reviewed native libraries remain unchanged.
