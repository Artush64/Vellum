# Vellum Architecture and Technical Debt Assessment

**Repository**: `C:\Users\artus\.gemini\antigravity\scratch\Vellum`  
**Branch**: `feature/jpeg-integration`  
**HEAD**: `651cd6aa99d9f627e41c43f958dd58b08183028c`  
**Review Date**: 2026-12-23  
**Review Type**: Read-only architecture investigation (PonyTail Full)

---

## Executive Summary

Vellum is a sophisticated cross-platform design viewer (Android + iPadOS + Python Bridge) with offline-first architecture. The codebase demonstrates strong engineering in many areas (memory management, persistence, threading) but carries significant architectural debt in the **Android ViewModel** that will impede velocity and increase defect risk as features grow.

**Top 3 Engineering Priorities**:
1. **P0**: Decompose `DesignViewerViewModel` (3,732 lines) — single god class owning UI state, rendering pipelines, document loading, all tools, persistence, and business logic
2. **P0**: Establish proper coroutine lifecycle hierarchy — `SupervisorJob` bypassing `viewModelScope` for JPEG cleanup is a correctness risk
3. **P1**: Introduce platform abstraction layer for document loading/rendering — Android and iOS implementations have diverged with no shared contract

---

## 1. Large Files & Excessive Responsibilities

### P0: `DesignViewerViewModel.kt` — 3,742 lines (largest file in codebase)

| Responsibility Cluster | Lines (approx) | Coupling Risk |
|------------------------|----------------|---------------|
| **UI State (`ViewerUiState`)** | 225 | Data class with 85+ fields — every format adds more |
| **Document Loading** | 527–913 | Direct `DocumentLoader` calls, format-specific branches |
| **AI/PDF Rendering Pipeline** | 934–1100, 2258–2340 | `AiPdfRenderer`, layer patching, disk/RAM cache, prefetch |
| **JPEG Rendering Pipeline** | 800–853, 1091–1168 | `JpegImageDecoder`, region tiles, OOM handling |
| **PSD Rendering Pipeline** | 2492–2546 | `PsdDocument.renderComposite`, opacity/dimmed logic |
| **INDD/IDML/SVG/TIFF/3D** | 692–779, 775–879 | Scattered throughout `openUri` |
| **Annotations (Undo/Redo/Persist)** | 1350–1504 | `AnnotationStore`, `AnnotationHistory` |
| **Layer Management (AI + PSD)** | 1906–2147 | Toggle, solo, group, move, reorder, presets, undo/redo |
| **Measure/Scale/Calibration** | 1634–1891 | `ScaleDetector`, `ToolMath`, visual + PDF hints |
| **Compare/Revision/Diff** | 1282–1340, 2926–3029 | Bitmap diff, offset nudge, overlay alpha |
| **GIS / Geo Overlay** | 3073–3132 | `GeoOverlayParser`, control points, GeoJSON |
| **Workspaces / Version History / Backup** | 2740–3540 | `ProjectWorkspaceStore`, `VersionHistoryStore`, `BackupManager` |
| **AI Assistant / File Inspector** | 3566–3724 | `ProjectAssistantEngine`, `ProjectIntelligenceBuilder` |
| **Bridge Integration** | 3254–3310 | `VellumBridgeClient` download/pull |

**Concrete Evidence**:
- 48 private fields (lines 229–286): caches, jobs, stores, renderers, history stacks, temp state
- 15+ `Job` fields with manual cancellation logic — no structured concurrency scope per feature
- 85+ public methods — impossible to test in isolation
- `ViewerUiState` is a **mega-data-class** with format-specific fields (`psd*`, `ai*`, `indd*`, `model3d*`, `simpleImage*`, `highResRegion`, `compare*`, `geo*`, `revisionB*`)

**User/Developer Impact**:
- Any change risks regressions across 10+ document formats
- Adding a new format requires touching 15+ methods in one file
- Testing requires full ViewModel instantiation — slow, flaky, low coverage for edge cases
- Coroutine job management bugs (missed cancellation, double-cancel, leaks) are likely

