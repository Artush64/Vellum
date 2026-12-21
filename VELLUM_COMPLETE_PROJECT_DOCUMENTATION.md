# Vellum (DesignViewer) — Complete Project Documentation

> **Project Root:** `C:\Users\artus\.gemini\antigravity\scratch\DesignViewer`  
> **App Name:** **Vellum** (Gradle root `DesignViewer`, Android `applicationId = "com.designviewer.app"`, `versionName = "1.0.0"`, `versionCode = 1`)  
> **Platforms:** Native Android Tablet App (primary — Kotlin + Jetpack Compose + Material 3 + OpenGL ES 2.0), Windows Desktop Companion (**Vellum Bridge**, Python 3.11), and Native iPadOS/iOS Port (`iosApp/`, SwiftUI + Metal + PDFKit + PencilKit).

---

## 1. Executive Summary & Core Philosophy

**Vellum** is a 100% offline-first design, CAD, and architecture review app built for large tablets—primarily tested and tuned on the **12.4-inch Samsung Galaxy Tab S10+** (`2800 × 1752`, 120Hz LTPO display, Samsung S Pen) in both landscape and portrait/split-screen orientations.

### Core Principles
- **100% Offline Core:** All file parsing, PDF/vector rendering, PSD compositing, 3D OpenGL ES 2.0 mesh rendering, BIM layer classification, S Pen annotations, calibrated measurements, GIS coordinate transforms, version snapshots, and PNG/JPG/PDF/CSV/GeoJSON/ZIP exports run locally on-device with zero cloud lock-in or telemetry.
- **Calm "Stille Studio" Interface:** At least **85%** of the viewport stays unobstructed artwork/model space, framed by translucent floating glass pills and collapsible side panels.
- **Bilingual Runtime UI:** Instant runtime switching between **Nederlands (`nl`, default)** and **English (`en`)** with full string parity verified in automated tests.
- **Dual Studio Themes:** **Donkere Studio (Dark)** and **Lichte Studio (Light)** plus 4 canvas backdrops (`Dark`, `Mid-Gray`, `Light`, `White`) that can either follow the active theme or be locked independently.
- **Publish-Ready & Shareable:** Generic, non-personalized copy suitable for distribution to peers or publishing to Google Play / Apple App Store, with signed APK/AAB release outputs and an optional modular desktop companion.

---

## 2. Supported File Formats & Parsing Engines

All core parsers live in pure Kotlin (`app/src/main/java/com/designviewer/app/parser/`) and are verified offline against fixtures in `test_samples/`.

| Format | Extensions | Parser / Renderer | Capabilities & Notes |
| :--- | :--- | :--- | :--- |
| **Adobe Illustrator / PDF** | `.ai`, `.pdf` | `AiParser.kt`, `AiPdfLayerPatcher.kt`, `AiPdfRenderer.kt` | Extracts embedded PDF stream from PDF-compatible `.ai` and native `.pdf`. Multi-page/artboard navigation, nested OCG `/Order` layer tree, live layer visibility & Z-order PDF stream patching, 48 MB RAM-aware LRU + disk render cache (`DiskRenderCache.kt`), HD viewport tile cropping, adjacent-page prefetch, in-place save / Save Copy As PDF. |
| **Adobe Photoshop** | `.psd` | `PsdParser.kt`, `DocumentModels.kt` (`PsdDocument`) | Pure-Kotlin header, merged composite preview, and full layer records including nested `lsct` groups. Multi-threaded row-stripe SRC_OVER alpha compositor supporting 3-state eye visibility (`100% / 32% dimmed / 0% hidden`), per-layer opacity slider, Z-order & folder drag-reordering. |
| **Adobe InDesign** | `.indd` | `InddParser.kt`, `InddViewerPane.kt` | Scans binary structure for embedded XMP metadata and all embedded JPEG page previews (fixing CMYK/color-channel rendering). Dedicated tabbed inspector (`Overview`, `Swatches`, `Fonts`, `Links`) with 1-tap copy-all-fonts and clear preview-scope guidance. |
| **InDesign Markup** | `.idml` | `IdmlParser.kt`, `IdmlViewerPane.kt` | In-memory ZIP/XML extraction of spreads, pages, geometric bounds, and stories. Searchable text frame viewer with spread filtering and 1-tap copy. |
| **SVG** | `.svg` | `SvgParser.kt`, `SvgAndroidRenderer.kt` | Native vector parsing (dimensions, `viewBox`, title, node count) and scalable Android rendering. |
| **TIFF** | `.tif`, `.tiff` | `TiffParser.kt` | Pure-Kotlin TIFF header/IFD decoder (Uncompressed, LZW, JPEG, Deflate/ZIP, PackBits) and raster preview. |
| **3D / Archicad** | `.dae`, `.obj`, `.stl`, `.glb`, `.pln`, `.pla` | `ColladaParser.kt`, `Model3DParser.kt`, `Model3DGrouping.kt`, `Model3DGlSurface.kt` | Full interactive OpenGL ES 2.0 3D viewer for COLLADA (`.dae`), Wavefront (`.obj`), binary/ASCII `.stl`, and binary glTF (`.glb`). `.pln`/`.pla` (closed proprietary Archicad format) show embedded previews + step-by-step `.dae` export / 1-tap **Vellum Bridge** Live 3D guidance. |
| **Offline GIS Overlays** | `.geojson`, `.gpkg` | `GeoOverlayParser.kt`, `GeoReferenceMath.kt` | Pure-Kotlin GeoJSON and GeoPackage (SQLite/WKB) vector overlay parser with WGS84 (`EPSG:4326`), Dutch RD New (`EPSG:28992`), and Web Mercator (`EPSG:3857`) transforms plus 2-point affine sheet georeferencing. |

