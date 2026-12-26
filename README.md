# Vellum

**Vellum** is a document viewer and design-review workspace for architecture, urban design, and spatial workflows on large tablets that works without an internet connection.

Architecture and design projects routinely span incompatible file formats across vector drawings, layered raster artwork, layout publications, GIS overlays, and 3D models. Reviewing those files on a tablet during studio critiques or site visits typically requires switching between multiple apps, exporting copies manually, or relying on cloud services. Vellum brings viewing, layer inspection, stylus markup, calibrated measuring, and basic 3D review together in one place. Your files stay on your device, with no cloud lock-in and no telemetry.

Vellum is an independently developed open-source project. It is **not** affiliated with, endorsed by, or sponsored by Adobe, Graphisoft (Archicad), Autodesk, or any other software vendor.

---

## Current Platform Status

Vellum contains three components at different stages of maturity inside one repository:

| Component | Directory | Status | Notes |
| :--- | :--- | :--- | :--- |
| **Vellum for Android** | `app/` | **Primary platform (first release)** | Developed first, using Kotlin, Jetpack Compose, Material 3, and OpenGL ES 2.0. Primarily tuned for large tablets (including the Samsung Galaxy Tab S10+ and S Pen). |
| **Vellum for iPad** | `iosApp/` | **In early development** | SwiftUI, PDFKit, PencilKit, SceneKit, and ModelIO (no custom Metal rendering pipeline). Compiled and tested in CI, but does **not** yet have feature parity with Android and has not yet been runtime-verified on a physical iPad. |
| **Vellum Bridge** | `companion/` | **Optional desktop helper** | Optional Windows/Python tool to connect your computer over local Wi-Fi, sync local files, and import live 3D geometry from an open Archicad project via the open-source Tapir add-on. |

---

## Features and File Formats

To keep the project status transparent, capabilities are grouped by verification level.

### Implemented and Tested (Android)

- **PDF (`.pdf`)** — open multi-page drawings, zoom in sharply on fine details, and move quickly between pages.
- **Adobe Illustrator (`.ai`)** — open PDF-compatible Illustrator files, inspect nested layers, change layer visibility and order, and save your changes or save a copy.
- **Adobe Photoshop (`.psd`)** — open layered Photoshop files, show, hide, or dim layers, adjust layer opacity, and change layer order.
- **InDesign Markup (`.idml`)** — browse spreads and pages, search document text, and copy text directly.
- **SVG (`.svg`)** — view scalable vector drawings and diagrams cleanly on your tablet.
- **TIFF (`.tif`, `.tiff`)** — open common compressed and uncompressed architectural scans and raster plans.
- **JPEG (`.jpg`, `.jpeg`)** — EXIF-aware orientation, sampled & tiled high-resolution decoding, magic-byte detection (overriding misleading extensions), and `docId`-based calibration.
- **Works without an internet connection** — your files stay on your device, and you can open, inspect, mark up, measure, and export them offline.
- **Stille Studio UI motion system** — calm, reduced-motion-compliant transitions (`LocalDvMotion.current.reduced`), tap-origin viewer reveal with Bending Photo Zoom, blurred page slides, fast-exit dialogs, traveling tool-rail tooltip, magnetic detent sliders, toggle squash, dot matrix loaders, skeleton handoff, and gap-opening layer reorder.
- **English and Dutch interface & studio themes** — switch between English and Dutch (default) at any time, with both Dark Studio and Light Studio themes kept complete and consistent.
- **Privacy & security** — saved Vellum Bridge PINs are stored in your device's secure storage, SVG files open with scripting disabled, and local Vellum Bridge connections are validated. *(See Technical & Security Notes below for implementation details.)*

### Implemented, Not Fully Validated

