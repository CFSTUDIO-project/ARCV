<p align="center">
  <img src="assets/readme/banner.png" alt="ARCV — archive and file manager for Android" width="100%">
</p>

<p align="center">
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Kotlin 2.2" src="https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4">
  <img alt="No network" src="https://img.shields.io/badge/permissions-no%20INTERNET-4CC38A">
  <img alt="License MIT" src="https://img.shields.io/badge/license-MIT-blue">
</p>

# ARCV

**ARCV** is an open-source archive and file manager for Android in the spirit of ZArchiver — rebuilt with a Finder-inspired interface, safe-by-default extraction, progress you can trust, and motion that stays out of your way. It is offline-only: no ads, no analytics, no accounts, **no INTERNET permission**.

> ### ⚠️ Honest status
> The source code is complete and statically checked, but **it has not been compiled or run yet** — it was written in an environment with no Kotlin compiler, Android SDK or device. Expect the first CI run to need a few small fixes. Everything is explained in [`docs/BUILD_STATUS.md`](docs/BUILD_STATUS.md). The images below are **concept renders**, not screenshots.

## 🇮🇩 Ringkasan singkat
ARCV adalah pengelola arsip & berkas Android (mirip ZArchiver) dengan tampilan ala Finder: sidebar, tab, breadcrumb, tag warna, tampilan daftar/ringkas/grid, Trash dengan *undo*, dan antrean operasi dengan progres nyata. Mendukung ZIP (AES-256), 7z, TAR, TAR.GZ/BZ2/XZ/LZ4, GZ/BZ2/XZ/LZ4, serta volume terpisah `.001`. RAR **belum** didukung (alasannya ada di [matriks dukungan](docs/ARCHIVE_SUPPORT_MATRIX.md)).
**Cara dapat APK dari HP:** unggah repo ke GitHub → tab **Actions** → *Android CI* → **Run workflow** → setelah hijau, unduh artefak `ARCV-debug-apk` → pasang. Jika build gagal, salin baris `e: file:///…` dari log dan kirim untuk diperbaiki.

## Design preview
<p align="center"><img src="assets/readme/preview.png" alt="Concept render of ARCV: browse, grid, archive actions, operation queue" width="100%"></p>
<p align="center"><sub>Concept render generated from the app's design tokens (<code>tools/render_readme.py</code>) — not device screenshots. Replace with real captures once the app runs.</sub></p>

## Features
**Browse & organise** — tabs with history · sidebar with storage meters, favorites and **seven color tags** · breadcrumbs · list / compact / grid with real thumbnails (images, videos, APK icons) · natural sorting · hidden files · folder item counts · wildcard search (`*.zip`) · multi-select · batch rename · properties · SHA-256/SHA-1/MD5 with compare.
**Files & safety** — copy / move / delete with a queue, real bytes-and-ETA progress, cancel and retry · conflict dialog (Replace / Keep both / Merge / Skip, *apply to all*) · atomic writes, optional checksum-verified copies · **Trash with Undo** per storage volume · storage analyzer · duplicate finder (size → partial hash → SHA-256).
**Archives** — browse inside without extracting · extract all or selected items · test integrity · create with Store/Fast/Normal/Maximum/Ultra · ZIP AES-256 password · split into `.001` volumes · open archives sent from other apps · Zip-Slip, zip-bomb and low-storage protection (see [`SECURITY.md`](SECURITY.md)).
**Viewer & editor** — code/text editor with syntax colouring, find & replace, undo/redo, encodings (UTF-8/16, Latin-1, Windows-1252), CRLF/LF, atomic save and external-change warning · image viewer with pinch-zoom.
**Android integration** — foreground-service progress notification · system document-picker source · share through `FileProvider` · "Open with" · adaptive layout (drawer on phones, persistent sidebar + inspector on tablets) · light/dark themes · Reduced/Off motion modes.

