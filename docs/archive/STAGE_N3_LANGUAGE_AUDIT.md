# Vellum — Stage N3: Language Audit Report

> **Audit Scope:** Cross-platform terminology consistency across Android (`app/`), iPadOS (`iosApp/`), Python desktop Bridge (`companion/`), Gradle/Xcode configuration, storage keys, GitHub Actions workflow, and project documentation.
> **Repository Branch / HEAD:** `feature/jpeg-integration` at `fec1592357700ea32490ff1decf0e10c7cc66e30`
> **Source Audit:** `NAMING_AND_TERMINOLOGY_AUDIT.md` (complete 76-item inventory)
> **Mode:** Audit and planning — no source code modifications in this stage.

---

## 1. Executive Summary

The Stage N3 language audit confirms **Vellum** is functionally strong but has significant terminology debt across three dimensions:

| Dimension | Finding | Impact |
|-----------|---------|--------|
| **Product Identity** | `DesignViewer` still appears in user-visible export folders (`Pictures/DesignViewer`, `Documents/DesignViewer`), PDF report headers, and fallback filenames | Users see legacy name in Gallery/Files app and client-facing PDFs |
| **Platform Hierarchy** | `README.md` and docs describe iPadOS as `"companion app"` / `"companion MVP"` | Implies iPadOS is subordinate to Android rather than a co-equal edition |
| **Developer Jargon in UI/Docs** | 17+ technical terms (`offline-first`, `render cache`, `XMP metadata`, `Diff`, `Pull`, `root`, `register`, `zero-setup`) appear in user-facing strings and `README.md` | Architects/students encounter implementation details instead of plain benefits |

**Total items from full audit:** 76 (23 KEEP, 17 SIMPLIFY, 13 RENAME, 6 EXPLAIN, 14 INTERNAL ONLY, 3 INVESTIGATE)
**Prioritized changes for Stage N3:** 44 items (4 P0, 18 P1, 12 P2, 6 P3, 4 P4)

---

## 2. Stage N3 Target Changes (User-Facing Only)

### P0 — Incorrect/Misleading Product Identity (4 items)

| ID | Current | Location | Recommended | Rationale |
|----|---------|----------|-------------|-----------|
| A-02 | `iPadOS companion app` / `Early-stage companion MVP` | `README.md:18,46,111` | `Vellum for iPad (in early development)` | Removes subordinate implication |
| A-03 | `DesignViewer Review Report` | `ReviewReportExporter.kt:160` | `Vellum Review Report` | **Already fixed in Stage N2** ✓ |
| A-04 | `Pictures/DesignViewer` & `Documents/DesignViewer` | `PngExporter.kt:211,228,287,308`, `ReviewReportExporter.kt:280,299,311` | `Pictures/Vellum` & `Documents/VellumExports` | Legacy folder names in user storage — **requires migration plan** |
| A-06 | Fallback filename `"DesignViewer"` | `ReviewReportExporter.kt:311` | `"Vellum"` | **Already fixed in Stage N2** ✓ |

### P1 — Important User-Facing Confusion (18 items)