---

## 3. Complete Feature Inventory

### 3.1 Studio Home Gallery & Offline Project Workspaces
- **Collapsible Sidebar (`HomeSidebar.kt`):** Expands (`240.dp`) or collapses (`72.dp`) in landscape; adaptive navigation in portrait. Quick links for *All Files*, *Pinned*, *Recent*, *Projects*, *Desktop Sync* (when enabled), *Batch Export*, *Video Walkthrough*, *Quick Guide*, Dark/Light theme switcher, and *Studio Settings*.
- **File Gallery (`HomeScreen.kt`, `HomeFileCards.kt`):**
  - Live filename search, format filter chips (`All`, `AI`, `PDF`, `PSD`, `INDD`, `IDML`, `SVG`, `TIF`, `3D`) with dimmed empty states, sorting (*Last opened*, *Name*, *File type*), and *Grid* vs *Compact list* toggle.
  - Persistent `480×300` thumbnail cache (`ThumbnailStore.kt`) stored in app cache without black letterbox bars, tied to *Clear cache* in Settings.
  - Pinned files strip + `16:10` gallery cards showing format program badges (`ProgramBadges.kt`), file size, relative date, and pin/remove menus.
- **Offline Project Workspaces (`HomeProjectsView.kt`, `ProjectWorkspaceStore.kt`, `ReviewPackageExporter.kt`):** Group related drawings and 3D models into named offline projects, export portable `.zip` review packs (manifest, project records, annotations, pin photos), and re-import on another device with SHA-256 fingerprint relinking (`DocumentIdentity.kt`).

### 3.2 2D Full-Bleed Canvas & Multimodal S Pen Suite
- **Immersive Full-Bleed Workspace (`DesignViewerApp.kt`, `ZoomableCanvas.kt`):** Hides Android system bars with swipe-to-reveal (`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`) and enforces safe bottom insets (`navigationBarsIgnoringVisibility` + `displayCutout` + `28.dp` clearance) above the Samsung One UI taskbar.
- **Multimodal Input & Palm Rejection (`PointerInputUtils.kt`):**
  - Hardware-grade palm rejection (`TOOL_TYPE_PALM`, `FLAG_CANCELED`, `touchMajor`, stylus proximity window) on both canvas and floating toolbars.
  - Simultaneous 1/2-finger pan/zoom while S Pen executes the active tool.
  - **S Pen Barrel Button (`BUTTON_STYLUS_PRIMARY`):** Hold to switch to Stroke Eraser (in Sketch), 45°/90° Ortho lock (in Measure), or Marquee Zoom (in Pan/Zoom).
  - **S Pen Hover Preview:** Live cursor ring, crosshair, and live Eyedropper color sampling before nib contact.
  - **Left-Handed Mode (`toolRailOnRight`):** Mirrors `ToolRail` and side panels cleanly.
- **S Pen Sketching (`ToolBottomBars.kt`, `AnnotationStore.kt`):**
  - Exact tip-aligned coordinate mapping.
  - Tools: **Pen**, **Highlighter**, **Line**, **Arrow**, and **Eraser**; 6 outlined color swatches (always visible on dark and light bars); 3 visual stroke-size dots; Undo/Redo stack; Show/Hide toggle; Clear-All with instant Undo toast; persistent per-document/per-page storage.
