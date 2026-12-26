# Vellum — Architecture Overview

**Date:** 2026-12-26  
**Repository:** `C:\Users\artus\.gemini\antigravity\scratch\Vellum`  
**Active Branch:** `engineering/autonomous-master-execution`  
**Current Commit:** `f41f77d` (UI Motion Phases 0–6 + 12/12 review fixes + K-005/K-006 splits)

---

## 1. System Architecture

Vellum is an **offline-first** design review application for large tablets (Samsung Galaxy Tab S10+ as primary target). The architecture follows these principles:

| Principle | Implementation |
|-----------|----------------|
| Offline-first | All parsing, rendering, and core UI work locally |
| Single source of truth | One `ViewerUiState` StateFlow in `DesignViewerViewModel` |
| No DI framework | Manual dependency injection via constructor parameters |
| No database | Flat file persistence (SharedPreferences, JSON, CSV) |
| Structured concurrency | `viewModelScope` primary, manual job fields for specific tasks |

---

## 2. Core Components

### 2.1 Android Application

| Module | Responsibility | Key Classes |
|--------|----------------|-------------|
| **Main** | App lifecycle, activities, intents | `MainActivity`, `AndroidManifest.xml` |
| **UI** | Compose UI, ViewModel, state | `DesignViewerApp`, `DesignViewerViewModel` |
| **Model** | Pure Kotlin data models | `DesignFormat`, `DocumentModels`, `ToolModels`, `ReviewModels` |
| **Parser** | File format parsing | `AiParser`, `PsdParser`, `InddParser`, `IdmlParser`, `SvgParser`, `TiffParser`, `JpegImageDecoder`, `Model3DParser` |
| **Android** | Android-specific I/O & services | `DocumentLoader`, `AiPdfRenderer`, `DiskRenderCache`, `AppPreferences`, `AnnotationStore`, `ProjectDataStore`, `ProjectWorkspaceStore`, `VersionHistoryStore`, `BackupManager`, `VellumBridgeClient` |

### 2.2 Document Formats

| Format | Extensions | Parser | Key Features |
|--------|------------|--------|--------------|
| Illustrator/PDF | `.ai`, `.pdf` | `AiParser`, `AiPdfRenderer` | PDF stream rendering, OCG layer toggling, page navigation |
| Photoshop | `.psd` | `PsdParser` | Layer composite, opacity/dimmed, own compositor |
| InDesign | `.indd` | `InddParser` | XMP metadata, page JPEG previews |
| IDML | `.idml` | `IdmlParser` | In-memory ZIP, spreads, pages, stories |
| SVG | `.svg` | `SvgParser` | Android renderer |
| TIFF | `.tif`, `.tiff` | `TiffParser` | Custom decoder |
| JPEG | `.jpg`, `.jpeg` | `JpegImageDecoder` | EXIF orientation, sampled decode, tiles, OOM handling |
| 3D/Archicad | `.obj`, `.stl`, `.glb`, `.dae`, `.pln` | `Model3DParser`, `ColladaParser` | OpenGL ES 2.0 viewer, orbit, section plane, BIM grouping |

### 2.3 UI State (`ViewerUiState`)

Immutable state object owned by `DesignViewerViewModel`. Contains:

- **Document state**: `document`, `fileName`, `pageCount`, `selectedSpreadIndex`
- **Rendering state**: `activeVisualBitmap`, `highResRegion`, `layerVisibility`
- **Tools state**: `currentToolMode`, `activeAnnotations`, `currentMeasurement`
- **Compare state**: `compareMode`, `compareDiffBitmap`, `compareOffsetNormX/Y`
- **GIS state**: `geoReference`, `controlPoints`, `gisOverlay`
- **Review state**: `reviewBundle` (pins, measurements, takeoffs, viewpoints)
- **UI state**: `settings`, `toast`, `errorMessage`, `assistantMessages`
- **Layer state**: `aiVisibleLayerIds`, `psdVisibleLayerIds`, `psdDimmedLayerIds`, `psdLayerOpacities`, `soloLayersSnapshot`, `isSoloActive`

### 2.4 LayerManager (Feature-Scoped Manager)

**Location:** `app/src/main/java/.../model/LayerManager.kt`

