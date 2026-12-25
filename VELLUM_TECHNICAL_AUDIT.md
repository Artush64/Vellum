# Vellum — Full Technical Project Audit & Next-Phase Roadmap

> **Repository:** `C:\Users\artus\.gemini\antigravity\scratch\DesignViewer`  
> **GitHub:** `https://github.com/Artush64/Vellum`  
> **Audited Commit:** `0e0a597` (`Document first successful iPadOS CI build`)  
> **Mode:** Read-only engineering audit (no source code, build configuration, workflow, or existing documentation modified)

---

## 1. Executive Summary

Vellum is **two products at very different maturity levels** inside one repository:

- **Android (`app/`):** An **advanced, offline-first tablet beta** (`90` main Kotlin files, `26` JVM test files, `3` Android instrumentation test files). It has genuine breadth across architectural/design formats (`.ai`, `.pdf`, `.psd`, `.indd`, `.idml`, `.svg`, `.tif`, `.dae`, `.obj`, `.stl`, `.glb`), an OpenGL ES 2.0 3D engine, S Pen tooling, GIS/measure/review workflows, signed Release APK/AAB deliverables, **111/111** passing JVM unit tests, **13/13** passing emulator instrumentation tests, and verified `ACTION_VIEW` stability across all 9 formats on a physical Samsung Galaxy Tab S10+ (`SM-X820`, Android 17 / API 37). Its primary weaknesses are **maintainability** (`DesignViewerViewModel.kt` is **3,495 lines**; 7 files exceed 1,250 lines), **global cleartext network configuration**, **`targetSdk=35` lagging behind Android 17 (API 37)**, and **incomplete hands-on physical UX verification** (S Pen feel, visual 3D inspection, Gallery export check, and live Archicad 30 + Tapir).
- **iPadOS (`iosApp/`):** An **early-stage SwiftUI MVP** (`9` Swift files, **2,235 lines total**). GitHub Actions run `50714555550` (`e8ef92f`) proves **Release compilation and unsigned IPA packaging** (`~2.56 MB`), **not** functional correctness. It has **0 automated tests**, **0 device/runtime verification**, **no AI/PSD layer support**, **no `.glb`/`.pln` 3D parity**, a **plaintext Bridge PIN stored in `UserDefaults`**, an **unsanitized `WKWebView` SVG HTML loader**, and a **screen-space `PKCanvasView` overlay in `PdfAiViewer.swift` that is not coordinate-locked to `PDFView` zoom/scroll**. Notably, `Model3DViewer.swift` uses **SceneKit + ModelIO** (not custom Metal shaders, contrary to phrasing in `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md`).

**Bottom line:** Android is ready for targeted hardening and ViewModel decomposition (not feature sprawl). iPadOS is a compiling shell that requires security fixes, real PDF/PencilKit coordinate anchoring, automated tests, and architectural parity decisions before spending time on physical iPad validation.

---

## 2. Actual Project Maturity

| Layer | Factual State |
| :--- | :--- |
| **Root Docs Inspected** | `AGENTS.md`, `DESIGNVIEWER_COMPLETE_BRIEF.md`, `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md`, `STORE_RELEASE_GUIDE.md`, `PENDING_TABLET_DEPLOYMENT.md`, `OVERNIGHT_LOG.md`, `docs/LEARNING_LOG.md`. (`PROJECT_CONSTITUTION.md` is **not present** in the repository.) |
| **Android Main Source** | `90` `.kt` files (`0` `!!` non-null assertions). |
| **Android Tests** | `26` `.kt` files in `app/src/test/java/` (`25` JUnit XML suites, `111` tests); `3` `.kt` files in `app/src/androidTest/java/` (`13` tests). |
| **iPadOS Source** | `9` `.swift` files (`2,235` total lines). |
| **iPadOS Tests** | `0` test files. |
| **Companion Bridge** | `companion/vellum_bridge.py` (`53,895 bytes`, passes `py_compile`; local HTTP auth & path-traversal tests passed in Wave 4). |
| **Untracked / Archive Hygiene** | `Vellum_Backup/` exists untracked in repo root (untouched by audit). `designviewer-ui.zip` (`130 KB`) and `.claude/`, `.gstack/` remain present in root (gitignored). |

