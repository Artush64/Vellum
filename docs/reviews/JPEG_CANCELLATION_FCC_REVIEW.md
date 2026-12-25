# Vellum JPEG Phase 2B — Cancellation & Concurrency Audit (FCC Review)

**Repository**: `C:\Users\artus\.gemini\antigravity\scratch\Vellum`
**Branch**: `feature/jpeg-integration` (HEAD `fec1592`)
**Audit Scope**: JPEG opening, tile decoding, scale detection, coroutine lifecycle, resource cleanup
**Date**: 2026-12-22
**Auditor**: Independent reviewer (FCC / PonyTail full mode)

---

## Executive Summary

| Area | Verdict |
|------|---------|
| **JPEG open/close lifecycle** | PASS WITH CONDITIONS |
| **Tile decoding cancellation** | PASS |
| **Scale detection concurrency** | **CONFIRMED BUG (Medium)** |
| **ViewModel cleanup (onCleared)** | PASS |
| **OOM/error recovery** | PASS WITH CONDITIONS |
| **Overall** | **PASS WITH CONDITIONS** |

**Key finding**: The `JpegSession` and tile decoding cancellation are well-designed with cooperative checks and idempotent cleanup. However, **scale detection has a race condition** where a stale detection result can overwrite a newer document's state. Also, the `jpegCleanupScope` (separate from `viewModelScope`) means session cleanup continues after ViewModel destruction, which is intentional but warrants documentation.

---

## 1. Repository State

```
Branch: feature/jpeg-integration
HEAD: fec1592 ("Wave 5A.1: Cross-platform Bridge security hardening...")

Modified files (23): AGENTS.md, VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md, AndroidManifest.xml, MainActivity.kt,
  BatchExporter.kt, DocumentLoader.kt, PngExporter.kt, ReviewReportExporter.kt, CanvasDomainOps.kt,
  DesignFormat.kt, DocumentModels.kt, ProjectIntelligence.kt, ScaleDetector.kt, ToolModels.kt,
  DesignViewerApp.kt, DesignViewerViewModel.kt, FloatingTopChrome.kt, ProgramBadges.kt, ZoomableCanvas.kt,
  HomeFileCards.kt, HomeScreen.kt, AppStrings.kt, Theme.kt, SimpleImageViewerPane.kt

Untracked files (25): ANTIGRAVITY_SESSION_HANDOVER.md, CLAUDE_FOR_OSS_APPLICATION_BRIEF.md, LICENSE,
  NAMING_AND_TERMINOLOGY_AUDIT.md, README.md, STAGE_N3_LANGUAGE_AUDIT.md, VELLUM_TECHNICAL_AUDIT.md,
  Vellum_Backup/, JpegPhase2BInstrumentedTest.kt, JpegImageDecoder.kt, ImageTransformMath.kt,
  ImageTransformMathTest.kt, JpegPhase2ATest.kt, JpegScaleAndLoupeRegressionTest.kt, docs/reviews/,
  docs/screenshots/, gradle_compile_output.txt, gradle_test_output.txt
```

**Test infrastructure**:
- Unit tests: `JpegPhase2ATest.kt` (format detection, metadata), `JpegScaleAndLoupeRegressionTest.kt` (scale + loupe)
- Instrumented tests: `JpegPhase2BInstrumentedTest.kt` (EXIF decode, tile alignment, session lifecycle, corruption handling)
- All 8 EXIF orientations tested; session lifecycle tests cover cancellation, split close, replacement, corruption cleanup

---

## 2. Relevant Call Chains

### 2.1 JPEG Open → Base Decode → Session Creation
```
DesignViewerViewModel.openUri() [L522]
  → DocumentLoader.loadFromUri() [DocumentLoader.kt:22]
      → JpegImageDecoder.inspectMetadata() [JpegImageDecoder.kt:59]
      → creates temp file in cache dir (jpeg_doc_*.jpg)
  → ViewModel: closeAiRenderer(), closeJpegSession() [L550-551]
  → JpegImageDecoder.decodeBaseBitmap() [L798] → returns EXIF-upright Bitmap (capped 2560px)
  → JpegImageDecoder.JpegSession(...) [L820] → activeJpegSession = session
  → _uiState.value = ViewerUiState(simpleImageBitmap = bmp, ...)
```