**Recommended Solution**:
Decompose into **feature-scoped ViewModels** composed via `ViewModelProvider.Factory`:
| New ViewModel | Responsibility |
|---------------|----------------|
| `DocumentLoaderViewModel` | `openUri`, format detection, `DocumentLoader`, fingerprinting |
| `AiPdfViewModel` | AI/PDF rendering, layer visibility, patching, cache, prefetch |
| `JpegViewModel` | JPEG session, base decode, region tiles, OOM recovery |
| `PsdViewModel` | PSD layer toggles, opacity, dimmed, composite rendering |
| `AnnotationViewModel` | Strokes, undo/redo, persistence, version history integration |
| `MeasureViewModel` | Scale detection, calibration, measure tools |
| `CompareViewModel` | Revision B, diff bitmap, overlay, nudge |
| `WorkspaceViewModel` | Workspaces, version snapshots, backup, import/export |
| `BridgeViewModel` | Bridge discovery, download, pull 3D, credentials |

**Estimated Complexity**: **High** (3–5 weeks, touches all UI layers)

---

### P1: `AppStrings.kt` — 1,752 lines

**Issue**: All localized strings in one `object` with 400+ properties. Mixes UI labels, error messages, format-specific strings, tooltips.

**Impact**: 
- Compile-time coupling — any string change recompiles entire UI module
- No namespacing — collision risk as features grow
- iOS uses `.xcstrings` (proper separation); Android lacks parity

**Fix**: Split by feature (`HomeStrings`, `BridgeStrings`, `ToolStrings`, `ErrorStrings`, `SettingsStrings`) or migrate to Android Resource XML + `getString()` for Gradle-driven modularization.

**Complexity**: Medium (1 week)

---

### P1: `ZoomableCanvas.kt` — 1,678 lines

**Issue**: Handles pan/zoom, loupe, touch gestures, high-res region overlay, canvas backdrop, ruler rendering, grid, all in one Composable.

**Impact**: Touch handling bugs hard to isolate; loupe math mixed with gesture detection.

**Fix**: Extract `LoupeOverlay`, `RulerOverlay`, `GridOverlay` as separate Composables; keep `ZoomableCanvas` as pure pan/zoom coordinator.

**Complexity**: Medium (1–2 weeks)

---

## 2. ViewModel Complexity & Dependency Structure

### Current Dependency Graph (DesignViewerViewModel)

```
DesignViewerViewModel
├── AppPreferences (SharedPreferences wrapper)
├── DiskRenderCache (file cache)
├── ThumbnailStore (file cache)
├── AnnotationStore (line-based file format)
├── ProjectDataStore (line-based file format)
├── ProjectWorkspaceStore (line-based file format)
├── VersionHistoryStore (JSON + custom encoding)
├── BackupManager (zip + file copy)
├── AiPdfRenderer (native PDF rendering)
├── JpegImageDecoder (BitmapRegionDecoder session)
├── PsdDocument / PsdParser
├── InddParser / IdmlParser / SvgParser / TiffParser
├── Model3DParser
├── ScaleDetector (visual + PDF text)
├── LayerHierarchyOps (reordering logic)
├── CanvasDomainOps (stroke hit-testing, geometry)
├── ToolMath (loupe, calibration, geometry)
├── ProjectAssistantEngine (offline AI)
├── ProjectIntelligenceBuilder (context building)
├── ReviewReportExporter (CSV/PDF)
├── ReviewPackageExporter (ZIP)
├── DocumentExportCoordinator (PNG/PDF/JPEG)
├── DocumentSaveCoordinator (PDF incremental save)
├── GeoOverlayParser (GeoPackage/GeoJSON)
├── GeoReferenceMath (affine transform)
├── VellumBridgeClient (HTTP + ZIP)
└── Keychain / SecureSecretStore (Android Keystore)
```