- **Calibrated 2D Measuring & Symbol Takeoff (`ScaleDetector.kt`, `QuantityRegisterSheet.kt`):**
  - Modes: **Line**, **Path** (multi-segment), **Area** (Shoelace polygon `m²` + perimeter), and **Count** takeoff markers (*Trees, Benches, Parking, Lights*).
  - Units: `m`, `cm`, `mm`.
  - **Automatic Scale Detection:** Scans drawing for graphic scale bars or `1:N` text ratios, plus manual known-distance calibration and preset architectural ratios (`1:50`–`1:5000`), persisted per file.
  - Touch magnifying loupe (`116.dp`, `2.5×`) when dragging vertices by finger.
  - **Quantity Register:** View, jump to page, delete, or export measurements/counts as **CSV**, **A4 PDF Report**, or **GeoJSON**.
- **Color Eyedropper:** Samples live pixel color under S Pen/finger with **HEX**, **RGB**, and **CMYK** values + 1-tap copy (and live GIS lon/lat coordinate readout when georeferenced).
- **2-File & Snapshot Revision Comparison (`RevisionDiffMath`):** Compare current canvas against Snapshot A or a separately loaded **Revision B** file using **Split**, **Overlay** (opacity slider), **Blink**, and **Pixel Diff** modes plus fine manual X/Y alignment nudging.
- **Anchored Review Issue Pins (`ReviewPinsSheet.kt`):** Coordinate-anchored review markers with number, title, notes, category (*Question, Change, Verify on site, Conflict*), priority (*Low, Medium, High*), status (*Open, In progress, Resolved*), optional local photo attachment, and optional offline GPS coordinates.
- **Page & Artboard Navigator (`PageNavigatorDialog.kt`):** Lazy-rendered thumbnail contact sheet with page bookmarks and markup/issue indicators.
- **Zoom Pill & Canvas Menu (`ZoomPillAndMenu.kt`):** Compact zoom readout + `Fit` button; popover menu for zoom presets, **Grid**, **Rulers**, **Canvas Backdrops**, and Presentation Mode; auto-hides while bottom tool bars are open.

### 3.3 Hierarchical 2D Layers Panel (`FloatingLayersPanel.kt`, `LayerHierarchyOps.kt`)
- Floating right-docked card (`344.dp` on tablet, responsive bottom sheet on compact screens).
- Nested collapsible folders with rotating chevrons and visible/total sublayer counters.
- **Working Drag-and-Drop Reordering** (with floating drag overlay, accent insertion line, haptic feedback, and long-press fallback) sharing the exact same `LayerHierarchyOps` engine as the `↑`/`↓` and *Move to folder* precision buttons.
- **Solo Mode** (with active header badge and 1-tap clear), **30-step Undo/Redo**, **Saved Layer Views (Presets)**, live layer search, quick filters (*Show all, Hide all, Invert, Reset, Visible only, Expand/Collapse*), and PSD 3-state visibility + per-layer opacity slider.

### 3.4 Interactive 3D & Archicad Viewport (`Model3DViewerPane.kt`, `Model3DGlSurface.kt`)
- **OpenGL ES 2.0 Hardware Engine:**
  - Uploads static GPU VBOs once per model, automatically splits sub-meshes > 65,535 vertices for `GL_UNSIGNED_SHORT` compatibility across API 26–35, and performs zero allocations in `onDrawFrame()`.
  - `RENDERMODE_WHEN_DIRTY` with inertial orbit fling and `Surface.setFrameRate(120f)` on Android 11+ while orbiting (scaling down when idle to save battery).
  - Properly manages VBO lifecycle and `compiledDocRef` across Compose recompositions and `LifecycleEventEffect` resume/pause.
- **Camera, Shading & Lighting Controls:**
  - Immediate animated camera snapping: **Iso**, **Top**, **Front**, **Side** + synced interactive `64.dp` **ViewCube**.
  - **Shaded**, **Clay**, and **Wireframe** modes; **Perspective** vs **Orthographic** projection; **4 Lighting Presets** (*Studio, Daylight, Warm, High Contrast*); ground **Grid** toggle.
  - **Saved 3D Viewpoints:** Persist camera pose + visible part sets per document.
- **Real-Time Section / Cutting Plane:** GLES 2.0 fragment shader clip plane (`uClipEnabled`, `uClipPlane`) with architectural orientation labels (**Plan / Front / Side** in EN; **Grondplan / Voor / Zij** in NL), **Flip** toggle, smooth position slider, and dark architectural poché back-face shading (`!gl_FrontFacing`).
- **3D Part Picking & 3D Measure (`Model3DRaycast.kt`):**
  - Tap any mesh part to inspect its name & triangle count and isolate/unisolate it.
  - **3D Measure mode:** Unified `touchSlop` tap detection (no orbit conflict), magnetic corner snapping, live top-center HUD status pill, and screen-projected 3D dimension line showing total distance, horizontal distance (`↔`), and elevation difference (`ΔZ`).
