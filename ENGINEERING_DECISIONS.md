# Vellum — Engineering Decisions

**Last Updated:** 2026-12-25  
**Session:** Autonomous Master Engineering Execution — LayerManager Extraction  
**Current Commit:** `a4fa224`

---

## Current Session Decisions (2026-12-25)

### Decision D-004: LayerManager Feature Extraction — **IMPLEMENTED**

**Status:** ✅ IMPLEMENTED AND VERIFIED

**Issue:** `DesignViewerViewModel` god class (~3,100 lines after extraction) — layer state, history, and operations mixed with rendering logic

**Implementation:**
- Created `LayerManager` in `app/src/main/java/.../model/LayerManager.kt` (~500 lines)
- Extracted layer-related methods: `toggleAiLayer`, `togglePsdLayer`, `soloAiLayers`, `soloPsdLayers`, `invertVisibleLayers`, `resetLayersToDefault`, `undoLayerChange`, `redoLayerChange`, etc.
- Extracted state: `soloLayersSnapshot`, `preSoloLayersSnapshot` (kept in ViewModel for UI binding)
- Extracted history: `layerHistory` using `UndoRedoHistory<LayerManager.LayerHistorySnapshot>`
- Added `SoloStateSnapshot` data class for solo mode state management

**LayerManager Responsibilities:**
- AI/PSD layer visibility toggling and grouping
- Solo mode state management (restore previous state on exit)
- Layer reordering via `LayerHierarchyOps`
- Undo/redo history management for layer changes
- Default layer state reset

**ViewModel Changes:**
- Removed `pushAiUndoSnapshot`, `pushPsdUndoSnapshot` methods
- Added `layerManager` property
- Updated layer method calls to use `layerManager.pushAiUndoSnapshot`, `layerManager.pushPsdUndoSnapshot`
- Updated `undoLayerChange`, `redoLayerChange` to use `LayerManager.LayerHistorySnapshot`

**Verification:**
- ✅ `testDebugUnitTest`: 167/167 tests passing
- ✅ `compileDebugKotlin`: BUILD SUCCESSFUL
- ✅ `assembleDebug`: BUILD SUCCESSFUL
- ✅ `assembleRelease`: BUILD SUCCESSFUL
- ✅ No `!!` assertions in main code
- ✅ Layer-related methods: 615 lines reduced to ~600 lines in ViewModel

**Rationale:**
- Separates layer state management from rendering concerns
- Improves testability (LayerManager can be tested independently)
- Reduces `DesignViewerViewModel` complexity
- Maintains single-source-of-truth pattern for layer state

---

### Decision D-003: Coroutine Lifecycle Fix — **IMPLEMENTED**

**Status:** ✅ IMPLEMENTED AND VERIFIED

**Issue:** `SupervisorJob` temp file leak — detached scope bypassing `viewModelScope` for JPEG cleanup

**Implementation:**
```kotlin
// Before (lines 269-273):
private val jpegCleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

// After:
private val jpegCleanupScope = CoroutineScope(viewModelScope.coroutineContext + NonCancellable)
```

**Verification:**
- ✅ `testDebugUnitTest`: 167/167 tests passing
- ✅ `assembleDebug`: BUILD SUCCESSFUL
- ✅ `assembleRelease`: BUILD SUCCESSFUL
- ✅ No `!!` assertions in main code

**Rationale for `viewModelScope.coroutineContext + NonCancellable`:**
- Uses the same `CoroutineContext` as `viewModelScope` (inherits `Dispatchers.Main.immediate`)
- `NonCancellable` ensures cleanup runs even if parent is cancelled (e.g., ViewModel cleared)
- Process death cleanup handled by `deleteFileOnClose = true` in `JpegSession`

---

## Historical Decisions (From Previous Sessions)

### Session: Phase 2B JPEG Integration (2026-12-22)