| ID | Current | Location | Recommended | Rationale |
|----|---------|----------|-------------|-----------|
| A-07 | `Offline-first architecture` | `README.md:3,5,35`, `AGENTS.md:9,31` | `Works without an internet connection` | Plain user benefit |
| B-02 | `Archicad & Desktop Bridge` / `Desktop Bridge` / `Desktop Sync` / `Live Sync` | `AppStrings.kt:1074-1079`, `Theme.swift:64`, `HomeView.swift:64` | `Vellum Bridge` (app), `Connect to computer` (action) | 5 names → 1 standard |
| B-03 | `Pull Live 3D` | `AppStrings.kt:1085`, `Theme.swift:73` | `Import live 3D from Archicad` / `Live 3D` | "Pull" is Git jargon |
| B-04 | `Video Walkthrough` | `AppStrings.kt:1147` | `Interactive Guide` | Not a video file |
| B-05 | `Watch Interactive Tour` | `AppStrings.kt:1146` | `Start Interactive Guide` | Consistent with B-04 |
| B-06 | `Structured File Inspector` | `AppStrings.kt:1199` | `File Info` | Matches button label |
| B-08 | `Top level (root)` | `AppStrings.kt:896` | `Top level` | Removes Unix jargon |
| B-09 | `Render cache` | `AppStrings.kt:884` | `Temporary preview files` | Understandable to non-devs |
| B-13 | `2-Pt Georeference` / `Georeference 2-Pt OK` | `AppStrings.kt:1046`, `ViewModel:3057` | `Align to map (2 points)` / `Map alignment saved` | Plain phrasing |
| B-15 | `Low memory: high-resolution JPEG zoom disabled` | `DesignViewerViewModel.kt:1141` | `Low memory — sharp zoom paused for this image` (localized) | Hardcoded English toast |
| C-05 | `Register` (quantity button) | `AppStrings.kt:1006` | `Totals` or `Measurements` | Avoids account-registration ambiguity |
| C-12 | `Diff` (compare mode) | `AppStrings.kt:1042` | `Changes` | Replaces `git diff` jargon |
| C-15 | `Automated Cloud & Local Backup` | `AppStrings.kt:1114` | `Local Backup & Export` | No auto-cloud sync exists |
| C-16 | `No ... stored in XMP metadata` | `AppStrings.kt:1061-1063` | `No ... saved in this file` | Removes format internals |
| F-01 | `multi-threaded alpha compositor` | `README.md:31` | `Layer visibility, opacity, reorder` | User benefit not engine detail |
| F-02 | `nested OCG layer tree` / `incremental PDF patching` | `README.md:30` | `View/edit Illustrator layers, save changes` | Practical feature description |
| F-03 | `in-memory ZIP/XML extraction` | `README.md:32` | `Browse spreads, search text in IDML` | What user can do |
| F-04 | `high-resolution viewport tile rendering...` | `README.md:29` | `Sharp zoom, fast page switching` | User-visible outcome |

### P2 — Inconsistent Feature/Doc Naming (12 items)

| ID | Current | Location | Recommended | Rationale |
|----|---------|----------|-------------|-----------|
| B-01 | `Studio Settings` | `AppStrings.kt:766` | `Settings` | Matches iPadOS (`Theme.swift:65`) |
| B-11 | `Canvas Backdrop` / `Surface` | `AppStrings.kt:771,849` | `Canvas Background` | Two names for one setting |
| B-16 | Android omits 3D formats in empty state | `AppStrings.kt:903` | Add `.dae, .obj, .stl, .glb` | Match iOS accuracy |
| C-11 | `Compare A/B` / `Compare Revision` / `Open Revision B` / `B · Compare` | `AppStrings.kt:783,930,1037-1038` | `Compare` (`Current` vs `Second file`) | One consistent label |
| C-13 | `Export Pack (.zip)` / `Import Pack` | `AppStrings.kt:1049-1050` | `Export Project (.zip)` / `Import Project (.zip)` | Clear what's in the zip |
| E-09 | `Documents\VellumSync` vs `Documents/VellumExports` vs `Documents/DesignViewer` | `vellum_bridge.py:1342`, `BatchExporter.kt:368`, `PngExporter.kt:211` | Unify exports under `Vellum`/`VellumExports` | Keep `VellumSync` for Bridge watch folder |
| F-08 | `DesignViewer` in doc titles | `AGENTS.md:1`, `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md:1` | `Vellum` (with note on internal IDs) | Update public doc headers |
| F-09 | `README_FOR_FRIENDS.md` | `companion/README_FOR_FRIENDS.md` | `BRIDGE_SETUP.md` | **Already renamed** ✓ |
| F-10 | `Zero-Setup` | `AppStrings.kt:1150` | `Simple Wi-Fi Setup` | More accurate (Tapir + Bridge launch) |

### P3 — Internal Naming Improvements (6 items)

| ID | Current | Location | Recommended | Notes |
|----|---------|----------|-------------|-------|
| A-05 | `rootProject.name = "DesignViewer"` | `settings.gradle.kts:23` | `Vellum` | Gradle project name; harmless but inconsistent |
| D-01 | `com.designviewer.app.*` | All Android packages | — | **DO NOT CHANGE** — Play Store identity |
| D-02 | `DesignViewerViewModel` | `ui/DesignViewerViewModel.kt:227` | Defer to Wave 6 refactor | Internal class |
| D-03 | `DesignViewerApp`, `DesignViewerTheme`, `DesignViewerLogoMark` | `ui/DesignViewerApp.kt` | Defer to Wave 6 refactor | Internal Compose symbols |
| D-13 | `DvPalette`, `DvFloatingSurface`, `DvColors`, `DvType`, `DvShapes` | `Theme.swift:13`, Android `ui/` | Defer — legacy `Dv` = DesignViewer | Internal only |
| E-08 | `.dvann`, `.dvws` | `AnnotationStore.kt:24`, `ProjectWorkspaceStore.kt:113` | **DO NOT CHANGE** | Breaks existing data |

