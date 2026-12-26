# Vellum — Changelog

**Repository:** `https://github.com/Artush64/Vellum`  
**Maintainer:** Autonomous AI Engineering Sessions

---

## [Unreleased] - 2026-12-26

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
