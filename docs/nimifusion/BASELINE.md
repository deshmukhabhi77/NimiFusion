# Baseline checkpoint — 26 December 2026

Host: Nimiflow 1.0.10 / build 86, commit `145b796c3c888352cf983573b0eecffc20fd8e59`.

## Source and published artifact

- All 1,647 tracked baseline files matched the published source archive byte-for-byte.
- Published APK SHA-256: `bb249b4391d229bb34621197db365c45f9a4309e92e1c464f7ded230b9193fc0`.
- Published signer certificate SHA-256: `1df2ff0f05bbb27ac89b7d6c2397e3011c600b96a5cea86d72facea066f28564`.
- Android APK signature verification and 16 KB ZIP alignment checks passed for the published APK.
- The published artifact contains 44 native library entries across arm64-v8a, armeabi-v7a, x86, and x86_64. ZIP alignment alone is not an independent full ELF audit.

## Fresh local checks

Three existing branding/navigation resource checks passed. All 40 targeted unit regressions passed with no failures, errors, or skipped tests:

| Suite | Passes |
|---|---:|
| DecoderRecoveryPolicyTest | 5 |
| ExtensionHealthTest | 6 |
| NimiEnginePolicyTest | 5 |
| NimiflowUpdateSecurityTest | 11 |
| APIRepositoryObserverTest | 3 |
| SettingsDashboardLayoutTest | 3 |
| NimiflowOrbNavigationTest | 3 |
| OrbCinemaGeometryTest | 4 |

Release build status: **unsigned release assembly succeeded** on the unchanged tagged source. The resulting APK is 76,124,061 bytes, SHA-256 `ff1978f2e05840a3a739fcce793ec341acba28ea4ea644083d50981f29cc6b65`. Its package/version is `com.dhiyugata.nimiflow` / `1.0.10` / `86`; it is unsigned as intended. Its 16 KB ZIP alignment check passed, and all 44 native library entries match the published baseline byte-for-byte. This is not a signed NimiFusion APK or a claim of a byte-for-byte match with the original signed APK.

## Build setup

JDK 17; Gradle 9.4.1; Android Gradle Plugin 9.1.1; Kotlin 2.4.0; Android SDK Platform 37.0; build tools 36.0.0; Media3 1.9.3. App minimum SDK 23, target SDK 36, JVM target 11. Required Android SDK licence acceptance was authorized by the owner and recorded in the build environment.

The first local assembly process stopped unexpectedly after tests passed. The assembly-only retry uses one Gradle worker, a 2 GiB Gradle heap, and in-process Kotlin compilation. These are build-environment settings; the tagged application source and dependency declarations were not edited.

## Interpretation

The initial NimiFusion checkpoint changes project documentation only. Runtime source remains the reviewed Nimiflow baseline, including its original app ID and updater. Neither dual-extension integration nor a signed NimiFusion APK exists yet.

Physical-device startup/memory/frame timing, real-source playback, repeated lock/unlock, signed-beta installation, and Play Protect checks for future combined artifacts remain pending. Unit tests and successful compilation cannot establish those results.

Upstream evidence: [release](https://github.com/deshmukhabhi77/Nimiflow/releases/tag/nimiflow-v86) and [original CI run](https://github.com/deshmukhabhi77/Nimiflow/actions/runs/51930733128).
