# Vellum — Engineering Decisions

**Last Updated:** 2026-12-25  
**Session:** Autonomous Master Engineering Execution (COMPLETED - Verification Phase)  

---

## Current Session Decisions (2026-12-25)

No decisions made yet (session completed verification phase only).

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

### Coroutine Lifecycle Fix (D-003)

**Current:** `jpegCleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)`  
**Proposed:** `jpegCleanupScope = CoroutineScope(viewModelScope.job + NonCancellable + Dispatchers.IO)`

**Rationale:** `SupervisorJob` suppresses cancellation, allowing cleanup to continue after ViewModel cleared. Child with `NonCancellable` ensures:
- Cleanup runs even if parent cancelled
- Process death still cleans up
- Structured concurrency maintained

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