**Key distinction — Facts vs Assumptions:**
- **Verified facts:** Line counts, file contents, `testDebugUnitTest` result (`111/111`), `MAIN_BANG=0`, `PY_COMPILE_EXIT=0`, previously recorded emulator (`13/13`), physical tablet (`R5GLB2DYTLJ`) `ACTION_VIEW` stability, and GitHub Actions run `50714555550` metadata.
- **Unverified assumptions:** Visual rendering correctness of all 3D models on the unlocked Tab S10+ screen, physical S Pen ergonomics, live Archicad 30 + Tapir streaming over real Wi-Fi, and **all** runtime behavior of `iosApp/` on iPadOS.

---

## 3. Android Feature Inventory

Legend: `VERIFIED` | `IMPLEMENTED, NOT FULLY VERIFIED` | `PARTIALLY IMPLEMENTED` | `PLANNED` | `NOT IMPLEMENTED`

| Feature Area | Status | Evidence & Notes |
| :--- | :--- | :--- |
| **Document importing & SAF (`ACTION_VIEW`, picker, relinking)** | `VERIFIED` (intent open) / `IMPLEMENTED, NOT FULLY VERIFIED` (interactive picker & relink) | `MainActivity.kt` persists pending SAF/photo-pin IDs across `onSaveInstanceState`. Sequential `ACTION_VIEW` `content://` opening verified for all 9 formats on `R5GLB2DYTLJ` (Android 17, `CRASH_LEN=0`). Interactive SAF picker & SHA-256 relinking UI still need manual tablet checks. |
| **PDF rendering, navigation & zoom** | `VERIFIED` | `AiPdfRenderer.kt`, `DiskRenderCache.kt`, `Wave4AndroidReliabilityTest.kt` (multi-page render/recycle), physical `R5GLB2DYTLJ` `PDF` open/reopen (`120.6 MB` PSS). |
| **Adobe Illustrator (`.ai`) & OCG layers** | `VERIFIED` (parser/emulator) / `IMPLEMENTED, NOT FULLY VERIFIED` (complex real-world `.ai` files) | `AiParser.kt` (`1,323` lines), `AiPdfLayerPatcher.kt`, `AiParserTest.kt`, `LayerReorderTest.kt`, physical `ACTION_VIEW` open (`CRASH_LEN=0`). |
| **Adobe Photoshop (`.psd`) & layer compositing** | `VERIFIED` (parser/compositor) / `IMPLEMENTED, NOT FULLY VERIFIED` (massive multi-GB PSDs) | `PsdParser.kt`, `DocumentModels.kt` (`PsdDocument`), `PsdParserTest.kt`, physical `ACTION_VIEW` re-test (`140.0 MB` PSS, `CRASH_LEN=0`). |
| **InDesign (`.indd`) preview & inspector** | `IMPLEMENTED, NOT FULLY VERIFIED` | `InddParser.kt`, `InddViewerPane.kt`, `InddParserTest.kt`, physical open (`171.2 MB` PSS). Relies on embedded XMP previews; files saved without *All Pages* previews show only 1–2 pages. |
| **InDesign Markup (`.idml`)** | `VERIFIED` (parser/emulator) / `IMPLEMENTED, NOT FULLY VERIFIED` (complex multi-spread layouts) | `IdmlParser.kt`, `IdmlViewerPane.kt`, `IdmlParserTest.kt`, physical open (`177.9 MB` PSS). |
| **SVG rendering** | `VERIFIED` (JVM + emulator) | `SvgParser.kt`, `SvgAndroidRenderer.kt`, `AndroidRuntimeValidationTest.kt`. |
| **TIFF decoding** | `VERIFIED` (JVM) / `IMPLEMENTED, NOT FULLY VERIFIED` (physical large geo-TIFFs) | `TiffParser.kt`, `ExtraFormatsTest.kt`, `Wave2PerformanceBenchmarkTest.kt`. |
| **3D viewing (`.dae`, `.obj`, `.stl`, `.glb`)** | `IMPLEMENTED, NOT FULLY VERIFIED` | `Model3DGlSurface.kt` (`930` lines), `Model3DViewerPane.kt` (`1,385` lines), `ColladaParser.kt` (`841` lines), `HomeFileCards.kt` `.dae` fix (`87f00fb`). Verified parsing (`Wave4ReliabilityTest`), `AndroidRuntimeValidationTest` (COLLADA 1.4.1/1.5.0), and physical `ACTION_VIEW` (`CRASH_LEN=0`, `0` OpenGL errors). Visual geometry, section clipping, and 3D Measure on the unlocked tablet screen remain pending. |
| **Archicad `.pln`/`.pla` native viewing** | `PARTIALLY IMPLEMENTED` (by format limitation) | Proprietary closed format; shows embedded previews + `.dae`/Vellum Bridge guidance. |
| **Archicad Live 3D / Vellum Bridge** | `IMPLEMENTED, NOT FULLY VERIFIED` | `companion/vellum_bridge.py` (`53.9 KB`), local HTTP test verified `200` `/api/health`, `401` missing/bad PIN, `200` `/api/files` & `/api/download`, and `400` traversal rejection. Live Archicad 30 + Tapir streaming is **unverified** (external dependency). |
| **S Pen interaction & palm rejection** | `IMPLEMENTED, NOT FULLY VERIFIED` | `PointerInputUtils.kt` multi-pointer fix verified on emulator (`Wave4AndroidReliabilityTest`), density scaling verified on JVM (`320 dpi` → `112 px`). Real physical S Pen stroke latency, barrel button, and palm-first feel remain pending manual check. |
| **Annotation, drawing, measure & review pins** | `VERIFIED` (unit/logic) / `IMPLEMENTED, NOT FULLY VERIFIED` (hands-on UX) | `AnnotationStore.kt`, `ScaleDetector.kt`, `ToolBottomBars.kt` (`1,318` lines), `ZoomableCanvas.kt` (`1,665` lines), `UndoRedoHistory.kt`. |
| **Document navigation & workspace** | `VERIFIED` (emulator Compose UI) | `HomeScreen.kt` (`1,251` lines), `FloatingLayersPanel.kt` (`1,461` lines), `DesignViewerApp.kt` (`1,340` lines), `ComposeUiJourneysTest.kt` (`6/6` including `StateRestorationTester`). |
| **Offline functionality** | `VERIFIED` | Core parsers, renderers, storage, and exports operate with zero network dependency. |
| **Memory & performance** | `VERIFIED` (baseline switch test) | Physical `R5GLB2DYTLJ` 10-format switch + Home/Resume: baseline `154 MB` → peak `269 MB` (`.ai`) → post-resume `152 MB`, `Activities=1`, `AppContexts=5`, `gfxinfo` `p50=5ms` (`1.80%` jank). Large real-world CAD sheets (>100 MB) not yet benchmarked physically. |
| **Security & data integrity** | `PARTIALLY IMPLEMENTED` | Strong points: `0` `!!`, `SafeXml` XXE rejection, `SecureSecretStore` (Android Keystore), `BackupManager` excludes secrets, Bridge PIN + CSRF + traversal protection. **Weakness:** `network_security_config.xml` sets global `<base-config cleartextTrafficPermitted="true" />` rather than restricting cleartext to RFC1918 LAN IPs or user-configured Bridge hosts. |
| **Error handling & recovery** | `IMPLEMENTED, NOT FULLY VERIFIED` | Centralized error dialog (`DialogProperties(usePlatformDefaultWidth = false)`), hierarchical `BackHandler`, `UndoRedoHistory`, `DocumentSaveCoordinator`. |
| **AI Project Assistant** | `PLANNED` (backend built, UI hidden) | Hidden behind a "Coming soon" row in `SettingsDialog.kt`; `ProjectAssistantEngine.kt` / `ProjectAiCloudClient.kt` / `ProjectAssistantSheet.kt` exist but are intentionally deferred. |

