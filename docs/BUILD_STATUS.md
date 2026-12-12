# Build & verification status (read this first)

This repository was produced in an environment **without a Kotlin/Java compiler, Android SDK or network access**. That has consequences you should know about before you trust it.

| Check | Status |
|---|---|
| Gradle/AGP/Kotlin/Compose/library versions | ✅ Verified against official docs on 2026-12-10 (see `research/BUILD_TOOLCHAIN.md`) |
| Kotlin sources compile | ⚠️ **Not verified.** Nobody has compiled this yet. Expect that the first CI run may report a few compile errors. |
| APK builds | ⚠️ **Not verified.** The CI workflow is written, never executed. |
| Unit tests (`app/src/test`) | ⚠️ Written, **never executed**. |
| Runs on a device | ⚠️ **Never run.** UI, animations and file operations are unverified on hardware. |
| Static checks (`tools/static_check.py`) | ✅ Pass: balanced delimiters, no unresolved type names, resources/manifest consistent, XML well-formed. This is *not* a compiler. |
| Icons / launcher icon / README art | ✅ Rendered and inspected visually. |
| README previews | 🎨 Concept renders from the design tokens — **not** screenshots of the running app. |

## What to do on the first run
1. Push the repo, open **Actions → Android CI → Run workflow**.
2. If the build fails, open the failing step and copy the `e: file:///…` lines. Compile errors are usually one-liners (a missing import, a renamed API). Send them back and they can be fixed in minutes.
3. Download the APK from the run's **Artifacts** (`ARCV-debug-apk`), install it, grant "All files access", and walk through `docs/testing/TEST_PLAN.md`.
4. Replace the concept images in `assets/readme/` with real screenshots once it runs.

## Known risk areas (where a first compile or run is most likely to need fixes)
- Compose API drift between BOM `2025.12.00` and your toolchain (pinned versions are in `gradle/libs.versions.toml`).
- zip4j / Commons Compress method names were written from documentation knowledge, not compiled against.
- Edge cases of the gesture layer (`itemGestures`) and overlay positioning on unusual screens.
- `FOREGROUND_SERVICE_TYPE_DATA_SYNC` behaviour on Android 15+ for operations longer than the platform's time limit.
