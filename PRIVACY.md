# NimiFusion foundation privacy and data handling

Foundation alpha 0.1.0-alpha01 — 27 December 2026. This is a source-based description, not a completed device traffic capture or independent privacy certification.

The Kotlin Android app stores library/history, preferences, downloads, extension configuration, caches, and local diagnostics for its existing host features. Backups and logs can contain personal information. NimiFusion's application ID is distinct from Nimiflow and Nimivue; another app's private data is not automatically imported. Exported backups and shared files can remain accessible through Android's permitted file flows.

The inherited manifest and host runtime retain network/file access, notification and APK-installation request capability, package visibility, biometric support, and TV/foreground-service functionality. Android permission and file-picker choices control applicable access. This foundation does not redesign those inherited permissions. Provider traffic can include cleartext or inherited relaxed TLS paths; do not assume all extension traffic has the protections used by the separate app updater.

App-update discovery, background checks, and app-update downloads are disabled in this foundation. The app does not query Nimiflow's release channel. Extension management, selected media/image sources, metadata services, optional account/sync services, and casting may still communicate over the network as their features require. These services can receive network requests, IP addresses, credentials/tokens, and playback/sync information needed for their functions. Third-party extensions run within the app's permissions and have their own behaviour and privacy practices.

The additional Nimivue extension runtime is not loaded in this milestone. The Nimivue store manager makes HTTPS requests to store/catalog/APK URLs only through user actions. Store URLs, publisher pins, review bindings and exact-artifact approvals are saved in this app’s preferences; candidate APKs use private cache storage. Store removal revokes approvals recorded through that enrollment and retains installed packages/library data. Installation permission and confirmation remain controlled by Android. No new remote telemetry or crash-reporting service is added by the foundation changes. This does not certify the behaviour of every inherited dependency or installed extension.

Use app/Android controls to remove downloads, uninstall extensions, or clear storage. Export data before clearing storage or uninstalling. Exported backups and remote account data may require separate deletion. Redact tokens, secret-bearing URLs, and personal information before sharing diagnostics. App support: https://github.com/deshmukhabhi77/NimiFusion/issues.

The [original Nimiflow privacy notice](docs/nimifusion/UPSTREAM_NIMIFLOW_PRIVACY.md) is preserved as historical source documentation; its production/update-channel statements describe that upstream version.