---

## 4. iPadOS Feature Inventory

| Feature Area | Status | Evidence & Notes |
| :--- | :--- | :--- |
| **SwiftUI application structure** | `IMPLEMENTED, NOT FULLY VERIFIED` | `VellumApp.swift` (`13` lines), `HomeView.swift` (`373` lines), `Theme.swift` (`98` lines). Uses iOS-compatible `List` sidebar (`6185efb`). Zero runtime testing on iPad or Simulator. |
| **Document importing & viewing** | `IMPLEMENTED, NOT FULLY VERIFIED` | `OfflineLibraryStore` (`Models.swift:111-247`) copies files into `Documents/VellumOffline` with security-scoped access. Contains a force unwrap (`fm.urls(for: .documentDirectory, in: .userDomainMask).first!`, line 130) and overwrites same-named files silently without conflict handling. |
| **PDF & AI viewing** | `PARTIALLY IMPLEMENTED` | `PdfAiViewer.swift` (`255` lines) renders both `.pdf` and `.ai` via `PDFKit` (`PDFView`). **No** AI OCG layer extraction, **no** layer visibility/reordering, **no** search/outline, **no** PDF save/export of markups. |
| **PSD viewing** | `PARTIALLY IMPLEMENTED` | `DocumentInspectors.swift:67` calls `UIImage(data: data)`. Shows merged preview only (if iOS ImageIO supports it); **no** layer parsing, **no** toggling, **no** opacity. |
| **SVG viewing** | `PARTIALLY IMPLEMENTED` (security risk) | `DocumentInspectors.swift:60-65, 73-84` interpolates raw SVG file text directly into an HTML string and loads it in `WKWebView` with default JavaScript enabled and no CSP/sanitization. |
| **INDD viewing** | `PARTIALLY IMPLEMENTED` | `DocumentInspectors.swift:228-268` extracts `<xmpGImg:image>` Base64 thumbnails via regex (max 40). No swatches/fonts/links inspector (unlike Android). |
| **IDML viewing** | `PARTIALLY IMPLEMENTED` | `DocumentInspectors.swift:286-359` parses raw ZIP local headers and `<Content>` tags via regex using `COMPRESSION_ZLIB` with a fixed `max(262_144, compressed.count * 16)` cap (truncated if a story XML expands >16×; no Central Directory parsing, no spread structure). `nonisolated` fixes Xcode 16 warning (`6185efb`). |
| **TIFF viewing** | `IMPLEMENTED, NOT FULLY VERIFIED` | Relies entirely on `UIImage(data:)` in `RasterOrSvgViewer`. Unverified for multi-page or LZW/Deflate architectural TIFFs. |
| **3D functionality** | `PARTIALLY IMPLEMENTED` | `Model3DViewer.swift` (`436` lines) uses **SceneKit + ModelIO** (`SCNScene(url:)` for `.dae`/`.usdz`, `MDLAsset` for others), **not** custom Metal rendering as implied by documentation. Has orbit presets, shaded/clay/wireframe, ortho/persp, grid, and simple part toggles. **Missing:** `.glb` reliable loading (ModelIO does not natively parse glTF/GLB), section plane, 3D measure, BIM grouping, viewpoints, and `.pln`/`.pla` previews. |
| **PencilKit & Apple Pencil** | `PARTIALLY IMPLEMENTED` | `PdfAiViewer.swift:129-186` places `PKCanvasView` as a **sibling overlay above `PDFView`**, **not** attached to each `PDFPage` coordinate space — drawings will **drift relative to the PDF** whenever the user zooms or scrolls continuously. `ZoomableImageWithPencil` (`DocumentInspectors.swift:86-135`) does **not** persist `PKDrawing` to disk at all (lost on close). |
| **Offline functionality** | `IMPLEMENTED, NOT FULLY VERIFIED` | Local `Documents/VellumOffline` storage + `library_index.json`. |
| **Vellum Bridge client** | `IMPLEMENTED, NOT FULLY VERIFIED` | `BridgeClient.swift` (`225` lines) + `BridgeSyncSheet.swift` (`228` lines) mirror UDP discovery and REST API. **Security issue:** `savedBridgePin` is stored in plaintext inside `UserDefaults` (`Models.swift:214-223`), unlike Android's Keystore-backed `SecureSecretStore`. Also `Info.plist` sets `NSAllowsLocalNetworking = true`. |
| **Automated tests (iPadOS)** | `NOT IMPLEMENTED` | `0` XCTest / XCUITest files in `iosApp/`. |
| **Build & CI infrastructure** | `VERIFIED` (compile & package only) | GitHub Actions `Build Vellum iPadOS` run **`50714555550`** (commit `e8ef92f3ce500a116fc75177ecbbe463ea2f7a56`) **SUCCESS** — uploaded unsigned `Vellum-iPadOS-IPA` (`~2.56 MB`, expires `21 March 2027`). Signing, installation, and real-device functionality are **NOT verified**. |