- **Automatic 3D Layer Naming, Consolidation & High-Contrast BIM Hierarchy (`ColladaParser.kt`, `Model3DGrouping.kt`, `Model3DViewerPane.kt`):**
  - Recovers real COLLADA `<library_images>` texture filenames, `<newparam>` surface/sampler links, and `<transparency>` alpha values instead of displaying generic `Material_1..1846` or `VisualSceneNode` labels.
  - Classifies geometry into **9 BIM categories**: *Walls, Slabs & Floors, Roofs, Windows & Glass, Doors, Stairs & Railings, Structure, Site & Landscape, Objects & Finishes*.
  - Automatically consolidates exports with **> 48 fragmented parts** that share resolved name and color bucket (keeping smaller models untouched).
  - **High-Contrast 3D Elements Panel (`360.dp`):** Live search, `All | Visible | Hidden` filters, `Show all / Hide all`, `Expand / Collapse`, Solo active banner, distinct `cardSurface` folder cards with visible/total badges, crisp bordered **`Layer3DSoloButton`** (on both folders and individual child parts), and 3-state **`Layer3DVisibilityButton`** (*Visible* bright, *Partial* accent-tinted, *Hidden* coral-tinted) legible in both Dark and Light Studio.

### 3.5 Minimized Structured File Inspector (`ProjectIntelligence.kt`, `FileInspectorSheet.kt`)
- Replaces cluttered permanent metadata blocks with a dedicated **File Info** button in both the top-left `FilePill` and the 3D panel header.
- Opens a structured modal for **every supported format** featuring:
  - **4 Scannable KPI Tiles** (format-specific top metrics).
  - **Collapsible Accordion Sections** (`Overview & Origin`, `Spatial Dimensions & Geometry`, `BIM Hierarchy / Layer Structure` with visual percentage bars, `Materials / Typography / Swatches / Links`, `Review, Measurements & Versions`) with `Expand / Collapse All`.
  - **1-Tap Copy Specs:** Copies a clean structured Markdown report to the clipboard.

### 3.6 Productivity, Export, Versioning, Profiles & Backup
- **Save & Export (`DocumentSaver.kt`, `PngExporter.kt`, `ExportDialog.kt`):** Save patched PDF layers/markups back to file or Save Copy As; export **PNG**, **JPEG** (1× / 2× memory-safe capped), or **PDF** to `Pictures/DesignViewer` (MediaStore API 29+ / legacy 26–28) or share via Android Share Sheet.
- **Batch Export (`BatchExporter.kt`, `BatchExportDialog.kt`):** Convert multiple `.indd`, `.ai`, `.pdf`, `.psd`, or `.svg` files into 1 combined PDF, individual PDFs, or PNGs using streaming 1-bitmap-at-a-time memory management.
- **Document Version History (`VersionHistoryStore.kt`, `VersionHistorySheet.kt`):** Capture and restore named snapshots of S Pen sketches + layer visibility/order keyed by document fingerprint.
- **Workspace Profiles (`ToolModels.kt`, `SettingsDialog.kt`):** 1-tap switching between **Architect CAD** (dark + grid + rulers), **Field Site** (high-contrast daylight), **Presentation** (clean dark), and **Custom** (save current setup).
- **Automated Cloud-Folder & Local Backup (`BackupManager.kt`):** Rolling local auto-backup snapshots plus full `.zip` backup export/restore to Drive/OneDrive/local storage.
- **Interactive Animated Walkthrough (`InteractiveWalkthroughDialog.kt`):** 6-chapter animated visual guide with moving pointer demonstrations + static **Quick Guide (`QuickGuideDialog.kt`)**.
- **DeX & Hardware Keyboard Shortcuts (`KeyboardShortcutHandler.kt`):** `1–6` Tools, `Ctrl+Z` / `Ctrl+Shift+Z` Undo/Redo, `L` Layers, `G` Grid, `F` Presentation, `0` Fit, `←/→` Pages, `V` Version History, `Esc` Exit (automatically disabled when modals/text inputs are open via `anyModalOpen`).

