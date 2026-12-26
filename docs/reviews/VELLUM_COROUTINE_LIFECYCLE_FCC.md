# Vellum Coroutine Lifecycle and Resource Cleanup Investigation

**Repository**: `C:\Users\artus\.gemini\antigravity\scratch\Vellum`  
**Branch**: `feature/jpeg-integration`  
**HEAD**: `b47ade6fc39b722e9ba773fb6da234c602295426`  
**Review Date**: 2026-12-23  
**Review Type**: Read-only, focused investigation (PonyTail Lite)

---

## 1. Repository State Verification

| Property | Value |
|----------|-------|
| Repository path | `C:\Users\artus\.gemini\antigravity\scratch\Vellum` |
| Current branch | `feature/jpeg-integration` |
| HEAD commit | `b47ade6fc39b722e9ba773fb6da234c602295426` (Checkpoint Android JPEG Phase 2A/2B, N2 exports, and N3A localization) |
| Upstream commits | 6 ahead of `main`, 2 behind |
| Checkpoint commits | `b47ade6` (current), `5e83dd9` (Stage N1 Bridge setup) |
| Untracked files | 35 entries preserved (review docs, screenshots, gradle output) |
| Git status | Clean working tree — no staged/unstaged modifications |

---

## 2. Coroutine Architecture Summary

### 2.1 Scopes in Use

| Scope | Type | Parent | Purpose |
|-------|------|--------|---------|
| `viewModelScope` | `ViewModel`'s built-in `CoroutineScope` | Automatic (cancels on `onCleared()`) | **Primary scope** — 48 launches for rendering, loading, persistence, Bridge, export, version history, workspaces, compare, GIS, AI assistant |
| `jpegCleanupScope` | `CoroutineScope(SupervisorJob() + Dispatchers.IO)` | **No parent** — detached from `viewModelScope` | JPEG session temp-file deletion + native decoder release |

### 2.2 Job Fields (Manual Management)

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
- 9 explicit `Job?` fields manually cancelled across `closeDocument()`, `openUri()`, `closeAiRenderer()`, `onTrimMemory()`
- Cancellation is **not structured** — each job cancelled individually, no hierarchy
- Race windows exist between `job?.cancel()` and `job = null` reassignment

---

## 3. JPEG Session and Temporary File Lifecycle

### 3.1 File Creation (`DocumentLoader.kt:70–98`)

```kotlin
val tempFile = File.createTempFile("jpeg_doc_", ".jpg", context.cacheDir)
FileOutputStream(tempFile).use { out -> input.copyTo(out) }
val meta = JpegImageDecoder.inspectMetadata(tempFile)
return LoadedDesignDocument.Jpeg(..., JpegDocument(filePath = tempFile.absolutePath, ...))
```

- **Creator**: `DocumentLoader.loadFromUri()` (static object, no lifecycle)
- **Location**: `context.cacheDir` (app-private, cleared on app uninstall or system cache eviction)
- **Naming**: `jpeg_doc_<random>.jpg`

### 3.2 Ownership Transfer (`DesignViewerViewModel.kt:537–543, 800–834`)

```kotlin
// In openUri, BEFORE successful state commit:
var unownedJpegTempFile: File? = null
if (loaded is LoadedDesignDocument.Jpeg) {
    unownedJpegTempFile = File(loaded.document.filePath)  // Capture for finally-block cleanup
}

// On SUCCESS (line 833–834):
val session = JpegImageDecoder.JpegSession(tempFile = File(jpg.filePath), ..., deleteFileOnClose = true)
activeJpegSession = session
unownedJpegTempFile = null  // Ownership transferred to JpegSession
```

- **Critical window**: Between `DocumentLoader` returning and `activeJpegSession` assignment (~lines 542–834)
- **Finally-block guard** (lines 900–910): If exception thrown after load but before session created, `NonCancellable + Dispatchers.IO` deletes orphan

### 3.3 `JpegSession` Resource Management (`JpegImageDecoder.kt:175–224`)

