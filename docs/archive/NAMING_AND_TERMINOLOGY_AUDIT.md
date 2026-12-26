# Vellum — Complete Naming and Terminology Audit

> **Audit Scope:** Full read-only audit across Android (`app/`), iPadOS (`iosApp/`), Python desktop Bridge (`companion/`), Gradle/Xcode configuration, storage keys, GitHub Actions workflow, and project documentation.  
> **Repository Branch / HEAD:** `feature/jpeg-integration` at `fec1592357700ea32490ff1decf0e10c7cc66e30`  
> **Target Audience for Product Language:** Architecture students, architects, urban designers and planners, interior designers, and other professionals working with design documents and 3D models (no software engineering background required).  
> **Mode:** Audit and planning only — **no source code, strings, configs, README, or existing documentation modified.**

---

## 1. Executive Summary

Vellum is functionally strong for its audience, but its language reflects two eras of rapid engineering:

1. **Legacy product identity leaks (`DesignViewer`):** Although the user-facing app name is **Vellum**, legacy `DesignViewer` strings still appear in exported folder paths (`Pictures/DesignViewer`, `Documents/DesignViewer`), the PDF review report header (`"DesignViewer Review Report"`), internal Gradle project naming (`rootProject.name = "DesignViewer"`), and the Android package/application ID (`com.designviewer.app`).
2. **Inaccurate platform hierarchy:** Describing iPadOS as an *"iPadOS companion app"* implies it is a secondary accessory to Android. Both are editions of **Vellum**, with Android simply released first.
3. **Developer jargon in user-facing text and `README.md`:** Phrases like *"offline-first architecture"*, *"multi-threaded alpha compositor"*, *"incremental PDF patching"*, *"nested OCG layer tree"*, *"in-memory ZIP/XML extraction"*, *"high-resolution viewport tile rendering"*, *"adjacent-page prefetch"*, *"transactional Keychain storage"*, *"CSP-hardened SVG previewing"*, *"XXE rejection"*, *"CSRF protection"*, and *"path-traversal protection"* describe **how the code works**, not **what architects and students can do**.
4. **Inconsistent feature naming:** Core features use multiple labels across screens and platforms (e.g., *Desktop Sync* vs *Desktop Bridge* vs *Archicad & Desktop Bridge* vs *Live Sync* vs *Vellum Bridge*; *Video Walkthrough* vs *Interactive Vellum Walkthrough* vs *Watch Interactive Tour*; *Document info* vs *File Info* vs *Structured File Inspector*).

### Audit Totals (Verified Against Section 3 Inventory)

- **Total items audited:** **76**
- **By classification:**
  - **KEEP:** **23**
  - **SIMPLIFY:** **17**
  - **RENAME:** **13**
  - **EXPLAIN:** **6**
  - **INTERNAL ONLY:** **14**
  - **INVESTIGATE:** **3**
- **Change-priority breakdown (44 prioritized items; 32 `KEEP` / `INTERNAL ONLY` items marked `—`):**
  - **P0** (incorrect/misleading product identity): **4**
  - **P1** (important user-facing confusion): **18**
  - **P2** (inconsistent feature/doc naming): **12**
  - **P3** (internal naming improvements): **6**
  - **P4** (minor wording/style improvements): **4**

*(Internal-only and KEEP items that require no immediate change are marked `—` in the Priority column.)*

---

## 2. Current Product Identity and Positioning

| Dimension | Current State in Repo | Problem | Intended Positioning |
| :--- | :--- | :--- | :--- |
| **Product name** | `Vellum` in `strings.xml`, `Info.plist`, `README.md`; `DesignViewer` in `settings.gradle.kts`, `PngExporter.kt`, `ReviewReportExporter.kt`, `com.designviewer.app`, `designviewer_prefs` | Users see `DesignViewer` in exported PDFs and device folders (`Pictures/DesignViewer`, `Documents/DesignViewer`). | Always **Vellum** in every user-visible name, export folder, report header, and public doc. Keep internal IDs/keys stable unless migrated safely. |
| **Platform hierarchy** | `README.md` calls iPadOS `"Early-stage companion MVP"` and `"iPadOS companion app"`. | Implies iPadOS is a subordinate accessory to Android rather than another version of Vellum. | **Vellum for Android** (first release / most complete) and **Vellum for iPad** (in earlier development). |
| **Offline value** | `"Offline-first architecture"` / `"100% offline-first"` in `README.md`, `AGENTS.md`, and docs. | Software architecture jargon; architects want to know it works on a train or building site without Wi-Fi. | `"Works without an internet connection"` (or `"Your files stay on your device and work offline"`). |
| **Desktop helper** | Called `Vellum Bridge`, `Archicad & Desktop Bridge`, `Desktop Bridge`, `Desktop Sync`, and `Live Sync`. | Five names for one optional desktop helper confuse new users. | Standardize on **Vellum Bridge** as the product name, and **Connect to computer** / **Live 3D from Archicad** as actions. |
| **Architecture & design tone** | Good domain terms (`Artboards`, `Spread`, `Layers`, `Calibrate`, `Section`, `Swatches`, `Fonts`, `Links`) mixed with developer terms (`root`, `render cache`, `XMP metadata`, `2-Pt Georeference`). | Breaks immersion for design professionals. | Keep familiar studio/CAD terminology; hide implementation jargon behind plain language. |

---

## 3. Complete Naming Inventory by Category

### Category A — Product Identity and Branding (8 items)