### 3.7 Deferred Feature — AI Project Assistant ("Coming Soon")
- **Current UI State:** Hidden from `ActionPill` to keep the canvas toolbar uncluttered; shown in `SettingsDialog.kt` as a calm 1-row **`AI Project Assistant` · `Coming soon` / `Binnenkort`** roadmap badge.
- **Implemented Backend Foundation (ready & unit-tested):**
  - `ProjectIntelligence.kt` (`ProjectContextSnapshot`, `ProjectIntelligenceBuilder.buildAiContextPrompt()`)
  - `ProjectAssistantEngine.kt` (bilingual EN/NL offline architectural Q&A engine with executable `AssistantAction` chips)
  - `ProjectAiCloudClient.kt` (optional BYOK Gemini API / OpenAI-compatible / local Ollama HTTP client with graceful offline fallback)
  - `ProjectAssistantSheet.kt` (floating chat UI with Markdown bold formatting and quick prompt chips)
  - `AppSettings` / `AppPreferences` fields (`aiProvider`, `aiApiKey`, `aiModelName`, `aiCustomEndpoint`).

---

## 4. Architecture & Complete Source Tree

### Architectural Pattern
- **Single-ViewModel Unidirectional Data Flow:** `DesignViewerViewModel` exposes one immutable `StateFlow<ViewerUiState>`. UI composables are stateless consumers receiving state + event lambdas.
- **Strict Threading:** File I/O, disk caching, ZIP/PDF patching, and bridge HTTP run on `Dispatchers.IO`; PSD compositing, scale detection, raycasting, and 3D parsing run on `Dispatchers.Default`; Compose UI runs on `Dispatchers.Main`.
- **Architectural Refactoring (Wave 3):** Pure-Kotlin bounded `UndoRedoHistory` (`30` layer / `40` annotation depth) and `CanvasDomainOps` (`strokeHitsPoint`, `orderSignatureFor`, `collectAncestorOcgIds`, `cyclePsdLayerVisibility`, `estimateLoadedFileSize`, `buildExportBaseName`) extracted from `DesignViewerViewModel`; `DocumentSaveCoordinator` and `DocumentExportCoordinator` isolate SAF PDF writes and bitmap/PDF exports with `try/finally { recycle() }`.
- **State Persistence & Navigation:** `DesignViewerApp.kt` and `HomeScreen.kt` preserve modal/navigation/filter state with `rememberSaveable` and hierarchical `BackHandler`; `MainActivity.kt` persists pending SAF/photo-pin IDs across `onSaveInstanceState`; `BatchExportDialog.kt` posts progress updates to the main thread; `HomeScreen.kt` wires `onClearRecents` for unpinned recents; `ExportDialog`, `SaveViewPresetDialog`, and error dialogs use `DialogProperties(usePlatformDefaultWidth = false)`; `PageNavigatorDialog.kt` provides a `40.dp` bookmark touch target.
- **Zero Heavy Third-Party Dependencies:** No Room, no Hilt/Dagger, no Retrofit/OkHttp—minimal APK footprint using Kotlin Coroutines, Compose BOM `2024.11.00`, `material-icons-extended`, `HttpURLConnection`, and `org.json` (plus `ui-test-junit4` / `ui-test-manifest` for instrumented Compose UI tests).

