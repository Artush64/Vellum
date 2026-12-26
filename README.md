<div align="center">

# Vellum

**An offline-first design and architecture review workspace for large tablets.**

[![Android CI](https://github.com/Artush64/Vellum/actions/workflows/android-ci.yml/badge.svg)](https://github.com/Artush64/Vellum/actions/workflows/android-ci.yml)
[![iPadOS CI](https://github.com/Artush64/Vellum/actions/workflows/ios-build.yml/badge.svg)](https://github.com/Artush64/Vellum/actions/workflows/ios-build.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

[Platforms](#platform-status) · [Formats & Features](#formats--features) · [Screenshots](#screenshots) · [Feature Gallery](#feature-gallery) · [Repository Structure](#repository-structure) · [Development](#installation--development) · [Testing](#testing--verification) · [Roadmap](#roadmap) · [Contributing](#contributing)

</div>

Architecture and design projects routinely span incompatible formats — vector drawings, layered raster artwork, layout publications, GIS overlays, and 3D models. **Vellum** brings viewing, layer inspection, stylus markup, calibrated measuring, revision comparison, and 3D review together in one calm, tablet-first workspace. Your files stay on your device, with **no cloud lock-in and no telemetry**.

> Vellum is an independently developed open-source project. It is **not** affiliated with, endorsed by, or sponsored by Adobe, Graphisoft (Archicad), Autodesk, or any other software vendor.

---

## Platform Status

| Component | Directory | Status | Notes |
| :--- | :--- | :--- | :--- |
| **Vellum for Android** | [`app/`](app/) | **Primary platform** | Kotlin, Jetpack Compose, Material 3, OpenGL ES 2.0. Tuned for large tablets (Samsung Galaxy Tab S10+ / S Pen). |
| **Vellum for iPad** | [`iosApp/`](iosApp/) | **Early development** | SwiftUI, PDFKit, PencilKit, SceneKit, ModelIO. Built & tested in GitHub Actions CI; physical iPad runtime check pending. |
| **Vellum Bridge** | [`companion/`](companion/) | **Optional desktop helper** | Python 3.11 (stdlib-only) LAN helper to sync files and import live 3D geometry from Archicad via Tapir. |

### Mark up

## Formats & Features

### Supported File Formats (Android)

| Format | Extensions | Capabilities | Status |
| :--- | :--- | :--- | :--- |
| **PDF** | `.pdf` | Multi-page rendering, sharp viewport tile zoom, prefetch, page navigator | Tested |
| **Illustrator** | `.ai` | Nested OCG layer visibility & reordering with incremental PDF patching | Tested |
| **Photoshop** | `.psd` | Layer composite, show/hide/dim, opacity, reordering, solo mode | Tested |
| **InDesign Markup** | `.idml` | In-memory ZIP parsing, spreads/pages, searchable & copyable text | Tested |
| **SVG** | `.svg` | Scalable vector rendering with script-hardened preview | Tested |
| **TIFF** | `.tif`, `.tiff` | Uncompressed, LZW, JPEG, Deflate/ZIP, and PackBits decoding | Tested |
| **JPEG** | `.jpg`, `.jpeg` | EXIF orientation, sampled/tiled high-res decode, magic-byte detection, `docId` calibration | Tested |
| **3D Models** | `.dae`, `.obj`, `.stl`, `.glb` | OpenGL ES 2.0, camera/lighting presets, section plane, BIM grouping, 3D measure | Loaded & verified; ongoing visual QA |
| **InDesign** | `.indd` | Embedded page previews + swatches, fonts, and links inspector | Depends on saved previews |
| **Archicad Native** | `.pln`, `.pla` | Embedded preview display + `.dae` / Vellum Bridge export guidance | Preview only (closed format) |

### Key Workspace Capabilities

- **Offline-first privacy** — parse, inspect, annotate, measure, and export completely offline.
- **S Pen & stylus markup** — pen, highlighter, line, arrow, eraser, undo/redo, palm rejection, barrel buttons, and hover previews. *(Hands-on physical stylus feel tuning ongoing.)*
- **Calibrated 2D measuring & review** — line, path, area, and count takeoff markers, automatic scale-bar detection, review pins, A/B revision compare (split, overlay, blink, diff), offline GIS overlays (`.geojson`, `.gpkg` — WGS84, RD New `EPSG:28992`, Web Mercator), offline project workspaces with `.zip` review packs, version snapshots, and batch PDF/PNG export.
- **Stille Studio UI motion system** — reduced-motion-compliant (`LocalDvMotion.current.reduced`) transitions: single themed `VellumIntro`, tap-origin `RevealOverlay` with Bending Photo Zoom (`Model3D` excluded), blurred page slides, `DvFastExitDialog` modals, origin-aware menus, traveling `ToolRail` tooltip, magnetic detent sliders, toggle squash, dot matrix loaders, skeleton pulse handoff, and gap-opening layer reorder.
- **Bilingual & dual-theme** — full English and Dutch (default) localization parity, plus **Dark Studio** and **Light Studio** themes.
- **Optional Vellum Bridge** — local-Wi-Fi file sync and live 3D import from Archicad via the open-source Tapir add-on (see [`companion/BRIDGE_SETUP.md`](companion/BRIDGE_SETUP.md)).

| Component | Role | Maturity |
| :--- | :--- | :--- |
| **Android** (`app/`) | Primary tablet app | First-release platform; most complete implementation |
| **iPadOS** (`iosApp/`) | Native SwiftUI app | Early MVP; not at Android parity |
| **Vellum Bridge** (`companion/`) | Optional desktop companion | Working local helper; live Archicad streaming not yet fully validated |

### Android: primary platform

Captured from an Android build running on a Samsung Galaxy Tab S10+ (`SM-X820`, `2800 × 1752` landscape, Dutch UI) using non-sensitive repository sample fixtures.

| Format | Status | What to expect |
| :--- | :--- | :--- |
| PDF (`.pdf`) | Available | Multi-page viewing, zoom, page navigation and viewport-region rendering. |
| Illustrator (`.ai`) | Available | PDF-compatible Illustrator files with nested OCG layer inspection, visibility/order editing and save or save-as support. |
| Photoshop (`.psd`) | Available | Layer records, visibility/dimming, opacity, Solo, grouped controls and drag-and-drop reordering. |
| InDesign (`.indd`) | Preview | Embedded page previews plus an inspector for overview, swatches, fonts and links. Page fidelity depends on the previews InDesign saved. |
| InDesign Markup (`.idml`) | Available | In-memory package reading for spreads, pages and text-frame search and copying. |
| SVG (`.svg`) | Available | Offline Android Canvas rendering. |
| TIFF (`.tif`, `.tiff`) | Available | Uncompressed, LZW, JPEG, Deflate and PackBits compression. |
| JPEG (`.jpg`, `.jpeg`) | Implemented; high-resolution UI pending | Format detection, EXIF orientation, sampled base decoding, region-tile decoding and tile sessions are implemented. The image pane currently shows only the sampled base bitmap (capped at 2560 px on the longest edge), and the touch loupe samples that base; it does not yet request or display the high-resolution region tiles while zooming. |
| 3D (`.dae`, `.obj`, `.stl`, `.glb`) | Available; hardware validation ongoing | OpenGL ES 2.0 viewer with camera presets, projection, shading, lighting, part visibility, category grouping, section plane, picking and 3D measuring. Full visual and ergonomic validation on real-world models continues. |
| Archicad (`.pln`, `.pla`) | Preview only | Embedded preview and metadata extraction; closed formats are not parsed as native geometry. Convert to DAE/OBJ or use the Bridge for live geometry. |

### iPadOS: early implementation

## Feature Gallery

Native captures from the Android app on a Samsung Galaxy Tab S10+ (`2800 × 1752`), shown in English with Dark Studio and the **Vellum Demo Pavilion** project files.

<table>
  <tr>
    <td width="50%" align="center" valign="top">
      <img src="docs/screenshots/gallery/01-home-library.png" alt="Home library showing architectural project files in Vellum" width="100%">
      <br>
      <sub><b>Home library — Manage architectural project files in one place.</b></sub>
    </td>
    <td width="50%" align="center" valign="top">
      <img src="docs/screenshots/gallery/02-markup-measurement.png" alt="Annotated floor plan with a calibrated 1:50 measurement in Vellum" width="100%">
      <br>
      <sub><b>Markup &amp; measurement — Annotate drawings and take calibrated measurements.</b></sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center" valign="top">
      <img src="docs/screenshots/gallery/03-revision-comparison.png" alt="Two architectural plan revisions compared in overlay mode" width="100%">
      <br>
      <sub><b>Revision comparison — Compare architectural revisions using overlay mode.</b></sub>
    </td>
    <td width="50%" align="center" valign="top">
      <img src="docs/screenshots/gallery/04-review-pins.png" alt="Review pins sheet with contextual comments placed on a floor plan" width="100%">
      <br>
      <sub><b>Review pins — Place contextual comments directly on drawings.</b></sub>
    </td>
  </tr>
  <tr>
    <td colspan="2" align="center" valign="top">
      <img src="docs/screenshots/gallery/05-architectural-3d-review.png" alt="Architectural 3D model reviewed with grouped elements and layer visibility" width="80%">
      <br>
      <sub><b>3D review — Inspect architectural models with grouped elements and layer visibility.</b></sub>
    </td>
  </tr>
</table>

---

## Repository Structure

```text
Vellum/
├── app/                      # Android app (Kotlin, Jetpack Compose, OpenGL ES 2.0)
├── iosApp/                   # iPadOS app (SwiftUI, PDFKit, PencilKit, SceneKit)
├── companion/                # Optional Vellum Bridge LAN helper (Python 3.11)
├── demo/                     # Vellum Demo Pavilion architectural sample project
├── docs/
│   ├── ENGINEERING_DECISIONS.md
│   ├── LEARNING_LOG.md
│   ├── STORE_RELEASE_GUIDE.md
│   ├── archive/              # Historical audits, briefs, and session handovers
│   ├── assets/               # GitHub social preview assets
│   ├── reviews/              # Technical review reports
│   ├── screenshots/          # README screenshots & feature gallery
│   └── status/               # Active execution, validation, and handover logs
├── scripts/                  # Test fixture generator & InDesign preview export script
├── test_samples/             # Binary-preserved sample fixtures (.gitattributes)
├── AGENTS.md                 # AI coding agent & contributor engineering guide
├── ARCHITECTURE.md           # System architecture & UI motion overview
├── CHANGELOG.md              # Release & change history
├── CONTRIBUTING.md           # Build, test, and PR guidelines
├── KNOWN_ISSUES.md           # Tracked technical debt & verification status
└── SECURITY.md               # Security architecture & reporting policy
```

---

## Installation & Development

It is an early MVP and **not** at Android parity: it has no AI/PSD layer inspector, calibrated measuring, GIS overlays, review pins or JPEG support, and no dedicated glTF/GLB loader (`.glb` has not been verified to load). It has not been runtime-verified on a physical iPad.

**Requirements:** JDK 17, Android SDK (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`).

```bash
# JVM unit tests
./gradlew testDebugUnitTest --no-daemon

# Debug APK
./gradlew assembleDebug --no-daemon

# Minified release APK and Play Store App Bundle
./gradlew assembleRelease bundleRelease --no-daemon
```

On Windows PowerShell, use `.\gradlew.bat` instead of `./gradlew`. Release signing reads `keystore.properties` (ignored by Git) or the `VELLUM_KEYSTORE_PATH`, `VELLUM_STORE_PASSWORD`, `VELLUM_KEY_ALIAS`, and `VELLUM_KEY_PASSWORD` environment variables.

Building locally requires macOS, Xcode and XcodeGen. From `iosApp/`:

```bash
xcodegen generate
```

Then open the generated `Vellum.xcodeproj` in Xcode and run the `Vellum` scheme. The repository also includes the [iPadOS workflow](.github/workflows/ios-build.yml), which generates the project, runs `VellumTests` on an iOS Simulator and uploads an unsigned `Vellum-iPadOS.ipa` artifact.

### Vellum Bridge

Requires Python 3.11 (standard library only). From the repository root:

```bash
python companion/vellum_bridge.py --port 8765 --no-browser
```

See [`companion/BRIDGE_SETUP.md`](companion/BRIDGE_SETUP.md) for Wi-Fi pairing, LAN discovery, and Archicad Tapir instructions.

## Development status and roadmap

Building locally requires **macOS**, **Xcode**, and **XcodeGen** (`iosApp/project.yml`). Alternatively, GitHub Actions ([`.github/workflows/ios-build.yml`](.github/workflows/ios-build.yml)) builds on `macos-15`, runs `VellumTests`, and uploads an unsigned `Vellum-iPadOS.ipa` artifact. See [`docs/STORE_RELEASE_GUIDE.md`](docs/STORE_RELEASE_GUIDE.md) for sideloading notes.

## Documentation and contributing

## Testing & Verification

| Layer | Status | Details |
| :--- | :--- | :--- |
| **Android JVM Unit Tests** | ✅ Passing | **184 / 184 tests across 31 suites** (`testDebugUnitTest`), covering parsers, math, motion primitives, security hardening, and EN/NL string parity. |
| **Static Safety Check** | ✅ Passing | **0 `!!` assertions** in `app/src/main/java` (enforced by [`android-ci.yml`](.github/workflows/android-ci.yml)). |
| **Signed Release Build** | ✅ Verified | R8-minified APK (`2.38 MB`, `apksigner` exit 0) & AAB (`5.30 MB`, `jarsigner` exit 0). |
| **Physical Tablet Launch** | ✅ Verified | Cold launch verified on Samsung Galaxy Tab S10+ with **0 crashes**, **0.32% jank**, and **0 missed vsyncs**. |
| **iPadOS CI** | ✅ Configured | `xcodegen generate`, `VellumTests` (`KeychainTransactionTests`, `SvgSecurityTests`), and unsigned Release build. |

*Pending manual hardware checks:* physical S Pen feel/latency tuning, live end-to-end Archicad + Tapir Wi-Fi streaming, very large real-world CAD sheets, and physical iPad runtime testing.

- **Report a problem:** open an issue with the file format, platform and OS version, what you expected and the steps to reproduce it. Do not attach confidential drawings.
- **Propose code:** fork the repository, create a focused branch, follow the conventions in [AGENTS.md](AGENTS.md), run the relevant tests, and open a pull request describing what changed and how it was verified.
- **Keep secrets out of Git:** never commit keystores, `keystore.properties`, API keys or personal documents. Use the untracked local signing configuration or environment variables for release builds.

## Licence

1. **Public repo polish & release PR** — merge reviewed branch into `main` and prepare tagged releases.
2. **Hardware QA pass** — hands-on S Pen, 3D section-plane, and live Archicad/Tapir validation.
3. **iPadOS parity** — page-anchored `PencilKit` markup, `.glb` loading, AI/PSD layer support, and physical iPad verification.
4. **Further modularization** — continue decomposing `DesignViewerViewModel` into focused controllers.
5. **Store preparation** — Google Play and Apple App Store listings ([`docs/STORE_RELEASE_GUIDE.md`](docs/STORE_RELEASE_GUIDE.md)).

---

## Contributing & Security

- Read [`CONTRIBUTING.md`](CONTRIBUTING.md) before opening a pull request.
- See [`SECURITY.md`](SECURITY.md) for offline-first security hardening and how to report vulnerabilities privately.
- For architecture and coding conventions, see [`ARCHITECTURE.md`](ARCHITECTURE.md) and [`AGENTS.md`](AGENTS.md).
- For release history, see [`CHANGELOG.md`](CHANGELOG.md).

## License

Vellum is released under the [MIT License](LICENSE).
