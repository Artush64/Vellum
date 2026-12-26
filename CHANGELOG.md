# Vellum — Changelog

**Repository:** `https://github.com/Artush64/Vellum`  
**Maintainer:** Autonomous AI Engineering Sessions

---

## [Unreleased] - 2026-12-26

### Fixed — Independent Code Review Findings (12/12 Resolved)

- **Critical:** Fixed `DvFastExitDialog` soft-lock when `onDismissRequest` is a no-op (e.g. `BatchExportDialog` while `isRunning`) by adding `canDismiss` + `rememberUpdatedState` and forwarding `dismissOnBackPress`/`dismissOnClickOutside`.
- **Major:** Fixed `RevealOverlay` so `Model3D` (`GLSurfaceView`) skips `clipPath` and `graphicsLayer` animations on close as well as open (`enableRevealAnimation`/`enableBendingZoom` predicates on `shown`).
- **Major:** Unmounted `HomeScreen` once `RevealOverlay` settles opaque (prevents TalkBack/keyboard focus leaks, background skeleton pulses, and thumbnail retention).
- **Major:** Moved `progress.value` read inside `graphicsLayer {}` in `RevealOverlay` with `derivedStateOf` to eliminate per-frame recomposition of the entire viewer.
- **Major:** Computed `displayedFiles`, `pinnedCarouselFiles`, `mainSectionFiles`, and `mainSectionTitle` inside `SectionTransition` from `activeNav` (eliminates content flash on tab switches).
- **Major:** Filtered/clamped `DvSlider` magnetic detents to `valueRange` (fixing `Model3DViewerPane` `2f..98f`) and detected exact detent hits for haptics.
- **Minor:** Fixed `ToolRail` traveling tooltip scroll offset, snap on first hover, and `DisposableEffect` hover cleanup; skipped `staggerIn` for `index > 8`; attached `logoModifier` to drawer button in portrait/narrow mode; stripped UTF-8 BOM from 6 files; removed unused imports/parameters and dead `pulseConfirm`; restored `SettingsDialog` `500.dp` single-column width cap.

### Added — Post-Motion Cleanup, JPEG Phase 2A Gaps, K-005/K-006 & Dialog Polish

- **Repo & Docs Cleanup:** Removed stale untracked `VellumTransitions.kt` and `hs_err_pid*.log`/`replay_pid*.log` dumps; cleaned corrupted lines from `KNOWN_ISSUES.md`.
- **JPEG Phase 2A Gaps:** Prioritized magic-byte detection over misleading extensions in `DesignFormat.fromFileNameOrBytes()` (preserving `.ai` + `%PDF`), added uppercase multi-dot `.JPG`/`.JPEG` manifest `pathPattern` rules, and added unit test coverage in `JpegPhase2ATest.kt`.
- **Architecture Cleanup (K-005 / K-006):** Extracted overlays from `ZoomableCanvas.kt` into `ZoomableCanvasOverlays.kt` (1,678 → 1,338 lines) and split `AppStrings.kt` into `AppStrings.kt`, `EnglishStrings.kt`, and `DutchStrings.kt` (same package, zero API changes).
- **N3D Terminology Check:** Replaced stale `"Pull Live 3D"` wording with `"Import live 3D from Archicad"` in `EnglishStrings.kt` (`iosApp/Vellum/Resources/Localizable.xcstrings` was already clean).
- **Motion Polish:** Switched `SettingsDialog`, `QuickGuideDialog`, and `GisContextDialog` to `DvFastExitDialog` for uniform fast-exit dismissal.

### Added — Vellum UI Motion System (Phases 0–6)

- **Phase 0 Closeout:**
  - Single themed `VellumIntro` invocation in `DesignViewerApp.kt` (duplicate unthemed wrapper excluded).
  - Removed duplicate `.staggerIn(0)` from `HomeGalleryCard` (`HomeFileCards.kt`).
  - Added tap-origin propagation (`Modifier.revealAnchor` with `isAttached && size > 0` guard) from Home cards, compact rows, dashed tile, workspace doc rows, and Open buttons into `RevealOverlay`.
  - Added `.gitattributes` binary rules for `test_samples/*` and restored `test_samples/sample_sublayers.ai` (2,255 bytes) so `LayerReorderTest` passes 6/6.
  - Removed pre-existing `!!` in `MeasureManager.kt` (**0 `!!` matches** in `app/src/main/java`).
- **Phase 1 — Image & Document Interactions:**
  - Added pure-Kotlin `VellumMotionMath.kt` and `VellumMotionMathTest.kt` (11 unit tests).
  - Added `bendingCardPress` (`HomeGalleryCard`), `RevealOverlay(enableBendingZoom)` (disabled for `Model3D`), and `blurredPageSlide` (`AiViewerPane`, `InddViewerPane`).
