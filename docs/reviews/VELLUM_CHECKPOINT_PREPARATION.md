# Vellum — Development Checkpoint Preparation

**Date:** 2026-12-23  
**Repository:** `C:\Users\artus\.gemini\antigravity\scratch\Vellum`  
**Branch / `HEAD`:** `feature/jpeg-integration` @ `651cd6aa99d9f627e41c43f958dd58b08183028c`  
**Mode:** Read-only Git and change-set analysis (zero edits to source, staging, or history).

---

## 1. Complete Inventory (`63` `git status --short` entries)

- **Staged + unstaged (`1`):**
  - `RM companion/README_FOR_FRIENDS.md -> companion/BRIDGE_SETUP.md` (rename staged; N1 wording edit unstaged)
- **Unstaged modified (`24`):**
  - Docs (`2`): `AGENTS.md`, `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md`
  - Android (`22`): `app/src/main/AndroidManifest.xml`, `MainActivity.kt`, `BatchExporter.kt`, `DocumentLoader.kt`, `PngExporter.kt`, `ReviewReportExporter.kt`, `CanvasDomainOps.kt`, `DesignFormat.kt`, `DocumentModels.kt`, `ProjectIntelligence.kt`, `ScaleDetector.kt`, `ToolModels.kt`, `DesignViewerApp.kt`, `DesignViewerViewModel.kt`, `FloatingTopChrome.kt`, `ProgramBadges.kt`, `ZoomableCanvas.kt`, `HomeFileCards.kt`, `HomeScreen.kt`, `AppStrings.kt`, `Theme.kt`, `SimpleImageViewerPane.kt`
- **Untracked (`38`):**
  - JPEG source & tests (`6`): `app/src/main/java/com/designviewer/app/android/JpegImageDecoder.kt`, `app/src/main/java/com/designviewer/app/model/ImageTransformMath.kt`, `app/src/test/java/com/designviewer/app/ImageTransformMathTest.kt`, `app/src/test/java/com/designviewer/app/JpegPhase2ATest.kt`, `app/src/test/java/com/designviewer/app/JpegScaleAndLoupeRegressionTest.kt`, `app/src/androidTest/java/com/designviewer/app/JpegPhase2BInstrumentedTest.kt`
  - Review reports (`12`): `docs/reviews/*.md` (all untracked review reports created before this file)
  - Top-level audit/handover docs (`4`): `ANTIGRAVITY_SESSION_HANDOVER.md`, `NAMING_AND_TERMINOLOGY_AUDIT.md`, `STAGE_N3_LANGUAGE_AUDIT.md`, `VELLUM_TECHNICAL_AUDIT.md`
  - Public PR #2 copies (`12`): `README.md` (`177`-line diff vs `origin/main` from N1 wording), `LICENSE` (`27`-line diff vs `origin/main`), `docs/screenshots/*.png` (`10` PNGs vs `8` on `origin/main`)
  - Unrelated brief (`1`): `CLAUDE_FOR_OSS_APPLICATION_BRIEF.md` (`36,914` bytes)
  - Generated logs (`2`): `gradle_compile_output.txt` (`3,038` bytes), `gradle_test_output.txt` (`3,038` bytes)
  - Binary backup (`1`): `Vellum_Backup/Vellum-iPadOS-IPA/Vellum-iPadOS.ipa` (`2,560,029` bytes)

*(N3C iPadOS localization & Bridge `errorCode` changes are **already committed** at `651cd6aa` and do not appear in `git status --short`.)*

---

## 2. Logical Grouping & Overlap Analysis

| Group | Files | Independently Committable? | Notes / Overlaps |
|-------|-------|----------------------------|------------------|
| **N1 Docs & Bridge setup** | `companion/BRIDGE_SETUP.md` (rename), `AGENTS.md`, `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md` | **Yes** | Must stage `companion/BRIDGE_SETUP.md` so the unstaged wording edit is included with the already-staged rename. |
| **Android (JPEG Phase 2A/2B + N2 + N3A)** | `22` modified + `6` new Android files | **Yes (as one atomic commit)** | Splitting N2, N3A, and JPEG Phase 2A/2B would require fragile hunk-level staging because `DesignViewerViewModel.kt`, `BatchExporter.kt`, `DocumentLoader.kt`, and `AppStrings.kt` overlap across them. Already verified together: `139/139` JVM tests, `5/5` API 35 emulator tests, `assembleRelease` green. |
| **N3C iPadOS localization** | Already at `HEAD` (`651cd6aa`) | N/A (already committed) | Verified by GitHub Actions Run `51210459042`. |
| **Audit / review / handover docs** | `4` top-level `.md` + `docs/reviews/*.md` | **Yes (optional)** | Safe to commit or keep untracked; zero code dependency. |
| **Public PR #2 files** | `README.md`, `LICENSE`, `docs/screenshots/*.png` | **No — exclude for now** | Already published on `origin/main` (`afce8d8`); committing them on `feature/jpeg-integration` risks add/add merge conflicts when merging to `main`. |
| **Generated / binary / unrelated** | `Vellum_Backup/`, `gradle_compile_output.txt`, `gradle_test_output.txt`, `CLAUDE_FOR_OSS_APPLICATION_BRIEF.md` | **No — exclude** | 2.56 MB IPA binary, throwaway Gradle logs, and external brief do not belong in the code branch. |

