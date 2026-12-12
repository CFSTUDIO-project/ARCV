# Research: build toolchain (2026-12-10)

Sources actually opened or searched this session:
- Android Developers — Android Gradle plugin release notes (developer.android.com/build/releases/gradle-plugin): AGP 8.13.2 is the latest 8.x; needs Gradle ≥ 8.13 and JDK 17; compileSdk 36 requires AGP ≥ 8.9.1. AGP 9.x exists but changes the Kotlin/DSL model, so ARCV stays on 8.13.2 deliberately.
- Android Developers — Compose BOM docs / "What's new in Jetpack Compose (December 2025)": BOM 2025.12.00 (Compose 1.10, Material 3 1.4) is a stable release; newer BOMs exist (2026.x) but were not adopted to avoid unverified API drift.
- Apache Commons Compress release history: 1.28.0 (2025-07-26) latest; Java 8+.
- zip4j GitHub releases/README: 2.11.5 latest; AES, ZipCrypto, streams.
- gradle/actions `setup-gradle` docs: current major is v6; `gradle-version` input; `cache-provider: basic` selects the open-source cache component. Official examples use `actions/checkout@v6`, `actions/setup-java@v5`.
- Android Developers — Foreground service timeouts: `dataSync` services are time-limited on Android 15+.

Not re-verified this session (from prior knowledge, marked in `DEPENDENCIES.md`): licenses of AndroidX/Kotlin/XZ, exact artifact availability of `activity-compose 1.10.1`, `lifecycle 2.9.0`, `datastore 1.1.1`, `coroutines 1.10.1`. If Gradle can't resolve one, bump it to the current stable.