### Directory Map
```text
DesignViewer/
├── AGENTS.md                                # Concise AI coding agent rules & checklist
├── VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md # This complete master documentation
├── DESIGNVIEWER_COMPLETE_BRIEF.md           # Earlier visual brief + screenshot index
├── AI_REVIEW_PROMPTS.md                     # External multi-AI audit prompts
├── STORE_RELEASE_GUIDE.md                   # Play Store, sideload & iPadOS release steps
├── build.gradle.kts / settings.gradle.kts / gradle.properties
├── .github/workflows/ios-build.yml          # GitHub Actions macOS-15 iPadOS .ipa CI workflow
├── companion/                               # Windows Desktop Companion (Vellum Bridge)
│   ├── vellum_bridge.py                     # Python 3.11 HTTP/UDP server + Tapir Live 3D
│   ├── Start_Vellum_Bridge.bat              # 1-click launcher
│   ├── build_windows_exe.bat                # PyInstaller standalone .exe builder
│   └── README_FOR_FRIENDS.md                # End-user setup guide (EN + NL)
├── iosApp/                                  # Native SwiftUI + Metal iPadOS/iOS port
│   ├── project.yml                          # XcodeGen project definition
│   └── Vellum/                              # VellumApp, HomeView, PdfAiViewer, Model3DViewer,
│                                            # DocumentInspectors, BridgeClient, BridgeSyncSheet,
│                                            # Theme, Models, Info.plist, Assets.xcassets
├── scripts/
│   ├── generate_test_samples.py             # Offline test fixture generator
│   └── Export_For_DesignViewer.jsx          # InDesign ExtendScript helper
├── test_samples/                            # Offline binary/XML/3D test fixtures (7 files)
├── docs/screenshots/                        # Reference UI screenshots (01–09)
├── keystore/                                # Release signing keystore (gitignored)
├── release_dist/                            # Signed Vellum-v1.0.0-release.apk & .aab
└── app/
    ├── build.gradle.kts                     # Android config, R8, release signing
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml          # ACTION_VIEW filters, INTERNET, GLES2
        │   ├── res/                         # Brand mark, adaptive icons, Inter & JetBrains Mono fonts,
        │   │                                # xml/network_security_config.xml
        │   └── java/com/designviewer/app/
        │       ├── MainActivity.kt
        │       ├── android/                 # Android services, persistence & Save/Export coordinators
        │       │                            # (DocumentSaveCoordinator, DocumentExportCoordinator, etc.)
        │       ├── model/                   # Pure-Kotlin domain, UndoRedoHistory & CanvasDomainOps
        │       ├── parser/                  # Pure-Kotlin format parsers (SafeXml, ColladaParser, etc.)
        │       └── ui/
        │           ├── DesignViewerApp.kt
        │           ├── DesignViewerViewModel.kt
        │           ├── canvas/              # FloatingTopChrome, ToolRail, ToolBottomBars,
        │           │                        # ZoomPillAndMenu, KeyboardShortcutHandler
        │           ├── components/          # DvPrimitives, ZoomableCanvas, FileInspectorSheet,
        │           │                        # ProjectAssistantSheet, SettingsDialog, ExportDialog,
        │           │                        # BatchExportDialog, BridgeSyncDialog, VersionHistorySheet,
        │           │                        # QuickGuideDialog, InteractiveWalkthroughDialog,
        │           │                        # ProgramBadges, PointerInputUtils
        │           ├── home/                # HomeScreen, HomeSidebar, HomeFileCards, HomeProjectsView
        │           ├── i18n/                # AppStrings.kt (EN + NL)
        │           ├── layers/              # FloatingLayersPanel.kt
        │           ├── review/              # QuantityRegisterSheet, ReviewPinsSheet,
        │           │                        # PageNavigatorDialog, GisContextDialog
        │           ├── testing/             # DvTestTags.kt (centralized Compose UI test tags)
        │           ├── theme/               # Theme.kt (DvColors, DvType, DvShapes, DvSpacing, DvMotionTokens)
        │           └── viewers/             # AiViewerPane, PsdViewerPane, InddViewerPane, IdmlViewerPane,
        │                                    # SimpleImageViewerPane, Model3DViewerPane, Model3DGlSurface
        ├── androidTest/java/com/designviewer/app/ # AndroidRuntimeValidationTest & ComposeUiJourneysTest
        └── test/java/com/designviewer/app/        # 24 JUnit4 test suites (107 unit tests)
```

---

## 5. Stille Studio Design System (`ui/theme/Theme.kt` & `DvPrimitives.kt`)

| Token | Dark Studio (`DarkDvColors`) | Light Studio (`LightDvColors`) | Usage |
| :--- | :--- | :--- | :--- |
| `homeBg` | `#121316` | `#F4F5F7` | Gallery backdrop, recessed hidden controls |
| `sidebarSurface` | `#1B1D22` | `#FAFBFD` | Home sidebar |
| `cardSurface` | `#22252C` | `#FFFFFF` | Gallery cards, 3D category folder cards, inspector sections |
| `glass` | `#1B1D22` @ 98% | `#FCFCFD` @ 98% | Floating glass pills & panels (`DvFloatingSurface`) |
| `solid` | `#282C34` | `#FFFFFF` | Popover menus, dialogs, high-contrast buttons/chips |
| `accent` | `#6E9EFF` | `#2F62D6` | Primary actions, active selections, Solo active state |
| `onAccent` | `#0A162B` | `#FFFFFF` | Text/icons on solid `accent` fills |
| `text` / `text2` / `text3` | `#EAECEF` / `#A0A7B3` / `#949CAA` | `#181B20` / `#555C66` / `#5F6773` | Primary, secondary, and muted labels |
| `hairlineBorder` | `8% white` | `8% #14181F` | Subtle `1.dp` panel/card separation |
| `warnText` | `#FF8589` | `#C73338` | Destructive actions & hidden-layer state |