- **3D models (`.dae`, `.obj`, `.stl`, `.glb`)** — OpenGL ES 2.0 viewer with VBO uploads, camera presets, perspective/orthographic projection, lighting presets, section cutting plane, part picking, BIM category grouping/consolidation, and 3D point-to-point measuring. Verified for crash-free loading and parsing; full visual/ergonomic inspection across real-world models on hardware is still ongoing.
- **InDesign (`.indd`)** — shows embedded page previews and document details (overview, swatches, fonts, and links). Full multi-page fidelity depends on whether the `.indd` file was saved with *All Pages* previews enabled.
- **S Pen interaction & sketching** — palm rejection, barrel-button modifiers, hover preview, pen/highlighter/line/arrow/eraser tools, and undo/redo. Multi-pointer palm rejection is covered by emulator tests; hands-on physical stylus feel and latency tuning remain pending.
- **Calibrated 2D measuring & review workflows** — line, path, area, and count takeoff markers, automatic scale-bar detection, anchored review pins, file comparison (**Compare** — **Current** vs **Second file** using split, overlay, blink, and **Changes** modes), offline GIS overlays (`.geojson`, `.gpkg` with WGS84, RD New `EPSG:28992`, and Web Mercator), offline project workspaces with `.zip` review packs, version history snapshots, and batch PDF/PNG export.
- **Vellum Bridge — Import live 3D from Archicad** — local HTTP, PIN authentication, and path-traversal behavior are verified; live end-to-end Wi-Fi streaming with Archicad and the Tapir add-on is not yet verified.
- **Vellum for iPad (`iosApp/`)** — basic document browsing, PDF viewing, SceneKit/ModelIO 3D viewing (`.dae`, `.obj`, `.stl`, `.usdz`), and Vellum Bridge client (**Connect to computer**). Not yet verified on physical iPad hardware.

### Planned or Under Development

- **Archicad `.pln` / `.pla` files** — closed proprietary format; currently limited to embedded preview display and `.dae` / Vellum Bridge export guidance.
- **Android architecture decomposition** — continuing to shrink `DesignViewerViewModel` beyond the extracted managers.
- **iPadOS improvements** — page-anchored `PencilKit` markup on zoomed/scrolled PDFs, `.glb` loading, AI/PSD layer support, and runtime verification on a physical iPad.
- **AI Project Assistant (deferred)** — backend groundwork exists, but the UI is intentionally disabled ("Coming soon") and out of scope for current releases.
- **Obsidian Markdown export & public store releases** — planned future milestones for Google Play and the Apple App Store.

---

## Screenshots

Captured directly from an Android release build of the current development branch (no JPEG files shown) running on a Samsung Galaxy Tab S10+ (`SM-X820`, `2800 × 1752` landscape, Dutch UI). Screenshots use non-sensitive repository sample fixtures and show the interface state only; they do not imply full validation of every workflow.

| Home Library & Format Filters | PDF Viewer (`sample_multipage.pdf`) |
| :---: | :---: |
| ![Home library with sample documents](docs/screenshots/01-home.png) | ![PDF viewer showing sample_multipage.pdf](docs/screenshots/03-pdf-viewer.png) |
| **Nested Layers Panel (`sample_sublayers.ai`)** | **S Pen Sketching Toolbar** |
| ![Hierarchical layers panel open on sample_sublayers.ai](docs/screenshots/04-layers.png) | ![Sketch and markup toolbar](docs/screenshots/05-sketch-review.png) |
| **Calibrated Measurement Toolbar** | **3D Viewer (`sample_archicad_pavilion.dae`)** |
| ![Measurement and calibration toolbar](docs/screenshots/06-measurement.png) | ![OpenGL ES 2.0 3D viewer showing sample_archicad_pavilion.dae](docs/screenshots/07-3d-viewer.png) |
| **PSD Viewer (`sample.psd`)** | **Settings** |
| ![PSD viewer showing sample.psd](docs/screenshots/08-psd-viewer.png) | ![Settings dialog with language, theme, S Pen, and backup options](docs/screenshots/09-settings.png) |

---

## Feature Gallery

