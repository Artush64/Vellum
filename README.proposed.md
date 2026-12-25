<div align="center">

# Vellum

**Offline design review for architecture and spatial work.**

Vellum is a tablet workspace for viewing architectural drawings, layered artwork, layout documents and 3D models; inspecting what is inside them; adding stylus notes and measurements; and keeping review material with the project, without a cloud account or an internet connection.

**Android primary · iPadOS early · Desktop Bridge optional**

[![Android CI](https://github.com/Artush64/Vellum/actions/workflows/android-ci.yml/badge.svg?branch=main)](https://github.com/Artush64/Vellum/actions/workflows/android-ci.yml)
[![iPadOS CI](https://github.com/Artush64/Vellum/actions/workflows/ios-build.yml/badge.svg?branch=main)](https://github.com/Artush64/Vellum/actions/workflows/ios-build.yml)

</div>

<p align="center">
  <img src="docs/screenshots/05_layers_panel.png" alt="Vellum on an Android tablet showing an urban plan with the layer panel open" width="100%">
</p>
<p align="center"><sub>Android tablet screenshot: urban plan with layer visibility controls</sub></p>

## Key capabilities

### View

- **Documents.** Open PDF, Adobe Illustrator, Photoshop, InDesign, IDML, SVG, TIFF, JPEG and 3D models in one workspace. PDF/AI and PSD have dedicated viewers; the shared canvas supports zoom, pan, page navigation and presentation mode.
- **Layers.** Inspect nested Illustrator/PDF layer trees and Photoshop layer records. Toggle visibility, dim PSD layers, solo a layer, reorder by drag and drop, move layers into folders, adjust PSD opacity, save layer presets and undo or redo layer changes.
- **3D models.** The Android viewer uses OpenGL ES 2.0 to render DAE, OBJ, STL and GLB models with orbit controls, camera presets, perspective or orthographic projection, shaded/clay/wireframe modes, lighting presets, part visibility, category grouping, a section plane, part picking and 3D point-to-point measurement.

### Mark up

- **Sketching.** Draw with pen, highlighter, straight line, arrow and eraser tools, with undo/redo and configurable stylus palm rejection.
- **Measurement.** Take calibrated line, route, area and count measurements in metres, centimetres or millimetres. Set scale manually or detect a drawing scale bar, and sample colours with the eyedropper.
- **Review and comparison.** Place review pins and page bookmarks, and compare the open file with a second revision in split, overlay, blink or pixel-difference mode.

### Organise and export

- **Projects.** Group related drawings, revisions and 3D models into offline project workspaces, and import or export them as review-pack ZIP files.
- **Review data.** Saved measurements, takeoff markers, issue pins, 3D viewpoints and page bookmarks stay with the document; version snapshots keep sketch and layer state.
- **Backup and reports.** Local rolling auto-backup, full ZIP backup and restore, batch PDF/PNG export, PNG/JPG/PDF export and CSV/PDF/GeoJSON reports.
- **Offline and bilingual.** Core viewing, storage and export run on-device without an account. Switch at runtime between English and Dutch, in either the dark or light Studio theme.

**Formats and technical notes.** Android opens `.pdf`, `.ai`, `.psd`, `.idml`, `.svg`, `.tif`/`.tiff`, `.jpg`/`.jpeg`, `.obj`, `.stl`, `.glb` and `.dae`, plus embedded previews for `.indd` and `.pln`/`.pla`. Rendering uses `PdfRenderer` for PDF/AI, native Canvas/Compose for 2D and OpenGL ES 2.0 for 3D. GIS overlays accept GeoJSON/GeoPackage with WGS84, RD New (`EPSG:28992`) and Web Mercator (`EPSG:3857`). See [Platform support](#platform-support) for per-platform status and limitations.

## Screenshot gallery

Screenshots are taken from the Android app on a Samsung Galaxy Tab S10+ and use repository fixture documents. The interface is shown in Dutch, the default language; English can be selected in Settings.

<table>
<tr>
<td width="50%">
<img src="docs/screenshots/01-home.png" alt="Vellum home library with recent documents and format filters">
</td>
<td width="50%">
<img src="docs/screenshots/04-layers.png" alt="Illustrator document with nested layer groups in the Layers panel">
</td>
</tr>
<tr>
<td><strong>Home library</strong><br>Recent files, format filters and entry points to offline projects.</td>
<td><strong>Nested layers</strong><br>Illustrator/PDF layer groups with visibility, ordering and Solo controls.</td>
</tr>
<tr>
<td>
<img src="docs/screenshots/05-sketch-review.png" alt="Sketch toolbar with pen, highlighter, line, arrow and eraser controls">
</td>
<td>
<img src="docs/screenshots/06-measurement.png" alt="Measurement toolbar with line, route, area and count modes, units and scale detection">
</td>
</tr>
<tr>
<td><strong>Sketch tools</strong><br>Pen, highlighter, line, arrow and eraser on the drawing canvas.</td>
<td><strong>Measurement tools</strong><br>Line, route, area and count modes with units, calibration and scale detection.</td>
</tr>
<tr>
<td>
<img src="docs/screenshots/07-3d-viewer.png" alt="OpenGL ES 2.0 3D viewer showing sample_archicad_pavilion.dae with camera, shading, section and measurement controls">
</td>
<td>
<img src="docs/screenshots/08-psd-viewer.png" alt="Photoshop document open in the Android PSD viewer">
</td>
</tr>
<tr>
<td><strong>3D viewer</strong><br>Camera presets, projection, shading, section plane and 3D measurement controls.</td>
<td><strong>Photoshop viewer</strong><br>Layered PSD rendering with a dedicated layer panel for inspection.</td>
</tr>
</table>

## Platform support

| Component | Role | Maturity |
| :--- | :--- | :--- |
| **Android** (`app/`) | Primary tablet app | First-release platform; most complete implementation |
| **iPadOS** (`iosApp/`) | Native SwiftUI app | Early MVP; not at Android parity |
| **Vellum Bridge** (`companion/`) | Optional desktop companion | Working local helper; live Archicad streaming not yet fully validated |

### Android: primary platform

The Android app in `app/` is the first-release platform and the most complete implementation. It targets Android 8.0 (API 26) and above, compiles against API 35, and is built with Kotlin, Jetpack Compose, Material 3 and OpenGL ES 2.0 for large tablets and stylus input.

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

The SwiftUI app in `iosApp/` targets iOS 16.0 and is generated with XcodeGen. It includes an offline library, PDF/AI viewing with PDFKit, PSD/SVG/TIFF previews, an INDD preview inspector, an IDML text viewer, SceneKit/ModelIO 3D inspection, PencilKit markup, an in-app English/Dutch switch, and the Vellum Bridge client with its PIN stored in the system Keychain. SVG files render in WebKit with scripts disabled and allowlist sanitisation.

It is an early MVP and **not** at Android parity: it has no AI/PSD layer inspector, calibrated measuring, GIS overlays, review pins or JPEG support, and no dedicated glTF/GLB loader (`.glb` has not been verified to load). It has not been runtime-verified on a physical iPad.

**PencilKit behaviour.** PDF/AI markup is persisted per page under `markups/` (`<file>_p<page>.pkdrawing`) and reloaded when pages change or the app relaunches. Persistence is separate from positioning: the `PKCanvasView` is a sibling overlay pinned to the view container rather than to the PDF page's coordinate space, so strokes do not stay anchored to page content when the PDF is zoomed or scrolled. Raster/image markup sits inside the zoomable content view, so it scales with the image, but those strokes are in-memory only and are not saved across launches.

### Vellum Bridge: optional desktop companion

`companion/vellum_bridge.py` is an optional Python 3.11 helper with no third-party dependencies. It watches a local sync folder, serves a LAN HTTP API on port 8765 with PIN pairing and CSRF/origin checks, announces itself via UDP discovery on port 8766, supports optional ADB push, prepares InDesign preview settings, and can stream live geometry from an open Archicad project through the Tapir add-on.

The Bridge is not required for offline viewing or review. Android client protocol and URL-validation logic are covered by unit tests, and the iPadOS workflow checks the Bridge's Python syntax. Live Archicad/Tapir streaming over Wi-Fi has not yet been fully verified end to end.

## Architecture

Vellum keeps each platform self-contained. The Android and iPadOS apps do not share application code; the optional Bridge connects to both over local HTTP.

```mermaid
flowchart LR
    subgraph Android["Android app (app/)"]
        AUI["Compose UI"] --> AVM["DesignViewerViewModel"]
        AVM --> AP["Pure-Kotlin parsers & models"]
        AVM --> AB["Android backends<br/>PdfRenderer, Canvas, OpenGL ES"]
        AVM --> AStore[("On-device storage<br/>files, caches, review data")]
    end

    subgraph iPad["iPadOS app (iosApp/)"]
        IUI["SwiftUI views"] --> IStore["OfflineLibraryStore"]
        IStore --> IF["System frameworks<br/>PDFKit, PencilKit, SceneKit/ModelIO, WebKit"]
        IStore --> IData[("On-device storage<br/>documents, markups, Keychain")]
    end

    B["Vellum Bridge<br/>Python desktop helper"]

    B -.->|"optional local Wi-Fi"| AVM
    B -.->|"optional local Wi-Fi"| IStore
```

- **Pure parsing and geometry.** Format parsers and review/geometry maths live in Kotlin under `model/` and `parser/`, separated from Android framework code so they can be tested on the JVM. Android-specific file loading, rendering, secure storage, caches and exporters live in `android/`, while Compose screens and the single state holder live in `ui/`.
- **Local-first data.** Imported files, thumbnails, render caches, annotations, review bundles, projects, version snapshots and backups are stored on the device. The ViewModel exposes one immutable `ViewerUiState` to the Compose layer.
- **Native iPadOS stack.** SwiftUI views read from an `OfflineLibraryStore` and delegate document work to PDFKit, PencilKit, SceneKit/ModelIO and a JavaScript-disabled, allowlist-sanitised SVG view in WebKit.
- **Optional desktop link.** The Bridge runs independently of the tablet apps. It sends files or Tapir-derived geometry to the tablet over the local network; no cloud service sits in that path.

## Getting started

### Android

Requirements: JDK 17 and the Android SDK (compile/target API 35). The Gradle wrapper downloads Gradle 8.10.2. Run from the repository root:

```bash
# JVM unit tests
./gradlew testDebugUnitTest --no-daemon

# Debug APK
./gradlew assembleDebug --no-daemon

# Minified release APK and Play Store App Bundle
./gradlew assembleRelease bundleRelease --no-daemon
```

On Windows PowerShell, use `.\gradlew.bat` instead of `./gradlew`. Release signing reads `keystore.properties` or the `VELLUM_KEYSTORE_PATH`, `VELLUM_STORE_PASSWORD`, `VELLUM_KEY_ALIAS` and `VELLUM_KEY_PASSWORD` environment variables. Without credentials, release artifacts remain unsigned.

### iPadOS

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

See [companion/BRIDGE_SETUP.md](companion/BRIDGE_SETUP.md) for LAN discovery, the desktop dashboard, Archicad/Tapir setup and optional Windows executable packaging.

## Development status and roadmap

Vellum is under active development and is **not yet published** on Google Play or the Apple App Store. Both CI workflows are defined in the repository: Android CI runs JVM unit tests and assembles the debug APK; iPadOS CI generates the Xcode project, runs simulator tests and builds an unsigned IPA artifact. A green CI build is not a substitute for validation on physical hardware.

Current limitations and their details are listed under [Platform support](#platform-support). Planned work, without fixed dates or release order:

1. Finish Android JPEG high-resolution viewer integration and validate large photo/scan workflows.
2. Expand automated coverage and hands-on validation for stylus input, 3D inspection, large files and live Bridge streaming.
3. Move iPadOS closer to parity: page-anchored PDF markup, persistent image annotations, `.glb` loading and layer/review tools.
4. Split the Android `DesignViewerViewModel` into smaller state holders without changing behaviour.
5. Prepare store releases once stability, validation and store/privacy requirements are met.

The AI Project Assistant backend groundwork exists in code, but the UI is intentionally deferred and shown as "Coming soon" in Settings.

## Documentation and contributing

Detailed references:

- [Vellum Bridge setup](companion/BRIDGE_SETUP.md): desktop setup, Archicad Tapir workflow and troubleshooting.
- [Store release guide](STORE_RELEASE_GUIDE.md): signing, packaging and release steps.
- [Engineering learning log](docs/LEARNING_LOG.md): background on the Android and tablet engineering decisions behind Vellum.
- [Developer and agent guidelines](AGENTS.md): architecture conventions, verification steps and project hard rules.
- [Complete project documentation](VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md): longer format and feature notes. Its status and test-count sections may lag the current source tree.
- [Android CI workflow](.github/workflows/android-ci.yml) and [iPadOS workflow](.github/workflows/ios-build.yml).

Vellum is an early-stage independent project without a formal governance model or contributor licence agreement yet. Contributions and issue reports are welcome:

- **Report a problem:** open an issue with the file format, platform and OS version, what you expected and the steps to reproduce it. Do not attach confidential drawings.
- **Propose code:** fork the repository, create a focused branch, follow the conventions in [AGENTS.md](AGENTS.md), run the relevant tests, and open a pull request describing what changed and how it was verified.
- **Keep secrets out of Git:** never commit keystores, `keystore.properties`, API keys or personal documents. Use the untracked local signing configuration or environment variables for release builds.

## Licence

Vellum is released under the [MIT License](LICENSE). It is an independent project and is not affiliated with, endorsed by or sponsored by Adobe, Graphisoft (Archicad), Autodesk or any other software vendor.