- **Typography (`DvType`):** Bundled offline **Inter** (`regular`, `medium`, `semibold`) for UI text and **JetBrains Mono** (`medium`) for numeric values (`value`, `valueSmall`).
- **Shapes (`DvShapes`):** `pill` (`26.dp`), `bar` (`32.dp`), `panel` (`24.dp`), `menu` (`22.dp`), `card` (`18.dp`), `galleryCard` (`16.dp`), `button` (`14.dp`), `control` (`12.dp`), `full` (`CircleShape`).
- **Motion (`DvMotionTokens`):** `130–220 ms` crisp springs and `FastOutSlowInEasing` tweens, automatically collapsing to `0 ms` when Android's "Remove animations" accessibility setting is enabled.

---

## 6. Vellum Bridge Desktop Companion (`companion/`)

- **Runtime:** Python 3.11 standard library (`vellum_bridge.py`), HTTP server on **port `8765`** + UDP broadcast discovery on **port `8766`**.
- **Launchers:** `Start_Vellum_Bridge.bat` or standalone `VellumBridge.exe` via `build_windows_exe.bat`.
- **Sync Directory:** `Documents\VellumSync` (watch folder for `.dae`, `.obj`, `.glb`, `.stl`, `.ai`, `.pdf`, `.psd`, `.indd`, `.idml`).
- **REST API Endpoints:**
  - `GET /api/health` — Bridge health check
  - `GET /api/status` — Bridge, Archicad, and Tapir add-on status
  - `GET/POST /api/config` — Sync folder & optional PIN configuration
  - `GET /api/files` & `GET /api/download/<name>` — List and download synced files
  - `GET /api/archicad/scan` — Detect running Archicad instances
  - `POST /api/archicad/pull3d` — Stream live 3D geometry directly from the active Archicad project via Tapir's `Get3DGeometryOfElements` (grouped by architectural element type, zero Publisher Sets required)
  - `POST /api/archicad/install-tapir` — Locate/download and launch `TapirInstaller_Win.exe`
  - `POST /api/indesign/optimize` — Install InDesign startup script setting `ALL_PAGES` + `1024 px` preview embedding
- **Offline Persistence:** Every model pulled or synced through Vellum Bridge is saved locally on the tablet so it remains 100% accessible offline away from the computer.

---

## 7. Native iPadOS / iOS Port (`iosApp/`)