---

## 5. Technical Architecture Assessment

### Android — Largest Files (Maintenance Concentration)
| Lines | File | Concern |
| ---: | :--- | :--- |
| `3,495` | `app/src/main/java/com/designviewer/app/ui/DesignViewerViewModel.kt` | **God ViewModel:** Holds document loading, AI/PSD layer patching, annotations, measure, GIS, review pins, comparison, Bridge sync, presets, version history, and backup orchestration in one class. Wave 3 extracted `UndoRedoHistory`, `CanvasDomainOps`, `DocumentSaveCoordinator`, and `DocumentExportCoordinator`, which helped, but the file remains hard to review and change safely. |
| `1,708` | `app/src/main/java/com/designviewer/app/ui/i18n/AppStrings.kt` | Single file containing full EN/NL schemas and values. Manageable, though splitting per language would reduce merge noise. |
| `1,665` | `app/src/main/java/com/designviewer/app/ui/components/ZoomableCanvas.kt` | Combines gesture physics, high-res tiles, annotations, measure loupe, review pins, GIS overlay, and revision compare rendering. |
| `1,461` | `app/src/main/java/com/designviewer/app/ui/layers/FloatingLayersPanel.kt` | Combines tree model flattening, drag-and-drop gestures, preset dialogs, and row composables. |
| `1,385` | `app/src/main/java/com/designviewer/app/ui/viewers/Model3DViewerPane.kt` | Combines 3D viewport HUD, ViewCube, section controls, measure HUD, and BIM elements panel. |
| `1,340` | `app/src/main/java/com/designviewer/app/ui/DesignViewerApp.kt` | Top-level scaffold, shortcuts, 13+ modal flags, and viewer switching. |
| `1,323` | `app/src/main/java/com/designviewer/app/parser/AiParser.kt` | Pure-Kotlin PDF/OCG stream scanner; high test value, moderate complexity. |
| `1,318` | `app/src/main/java/com/designviewer/app/ui/canvas/ToolBottomBars.kt` | Sketch, Measure, Eyedropper, Compare, and Review Pin bars in one file. |