### Archive formats
| | Browse | Extract | Create | Password |
|---|:-:|:-:|:-:|:-:|
| ZIP (and jar/apk/docx/epub/cbz…) | ✔ | ✔ | ✔ | ✔ create + open (AES-256) |
| 7z | ✔ | ✔ | ✔ | open only |
| TAR, TAR.GZ / .BZ2 / .XZ / .LZ4 | ✔ | ✔ | ✔ | – |
| GZ, BZ2, XZ, LZ4 | ✔ | ✔ | ✔ | – |
| AR/DEB, CPIO | ✔ | ✔ | – | – |
| **RAR / RAR5** | ✘ | ✘ | ✘ | not supported yet |

Full details and limits: [`docs/ARCHIVE_SUPPORT_MATRIX.md`](docs/ARCHIVE_SUPPORT_MATRIX.md).

## Get the APK
1. Push this repository to GitHub (the ZIP you received can be uploaded as-is).
2. **Actions → Android CI → Run workflow.** It installs Gradle 8.13 + JDK 17, builds, tests and uploads `ARCV-debug-apk`.
3. Download the artifact, install the APK, and grant **All files access** when ARCV asks.
4. *(Optional, for updates that install over old builds)* add repository secrets `ARCV_KEYSTORE_BASE64`, `ARCV_KEYSTORE_PASSWORD`, `ARCV_KEY_ALIAS`, `ARCV_KEY_PASSWORD`. Without them every CI build is signed with a fresh debug key, so Android will ask you to uninstall first.
5. Tag a release (`git tag v0.1.0 && git push --tags`) and the workflow publishes the APK + checksums on the Releases page.

## Build from source
```bash
# JDK 17 and the Android SDK (platform 36) are required; Gradle 8.13 or Android Studio
gradle assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
gradle testDebugUnitTest      # JVM tests: archives, Zip-Slip, file ops, trash, sorting
python3 tools/static_check.py # offline sanity checks (not a compiler)
```
No `gradle-wrapper.jar` is committed (it is a binary); run `gradle wrapper` once if you want `./gradlew`.

## How it is built
```mermaid
flowchart LR
  UI[Compose UI<br/>ui.browser · ui.kit · ui.theme] --> VM[BrowserViewModel]
  VM --> OPS[Operation queue<br/>real progress · cancel · retry]
  VM --> ENG
  OPS --> ENG
  subgraph ENG[Pure-JVM engines — unit-tested]
    FS[fs · FileOps · Trash · Search]
    ARC[archive · sessions · safe extractor · writers]
  end
  ARC --> LIBS[zip4j · Commons Compress · XZ]
```
Single module on purpose; lower layers have no Android dependencies. Deep dive: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

## Design
Graphite-blue palette (`#101318 / #202630 / #303B49`, accent `#568BFF`), 12–26 dp radii, one original 69-icon family and a hand-drawn launcher mark — nothing from stock packs. Motion is tokenised (direction-aware folder transitions, spring selection, measured-then-clamped menus) and can be reduced or switched off.
<p align="center"><img src="assets/readme/iconset.png" alt="ARCV icon family" width="82%"></p>

## Privacy & permissions
No INTERNET permission, no trackers. **All files access** is needed to browse and extract anywhere; Android 8–10 use legacy storage permissions. Notifications are asked once, when the first long operation starts. Passwords live in memory only. Details: [`docs/ANDROID_STORAGE.md`](docs/ANDROID_STORAGE.md).

## Limits you should know
RAR is unsupported · 7z can't be created encrypted · listing a big TAR streams the whole file · UI is English only · never run on a device yet · Play-Store distribution of *All files access* needs a policy check. Full list: [`docs/ROADMAP.md`](docs/ROADMAP.md).

## Project docs
[Build status](docs/BUILD_STATUS.md) · [Architecture](docs/ARCHITECTURE.md) · [Archive matrix](docs/ARCHIVE_SUPPORT_MATRIX.md) · [Dependencies](docs/DEPENDENCIES.md) · [Android storage](docs/ANDROID_STORAGE.md) · [Roadmap](docs/ROADMAP.md) · [Test plan](docs/testing/TEST_PLAN.md) · [Research notes](docs/research/) · [Changelog](CHANGELOG.md) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md)

## License
[MIT](LICENSE). Bundled libraries keep their own licenses — see [`NOTICE`](NOTICE).