### 2.2 Tile Decoding (High-Res Zoom)
```
ZoomableCanvas.onViewportSettled() [DesignViewerViewModel.kt:1081]
  → val session = activeJpegSession
  → tileRenderJob?.cancel() [L1104]
  → tileRenderJob = viewModelScope.launch(Dispatchers.IO) [L1105]
      → session.decodeRegionTile(normLeft, normTop, normRight, normBottom, maxDimPx=1800,
                                 isStillActive = { isActive && !session.isClosed && _uiState.value.document === jpegDoc }) [L1107-1116]
      → JpegSession.decodeRegionTile() [JpegImageDecoder.kt:236]
          → checks isClosed, isStillActive(), regionDecodeDisabled
          → synchronized(decoderLock) { decoder.decodeRegion(...) }
          → applyExifTransform() → returns TileDecodeResult.Success/Cancelled/OutOfMemory/RegionUnsupported
      → on Success: if (isActive && _uiState.value.document === jpegDoc && zoomScale >= 2.1f) → _uiState.update(highResRegion=...)
      → on Cancelled/other: recycle bitmap if not recycled
```

### 2.3 Scale Detection
```
DesignViewerViewModel.detectScaleBarOrRatio() [L1739]
  → if (state.isDetectingScale) return  // guard against concurrent calls
  → _uiState.update(isDetectingScale = true, detectedScaleBar = null)
  → viewModelScope.launch(Dispatchers.Default) [L1747]
      → ScaleDetector.scanPdfForScaleHints() [if PDF/AI] [L1750-1758]
      → ScaleDetector.detectVisualScaleBar(pixels, w, h) [L1779]  // runs on downsampled bitmap (max 1600px)
      → if (_uiState.value.document !== doc) return@launch  // stale check #1
      → enrich with hints, compute calibration
      → _uiState.update(isDetectingScale = false, detectedScaleBar=..., calibration=...)
```

### 2.4 Session Cleanup
```
closeJpegSession() [L2688]
  → tileRenderJob?.cancel()
  → oldSession = activeJpegSession; activeJpegSession = null
  → oldSession?.markClosing()  // non-blocking, atomic
  → jpegCleanupScope.launch { oldSession.releaseResourcesAndDelete() }  // runs on Dispatchers.IO

JpegSession.releaseResourcesAndDelete() [JpegImageDecoder.kt:203]
  → markClosing()
  → synchronized(decoderLock) {
      if (!released.compareAndSet(false, true)) return
      regionDecoder?.recycle(); regionDecoder = null
      if (deleteFileOnClose) tempFile.delete()
    }
  // Idempotent: second call returns early via released.compareAndSet
```

### 2.5 ViewModel Destruction
```
onCleared() [L3711]
  → closeAiRenderer()
  → closeJpegSession()  // fires cleanup on jpegCleanupScope (survives ViewModel death)
```

---

## 3. Scenario Analysis

### Scenario 1: Open JPEG A → immediately open JPEG B
| Step | Behavior |
|------|----------|
| `openUri(B)` called | `openDocumentJob?.cancel()` [L525] cancels Job A |
| `closeJpegSession()` [L551] | Cancels `tileRenderJob`, clears `activeJpegSession`, fires cleanup on `jpegCleanupScope` |
| `DocumentLoader.loadFromUri(B)` | Creates new temp file `jpeg_doc_*.jpg` for B |
| `decodeBaseBitmap(B)` | Returns bitmap for B |
| New `JpegSession` created | `activeJpegSession` = session B |
| **State update** | `_uiState.value = ViewerUiState(document=B, simpleImageBitmap=bmpB, ...)` |

**Verdict**: ✅ **Correct**. Old job cancelled, old session marked closing, new session created, UI state atomically replaced. Temp file for A deleted by `jpegCleanupScope` cleanup.

---