**Responsibilities:**
- AI/PSD layer visibility toggling and grouping
- Solo mode state management (restore previous state on exit)
- Layer reordering via `LayerHierarchyOps`
- Undo/redo history management for layer changes
- Default layer state reset

**State Management:**
- `soloLayersSnapshot` in `ViewerUiState` stores solo mode state
- `LayerManager.LayerHistorySnapshot` in `UndoRedoHistory` stores undo/redo snapshots

**Key Methods:**
- `toggleAiLayer()`, `setAllAiLayers()`, `toggleAiLayerGroup()`
- `togglePsdLayer()`, `setAllPsdLayers()`, `togglePsdLayerGroup()`
- `soloAiLayers()`, `soloPsdLayers()`
- `invertVisibleLayers()`, `resetLayersToDefault()`
- `undoLayerChange()`, `redoLayerChange()`
- `exitSolo()`

### 2.5 DocumentIdentity (Feature-Scoped Manager)

**Location:** `app/src/main/java/.../model/DocumentIdentity.kt`

**Responsibilities:**
- Pure Kotlin SHA-256 document fingerprinting
- Fast streaming for large files (>1MB: head + tail + length)
- Full hash for small files (≤1MB)

**Key Methods:**
- `computeFingerprint(File)`: File-based fingerprinting
- `computeFingerprint(ByteArray)`: Bytes-based fingerprinting
- Internal methods: `streamHash`, `updateLengthBytes`, `toHex32`, `fallbackUriHash`

**Note:** Android wrapper in `android/DocumentIdentity.kt` adds URI-based fingerprinting.

### 2.6 DocumentLoaderCoordinator (Feature-Scoped Manager)

**Location:** `app/src/main/java/.../model/DocumentLoaderCoordinator.kt`

**Responsibilities:**
- Format detection and DocumentLoader.loadFromUri
- Document fingerprinting via DocumentIdentity
- Review bundle loading and saving
- Recent files management (add, remove, pin, clear)

**Key Methods:**
- `loadDocumentFromUri()`: Load document + bundle from URI
- `openDocumentByFingerprint()`: Open from fingerprint without re-parsing
- `saveReviewBundle()`: Persist measurements, pins, viewpoints, bookmarks
- `getRecentFiles()`, `clearUnpinnedRecentFiles()`, `togglePinRecent()`, `removeRecent()`

**Note:** Android wrapper in `android/DocumentLoader.kt` handles file format detection and parsing.

### 2.7 AnnotationManager (Feature-Scoped Manager)

**Location:** `app/src/main/java/.../model/AnnotationManager.kt`

**Responsibilities:**
- Stroke management (add, undo, redo, clear)
- Undo/redo history with bounded depth (40 snapshots)
- Persistence via AnnotationStore

**Key Methods:**
- `addAnnotationStroke()`: Add a new stroke
- `undoAnnotation()`: Revert to previous state
- `redoAnnotation()`: Restore from redo stack
- `eraseAnnotationsNear()`: Remove strokes near a point
- `persistAnnotationsAsync()`: Save annotations to disk
- `clearAnnotations()`: Clear all annotations

**Note:** Uses `UndoRedoHistory` for state management and `AnnotationStore` for persistence.

### 2.8 RenderPipeline (Feature-Scoped Manager)

**Location:** `app/src/main/java/.../model/RenderPipeline.kt`

**Responsibilities:**
- Renderer/session lifecycle management
- Close AiPdfRenderer and JpegSession
- Job tracking (aiRenderJob, tileRenderJob, psdRenderJob, inddDecodeJob)

**Key Methods:**
- `setActiveAiRenderer()`: Set the active renderer
- `setActiveJpegSession()`: Set the active session
- `closeAiRenderer()`: Close the active renderer
- `closeJpegSession()`: Close the active session
- `closeAll()`: Close all rendering resources

**Note:** Session creation is handled by DocumentLoader; this only manages lifecycle.

### 2.9 MeasureManager (Feature-Scoped Manager)

**Location:** `app/src/main/java/.../model/MeasureManager.kt`

**Responsibilities:**
- Measurement state management (mode, line, points, unit)
- Calibration (scale ratio, distance per unit)
- Scale detection state tracking

