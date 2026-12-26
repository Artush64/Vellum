# Vellum — AI Coding Agent Guide

This file is the main reference for any AI agent or developer working in this repo. Read it in full before changing code.

---

## 1. What the product is

**Vellum** (Gradle project name `DesignViewer`, package/applicationId **`com.designviewer.app`**) is an offline-first design and architecture review app for large tablets. The main target device is the **Samsung Galaxy Tab S10+** (12.4", S Pen, mostly landscape; portrait and split-screen must also work).

It opens and reviews:

| Format | Extensions | How it is shown |
|---|---|---|
| Illustrator / PDF | `.ai`, `.pdf` | PDF stream rendered with `PdfRenderer`, multiple pages/artboards, OCG layer toggling and reordering through PDF patching |
| Photoshop | `.psd` | Header, merged composite, layer records, own compositor (visible/dimmed/opacity/order) |
| InDesign | `.indd` | Embedded XMP metadata + JPEG page previews, inspector (fonts, swatches, links) |
| IDML | `.idml` | In-memory ZIP: spreads, pages, stories, copyable text frames |
| SVG | `.svg` | Android renderer |
| TIFF | `.tif`, `.tiff` | Own TIFF decoder |
| JPEG / JPG | `.jpg`, `.jpeg` | Streaming decode, EXIF orientation, tile-based high-res (Phase 2B) |
| 3D / Archicad | `.obj`, `.stl`, `.glb`, `.dae`, `.pln`/`.pla` (preview only) | OpenGL ES 2.0 viewer: orbit, section plane, 3D measure, BIM category grouping |

Main features: S Pen sketching (pen, highlighter, line, arrow, eraser, undo/redo), calibrated 2D measuring (line/path/area/count, automatic scale-bar detection), color picker, A/B and revision compare (split/overlay/blink/diff), review pins, quantity register (CSV/PDF/GeoJSON), GIS overlay, layer presets, layer undo/redo, solo mode, drag-and-drop layer reordering, presentation mode, export (PNG/JPG/PDF, share), batch export, version history snapshots, workspace profiles, `.zip` backup/restore, project workspaces, structured **File Info** inspector, and a desktop **Vellum Bridge** for live Archicad 3D streaming.

**AI Project Assistant:** the backend exists, but the UI is deliberately **deferred**. It shows as "Coming soon / Binnenkort" in Settings. Do **not** turn the canvas AI button back on unless the user asks for it.

---

## 2. Hard rules (never break these)

1. **Offline-first.** Parsing, rendering and every core feature must work without network access. Network is only allowed for the optional Vellum Bridge (LAN) and the deferred optional cloud AI.
2. **Do not change the `applicationId` (`com.designviewer.app`)** or the signing key.
3. **Every user-visible string goes into both languages.** Add it to `AppStrings` / `UiPolishStrings` in **English and Dutch** (`ui/i18n/AppStrings.kt`). The default UI language is **Dutch**. Never hardcode UI text in composables. Add new keys to the EN/NL non-blank parity test in `StudioHardeningAndProTest.kt`.
4. **Support both themes.** Every UI change must look right in **Donkere Studio (Dark)** and **Lichte Studio (Light)**. Use `LocalDvColors.current` tokens and never hardcode hex colors in screens. Don't stack `colors.soft` on `colors.soft` (it makes controls invisible). Controls need a contrast border or a `solid`/`cardSurface` background.
5. **No `!!` non-null assertions** anywhere in `app/src/main/java` (the current count is 0; keep it there).
6. **Leave parsers, the render cache and layer patching alone** (`AiParser`, `AiPdfLayerPatcher`, `PsdParser`, `InddParser`, `IdmlParser`, `SvgParser`, `TiffParser`, `ColladaParser`, `Model3DParser`, `DiskRenderCache`) unless the task explicitly needs it. If you do touch one, add or extend tests.
7. **Never take screenshots on the user's tablet** (`adb screencap` and similar are forbidden). Verify through build, tests, install, cold launch, `pidof`, and the crash logcat.
8. **Touch targets must be at least 44–48 dp.** S Pen hover and palm rejection must keep working. Animations must never slow down canvas zoom/pan or drawing (120 Hz).
9. Keep text **generic and suitable for publishing** (Play Store / App Store). Don't put personal or user-specific wording in the UI.
10. The user communicates in **Dutch** (sometimes English) and sometimes by voice. Keep answers short and plain.

---

## 3. Tech stack and build

- Kotlin **2.0.21**, AGP **8.7.2**, Gradle **8.10.2**, JDK **17**
- `compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`
- Jetpack Compose (BOM `2024.11.00`), Material 3, material-icons-extended, coroutines 1.9
- No DI framework, no Room, and no network library (plain `HttpURLConnection` + `org.json`)
- Release: R8 minify + resource shrinking, signed with `keystore/vellum-release.jks` (configured through `keystore.properties` or the `VELLUM_*` env vars). **Never print or commit keystore secrets in docs or code.**

### Environment (Windows, PowerShell 5.1)

```powershell
$env:JAVA_HOME = "$env:LOCALAPPDATA\Programs\jdk-17"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
Set-Location 'C:\Users\artus\.gemini\antigravity\scratch\Vellum'
.\gradlew.bat testDebugUnitTest assembleDebug assembleRelease bundleRelease --no-daemon
```

- Use `;`, not `&&`/`||` (PowerShell 5.1).
- A full build takes about 3–5 minutes. Run it in the background.
- `apksigner.bat` / `jarsigner.exe` need `JAVA_HOME` set.

### Mandatory verification after every change

1. `testDebugUnitTest`: all tests green (currently **184 tests / 31 suites**, 0 failures).
2. `assembleDebug` + `assembleRelease` + `bundleRelease`: `BUILD SUCCESSFUL` (this includes lintVital + R8).
3. `!!` scan: `Select-String -Path app\src\main\java\**\*.kt -Pattern '!!' -SimpleMatch` returns 0 matches.
4. Copy the release artifacts:
   - `app/build/outputs/apk/release/app-release.apk` → `release_dist/Vellum-v1.0.0-release.apk`
   - `app/build/outputs/bundle/release/app-release.aab` → `release_dist/Vellum-v1.0.0-playstore.aab`
5. Verify signatures: `apksigner verify --print-certs` (exit 0) and `jarsigner -verify` (exit 0). The jarsigner warnings about the self-signed cert and JarInputStream are expected.
6. Deploy to the tablet (if connected, serial **`R5GLB2DYTLJ`**):
   ```powershell
   $adb = "$env:ANDROID_HOME\platform-tools\adb.exe"
   & $adb -s R5GLB2DYTLJ install -r app\build\outputs\apk\debug\app-debug.apk
   & $adb -s R5GLB2DYTLJ push release_dist\Vellum-v1.0.0-release.apk /sdcard/Download/Vellum-v1.0.0-release.apk
   & $adb -s R5GLB2DYTLJ logcat -c
   & $adb -s R5GLB2DYTLJ shell am force-stop com.designviewer.app
   & $adb -s R5GLB2DYTLJ shell am start -n com.designviewer.app/.MainActivity
   & $adb -s R5GLB2DYTLJ shell pidof com.designviewer.app      # must be non-empty
   & $adb -s R5GLB2DYTLJ logcat -d -b crash                     # must be empty
   ```
7. Fix every compile, lint or test failure yourself before you report back.

### Common pitfalls (from real past failures)

- **`String.format` on a concatenated string:** `"a %.1f\n" + "b %.2f".format(x, y)` only formats the **last** literal, which leads to `MissingFormatArgumentException`. Use one `String.format(Locale.US, ...)` per line, or helpers like `fmtInt()` / `fmtF()`.
- `DesignFormat` has `extension`, `displayName` and `description`. It has **no** `badge` or `label`.
- `GeoCrs` has `epsg` and `label`. It has **no** `code`.
- Watch out for duplicate `val colors = LocalDvColors.current` lines and duplicate private top-level functions after edits.
- Kotlin warns "Condition is always true" when you redundantly null-check smart-cast `state.document`.
- `testOptions.unitTests.isReturnDefaultValues = true`: Android framework calls return defaults in JVM tests. Keep testable logic in **pure Kotlin** (`model/`, `parser/`). That means no `android.*` and no `org.json` (`org.json` returns stubs on the JVM).

---

## 4. Repository layout

```
Vellum/
├── AGENTS.md                      ← this file
├── ANTIGRAVITY_SESSION_HANDOVER.md ← detailed session history
├── DESIGNVIEWER_COMPLETE_BRIEF.md ← full feature explanation (with screenshots)
├── AI_REVIEW_PROMPTS.md           ← review prompts for external AIs
├── STORE_RELEASE_GUIDE.md         ← Play Store / App Store release steps
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/AndroidManifest.xml   (ACTION_VIEW filters per MIME + extension, INTERNET, GLES2)
│       ├── main/res/                  (launcher icons, vellum_brand_mark, Inter + JetBrains Mono fonts,
│       │                               xml/network_security_config: cleartext for LAN bridge)
│       ├── main/java/com/designviewer/app/
│       │   ├── MainActivity.kt        (SAF launchers, intents, immersive mode, edge-to-edge)
│       │   ├── android/               (Android-dependent I/O & services)
│       │   ├── model/                 (pure Kotlin models + math, JVM-testable)
│       │   ├── parser/                (pure Kotlin file parsers, JVM-testable)
│       │   └── ui/                    (Compose UI + ViewModel)
│       └── test/java/com/designviewer/app/   (JUnit4 tests, TestSampleLoader)
├── test_samples/      (sample.psd/.ai/.indd/.idml, sample_sublayers.ai,
│                       sample_archicad_house.obj, sample_archicad_pavilion.dae)
├── scripts/           (generate_test_samples.py, Export_For_DesignViewer.jsx for InDesign)
├── companion/         (Vellum Bridge: vellum_bridge.py, Start_Vellum_Bridge.bat,
│                       build_windows_exe.bat, BRIDGE_SETUP.md)
├── iosApp/            (SwiftUI iPad port, XcodeGen project.yml)
├── .github/workflows/ios-build.yml   (iOS CI build)
├── keystore/          (release keystore — never expose)
├── release_dist/      (signed APK/AAB output)
└── docs/screenshots/
```

### `android/` (Android I/O)

| File | Role |
|---|---|
| `DocumentLoader` | SAF URI → detect format → call parser → `LoadedDesignDocument` |
| `AiPdfRenderer` | `PdfRenderer` wrapper, page bitmaps, high-res region tiles, `withBasePdfFile` |
| `DiskRenderCache` | Disk + LRU render cache (don't touch unnecessarily) |
| `BitmapConverter`, `SvgAndroidRenderer` | RawImage/SVG → Bitmap |
| `ThumbnailStore` | Home screen thumbnails (480×300) in the cache dir, linked to "Clear cache" |
| `AppPreferences` | SharedPreferences `designviewer_prefs`: settings, recents/pins, layer presets, calibration per file, custom profile |
| `AnnotationStore` | Persistent S Pen sketches per document/page |
| `ProjectDataStore` | `DocumentReviewBundle` per doc fingerprint (measurements, takeoffs, pins, viewpoints, bookmarks) |
| `DocumentIdentity` | Content fingerprint (docId) |
| `ProjectWorkspaceStore`, `ReviewPackageExporter` | Offline projects + `.zip` review packs |
| `ReviewReportExporter` | CSV / PDF / GeoJSON reports |
| `PngExporter` | Export to `Pictures/DesignViewer` (MediaStore on API 29+, legacy on 26–28), share |
| `DocumentSaver` | Save back to the original file (patched PDF) / "Save copy as" |
| `BatchExporter` | Batch PDF/PNG export (streaming, one bitmap at a time) |
| `VersionHistoryStore` | Snapshots (sketches + layer state) per fingerprint |
| `BackupManager` | Rolling local auto-backup + `.zip` export/restore |
| `VellumBridgeClient` | LAN client for the desktop bridge (scan, files, pull live 3D) |
| `ProjectAiCloudClient` | **Deferred** optional BYOK Gemini / OpenAI-compatible client |
| `JpegImageDecoder` | **Phase 2B**: EXIF + sampled decode + tile decode + session lifecycle |

### `model/` (pure Kotlin)

- `DesignFormat`: enum plus format detection by extension or magic bytes.
- `DocumentModels`: `PsdDocument` (with a parallel compositor), `AiDocument`/`AiLayer`/`AiOcpPatchInfo`, `InddDocument`, `IdmlDocument`, `SvgDocument`, `TiffDocument`, `JpegDocument`, and the sealed `LoadedDesignDocument` (`Psd`, `Ai`, `Indd`, `Idml`, `Svg`, `Tiff`, `Jpeg`, `Model3D`).
- `Model3DModels`: `MeshPart`, `Model3DDocument`, render/camera/projection/lighting enums, `Model3DCameraMath`.
- `Model3DGrouping`: BIM classification (`Arch3DCategory`: walls, slabs, roofs, windows/glass, doors, stairs, structure, site, objects), generic-name detection, color-finish naming, and **consolidation of more than 48 fragmented parts**.
- `Model3DRaycast`: picking + 3D measuring (`measureBetween`, vertex snap).
- `ToolModels`: tool modes, annotations, measure shapes/units, calibration, `AppSettings`, `WorkspaceProfile`, `AiAssistantProvider`, `ToolMath`.
- `ScaleDetector`: automatic scale bar and `1:N` detection.
- `ReviewModels`: pins, measurements, takeoffs, viewpoints, `DocumentReviewBundle`, `RevisionDiffMath`.
- `GeoReferenceMath`: CRS (WGS84 / RD New / Web Mercator), affine georeferencing.
- `LayerHierarchyOps`: nested layer reorder/move logic (shared by AI and PSD, and by the arrows and drag-and-drop).
- `ProjectIntelligence`: `ProjectIntelligenceBuilder.buildInspectorReport()` produces the **File Info** report (KPIs + sections) for every format, plus a compact LLM context prompt.
- `ProjectAssistantEngine`: offline rule-based assistant (deferred in the UI).
- `ImageTransformMath`: **Phase 2B** — 8 EXIF orientations, upright/user-rotated coordinate transforms, crop rect math.

### `parser/`

`AiParser`, `AiPdfLayerPatcher`, `PsdParser`, `InddParser`, `IdmlParser`, `SvgParser`, `TiffParser`, `Model3DParser` (OBJ/STL/GLB + dispatch), `ColladaParser` (DAE: library_images/newparam/sampler texture names, transparency, node hierarchy, consolidation), `GeoOverlayParser` (GeoJSON/GPKG), `ByteReader`, `RawImage`.

### `ui/`

- `DesignViewerViewModel.kt` (~3.5k lines): **single** `ViewerUiState` (`StateFlow`) plus every action. Includes layer undo/redo stacks, annotation stacks, solo snapshots, render jobs, persistence calls, assistant functions, and `buildProjectContextSnapshot()` / `buildFileInspectorReport()`.
- `DesignViewerApp.kt`: root composition. `AnimatedContent` switches between HomeScreen and the viewer pane per format. Hosts the floating chrome (FilePill, ActionPill, ToolRail, ZoomPill, tool bottom bar), all dialogs/sheets, keyboard shortcuts (`anyModalOpen` blocks shortcuts while modals or text input are open), the toast, and the loading overlay.
- `canvas/`: `FloatingTopChrome` (FilePill with the File Info button, ActionPill), `ToolRail`, `ToolBottomBars` (sketch/measure/pipette/compare/pins bars), `ZoomPillAndMenu`, `KeyboardShortcutHandler` (DeX shortcuts: 1–6 tools, Ctrl+Z, L, G, F, 0, arrows, V, Esc).
- `components/`: `DvPrimitives` (design system: `DvFloatingSurface`, `DvIconButton`, `DvTextButton`, `DvChip`, `DvSegmented`, `DvColorDot`, `DvSwitch`, `DvSlider`, `DvMenuContainer`, `DvFilenameText`, `DvAnimatedDialogSurface`, `DvToast`, `DvSearchField`), `ZoomableCanvas` (pan/zoom/S Pen input, palm rejection, overlays), `SettingsDialog`, `ExportDialog`, `BatchExportDialog`, `QuickGuideDialog`, `InteractiveWalkthroughDialog`, `BridgeSyncDialog`, `VersionHistorySheet`, `FileInspectorSheet`, `ProjectAssistantSheet` (deferred), `ProgramBadges`, `PointerInputUtils`.
- `viewers/`: `AiViewerPane`, `PsdViewerPane`, `InddViewerPane`, `IdmlViewerPane`, `SimpleImageViewerPane` (SVG/TIFF/JPEG), `Model3DViewerPane` + `Model3DGlSurface` (GLES2, VBOs, `RENDERMODE_WHEN_DIRTY`, clip-plane shader, ViewCube).
- `layers/FloatingLayersPanel.kt`: floating layer card (nested folders, drag-and-drop with insertion line + haptics, precision mode, solo, PSD opacity, presets, undo/redo, filters).
- `home/`: `HomeScreen`, `HomeSidebar`, `HomeFileCards`, `HomeProjectsView`.
- `review/`: `QuantityRegisterSheet`, `ReviewPinsSheet`, `PageNavigatorDialog`, `GisContextDialog`.
- `theme/Theme.kt`: `DvColors` (Dark/Light), `DvType` (Inter + JetBrains Mono), `DvShapes`, `DvElevation`, `DvSpacing`, `DvMotionTokens` (respects "Remove animations"), `formatBadgeColor()`.
- `i18n/AppStrings.kt`: `AppStrings` + `ProToolStrings` + `Model3DStrings` + `UiPolishStrings`, with `EnglishStrings` and `DutchStrings`. `LocalStrings` defaults to Dutch.

---

## 5. Architecture and conventions

- **One ViewModel, one immutable state object.** Change state with `_uiState.update { it.copy(...) }`. Run heavy work on `Dispatchers.IO` (I/O) or `Dispatchers.Default` (CPU), never on the main thread.
- **Opening/closing a document resets document-scoped state**: `openUri`/`closeDocument` clear history stacks, solo snapshots, assistant messages and so on. Do the same for any new document-scoped state.
- Composables receive state plus lambdas. Keep business logic in the ViewModel or in pure `model/` objects, not in the UI.
- **Layer operations** (AI and PSD, arrows and drag-and-drop) go through the same `LayerHierarchyOps` logic and push onto the undo stack (max 30).
- **3D:**
  - Visibility uses `model3dVisiblePartIds`. Solo uses `soloModel3dParts` / `clearModel3dSolo` with a `preSoloModel3dParts` snapshot. Groups toggle with `toggleModel3dPartGroup`.
  - Section axis labels are Plan/Front/Side (Grondplan/Voor/Zij).
  - Don't animate a `graphicsLayer` on the GL `AndroidView` itself; animate only the Compose HUD layers on top of it.
  - Be careful with `DisposableEffect` and VBO lifetimes. Past bug: VBOs were released while `compiledDocRef` was not reset, which caused a blank viewport.
- **Design system:** Stille Studio style. Floating glass surfaces, large free canvas (≥85%), rounded shapes (`DvShapes`), subtle 1 dp `hairlineBorder`. Use existing `Dv*` primitives instead of raw Material components.
- **Motion:** 150–300 ms with `motion.crispSpring()` / `enterTween()` / `exitTween()` / `fastTween()`. No bouncy effects.
- **Insets:**
  - Bottom bars use `WindowInsets.navigationBarsIgnoringVisibility.union(displayCutout)` plus a 28 dp margin (to stay clear of the Samsung taskbar peek).
  - The canvas is immersive (system bars are hidden and reappear on swipe).
- **Panels on the right** (Layers panel, assistant) must never overlap. Opening one closes the other.
- **Tool rail side:** `settings.toolRailOnRight` mirrors the tool rail and the panels (left-handed mode).
- **Tests:** JUnit4. `TestSampleLoader` loads `test_samples/`. Every new pure-Kotlin feature gets tests. String parity tests live in `StudioHardeningAndProTest`.

---

## 6. Vellum Bridge (optional desktop helper)

- `companion/vellum_bridge.py` (Python 3.11, stdlib-only HTTP server, default port **8765**). Start it with `Start_Vellum_Bridge.bat` or turn it into an exe with `build_windows_exe.bat`.
  ```powershell
  & "$env:LOCALAPPDATA\Programs\Python\Python311\python.exe" companion\vellum_bridge.py --port 8765 --no-browser
  ```
- Endpoints: `/api/health`, `/api/status`, `/api/config`, `/api/files`, `/api/download/<name>`, `/api/archicad/scan`, `/api/archicad/pull3d`, `/api/archicad/install-tapir`, `/api/indesign/optimize`.
- Wi-Fi auto-discovery, with an optional PIN. Sync folder: `Documents\VellumSync`.
- **Live 3D:** the bridge uses the free **Tapir** Archicad add-on (`Get3DGeometryOfElements`) to stream meshes grouped by element type. The tablet's **Import live 3D from Archicad** action (currently labeled "Pull Live 3D" in code until Stage N3) imports them, and they are then stored **offline** on the tablet. See `companion/BRIDGE_SETUP.md` for setup steps.
- Fallback without Tapir: in Archicad, File → Save As `.dae`/`.obj`, then save into the sync folder.
- InDesign: "Configure InDesign Previews" / `scripts/Export_For_DesignViewer.jsx` makes InDesign save previews for **all pages** (by default InDesign only embeds previews of the first pages).
- On the tablet, Bridge is **optional** (Settings toggle) and comes with an in-app setup guide (Quick Setup tab, Archicad tutorial cards).
- `.pln`/`.pla` are a closed format. They can only be shown via an embedded preview or a conversion through the Bridge.

---

## 7. Vellum for iPad (iPadOS / iOS)

- `iosApp/` is SwiftUI (`VellumApp`, `HomeView`, `PdfAiViewer` with PencilKit, `Model3DViewer`, `DocumentInspectors`, `BridgeClient`, `BridgeSyncSheet`, `Theme`, `Models`). The project is generated with **XcodeGen** (`project.yml`) and built through GitHub Actions (`.github/workflows/ios-build.yml`). Building on Windows is not possible.
- It is a reduced feature set compared to Android. Mirror any feature changes there only if the user asks for it.

---

## 8. Personas and workflow expectations

- The user is an architecture/urban design student. The app should work for them and for friends, and should be publishable.
- Way of working:
  - When the user starts with `/plan`, write a plan first and wait for approval.
  - With full autonomy ("ga je gang", i.e. "go ahead"), build, test and deploy yourself.
- When reporting back, give a short summary in plain words, with links to the changed files, the test count, the signature result and the tablet PID/crash status. **No screenshots.**

---

## 9. Current Status & Roadmap

### ✅ N3A Android Language Audit — **Complete**
- **483 English** and **483 Dutch** localization keys (verified parity)
- **AppStrings constructor duplication fixed** — removed 11 erroneously duplicated keys from `data class AppStrings`; delegation via `UiPolishStrings` preserved
- **Unit tests passed** (119 tests / 26 suites)
- **assembleDebug passed**
- **git diff --check passed**
- All P0/P1/P2 terminology changes implemented in Android

### ✅ PonyTail — **Installed & Active**
- **Version 4.8.4** — available globally in FCC (`~/.claude/skills/ponytail`) and Antigravity (`.agents/skills/ponytail`)
- **Modes:** `/ponytail lite|full|ultra` — behavioral/minimalism skill (not a context compressor)
- **Role:** governs *what you build* (smallest correct diff, YAGNI ladder), not *how context is managed*

### ✅ Context-mode — **Preserved & Functional**
- Hooks: `PreToolUse` (Bash/Grep/Read/Glob → graphify guard, RTK), `SessionStart` (cache heal, impeccable), `PostToolUse` (Edit/Write → impeccable), `Stop` (impeccable deep pass)
- Plugins: `context-mode@context-mode`, `claude-mem@thedotmack`, `superpowers@claude-plugins-official`, `code-simplifier@claude-plugins-official`, `codex@openai-codex`, `skill-creator@claude-plugins-official`, `claude-bughunter@elementalsouls`
- No conflicts with PonyTail (orthogonal layers: context-mode = observation compression; PonyTail = generation constraint)

### ✅ JPEG Integration — **Phases 2A–2D Complete**
- **Completed:** `ImageTransformMath.kt`, `JpegImageDecoder.kt`, `BatchExporter.cleanupTempFiles()`, `ProjectDataStore` fsync, `docId`-based calibration, magic-byte precedence over misleading extensions (preserving `.ai` + `%PDF`), uppercase multi-dot `.JPG`/`.JPEG` manifest rules, and full JVM test coverage in `JpegPhase2ATest.kt`.

### ✅ UI Motion System & Post-Motion Review — **Complete (`f41f77d`)**
- **Phases 0–6:** Single themed `VellumIntro`, `RevealOverlay` tap-origin propagation, Bending Photo Zoom (`Model3D` GL view excluded on open & close), Blurred Page Slide, `DvFastExitDialog` across studio modals, origin-aware menus, traveling `ToolRail` tooltip, magnetic `DvSlider` detents, `DvSwitch` toggle squash, `DvTextButton(isLoading)` button-to-progress, `VellumDotMatrixLoader`, skeleton pulse handoff, and gap-opening layer reorder.
- **Independent review:** 12/12 findings resolved (including `DvFastExitDialog` `canDismiss` fix, `HomeScreen` unmount when viewer settles opaque, `SectionTransition` `activeNav` scoping, and `DvSlider` range clamping).
- **Architecture splits:** `ZoomableCanvasOverlays.kt` (K-006), `EnglishStrings.kt` / `DutchStrings.kt` (K-005).
- **Verification:** **184/184 tests (31 suites)**, **0 `!!` matches**, signed APK (2.38 MB) & AAB (5.30 MB) verified (`apksigner` & `jarsigner` exit 0), cold launch PID verified on `R5GLB2DYTLJ` with 0 crashes.

### ✅ Documentation Layout
- Active root: `README.md`, `CHANGELOG.md`, `LICENSE`, `AGENTS.md`, `ARCHITECTURE.md`, `KNOWN_ISSUES.md`
- Active guides: `docs/ENGINEERING_DECISIONS.md`, `docs/STORE_RELEASE_GUIDE.md`
- Status logs: `docs/status/` (`EXECUTION_PROGRESS.md`, `VALIDATION_LOG.md`, `NEXT_SESSION_HANDOVER.md`)
- Historical audits & briefs: `docs/archive/`
- Social preview assets: `docs/assets/`

### 📋 Deferred Decisions
- **Export folder migration** — remains `Pictures/DesignViewer` (legacy); `MediaStore` on API 29+ deferred
- **iPadOS runtime verification** — `iosApp/` builds in CI; physical iPad test pending
- **Android remains first release target**

### 🗺️ Next Roadmap
1. **GitHub repo revamp & PR to `main`** (branch cleanup, issue/PR templates, CI badge)
2. **Hands-on S Pen & visual QA on Galaxy Tab S10+** (`R5GLB2DYTLJ`)
3. **Play Store / App Store release preparation** (`docs/STORE_RELEASE_GUIDE.md`)

---

## 10. Quick checklist before you finish

- [ ] EN + NL strings added and added to the parity test
- [ ] Checked in Dark and Light Studio (color tokens only)
- [ ] No `!!`, no hardcoded UI text, no network in core paths
- [ ] Parsers/cache untouched (or covered by tests)
- [ ] `testDebugUnitTest assembleDebug assembleRelease bundleRelease`: green
- [ ] `release_dist` updated, signatures verified
- [ ] Installed on `R5GLB2DYTLJ`, PID present, crash buffer empty, **no screenshots taken**