# Contributing to Vellum

Thank you for checking out **Vellum**! This guide covers how to build, test, and contribute cleanly to the repository.

## Prerequisites

- **Android (`app/`):** JDK 17, Android SDK (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`)
- **Vellum Bridge (`companion/`):** Python 3.11+ (standard library only)
- **iPadOS (`iosApp/`):** macOS, Xcode, and [XcodeGen](https://github.com/yonaskolb/XcodeGen) (or use the GitHub Actions workflow in [`.github/workflows/ios-build.yml`](.github/workflows/ios-build.yml))

## Build & Test Commands

### Android

```bash
# Run JVM unit tests
./gradlew testDebugUnitTest --no-daemon

# Build debug APK
./gradlew assembleDebug --no-daemon

# Build release APK & App Bundle (R8 minified; unsigned without local signing config)
./gradlew assembleRelease bundleRelease --no-daemon
```

On Windows PowerShell, use `.\gradlew.bat` instead of `./gradlew`.

### Vellum Bridge

```bash
python companion/vellum_bridge.py --port 8765 --no-browser
```

See [`companion/BRIDGE_SETUP.md`](companion/BRIDGE_SETUP.md) for Wi-Fi pairing and Archicad Tapir setup.

## Repository Structure

```text
Vellum/
├── app/                     # Android app (Kotlin, Jetpack Compose, OpenGL ES 2.0)
├── iosApp/                  # iPadOS app (SwiftUI, PDFKit, PencilKit, SceneKit)
├── companion/               # Optional Vellum Bridge desktop helper (Python)
├── demo/                    # Vellum Demo Pavilion sample project & generators
├── docs/
│   ├── ENGINEERING_DECISIONS.md
│   ├── LEARNING_LOG.md
│   ├── STORE_RELEASE_GUIDE.md
│   ├── archive/             # Historical audits, briefs, and session logs
│   ├── assets/              # Social preview assets
│   ├── reviews/             # Technical review reports
│   ├── screenshots/         # README screenshots & feature gallery
│   └── status/              # Active execution, validation, and handover logs
├── scripts/                 # Test fixture generator & InDesign preview helper
└── test_samples/            # Binary-preserved sample fixtures (.gitattributes)
```

## Core Conventions

Please review [`AGENTS.md`](AGENTS.md) and [`ARCHITECTURE.md`](ARCHITECTURE.md) before making larger changes:

1. **Offline-first:** All parsing, rendering, and core review workflows must work with no internet connection.
2. **Bilingual EN/NL parity:** Add every user-visible string in both [`EnglishStrings.kt`](app/src/main/java/com/designviewer/app/ui/i18n/EnglishStrings.kt) and [`DutchStrings.kt`](app/src/main/java/com/designviewer/app/ui/i18n/DutchStrings.kt).
3. **Dark & Light Studio themes:** Use `LocalDvColors.current` tokens — never hardcode hex colors inside UI screens.
4. **No `!!` assertions:** Keep `app/src/main/java` at zero non-null assertions (enforced by CI).
5. **Respect reduced motion:** Guard UI animations with `LocalDvMotion.current.reduced` and never block document rendering, zooming, panning, or S Pen drawing.
6. **Stable identifiers:** Do not change `applicationId` (`com.designviewer.app`) or iOS bundle ID (`com.vellumstudio.app`).
7. **Secrets:** Never commit `keystore/`, `keystore.properties`, `local.properties`, or API keys.

## Submitting Changes

1. Create a focused branch from `main`.
2. Keep changes minimal and covered by unit tests where applicable.
3. Run `./gradlew testDebugUnitTest assembleDebug --no-daemon`.
4. Open a pull request using the [PR template](.github/PULL_REQUEST_TEMPLATE.md).