Native captures from the Android app on a Samsung Galaxy Tab S10+ (`2800 × 1752`), shown in English with Dark Studio and the Vellum Demo Pavilion project files.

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

## Installation and Development

### Android (`app/`)

**Requirements:**
- JDK 17
- Android SDK (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`)

**Build and test using the Gradle wrapper:**

```bash
# Run JVM unit tests
./gradlew testDebugUnitTest --no-daemon

# Build debug APK
./gradlew assembleDebug --no-daemon

# Build release APK and App Bundle (R8 minified)
./gradlew assembleRelease bundleRelease --no-daemon
```

On Windows PowerShell, use `.\gradlew.bat` instead of `./gradlew`.

Release signing reads `keystore.properties` (ignored by Git) or the `VELLUM_KEYSTORE_PATH`, `VELLUM_STORE_PASSWORD`, `VELLUM_KEY_ALIAS`, and `VELLUM_KEY_PASSWORD` environment variables. Without signing credentials, release builds remain unsigned.

### Vellum Bridge (`companion/`)

Requires Python 3.11 (standard library only):

```bash
python companion/vellum_bridge.py --port 8765 --no-browser
```

See [companion/BRIDGE_SETUP.md](companion/BRIDGE_SETUP.md) for simple Wi-Fi setup, LAN discovery, and Tapir add-on instructions.

### Vellum for iPad (`iosApp/`)

Building `iosApp/` locally requires **macOS**, **Xcode**, and **XcodeGen** (`iosApp/project.yml`).

Alternatively, the repository includes a GitHub Actions workflow ([.github/workflows/ios-build.yml](.github/workflows/ios-build.yml)) on `macos-15` that generates the Xcode project, runs XCTest (`VellumTests`), and uploads an unsigned `Vellum-iPadOS.ipa` artifact. See [STORE_RELEASE_GUIDE.md](STORE_RELEASE_GUIDE.md) for sideloading and future App Store Connect notes.

### Technical & Security Notes (for developers)

- **Rendering & parsing internals:** Android PDF viewing uses `PdfRenderer` with high-resolution viewport tile rendering, disk/memory caching, and adjacent-page prefetch. `.ai` layer toggling/reordering uses nested OCG inspection with incremental PDF patching. `.psd` uses a pure-Kotlin header/layer parser and multi-threaded alpha compositor. `.idml` uses in-memory ZIP/XML extraction, and `.svg` / `.tif` use pure-Kotlin parsers (TIFF supports Uncompressed, LZW, JPEG, Deflate/ZIP, and PackBits).
- **Security hardening:** Android Keystore secret storage (`SecureSecretStore`), `SafeXml` XXE rejection, transactional iOS Keychain storage (`KeychainStore.swift`), JS-disabled CSP-hardened SVG previewing on iPadOS, and Vellum Bridge PIN/CSRF/path-traversal protections (covered by unit tests and XCTest in CI).
- **Stable identifiers:** For update and storage compatibility, the Android `applicationId` remains `com.designviewer.app` and the iOS bundle identifier remains `com.vellumstudio.app`.

---

## Testing and Verification

Test results are reported separately by layer. A green build or CI run does **not** prove that every feature works on every real-world document or device.

- **Android JVM unit tests (`main` branch):** `testDebugUnitTest` runs pure-Kotlin parser, math, model, security, and bilingual string-parity tests (`app/src/test/java/`). On `main`, the Wave 4 baseline recorded **111/111 passing** tests across 25 suites, with additional security tests added in Wave 5A.1 (`SecurityHardeningTest.kt`).
- **Android instrumentation tests (`main` branch):** `connectedDebugAndroidTest` covers runtime validation and Compose UI journeys (`app/src/androidTest/java/`). The Wave 4 baseline recorded **13/13 passing** tests on an API 35 tablet emulator.
- **In-progress feature branch (`feature/jpeg-integration`, not yet merged to `main`):** Adds JPEG Phase 2A/2B transform unit tests and `JpegPhase2BInstrumentedTest`. On an API 35 tablet emulator, those 3 instrumentation tests executed and passed (covering EXIF orientations 1–8 base/tile decoding and a `6000 × 4000` fixture); **however**, independent review identified that the corrupt-JPEG `DocumentLoader` import assertion was a false positive (blocked earlier by the private-storage `SecurityException` guard) and flagged a coroutine-cancellation temp-file cleanup race window. Corrective fixes are pending before merge, and these branch results are **not** `main`-branch results.
- **iPadOS CI (`main` branch):** GitHub Actions workflow `Build Vellum iPadOS` (`.github/workflows/ios-build.yml`) runs `xcodegen generate`, `VellumTests` (`KeychainTransactionTests`, `SvgSecurityTests`), and an unsigned Release `iphoneos` build.
- **Physical-device validation:** Baseline sequential `ACTION_VIEW` stability across `.pdf`, `.ai`, `.psd`, `.indd`, `.idml`, `.dae`, `.obj`, `.stl`, and `.glb` has been checked on a Samsung Galaxy Tab S10+ with zero crashes in the recorded test run. Full hands-on S Pen UX, visual 3D geometry/section-plane inspection, large real-world CAD files, live Archicad/Tapir streaming, and all physical iPad runtime behaviors are **not yet fully verified**.

---

## Roadmap

No fixed release dates are promised. Planned work follows this general order:

1. **JPEG integration** — complete EXIF orientation, tiled high-res viewing, UI wiring, and per-document calibration.
2. **Android CI & testing expansion** — add a GitHub Actions workflow for Android unit tests and builds, plus expand iPadOS XCTest coverage.
3. **iPadOS core reliability** — anchor `PencilKit` markup to PDF page coordinates, improve `.glb`/format support, and verify on physical iPad hardware.
4. **Android architecture decomposition** — break up `DesignViewerViewModel` into smaller controllers and components.
5. **UX refinement & export improvements** — iterative tablet polish and optional Markdown export.
6. **Public store preparation** — prepare Google Play and Apple App Store listings when stability and validation criteria are met.

---

## Limitations

- **Platform parity:** Vellum for iPad is in early development and currently lacks AI/PSD layer controls, `.glb` parity, measurement/GIS/review-pin tools, and page-anchored `PencilKit` annotations.
- **Proprietary formats:** `.pln` / `.pla` files are closed Archicad formats and cannot be parsed directly; `.indd` rendering relies on embedded previews unless exported to PDF.
- **Code organization:** `DesignViewerViewModel.kt` is currently large (~3,500+ lines) and scheduled for modular refactoring.
- **CI coverage:** Automated GitHub Actions CI currently covers `iosApp/` only; Android CI is not yet configured.
- **Unverified hardware scenarios:** Hands-on physical S Pen tuning, live Archicad + Tapir Wi-Fi streaming, very large CAD sheets, and all physical iPad runtime behavior still need verification.
- **No app-store distribution yet:** Vellum is not yet published on Google Play or the Apple App Store.

---

## Contributing

Vellum is an early-stage independent project without a formal governance model or contributor license agreement yet.

If you would like to inspect or contribute to the repository:

- **Report bugs or suggestions:** Open an issue on GitHub with the format/platform involved, Android or iPadOS version, and clear reproduction steps.
- **Submit improvements:** Fork the repository, make a focused branch, run the relevant tests (`./gradlew testDebugUnitTest` for Android changes), and open a pull request describing what changed and how it was verified.
- **Architecture and style notes:** See [AGENTS.md](AGENTS.md) for coding conventions (works without an internet connection, EN/NL string parity, Dark/Light theme tokens, no `!!` assertions in `app/src/main/java`).

For deeper background on the project, see [VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md](VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md) and [docs/LEARNING_LOG.md](docs/LEARNING_LOG.md).

---

## License

Vellum is released under the [MIT License](LICENSE).