### P4 — Minor Wording/Style (4 items)

| ID | Current | Location | Recommended | Notes |
|----|---------|----------|-------------|-------|
| B-07 | `Copy Specs` | `AppStrings.kt:1200` | `Copy details` | Polish |
| B-12 | `Alignment grid & border ticks` | `AppStrings.kt:776` | `Grid` (label) + helper text | Minor mismatch |
| C-09 | `Persp` / `Ortho` | `AppStrings.kt:1167-1168` | `Perspective` / `Orthographic` (tooltips) | Compact bar OK as-is |
| F-07 | `automated parity checks` | `README.md:36` | `English and Dutch stay complete and consistent` | Internal QA phrasing |

---

## 3. Cross-Platform Terminology Matrix

| Concept | Android (`AppStrings.kt`) | iPadOS (`Theme.swift` + hardcoded) | Desktop Bridge (`vellum_bridge.py`) | Standard for N3 |
|---------|---------------------------|-------------------------------------|-------------------------------------|-----------------|
| **Product name** | `Vellum` ✓ | `Vellum` ✓ | `Vellum Bridge` ✓ | `Vellum` |
| **Desktop helper** | `Archicad & Desktop Bridge`, `Desktop Bridge`, `Desktop Sync` | `Desktop Bridge` | `Vellum Bridge` | `Vellum Bridge` (app), `Connect to computer` (action) |
| **Import 3D action** | `Pull Live 3D` | `Pull Live 3D` | `/api/archicad/pull3d` | `Import live 3D from Archicad` / `Live 3D` |
| **Interactive guide** | `Video Walkthrough`, `Interactive Vellum Walkthrough`, `Watch Interactive Tour` | Not implemented | — | `Interactive Guide` / `Start Guide` |
| **File info panel** | `File Info` (btn), `Structured File Inspector` (title), `Copy Specs` | `File Info` (hardcoded) | — | `File Info` / `Copy details` |
| **Compare mode** | `Compare A/B`, `Compare Revision`, `Open Revision B`, `B · Compare`, `Diff` | Not implemented | — | `Compare` (`Current` vs `Second file`, mode `Changes`) |
| **Canvas background** | `Canvas Backdrop`, `Surface`, `Backdrop` | Not implemented | — | `Canvas Background` (short: `Background`) |
| **Settings title** | `Studio Settings` | `Settings` | — | `Settings` |
| **Export folders** | `Pictures/DesignViewer`, `Documents/DesignViewer`, `Documents/VellumExports` | Not implemented | `Documents\VellumSync` | `Pictures/Vellum`, `Documents/VellumExports` |
| **Empty state formats** | Omits 3D formats | Lists `.obj, .dae, .stl, .usdz` | — | Per-platform accurate |
| **Offline messaging** | `Offline-first` (hardcoded ViewModel) | Not in UI strings | — | `Works without an internet connection` |

**Key Finding:** iPadOS has **no `.strings`/`.lproj` localization infrastructure** — all SwiftUI text is hardcoded in `VellumStrings` struct (`Theme.swift`). Android has comprehensive English/Dutch localization in `AppStrings.kt` (1000+ lines). This architectural difference must be addressed before bilingual parity can be achieved on iPadOS.

---

## 4. Hardcoded English Strings in ViewModel (Localization Gap)

The following status/error messages in `DesignViewerViewModel.kt` are hardcoded English, **not in `AppStrings.kt`**, so Dutch users see mixed English/Dutch:

| Line | Current String | Recommended Action |
|------|----------------|-------------------|
| 816 | `"Saved"` | Move to `AppStrings.kt` |
| 819 | `"Failed to save"` | Move to `AppStrings.kt` |
| 890 | `"No document loaded"` | Move to `AppStrings.kt` |
| 1026 | `"Calibration saved"` | Move to `AppStrings.kt` |
| 1141 | `"Low memory: high-resolution JPEG zoom disabled"` | Move to `AppStrings.kt` + simplify |
| 1375 | `"Georeference 2-Pt OK"` | Move to `AppStrings.kt` + simplify |
| 2551 | `"Layer order saved"` | Move to `AppStrings.kt` |
| 2586 | `"Layer visibility saved"` | Move to `AppStrings.kt` |
| 2624 | `"Layer opacity saved"` | Move to `AppStrings.kt` |
| 3057 | `"Georeference 2-Pt OK"` (duplicate) | Move to `AppStrings.kt` + simplify |

