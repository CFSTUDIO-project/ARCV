# Dependency audit

| Library | Version | License (per upstream) | Why |
|---|---|---|---|
| Apache Commons Compress | 1.28.0 | Apache-2.0 | 7z, TAR, GZ/BZ2/XZ/LZ4, AR, CPIO. 1.28.0 is the latest release on the project's release history and updates commons-lang3 past CVE-2025-48924. |
| zip4j | 2.11.5 | Apache-2.0 | ZIP with AES-256 / ZipCrypto, streaming API, Zip64. Latest release (2023). |
| XZ for Java | 1.10 | 0BSD / public domain | LZMA/LZMA2 codec required by 7z and XZ. |
| AndroidX core/activity/lifecycle/datastore, Compose BOM 2025.12.00 | see `gradle/libs.versions.toml` | Apache-2.0 | UI, settings. |
| kotlinx.coroutines 1.10.1 | | Apache-2.0 | Background work. |
| JUnit 4.13.2 | | EPL-1.0 | Tests only. |

**Not used on purpose:** junrar (UnRAR license restricts derived compressors and lacks RAR5 — needs legal review), any analytics/ads/crash SDK, any network library (the app declares **no INTERNET permission**), Room/KSP (not needed), icon packs (ARCV ships its own icon family).
Re-run a vulnerability check (Dependabot is configured) whenever versions change.