### Key Technical Findings
- **Security:**
  - Android `app/src/main/res/xml/network_security_config.xml` sets global `<base-config cleartextTrafficPermitted="true" />` with a short HTTPS-only allowlist (`googleapis.com`, `openai.com`, `anthropic.com`, `openrouter.ai`, `github.com`). Any *other* arbitrary HTTPS/HTTP endpoint (e.g., custom Ollama or mistaken `http://` URL) can transmit cleartext.
  - iPadOS `Models.swift:214-223` stores `savedBridgePin` in plaintext `UserDefaults` instead of **Keychain**.
  - iPadOS `DocumentInspectors.swift:60-84` loads raw SVG XML directly into `WKWebView` with default JavaScript enabled and no CSP/sanitization (script execution risk on untrusted SVGs).
- **Platform Currency:**
  - Android builds with `minSdk=26`, `targetSdk=35`, while the physical test tablet (`SM-X820`) already runs **Android 17 (API 37)**. Google Play requirements and Android 16/17 edge-to-edge/predictive-back behaviors should be audited before targeting Play Store submission.
- **Reproducibility & CI:**
  - iPadOS CI (`ios-build.yml`) now succeeds using the runner's preinstalled Xcode, but there is **no Android CI workflow** (`.github/workflows/` only has `ios-build.yml`).
- **Documentation Drift:**
  - `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md` describes `iosApp/` as using "Metal (`Model3DViewer.swift`)" — in reality it uses **SceneKit + ModelIO** (which runs on Metal under the hood, but has no custom Metal shader/section-plane pipeline).

---

## 6. Cross-Platform Comparison (Android vs iPadOS)

| Capability | Android (`app/`) | iPadOS (`iosApp/`) | Assessment |
| :--- | :--- | :--- | :--- |
| **Offline library & pinning** | Full gallery, search, sort, format filter, grid/list, thumbnails, projects/ZIP | Basic grid, search, format filter, pin/delete, no thumbnails, no projects | Android far ahead |
| **PDF / AI** | `PdfRenderer` + OCG layer tree/patching + HD tiles + save/export | `PDFKit` basic viewing only (no AI layers, no export) | Major gap on iPadOS |
| **PSD** | Full layer records, groups, compositor, 3-state eye, opacity | `UIImage(data:)` merged preview only | Major gap on iPadOS |
| **INDD** | Multi-page previews + Overview/Swatches/Fonts/Links tabs | XMP Base64 preview thumbnails (max 40) | Gap on iPadOS |
| **IDML** | In-memory ZIP/XML spread & story extraction | Custom local-header ZIP scanner + regex | Fragile on iPadOS |
| **SVG / TIFF** | Pure-Kotlin parsers + native render | `WKWebView` (SVG, unsanitized) / `UIImage` (TIFF) | Security gap on iPadOS |
| **3D Models** | GLES 2.0 VBOs, `.dae`/`.obj`/`.stl`/`.glb`, BIM grouping, section plane, 3D measure, viewpoints | SceneKit/ModelIO (`.dae`/`.obj`/`.stl`/`.usdz`; `.glb` unsupported), basic part toggles | Major gap on iPadOS |
| **Stylus Markup** | Coordinate-locked S Pen, palm rejection, shapes, eraser, persisted | `PKCanvasView` sibling overlay (drifts on PDF zoom/scroll); image markups not persisted | Functional bug on iPadOS |
| **Measure / GIS / Review Pins / Compare** | Implemented & unit-tested | Not implemented | Android-only |
| **Batch Export / Version History / Backup** | Implemented & unit-tested | Not implemented | Android-only |
| **Bridge Secret Storage** | Android Keystore (`SecureSecretStore`) | Plaintext `UserDefaults` | Security gap on iPadOS |
| **Automated Tests** | 111 JVM + 13 Android instrumentation | 0 | Critical gap on iPadOS |
| **CI Build** | No GitHub Actions workflow | `Build Vellum iPadOS` (`50714555550`, SUCCESS) | iPadOS-only CI |