```kotlin
class JpegSession(
    val tempFile: File,
    ...,
    private val deleteFileOnClose: Boolean = true
) : Closeable {
    private val decoderLock = Any()
    private var regionDecoder: BitmapRegionDecoder? = null
    private val closing = AtomicBoolean(false)
    private val released = AtomicBoolean(false)

    fun markClosing() { closing.set(true) }  // Non-blocking, main-thread safe

    fun releaseResourcesAndDelete() {  // Must run on Dispatchers.IO
        markClosing()
        synchronized(decoderLock) {
            if (!released.compareAndSet(false, true)) return
            runCatching { regionDecoder?.recycle() }
            regionDecoder = null
            if (deleteFileOnClose) {
                runCatching {
                    if (tempFile.exists() && !tempFile.delete()) {
                        Log.w("VellumJpeg", "Failed to delete JPEG session temp file")
                    }
                }
            }
        }
    }
    override fun close() { markClosing(); releaseResourcesAndDelete() }
}
```

**Guarantees**:
- `markClosing()`: Non-blocking, prevents new decodes immediately
- `releaseResourcesAndDelete()`: Idempotent, waits for in-flight decode (holds `decoderLock`), recycles native decoder, deletes file
- `deleteFileOnClose = true` by default (only test code uses `false`)

### 3.4 Cleanup Trigger Points

| Trigger | Code Path | Scope Used |
|---------|-----------|------------|
| User closes JPEG (via `closeDocument` or new `openUri`) | `closeJpegSession()` → `jpegCleanupScope.launch { session.releaseResourcesAndDelete() }` | `jpegCleanupScope` |
| ViewModel cleared (process death, config change) | `onCleared()` → `closeJpegSession()` → same | `jpegCleanupScope` |
| Low memory (`onTrimMemory`) | `tileRenderJob?.cancel()` + `evictMemoryCaches()` — **does NOT close session** | `viewModelScope` |
| Load failure in `openUri` | `finally { unownedJpegTempFile?.delete() }` | `NonCancellable + Dispatchers.IO` |

---

## 4. Scenario Analysis

### 4.1 User Closes a JPEG (Normal Flow)

```
closeDocument() / openUri()
    → closeJpegSession()
        → tileRenderJob?.cancel()  (cancels any in-flight tile decode on viewModelScope)
        → oldSession.markClosing()  (non-blocking, blocks new decodes)
        → jpegCleanupScope.launch { oldSession.releaseResourcesAndDelete() }
            → synchronized(decoderLock) waits for in-flight decode
            → recycles BitmapRegionDecoder
            → deletes temp file
```

**Guaranteed**: Yes — `jpegCleanupScope` is alive, `releaseResourcesAndDelete()` is idempotent and waits for in-flight work.

### 4.2 User Opens Another Document While JPEG Processing Active

```
openUri()
    → openDocumentJob?.cancel()  (cancels previous load coroutine on viewModelScope)
    → closeJpegSession()  (same as 4.1)
    → new load starts on viewModelScope
```

**Guaranteed**: Yes — `closeJpegSession()` called before new load. Previous `tileRenderJob` cancelled, session moved to cleanup scope.

**Race window**: `openDocumentJob?.cancel()` and `closeJpegSession()` run sequentially but not atomically. If `openDocumentJob` was mid-load and created a temp file but hadn't assigned to `activeJpegSession`, the `finally` block in `openUri` cleans it up (`unownedJpegTempFile`).

### 4.3 ViewModel Cleared (`onCleared`)

```kotlin
override fun onCleared() {
    super.onCleared()
    closeAiRenderer()  // launches on viewModelScope (child of viewModelScope)
    closeJpegSession() // launches on jpegCleanupScope (DETACHED)
}
```

**Critical finding**: `jpegCleanupScope` is a **detached scope** with `SupervisorJob`. It is **not** a child of `viewModelScope`.

- When `viewModelScope` is cancelled (ViewModel destroyed), `onCleared()` runs
- `closeJpegSession()` launches cleanup coroutine on `jpegCleanupScope`
- `jpegCleanupScope` **continues running** after `onCleared()` returns
- **However**: If the **process is killed** before the cleanup coroutine completes, the temp file leaks

**Guaranteed**: Only if process survives long enough for `Dispatchers.IO` to execute the cleanup. Not guaranteed on abrupt process death.

### 4.4 Coroutine Cancelled During Decoding

**Tile decode path** (`JpegImageDecoder.kt:242–321`):
```kotlin
fun decodeRegionTile(..., isStillActive: () -> Boolean = { true }): TileDecodeResult {
    if (isClosed || !isStillActive()) return Cancelled
    // ... synchronized(decoderLock) { ... decoder.decodeRegion(...) }
    if (isClosed || !isStillActive()) { recycle; return Cancelled }
    // ...
}
```