---

## 3. Risks Checked

- **Large binary:** `Vellum_Backup/Vellum-iPadOS-IPA/Vellum-iPadOS.ipa` (`2.56 MB`) — **exclude**.
- **Generated logs:** `gradle_compile_output.txt`, `gradle_test_output.txt` — **exclude**.
- **Secrets / credentials:** None present in `git status --short`; `keystore/`, `keystore.properties`, `*.jks`, `.env*`, `*.p12`, `*.key` are gitignored.
- **Staged + unstaged dependency:** `RM companion/README_FOR_FRIENDS.md -> companion/BRIDGE_SETUP.md` has unstaged N1 edits on top of the staged rename — stage `companion/BRIDGE_SETUP.md` cleanly in Commit 1 so both land together.
- **Unfinished work:** `SimpleImageViewerPane.kt` is missing `highResRegion` / `onViewportSettled` forwarding (see Section 5), but the current code is stable, builds cleanly, and passes all `139/139` unit tests.

---

## 4. Recommended Checkpoint Strategy (2 Required + 1 Optional Local Commits)

1. **Commit 1 — `Checkpoint Stage N1 Bridge setup rename and project docs`** (`3` files)
   - `companion/README_FOR_FRIENDS.md` → `companion/BRIDGE_SETUP.md` (stage updated `companion/BRIDGE_SETUP.md` to include the unstaged wording edits)
   - `AGENTS.md`
   - `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md`
   - *Validation:* `git diff --cached --check`, `git diff --cached --name-only` (exactly 3 paths).

2. **Commit 2 — `Checkpoint Android JPEG Phase 2A/2B, N2 exports, and N3A localization`** (`28` files)
   - All `22` modified files under `app/src/main/` + the `6` new files (`JpegImageDecoder.kt`, `ImageTransformMath.kt`, `ImageTransformMathTest.kt`, `JpegPhase2ATest.kt`, `JpegScaleAndLoupeRegressionTest.kt`, `JpegPhase2BInstrumentedTest.kt`).
   - *Validation:* `git diff --cached --check`, confirm `139/139` `testDebugUnitTest` + `assembleRelease` already green.

3. **Commit 3 (Optional) — `Add project audit, review, and handover documentation`**
   - `ANTIGRAVITY_SESSION_HANDOVER.md`, `NAMING_AND_TERMINOLOGY_AUDIT.md`, `STAGE_N3_LANGUAGE_AUDIT.md`, `VELLUM_TECHNICAL_AUDIT.md`, and `docs/reviews/*.md` (including this report).
   - *Validation:* `git diff --cached --check`.

**Explicitly excluded (`16` entries):** `Vellum_Backup/`, `gradle_compile_output.txt`, `gradle_test_output.txt`, `CLAUDE_FOR_OSS_APPLICATION_BRIEF.md`, `README.md`, `LICENSE`, `docs/screenshots/*.png`.

---

## 5. Separate Investigation — JPEG Phase 2C (High-Res Tiles & Tile-Aware Loupe)

- **What already exists:**
  - `JpegImageDecoder.kt` already implements `MAX_BASE_DIM_PX = 2560`, `MAX_TILE_DIM_PX = 1800`, `JpegSession`, and `decodeRegionTile(...)`.
  - `DesignViewerViewModel.kt:1091` already implements `onViewportSettled(bounds)` and writes `state.highResRegion`.
- **What is missing:**
  - `SimpleImageViewerPane.kt` (and its call site in `DesignViewerApp.kt:665`) does **not** accept or forward `highResRegion` or `onViewportSettled` to `ZoomableCanvas`.
- **User-observable problem:**
  - Because `onViewportSettled` is never wired for JPEGs, zooming 4×–8× into large architectural drawings (>2560 px) stretches the 2560 px base bitmap instead of loading sharp 1800 px region tiles.
- **Verdict:**
  - **Wiring `highResRegion` + `onViewportSettled` in `SimpleImageViewerPane.kt` & `DesignViewerApp.kt`:** **Necessary** — tiny wiring change (~15 lines) that activates already-written tile decoding.
  - **Tile-aware loupe sampling:** **Optional** — current loupe is already manually confirmed working on Galaxy Tab S10+; only add it if loupe blur at high zoom is actually observed after tile wiring.
