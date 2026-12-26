# Vellum — Antigravity Session Handover (N3C Phase 2 Integrated → Ready for N3D)

> **Last Updated:** 2026-12-23  
> **Repository Root:** `C:\Users\artus\.gemini\antigravity\scratch\Vellum`  
> **GitHub Repository:** `https://github.com/Artush64/Vellum` (public)  
> **Purpose:** Complete, self-contained session handover. **Stage N3C Phase 2 is now integrated into `feature/jpeg-integration` @ `651cd6aa99d9f627e41c43f958dd58b08183028c` (`--ff-only`).** See **[Stage N3C Phase 2 Integration Complete — December 23, 2026](#stage-n3c-phase-2-integration-complete--december-23-2026)** at the bottom for the latest verified state.

---

## 1. Project Overview & Preserved Strategic Decisions

- **Vellum** (Gradle project `DesignViewer`, Android `applicationId = "com.designviewer.app"`) is an offline-first design and architecture review app for large tablets.
- **Primary target device:** **Samsung Galaxy Tab S10+** (`SM-X820`, serial `R5GLB2DYTLJ`, Android 17 / API 37, `1752×2800`, `320 dpi`, `120 Hz`, S Pen).
- **Product model:** Freemium (offline-first free core; Pro subscription later; local documents always remain accessible without subscription).
- **Platforms & scope rules:**
  - **Android-first** for JPG/JPEG integration (Phase 2).
  - **iPadOS (`iosApp/`)** is **Vellum for iPad (in early development)** — not a companion product; Android is simply planned for release first. iPadOS localization (Stage N3C) is isolated on `validate/n3c-phase1` / `validate/n3c-phase2`, leaving `feature/jpeg-integration` untouched for iPadOS source code.
  - **AI Project Assistant:** Intentionally **deferred** ("Coming soon"). Do not re-enable canvas AI UI.
  - **Obsidian integration:** Deferred (Markdown export only when planned later, Wave 9).
  - **Reuse existing engines:** Reuse existing Scale Calibration (`ScaleCalibration`, `ToolBottomBars`) and measurement (`MeasureLine`, `MeasureShape`, `SavedMeasurement`, `ProjectDataStore`) systems. **Do NOT build a second calibration or measurement engine.**
  - **No unrelated UI redesign** during Phase 2.
  - **Preserve existing format behavior:** PDF, AI, PSD, TIFF, SVG, INDD, IDML, and 3D must remain unchanged.
  - **Preserve Wave 5A.1 security hardening** and leave `.github/workflows/ios-build.yml` untouched.
- **CodeRabbit CLI (WSL):** Installed and verified at `/home/artus/.local/bin/coderabbit` (`v1.20261221.1`), authenticated as `Artush64` (`provider: github`, `region: us`, matching the hosted `coderabbit_coderabbit` MCP connection).
- **Wave 5A.1 Status:** **Completed & merged into `origin/main`** via PR #1 (`fec1592357700ea32490ff1decf0e10c7cc66e30`, merged `2026-12-21T21:30:11Z`). Both Android and iPadOS CodeRabbit CLI reviews returned `0` findings; GitHub Actions `macos-15` run `50900624576` succeeded (`xcodegen generate`, `VellumTests` including `KeychainTransactionTests` and `SvgSecurityTests`, unsigned Release `iphoneos` build, `Vellum-iPadOS-IPA` upload).
- **Longer-Term Roadmap (Sequence Only — Do Not Start):**
  - Wave 5A.1 *(done & merged)* → JPG/JPEG Integration Phase 2 *(in progress on `feature/jpeg-integration`)* → Wave 5B (CI/XCTest expansion) → Wave 5C (iPadOS core reliability) → Wave 6 (Android ViewModel decomposition) → Wave 7 (UI/UX redesign) → Wave 8 (Free/Pro architecture) → Wave 9 (Obsidian Markdown export) → Wave 10 (Store release & monetization) → Wave 11 (Future cloud & AI research).

---

## 2. Exact Live Git State (Verified Facts)

- **Current branch:** `feature/jpeg-integration` (tracks `origin/main`)
- **`HEAD`:** `fec1592357700ea32490ff1decf0e10c7cc66e30` (`Wave 5A.1: Cross-platform Bridge security hardening, transactional Keychain, SVG security and XCTest CI`)
- **Base commit / `origin/main`:** `afce8d8ae67a74c59a45331d3463aef890999dc5` *(PR #2: README, MIT LICENSE, and screenshots; local `feature/jpeg-integration` is based on `fec1592357700ea32490ff1decf0e10c7cc66e30`)*
- *Note: The live Dec 23 Git/worktree snapshot in **[Mandatory Session Handover Snapshot — December 23, 2026](#mandatory-session-handover-snapshot--december-23-2026)** supersedes the earlier Dec 22 working-tree counts below.*
- **Local `main`:** `0e0a597108a2b2375455b128c8bbf99ba2137790` *(untouched — do not modify directly)*
- **`validate/wave-5a1` / `origin/validate/wave-5a1`:** `4659fef9ea92f0ed7ce1e49db9508af2ebd1a74d`
- **Commits made on `feature/jpeg-integration`:** **`0`** (all Phase 2A + N3A + FCC optimization changes are uncommitted in the working tree)
- **Staged changes:** **`0`**
- **Unstaged diff stat (`git --no-pager diff --stat`):** `23 files changed, 2144 insertions(+), 94 deletions(-)`
- **Whitespace check:** `git diff --check` → exit `0` (`DIFF_CHECK_EXIT=0`)
- **Null-assertion check (`app/src/main/java`):** `MAIN_BANG_ASSERTIONS=0`

### Exact `git status --short`

```text
 M AGENTS.md
 M VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md
 M app/src/main/AndroidManifest.xml
 M app/src/main/java/com/designviewer/app/MainActivity.kt
 M app/src/main/java/com/designviewer/app/android/BatchExporter.kt
 M app/src/main/java/com/designviewer/app/android/DocumentLoader.kt
 M app/src/main/java/com/designviewer/app/android/PngExporter.kt
 M app/src/main/java/com/designviewer/app/android/ReviewReportExporter.kt
 M app/src/main/java/com/designviewer/app/model/CanvasDomainOps.kt
 M app/src/main/java/com/designviewer/app/model/DesignFormat.kt
 M app/src/main/java/com/designviewer/app/model/DocumentModels.kt
 M app/src/main/java/com/designviewer/app/model/ProjectIntelligence.kt
 M app/src/main/java/com/designviewer/app/ui/DesignViewerApp.kt
 M app/src/main/java/com/designviewer/app/ui/DesignViewerViewModel.kt
 M app/src/main/java/com/designviewer/app/ui/canvas/FloatingTopChrome.kt
 M app/src/main/java/com/designviewer/app/ui/components/ProgramBadges.kt
 M app/src/main/java/com/designviewer/app/ui/home/HomeFileCards.kt
 M app/src/main/java/com/designviewer/app/ui/home/HomeScreen.kt
 M app/src/main/java/com/designviewer/app/ui/i18n/AppStrings.kt
 M app/src/main/java/com/designviewer/app/ui/theme/Theme.kt
 M app/src/main/java/com/designviewer/app/ui/viewers/SimpleImageViewerPane.kt
RM companion/README_FOR_FRIENDS.md → companion/BRIDGE_SETUP.md
?? ANTIGRAVITY_SESSION_HANDOVER.md
?? CLAUDE_FOR_OSS_APPLICATION_BRIEF.md
?? LICENSE
?? NAMING_AND_TERMINOLOGY_AUDIT.md
?? README.md
?? STAGE_N3_LANGUAGE_AUDIT.md
?? VELLUM_TECHNICAL_AUDIT.md
?? Vellum_Backup/
?? app/src/androidTest/java/com/designviewer/app/JpegPhase2BInstrumentedTest.kt
?? app/src/main/java/com/designviewer/app/android/JpegImageDecoder.kt
?? app/src/main/java/com/designviewer/app/model/ImageTransformMath.kt
?? app/src/test/java/com/designviewer/app/ImageTransformMathTest.kt
?? app/src/test/java/com/designviewer/app/JpegPhase2ATest.kt
?? docs/screenshots/01-home.png
?? docs/screenshots/02-projects.png
?? docs/screenshots/03-pdf-viewer.png
?? docs/screenshots/04-layers-base.png
?? docs/screenshots/04-layers.png
?? docs/screenshots/05-sketch-review.png
?? docs/screenshots/06-measurement.png
?? docs/screenshots/07-3d-viewer.png
?? docs/screenshots/08-psd-viewer.png
?? docs/screenshots/09-settings.png
?? gradle_compile_output.txt
?? gradle_test_output.txt
```

> **Preserved Untracked Items (Do NOT delete, move, overwrite, stage, or commit):**
> - `ANTIGRAVITY_SESSION_HANDOVER.md` — This handover document.
> - `VELLUM_TECHNICAL_AUDIT.md` — Read-only technical audit.
> - `Vellum_Backup/` — Pre-existing local backup directory.
> - `app/src/test/java/com/designviewer/app/JpegPhase2ATest.kt` — Phase 2A unit tests.
> - `app/src/main/java/com/designviewer/app/android/JpegImageDecoder.kt` — Phase 2B JPEG decoder.
> - `app/src/main/java/com/designviewer/app/model/ImageTransformMath.kt` — Phase 2B EXIF/rotation math.
> - `app/src/test/java/com/designviewer/app/ImageTransformMathTest.kt` — Phase 2B math tests.
> - `app/src/androidTest/java/com/designviewer/app/JpegPhase2BInstrumentedTest.kt` — Phase 2B instrumented tests.
> - All `docs/screenshots/*.png` — UI reference screenshots.
> - `gradle_compile_output.txt`, `gradle_test_output.txt` — Build logs.

---

## 3. Completed Implementation — Phase 2A (Uncommitted)

1. **JPEG format detection & signature validation (`DesignFormat.kt`):**
   - Added `DesignFormat.JPEG("jpg", "JPG", "JPEG Image")`.
   - Added `"jpg", "jpeg" -> JPEG` in `fromExtension()`.
   - Added `hasJpegSignature(headerBytes: ByteArray)` checking `FF D8 FF` (`size >= 3`).
   - Checked `hasJpegSignature()` in `fromFileNameOrBytes()` after `fromExtension()`.

2. **Document model (`DocumentModels.kt`):**
   - Added `JpegDocument(filePath, fileSizeBytes, rawWidth, rawHeight, uprightWidth = rawWidth, uprightHeight = rawHeight, exifOrientation = 1)`.
   - Added `LoadedDesignDocument.Jpeg(fileName, document)` with `format = DesignFormat.JPEG`.

3. **Android `ACTION_VIEW` & SAF (`AndroidManifest.xml`):**
   - Added `image/jpeg`, `image/jpg` MIME types.
   - Added `.*\\.jpg`, `.*\\..*\\.jpg`, `.*\\.JPG`, `.*\\.jpeg`, `.*\\..*\\.jpeg`, `.*\\.JPEG` `pathPattern` entries.
   - SAF `OpenDocument` in `MainActivity.kt` already uses `arrayOf("*/*")` and persists URI permissions.

4. **Streaming import into managed cache (`DocumentLoader.kt`, `MainActivity.kt`):**
   - Validates `hasJpegSignature(headerSlice)` before writing.
   - Streams JPEG directly to `cacheDir/jpeg_doc_*.jpg` (never calling `input.readBytes()`).
   - Inspects bounds with `BitmapFactory.Options().apply { inJustDecodeBounds = true }`, requires `outWidth > 0 && outHeight > 0`, and deletes `tempFile` in `catch` on any failure.
   - Added `name.startsWith("jpeg_doc_")` to `MainActivity.cleanupStaleCacheFiles()`.

5. **Minimal viewer, UI & export integration (all modified files):**
   - `CanvasDomainOps.kt`: file size estimate for `LoadedDesignDocument.Jpeg`.
   - `ProjectIntelligence.kt`: `effectiveBytes` + File Info inspector section (`uprightWidth × uprightHeight px`, `JPEG`, `EXIF`, size).
   - `BatchExporter.kt`: sampled JPEG decode (`<= 2560 px`) with `try/finally { recycle() }`.
   - `FloatingTopChrome.kt`, `ProgramBadges.kt`, `HomeFileCards.kt`, `HomeScreen.kt`, `Theme.kt`: `"JPEG"`/`"JPG"` badge (reusing raster mountain+sun emblem, color `0xFFF2994A`), Home filter chip, and format resolution.
   - `SimpleImageViewerPane.kt`, `DesignViewerApp.kt`, `DesignViewerViewModel.kt`: routes `LoadedDesignDocument.Jpeg` to `SimpleImageViewerPane` using `simpleImageBitmap` (minimal Phase 2A sampled decode `<= 2560 px` in `openUri` and `openRevisionB`).

6. **Unit tests (`JpegPhase2ATest.kt` — 6 tests):**
   - `jpegExtensionDetectionCoversCaseAndMultiDotNames`
   - `jpegMagicByteDetectionWorksWithoutExtension`
   - `invalidAndCorruptSignaturesAreRejected`
   - `jpegDocumentModelAndInspectorReportExposeExpectedMetadata`
   - `documentIdentityProducesStableDistinctFingerprintsForJpegBytes`
   - `existingFormatDetectionRegressionsRemainIntact`

---

## 4. Verified Test Results vs. Unverified Claims

### Verified on Current Working Tree
- **Android JVM Unit Tests (`.\gradlew.bat testDebugUnitTest --no-daemon`):**
  - `BUILD SUCCESSFUL in 24s` (first run), subsequent runs UP-TO-DATE
  - **JUnit XML verified directly on disk (`app\build\test-results\testDebugUnitTest\*.xml`):**
    **`XML_SUITES=26 TESTS=119 FAIL=0 ERR=0 SKIP=0`**
    (`TEST-com.designviewer.app.JpegPhase2ATest.xml`: 6/6 passed, timestamp `2026-12-21T21:48:17`; `TEST-com.designviewer.app.ImageTransformMathTest.xml`: 8 EXIF orientation tests passed)
- **Android Debug Build (`.\gradlew.bat assembleDebug --no-daemon`):**
  - `BUILD SUCCESSFUL in 58s`
- **Static checks:** `MAIN_BANG_ASSERTIONS=0` across `app/src/main/java`; `git diff --check` → exit `0`.

### Not Yet Verified (Do NOT Claim as Passed)
- `DocumentLoader.loadFromUri()` streaming, bounds check, and temp-file cleanup against real Android `ContentResolver`/`BitmapFactory` (JVM tests stub Android framework calls).
- Android instrumentation / emulator tests for JPEG (`connectedDebugAndroidTest` not yet run for Phase 2A/2B).
- Full Release APK/AAB build (`assembleRelease` / `bundleRelease`) for Phase 2A/2B.
- Physical Galaxy Tab S10+ (`R5GLB2DYTLJ`) validation (and post-Wave-5A.1 physical regression pass).
- Physical iPad runtime/Keychain/Bridge validation.

---

## 5. Independent Phase 2A Review Findings (ALL OPEN — Not Fixed Yet)

1. **`major` — Temporary `jpeg_doc_*.jpg` files leak during active sessions:**
   - `DocumentLoader` deletes `tempFile` on load failure, **but after a successful load**, `closeDocument()`, document replacement in `openUri()`, `onCleared()`, `openRevisionB()`, and `BatchExporter` do **not** yet delete `jpeg_doc_*.jpg` (they linger in `cacheDir` until the next cold start runs `cleanupStaleCacheFiles()`).
   - **Must fix in Phase 2B** via `activeJpegSession` cleanup (`closeDocument`, `openUri`, `onCleared`) and `try/finally` deletion in `openRevisionB()` and `BatchExporter`.

2. **`minor` — Temporary filename-based JPEG calibration:**
   - On `feature/jpeg-integration`, `openUri()` and `setCalibration()` still read/write calibration by `fileName` (`AppPreferences.getCalibrationForFile` / `saveCalibrationForFile`). Two different JPEGs with the same filename (`IMG_0001.jpg`) can temporarily share calibration during Phase 2A testing.
   - **Must fix in Phase 2D:** Use `docId`-only calibration storage (`scale_calibration_doc_<docId>`) for JPEG with **no fallback to `fileName`**. Keep existing `fileName`-based APIs completely untouched for PDF/AI/PSD/TIFF/SVG/INDD/IDML/3D.

3. **`minor` — `DesignFormat.fromFileNameOrBytes()` prioritizes extensions over magic bytes:**
   - `fromFileNameOrBytes("fake.jpg", pngHeader)` returns `DesignFormat.JPEG` because `fromExtension()` runs first. `DocumentLoader.loadFromUri()` catches the mismatch via `require(hasJpegSignature(headerSlice))`. Keep callers aware or add an explicit misleading-extension test.

4. **`info` — Uppercase multi-dot manifest pattern:**
   - `AndroidManifest.xml` mirrors existing patterns (`.*\\.jpg`, `.*\\..*\\.jpg`, `.*\\.JPG`), so an uppercase multi-dot `file://` URI without MIME (`PLAN.V2.JPG`) lacks `.*\\..*\\.JPG` (standard Android pickers provide `image/jpeg` MIME).

5. **Missing Phase 2A JVM tests:**
   - `ProgramBadges.formatFromName("JPG"/"JPEG")`, `shortFormatCode(DesignFormat.JPEG)`, `HomeFileCards.resolveHomeFormat()` for `.jpg`/`.jpeg`, and explicit misleading-extension pair (`"fake.jpg"` + PNG bytes → `hasJpegSignature == false`).

---

## 6. Phase 2B Implementation (Completed in This Session — Untracked Files)

### Coordinate Model (Three Explicit Spaces — Keep EXIF & User Rotation Separate)
1. **Canonical EXIF-upright document coordinates `(u, v) ∈ [0, 1]²`** with exact aspect ratio `docAspectRatio = uprightWidth.toFloat() / uprightHeight.toFloat()` (never from sampled bitmap dimensions). All persisted measurements, annotations, pins, calibration, and `HighResRegion` bounds live strictly here.
2. **User-rotated view-document coordinates `(ru, rv) ∈ [0, 1]²`** for `quarterTurns ∈ {0, 1, 2, 3}` (`0° / 90° / 180° / 270° CW`). Effective box aspect ratio swaps for `1/3` (`1f / docAspectRatio`). *(Applied in `ZoomableCanvas` during Phase 2C; math module created in Phase 2B.)*
3. **Screen pixel coordinates `(sx, sy)`**.

### Phase 2B Deliverables (Implemented)

1. **`app/src/main/java/com/designviewer/app/model/ImageTransformMath.kt`** *(pure Kotlin, JVM-testable)*:
   - All **8 EXIF orientations (`1..8`)**, including mirrored variants (`2, 4, 5, 7`):
     - `uprightDimensions(rawW, rawH, orientation)` (swaps W/H for `5, 6, 7, 8`).
     - Forward & inverse normalized transforms: `rawNormToUprightNorm`, `uprightNormToRawNorm`.
     - Forward & inverse discrete pixel transforms: `rawPxToUprightPx`, `uprightPxToRawPx`.
     - `uprightNormRectToRawCropRect(...)` (transform all 4 corners, `floor`/`ceil`, clamp to valid `[0..rawW] × [0..rawH]`).
     - `rawCropRectToUprightNormRect(...)` (re-project the actual clamped integer `Rect` forward to `[actualUL, actualUT, actualUR, actualUB]` to prevent sub-pixel seam drift).
   - User rotation helpers (`rotatedAspectRatio`, `docToRotated`, `rotatedToDoc`).

2. **`app/src/main/java/com/designviewer/app/android/JpegImageDecoder.kt`** *(Android I/O)*:
   - Bounds-first inspection (`inJustDecodeBounds = true`) + `android.media.ExifInterface` (`1..8`).
   - Sampled base decode capped at **`MAX_BASE_DIM_PX = 2560`** (`ARGB_8888`).
   - `BitmapRegionDecoder` tile decode capped at **`MAX_TILE_DIM_PX = 1800`** (`ARGB_8888`), matching `AiPdfRenderer`.
   - Exact EXIF `Matrix` applied **only** to capped base bitmap / small tile crop (never full-res rotation). Recycle private intermediate raw bitmap immediately when `transformed !== decoded`.
   - Dedicated `JpegSession` wrapper holding `decoder`, `decoderLock = Any()`, `tempFile`, `@Volatile closed`, `@Volatile regionDecodeDisabled`:
     - Guard every `decodeRegion()` call with `synchronized(decoderLock)`.
     - **Never allow a new decode to start after `closed == true`**.
     - Check `isActive` before acquiring the lock AND after `decodeRegion()` returns (recycle private tile immediately if superseded/cancelled before emitting).
     - **Never block the main thread** waiting for an active native decode when closing (`closeAsync` on `Dispatchers.IO`; in `onCleared()`, close directly on a non-cancellable path since `viewModelScope` is already cancelled).
     - Safe fallback for progressive/unsupported JPEGs (`IOException`, `IllegalArgumentException`, `IllegalStateException`) → set `regionDecodeDisabled = true`, clear `highResRegion = null`, keep base bitmap displayed.
     - **Explicit `OutOfMemoryError` handling** (NEVER hide inside `runCatching` or misreport as corrupt image):
       - Tile OOM: evict caches (`aiBitmapCache`, `navigatorThumbCache`, `thumbnailStore`), set `regionDecodeDisabled = true`, clear `highResRegion = null`, keep valid base bitmap, show low-memory status message.
       - Base OOM: evict caches, retry **once** at `1280 px`, otherwise surface explicit OOM error message.

3. **Strict Bitmap Ownership Rule (Do NOT Violate):**
   - **NEVER call `Bitmap.recycle()` on any bitmap emitted to `ViewerUiState`** (`simpleImageBitmap`, `highResRegion.imageBitmap`, compare bitmaps) — Compose / RenderThread draws asynchronously and recycling causes fatal `Canvas: trying to use a recycled bitmap` crashes.
   - Recycle **only** private intermediate bitmaps not yet emitted to UI state.
   - **Do not claim a `~43 MB` total RAM ceiling** — realistic single-JPEG budget is `~33–39 MB` JPEG-owned CPU bitmaps, `~70–95 MB` single-view process PSS (with GPU textures + region decoder index), and `~150–230 MB` transient worst-case PSS (with EXIF transient copy + Compare mode + existing caches; `android:largeHeap="true"`).

4. **Temp-file & lifecycle cleanup across ALL paths (TO BE INTEGRATED):**
   - `DocumentLoader.kt`: update to read EXIF orientation via `JpegImageDecoder` / `ExifInterface` and populate `uprightWidth`, `uprightHeight`, `exifOrientation`.
   - `DesignViewerViewModel.kt`:
     - Manage `activeJpegSession`.
     - Wire JPEG `onViewportSettled()` tile decode with `decoderLock` + stale check.
     - Clean up `activeJpegSession` in `closeDocument()` (also add `tileRenderJob?.cancel()`), `openUri()` replacement, and `onCleared()` (non-cancellable cleanup — do NOT rely on `viewModelScope.launch` in `onCleared()`).
     - In `onTrimMemory(level)` (forwarded from `MainActivity.onTrimMemory`): add `tileRenderJob?.cancel()` and `highResRegion = null`.
     - In `openRevisionB()`: delete temp `jpeg_doc_*.jpg` in `finally` after decoding `bmpB`.
     - Set `ViewerUiState.canvasAspectRatio` to exact `uprightWidth.toFloat() / uprightHeight.toFloat()` for `LoadedDesignDocument.Jpeg`.
   - `BatchExporter.kt`: delete temp `jpeg_doc_*.jpg` in `finally` after exporting.

### Tests Added
- `app/src/test/java/com/designviewer/app/ImageTransformMathTest.kt` — 8 tests covering all EXIF orientations, round-trips, crop rect clamping.
- `app/src/androidTest/java/com/designviewer/app/JpegPhase2BInstrumentedTest.kt` — instrumented tests for real decoding/tiling/fallback/temp-file cleanup.

---

## 7. N3A Android Language Audit — **Complete (This Session)**

### What Was Done
- **483 English** and **483 Dutch** localization keys (verified parity via `StudioHardeningAndProTest`)
- **AppStrings constructor duplication fixed** — removed 11 erroneously duplicated keys from `data class AppStrings`:
  - `georeferenceOk`, `lowMemoryJpegZoomDisabled`, `beforeSnapshotUpdated`, `nothingRenderedToExport`, `nothingRenderedToShare`, `revisionBLoaded`, `layerFeatureInfo`, `failedToOpenDesignFile`, `failedToRenderPage`, `failedToUpdateLayerVisibility`, `exportFailed`
  - These keys remain in `UiPolishStrings` (with defaults) and are accessed via delegation (`val key get() = polish.key`)
  - `EnglishStrings` and `DutchStrings` instances provide correct values for all 11 new keys
- **Unit tests passed** (119 tests / 26 suites, 0 failures)
- **assembleDebug passed** (`BUILD SUCCESSFUL in 58s`)
- **git diff --check passed** (no whitespace issues)
- All P0/P1/P2 terminology changes from audit implemented in Android

### Files Modified for N3A
- `app/src/main/java/com/designviewer/app/ui/i18n/AppStrings.kt` — constructor cleanup + delegation + English/Dutch values
- `app/src/main/java/com/designviewer/app/ui/DesignViewerViewModel.kt` — uses 11 new localized strings (12 call sites verified)
- Export path files (`PngExporter.kt`, `ReviewReportExporter.kt`, `BatchExporter.kt`) — legacy `DesignViewer` paths unchanged (deferred)

---

## 8. PonyTail — **Installed & Active (This Session)**

### Installation
- **Version 4.8.4** (source: `https://github.com/DietrichGebert/ponytail`, commit `16f2980`)
- **Source:** `C:\Users\artus\.agents\skills\ponytail`
- **FCC Global:** `C:\Users\artus\.claude\skills\ponytail` (copied, verified identical via `diff -r`)
- **Antigravity Project:** `C:\Users\artus\.agents\skills\ponytail` (already present)

### Discovery & Activation
- **FCC:** Discovered automatically at session start from `~/.claude/skills/`. Available as `/ponytail` command with modes `lite|full|ultra`.
- **Antigravity:** Discovered from `.agents/skills/`. Verified via `bash .agents/skills/ponytail/scripts/verify.sh` → `PASS`.
- **No configuration file, no registration, no settings.json entry needed** — directory presence only.

### Role & Compatibility
- **Behavioral/minimalism skill** — governs *what you build* (YAGNI ladder, smallest correct diff), not *how context is managed*.
- **Not a context compressor** — does not intercept tool output, compress history, or modify the token pipeline. Any "token savings" are indirect (smaller implementations = less code to read/write).
- **No conflict with context-mode** — orthogonal layers:
  - context-mode = observation compression (raw bytes stay in sandbox)
  - PonyTail = generation constraint (ladder enforcement, completion gate)
- **Works alongside context-mode, claude-mem, graphify, superpowers** — all active simultaneously.

### Verification of Genuine Activation
```bash
# In a fresh FCC session:
/ponytail                    # Acknowledges mode (defaults to full)
/ponytail lite              # Sets lite mode

# Test task: "Add a caching layer to the user service"
# Expected full-mode response:
# → Suggests @lru_cache or functools.lru_cache instead of new cache class
# → References "Reuse → Standard library" ladder rung
# → Handoff: "[change] → skipped: custom cache class; add when measured hit-rate demands it"
```

---

## 9. Context-mode — **Preserved & Functional (Verified)**

### Configuration (Global `~/.claude/settings.json`)
- **Hooks:**
  - `PreToolUse`:
    - `Bash|Grep` → `graphify hook-guard search` (protects knowledge graph)
    - `Read|Glob` → `graphify hook-guard read` (protects knowledge graph)
    - `Bash` → `rtk hook claude` (token-optimized CLI proxy, cuts up to 90% bash output)
  - `SessionStart`:
    - `context-mode-cache-heal.mjs` (self-heals plugin cache after auto-update)
    - `impeccable hook` (prepares build session, 5s timeout)
  - `PostToolUse`:
    - `Edit|Write` → `impeccable hook` (immediate UI checks, 5s timeout)
  - `Stop`:
    - `impeccable hook` (design deep pass, 30s timeout)
- **Plugins enabled:**
  - `context-mode@context-mode` (knowledge-base context management)
  - `claude-mem@thedotmack` (persistent cross-session memory)
  - `superpowers@claude-plugins-official` (systematic debugging, planning, etc.)
  - `code-simplifier@claude-plugins-official` (reuse, simplification, efficiency reviews)
  - `codex@openai-codex` (OpenAI Codex CLI wrapper)
  - `skill-creator@claude-plugins-official` (skill development)
  - `claude-bughunter@elementalsouls` (security review)
- **Project-scoped (`.claude/settings.json`):**
  - Only `enabledPlugins: { "claude-bughunter@elementalsouls": true }`

### Verification
- `context-mode-cache-heal.mjs` runs at every `SessionStart` (visible in hook output)
- RTK hook rewrites `Bash` commands transparently (e.g., `git status` → `rtk git status`)
- No duplicate or redundant hooks detected
- No large documents auto-loaded (project instructions in `AGENTS.md` and `CLAUDE.md` are concise; large docs like `VELLUM_TECHNICAL_AUDIT.md` are not auto-included)

---

## 10. FCC Workflow Optimization (This Session)

### Findings
1. **No duplicate instructions** between `CLAUDE.md` (global, minimal: graphify + RTK) and `AGENTS.md` (project-scoped, comprehensive). Global intentionally minimal; project is authoritative.
2. **No unnecessary auto-loading** — large docs (`VELLUM_TECHNICAL_AUDIT.md`, `NAMING_AND_TERMINOLOGY_AUDIT.md`, `STAGE_N3_LANGUAGE_AUDIT.md`, `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md`) are not auto-included.
3. **Tool output already optimized** via RTK hook (90% bash output reduction).
4. **PonyTail discovered globally** — available in all FCC sessions.
5. **context-mode hooks functional** — cache heal runs at session start, RTK active on all Bash.
6. **No redundant tool calls** — graphify guard only on search/read, not on every tool.

### Changes Made
- **None** — FCC configuration already optimal. No hooks disabled, no settings changed.
- **Documentation updated** to reflect verified state (AGENTS.md, this file).

---

## 11. Recommended Implementation Order (Remaining Phases)

1. **Phase 2B Corrective Verification (Next):**
   - Integrate temp-file cleanup (`activeJpegSession` lifecycle) into `DocumentLoader.kt`, `DesignViewerViewModel.kt`, `BatchExporter.kt`
   - Run `.\gradlew.bat testDebugUnitTest --no-daemon`
   - Run `.\gradlew.bat connectedDebugAndroidTest --no-daemon` (API 35 emulator)
   - Run `.\gradlew.bat assembleDebug assembleRelease bundleRelease --no-daemon`

2. **Phase 2C:** `ZoomableCanvas.kt` unified 3-space rendering & pointer transforms (source image, tiles, annotations, measures, labels, pins, loupe, minimap, compare — **no** `graphicsLayer.rotationZ` on overlays so labels/pins stay upright), `SimpleImageViewerPane.kt` metadata + `HighResRegion` wiring, minimal 90° Rotate button in `ZoomPillAndMenu` visible **only** for `LoadedDesignDocument.Jpeg`.

3. **Phase 2D:** `AppPreferences.kt` `docId`-only JPEG calibration (`scale_calibration_doc_<docId>`, **no** `fileName` fallback) + per-`docId` view rotation persistence (`jpeg_rotation_doc_<docId>`). Keep all other formats on existing `fileName` APIs.

4. **Phase 2E:** Full validation (`testDebugUnitTest`, `connectedDebugAndroidTest` on API 35 emulator, `assembleDebug`/`assembleRelease`/`bundleRelease`, `0` `!!` scan, CodeRabbit CLI review, and manual physical Galaxy Tab S10+ checklist).

### Required Test Fixture Spec (Phase 2B–2E)
- Non-square **`1200 × 800`** JPEG with 4 distinct corner markers (**Top-Left: Red**, **Top-Right: Green**, **Bottom-Right: Blue**, **Bottom-Left: Yellow**) and a centered **400 px** calibration bar, encoded across **all 8 EXIF orientations (`1..8`)**.
- Larger **`6000 × 4000`** stress fixture for sampled base (`<= 2560 px`), tile (`<= 1800 px`), seam alignment, memory-pressure, and cleanup tests.
- Verify **actual decoded pixel positions**, not only mathematical round-trips.

---

## 12. Git Safety Rules & Exact Next Action

- **Stay on `feature/jpeg-integration`.**
- **Do NOT commit, push, merge, create a PR, delete branches, reset, or stash** without explicit user approval.
- **Preserve all untracked files:** `ANTIGRAVITY_SESSION_HANDOVER.md`, `VELLUM_TECHNICAL_AUDIT.md`, `Vellum_Backup/`, all Phase 2B untracked source/test files, all screenshots.
- **Exact uncertainties the next session should verify before coding Phase 2B cleanup:**
  1. Confirm `git rev-parse --abbrev-ref HEAD` is `feature/jpeg-integration` and `git status --short` matches Section 2.
  2. Read `DocumentLoader.kt`, `BatchExporter.kt`, `DesignViewerViewModel.kt` (`openUri`, `closeDocument`, `onViewportSettled`, `onTrimMemory`, `onCleared`, `openRevisionB`) briefly to confirm exact line context before editing.
- **Exact next action:** Begin **Phase 2B corrective verification** by integrating `activeJpegSession` lifecycle cleanup across `DocumentLoader.kt`, `DesignViewerViewModel.kt`, and `BatchExporter.kt`, running unit + instrumentation tests, and verifying `assembleDebug`/`assembleRelease`/`bundleRelease`.

---

## 13. FCC & Antigravity Quick-Start for Next Session

### FCC (Claude Code)
```bash
# New session automatically discovers PonyTail from ~/.claude/skills/ponytail
# Type to activate:
/ponytail full

# Verify context-mode:
# - SessionStart runs context-mode-cache-heal.mjs (visible in output)
# - RTK rewrites bash commands (try: git status)
```

### Antigravity
```bash
# From repo root:
cd C:\Users\artus\.gemini\antigravity\scratch\Vellum

# Verify PonyTail:
bash .agents/skills/ponytail/scripts/verify.sh
# → PASS: ponytail frontmatter, local links, and package integrity verified

# Verify graphify:
graphify query "JPEG integration status"
# → Returns scoped subgraph
```

### Build & Test (PowerShell 5.1)
```powershell
$env:JAVA_HOME = "$env:LOCALAPPDATA\Programs\jdk-17"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
Set-Location 'C:\Users\artus\.gemini\antigravity\scratch\Vellum'
.\gradlew.bat testDebugUnitTest --no-daemon
.\gradlew.bat assembleDebug --no-daemon
```

### Physical Device Deploy
```powershell
$adb = "$env:ANDROID_HOME\platform-tools\adb.exe"
& $adb -s R5GLB2DYTLJ install -r app\build\outputs\apk\debug\app-debug.apk
& $adb -s R5GLB2DYTLJ logcat -c
& $adb -s R5GLB2DYTLJ shell am force-stop com.designviewer.app
& $adb -s R5GLB2DYTLJ shell am start -n com.designviewer.app/.MainActivity
& $adb -s R5GLB2DYTLJ shell pidof com.designviewer.app
& $adb -s R5GLB2DYTLJ logcat -d -b crash
```

---

## Latest JPEG Fix Review — December 22, 2026

- **Branch / `HEAD`:** `feature/jpeg-integration` @ `fec1592357700ea32490ff1decf0e10c7cc66e30`
- **Final Verdict:** **PASS WITH CONDITIONS** (code & unit tests verified after 4 minimal P1 fixes; awaiting manual visual tablet confirmation).
- **Review Documents:**
  - FCC Review: [docs/reviews/JPEG_FIX_FCC_REVIEW.md](docs/reviews/JPEG_FIX_FCC_REVIEW.md)
  - Copilot Review: [docs/reviews/JPEG_FIX_COPILOT_REVIEW.md](docs/reviews/JPEG_FIX_COPILOT_REVIEW.md)
  - Consolidated Final Review: [docs/reviews/JPEG_FIX_FINAL_REVIEW.md](docs/reviews/JPEG_FIX_FINAL_REVIEW.md)
- **Files Changed (JPEG scale/loupe fixes + P1 review corrections):**
  - `app/src/main/java/com/designviewer/app/model/ScaleDetector.kt` (Pass 3 stepped 2-segment bar + `score < 0.58f` rejection floor)
  - `app/src/main/java/com/designviewer/app/model/ToolModels.kt` (`LoupeImageMapping`, `ToolMath.computeLoupeMapping`, span-based rounding fix, `ToolMath.clampLoupeCenterY`)
  - `app/src/main/java/com/designviewer/app/ui/components/ZoomableCanvas.kt` (wired `computeLoupeMapping` + `clampLoupeCenterY`)
  - `app/src/main/java/com/designviewer/app/ui/DesignViewerViewModel.kt` (`maxDim = 1600` bounding both width and height in `detectScaleBarOrRatio`)
  - `app/src/test/java/com/designviewer/app/JpegScaleAndLoupeRegressionTest.kt` (9 regression tests)
- **Verified Automated Results:**
  - `testDebugUnitTest`: **138/138 passed** across **28 suites** (`0` failures, `0` errors, `0` skipped)
  - `compileDebugAndroidTestKotlin`: **BUILD SUCCESSFUL**
  - `MAIN_BANG_ASSERTIONS=0`, `git diff --check` exit `0`
- **Release & Tablet Install (`SM-X820`, `R5GLB2DYTLJ`):**
  - `assembleRelease`: **BUILD SUCCESSFUL** (`2,539,934` bytes, file SHA-256 `a4630a244213dca44300ce804df0d5ade6202816d4599b827209388fb9939f1f`)
  - Signing cert SHA-256 matched exactly (`6944d9bea9cf5941a73e8c5d8bf2cd1111c866480ace9748399fba3104df52b8`)
  - Installed in-place via `adb install -r` (`Success`, `firstInstallTime=2026-12-22 00:56:07` preserved, `lastUpdateTime=2026-12-22 22:33:50`, `APP_PID=9915`, `CRASH_BUFFER=(empty)`)
- **Manual Tablet Visual Checks Still Awaiting User Confirmation** (`/sdcard/Download/Oodi_long_section_1_no_text_1-200.jpg`):
  1. Scale finder detects the bottom-right `0 — 5 — 10` scale bar accurately.
  2. Measurement magnifier tracks the finger accurately (zoomed and panned).
  3. Magnifier behaves cleanly near all 4 image edges (and short viewports).
  4. Same magnifier accuracy on PDF (`sample_multipage.pdf`).
- **Remaining Phase 2B / 2C Tasks (Not Started):**
  - Phase 2B corrective verification (cancellation-race + corrupt-JPEG instrumentation test + API 35 emulator run).
  - Phase 2C (`SimpleImageViewerPane.kt` `highResRegion` / `onViewportSettled` wiring + loupe sampling from `highResRegion` when zoomed onto a JPEG tile).
  - Then proceed to N3C (iPadOS localization architecture) and N3D (cross-platform terminology audit).

---

## JPEG Phase 2B Final Verification — December 22, 2026

- **Branch / `HEAD`:** `feature/jpeg-integration` @ `fec1592357700ea32490ff1decf0e10c7cc66e30`
- **Final Verdict:** **PASS** (Phase 2B verified & approved — 139/139 JVM unit tests + 5/5 instrumented tests passed on `DesignViewer_Tablet` API 35 emulator).
- **Physical Tablet Confirmation:** User manually confirmed on Galaxy Tab S10+ (`SM-X820`) that normal JPEG opening, PDF opening, scale detection on `Oodi_long_section_1_no_text_1-200.jpg`, and measurement loupe interaction work correctly.
- **Phase 2B Review Documents:**
  - FCC Audit: [docs/reviews/JPEG_CANCELLATION_FCC_REVIEW.md](docs/reviews/JPEG_CANCELLATION_FCC_REVIEW.md)
  - Copilot Audit: [docs/reviews/JPEG_CORRUPT_IMAGE_COPILOT_REVIEW.md](docs/reviews/JPEG_CORRUPT_IMAGE_COPILOT_REVIEW.md)
  - Consolidated Phase 2B Final Review: [docs/reviews/JPEG_PHASE2B_FINAL_REVIEW.md](docs/reviews/JPEG_PHASE2B_FINAL_REVIEW.md)
- **Changes Implemented:**
  - `DesignViewerViewModel.kt`: assigned `scaleDetectJob`, added `scaleDetectJob = null` in `openUri()`, added `finally` reset for `isDetectingScale`, added `jpegCleanupScope` KDoc, added `Log.w` on failed orphan temp delete.
  - `JpegImageDecoder.kt`: added `RuntimeException` fallback in `inspectMetadata()` for malformed EXIF, added `Log.w` on failed session temp delete.
  - `DocumentLoader.kt`: added `Log.w` on failed temp delete in AI/PDF and JPEG catch blocks.
  - `JpegPhase2BInstrumentedTest.kt`: moved `Uri.fromFile` fixtures to `externalCacheDir` (fixing the private-storage `SecurityException` false positive), tightened pre-SOF assertion to `IllegalArgumentException` (`"bounds"`), added empty/invalid-sig, post-SOF truncation, and malformed-EXIF tests.
  - `JpegPhase2ATest.kt`: added `computeSampleSizeBoundsNormalHugeAndEdgeDimensions`.
- **Verified Results:**
  - `testDebugUnitTest`: **139/139 passed** across **28 suites** (`0` failures, `0` errors, `0` skipped)
  - `connectedDebugAndroidTest` (`JpegPhase2BInstrumentedTest` on `DesignViewer_Tablet` / `emulator-5554`, API `35`): **5/5 PASSED** (`0` failures, `0` errors, `0` skipped, `11.967s`, `BUILD SUCCESSFUL in 1m 19s`). Physical tablet `R5GLB2DYTLJ` remained completely untouched.
  - `assembleRelease`: **BUILD SUCCESSFUL** (`2,539,934` bytes / `2.42 MB`; not installed on tablet)
  - `MAIN_BANG_ASSERTIONS=0`, `git diff --check` exit `0`
- **Next Recommended Task:** Start **Phase 2C** (`SimpleImageViewerPane.kt` `highResRegion` + tile-aware loupe) or proceed to **N3C / N3D**.

---

## Stage N3C iPadOS Localization Architecture Audit — December 22, 2026

- **Mode:** Audit & architecture planning only — **zero `.swift`, `Info.plist`, `project.yml`, or Android files modified**.
- **Audit Report:** [docs/reviews/STAGE_N3C_LOCALIZATION_ARCHITECTURE_AUDIT.md](docs/reviews/STAGE_N3C_LOCALIZATION_ARCHITECTURE_AUDIT.md)
- **Recommended Architecture (PonyTail Rung 4 — Native):**
  - Apple String Catalogs (`Localizable.xcstrings` + `InfoPlist.xcstrings`), compatible with `iOS 16.0` / `Swift 5.9` and zero dependencies.
  - First-launch system-language detection (`Locale.preferredLanguages` `"nl"` → `.nl`, else `.en`) while preserving existing `vellum_ios_prefs_v1["lang"]` key untouched.
  - Instant runtime switching via `.environment(\.locale, store.locale)` + thin ~25-line `L10n` helper for non-View strings (`BridgeClient`, `KeychainStore`, `LocalizedError`, VoiceOver format strings).
  - Fallback if XcodeGen on `macos-15` has any `.xcstrings` quirk: `en.lproj`/`nl.lproj` `.strings` + `.stringsdict`.
- **Next Recommended Action:** Implement Stage N3C in a dedicated PR/pass following the audit's 3-phase migration plan and verify via GitHub Actions `macos-15` CI (`xcodegen generate` + `VellumTests` incl. new `LocalizationParityTests.swift` + Release IPA).

---

## Stage N3C Phase 1 & Phase 2 Implementation — December 22, 2026

- **Status:** **PASS (CI-Verified on `macos-15`; awaiting physical iPad QA & merge decision)**
- **Implementation Report:** [docs/reviews/STAGE_N3C_IMPLEMENTATION_REPORT.md](docs/reviews/STAGE_N3C_IMPLEMENTATION_REPORT.md)
- **Isolated Validation Branches & CI Runs (main branch `feature/jpeg-integration` untouched):**
  - Phase 1: `validate/n3c-phase1` (`73ed76ccca3510d775f8db4a2f7e240016295b1c`) — CI Run [51188437629](https://github.com/Artush64/Vellum/actions/runs/51188437629) (`success`)
  - Phase 2: `validate/n3c-phase2` (`8c7d587b35f443c0369460f95c860ae1cd499fc7`) — CI Run [51190312979](https://github.com/Artush64/Vellum/actions/runs/51190312979) (`success`)
- **Worktrees preserved pending cleanup approval:**
  - `C:\Users\artus\.gemini\antigravity\scratch\Vellum-validate-n3c-phase1`
  - `C:\Users\artus\.gemini\antigravity\scratch\Vellum-validate-n3c-phase2`
- **Summary:** Migrated all 10 iPadOS Swift files to `Localizable.xcstrings` (**89** EN/NL keys, `0` missing/blank) + `InfoPlist.xcstrings` (**1** key, `NSLocalNetworkUsageDescription`) with `L10n.swift`, `NSLock`-guarded `currentLanguage`, first-launch system-language detection, `.environment(\.locale, store.locale)`, and preserved `vellum_ios_prefs_v1["lang"]`. Expanded `LocalizationParityTests.swift` to **7** tests.
- **Next Recommended Action:** Review/merge `validate/n3c-phase2` when ready, run physical iPad QA when hardware is available, or proceed to **Stage N3D** / **Android Phase 2C**.

---

## Mandatory Session Handover Snapshot — December 23, 2026

> **Handover Mode:** Documentation & verification only (`PonyTail: YES — Lite`). Zero application source code modified; zero commits, pushes, merges, resets, cleans, branch switches, or deletions performed.

### 1. Exact Verified Repository & Worktree State

- **Main repository:** `C:\Users\artus\.gemini\antigravity\scratch\Vellum`
- **Current branch:** `feature/jpeg-integration`
- **`HEAD`:** `fec1592357700ea32490ff1decf0e10c7cc66e30`
- **`origin/main`:** `afce8d8ae67a74c59a45331d3463aef890999dc5` (public README, MIT LICENSE, screenshots via PR #2)
- **`git status --short` count (main repo):** **`56`** entries (preserves all uncommitted Stage N1/N3A, JPEG Phase 2A/2B, Stage N3C Phase 1 draft/docs, and staged rename `RM companion/README_FOR_FRIENDS.md -> companion/BRIDGE_SETUP.md`).
- **Active worktrees (`git worktree list`):**
  1. `C:/Users/artus/.gemini/antigravity/scratch/Vellum` → `fec1592 [feature/jpeg-integration]`
  2. `C:/Users/artus/.gemini/antigravity/scratch/DesignViewer-release-docs` → `30ba139 [release/documentation-and-screenshots]`
  3. `C:/Users/artus/.gemini/antigravity/scratch/Vellum-validate-n3c-phase1` → `73ed76c [validate/n3c-phase1]` (`73ed76ccca3510d775f8db4a2f7e240016295b1c`)
  4. `C:/Users/artus/.gemini/antigravity/scratch/Vellum-validate-n3c-phase2` → `8c7d587 [validate/n3c-phase2]` (`8c7d587b35f443c0369460f95c860ae1cd499fc7`)
- **Worktree note:** `Vellum-validate-n3c-phase2` also holds an untracked `docs/reviews/N3C_PHASE2_COPILOT_REVIEW.md` created during Copilot's audit. Do **not** delete it.

### 2. Stage N3C (iPadOS Localization) Status — Evidence Separation

- **Verified implementation (`validate/n3c-phase2` @ `8c7d587b35f443c0369460f95c860ae1cd499fc7`, diff over `73ed76ccca3510d775f8db4a2f7e240016295b1c`):**
  - Native Apple String Catalogs: `Localizable.xcstrings` (**89** EN/NL keys, `0` missing/blank verified locally via JSON parse) and `InfoPlist.xcstrings` (**1** key: `NSLocalNetworkUsageDescription`).
  - `L10n.swift` helper with `NSLock`-guarded `currentLanguage` and first-launch `detectSystemLanguage()`.
  - `.environment(\.locale, store.locale)` propagated on root and sheets; existing `vellum_ios_prefs_v1["lang"]` preference key preserved.
  - All 10 iPadOS Swift files migrated; `LocalizationParityTests.swift` expanded to **7** XCTest methods.
  - Report: [docs/reviews/STAGE_N3C_IMPLEMENTATION_REPORT.md](docs/reviews/STAGE_N3C_IMPLEMENTATION_REPORT.md).
- **CI-verified behavior (`macos-15`):**
  - Phase 1: GitHub Actions Run [51188437629](https://github.com/Artush64/Vellum/actions/runs/51188437629) (`conclusion = success`).
  - Phase 2: GitHub Actions Run [51190312979](https://github.com/Artush64/Vellum/actions/runs/51190312979) (`conclusion = success`; `Generate Xcode project`, `Run VellumTests on iOS Simulator`, and unsigned Release IPA upload succeeded).
- **Reported / not independently verified:**
  - Individual per-test XCTest stdout lines inside the CI log zip have not been extracted/inspected line by line.
  - Claims and counts inside the two newly created review reports below (for example, both reports state **"82 keys"** vs the **89** keys previously verified locally) have **not** yet been reconciled against `validate/n3c-phase2`.
- **Untested (physical iPad):**
  - Live runtime language switching on physical hardware, sheet/alert locale refresh, VoiceOver announcements, system local-network permission prompt in EN/NL, cold-restart persistence on device, and iOS 16 hardware behavior.

### 3. Immediate Pending Task — N3C Phase 2 Independent Review Consolidation

Both independent read-only review reports **exist on disk and are complete** (neither is truncated), but **neither has been verified against source yet**:

- **FCC Review:** [docs/reviews/N3C_PHASE2_FCC_REVIEW.md](docs/reviews/N3C_PHASE2_FCC_REVIEW.md) — `13,261` bytes (201 lines), present in main repo (`Vellum`). Verdict: `PASS WITH CONDITIONS`.
- **Copilot Review:** [docs/reviews/N3C_PHASE2_COPILOT_REVIEW.md](docs/reviews/N3C_PHASE2_COPILOT_REVIEW.md) — `9,051` bytes (235 lines), present in both main repo (`Vellum`) and `Vellum-validate-n3c-phase2`. Verdict: `READY TO MERGE` / `APPROVED FOR MERGE` (with two optional follow-ups).

**What the fresh session should do first:**
1. Independently inspect the exact diff `git diff 73ed76ccca3510d775f8db4a2f7e240016295b1c..8c7d587b35f443c0369460f95c860ae1cd499fc7` on `validate/n3c-phase2`.
2. Reconcile every finding from both reports (and resolve discrepancies such as `"82 keys"` vs `89` keys) across the full 12-point scope:
   1. Localization architecture and bundle lookup
   2. System-language detection and manual language switching
   3. Immediate language updates
   4. `NSLock` correctness and concurrency risks
   5. SwiftUI locale propagation (including sheets and dialogs)
   6. Recursive inventory of user-facing strings
   7. Missing, inconsistent, or untranslated strings
   8. Pluralization and formatting
   9. Persistence after app restart
   10. iOS 16 compatibility
   11. Preservation of bundle ID, storage keys, Keychain aliases, and Bridge routes
   12. Whether the 7 tests genuinely verify behavior
3. Produce a consolidated final review and apply **only** confirmed minimal fixes if warranted. Do not start Stage N3D or Android Phase 2C yet.

### 4. Multi-Agent & Safety Rules (Must Preserve)

- **Antigravity** is the primary implementation owner. **FCC** and **GitHub Copilot** are independent read-only reviewers unless explicitly assigned implementation work.
- Never let multiple agents modify the same source code simultaneously; read-only reviews must not modify source files.
- Preserve all existing uncommitted changes, untracked files, and temporary validation worktrees (`Vellum-validate-n3c-phase1`, `Vellum-validate-n3c-phase2`, `DesignViewer-release-docs`).
- Never commit, push, merge, reset, clean, switch branches, or delete files/branches/worktrees without explicit user approval.
- Do **not** reinstall the app on physical tablet `R5GLB2DYTLJ` unnecessarily; **never** run `connectedDebugAndroidTest` on `R5GLB2DYTLJ` (release vs debug signing mismatch causes `INSTALL_FAILED_UPDATE_INCOMPATIBLE`).
- Never take screenshots (`adb screencap`) on the user's tablet and never print keystore secrets.
- Clearly separate verified, CI-verified, reported/unverified, and untested behavior; never claim a test passed unless actually executed and verified.

### 5. Broader Project Context & Later Work

- **Product & architecture:** Vellum is an architecture and design document viewer (**Android-first** tablet app, **Vellum for iPad (in early development)**, and **Vellum Bridge** desktop helper).
- **Branch relationship:** `feature/jpeg-integration` (`fec1592`, uncommitted Stage N1/N3A + JPEG Phase 2A/2B work) is separate from public `origin/main` (`afce8d8`, PR #2) and from the isolated iPadOS localization validation branches (`validate/n3c-phase1`, `validate/n3c-phase2`).
- **JPEG Phase 2B status:** **PASS** — `139/139` JVM unit tests (`28` suites, `0` fail), `5/5` instrumented tests genuinely executed & passed on `DesignViewer_Tablet` API 35 emulator (`emulator-5554`), `assembleRelease` green (`2,539,934` bytes). User manually confirmed JPEG opening, PDF opening, Oodi scale detection, and loupe interaction on Galaxy Tab S10+ (`SM-X820` / `R5GLB2DYTLJ`, release `1.0.0`, cert SHA-256 `6944d9bea9cf5941a73e8c5d8bf2cd1111c866480ace9748399fba3104df52b8`). Report: [docs/reviews/JPEG_PHASE2B_FINAL_REVIEW.md](docs/reviews/JPEG_PHASE2B_FINAL_REVIEW.md).
- **Deferred / later work (do not start until approved):**
  - Physical iPad QA for Stage N3C localization.
  - **Stage N3D** cross-platform terminology audit.
  - **JPEG Phase 2C** (`SimpleImageViewerPane.kt` `highResRegion` + tile-aware loupe).
  - Merge/cleanup of validation branches and worktrees once reviewed and approved.
- **Known limitations & risks:**
  - iPadOS IPA is unsigned; no physical iPad testing has occurred yet.
  - Android `connectedDebugAndroidTest` must run on the API 35 emulator only, never on `R5GLB2DYTLJ`.
  - Uncommitted changes on `feature/jpeg-integration` (`56` status entries pre-merge; `61` post-merge) have no local backup commit — handle with strict care.

---

## Stage N3C Phase 2 Integration Complete — December 23, 2026

- **Status:** **INTEGRATED (`--ff-only`) — PASS** (no push to any remote branch; all existing uncommitted work preserved).
- **Integration Report:** [docs/reviews/N3C_INTEGRATION_REPORT.md](docs/reviews/N3C_INTEGRATION_REPORT.md)
- **Resulting Branch / `HEAD`:** `feature/jpeg-integration` @ `651cd6aa99d9f627e41c43f958dd58b08183028c` (fast-forwarded from `fec1592357700ea32490ff1decf0e10c7cc66e30`; **18 files changed, 1406 insertions(+), 115 deletions(-)**).
- **Pre-merge cleanup (approved Option A):** Removed 4 superseded untracked Phase 1 draft copies (`L10n.swift`, `InfoPlist.xcstrings`, `Localizable.xcstrings`, `LocalizationParityTests.swift`) and restored `iosApp/project.yml` to `fec1592`.
- **Preserved intact:** Staged N1 rename (`R100 companion/README_FOR_FRIENDS.md -> companion/BRIDGE_SETUP.md`), all Android/JPEG/N1/N3A uncommitted changes, and all review reports in `Vellum-validate-n3c-phase2/docs/reviews/` (source branch & worktree kept intact).
- **Verified checks:**
  - `wsl env PYTHONPYCACHEPREFIX=/tmp/pycache python3 -m py_compile .../companion/vellum_bridge.py`: **PASS** (`exit 0`).
  - `Localizable.xcstrings`: **98** EN/NL keys (`0` missing/blank, `0` format mismatches); `InfoPlist.xcstrings`: **1** key; `allRequiredKeys`: **98/98** exact parity.
  - `git diff --check`: **PASS** (`exit 0`).
  - GitHub Actions Run [51210459042](https://github.com/Artush64/Vellum/actions/runs/51210459042): **`completed / success`** matching exact integrated `HEAD` `651cd6aa99d9f627e41c43f958dd58b08183028c` (Python syntax, XcodeGen, `VellumTests`, unsigned IPA, artifact `Vellum-iPadOS-IPA`).
  - Android `testDebugUnitTest --no-daemon`: **`BUILD SUCCESSFUL`** (`UP-TO-DATE`; JUnit XML: `28` suites, `139` tests, `0` failures, `0` errors, `0` skipped).
  - Android `assembleRelease --no-daemon`: **`BUILD SUCCESSFUL`** (`app-release.apk`, `2,539,934` bytes; not installed).
- **Remaining limitations:** Physical iPad QA remains untested (live switching, sheets/alerts, VoiceOver, EN/NL local-network prompt, cold-restart persistence, iOS 16 hardware, live Bridge errors).
- **Next recommended roadmap phase:** **Stage N3D** (cross-platform terminology audit) — *superseded by prioritized recommendation below*.
- **Roadmap & Priority Assessment (2026-12-23):** See [docs/reviews/VELLUM_NEXT_PHASE_ASSESSMENT.md](docs/reviews/VELLUM_NEXT_PHASE_ASSESSMENT.md). Recommended sequence: (1) **checkpoint-commit** verified uncommitted work on `feature/jpeg-integration` (protects `139/139` + `5/5` work), (2) **JPEG Phase 2C** (`SimpleImageViewerPane.kt` `highResRegion` + tile-aware loupe), (3) optional lightweight **N3D spot-check** (Bridge HTML dashboard + stale `AGENTS.md` lines). Physical iPad QA remains untested.