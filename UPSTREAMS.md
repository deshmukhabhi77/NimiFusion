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

Aniyomi-compatible video extension support is planned. No additional extension-runtime source, private repository history, build credentials, or signing infrastructure is included by this checkpoint. Record the exact reviewed donor components and source/licence notices here when that integration is implemented.

Modules and class loaders organize compatibility; they do not create a security sandbox for extensions.
