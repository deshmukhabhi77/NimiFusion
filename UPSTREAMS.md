# Source provenance

## Host baseline

| Field | Value |
|---|---|
| Repository | https://github.com/deshmukhabhi77/Nimiflow |
| Release | Nimiflow 1.0.10 / build 86, `nimiflow-v86` |
| Commit | `145b796c3c888352cf983573b0eecffc20fd8e59` |
| Source tree | `481a85eed258c8c3fee821c533ff3ab6f1a19b49` |
| Earlier upstream | https://github.com/recloudstream/cloudstream |
| Inherited licence | See root LICENSE (GPL-3.0) and component notices |

NimiFusion was created as a public repository by importing the existing public Nimiflow source and revision history. Its `main` branch was created at the exact build-86 commit. The initial checkpoint changed documentation only. The foundation milestone adds NimiFusion app identity, disabled app-update gating, separate signing configuration, CI, and labels/links; the player, extension API library, dependency versions, native payload, and inherited licence files remain at the reviewed baseline.

The published source ZIP and the baseline checkout matched for all 1,647 tracked files. Preserve these references when importing later fixes so the source of each change can be reviewed.

## Additional extension engine

The dormant [Nimivue compatibility spike](docs/nimifusion/RUNTIME.md) ports selected anime API and HTTP/Rx helpers from reviewed Nimivue-Development commit `19a4a194a79678bb23b01abc7183b8c808cee8c4`. Its [source map](docs/nimifusion/runtime-source-map.json) identifies the reviewed files and original blobs. The donor's Apache-2.0 text and NOTICE, Injekt MIT text and NanoHTTPD BSD text are packaged in license assets. Private Git history, build credentials, signing infrastructure, donor app/database/updater and MPV/native player are excluded. The new host runtime is disabled pending store/review UI and Android-device compatibility testing.

Modules and class loaders organize compatibility; they do not create a security sandbox for extensions.

The store milestone adapts the reviewed donor’s legacy/new JSON and protobuf model contracts; the source map includes those model and service references. Its new client, registry, bounded downloader and Android review UI remain separate from source execution. kotlinx-serialization-protobuf 1.11.0 adds Java/Kotlin code only; host player/native versions are retained. See docs/nimifusion/STORES.md.