- **Stack:** SwiftUI + Metal (`Model3DViewer.swift` with perspective/ortho presets) + PDFKit + PencilKit (`PdfAiViewer.swift`) + VoiceOver accessibility + Vellum Bridge LAN discovery (`BridgeClient.swift`, `BridgeSyncSheet.swift`).
- **Project Generation & CI:** Defined in `iosApp/project.yml` (XcodeGen) and compiled automatically on GitHub Actions `macos-15` via `.github/workflows/ios-build.yml`, producing an unsigned `Vellum-iPadOS.ipa` artifact ready for Sideloadly/AltStore sideloading or future App Store Connect signing.
- **First Successful Automated iPadOS CI Build (`Artush64/Vellum`):**
  - **Workflow:** `Build Vellum iPadOS` — Run `50714555550` (**SUCCESS**)
  - **Commit:** `e8ef92f3ce500a116fc75177ecbbe463ea2f7a56`
  - **Artifact:** `Vellum-iPadOS-IPA` (~`2.56 MB`, expires `21 March 2027`)
  - **Verified:** XcodeGen project generation, Release configuration compilation (after replacing iOS-incompatible `List(selection:)` in `HomeView.swift`, marking stateless `IdmlTextViewer` helpers `nonisolated` in `DocumentInspectors.swift`, and switching `.github/workflows/ios-build.yml` to use the runner's preinstalled Xcode with runtime diagnostics), and unsigned IPA packaging/upload.
  - **Not yet verified on physical iPad:** Code signing, installation via Sideloadly/AltStore/TestFlight, and real-device runtime/UI/PencilKit/Metal functionality.

---

## 8. Build, Verification, Signing & Deployment

### Environment Setup (Windows PowerShell 5.1)
```powershell
$env:JAVA_HOME = "$env:LOCALAPPDATA\Programs\jdk-17"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
Set-Location 'C:\Users\artus\.gemini\antigravity\scratch\DesignViewer'
```

### Full Test & Release Build Command
```powershell
.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease bundleRelease --no-daemon
```

### Current Verified Baseline (Wave 4 — Physical Device Validation & Reliability)
- **JVM Unit Tests:** **111 / 111 passed (`0` failures, `0` errors, `0` skipped)** across **25** JUnit4 test suites (adding `Wave4ReliabilityTest.kt` for `.dae` Home classification, all 4 3D fixtures, density-scaled palm threshold, and locale file-size formatting).
- **Instrumented Android & Compose UI Tests (`DesignViewer_Tablet` API 35 emulator):** **13 / 13 passed (`0` failed, `0` skipped)** (`5` `AndroidRuntimeValidationTest` + `6` `ComposeUiJourneysTest` + `2` `Wave4AndroidReliabilityTest` covering multi-pointer stylus-at-index-1 palm rejection and multi-page `AiPdfRenderer` switching/recycling).
- **Static & Bridge Checks:** `MAIN_BANG_ASSERTIONS=0` across `app/src/main/java`; `python -m py_compile companion/vellum_bridge.py` exited `0`; live `vellum_bridge.py` HTTP test confirmed `200` `/api/health`, `401` missing/bad PIN, `200` authorized `/api/files` & `/api/download/plan.obj`, and `400` path-traversal rejection.
- **Signed Release Deliverables (`release_dist/`):**
  - `release_dist/Vellum-v1.0.0-release.apk` (`apksigner verify` exit `0`)
  - `release_dist/Vellum-v1.0.0-release.aab` (`jarsigner -verify` verified)
  - `release_dist/backups/` (preserved Wave 2 and Pre-Wave 3 release backups)
  - `release_dist/play_store_icon_512.png`
- **iPadOS CI Build (`Artush64/Vellum`):** GitHub Actions run `50714555550` (`Build Vellum iPadOS`, commit `e8ef92f3ce500a116fc75177ecbbe463ea2f7a56`) **SUCCESS** — uploaded unsigned `Vellum-iPadOS-IPA` (~`2.56 MB`, expires `21 March 2027`). Compilation and IPA packaging are verified; signing, installation, and physical iPad functionality are **not yet verified**.
- **Physical Tablet Verification (`R5GLB2DYTLJ` — Samsung Galaxy Tab S10+ `SM-X820`, Android 17 / API 37, `1752×2800`, `320 dpi`, `120 Hz`):**
  - Verified 10 sequential `ACTION_VIEW` `content://` format switches (`PDF -> AI -> PSD -> INDD -> IDML -> DAE -> OBJ -> STL -> GLB -> PDF -> Home/Resume`) with `CRASH_LEN=0`, `Activities: 1`, `AppContexts: 5`, peak PSS `269,318 KB`, and post-resume PSS `152,243 KB` (below `154,161 KB` baseline).
  - Baseline `gfxinfo`: `p50=5ms`, `p90=10ms`, `p99=61ms`, `Janky frames=3 (1.80%)`.
  - Updated Wave 4 Release APK installed in-place (`Success`, `PID=23186`, `CRASH=0`) and re-tested on `DAE` (`72,240 KB`), `PDF` (`120,651 KB`), and `PSD` (`140,027 KB`).
  - See `docs/LEARNING_LOG.md` for plain-English explanations of the Android concepts validated in Wave 4.

---

## 9. Key Engineering Guardrails & Roadmap

### Guardrails
1. **No `!!` assertions** in `app/src/main/java`.
2. **Bilingual parity:** Every new UI string must be added to `AppStrings` (EN + NL) and asserted non-blank in `StudioHardeningAndProTest.kt` and `Wave3ModularityTest.kt`.
3. **Dual-theme contrast:** Never stack `colors.soft` on `colors.soft`; always use `cardSurface`, `solid`, `accent`, or explicit contrast borders.
4. **String formatting safety:** Never chain `.format(...)` after string `+` concatenation or pass interpolated `%` text into `String.format(...)`.
5. **Pure-Kotlin unit testability:** Keep `model/` and `parser/` free of `android.*` and `org.json` so JVM unit tests run accurately, and keep UI test tags centralized in `DvTestTags.kt`.
6. **Keyboard shortcut isolation:** Keep `anyModalOpen` updated in `DesignViewerApp.kt` so text fields never trigger DeX canvas shortcuts.
7. **GL lifecycle safety:** Never animate `graphicsLayer` on the `GLSurfaceView` `AndroidView` itself, and keep `compiledDocRef` synchronized with VBO disposal.

### Roadmap & Next Opportunities
- **AI Project Assistant (Deferred):** Decide between an optional downloadable on-device Gemma model (MediaPipe, ~1–2 GB), BYOK Gemini API, or local LAN Ollama/LM Studio, then enable the pre-built `ProjectAssistantSheet` UI.
- **iOS Feature Parity:** Port remaining Android review/inspection tools (structured File Info, BIM 3D grouping, quantity register, review pins) to `iosApp/`.
- **Field & Client Review Upgrades:** Structured presentation viewpoints / review walkthrough sessions and expanded revision comparison tooling.
