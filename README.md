# NimiFusion

Native Android development in Kotlin, based on Nimiflow, with planned support for two extension systems inside one app.

**Development status:** alpha `0.1.0-alpha01` has its own app identity and build pipeline. It retains the Nimiflow player and extension runtime. Separate tabs provide [Nimivue browsing](docs/nimifusion/BROWSING.md) and [episode playback](docs/nimifusion/PLAYBACK.md) through an explicit experimental debug build. Normal builds keep that execution backend disabled. [Store management and reviewed installation](docs/nimifusion/STORES.md) are under Settings → Extensions. Shared Nimivue history/downloads and physical-device validation remain open; app updates remain disabled pending a reviewed signed release.

## Planned experience

| Area | Behaviour |
|---|---|
| Nimiflow tab | Browse and search Cloudstream-compatible sources |
| Nimivue tab | Browse and search Aniyomi-compatible sources |
| Library | Saved titles and progress with source-system identity |
| Downloads | Download management across supported sources |
| Settings → Extensions | Separate Nimiflow repositories and Nimivue stores |
| Playback | Nimiflow's Media3 player by default; additional capabilities evaluated through compatibility testing |

## Baseline

Host source: [`145b796c3c888352cf983573b0eecffc20fd8e59`](https://github.com/deshmukhabhi77/Nimiflow/commit/145b796c3c888352cf983573b0eecffc20fd8e59), published as [Nimiflow v86](https://github.com/deshmukhabhi77/Nimiflow/releases/tag/nimiflow-v86).

On 26 December 2026, all 1,647 tracked baseline files matched the published source archive. The original APK checksum and certificate were verified, and the 40 targeted regression tests passed in a fresh local run. See [baseline evidence](docs/nimifusion/BASELINE.md) for the build outcome and remaining device checks.

## Development

The inherited build uses JDK 17, Gradle 9.4.1, Android Gradle Plugin 9.1.1, Kotlin 2.4.0, Android SDK Platform 37.0, build tools 36.0.0, and Media3 1.9.3. Set up the Android SDK and accept its required licences before building.

```bash
bash .github/scripts/nimiflow-regression.sh
python3 .github/scripts/verify-regression-results.py
bash .github/scripts/nimiflow-gradle.sh :app:assembleStableRelease --console=plain
```

Debug candidates use `com.dhiyugata.nimifusion.debug`; unsigned release candidates use `com.dhiyugata.nimifusion`. No permanent release signing key is included or provisioned. See the [foundation guide](docs/nimifusion/FOUNDATION.md) for signing configuration, disabled features, build outputs, and device checks.

## Roadmap and provenance

- [Implementation milestones](docs/nimifusion/ROADMAP.md)
- [Source provenance](UPSTREAMS.md)
- [Original Nimiflow README](docs/nimifusion/UPSTREAM_NIMIFLOW_README.md)

Existing source licences and [attribution](ATTRIBUTION.md) are retained. Nimiflow derives from [Cloudstream](https://github.com/recloudstream/cloudstream). See [LICENSE](LICENSE) and component notices for the inherited code.