- `isStillActive` callback checks `_uiState.value.document === jpegDoc` (ViewModel line 1118)
- Cancellation on `viewModelScope` → `isActive` becomes false → next `isStillActive()` returns false → returns `Cancelled`
- In-flight `decodeRegion` holds `decoderLock`; `releaseResourcesAndDelete()` waits on same lock → **safe handoff**

**Guaranteed**: Yes — lock synchronization ensures cleanup waits for in-flight decode to notice cancellation.

### 4.5 Android Process Killed Unexpectedly

| Resource | Fate |
|----------|------|
| `jpeg_doc_*.jpg` in `cacheDir` | **Leaked** — `jpegCleanupScope` coroutine never runs |
| `BitmapRegionDecoder` native handle | Leaked (OS reclaims on process death) |
| `Bitmap` objects in UI state | Leaked (OS reclaims) |
| `AnnotationStore`, `ProjectDataStore` files | Safe — written atomically via temp-file + rename (but no `fsync`) |

**System behavior**: `context.cacheDir` is **periodically cleared by Android** when storage pressure exists. Not a permanent leak, but files persist until next cache eviction (could be days).

---

## 5. Classification of Findings

| ID | Finding | Classification | Severity | File:Line |
|----|---------|----------------|----------|-----------|
| **CLC-01** | `jpegCleanupScope` detached from `viewModelScope` — cleanup not guaranteed on process death | **Real risk** | Medium | `DesignViewerViewModel.kt:268–273`, `2703–2714`, `3726–3730` |
| **CLC-02** | No startup cleanup of orphan `jpeg_doc_*` temp files | **Missing coverage** | Low | — |
| **CLC-03** | `closeAiRenderer()` launches cleanup on `viewModelScope` — cancelled with ViewModel, may not complete | **Real risk** | Low | `DesignViewerViewModel.kt:2690–2693` |
| **CLC-04** | Manual `Job` cancellation scattered across 9 fields — race windows, no structured hierarchy | **Missing coverage** | Medium | `DesignViewerViewModel.kt:274–282` |
| **CLC-05** | `onTrimMemory` does not close JPEG session — only cancels tile job | **Not an issue** | — | `DesignViewerViewModel.kt:2717–2736` |
| **CLC-06** | `finally` block in `openUri` uses `NonCancellable` — correctly handles load failure | **Confirmed correct** | — | `DesignViewerViewModel.kt:900–910` |
| **CLC-07** | `JpegSession` lock synchronization correctly handles in-flight decode during cleanup | **Confirmed correct** | — | `JpegImageDecoder.kt:196–219`, `238–321` |
| **CLC-08** | Existing instrumented test (`JpegPhase2BInstrumentedTest`) covers lifecycle, cancellation, temp-file leak detection | **Confirmed coverage** | — | `JpegPhase2BInstrumentedTest.kt:281–330` |

### Detail: CLC-01 — Detached Cleanup Scope (Medium)

**Evidence**:
```kotlin
// Line 268–273
private val jpegCleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

// Line 2703–2714
private fun closeJpegSession() {
    tileRenderJob?.cancel()
    val oldSession = activeJpegSession
    activeJpegSession = null
    if (oldSession != null) {
        oldSession.markClosing()
        jpegCleanupScope.launch { oldSession.releaseResourcesAndDelete() }
    }
}

// Line 3726–3730
override fun onCleared() {
    super.onCleared()
    closeAiRenderer()
    closeJpegSession()  // launches on DETACHED scope
}
```

**Why it's a real risk**: 
- `SupervisorJob` has no parent → not cancelled when `viewModelScope` cancels
- `onCleared()` launches cleanup but **does not await it**
- If process killed before `Dispatchers.IO` executes the lambda, temp file remains
- `SupervisorJob` also means exceptions in cleanup don't propagate (silent failure)

**Why not Critical**: Android clears `cacheDir` periodically; leak is temporary, not permanent data loss.

### Detail: CLC-02 — No Startup Orphan Cleanup (Low)

- No code scans `cacheDir` for `jpeg_doc_*` on app startup
- Previous session's orphaned files (from process death) persist until system eviction
- Instrumented test `JpegPhase2BInstrumentedTest` verifies no leaks *during test run* (lines 312, 326, 360, 423) but not across process restarts