| ID | Current Term | Location | Classification | Priority | Rationale |
| :--- | :--- | :--- | :--- | :--- | :--- |
| A-01 | `Vellum` | `app/src/main/res/values/strings.xml:3`, `iosApp/Vellum/Info.plist:8` | **KEEP** | — | Clean, memorable, distinctive product name. |
| A-02 | `iPadOS companion app` / `Early-stage companion MVP` | `README.md:18,46,111` | **RENAME** | **P0** | Misleading hierarchy; implies iPadOS is an accessory to Android. Use **Vellum for iPad (in early development)**. |
| A-03 | `DesignViewer Review Report` | `app/src/main/java/com/designviewer/app/android/ReviewReportExporter.kt:160` | **RENAME** | **P0** | Legacy product name visible inside exported PDF reports sent to clients/professors. |
| A-04 | `Pictures/DesignViewer` & `Documents/DesignViewer` | `app/src/main/java/com/designviewer/app/android/PngExporter.kt:211,228,287,308`, `ReviewReportExporter.kt:280,299,311` | **RENAME** | **P0** | Legacy folder name exposed in the tablet's Gallery/Files app. Plan migration carefully with `Documents/VellumExports`. |
| A-05 | `rootProject.name = "DesignViewer"` | `settings.gradle.kts:23` | **INTERNAL ONLY** | **P3** | Gradle project name only; harmless to users, safe to leave or update during future refactoring. |
| A-06 | `DesignViewer` (fallback filename) | `ReviewReportExporter.kt:311` | **RENAME** | **P0** | Legacy fallback export filename prefix. Should default to `"Vellum"`. |
| A-07 | `Offline-first` / `offline-first architecture` | `README.md:3,5,35`, `AGENTS.md:9,31` | **SIMPLIFY** | **P1** | Architectural buzzword; say **"Works without an internet connection"** for users. |
| A-08 | `Vellum Studio` / `Stille Studio` | `iosApp/project.yml:3` (`com.vellumstudio`), `AppStrings.kt:766` (`Studio Settings`), `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md:15` | **KEEP** | — | Cohesive design-studio tone for internal theme/settings naming. |

### Category B — User-Facing Terminology (16 items)

| ID | Current Term | Location | Classification | Priority | Rationale |
| :--- | :--- | :--- | :--- | :--- | :--- |
| B-01 | `Studio Settings` | `AppStrings.kt:766` (`Theme.swift:65` uses `Settings`) | **SIMPLIFY** | **P2** | Just `Settings` is shorter and consistent with Android/iPadOS conventions. |
| B-02 | `Archicad & Desktop Bridge` / `Desktop Bridge` / `Desktop Sync` / `Live Sync` | `AppStrings.kt:1074-1079`, `iosApp/Vellum/Theme.swift:64`, `HomeView.swift:64` | **RENAME** | **P1** | Conflicting labels for one feature. Standardize on **Vellum Bridge**. |
| B-03 | `Pull Live 3D` | `AppStrings.kt:1085`, `iosApp/Vellum/Theme.swift:73` | **SIMPLIFY** | **P1** | `"Pull"` is Git/developer phrasing. Prefer **Get 3D model from Archicad** or **Import live 3D**. |
| B-04 | `Video Walkthrough` | `AppStrings.kt:1147` (dialog title line 1144 is `Interactive Vellum Walkthrough`) | **RENAME** | **P1** | Misleading — it is an animated interactive guide, not a video file. Use **Interactive Guide**. |
| B-05 | `Watch Interactive Tour` | `AppStrings.kt:1146` | **RENAME** | **P2** | Consistent with B-04: use **Start Interactive Guide**. |
| B-06 | `Structured File Inspector` | `AppStrings.kt:1199` (button line 1198 is `File Info`) | **SIMPLIFY** | **P1** | Software UI jargon; use **File Info** or **Document Details**. |
| B-07 | `Copy Specs` | `AppStrings.kt:1200` | **SIMPLIFY** | **P4** | Informal abbreviation; prefer **Copy details**. |
| B-08 | `Top level (root)` | `AppStrings.kt:896` | **SIMPLIFY** | **P1** | `"(root)"` is Unix/developer jargon. Use **Top level**. |
| B-09 | `Render cache` | `AppStrings.kt:884` | **EXPLAIN** | **P1** | Architects may not know what a render cache is. Use **Temporary preview files** (or **Image cache** with a short hint). |
| B-10 | `S Pen palm rejection` | `AppStrings.kt:777` | **KEEP** | — | Widely understood tablet/stylus term, clearly explained by its subtitle (`Draw/measure only with S Pen; fingers pan & pinch`). |
| B-11 | `Canvas Backdrop` | `AppStrings.kt:771` (`railBackdrop = "Surface"`, line 849) | **RENAME** | **P2** | Two names for the same setting. Pick one (e.g. **Background** or **Canvas Background**). |
| B-12 | `Alignment grid & border ticks` | `AppStrings.kt:776` (`railGrid = "Grid"`, `gridLabel = "Grid"`) | **SIMPLIFY** | **P4** | Minor mismatch; keep **Grid** for the label and move border ticks to helper text. |
| B-13 | `2-Pt Georeference` | `AppStrings.kt:1046` (`statusMessage = "Georeference 2-Pt OK"`, `ViewModel:3057`) | **EXPLAIN** | **P1** | Highly technical GIS shorthand. Use **Match to map (2 points)** with a short explanation. |
| B-14 | `No GeoJSON / GeoPackage loaded` | `AppStrings.kt:1221` | **EXPLAIN** | **P2** | Format names are fine, but adding `"No map overlay loaded (GeoJSON / GeoPackage)"` helps non-GIS users. |
| B-15 | `Low memory: high-resolution JPEG zoom disabled` | `DesignViewerViewModel.kt:1141` | **SIMPLIFY** | **P1** | Hardcoded English-only status message (not in `AppStrings.kt`!). Localize and simplify: `"Low memory — sharp zoom paused for this image"`. |
| B-16 | `Open your first design file` subtitle omitting 3D | `AppStrings.kt:903` (`"Photoshop, Illustrator, PDF, InDesign, IDML, SVG, TIFF"`) | **RENAME** | **P2** | Out of date on Android (omits 3D formats `.dae`, `.obj`, `.stl`, `.glb` that iOS `Theme.swift:70` already mentions). |