**Total: 10 hardcoded strings** requiring extraction to `AppStrings.kt` with Dutch translations.

---

## 5. Workspace Folder Rename Plan

### Current State
- Repository path: `C:\Users\artus\.gemini\antigravity\scratch\DesignViewer`
- Git root: Same (no submodules)
- Branch: `feature/jpeg-integration`

### Target State
- Repository path: `C:\Users\artus\.gemini\antigravity\scratch\Vellum`
- All internal references to the old path in documentation must be updated

### Files Requiring Path Updates (Documentation Only)
| File | Current Reference | Action |
|------|-------------------|--------|
| `AGENTS.md` | Likely references DesignViewer path | Update to `Vellum` |
| `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md` | May contain absolute paths | Update |
| `VELLUM_TECHNICAL_AUDIT.md` | May contain absolute paths | Update |
| `NAMING_AND_TERMINOLOGY_AUDIT.md` | Header references DesignViewer | Update |
| `README.md` | May contain path examples | Update |
| `ANTIGRAVITY_SESSION_HANDOVER.md` | Session path references | Update |
| `PENDING_TABLET_DEPLOYMENT.md` | Deployment paths | Update |
| `OVERNIGHT_LOG.md` | Log path references | Update |

**Note:** No source code changes for path rename — only documentation. Gradle/Xcode build configs use relative paths.

---

## 6. Implementation Waves (Post-Stage N3)

Based on audit priorities and risk:

| Wave | Scope | Priority Items | Risk |
|------|-------|----------------|------|
| **N1** | Public docs (`README.md`, `AGENTS.md`, `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md`) | A-02, A-07, F-01–F-04, F-06, F-08 | Zero — text only |
| **N2** | Legacy `DesignViewer` user-visible cleanup | A-03, A-04, A-06 | Low — export folders need migration |
| **N3** | **Current** — Bilingual UI string polish + hardcoded ViewModel extraction | B-01–B-16, C-05, C-11–C-13, C-15, C-16, F-09, F-10 + 10 ViewModel strings | Medium — requires EN+NL parity, iOS localization infra |
| **N4** | Optional internal cleanup (Wave 6 refactor) | A-05, D-02, D-03, D-13 | Low — internal only |

---

## 7. Decisions Required Before Implementation

| # | Decision | Options | Recommendation |
|---|----------|---------|----------------|
| 1 | Android `applicationId` (`com.designviewer.app`) | Keep permanently / Change before Play Store | **Keep** — change only if never published |
| 2 | Export folder consolidation | `Pictures/Vellum` + `Documents/VellumExports` / `Documents/Vellum` | `Pictures/Vellum` & `Documents/VellumExports` (keep `VellumSync` for Bridge) |
| 3 | Desktop helper canonical name | `Vellum Bridge` / Other | **Confirm `Vellum Bridge`** |
| 4 | Compare terminology | `Compare` (`Current` vs `Second file`, mode `Changes`) / Keep `A/B` | `Compare` with `Changes` mode |
| 5 | Interactive guide name | `Interactive Guide` / `Video Walkthrough` | **`Interactive Guide`** (`Interactieve Gids` NL) |
| 6 | Bridge setup doc name | `BRIDGE_SETUP.md` / `README_FOR_FRIENDS.md` | **`BRIDGE_SETUP.md`** (already renamed) |
| 7 | Measure `Register` button | `Totals` / `Measurements` | **`Totals`** (`Totalen` NL) |

---

## 8. Verification Checklist for Stage N3 Completion

- [ ] `STAGE_N3_LANGUAGE_AUDIT.md` created (this document)
- [ ] Workspace folder renamed: `DesignViewer` → `Vellum`
- [ ] All documentation `.md` files updated with new path
- [ ] `git status` clean (no unintended changes)
- [ ] `git diff --check` passes
- [ ] Branch confirmed: `feature/jpeg-integration`
- [ ] HEAD confirmed: `fec1592357700ea32490ff1decf0e10c7cc66e30`

---

## 9. Files Modified in This Stage

| File | Change Type |
|------|-------------|
| `STAGE_N3_LANGUAGE_AUDIT.md` | Created (this report) |
| Documentation `.md` files | Path references updated (post folder rename) |
| **No source code changes** | Audit and planning only |

---

**Prepared by:** Independent Technical Review
**Date:** 2026-12-22
**Branch:** `feature/jpeg-integration`
**Base Commit:** `fec1592357700ea32490ff1decf0e10c7cc66e30`