**Justified OS differences:** Using `PdfRenderer` + GLES 2.0 + `MotionEvent` on Android vs `PDFKit` + `SceneKit`/`Metal` + `PencilKit` on iPadOS is the right architectural call.  
**Risky divergences:** Divergent secret storage, unsanitized `WKWebView` SVG, missing `.glb` support on iPadOS, and unshared format/test fixtures.

---

## 7. Test & Build Results

| Check | Exact Command / Source | Result |
| :--- | :--- | :--- |
| **Android JVM Unit Tests (Live)** | `.\gradlew.bat testDebugUnitTest --no-daemon` | `BUILD SUCCESSFUL in 1m 24s` — **`XML_SUITES=25 TESTS=111 FAIL=0 ERR=0 SKIP=0`** (all 22 tasks `UP-TO-DATE` from Wave 4 commit `87f00fb`). |
| **Static Null-Safety Check (Live)** | `Select-String -Path app/src/main/java/**/*.kt -Pattern "!!"` | `MAIN_BANG=0`. |
| **Bridge Python Syntax (Live)** | `python.exe -m py_compile companion\vellum_bridge.py` | `PY_COMPILE_EXIT=0`. |
| **Android Emulator Tests (Recorded Wave 4)** | `connectedDebugAndroidTest` on `DesignViewer_Tablet` (API 35) | `TEST-DesignViewer_Tablet(AVD) - 15-_app-.xml`: **`tests=13 failures=0 errors=0 skipped=0`** (5 `AndroidRuntimeValidationTest` + 6 `ComposeUiJourneysTest` + 2 `Wave4AndroidReliabilityTest`). |
| **Physical Tablet (Recorded Wave 4)** | `R5GLB2DYTLJ` (`SM-X820`, Android 17 / API 37) | All 9 `ACTION_VIEW` formats + Home/Resume: `CRASH=0`, `Activities=1`, peak `269 MB` → resume `152 MB`, `gfxinfo` `p50=5ms`. Wave 4 Release APK re-test (`PID=23186`): `DAE` `72 MB`, `PDF` `121 MB`, `PSD` `140 MB`, `CRASH=0`. |
| **iPadOS CI Build (Recorded)** | GitHub Actions `Build Vellum iPadOS` run `50714555550` (`e8ef92f`) | **SUCCESS** — uploaded unsigned `Vellum-iPadOS-IPA` (~`2.56 MB`, expires `21 March 2027`). |
| **Not Runnable Here (Windows Host)** | `xcodebuild`, XCTest/XCUITest, iPad signing/install, physical S Pen feel, live Archicad 30 + Tapir | Requires macOS/Xcode, physical iPad, human hands-on S Pen, or Archicad 30 installation. |

---

## 8. Top 10 Risks (Risk Register)