### Category C — Feature Terminology (16 items)

| ID | Current Term | Location | Classification | Priority | Rationale |
| :--- | :--- | :--- | :--- | :--- | :--- |
| C-01 | `Layers` / `Layers & Artboards` | `AppStrings.kt:786-787` | **KEEP** | — | Standard architecture/Adobe terminology. |
| C-02 | `Solo` | `AppStrings.kt:797,963` | **KEEP** | — | Standard design/CAD term for isolating one layer; already explained in quick hints. |
| C-03 | `S Pen Sketch` | `AppStrings.kt:780` (`railSketch = "Sketch"`) | **KEEP** | — | Clear and natural; note if supporting generic styluses later, `"Sketch"` works universally. |
| C-04 | `Calibrate` / `Uncalibrated` / `Calibrated` | `AppStrings.kt:799,1004-1005` | **KEEP** | — | Standard architectural/surveying term for setting real-world scale. |
| C-05 | `Register` (button for quantity register) | `AppStrings.kt:1006` | **SIMPLIFY** | **P1** | Ambiguous in English ("register an account?"). Prefer **Measurements** or **Totals**. |
| C-06 | `Count` (takeoff count mode) | `AppStrings.kt:1032` | **KEEP** | — | Simple and clear for counting trees, benches, parking spaces, and lights. |
| C-07 | `Section` (`Plan` / `Front` / `Side`) | `AppStrings.kt:1009,1177-1179` | **KEEP** | — | Exact standard architectural terminology. |
| C-08 | `Shaded` / `Clay` / `Wire` | `AppStrings.kt:991-993` | **KEEP** | — | Standard 3D architectural visualization terms. |
| C-09 | `Persp` / `Ortho` | `AppStrings.kt:1167-1168` | **SIMPLIFY** | **P4** | Acceptable on compact bars, consider `Perspective` / `Orthographic` in tooltips/menus. |
| C-10 | `Review pins` / `Place pin` | `AppStrings.kt:1017-1018` | **KEEP** | — | Natural, visual, easy for non-technical reviewers to understand. |
| C-11 | `Compare A/B` / `Compare Revision` / `Open Revision B` / `B · Compare` | `AppStrings.kt:783,930,1037-1038` | **RENAME** | **P2** | Four overlapping names. Standardize on **Compare** (`Current` vs `Second file`). |
| C-12 | `Diff` (compare mode) | `AppStrings.kt:1042` | **SIMPLIFY** | **P1** | Developer jargon (`git diff`). Use **Changes** or **Differences**. |
| C-13 | `Export Pack (.zip)` / `Import Pack` | `AppStrings.kt:1049-1050` | **SIMPLIFY** | **P2** | Clarify as **Export Project (.zip)** / **Import Project (.zip)**. |
| C-14 | `Document Version History` / `Save Snapshot` | `AppStrings.kt:1123,1126` | **KEEP** | — | Clear and familiar from Google Docs/Figma/CAD workflows. |
| C-15 | `Automated Cloud & Local Backup` | `AppStrings.kt:1114` | **RENAME** | **P1** | Misleading — Vellum does **not** automatically upload to a cloud server; it saves locally and lets users export a `.zip` to Drive/OneDrive. Rename to **Local Backup & Export**. |
| C-16 | `XMP metadata` (in INDD inspector empty states) | `AppStrings.kt:1061-1063` | **SIMPLIFY** | **P1** | File-format internals (`"No document swatches stored in XMP metadata"`). Say **No swatches saved in this file**. |

### Category D — Technical Architecture Naming (14 items)

