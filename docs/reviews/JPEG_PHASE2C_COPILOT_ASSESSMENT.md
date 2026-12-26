# JPEG Phase 2C Technical Assessment

**Repository:** `C:\Users\artus\.gemini\antigravity\scratch\Vellum`  
**Branch / HEAD:** `feature/jpeg-integration` @ `651cd6aa99d9f627e41c43f958dd58b08183028c`  
**Verdict:** **NOT JUSTIFIED YET**

## Findings

1. **What happens while a large JPEG is zoomed?**
   The JPEG is opened from an upright, sampled `ARGB_8888` base bitmap capped at 2560 px on the longest side (`JpegImageDecoder.kt:129-150`; `MAX_BASE_DIM_PX` at `:30`). The canvas then enlarges that bitmap and uses high-quality Compose image drawing (`ZoomableCanvas.kt:894-898`). There is already a tile path in `JpegImageDecoder.JpegSession.decodeRegionTile()` (`:242-319`) and the ViewModel has a JPEG viewport handler (`DesignViewerViewModel.kt:1091-1162`), but the JPEG/SVG/TIFF pane does not pass `highResRegion` or `onViewportSettled` into `ZoomableCanvas` (`DesignViewerApp.kt:664-706`; `SimpleImageViewerPane.kt:52-127`). As a result, the settled-viewport tile path is not reached by the current JPEG UI: normal JPEG zoom uses the base bitmap.

2. **Is the base bitmap sharp enough?**
   It is sufficient for normal viewing and moderate zoom, and instrumented tests confirm a capped upright base for large EXIF fixtures (`JpegPhase2BInstrumentedTest.kt:208-228`). It is not enough to guarantee detail at arbitrarily high zoom: a 6000×4000 upright image is downsampled to at most 2560 px on a side. Below `2.1×`, the implementation intentionally falls back to the base bitmap (`DesignViewerViewModel.kt:1096-1103`). Above that, source detail could be recovered only if the tile/UI wiring were active. There is no device or automated result proving that the base bitmap is visibly unacceptable at a specific zoom or loupe location.

3. **Tile implementation status**
   Tile decoding is **partially implemented**. `JpegImageDecoder.JpegSession` provides a thread-safe `BitmapRegionDecoder`, EXIF re-projection, cancellation checks, OOM handling, and a 1800-px tile cap (`JpegImageDecoder.kt:175-319`). The ViewModel can cancel and replace a viewport region tile (`DesignViewerViewModel.kt:1114-1161`). What is missing is user-visible integration: `SimpleImageViewerPane` neither accepts nor forwards the tile state/callback, so JPEG cannot display `highResRegion` even though that infrastructure exists and `ZoomableCanvas` already knows how to overlay it (`ZoomableCanvas.kt:900-915`). The loupe also still samples the base `imageBitmap` (`ZoomableCanvas.kt:1315-1349`).

4. **Loupe quality limitation**
   There is a real structural limitation: loupe mapping is correct and edge-safe, but the loupe crop is drawn from the fixed base bitmap at a 2.5× magnification (`ToolModels.kt:526-594`; `ZoomableCanvas.kt:1315-1349`). Its source crop scales smaller with canvas zoom, so at high zoom it can eventually request only already-downsampled pixels (`JpegScaleAndLoupeRegressionTest.kt:164-217`). The existing tests prove coordinate and crop mapping, not perceptual or pixel-detail quality. No test or captured measurement demonstrates a visible missed detail, so this limitation is credible but not yet demonstrated as a product defect.

5. **Memory, performance, and concurrency**
   A worst-case 2560×2560 `ARGB_8888` base is about 26 MB, and a 1800×1800 tile is about 13 MB. A tile plus base can therefore approach 39 MB of bitmap pixel storage, before Compose and other documents are counted. Tile jobs are cancelled and decode work checks `isStillActive`; region decoding is synchronized against session close (`JpegImageDecoder.kt:207-212, 242-319`). The remaining implementation can still cause repeated tile decode work while panning, and a successful tile replaces state without an explicit lifecycle for recycling the prior emitted tile. Those risks are bounded, but adding or activating the full tile UI would need a shared cancellation/debounce and bitmap replacement rule. The current 220 ms settled-viewport debounce in `ZoomableCanvas.kt:330-335` limits callback churn.

6. **Improvement without a tile system**
   The smallest useful improvements would be a measure of actual need and a loupe-specific improvement, not new infrastructure:
   - Add a loupe-only region decode that reuses the existing `JpegSession.decodeRegionTile()` API at the loupe source rectangle. This is a single-region tile rather than a full tile framework, but still requires phase 2C-style bitmap ownership.
   - Raise `MAX_BASE_DIM_PX` only if physical-device testing shows a real benefit and memory is safe; it would increase memory and startup decode cost linearly with pixel area.
   - Use the existing base with better mapping/filtering for moderate zoom; this would help less than no actual source-detail improvement.

   Of these, only measured fine-detail improvement justifies the work.

## Exact tests needed for a real improvement

- **Base vs region-detail A/B:** On a real 6000×4000+ architectural JPEG containing 1–3 px black linework/text, compare the base-only loupe and region-tile loupe at 2.1×, 4×, and 8×. Require a repeatable edge-energy or SSIM gain in the loupe patch, and include an external `FHD/4K` or tablet-MV renderer as a reference; do not use synthetic color-marker fixtures alone.
- **User-visible threshold:** On the Galaxy Tab S10+, measure whether users can distinguish the tile version for 10–20 measured line and text targets, at both portrait and landscape, while panning. “No crash” is not a quality result.
- **Loupe wiring test:** An instrumented/Compose test should prove that a settled viewport sends `onViewportSettled`, `highResRegion` is rendered, `highResRegion` is cleared below 2.1×, and pan/zoom cancellation prevents stale regions.
- **Bitmap quality test:** Decode a high-frequency fixture and assert that region detail has at least one defined improvement metric over the corresponding base crop, while also asserting tile/base memory caps.
- **Concurrency/lifecycle test:** Add a large image to rapid pan/zoom and document close tests; assert no stale tile is committed after cancellation and no temp decoder leak or OOM fallback regression.

## Why not recommended now

The implementation already demonstrates base decode, region decode, EXIF-aligned crops, and coordinate mapping. It does not demonstrate that existing users lose actionable detail, and the only physical-device loupe result is a general confirmation that it works. Without a side-by-side quality measurement or a reported defect on an actual large JPEG, a tile UI/loupe integration would add bitmap ownership and concurrency complexity without a proven benefit.