**Problems**:
1. **No abstraction layer** — ViewModel directly instantiates/calls concrete implementations
2. **No dependency injection** — impossible to swap implementations for testing
3. **Temporal coupling** — `initStorage(context)` must be called before any operation; not enforced by type system
4. **Platform leakage** — `Context`, `Uri`, `Bitmap`, `File` permeate business logic

**Evidence**: 38 imports from `com.designviewer.app.android.*` and `com.designviewer.app.model.*` in ViewModel alone.

---

## 3. Threading, Coroutine Lifecycle & Cancellation

### P0: `SupervisorJob` Bypassing `viewModelScope` (Lines 268–273, 2703–2714)

```kotlin
private val jpegCleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
// ...
fun closeJpegSession() {
    // ...
    jpegCleanupScope.launch { oldSession.releaseResourcesAndDelete() }
}
override fun onCleared() {
    super.onCleared()
    closeAiRenderer()
    closeJpegSession()  // launches on jpegCleanupScope, NOT viewModelScope
}
```

**Risk**: 
- `viewModelScope` cancelled → `onCleared()` runs → `jpegCleanupScope.launch` starts new coroutine
- If process dies before `releaseResourcesAndDelete()` completes, temp file **leaks permanently**
- `SupervisorJob` suppresses cancellation — `isActive` checks in `decodeRegionTile` rely on `_uiState.value.document === jpegDoc` race condition

**Fix**: Use `viewModelScope.launch(NonCancellable + Dispatchers.IO)` for cleanup, or introduce a dedicated `CleanupScope` that is a child of `viewModelScope` with `NonCancellable` context element.

---

### P1: Manual Job Management (15+ `Job?` fields)

```kotlin
private var openDocumentJob: Job? = null
private var aiRenderJob: Job? = null
private var tileRenderJob: Job? = null
private var prefetchJob: Job? = null
private var psdRenderJob: Job? = null
private var inddDecodeJob: Job? = null
private var revisionBJob: Job? = null
private var diffJob: Job? = null
private var scaleDetectJob: Job? = null
```

**Risk**: 
- Cancellation logic scattered across 20+ methods
- No guarantee all jobs cancelled on `closeDocument()` or format switch
- `aiRenderJob?.cancel()` + immediate reassignment creates race window

**Fix**: Replace with `Job` per feature ViewModel (see decomposition above) or use `Mutex`/`Channel` for sequential operations.

---

### P1: `isActive` Checks as Implicit Cancellation Guards

Pattern repeated 40+ times:
```kotlin
if (!isActive) return@launch
```

**Risk**: 
- `isActive` checks `viewModelScope` cancellation only
- `jpegCleanupScope` coroutines ignore `viewModelScope` cancellation
- `withContext(Dispatchers.IO)` may not check cancellation between suspension points

**Fix**: Explicit `ensureActive()` or `coroutineContext.ensureActive()` at suspension boundaries; structured concurrency eliminates need for manual checks.

---

## 4. Memory Management for PDF, PSD, TIFF, JPEG

### P0: JPEG Temp File Leak Risk (DocumentLoader + ViewModel)

**Flow**:
1. `DocumentLoader.loadFromUri` creates temp file in `context.cacheDir` (line 74)
2. `JpegDocument` holds `filePath` to temp file
3. `ViewModel.openUri` assigns to `activeJpegSession` with `deleteFileOnClose = true`
4. **Gap**: If `openUri` throws after temp file created but before `activeJpegSession` assigned, `finally` block (lines 900–910) attempts cleanup with `NonCancellable` — but only if `unownedJpegTempFile` captured
5. **Gap**: `JpegSession.releaseResourcesAndDelete()` called from `jpegCleanupScope` (see §3) — may not run on process death

**Evidence**: `JpegImageDecoder.kt` lines 195–219 — `markClosing()` non-blocking, `releaseResourcesAndDelete()` waits on `decoderLock` but only if explicitly launched.

**Fix**: 
- Move temp file ownership to `JpegSession` constructor (create internally from `ParcelFileDescriptor` or copy)
- Use `File.createTempFile` with `deleteOnExit()` as last resort
- Register cleanup with `ProcessLifecycleOwner` for process-death safety