| ID | Current Term | Location | Classification | Priority | Rationale |
| :--- | :--- | :--- | :--- | :--- | :--- |
| D-01 | `com.designviewer.app.*` | All Android packages | **INTERNAL ONLY** | **P3** | Legacy internal namespace; renaming touches every file and risks merge conflicts + Play Store identity loss. |
| D-02 | `DesignViewerViewModel` | `ui/DesignViewerViewModel.kt:227` | **INTERNAL ONLY** | **P3** | Internal class name; revisit only during Wave 6 decomposition (e.g. `VellumViewModel` / feature controllers). |
| D-03 | `DesignViewerApp`, `DesignViewerTheme`, `DesignViewerLogoMark` | `ui/DesignViewerApp.kt:126,143,1093` | **INTERNAL ONLY** | **P3** | Internal Compose symbols; low user risk, rename gradually if desired. |
| D-04 | `AiParser`, `AiPdfLayerPatcher`, `AiPdfRenderer` | `parser/`, `android/` | **KEEP** | — | Precise and accurate developer names for PDF/AI stream handling. |
| D-05 | `PsdParser`, `InddParser`, `IdmlParser`, `SvgParser`, `TiffParser`, `ColladaParser`, `Model3DParser`, `GeoOverlayParser` | `app/src/main/java/com/designviewer/app/parser/` | **KEEP** | — | Clear, consistent `<Format>Parser` naming convention. |
| D-06 | `SafeXml` | `parser/SafeXml.kt` | **KEEP** | — | Clear security-focused internal utility name. |
| D-07 | `JpegImageDecoder`, `JpegSession`, `ImageTransformMath` | `android/JpegImageDecoder.kt`, `model/ImageTransformMath.kt` | **KEEP** | — | Clear, accurate Phase 2B internal module names. |
| D-08 | `OfflineLibraryStore` | `iosApp/Vellum/Models.swift` | **KEEP** | — | Clear internal Swift store name (keep internal; avoid showing "offline library" jargon where simpler words fit). |
| D-09 | `KeychainStore` | `iosApp/Vellum/KeychainStore.swift` | **KEEP** | — | Standard, precise iOS security helper name. |
| D-10 | `SvgSecurity`, `SvgWebView` | `iosApp/Vellum/DocumentInspectors.swift:111,408` | **KEEP** | — | Clear internal security/rendering boundary names. |
| D-11 | `BridgeClient`, `BridgeSyncSheet` | `iosApp/Vellum/BridgeClient.swift`, `BridgeSyncSheet.swift` | **KEEP** | — | Consistent across Android and iPadOS. |
| D-12 | `vellum_bridge.py` | `companion/vellum_bridge.py` | **KEEP** | — | Matches the **Vellum Bridge** product name cleanly. |
| D-13 | `DvPalette`, `DvFloatingSurface`, `DvColors`, `DvType`, `DvShapes` | `iosApp/Vellum/Theme.swift:13`, Android `ui/` | **INTERNAL ONLY** | **P3** | `Dv` prefix is a legacy holdover from **D**esign**V**iewer. Harmless internally; do not churn unnecessarily. |
| D-14 | `ProjectIntelligence`, `ProjectAssistantEngine`, `ProjectAiCloudClient` | `model/`, `android/` | **INVESTIGATE** | **P3** | Deferred AI backend; clarify naming when/if AI assistant design is finalized later. |

### Category E — Infrastructure and Development Naming (12 items)

| ID | Current Term | Location | Classification | Priority | Rationale |
| :--- | :--- | :--- | :--- | :--- | :--- |
| E-01 | `applicationId = "com.designviewer.app"` | `app/build.gradle.kts:21` | **INTERNAL ONLY** | — | **DO NOT CHANGE** after Play Store prep/signing; permanently defines app identity and update continuity. |
| E-02 | `PRODUCT_BUNDLE_IDENTIFIER: com.vellumstudio.app` | `iosApp/project.yml:24` | **INTERNAL ONLY** | — | **DO NOT CHANGE** casually; diverges from Android ID (`com.designviewer.app`) — keep documented. |
| E-03 | `com.vellumstudio.{indd,idml,obj,dae,stl,glb}` UTIs | `iosApp/Vellum/Info.plist:67-156` | **INTERNAL ONLY** | — | Consistent with iOS bundle ID prefix; leave unchanged. |
| E-04 | `designviewer_prefs` (SharedPreferences) | `AppPreferences.kt:33`, `BackupManager.kt:57,71,112,130,218,281` | **INTERNAL ONLY** | — | **DO NOT RENAME** without explicit migration; would wipe existing user settings and break old backups. |
| E-05 | `vellum_secrets`, `vellum_secret_key_v1` | `SecureSecretStore.kt:74,76` | **INTERNAL ONLY** | — | Android Keystore alias & encrypted prefs name; never rename without migration. |
| E-06 | `com.vellumstudio.app.secrets`, `vellum_ios_prefs_v1` | `KeychainStore.swift:84`, `Models.swift:147` | **INTERNAL ONLY** | — | iOS Keychain service & UserDefaults key; never rename without migration. |
| E-07 | `VellumOffline`, `library_index.json` | `Models.swift:136,144` | **INTERNAL ONLY** | — | On-device iOS document directory & index filename; leave stable. |
| E-08 | `.dvann`, `.dvws` | `AnnotationStore.kt:24`, `ProjectWorkspaceStore.kt:113` | **INTERNAL ONLY** | — | Internal serialized extensions (`.dvann` = DesignViewer annotation, `.dvws` = workspace). Changing breaks existing saved data. |
| E-09 | `Documents\VellumSync` vs `Documents/VellumExports` vs `Documents/DesignViewer` | `companion/vellum_bridge.py:1342`, `BatchExporter.kt:368`, `PngExporter.kt:211` | **RENAME** | **P1** | Inconsistent user-visible folder names. Keep `VellumSync` for Bridge watch folder; unify exports under `Vellum` / `VellumExports` (never `DesignViewer`). |
| E-10 | `Build Vellum iPadOS` (`ios-build.yml`) | `.github/workflows/ios-build.yml:1` | **KEEP** | — | Clear, accurate CI workflow name. |
| E-11 | `feature/jpeg-integration`, `release/documentation-and-screenshots` | Git branches | **KEEP** | — | Standard descriptive branch naming. |
| E-12 | `VELLUM_DISCOVER`, `/api/archicad/pull3d`, `/api/indesign/optimize` | `BridgeClient.swift:54,277`, `vellum_bridge.py` | **INTERNAL ONLY** | — | External LAN protocol contract shared between Android, iPadOS, and Python Bridge; never rename casually. |