| # | Risk | Severity | Prob. | Consequences | Evidence | Mitigation |
| ---: | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | **iPadOS `PdfAiViewer` PencilKit overlay drifts on zoom/scroll** | **High** | High | Markup strokes float in wrong positions relative to architectural drawings. | `iosApp/Vellum/PdfAiViewer.swift:129-186` (`PKCanvasView` is a sibling of `PDFView`, not page-attached). | Use `PDFPageOverlayViewProvider` (iOS 16+) or per-page `PDFAnnotation` / anchored zoom container. |
| 2 | **iPadOS SVG `WKWebView` XSS / script execution** | **High** | Medium | Untrusted `.svg` files with `<script>` or event handlers can execute JS in app WebView. | `iosApp/Vellum/DocumentInspectors.swift:60-84` (raw string interpolation, no CSP, JS enabled). | Disable `allowsContentJavaScript`, add strict CSP header, or render via native SVG/CGContext. |
| 3 | **iPadOS stores Bridge PIN in plaintext `UserDefaults`** | **High** | High | Device backups or local inspection expose the pairing PIN. | `iosApp/Vellum/Models.swift:214-223` (`savedBridgePin` in `UserDefaults.standard`). | Move PIN storage to iOS Keychain (`kSecAttrAccessibleWhenUnlockedThisDeviceOnly`). |
| 4 | **`DesignViewerViewModel.kt` God-object complexity (3,495 lines)** | **High** | High | High regression risk and slow feature velocity for any Android change. | `app/src/main/java/com/designviewer/app/ui/DesignViewerViewModel.kt` (`3,495` lines). | Incrementally extract cohesive feature controllers (3D, Layers, Review/GIS, Bridge). |
| 5 | **Android global `cleartextTrafficPermitted="true"`** | **Medium** | Medium | Unintended HTTP requests outside the 5 allowlisted domains transmit unencrypted data. | `app/src/main/res/xml/network_security_config.xml:4`. | Restrict cleartext strictly to private LAN/Bridge flows or document explicit HTTP opt-in warnings. |
| 6 | **Zero automated tests on iPadOS (`0` XCTest)** | **High** | High | Silent regressions in ZIP/IDML parsing, INDD extraction, Bridge networking, and `OfflineLibraryStore`. | `iosApp/` contains 0 `*Test*` files; `ios-build.yml` only builds. | Add an XCTest target in `iosApp/project.yml` and run `xcodebuild test` in CI. |
| 7 | **No Android CI workflow in GitHub Actions** | **Medium** | Medium | Pushes to GitHub can break Android build/tests without automated gating. | `.github/workflows/` contains only `ios-build.yml`. | Add `.github/workflows/android-ci.yml` running `testDebugUnitTest` + `assembleDebug`. |
| 8 | **Unverified physical S Pen, visual 3D, Gallery export & Archicad 30** | **Medium** | High | Real-world UX bugs (wrong orientation, poor palm timing, Tapir schema mismatch) remain hidden. | `PENDING_TABLET_DEPLOYMENT.md`, `wave4_baseline_tablet.png` captured while screen was `OFF`. | Complete the 4-item unlocked tablet checklist and live Archicad 30 + Tapir test. |
| 9 | **iPadOS format & parser gaps (`.glb`, PSD layers, AI layers, IDML ZIP cap)** | **Medium** | High | Opening the same project from Bridge on iPad shows missing geometry or truncated IDML text. | `Model3DViewer.swift:161-168`, `DocumentInspectors.swift:67, 350`. | Document clear iPadOS MVP limits now; add proper ZIP Central Directory parsing and GLB loader later. |
| 10 | **iPadOS `OfflineLibraryStore` force-unwrap & silent overwrite** | **Low** | Medium | Re-importing a file with the same name silently replaces the old copy; line 130 uses `first!`. | `iosApp/Vellum/Models.swift:130, 159-162`. | Replace `first!` with safe fallback and add duplicate-name handling / collision suffix. |

---

## 9. Recommended Next Development Phase — **Wave 5: Cross-Platform Hardening & iPadOS Core Reliability**

Keep physical iPad testing deferred until iPadOS fixes these core correctness and security defects.

- **Objective:** Close the highest-severity security, correctness, and CI blind spots on **both** platforms without adding speculative features.
- **Why it matters:** Prevents shipping broken markup coordinates or insecure secret/SVG handling on iPadOS, adds automated Android CI protection, and reduces Android's largest maintenance bottleneck.
- **Exact Scope:**
  1. **iPadOS Security & Correctness:** Move `savedBridgePin` to Keychain; harden `SvgWebView` (disable JS + strict CSP); remove `first!` in `OfflineLibraryStore`; persist `PKDrawing` in `ZoomableImageWithPencil`; fix `PdfAiViewer` PencilKit page-anchored coordinate mapping (`PDFPageOverlayViewProvider` or equivalent).
  2. **iPadOS Test Target & CI:** Add a minimal XCTest target in `iosApp/project.yml` covering `DesignFormat.detect`, `OfflineLibraryStore`, `IdmlTextViewer` extraction, and `BridgeClient.normalizeBaseUrl`; keep `Build Vellum iPadOS` green.
  3. **Android CI Workflow:** Add `.github/workflows/android-ci.yml` running `testDebugUnitTest` and `assembleDebug`.
  4. **Android Security Tightening:** Audit `network_security_config.xml` and plan incremental `DesignViewerViewModel` splits.