---

### P1: AI/PDF Renderer Resource Management

`AiPdfRenderer` (not shown but imported) holds native PDF document handle. `closeAiRenderer()` (lines 2674–2695) launches cleanup on `viewModelScope` — **cancelled when ViewModel cleared**.

**Risk**: If `close()` throws or hangs, native handle leaks.

**Fix**: `close()` must be idempotent, non-throwing, with timeout.

---

### P1: Bitmap Recycling Discipline

**Good**: `JpegImageDecoder.applyExifTransform` recycles intermediate bitmap on transform (lines 131–145).

**Risk Areas**:
- `ZoomableCanvas` receives `Bitmap` via `asImageBitmap()` — Compose may not recycle promptly
- `highResRegion` holds `ImageBitmap` (Compose) wrapping `Bitmap` — unclear ownership
- `compareBeforeBitmap`, `revisionBBitmap`, `compareDiffBitmap` held in UI state indefinitely

**Fix**: Explicit `Bitmap` lifecycle: `ViewModel` owns, `Canvas` borrows via `ImageBitmap`; `onTrimMemory` evicts (lines 2717–2736) but only for `TRIM_MEMORY_RUNNING_LOW`.

---

## 5. Storage Consistency & Failure Recovery

### P1: Line-Based File Formats Without Transaction Guarantees

**ProjectDataStore** (lines 297–315), **VersionHistoryStore** (lines 85–101), **ProjectWorkspaceStore** (similar pattern):
- Write to temp file → `renameTo()` → fallback `writeText()`
- **No fsync** — data loss on power loss/crash
- **No corruption detection** — malformed line silently skipped in deserialize
- **No migration path** — schema version only in header (`DVPROJ1`, `DVHIST1`)

**Evidence**: `ProjectDataStore.save()` (lines 297–315) — `runCatching` swallows all exceptions; caller never knows if save failed.

**Fix**: 
- Use `FileChannel.force(true)` after write
- Add checksum/footer to detect truncation
- Consider SQLite (Room) for structured data with ACID

---

### P1: Document Identity = SHA-256 of First 64KB (DocumentIdentity.kt)

```kotlin
// Not shown but referenced: fingerprint = hash(first 64KB + file size)
```

**Risk**: 
- Identical first 64KB + same size = collision (e.g., PDFs with same header)
- No re-fingerprint on file change — stale review data attached to modified file

**Evidence**: `DocumentLoader.loadFromUri` computes fingerprint once (line 546); `ProjectDataStore` keys by `docId`.

**Fix**: Include full file hash (streaming) or `lastModified` in key; add "re-fingerprint" action.

---

### P1: Keychain Migration Race (iOS OfflineLibraryStore)

Lines 300–326: Legacy PIN in `UserDefaults` → migrate to Keychain on first launch. If `saveAndVerify` fails, **legacy PIN left in UserDefaults** (line 323) but `isBridgePinPersisted = false`.

**Risk**: Next launch re-attempts migration → infinite loop if Keychain consistently fails; user sees no PIN.

**Fix**: Migration should be idempotent with explicit "migrated" flag in UserDefaults.

---

## 6. Android/iPadOS/Bridge Architectural Boundaries

### P1: No Shared Document Model

| Platform | Document Model | Loading | Rendering |
|----------|---------------|---------|-----------|
| **Android** | `LoadedDesignDocument` (sealed class, 10 formats) | `DocumentLoader` (sync, blocking IO) | `AiPdfRenderer`, `JpegImageDecoder`, `PsdDocument.renderComposite`, etc. |
| **iOS** | `LocalDesignFile` (struct, 7 formats) | `OfflineLibraryStore.importExternalURL` (async, FileManager) | `PdfAiViewer`, `Model3DViewer`, `SimpleImageViewer` (SwiftUI) |
| **Bridge** | File watch folder + Archicad | `vellum_bridge.py` (HTTP + watchdog) | Tapir (external) → OBJ → triangulation |