**Key Methods:**
- `setMeasureMode()`: Change measurement mode
- `updateMeasureLine()`: Update line measurement
- `addMeasurePoint()`: Add point for path/area
- `moveMeasurePoint()`: Move existing point
- `undoMeasurePoint()`: Undo last point
- `setCalibration()`: Set scale calibration (persists to preferences)
- `clearMeasure()`: Clear all measurement state
- `clearDetectedScaleBar()`: Clear detected scale bar

### 2.10 CompareManager (Feature-Scoped Manager)

**Location:** `app/src/main/java/.../model/CompareManager.kt`

**Responsibilities:**
- Compare/revision state management (mode, split, overlay, offset)
- Revision B bitmap loading
- Diff bitmap computation and display

**Key Methods:**
- `setCompareMode()`: Change compare mode (SPLIT/OVERLAY/BLINK/DIFF)
- `setCompareSplit()`: Update split view ratio
- `setCompareOverlayAlpha()`: Update overlay transparency
- `nudgeCompareOffset()`: Adjust alignment with small deltas
- `resetCompareAlign()`: Reset offset to zero
- `snapshotCompareBefore()`: Save the 'before' state for comparison
- `setRevisionBBitmap()`: Set the Revision B bitmap
- `setDiffBitmap()`: Set the computed diff bitmap
- `clearCompareState()`: Clear all compare-related state
- `computeDiffPixels()`: Delegate to RevisionDiffMath for pixel comparison

### 2.11 WorkspaceManager (Feature-Scoped Manager)

**Location:** `app/src/main/java/.../android/WorkspaceManager.kt`

**Responsibilities:**
- Workspace CRUD operations (create, save, delete)
- Workspace document management (attach, relink)
- Workspace export/import

**Key Methods:**
- `listWorkspaces()`: List all saved workspaces
- `saveWorkspace()`: Save a workspace
- `deleteWorkspace()`: Delete a workspace
- `createWorkspace()`: Create a new workspace
- `attachRecentToWorkspace()`: Attach a recent file to a workspace
- `relinkWorkspaceDocument()`: Relink a document in a workspace
- `exportWorkspaceZip()`: Export a workspace to a ZIP file
- `importWorkspaceZip()`: Import a workspace from a ZIP file

Note: Workspace operations are Android-specific (require Context, stores).

### 2.12 BridgeManager (Feature-Scoped Manager)

**Location:** `app/src/main/java/.../android/BridgeManager.kt`

**Responsibilities:**
- Vellum Bridge file download
- Archicad 3D live pull
- Bridge discovery and status checking

**Key Methods:**
- `downloadToLocalFile()`: Download a file from Bridge to local directory
- `pullLiveArchicad3D()`: Pull live 3D from Archicad via Tapir
- `normalizeBaseUrl()`: Normalize Bridge base URL
- `discoverBridges()`: Discover Bridge servers on local network

Note: High-level operations requiring Context/ViewModel are delegated by ViewModel.

### 2.13 VersionHistoryManager (Feature-Scoped Manager)

**Location:** `app/src/main/java/.../android/VersionHistoryManager.kt`

**Responsibilities:**
- Document version snapshot management
- Save/restore/delete snapshots with annotations, layers, page index

**Key Methods:**
- `listSnapshots()`: List all snapshots for a document
- `saveSnapshot()`: Save a new snapshot
- `deleteSnapshot()`: Delete a snapshot by ID

Note: ViewModel delegates to this manager for version history operations.

---

## 3. Data Flow

### 3.1 Document Opening

```
User Action → MainActivity.onActivityResult() → openUri()
    ↓
DesignViewerViewModel.openUri()
    ↓
DocumentLoader.loadFromUri() → Detect Format → Call Parser
    ↓
Parser returns LoadedDesignDocument
    ↓
DesignViewerViewModel updates ViewerUiState
    ↓
Compose UI re-renders
```

### 3.2 Rendering Pipeline

| Format | Renderer | Cache | Notes |
|--------|----------|-------|-------|
| AI/PDF | `AiPdfRenderer` | `DiskRenderCache` + RAM | PDF stream, high-res tiles, layer patching |
| PSD | `PsdDocument.renderComposite()` | RAM only | Layer compositor, opacity/dimmed |
| JPEG | `JpegImageDecoder.JpegSession` | RAM (tiles) | `BitmapRegionDecoder`, OOM recovery |
| 3D | `Model3DGlSurface` | VRAM | OpenGL ES 2.0, VBOs, section plane |

