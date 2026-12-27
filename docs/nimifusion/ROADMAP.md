# NimiFusion milestones

The app remains a Kotlin Android project. Nimiflow is the host; both extension systems retain separate store management and browsing.

Current checkpoint: the host baseline and [foundation implementation](FOUNDATION.md) passed their build/CI gates. The [compatibility spike](RUNTIME.md) adds the selected anime source API and an artifact-reviewed installed-APK loader behind the disabled backend flag. Its 25 new tests join the 43 host regressions. Store parsing, user review/installation screens, real APK execution on Android, browsing and playback integration remain open; this is not a completed dual-backend app.

1. **Baseline checkpoint:** verify published source/APK, execute the 40 targeted regressions, and build the unchanged unsigned release. Record physical-device measurements separately.
2. **New app foundation:** dedicated NimiFusion app ID/label, update endpoint, signing configuration, CI, and a disabled-by-default additional-backend flag. Verify side-by-side installation and host playback.
3. **Extension runtime:** compatible source API, network/preferences services, APK loader/installer, store parser, and artifact trust. Test extension API generations 14, 16, and 17.
4. **Browsing/settings:** Nimiflow and Nimivue bottom tabs with source-scoped search, separate extension settings, and correct back/state restoration.
5. **Playback adapter:** resolve hosters/videos and preserve headers, cookies, subtitles, supported audio tracks, resume position, and capability requirements for the host player. Identify sources needing additional runtime support explicitly.
6. **Shared data:** backend-aware library/progress/download identities, migrations, explicit imports, and backup/restore without collisions.
7. **Performance and beta:** benchmark startup/scrolling/memory, test decoder ownership and repeated lock/unlock on physical devices, verify a signed beta and updates, then assess release readiness.

The first integrated test APK should demonstrate one working end-to-end source from each extension system. That milestone does not establish compatibility with every third-party extension.

Release gates include no unresolved critical failures in the selected compatibility matrix, preserved data across supported updates, and testing of the actual signed artifact. Physical-device playback and Play Protect outcomes cannot be inferred from compilation or unit tests.