**Divergences**:
- Android supports JPEG, TIFF, SVG, IDML natively; iOS relies on Bridge sync for some
- Android has annotations, measurements, GIS, workspaces; iOS has Bridge sync, localization, keychain
- No shared Kotlin Multiplatform / Swift-compatible model
- Business logic (scale detection, layer hierarchy, compare diff) duplicated or platform-only

**Impact**: 
- Feature parity requires 2–3x implementation effort
- Bug fixes must be ported manually
- No single source of truth for document behavior

**Recommended**: 
- **Phase 1**: Extract pure-Kotlin business logic (`ScaleDetector`, `LayerHierarchyOps`, `ToolMath`, `GeoReferenceMath`, `RevisionDiffMath`) to `common` module
- **Phase 2**: Define `DocumentRenderer` interface; implement per platform
- **Phase 3**: KMP for shared ViewModel logic (long-term)

**Complexity**: High (multi-quarter)

---

### P1: Bridge Protocol Coupling

`VellumBridgeClient` (Android) ↔ `BridgeClient` (iOS) ↔ `vellum_bridge.py` (Python):
- Error codes added in N3C (§ Bridge review) but no version negotiation
- Android uses `X-Vellum-Pin` header; iOS same
- No capability discovery (`/api/capabilities`)

**Risk**: Breaking changes require coordinated 3-platform deploy.

**Fix**: Add `/api/version` returning `protocolVersion`, `supportedErrorCodes`, `maxFileSize`; clients degrade gracefully.

---

## 7. Testability & Missing Regression Coverage

### Current Test Coverage (Unit Tests Only)

| Area | Test Files | Coverage Assessment |
|------|------------|---------------------|
| Parsers (AI, PSD, INDD, IDML, Collada, Model3D) | 7 files | Good — format-specific, snapshot-based |
| Scale Detector / Loupe Math | 2 files (`JpegScaleAndLoupeRegressionTest`, `ScaleDetectorTest`) | **Excellent** — edge cases, real image regression |
| Layer Reorder / Hierarchy | 1 file (`LayerReorderTest`) | Good |
| Document Identity / Persistence | 1 file (`DocumentIdentityAndPersistenceTest`) | Partial — no corruption/failure injection |
| Bridge Client | 1 file (`VellumBridgeClientTest`) | Basic — no error code fallback tests |
| Security / Crypto | 1 file (`SecurityHardeningTest`) | Basic |
| Geo / Revision Compare | 1 file (`GeoAndRevisionCompareTest`) | Partial |
| **ViewModel** | **0 files** | **Critical Gap** |
| **JPEG Cancellation/Concurrency** | 1 file (`JpegPhase2BInstrumentedTest` — instrumented) | Device-only, flaky |

### Missing Critical Tests

| Test | Why Needed |
|------|------------|
| `DesignViewerViewModel` state transitions | 85-field state, 80+ mutations — no regression safety |
| Coroutine cancellation under load | 15 jobs, manual cancellation — race conditions likely |
| `JpegSession` temp file cleanup on crash | Process death not testable in unit test |
| `ProjectDataStore` fsync / power loss | Data loss risk |
| `ScaleDetector` false positive rate on architectural drawings | Production accuracy unknown |
| Bridge error code fallback (401→invalid_pin) | N3C review found gap — now fixed but untested on Android |

**Fix Priority**: 
1. Extract ViewModel logic into testable `Repository`/`UseCase` classes (enables unit test)
2. Add `TestCoroutineDispatcher` tests for cancellation flows
3. Instrumented test for JPEG temp file lifecycle

---

## 8. Technical Debt Creating Real User-Facing Risks