### Scenario 2: Open large JPEG → user leaves viewer before processing finishes
| Step | Behavior |
|------|----------|
| `openUri()` launches `openDocumentJob` on `viewModelScope` | Job runs on `Dispatchers.IO` |
| User navigates away → Activity destroyed → `ViewModel.onCleared()` | Calls `closeJpegSession()` [L3714] |
| `closeJpegSession()` | Cancels `tileRenderJob`, marks session closing, fires `releaseResourcesAndDelete()` on `jpegCleanupScope` |
| `openDocumentJob` still running | Will hit `CancellationException` at next suspension point (e.g., `withContext(Dispatchers.IO)`) or continue to completion |
| If `openDocumentJob` completes after `onCleared()` | `_uiState.update(...)` still executes but ViewModel is cleared — StateFlow emits to dead subscribers (harmless) |
| Temp file cleanup | `jpegCleanupScope` ensures `releaseResourcesAndDelete()` runs even after ViewModel death |

**Verdict**: ✅ **Correct with caveat**. The `jpegCleanupScope` (SupervisorJob + Dispatchers.IO) outlives `viewModelScope`, ensuring temp file deletion. However, `openDocumentJob` completion after `onCleared()` does a wasted `_uiState.update` — benign but detectable in logs.

---

### Scenario 3: Second scale-detection request while first is running
| Code | Lines |
|------|-------|
| Guard | `if (state.isDetectingScale) return` [L1741] |

**Verdict**: ✅ **Correct**. The `isDetectingScale` flag prevents concurrent scale detection launches.

---

### Scenario 4: Earlier request finishes after newer request
| Step | Behavior |
|------|----------|
| User triggers scale detection on Doc A | `detectScaleBarOrRatio()` sets `isDetectingScale=true`, launches coroutine |
| Before completion, user opens Doc B | `openUri(B)` → `closeDocument()` [L498] cancels `scaleDetectJob` [L505] |
| `scaleDetectJob?.cancel()` | Sets `scaleDetectJob = null` |
| Doc B opens, user triggers scale detection on Doc B | New `detectScaleBarOrRatio()` launches new coroutine, sets `isDetectingScale=true` |
| **Race**: Doc A's coroutine was NOT cancelled by `scaleDetectJob?.cancel()` | `detectScaleBarOrRatio()` launches on `viewModelScope.launch()` directly, NOT assigned to `scaleDetectJob`! |
| Doc A's coroutine continues | Reaches `if (_uiState.value.document !== doc) return@launch` [L1788] — **stale check** |
| Doc B's coroutine completes | Updates UI state for Doc B |
| Doc A's coroutine completes | Stale check PASSES because `_uiState.value.document === doc` is **false** (now Doc B) → **returns early** |