### Category F — Documentation Terminology (10 items)

| ID | Current Term | Location | Classification | Priority | Rationale |
| :--- | :--- | :--- | :--- | :--- | :--- |
| F-01 | `multi-threaded alpha compositor` | `README.md:31` | **SIMPLIFY** | **P1** | Implementation detail; tell users they can toggle, dim, adjust opacity, and reorder PSD layers smoothly. |
| F-02 | `nested OCG layer tree inspection` / `incremental PDF patching` | `README.md:30` | **SIMPLIFY** | **P1** | PDF spec internals; say users can inspect Illustrator layers, change visibility/order, and save changes. |
| F-03 | `in-memory ZIP/XML extraction` | `README.md:32` | **SIMPLIFY** | **P1** | Implementation detail; say users can browse spreads, pages, and searchable text inside IDML files. |
| F-04 | `high-resolution viewport tile rendering, disk/memory caching, and adjacent-page prefetch` | `README.md:29` | **SIMPLIFY** | **P1** | Engine internals; say sharp zooming on large drawings and fast page switching. |
| F-05 | `transactional iOS Keychain storage` / `JS-disabled CSP-hardened SVG previewing` | `README.md:37` | **EXPLAIN** | **P2** | Security jargon; state that saved Bridge PINs are stored securely and SVG files are opened with scripting disabled. |
| F-06 | `SafeXml XXE rejection` / `CSRF/path-traversal protections` | `README.md:37,45` | **EXPLAIN** | **P2** | Move exact security mechanism names to a developer/security section; use plain benefit wording in overview. |
| F-07 | `automated parity checks` (`runtime language parity checks`) | `README.md:36` | **EXPLAIN** | **P4** | Developer QA phrasing; say both English and Dutch stay complete and consistent. |
| F-08 | `DesignViewer` in `AGENTS.md:1` / `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md:1` | Root docs | **RENAME** | **P2** | Update title references to **Vellum** (with a one-line note that Gradle root/package remains `DesignViewer` / `com.designviewer.app`). |
| F-09 | `README_FOR_FRIENDS.md` | `companion/README_FOR_FRIENDS.md` | **INVESTIGATE** | **P2** | Friendly but informal for a public open-source repo; consider `companion/BRIDGE_SETUP.md` (with README link update). |
| F-10 | `Zero-Setup` | `companion/README_FOR_FRIENDS.md:1`, `AppStrings.kt:1150` | **INVESTIGATE** | **P2** | Slightly overstated — live Archicad 3D requires installing Tapir once and launching `Vellum Bridge` on the computer. Say **Simple Wi-Fi Setup**. |

---

## 4. User-Facing Terminology Problems

### Deep Dive on Key Problem Areas

1. **Implementation details masquerading as user benefits (`README.md`):**
   - *Multi-threaded alpha compositor* → tells a programmer how PSD compositing executes, not that an architect can hide/dim layers and tweak opacity.
   - *Incremental PDF patching* & *nested OCG layer tree* → obscures the practical feature (editing Illustrator layer visibility/order and saving).
   - *In-memory ZIP/XML extraction* → irrelevant to designers opening an `.idml` layout to copy text.
   - *High-resolution viewport tile rendering* & *adjacent-page prefetch* → describe caching strategies instead of sharp zoom and quick page flipping.
   - *Transactional Keychain storage*, *CSP-hardened SVG previewing*, *XXE rejection*, *CSRF protection*, *path-traversal protection* → valuable in a dedicated **Security (for developers)** note, intimidating in the main feature list.
   - *Runtime language parity checks* → internal test concept; users just care that both English and Dutch work smoothly.

2. **Misleading product/platform language:**
   - *"iPadOS companion app"* makes iPad users feel like second-class citizens. Vellum is one cross-platform product; Android is simply released first.
   - *"Automated Cloud & Local Backup"* (`AppStrings.kt:1114`) implies automatic cloud sync when backups are actually local `.zip` files that the user manually exports to Drive/OneDrive.
   - *"Video Walkthrough"* (`AppStrings.kt:1147`) promises a video when it is an interactive animated guide.
   - *"DesignViewer Review Report"* and `Pictures/DesignViewer` expose a deprecated working title to end users and clients.

3. **Untranslated / hardcoded ViewModel messages:**
   - Several status/error strings in `DesignViewerViewModel.kt` (`lines 816, 819, 890, 1026, 1141, 1375, 2551, 2586, 2624, 3057`) are hardcoded English strings outside `AppStrings.kt`, so Dutch users see mixed English/Dutch feedback (including `"Georeference 2-Pt OK"`).

---

## 5. Developer-Facing Naming Observations

Internal engineering identifiers should **remain technically precise** and do **not** need simplification:

- Pure-Kotlin parsers (`AiParser`, `AiPdfLayerPatcher`, `PsdParser`, `InddParser`, `IdmlParser`, `SvgParser`, `TiffParser`, `ColladaParser`, `Model3DParser`, `GeoOverlayParser`, `SafeXml`) follow a clean, predictable convention.
- Phase 2B JPEG modules (`ImageTransformMath`, `JpegImageDecoder`, `JpegSession`) clearly communicate responsibility and threading boundaries.
- iOS modules (`KeychainStore`, `SvgSecurity`, `BridgeClient`, `OfflineLibraryStore`) accurately reflect Swift/Apple APIs.
- Legacy `DesignViewer*` and `Dv*` code identifiers (`DesignViewerViewModel`, `DvFloatingSurface`, `DvPalette`) are awkward historically, but renaming them carries zero user-facing benefit relative to refactoring churn. Leave them for optional cleanup during Wave 6 modularization.