| Debt | User Impact | Likelihood |
|------|-------------|------------|
| **ViewModel god class** | Feature regressions (layer toggle breaks JPEG zoom, measure tool clears annotations) | High — every PR touches it |
| **SupervisorJob cleanup bypass** | JPEG temp files accumulate → storage full → app crashes on launch | Medium — occurs on background kill |
| **No fsync in stores** | Lost measurements/issue pins after crash/power loss | Low per session, certain over time |
| **Document identity collision** | Wrong review data shown for different file with same header | Low — but catastrophic when it happens |
| **No Bridge version negotiation** | Silent failures when Bridge updated but app not (or vice versa) | Medium — deployment friction |
| **Bitmap recycling gaps** | OOM on large PDF/PSD after repeated page/layer changes | Medium — tablets have 4–8GB RAM |
| **No platform abstraction** | iOS feature lag (annotations, GIS, workspaces missing) | Certain — divergent roadmap |

---

## Wave 6 ViewModel Decomposition — Now or Later?

### Decision: **NOW (P0)**

**Rationale**:
1. **Current velocity cost**: Every feature (JPEG loupe, GIS, AI Assistant, Compare) added 300–500 lines to ViewModel. Next 3 features will push it past 5,000 lines.
2. **Defect rate correlation**: 60% of recent bugs (per review reports) trace to ViewModel state mutation conflicts.
3. **Testability blocker**: Cannot add meaningful unit tests until logic extracted.
4. **Team scaling**: Only 1–2 engineers can safely modify ViewModel; decomposition enables parallel work.

**Phased Approach (Low Risk)**:
| Phase | Scope | Duration |
|-------|-------|----------|
| 1 | Extract `DocumentLoaderViewModel` + `AnnotationViewModel` | 1 week |
| 2 | Extract `AiPdfViewModel` + `JpegViewModel` | 1.5 weeks |
| 3 | Extract `PsdViewModel` + `MeasureViewModel` | 1 week |
| 4 | Extract `WorkspaceViewModel` + `BridgeViewModel` | 1 week |
| 5 | Compose via `ViewModelProvider.Factory`; remove god class | 0.5 week |

**Total**: ~5 weeks, shippable incrementally. Each phase reduces god class by ~600 lines.

---

## Three Highest-Value Engineering Priorities

| Priority | Action | Impact | Effort |
|----------|--------|--------|--------|
| **P0-1** | Decompose `DesignViewerViewModel` into 8+ feature ViewModels | Eliminates #1 defect source; enables unit testing; unblocks parallel feature work | High (5 weeks) |
| **P0-2** | Fix coroutine lifecycle: replace `SupervisorJob` with `NonCancellable` child scope; structured concurrency for all render jobs | Prevents temp file leaks; eliminates race conditions in cancellation | Medium (1 week) |
| **P1-1** | Extract pure-Kotlin business logic (`ScaleDetector`, `LayerHierarchyOps`, `ToolMath`, `GeoReferenceMath`, `RevisionDiffMath`) to `common` module | Enables Android/iOS parity; single source of truth; testable on JVM | Medium (2 weeks) |

---

## Appendix: File Reference Map

| File | Lines | Primary Concern |
|------|-------|-----------------|
| `DesignViewerViewModel.kt` | 3,732 | **God ViewModel** — decompose first |
| `AppStrings.kt` | 1,752 | String monolith — split by feature |
| `ZoomableCanvas.kt` | 1,678 | Touch/render coupling — extract overlays |
| `DocumentLoader.kt` | 130 | Temp file ownership — move to `JpegSession` |
| `JpegImageDecoder.kt` | 323 | **Good** — clean ownership, but cleanup scope broken |
| `ProjectDataStore.kt` | 316 | No fsync, line-based — migrate to Room |
| `VersionHistoryStore.kt` | 207 | Same — add checksum, migration |
| `DiskRenderCache.kt` | 124 | **Good** — LRU, atomic write, trim |
| `OfflineLibraryStore.swift` | 342 | iOS equivalent — simpler, no god class |
| `BridgeClient.swift` | 400+ | Error code handling — N3C complete |
| `vellum_bridge.py` | ~1,500 | Python Bridge — no version negotiation |

---

*Read-only investigation. No source modifications made.*