- **Phase 2 — Navigation & Overlays:**
  - Added `DvFastExitDialog` (110 ms exit) in `ExportDialog`, `BatchExportDialog`, and `PageNavigatorDialog`.
  - Added origin-aware vertical entrance offset in `DvMenuContainer` with explicit `TransformOrigin`s in `FloatingTopChrome`.
  - Upgraded `ToolRail` to a single shared traveling tooltip `Popup` for S Pen hover and long-press.
- **Phase 3 — Controls & Feedback:**
  - Added magnetic detents with haptic tick to `DvSlider`, press squash to `DvSwitch`, button-to-progress (`isLoading`) to `DvTextButton` (used in `BatchExportDialog`), entrance pulse to `DvToast`, and `Modifier.pulseConfirm`.
- **Phase 4 — Loading & Content:**
  - Added `VellumDotMatrixLoader` (3×3 grid & compact 3×1 inline) and wired into `DesignViewerApp`'s loading overlay.
  - Added calm skeleton pulse handoff to `ThumbnailGridPlaceholder` (`HomeFileCards.kt`) and focus transition to `HomeSearchBar` (`HomeScreen.kt`).
- **Phase 5 — Advanced Patterns:**
  - Added animated gap-opening reorder spacing around drop targets in `FloatingLayersPanel.kt`.
  - Preserved existing expand-in-place (`DvLayerDetail`, `HomeProjectsView`), rotating folder chevrons, and native Android 12+ edge elasticity.

### Fixed

- **BatchExporter Temp File Cleanup** (Production Readiness)
  - Added `cleanupTempFiles(context)` to delete `context.cacheDir/shared_exports` contents after batch export
  - Added unit tests to verify cleanup behavior and graceful handling of missing directories
  - Prevents cache directory bloat from leftover export files
  - Files: `BatchExporter.kt`, `BatchExportDialog.kt`, `StudioHardeningAndProTest.kt`

- **ProjectDataStore fsync for Durability** (Production Readiness)
  - Added `FileOutputStream` with `FileChannel.force(true)` to `save()` function
  - Ensures data is flushed to disk immediately, preventing data loss on power loss or crash
  - Added fallback to direct file write with fsync if temp file rename fails
  - Files: `ProjectDataStore.kt`

### Changed

- Updated `DesignViewerViewModel` god class line count from **3,742** to **3,757** in documentation to reflect verified current state
- Updated `VELLUM_ARCHITECTURE_DEBT_FCC.md` with Phase 2 complete status and P3-P4 deferred assessment
- Updated `VALIDATION_LOG.md` with fsync verification and tablet PID 11765
- Updated `NEXT_SESSION_HANDOVER.md` with current session status and remaining tasks

### Added

- **Production Readiness: BatchExporter Cleanup** (New Session: Autonomous Master Engineering Execution)
  - `cleanupTempFiles(context: Context)` — Deletes all files in shared_exports directory
  - `cleanupTempFiles(shareDir: File)` — Internal function for testing
  - 2 unit tests: `cleanupTempFilesDeletesBatchExportCacheDirectoryFiles`, `cleanupTempFilesHandlesMissingDirectoryGracefully`

- **Production Readiness: ProjectDataStore fsync** (New Session: Autonomous Master Engineering Execution)
  - `FileOutputStream` + `FileChannel.force(true)` — Ensures data durability on power loss
  - Fallback write with fsync if temp file rename fails
  - Import: Added `FileOutputStream` and `FileChannel` imports to `ProjectDataStore.kt`

- **Persistent Documentation** (New Session: Autonomous Master Engineering Execution)
  - `EXECUTION_PROGRESS.md` — Current progress tracking, completed/remaining/blocked tasks
  - `ENGINEERING_DECISIONS.md` — Technical decisions, rationales, and alternatives considered
  - `VALIDATION_LOG.md` — Build/test verification results with actual output
  - `NEXT_SESSION_HANDOVER.md` — Model-independent handover instructions for next AI agent
  - `CHANGELOG.md` — This file (new)

### Verified

- ✅ `testDebugUnitTest`: 185/185 tests passing (27 suites)
- ✅ `assembleDebug`: BUILD SUCCESSFUL (2m 27s)
- ✅ `assembleRelease`: BUILD SUCCESSFUL (3m 45s)
- ✅ `DesignViewerViewModel`: 3,757 lines (god class confirmed)
- ✅ No `!!` assertions in main code (0 matches)
- ✅ Release APK signed with Vellum release key (apksigner exit 0)
- ✅ BatchExporter temp file cleanup tested with 2 new unit tests
- ✅ ProjectDataStore fsync verified with FileChannel.force(true)
- ✅ Physical tablet: PID 11765, crash logcat empty

### Blocked (Awaiting Physical Device)

- JPEG Phase 2B instrumentation tests
- S Pen / canvas performance benchmarks

---

## Previous Versions

See Git commit history for earlier changes.