---

## 6. Inconsistent or Conflicting Terminology

| Concept | Variants Currently Used | Recommended Single Standard |
| :--- | :--- | :--- |
| **Product name** | `Vellum`, `DesignViewer`, `DesignViewer Review Report` | **Vellum** (everywhere user-visible) |
| **Export folders** | `Pictures/DesignViewer`, `Documents/DesignViewer`, `Documents/VellumExports`, `Documents/VellumSync` | `Pictures/Vellum` & `Documents/VellumExports` (`Documents/VellumSync` kept for Bridge) |
| **Desktop helper** | `Vellum Bridge`, `Archicad & Desktop Bridge`, `Desktop Bridge`, `Desktop Sync`, `Live Sync` | **Vellum Bridge** (app/feature), **Connect to computer** (action) |
| **File info panel** | `Document info`, `File Info`, `Structured File Inspector`, `Copy Specs` | **File Info** / **Copy details** |
| **Compare mode** | `Compare A/B`, `Compare Revision`, `A · Current`, `B · Compare`, `Open Revision B`, `Diff` | **Compare** (`Current` vs `Second file`, mode `Changes`) |
| **Interactive guide** | `Video Walkthrough`, `Interactive Vellum Walkthrough`, `Watch Interactive Tour` | **Interactive Guide** / **Start Guide** |
| **Canvas background** | `Canvas Backdrop`, `Surface`, `Backdrop` | **Canvas Background** (short: **Background**) |
| **Empty-state format list** | Android omits 3D formats; iPadOS lists `.obj, .dae, .stl, .usdz` | Keep accurate **per platform** (Android includes `.dae, .obj, .stl, .glb`) |
| **Settings title** | Android: `Studio Settings`; iPadOS: `Settings` | **Settings** |
| **iPadOS status** | `companion app`, `companion MVP`, `port` | **Vellum for iPad (in early development)** |

---

## 7. Recommended Replacements

| Current term | Proposed term | Category | Location | Reason | Priority |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `iPadOS companion app` / `Early-stage companion MVP` | `Vellum for iPad (in early development)` | Product identity | `README.md:18,46,111` | Avoids implying iPad is secondary to Android. | **P0** |
| `DesignViewer Review Report` | `Vellum Review Report` | Product identity | `ReviewReportExporter.kt:160` | Removes deprecated name from client-facing PDF reports. | **P0** |
| `Pictures/DesignViewer` / `Documents/DesignViewer` | `Pictures/Vellum` / `Documents/VellumExports` | Product identity | `PngExporter.kt:211,287`, `ReviewReportExporter.kt:280,299` | Removes legacy folder name from user storage. | **P0** |
| Fallback filename `"DesignViewer"` | `"Vellum"` | Product identity | `ReviewReportExporter.kt:311` | Consistent exported filename prefix. | **P0** |
| `Offline-first architecture` | `Works without an internet connection` | Product language | `README.md:3,5,35` | Communicates practical benefit in plain English. | **P1** |
| `Archicad & Desktop Bridge` / `Desktop Bridge` / `Desktop Sync` | `Vellum Bridge` | User-facing UI | `AppStrings.kt:1074-1079`, `Theme.swift:64` | Eliminates 4 competing names for one tool. | **P1** |
| `Pull Live 3D` | `Import live 3D from Archicad` (short: `Live 3D`) | User-facing UI | `AppStrings.kt:1085`, `Theme.swift:73` | Replaces Git/developer verb `"Pull"`. | **P1** |
| `Video Walkthrough` | `Interactive Guide` | User-facing UI | `AppStrings.kt:1147` | Accurately describes an animated guide (not a video). | **P1** |
| `Structured File Inspector` | `File Info` | User-facing UI | `AppStrings.kt:1199` | Matches the button label and sounds natural. | **P1** |
| `Top level (root)` | `Top level` | User-facing UI | `AppStrings.kt:896` | Removes Unix/developer term `(root)`. | **P1** |
| `Render cache` | `Temporary preview files` | User-facing UI | `AppStrings.kt:884` | Understandable to non-developers clearing storage. | **P1** |
| `2-Pt Georeference` / `Georeference 2-Pt OK` | `Align to map (2 points)` / `Map alignment saved` | User-facing UI | `AppStrings.kt:1046`, `ViewModel:3057` | Plain phrasing for matching drawings to map coordinates. | **P1** |
| `Register` (button) | `Totals` or `Measurements` | User-facing UI | `AppStrings.kt:1006` | Avoids ambiguity with account registration. | **P1** |
| `Diff` (compare mode) | `Changes` | User-facing UI | `AppStrings.kt:1042` | Replaces developer jargon (`git diff`). | **P1** |
| `Automated Cloud & Local Backup` | `Local Backup & Export` | User-facing UI | `AppStrings.kt:1114` | Accurately reflects local backup + manual cloud export. | **P1** |
| `No ... stored in XMP metadata.` | `No ... saved in this file.` | User-facing UI | `AppStrings.kt:1061-1063` | Removes internal metadata format name. | **P1** |
| `Low memory: high-resolution JPEG zoom disabled` | `Low memory — sharp zoom paused for this image` (localized in `AppStrings.kt`) | User-facing UI | `DesignViewerViewModel.kt:1141` | Natural wording + fixes hardcoded English toast. | **P1** |
| `Compare A/B` / `Compare Revision` / `Open Revision B` | `Compare` / `Open second file` | Feature naming | `AppStrings.kt:783,1037-1038` | One consistent label across toolbar and bottom bar. | **P2** |
| `Studio Settings` | `Settings` | User-facing UI | `AppStrings.kt:766` | Shorter and matches iPadOS (`Theme.swift:65`). | **P2** |
| `Canvas Backdrop` / `Surface` | `Canvas Background` | User-facing UI | `AppStrings.kt:771,849` | Removes duplicate name for the same setting. | **P2** |
| `Export Pack (.zip)` / `Import Pack` | `Export Project (.zip)` / `Import Project (.zip)` | Feature naming | `AppStrings.kt:1049-1050` | Makes clear what is inside the `.zip`. | **P2** |
| `supportedFormatsPlain` (missing 3D) | Include `3D (.dae, .obj, .stl, .glb)` | User-facing UI | `AppStrings.kt:903` | Matches actual Android format support. | **P2** |
| `Zero-Setup` | `Simple Wi-Fi Setup` | Docs / UI | `README_FOR_FRIENDS.md:1`, `AppStrings.kt:1150` | More accurate (Tapir + Bridge launch required once). | **P2** |
| `README_FOR_FRIENDS.md` | `BRIDGE_SETUP.md` | Docs filename | `companion/README_FOR_FRIENDS.md` | Professional name for public open-source repo. | **P2** |
| `Copy Specs` | `Copy details` | User-facing UI | `AppStrings.kt:1200` | More polished and consistent with `File Info`. | **P4** |
| `Persp` / `Ortho` (in tooltips/docs) | `Perspective` / `Orthographic` | Feature naming | `AppStrings.kt:1167-1168` | Spell out where space allows. | **P4** |