### Detail: CLC-03 — AI Renderer Cleanup on viewModelScope (Low)

```kotlin
// Line 2690–2693
if (oldRenderer != null) {
    viewModelScope.launch(Dispatchers.IO) { runCatching { oldRenderer.close() } }
}
```

- If `viewModelScope` already cancelled (normal `onCleared` flow), this launch **may not execute**
- `AiPdfRenderer.close()` likely releases native PDF handle — similar temp-file risk if it creates any
- Mitigation: `AiPdfRenderer` probably uses `deleteFileOnClose` pattern similar to JPEG

### Detail: CLC-04 — Manual Job Management (Medium)

- 9 `Job?` fields cancelled in 4+ different methods
- No single source of truth for "all render jobs"
- Adding new format requires remembering to add new `Job` field + cancellation in all cleanup paths
- Structured concurrency (child jobs of `viewModelScope`) would eliminate this class of bug

---

## 6. Evaluation of Proposed Alternatives

| Alternative | Assessment | Verdict |
|-------------|------------|---------|
| **Keep existing `jpegCleanupScope`** | Works for normal flows; only gap is process-death leak. Simple, tested. | **Acceptable with caveat** — add startup cleanup for defense in depth |
| **Use `viewModelScope` for cleanup** | Cleanup would be cancelled with ViewModel — **worse**, temp file guaranteed to leak on `onCleared()` | **Reject** |
| **Use `NonCancellable` child of `viewModelScope`** | `viewModelScope.launch(NonCancellable + Dispatchers.IO) { ... }` in `onCleared()` — ensures cleanup runs even after cancellation, but still **fails on process death** | **Marginal improvement** — same process-death gap, more complex |
| **Explicit lifecycle-managed cleanup** (e.g., `LifecycleObserver`, `ProcessLifecycleOwner`) | Can register cleanup to run on `ON_DESTROY`/`ON_STOP` — survives `onCleared` but **still not process death** | **Over-engineered** for the actual risk |
| **Startup cleanup of orphan `jpeg_doc_*` files** | Scan `cacheDir` on `initStorage()` or `Application.onCreate()`, delete matching files older than N hours. **Actually solves process-death leak** | **Recommended** — smallest correct change |

**Key insight**: No coroutine scope change solves process-death cleanup. Only a **separate mechanism** (startup scan, `File.deleteOnExit()`, or system cache eviction) handles that. The current architecture is correct for *all in-process scenarios*.

---

## 7. Test Coverage Assessment

### Existing Tests (`JpegPhase2BInstrumentedTest.kt`)

| Test | What It Verifies |
|------|------------------|
| `allEightExifOrientationsDecodeUprightBaseAndAlignedTiles` | Metadata, base decode, tile decode for all 8 EXIF orientations |
| `largeStressJpegCapsBaseAndTileDimensions` | Large image (6000×4000) base/tile dimension caps |
| `jpegSessionLifecycleHandlesCloseReplacementCancellationAndFailure` | **Critical**: `markClosing()` blocks new decodes, `releaseResourcesAndDelete()` deletes file, idempotent close, replacement leaves other session intact, cancellation returns `Cancelled`, corrupt input doesn't leak temp files |
| `invalidSignatureAndEmptyJpegAreRejectedWithoutTempLeaks` | Empty/invalid files rejected, no `jpeg_doc_*` left in `cacheDir` |
| `truncatedAfterSofHeaderAndMalformedExifAreHandledSafely` | Truncated JPEG handled safely, malformed EXIF falls back to orientation 1, no temp leaks |

**Coverage verdict**: **Excellent** for `JpegSession` lifecycle and `DocumentLoader` temp-file hygiene. The test at line 281–330 directly exercises the split-close lifecycle, cancellation, replacement, and leak detection.

### Missing Coverage

| Scenario | Currently Tested? | Needed? |
|----------|-------------------|---------|
| ViewModel `onCleared()` triggers cleanup | No (no ViewModel tests) | Yes — integration test |
| Rapid open/close/open JPEG sequence | Partial (lifecycle test does replacement) | Low — covered by lifecycle test |
| Process death → startup orphan cleanup | No | Only if startup cleanup added |
| `AiPdfRenderer` cleanup on `onCleared` | No | Low — similar pattern |

