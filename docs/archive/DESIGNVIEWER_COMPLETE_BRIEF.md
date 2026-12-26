# DesignViewer — Complete Product, UI & Architecture Brief

> **Purpose of this document:** A complete, up-to-date breakdown of everything currently built inside **DesignViewer** (`com.designviewer.app`), verified on your **Samsung Galaxy Tab S10+ (`SM-X820`)**. Screenshots are stored under `docs/screenshots/`.

---

## 1. Executive Summary & Target Hardware

- **App Name:** DesignViewer (`com.designviewer.app`, `versionName = "1.0.0"`)
- **Platform:** Native Android Tablet App — Kotlin + Jetpack Compose + Material 3 (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`, Compose BOM `2024.11.00`)
- **Connectivity:** **100% Offline.** Zero network calls, zero telemetry, zero cloud lock-in. All parsing, rendering, SHA-256 fingerprinting, calibration, annotations, GIS transforms, 3D OpenGL rendering, and CSV/PDF/ZIP export run strictly on-device.
- **Primary Device Target:** Large Android tablets (live-tested on **12.4-inch Samsung Galaxy Tab S10+**, `2800 × 1752`, 120Hz display, with **Samsung S Pen** hover, barrel side-button modifiers, palm rejection, and multi-touch).
- **Languages Supported:** Full runtime toggle between **Nederlands (`nl`)** and **English (`en`)** (`app/src/main/java/com/designviewer/app/ui/i18n/AppStrings.kt`).
- **Themes Supported:** **Dark Studio (`Donkere Studio`)** and **Light Studio (`Lichte Studio`)**, plus 4 independent or theme-synced canvas backdrops.

---

## 2. Live UI Tour (`docs/screenshots/`)

- [01_home_dark.png](docs/screenshots/01_home_dark.png) — Studio Gallery Home (Dark Studio, `v2_` transparent PNG thumbnail, crisp dark dashed open-file card)
- [02_projects.png](docs/screenshots/02_projects.png) — Offline Project Workspaces & Portable Review Pack import
- [03_settings_dialog.png](docs/screenshots/03_settings_dialog.png) — Scrollable 2-column `Studio-instellingen` (with `Gereedschapsbalk rechts`, `S Pen handpalmafwijzing`, `Cache legen`)
- [04_canvas_clean.png](docs/screenshots/04_canvas_clean.png) — Full-bleed Immersive Canvas (`>= 85%` artwork area, 6-tool `ToolRail` with `[ | ]` Compare & Review Pins, compact `ZoomPill`)
- [05_layers_panel.png](docs/screenshots/05_layers_panel.png) — Floating Layers Panel with sublayer ratios, high-contrast Undo/Redo, Saved Views, right-aligned drag grips, and one-line inline hint strip
- [06_sketch_tool.png](docs/screenshots/06_sketch_tool.png) — S Pen Sketch bottom bar (outlined color swatches, ink-matched dot sizes, Bezier Pen/Highlighter/Line/Arrow, slanted Eraser, Undo/Redo, auto-hidden `ZoomPill`)
- [07_measure_tool.png](docs/screenshots/07_measure_tool.png) — Measure & Takeoff bar (`Lijn | Route | Vlak | Tellen`, `m | cm | mm`, calibration badge, `Schaal zoeken`, `Register`)
- [08_zoom_menu.png](docs/screenshots/08_zoom_menu.png) — Zoom & Canvas Controls menu offset cleanly beside `ToolRail` with contrast-ringed canvas swatches
- [09_review_pins.png](docs/screenshots/09_review_pins.png) — Anchored Review Pins bottom bar (`Pin plaatsen`, `Opmerkingen (0)`)

---

## 3. Supported File Formats & Offline Engines

- **Adobe Illustrator / PDF (`.ai`, `.pdf`):** Embedded PDF stream parsing, nested OCG `/Order` tree, visibility + Z-order PDF patching (`AiPdfLayerPatcher`), 48 MB RAM-aware cache + disk cache + HD viewport tile cropping, adjacent-page prefetch, SHA-256 `docId`.
- **Adobe Photoshop (`.psd`):** Pure-Kotlin PSD layers + nested `lsct` groups, 3-state eye (`100% / 32% / 0%`), live per-layer opacity slider, Z-order & folder moves, live vs composite preview.
- **Adobe InDesign (`.indd`) & IDML (`.idml`):** Embedded JPEG + XMP metadata extraction for `.indd`; ZIP/XML spread & searchable `Story` text extraction with 1-tap copy for `.idml`.
- **SVG & TIFF (`.svg`, `.tif`, `.tiff`):** Native vector rendering + pure-Kotlin TIFF decoding.
- **Archicad & 3D Models (`.obj`, `.stl`, `.glb`, `.pln`, `.pla`):** Hardware-accelerated OpenGL ES 2.0 viewport using static GPU VBOs (`splitTriangleVertexRanges` >65k vertex safety), zero per-frame allocations, `RENDERMODE_WHEN_DIRTY` + Android 11+ `setFrameRate(120f)` inertial fling, synced 64dp **ViewCube**, GLES 2.0 **X/Y/Z cutting plane** with dark poché back-face rendering, Möller–Trumbore raycast **part picking / isolation / 3D point-to-point distance + `ΔZ`**, and **saved camera viewpoints**.
- **Offline GIS Overlays (`.geojson`, `.gpkg`):** Pure-Kotlin GeoJSON & GeoPackage SQLite/WKB parser (`GeoOverlayParser.kt`) + Dutch RD New (`EPSG:28992`) / Web Mercator (`EPSG:3857`) / WGS84 transforms and 2-point affine sheet calibration (`GeoReferenceMath.kt`).

---

## 4. Pro Design-Review & Field Workflows

1. **Multimodal S Pen & Ergonomics:** Simultaneous 1/2-finger pan/zoom while S Pen runs the active tool; barrel side-button hold switches to Erase (Sketch), Ortho 45°/90° snap (Measure), or Marquee Zoom (Pan/Zoom); passive S Pen hover preview; `116.dp` 2.5× magnifying loupe on touch Measure handle drags; `toolRailOnRight` toggle for left-handed users.
2. **Persistent Measurements & Symbol Takeoff:** Line, Path, Area (`m²`/`ha`), and Count takeoff markers (*Trees, Benches, Parking, Lights*) saved per SHA-256 `docId` + exported as CSV schedule or multi-page A4 PDF report.
3. **Anchored Review Issue Pins:** Coordinate-anchored pins with title, notes, category, priority, status, optional local photo attachment, and optional offline GPS coordinate.
4. **True 2-File Revision Comparison:** Compare against Snapshot A or a separately opened **Revision B** file using **Split**, **Opacity Overlay**, **Blink**, or **Pixel Diff** modes plus fine offset alignment.
5. **Page & Artboard Navigator:** Lazy-rendered contact sheet with bookmarks and annotation/measurement/issue indicators.
6. **Offline Project Workspaces & `.zip` Review Packs:** Group drawings/models into offline projects, export portable `.zip` packs (manifest, project records, annotations, photos), and re-import with SHA-256 relinking.

---

## 5. Verification Status

- **Unit Tests:** **61 / 61 passed (`0 failures`, `0 errors`, `0 skipped`)** across 17 test suites (`.\gradlew.bat testDebugUnitTest --no-daemon`).
- **Debug APK:** `app/build/outputs/apk/debug/app-debug.apk` (`18,376,118` bytes, 0 compiler errors, 0 Kotlin warnings).
- **Live Device Check:** Installed on Samsung Galaxy Tab S10+ (`R5GLB2DYTLJ`), cold launch (`TotalTime: 676 ms`, `PID=7638`), empty `logcat -d -b crash`, visually verified across `01`–`09`.