---

## 8. Examples of Simplified Feature Descriptions

Only actions genuinely supported by the current implementation are described below:

| Feature / Format | Current Technical Wording (`README.md`) | Proposed User-Friendly Wording |
| :--- | :--- | :--- |
| **Offline capability** | `"Offline-first architecture — core parsing, rendering, local project storage, and exports work without network access."` | `"Works without an internet connection — your files stay on your device, and you can open, mark up, measure, and export them anywhere."` |
| **PDF (`.pdf`)** | `"multi-page rendering via Android PdfRenderer, zoom, high-resolution viewport tile rendering, disk/memory caching, and adjacent-page prefetch."` | `"PDF (.pdf) — Open multi-page drawings, zoom in sharply on fine details, and move quickly between pages."` |
| **Illustrator (`.ai`)** | `"embedded PDF stream parsing, nested OCG layer tree inspection, layer visibility/reordering via incremental PDF patching, and save/save-copy support."` | `"Adobe Illustrator (.ai) — Open PDF-compatible Illustrator files, view nested layers, change layer visibility and order, and save your changes or export a copy."` |
| **Photoshop (`.psd`)** | `"pure-Kotlin header and layer parser with nested groups and a multi-threaded alpha compositor (visible/dimmed/hidden states, opacity overrides, reordering)."` | `"Adobe Photoshop (.psd) — Open layered Photoshop files, show, hide, or dim layers, adjust opacity, and change layer order."` |
| **IDML (`.idml`)** | `"in-memory ZIP/XML extraction of spreads, pages, geometric bounds, and searchable story text."` | `"InDesign Markup (.idml) — Browse spreads and pages, search document text, and copy text directly."` |
| **SVG (`.svg`)** | `"pure-Kotlin parser and Android renderer."` | `"SVG (.svg) — View scalable vector drawings and diagrams cleanly on your tablet."` |
| **TIFF (`.tif`, `.tiff`)** | `"pure-Kotlin header/IFD parser (Uncompressed, LZW, JPEG, Deflate/ZIP, PackBits) and preview rendering."` | `"TIFF (.tif, .tiff) — Open common compressed and uncompressed architectural scans and raster plans."` |
| **Security hardening** | `"Android Keystore secret storage, SafeXml XXE rejection, transactional iOS Keychain storage, JS-disabled CSP-hardened SVG previewing, and Bridge PIN/CSRF/path-traversal protections."` | `"Privacy & security — Saved connection PINs are stored in the device's secure storage, SVG files open with scripting disabled, and Vellum Bridge validates local connections. (See technical documentation for details.)"` |
| **Platform status** | `"iPadOS companion app — Early-stage companion MVP"` | `"Vellum for iPad — In early development. Supports basic viewing, PDF markup, simple 3D viewing, and Vellum Bridge; additional features are being brought over over time."` |

---

## 9. Proposed Naming Conventions