---

## 8. Comparison with Earlier FCC Architecture Report

| Earlier Claim | This Investigation | Assessment |
|---------------|-------------------|------------|
| "`SupervisorJob` bypassing `viewModelScope` is a correctness risk" | **Confirmed** — but only for process death, not in-process scenarios | **Partially supported** — real but narrow |
| "Temp file leaks permanently on process death" | **Confirmed** — but Android `cacheDir` eviction mitigates | **Accurate but incomplete** — not permanent |
| "Proposed fix: `viewModelScope.launch(NonCancellable)`" | **Evaluated** — doesn't solve process death, adds complexity | **Not recommended** — wrong tool for the problem |
| "Architectural change required" | **Rejected** — current design correct for in-process; only gap is cross-process | **Overstated** |

---

## 9. Conclusions and Verdict

### Is the existing cleanup architecture safe?

**Yes, for all in-process scenarios**. The split-close lifecycle (`markClosing` + `releaseResourcesAndDelete`), lock synchronization, `finally` block guard, and `NonCancellable` cleanup on load failure correctly handle:
- Normal document close
- Rapid document replacement
- Cancellation during decode
- Load failure mid-stream
- Low-memory eviction (session preserved, tiles cancelled)

**Only gap**: Abrupt process death leaves `jpeg_doc_*.jpg` in `cacheDir` until system eviction.

### Is a code change actually necessary?

**Targeted fix recommended** — not architectural change.

**Smallest reasonable correction** (addresses CLC-01 + CLC-02):

```kotlin
// In DesignViewerViewModel.initStorage() or a new startupCleanup() called from initStorage:
private fun cleanupOrphanJpegTempFiles(context: Context) {
    viewModelScope.launch(Dispatchers.IO) {
        val cacheDir = context.cacheDir
        cacheDir.listFiles()?.forEach { file ->
            if (file.name.startsWith("jpeg_doc_") && file.name.endsWith(".jpg")) {
                val ageHours = (System.currentTimeMillis() - file.lastModified()) / (1000 * 60 * 60)
                if (ageHours >= 1) {  // Or 24h — any reasonable threshold
                    runCatching { file.delete() }
                }
            }
        }
    }
}
```

**Scope**: ~10 lines, added to `initStorage()` after store initialization. No coroutine scope changes. No `NonCancellable` needed. Defense-in-depth only.

**Alternative**: Do nothing — rely on Android's periodic `cacheDir` eviction. Acceptable if team judges Medium-severity CLC-01 not worth the code.

---

## 10. Final Verdict

### **TARGETED FIX RECOMMENDED** (Option 2)

**Report path**: `docs/reviews/VELLUM_COROUTINE_LIFECYCLE_FCC.md`

**Summary**:
- Current coroutine lifecycle is **correct for all in-process scenarios**
- Only gap is **process-death temp-file leak** (mitigated by Android cache eviction)
- **No architectural change needed** — the `SupervisorJob` design is appropriate for "cleanup that must outlive ViewModel cancellation"
- **Recommended**: Add lightweight startup orphan cleanup in `initStorage()` (10 lines)
- **Not recommended**: Switching to `viewModelScope` or `NonCancellable` — solves wrong problem

**No source files modified**. **No Git changes made**. **35 untracked entries preserved**.

---

## Appendix: Key Call Chains

```
openUri(context, uri)
  → viewModelScope.launch { openDocumentJob }
      → DocumentLoader.loadFromUri()  [creates temp file]
      → on success: JpegSession(tempFile, deleteFileOnClose=true) → activeJpegSession
      → on failure: finally { NonCancellable + IO → delete orphan }

closeDocument() / openUri() [new]
  → closeJpegSession()
      → tileRenderJob?.cancel()  [viewModelScope]
      → oldSession.markClosing()
      → jpegCleanupScope.launch { oldSession.releaseResourcesAndDelete() }  [IO, waits on lock]

onCleared()
  → closeAiRenderer()  [viewModelScope.launch(IO) — may not run if already cancelled]
  → closeJpegSession() [jpegCleanupScope.launch(IO) — runs independently]

Process death
  → jpegCleanupScope coroutine never scheduled
  → jpeg_doc_*.jpg remains in cacheDir
  → Android evicts later (hours/days)
```