- **Deliverables:** Hardened `iosApp/`, `iosApp` XCTest suite, `.github/workflows/android-ci.yml`, updated `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md` correcting the Metal/SceneKit wording.
- **Dependencies:** User approval to commit/push and confirm iPadOS parity priorities (Section 12).
- **Acceptance Criteria:** Android CI green (`111+` JVM tests); iPadOS CI green (build + XCTest + unsigned IPA); zero plaintext PIN in `UserDefaults`; JS disabled in `SvgWebView`; `PKDrawing` persists and stays locked to PDF zoom.
- **Testing Strategy:** JVM unit tests, XCTest on GitHub Actions `macos-15` simulator, Android `network_security_config` verification on `emulator-5554`.
- **Risks:** `PDFPageOverlayViewProvider` behavior needs careful API 16+ verification via GitHub Actions `macos-15` build & simulator tests.

---

## 10. Longer-Term Roadmap

1. **Wave 5 — Cross-Platform Hardening, Security & CI** (above).
2. **Wave 6 — Android Architecture Decomposition:** Split `DesignViewerViewModel.kt` (`3,495` lines) into focused state holders/controllers (Layers, 3D, Review/GIS, Bridge) and split `ZoomableCanvas.kt` / `Model3DViewerPane.kt` cleanly without changing user-facing behavior.
3. **Wave 7 — iPadOS Feature Parity (Core Architecture Workflows):** Real `.glb` loader, proper IDML ZIP Central Directory parser, INDD metadata tabs, basic AI/PSD layer support, 3D section plane & measure, then **first physical iPad test pass**.
4. **Wave 8 — Target SDK & Store Readiness:** Audit Android `targetSdk` upgrade (`35` → `36/37` as required by Play Store), complete hands-on Galaxy Tab S10+ S Pen & Archicad 30 checks, prepare store screenshots/privacy policies, and finalize App Store signing when ready.
5. **Wave 9 — Deferred Features:** AI Project Assistant (`ProjectAssistantSheet` activation after model/provider decision) and advanced client presentation walkthroughs.

---

## 11. Explicit List of Unfinished Work

- **Android:** Hands-on physical S Pen writing/barrel-button/palm-first check; visual unlocked inspection of `.dae`/`.obj`/`.stl`/`.glb`, Section Plane, and 3D Measure; Samsung Gallery export visual confirmation; live **Archicad 30 + Tapir** Wi-Fi pull test; `DesignViewerViewModel.kt` decomposition; `network_security_config.xml` tightening; Android GitHub Actions CI; `targetSdk` upgrade audit; AI Project Assistant UI (intentionally deferred).
- **iPadOS:** Keychain PIN storage; SVG `WKWebView` hardening; page-anchored PencilKit markup on PDF; `PKDrawing` persistence on images; `.glb` support; PSD/AI layers; proper IDML ZIP parsing; INDD inspector tabs; 3D section plane/measure/BIM grouping; automated XCTest suite; code signing, physical iPad install, and runtime verification.
- **Documentation:** Update `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md` line describing `Model3DViewer.swift` as "Metal" to accurately state **SceneKit + ModelIO** (powered by Metal).

---

## 12. Questions & Decisions Requiring Your Input

1. **iPadOS Strategic Scope:** Should iPadOS aim for **full feature parity** with Android (layers, section planes, 3D measure, GIS/review pins), or remain a **lighter companion viewer** (PDF/PencilKit, 3D orbit, Bridge sync)?
2. **Wave 5 Priority:** Should we prioritize **iPadOS security/PencilKit/XCTest hardening + Android CI** first (recommended), or start **Android `DesignViewerViewModel` decomposition** first?
3. **Android Cleartext Policy:** Confirm whether Vellum Bridge will always remain plain `http://` on local Wi-Fi (so we scope cleartext tightly or warn on non-LAN hosts) vs adding optional self-signed TLS later.
4. **AI Project Assistant Direction:** When ready later, do you prefer **BYOK cloud API** (Gemini/OpenAI), **local LAN server** (Ollama/LM Studio), or a **downloadable on-device model**?
5. **Repository Hygiene:** May we keep `Vellum_Backup/` outside Git (or add it to `.gitignore`) and remove stale `designviewer-ui.zip` once you confirm it is archived?
