# Nimivue stores and installation

Settings → Extensions opens a two-system chooser. Nimiflow repositories retain their existing manager and deep-link destination. Nimivue stores open the store/catalog/review screen. The subsequent [browsing preview](BROWSING.md) loads approved installed sources only in explicitly enabled debug builds; playback and app updates remain disabled.

## User workflow

1. Enter an HTTPS index URL. An independently obtained publisher fingerprint can be entered as well. Legacy `index.min.json` URLs are normalized to their metadata `repo.json`.
2. Review the canonical index URL, store name and publisher fingerprint before adding. With no advertised publisher, an explicit fingerprint is required. A downloaded APK or an installed extension never supplies a new store's trust anchor.
3. Open a store to fetch and search its extension catalog. Unsupported API generations and torrent extensions cannot be downloaded through this screen.
4. Download and review the APK. Package, version, extension API, publisher signing lineage and any published checksum must match. The review shows the actual APK hash, current signer and declared Android permissions.
5. Confirm installation through an Android system handler. If Android has not granted this app permission to request installs, open Android's source-permission page; returning requires tapping Install again. Play Protect remains enabled and Android retains installation control.
6. On return, read the installed APK through PackageManager and compare its exact hash with the reviewed download. Installer result codes are not proof of installation. A separate explicit review saves execution trust. Existing installed packages can also be reviewed against a selected store publisher; their actual installed version/hash are shown.

Trust review and inspection do not initialize Injekt, create a source class loader or enable the additional runtime. Trust is still bound to package/version/current signer/exact APK bytes. Removing a store revokes approvals recorded through that enrollment, while retaining Android-installed packages and library data. Re-enrolling the same URL creates a new identity, invalidating stale selections.

## Formats and limits

The store wire model follows the selected Nimivue donor at `19a4a194a79678bb23b01abc7183b8c808cee8c4`; the schema/model and service reference blobs are recorded in `runtime-source-map.json`. Supported inputs include legacy metadata/list JSON, newer embedded/separate-list JSON, protobuf metadata/lists, and gzip payloads. JSON whitespace/BOM handling and protobuf field-1 newline bytes are distinguished, including a 123-byte first protobuf value that can resemble a JSON brace.

Metadata transport is separate from provider sessions: no WebView cookies or host authentication is sent. URLs and every redirect must remain HTTPS without embedded credentials or fragments. HTTP and metadata redirects each have five-request/hop limits. Encoded and expanded indexes are limited to 8 MiB, JSON nesting to 64 levels, catalogs to 10,000 packages, and source lists to 128 per extension. APKs remain capped at 64 MiB. These are compatibility limits, not guarantees of support for every store.

The publisher pin cannot silently change on refresh, migration or installation. A signing-key rotation is accepted only when the platform reports the pinned certificate in the APK's signing history alongside its current signer. Archive parsing before installation is metadata inspection; Android's installation verification and subsequent installed-artifact inspection remain required.

Downloads use private cache files, bounded cancellable streaming, fsync, read-only staging and atomic rename. No downloaded APK path is executed by the extension loader. Pre-install revalidation checks the selected enrollment, publisher, file ownership, bytes and metadata again. FileProvider shares only the reviewed URI with an Android system handler. Cancellation/failure removes partial candidates; abandoned candidates older than a day are cleaned when the manager is opened. Process death never resumes an installation automatically; a fresh explicit review/download may be required.

## Validation scope

The store suite adds 43 local tests to the previous 68. Tests use local fixtures and injected HTTP/metadata inspectors, covering independent protobuf wire samples, legacy/modern/gzip indexes, malformed/deep/oversized input, migration publisher changes, missing pins, store removal/re-enrollment, redirect downgrade/loops, streaming limits, APK selection binding, cancellation cleanup, changed bytes, protected host package rejection and staging-directory ownership.

These tests do not install a real APK or verify Android's PackageManager/installer implementation. The screens are compiled and their navigation contract is checked, but actual phone/TV rendering, permission round trips, cancellation/back/rotation/process restoration during installation, signing rotation and source execution require Android-device tests. Complete those checks, source browsing and playback conversion before enabling the backend. Signing/OTA and Play Protect acceptance for a combined production artifact remain separate release gates.

The only new dependency is kotlinx-serialization-protobuf 1.11.0, using the host's serialization version. The Media3 player, Cloudstream API and baseline native libraries are unchanged. Selected donor component notices and Apache-2.0 licensing remain included; no private Git history, donor updater, MPV, new native decoder or private/Shizuku installer is imported.

Android implementation references: [source-install permission](https://developer.android.com/reference/android/content/pm/PackageManager#canRequestPackageInstalls()), [SigningInfo](https://developer.android.com/reference/android/content/pm/SigningInfo), [FileProvider](https://developer.android.com/reference/androidx/core/content/FileProvider).
