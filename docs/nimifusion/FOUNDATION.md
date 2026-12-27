# NimiFusion foundation alpha

Prepared 27 December 2026. This milestone separates the new app's identity and build pipeline from Nimiflow before adding a second extension runtime.

| Variant | Application ID | Launcher label |
|---|---|---|
| Stable release | `com.dhiyugata.nimifusion` | NimiFusion |
| Stable debug | `com.dhiyugata.nimifusion.debug` | NimiFusion Debug |
| Preview release | `com.dhiyugata.nimifusion.prerelease` | NimiFusion Preview |

Version is `0.1.0-alpha01`, version code 1. The preview flavor adds its existing `-PRE` suffix. File-provider authorities and player task affinity derive from each variant's application ID. Existing generic Cloudstream deep links are retained for extension compatibility; Android may offer an app chooser when multiple compatible apps are installed. There is no automatic import of another app's private database.

## Enabled functionality

The existing Nimiflow/Cloudstream extension runtime and Media3 player remain the host. The externally referenced `com.lagradost.cloudstream3` API namespace and library source are retained. Existing Nimi artwork is retained in this foundation milestone. User-facing app labels, source/support links, backup names, and update identity now refer to NimiFusion.

`NIMIVUE_EXTENSIONS_ENABLED` is compiled as false. The subsequent [compatibility spike](RUNTIME.md) includes a source API and installed-APK loader, but no additional runtime is activated or presented as a working tab. The subsequent store milestone adds review/installation UI; Android-device execution checks and source browsing remain required before enabling it.

## App updates

`APP_UPDATES_ENABLED` is compiled as false. Foreground discovery, background scheduling/work, and verified APK download/installer entry points are gated. Settings explain that app updates will follow the first signed release. There is no fallback to Nimiflow's update channel.

The future release parser accepts only the NimiFusion repository, `nimifusion-v<versionCode>` tags, and `NimiFusion-v<versionCode>.apk` assets. Existing package, version, signing-certificate, size, HTTPS, redirect, and optional checksum verification remain in place. Changing a configuration flag alone is not release approval: provisioning, signed-artifact/device verification, and review are still required.

## Signing

Unsigned release builds are supported without credentials. To sign a release later, supply all four environment variables together:

- `NIMIFUSION_KEYSTORE_PATH`
- `NIMIFUSION_STORE_PASSWORD`
- `NIMIFUSION_KEY_ALIAS`
- `NIMIFUSION_KEY_PASSWORD`

Partial configuration fails the build without printing values. The project no longer reads Nimiflow's or generic inherited signing variables. No permanent production key has been generated or provisioned by this milestone; choose and securely back up that identity before publishing a signed release. Keep credentials and keystores outside Git.

Debug APKs use Android's development signing configuration and are for testing. They do not establish the future production signing identity.

## Checks and CI

The NimiFusion CI workflow runs on pull requests to `main`, pushes to `main`, and manual dispatch. It uses pinned actions, read-only repository permissions, no signing secrets, JDK 17, pinned Android SDK packages, one Gradle worker, and a 2 GiB Gradle heap with in-process Kotlin compilation. No release/OTA publication job is included.

Required checks include the 40 inherited regressions plus three foundation tests and 25 compatibility-spike tests plus 43 store tests, retained artwork/navigation checks, debug and unsigned release builds, and packaged-APK validation. The latter checks app IDs, labels, version, provider/task-affinity isolation, expected signing state, 16 KB ZIP alignment, and exact equality of all 44 native entries with the reviewed baseline inventory. ZIP alignment does not replace full ELF/device validation.

CI uploads test candidates and evidence for seven days. Release APKs remain unsigned in this workflow. Physical-device side-by-side installation, lock/unlock playback, memory/frame measurements, and Play Protect acceptance of a signed combined build remain separate device checks.