1. **Product & Platforms:** Always call the product **Vellum**. Refer to platforms equally as **Vellum for Android** (first release) and **Vellum for iPad** (in early development). Never use `"companion app"` for iPadOS.
2. **Feature Names:** Use short, concrete nouns/verbs that architects recognize (`Layers`, `Sketch`, `Measure`, `Calibrate`, `Section`, `Review pins`, `Compare`, `File Info`, `Projects`, `Vellum Bridge`).
3. **UI Labels & Buttons:** Lead with what the user does (`Save copy`, `Open second file`, `Align to map`, `Copy details`, `Interactive Guide`). Keep 1–2 words on compact toolbars; put explanations in subtitles or quick-guide hints.
4. **Document-Format Descriptions:** State what the user can **open, inspect, edit, or save** — not which parser, ZIP library, or thread pool implements it. Keep technical implementation notes in a separate **Architecture / For developers** section.
5. **Preserve Standard Industry Terms:** Keep `PDF`, `SVG`, `TIFF`, `PSD`, `AI`, `INDD`, `IDML`, `layer`, `artboard`, `spread`, `scale`, `calibration`, `section`, `perspective`, `orthographic`, `swatches`, `fonts`, and `links`.
6. **Technical / Internal Code Identifiers:** Keep developer-facing names accurate and conventional (`*Parser`, `*Store`, `*Client`, `*Renderer`, `*Math`, `*Test`). Do not rename internal classes purely because they sound technical.
7. **Configuration & Storage Keys:** Never rename persisted keys, DB/file extensions, bundle IDs, or API routes without a documented migration plan.
8. **Avoid:** Marketing buzzwords (`zero-setup`, `revolutionary`), internal jargon in UI (`root`, `diff`, `pull`, `XMP metadata`, `render cache`), and ambiguous abbreviations (`Specs`, `Register`).

---

## 10. High-Risk Names That Should NOT Be Changed Casually

| Identifier | Location | Risk if Changed | Safe Action |
| :--- | :--- | :--- | :--- |
| `com.designviewer.app` | `app/build.gradle.kts:21` | Breaks app upgrades and Play Store package identity permanently once published. | **Do not change.** |
| `com.vellumstudio.app` + UTIs | `iosApp/project.yml:24`, `Info.plist:67-156` | Breaks iOS app identity, updates, and Keychain scoping. | **Do not change.** |
| `designviewer_prefs` | `AppPreferences.kt:33`, `BackupManager.kt` | Wipes all saved user preferences, recents, presets, and breaks old `.zip` backups. | **Do not change** without dual-read migration. |
| `vellum_secrets` / `vellum_secret_key_v1` | `SecureSecretStore.kt:74,76` | Renders existing encrypted Bridge PINs / secrets unreadable. | **Do not change.** |
| `com.vellumstudio.app.secrets` / `vellum_ios_prefs_v1` | `KeychainStore.swift:84`, `Models.swift:147` | Loses stored iOS Bridge PIN & preferences. | **Do not change.** |
| `VellumOffline` / `library_index.json` | `Models.swift:136,144` | Orphans users' locally saved iOS documents. | **Do not change.** |
| `.dvann` / `.dvws` | `AnnotationStore.kt:24`, `ProjectWorkspaceStore.kt:113` | Breaks reading existing annotations, workspaces, and `.zip` review packs. | **Do not change.** |
| `/api/archicad/pull3d`, `VELLUM_DISCOVER`, etc. | `BridgeClient.swift`, `vellum_bridge.py` | Breaks compatibility between Android, iPadOS, and desktop Bridge versions. | **Keep stable** (version API only if redesigned). |

---

## 11. Recommended Implementation Order

1. **Wave N1 — Zero-Risk Public Documentation (`P0` / `P1`):** Update `README.md` (remove `"companion app"` hierarchy, replace `"offline-first"` and implementation jargon with plain user benefits, move technical/security details to a short developer section) and update `AGENTS.md` / `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md` title headers.
2. **Wave N2 — Legacy User-Visible `DesignViewer` Cleanup (`P0`):** Update `"DesignViewer Review Report"` → `"Vellum Review Report"`, fallback filename `"Vellum"`, and export folders (`Pictures/Vellum`, `Documents/VellumExports`) with unit tests.
3. **Wave N3 — Bilingual UI String Polish (`P1` / `P2` / `P4`):** Update `AppStrings.kt` (EN + NL together, keeping parity tests green) and `iosApp/Vellum/Theme.swift`, localize the hardcoded English ViewModel status/error messages, and standardize **Vellum Bridge**, **Interactive Guide**, **File Info**, **Compare**, **Local Backup & Export**, and **Canvas Background**.
4. **Wave N4 — Optional Internal Cleanup (`P3`):** Only during planned Wave 6 refactoring (`DesignViewerViewModel` split), consider cleaner names for newly extracted controllers — leave stable `applicationId`, `designviewer_prefs`, `.dvann`, `.dvws`, and Bridge API contracts untouched.

---

## 12. Questions Requiring Human Decisions

1. **Android `applicationId` (`com.designviewer.app`):** Do you want to keep `com.designviewer.app` permanently before first Play Store upload, or ever consider changing it to match `com.vellumstudio.app` (only safe *before* the very first Play Store release)?
2. **Export folder name:** Should Android exports consolidate under `Pictures/Vellum` and `Documents/VellumExports` (or `Documents/Vellum`)?
3. **Desktop helper name:** Confirm **Vellum Bridge** as the single canonical name across Android, iPadOS, Windows, and docs (with `Connect to computer` as the action label).
4. **Compare wording:** Prefer **Compare** (`Current` vs `Second file`, mode `Changes`) or keep `A` / `B` terminology familiar to some architects?
5. **`Video Walkthrough`:** Rename to **Interactive Guide** (`Interactieve Gids` in Dutch)?
6. **`companion/README_FOR_FRIENDS.md`:** Rename to `companion/BRIDGE_SETUP.md` for a more professional public repository appearance?
7. **`Register` button in Measure bar:** Prefer **Totals** (`Totalen`) or **Measurements** (`Metingen`)?