### 3.3 Persistence

| Data | Storage | Format |
|------|---------|--------|
| Settings | `SharedPreferences` | XML |
| Recent files / Pins | `ProjectDataStore` | JSON |
| Layer presets | `AppPreferences` | SharedPreferences |
| Workspaces | `ProjectWorkspaceStore` | JSON |
| Version snapshots | `VersionHistoryStore` | JSON + sketches |
| Backups | `BackupManager` | `.zip` archives |
| Annotations | `AnnotationStore` | JSON per page |

---

## 4. Concurrency Model

### 4.1 Current State

| Scope | Type | Purpose |
|-------|------|---------|
| `viewModelScope` | `ViewModel` built-in | Primary scope for UI-related work |
| `jpegCleanupScope` | `CoroutineScope(SupervisorJob() + Dispatchers.IO)` | JPEG temp file cleanup (detached) |
| Manual `Job?` fields | 9 fields | Format-specific rendering jobs |

### 4.2 Issues

- `SupervisorJob` bypassing `viewModelScope` creates temp file leak risk
- 9 manual `Job?` fields without structured hierarchy
- Race windows between `job.cancel()` and `job = null`

### 4.3 Target State (Phase 2)

| Scope | Purpose |
|-------|---------|
| `documentLoaderScope` | Document loading jobs |
| `renderScope` | Rendering jobs |
| `cleanupScope` | Temp file cleanup with `NonCancellable` |

---

## 5. Architecture Debt

| ID | Issue | Severity | Lines | Status |
|---|-------|----------|-------|--------|
| AD-001 | `DesignViewerViewModel` god class (3,742 lines) | P0 | 3,742 | Verified |
| AD-002 | `SupervisorJob` temp file leak | P0 | 269-273 | Verified |
| AD-003 | 15+ manual `Job?` fields | P0 | Throughout | Verified |
| AD-004 | `AppStrings.kt` (1,752 lines) | P1 | 767 | ✅ Split into `AppStrings.kt`, `EnglishStrings.kt`, `DutchStrings.kt` |
| AD-005 | `ZoomableCanvas.kt` (1,678 lines) | P1 | 1,338 | ✅ Overlays extracted to `ZoomableCanvasOverlays.kt` |

### 5.1 UI Motion Layer (`ui/motion/` & `model/VellumMotionMath.kt`)
- **Pure Kotlin math:** `VellumMotionMath.kt` (bending tilt/reveal, blurred slide, menu origin sign, magnetic slider detents, toggle squash, dot matrix alpha) — covered by `VellumMotionMathTest` (11 tests).
- **Compose primitives:** `VellumTransitions.kt` (`VellumIntro`, `RevealOverlay`, `SectionTransition`, `staggerIn`, `bendingCardPress`, `blurredPageSlide`, `VellumDotMatrixLoader`), all respecting `LocalDvMotion.current.reduced`.
- **Controls & dialogs:** `DvFastExitDialog`, origin-aware `DvMenuContainer`, `DvSlider` magnetic detents, `DvSwitch` squash, `DvTextButton(isLoading)`, and `ToolRail` traveling tooltip.

---

## 6. Test Strategy

| Test Type | Location | Coverage | Status |
|-----------|----------|----------|--------|
| JVM Unit | `app/src/test/java/` | 184 tests / 31 suites | ✅ All passing |
| Format Parsers | `parser/` | Pure Kotlin | ✅ Verified |
| Model Math | `model/` | Pure Kotlin | ✅ Verified |
| Android I/O | `android/` | Partial | ⚠️ Incomplete |
| Instrumentation | `app/src/androidTest/` | Minimal | ⚠️ Gaps |

---

## 7. Known Limitations

| Issue | Impact | Workaround |
|-------|--------|------------|
| No transactional persistence | Data loss on crash | Frequent saves |
| No undo for document switching | User must re-open | Manual reversion |
| No incremental saves | Full re-save on every change | N/A |
| No network sync | Offline only | Manual backup/restore |

---

*This document is authoritative for architecture understanding. Update after any structural changes.*