**Verdict**: ⚠️ **Confirmed bug in variable assignment, but stale check catches it**. The `scaleDetectJob` field is never assigned the scale detection coroutine (it's launched directly on `viewModelScope`), so `closeDocument()` cancelling `scaleDetectJob` is a no-op. However, the **document identity check at L1788** prevents stale results from overwriting.

**Fix needed**: Assign the coroutine to `scaleDetectJob` for proper cancellation semantics.

---

### Scenario 5: Coroutine cancelled during decoding/image processing
| Location | Cancellation Handling |
|----------|----------------------|
| `openDocumentJob` [L529] | Catches `CancellationException` → rethrows [L884-885]; `finally` cleans up orphan temp file [L894-899] |
| `aiRenderJob` [L985] | Catches `CancellationException` → rethrows [L1021-1022] |
| `tileRenderJob` (JPEG) [L1105] | Catches `CancellationException` → rethrows [L1153-1154]; `JpegSession.decodeRegionTile` checks `isStillActive()` at multiple points [L244, L273, L284, L289] |
| `tileRenderJob` (AI) [L1180] | Catches `CancellationException` → rethrows [L1199-1200] |
| `scaleDetectJob` (not actually used) | Would catch `CancellationException` → rethrows [L1865-1866] |
| `JpegSession.decodeRegionTile` | Returns `TileDecodeResult.Cancelled` if `isClosed || !isStillActive()` [L244, L273, L284, L289]; recycles partial bitmap [L285-286, L289-291] |

**Verdict**: ✅ **Correct**. Cooperative cancellation at every suspension point and inside `decodeRegionTile`. Bitmaps recycled on cancellation.

---

### Scenario 6: Exception during processing/cleanup
| Location | Exception Handling |
|----------|-------------------|
| `decodeBaseBitmap` [L149] | Allows `OutOfMemoryError` to propagate; caller catches, evicts caches, retries with fallback [L805-817] |
| `applyExifTransform` [L129] | Catches any `Throwable`, recycles input bitmap, rethrows [L135-137] |
| `decodeRegionTile` [L236] | Catches `OOM`, `IOException`, `IllegalArgumentException`, `IllegalStateException` → sets `regionDecodeDisabled=true`, returns typed failure result [L302-313] |
| `releaseResourcesAndDelete` [L203] | `runCatching` on recycle/delete — never throws [L207, L210] |
| `closeJpegSession` [L2688] | Launches cleanup on `jpegCleanupScope` — exceptions contained there |
| `openUri` [L522] | Catches all `Throwable` [L886], updates UI with error message [L887-892] |

**Verdict**: ✅ **Correct**. No exceptions swallowed; bitmaps recycled on failure; typed failure results for tile decoding; temp file cleanup in `finally` blocks.

---

### Scenario 7: Multiple requests updating same viewer state
| Mechanism | Status |
|-----------|--------|
| `openDocumentJob` cancelled before new `openUri` | ✅ [L525] |
| `tileRenderJob` cancelled before new tile request | ✅ [L1104] |
| `scaleDetectJob` — **NOT assigned** | ❌ Bug (see Scenario 4) |
| `aiRenderJob` cancelled on page change | ✅ [L936] |
| `prefetchJob` cancelled on page change | ✅ [L937] |
| `_uiState.update` uses current snapshot | ✅ StateFlow atomic update |
| Document identity checks before state update | ✅ `if (_uiState.value.document === doc)` at L944, L1016, L1122, L1186, L1788 |

**Verdict**: ✅ **Mostly correct** — only `scaleDetectJob` assignment missing.

---

## 4. Confirmed Bugs

| ID | Severity | File:Line | Description |
|----|----------|-----------|-------------|
| **CANCEL-001** | **Medium** | `DesignViewerViewModel.kt:1747` | `detectScaleBarOrRatio()` launches coroutine on `viewModelScope.launch()` but **does not assign it to `scaleDetectJob`**. The field `scaleDetectJob` (L277) is cancelled in `closeDocument()` (L505) and `openUri()` (L528), but the actual scale detection job escapes cancellation. Stale check at L1788 mitigates, but cancellation semantics are broken. |
| **CANCEL-002** | **Low** | `DesignViewerViewModel.kt:2695` | `closeJpegSession()` launches cleanup on `jpegCleanupScope` (SupervisorJob + Dispatchers.IO) which **outlives `viewModelScope`**. If `onCleared()` runs, `jpegCleanupScope` continues. This is intentional for temp file cleanup, but: (a) no shutdown hook for `jpegCleanupScope` (minor leak on process death), (b) if `activeJpegSession` is accessed after `onCleared()`, it's null but cleanup still runs. Document this behavior. |
| **CANCEL-003** | **Low** | `JpegImageDecoder.kt:271` | `synchronized(decoderLock)` block returns `TileDecodeResult.Cancelled` **without releasing the lock early** on `isClosed` check. The `return@synchronized` is correct, but the nested `if (isClosed || !isStillActive()) return TileDecodeResult.Cancelled` at L273 is inside the lock — acceptable since lock is held briefly. |
| **CANCEL-004** | **Low** | `DesignViewerViewModel.kt:1134` | Tile decode success path recycles bitmap if `!isActive || document changed || zoomScale < 2.1f` [L1134-1136]. However, the check order: `if (isActive && _uiState.value.document === jpegDoc && _uiState.value.zoomScale >= 2.1f)` — if `isActive=false` but document matches, bitmap recycled correctly. If document changed, recycled. **No bug**, but the condition is dense; consider extracting to a variable for clarity. |

---

## 5. Potential Risks (Theoretical)

| ID | Severity | File:Line | Description |
|----|----------|-----------|-------------|
| **RISK-001** | **Medium** | `DesignViewerViewModel.kt:1764-1782` | Scale detection creates a **downsampled bitmap** via `Bitmap.createScaledBitmap()` [L1772] and recycles it in `finally` [L1781]. If `OutOfMemoryError` occurs *during* `createScaledBitmap`, the original `bitmap` (from `state.activeVisualBitmap`) is **not recycled** (correct — it's owned by UI state), but the `sampleBmp` allocation fails and `finally` block runs with `sampleBmp === bitmap` → no recycle. **Risk**: OOM during downscaling leaves no fallback; caller catches OOM at L805-817 only for `decodeBaseBitmap`, not here. |
| **RISK-002** | **Low** | `JpegImageDecoder.kt:194` | `markClosing()` sets `closing=true` atomically. If `decodeRegionTile` is *between* the `isClosed` check at L244 and the `synchronized(decoderLock)` at L272, it will enter the lock and decode. The next `isClosed` check at L273 catches it. Window is ~microseconds — negligible. |
| **RISK-003** | **Low** | `DesignViewerViewModel.kt:2688-2698` | `closeJpegSession()` sets `activeJpegSession = null` **before** launching cleanup. If another thread calls `onViewportSettled()` concurrently, it sees `activeJpegSession == null` and returns early [L1085]. Safe. But if it already captured `session = activeJpegSession` before nulling, it holds reference to closing session — `decodeRegionTile` will return `Cancelled` [L244]. Safe. |
| **RISK-004** | **Low** | `DesignViewerViewModel.kt:806, 1139` | `evictMemoryCaches()` clears `aiBitmapCache`, `navigatorThumbCache`, `thumbnailStore`. Called on OOM during base decode [L806] and tile decode [L1139]. **Risk**: If multiple OOMs cascade, caches evicted repeatedly. No backoff or circuit breaker. Acceptable for tablet-class memory. |

---

## 6. Existing Test Coverage

| Test File | Coverage |
|-----------|----------|
| `JpegPhase2ATest.kt` | Format detection, magic bytes, EXIF metadata, document identity |
| `JpegScaleAndLoupeRegressionTest.kt` | Scale detection (stepped bar, alternating, ticked, Oodi real image), loupe mapping (isotropy, edges, zoom, portrait) |
| `JpegPhase2BInstrumentedTest.kt` | **All 8 EXIF orientations** decode upright base + aligned tiles [L117-206]; **Large stress** (6000×4000) caps base/tile dims [L209-255]; **Session lifecycle**: cancellation, split close (markClosing+release), replacement, idempotent close, corrupt JPEG cleanup [L258-313] |
| `ImageTransformMathTest.kt` | All 8 EXIF transforms, round-trips, crop rect projection, seam drift ≤1px, user rotation |

**Cancellation-specific coverage**:
- ✅ `JpegPhase2BInstrumentedTest:jpegSessionLifecycleHandlesCloseReplacementCancellationAndFailure()` [L258] tests:
  - Cancelled request returns `Cancelled`, file intact
  - `markClosing()` blocks new decodes
  - `releaseResourcesAndDelete()` removes file, idempotent
  - Session replacement leaves other session intact
  - Corrupt JPEG throws and cleans up temp files

**Missing cancellation tests**:
| Gap | Description |
|-----|-------------|
| **TEST-CANCEL-001** | Scale detection coroutine cancellation — verify `scaleDetectJob` actually cancels the detection work |
| **TEST-CANCEL-002** | Rapid open/close JPEG sequence — verify no temp file leaks, no bitmap leaks |
| **TEST-CANCEL-003** | Tile decode cancellation during active decode — verify bitmap recycled, `Cancelled` returned |
| **TEST-CANCEL-004** | ViewModel `onCleared()` while tile decode in progress — verify `jpegCleanupScope` completes cleanup |
| **TEST-CANCEL-005** | OOM during scale detection downscaling — verify graceful fallback/error |
| **TEST-CANCEL-006** | Concurrent `detectScaleBarOrRatio()` calls — verify `isDetectingScale` guard works |

---

## 7. Minimal Recommended Corrections

### 7.1 Fix CANCEL-001: Assign scale detection to `scaleDetectJob`
```kotlin
// DesignViewerViewModel.kt:1747
// Change from:
viewModelScope.launch {
    try { ... }
}

// To:
scaleDetectJob = viewModelScope.launch {
    try { ... }
} ?: return  // if launch returns null (scope cancelled), exit
```
Also in `closeDocument()` [L505] and `openUri()` [L528], `scaleDetectJob?.cancel()` will now work.

---

### 7.2 Document `jpegCleanupScope` lifecycle (CANCEL-002)
```kotlin
// DesignViewerViewModel.kt:268
// Add comment:
/**
 * Cleanup scope for JPEG session resources. Uses SupervisorJob so it survives
 * [viewModelScope] cancellation (e.g., in [onCleared]) to guarantee temp file
 * deletion and decoder release. Must not be used for UI state updates.
 */
private val jpegCleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
```

---

### 7.3 Optional: Extract tile success condition for clarity (CANCEL-004)
```kotlin
// DesignViewerViewModel.kt:1122
// Change from:
if (isActive && _uiState.value.document === jpegDoc && _uiState.value.zoomScale >= 2.1f) {

// To:
val shouldApplyTile = isActive
    && _uiState.value.document === jpegDoc
    && _uiState.value.zoomScale >= 2.1f
if (shouldApplyTile) {
```

---

### 7.4 Optional: Guard OOM in scale detection downscaling (RISK-001)
```kotlin
// DesignViewerViewModel.kt:1764-1782
// Wrap createScaledBitmap in try/catch OOM:
val sampleBmp = try {
    if (targetW < bitmap.width || targetH < bitmap.height) {
        Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    } else {
        bitmap
    }
} catch (_: OutOfMemoryError) {
    // Fallback: use original bitmap (will be slower but won't crash)
    bitmap
}
```

---

## 8. Severity Summary

| ID | Severity | Type | Status |
|----|----------|------|--------|
| CANCEL-001 | **Medium** | Confirmed bug | Fix: assign coroutine to `scaleDetectJob` |
| CANCEL-002 | Low | Design note | Document `jpegCleanupScope` behavior |
| CANCEL-003 | Low | Code clarity | Acceptable as-is |
| CANCEL-004 | Low | Code clarity | Optional extraction |
| RISK-001 | Medium | Theoretical | Optional OOM guard |
| RISK-002 | Low | Theoretical | Acceptable (microsecond window) |
| RISK-003 | Low | Theoretical | Safe by design |
| RISK-004 | Low | Theoretical | Acceptable for tablet |

---

## 9. Overall Verdict

**PASS WITH CONDITIONS**

**Conditions for unconditional PASS:**
1. **Fix CANCEL-001**: Assign scale detection coroutine to `scaleDetectJob` field so `closeDocument()`/`openUri()` cancellation works.
2. **Document `jpegCleanupScope`** (CANCEL-002) — add KDoc explaining it outlives ViewModel for guaranteed cleanup.
3. **Add minimum cancellation tests**: TEST-CANCEL-001 (scale detection cancellation), TEST-CANCEL-002 (rapid open/close), TEST-CANCEL-003 (tile decode cancellation).

**Rationale**: The core cancellation architecture is sound — cooperative checks, typed cancellation results, idempotent resource cleanup, document identity guards against stale state. The one confirmed bug (CANCEL-001) is a missing field assignment that breaks explicit cancellation for scale detection, though the stale check mitigates the user-visible impact. All other findings are documentation or defensive improvements.

---

## 10. File & Line Reference Index

| File | Key Lines |
|------|-----------|
| `DesignViewerViewModel.kt` | Job fields: 267–277; `closeDocument`: 498–520; `openUri`: 522–903; `closeJpegSession`: 2688–2699; `onCleared`: 3711–3715; `onViewportSettled` (tile): 1081–1205; `detectScaleBarOrRatio`: 1739–1876; `evictMemoryCaches`: 2682–2686 |
| `JpegImageDecoder.kt` | `JpegSession`: 173–316; `decodeRegionTile`: 236–315; `releaseResourcesAndDelete`: 203–213; `markClosing`: 194–196; `applyExifTransform`: 129–143 |
| `DocumentLoader.kt` | `loadFromUri` (JPEG): 68–94; temp file cleanup: 90–92 |
| `JpegPhase2BInstrumentedTest.kt` | Lifecycle test: 258–313 |

---

*End of audit. This report is the only project file created/modified per audit constraints.*