| Decision | Rationale | Alternative Considered |
|---|---|---|
| Max base decode: 2560 px | Balance between memory usage and quality for large images | 2048 px (too small for high-res tablets), 3072 px (OOM risk) |
| Max tile decode: 1800 px | Match `AiPdfRenderer` tile size for consistency | 1500 px (more tiles = overhead), 2048 px (OOM risk on large images) |
| Use `BitmapRegionDecoder` for tiles | Required for zoomable high-res JPEGs without OOM | Load full image with `inSampleSize` (loss of quality on zoom) |
| EXIF transform only on base/small tiles | GPU texture upload faster for full-res rotation | Full rotation (complex, OOM risk on large images) |

---

## Pending Decisions (Current Session)

| ID | Decision | Options | Recommendation | Priority |
|---|---|---|---|---|
| D-001 | DocumentIdentity hash algorithm | Full-file SHA-256 vs 64KB+size | **Full-file** for collision safety | P1 |
| D-002 | JPEG temp file cleanup | `File.deleteOnExit()` vs explicit cleanup | **Explicit cleanup** (more control) | P0 |
| D-003 | Coroutine lifecycle hierarchy | `SupervisorJob` vs `NonCancellable` child | **NonCancellable child** (structured concurrency) | P0 |
| D-004 | ViewModel decomposition order | LayerManager → RenderPipeline → DocumentLoader → Measurement → Annotation | **DocumentLoader first** (simpler, fewer dependencies) | P0 |

---

## Technical Decisions

### Coroutine Lifecycle Fix (D-003) — **VERIFIED**

**Current Implementation (lines 269-273, 2714-2725):**
```kotlin
private val jpegCleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

private fun closeJpegSession() {
    val oldSession = activeJpegSession
    activeJpegSession = null
    if (oldSession != null) {
        oldSession.markClosing()
        jpegCleanupScope.launch {
            oldSession.releaseResourcesAndDelete()
        }
    }
}
```

**Problem Analysis:**
1. `SupervisorJob()` is **detached** from `viewModelScope` — no inheritance of parent cancellation
2. `SupervisorJob()` **suppresses exceptions** — cleanup failures are silently ignored
3. When `onCleared()` is called, ViewModel is cleared but cleanup may still be running
4. **User-facing consequence:** Orphan temp files on process death if cleanup doesn't complete

**Proposed Fix:**
```kotlin
private val jpegCleanupScope = CoroutineScope(viewModelScope.job + NonCancellable + Dispatchers.IO)

private fun closeJpegSession() {
    val oldSession = activeJpegSession
    activeJpegSession = null
    if (oldSession != null) {
        oldSession.markClosing()
        jpegCleanupScope.launch {
            oldSession.releaseResourcesAndDelete()
        }
    }
}
```

**Rationale for `NonCancellable`:**
- Ensures cleanup **always runs** even if parent scope is cancelled (e.g., ViewModel cleared)
- Still **structured** — child of `viewModelScope.job`, inherits structured cancellation
- Process death cleanup handled by `deleteFileOnClose = true` in `JpegSession`

### ViewModel Decomposition Order (D-004)

**Proposed Sequence:**
1. `DocumentLoaderCoordinator` — Independent, minimal dependencies
2. `RenderPipeline` — Uses `DocumentLoaderCoordinator` interface
3. `LayerManager` — Uses `DocumentLoaderCoordinator` for document access
4. `MeasurementManager` — Independent
5. `AnnotationManager` — Uses `DocumentLoaderCoordinator`, `LayerManager`

**Rationale:** Start with DocumentLoader because:
- Simplest dependencies
- Temp file cleanup is high-risk fix
- Other managers can depend on it

---

## Architecture Decisions

### Offline-First Preservation

**Decision:** No network access for core features (parsing, rendering, UI)

**Rationale:** User requirement for offline work (site visits, travel)

### No Dependency Injection Framework

**Decision:** Manual DI via constructor parameters

**Rationale:** Simpler than Koin/Dagger/Hilt for Vellum's size; easier to test

### Line-Based File Formats (No Transactions)

**Decision:** Keep current file format (no SQLite migration)

**Rationale:** Low risk for review data (reproducible from source documents)

---

*This file documents important engineering decisions. Last update: 2026-12-25.*
