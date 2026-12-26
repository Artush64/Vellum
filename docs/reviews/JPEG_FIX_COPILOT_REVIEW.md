# Independent Copilot Review: JPEG Scale and Loupe Fixes

## Review snapshot

- Repository: `C:\Users\artus\.gemini\antigravity\scratch\Vellum`
- Branch: `feature/jpeg-integration`
- HEAD: `fec1592357700ea32490ff1decf0e10c7cc66e30`
- Working tree: already contains extensive modified and untracked Phase 2A/2B files. This review adds only this report.
- Reviewed the requested source, regression test, Git diff, `AGENTS.md`, `ANTIGRAVITY_SESSION_HANDOVER.md`, and the scale/loupe sections of `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md`. Did not inspect another review report.
- No build, test run, APK install, or device validation was performed, per the request.

## Overall verdict: PASS WITH CONDITIONS

The stepped-bar detector is a plausible targeted addition, and the loupe crop math preserves normalized pointer position while accounting for zoom and clipped source edges. The PDF/AI path continues to use its existing rendered bitmap and text/metadata hints; proportional downscaling preserves detector-normalized coordinates. I found no confirmed coordinate regression in that path.

The conditions are product confidence rather than a demonstrated PDF break: the real-image test can silently do nothing, the stepped detector has no negative architectural-plan coverage or calibrated reject threshold, and the loupe's Compose placement and high-resolution tile behavior are not tested end-to-end. One compact-viewport clipping case is directly evident in the placement code.

## Confirmed issue

### Low — Loupe can be clipped vertically in short viewports

`ZoomableCanvas.kt:1312-1316` clamps the loupe's horizontal center, but sets `cy` to `tp.y + 96.dp` for pointers above 160.dp and never clamps it against the viewport height. For example, with a 250.dp-high canvas and a pointer at y=150.dp, the 58.dp-radius loupe extends to y=304.dp and is clipped by the Canvas bounds. This is most relevant in compact split-screen layouts; the regression tests only check source-crop shifting at a top-left image edge (`JpegScaleAndLoupeRegressionTest.kt:208-225`).

**Minimal fix:** Clamp the center on both axes to the viewport's safe rectangle (`radius + margin` through `size - radius - margin`), with a defined fallback when the viewport is smaller than the loupe. Add a short-viewport placement test. This placement logic predates the crop-mapping change, but the reviewed fix does not address it.

## Potential issues requiring further verification

### Medium — Stepped-bar false-positive rate is not established

`ScaleDetector.kt:664-813` accepts a candidate based on a dark block, an adjacent thin line of similar width, vertical isolation, and nearby light pixels. `ScaleDetector.kt:347-349` then chooses the maximum score and returns it without a minimum accepted-confidence threshold; the stepped score is formed at line 809 and is merely clamped for display at line 368. Architectural dimension marks, detail symbols, or section annotations near a margin can contain similar geometry. This is a risk, not a confirmed false detection: no negative plan fixture currently demonstrates one.

**Minimal fix:** Add representative negative architectural fixtures and a positive/negative corpus spanning JPEG compression, line weights, and placements. Calibrate a stepped-candidate rejection threshold against that corpus; also test which candidate should win when a drawing contains both a true bar and a similar distractor.

### Medium — High-resolution tile detail is not shown in the loupe

At high zoom, `ZoomableCanvas.kt:896-912` draws `highResRegion.imageBitmap` over the base artwork, but the loupe always samples `imageBitmap` at lines 1338-1346. On a high-resolution JPEG, the canvas can therefore show a sharp tile while the measurement loupe magnifies only the capped base bitmap. The normalized location can remain aligned while the detail the user needs to place a measurement is absent.

**Minimal fix:** When the pointer falls inside the current high-resolution region, map the loupe crop into that tile; otherwise sample the base image. Verify at a zoom where the tile is visibly sharper, including a tile boundary.

### Medium — Width-only sampling does not bound work for tall images

`DesignViewerViewModel.kt:1766-1776` caps the sample width at 1600px, but derives height from the full aspect ratio. A tall image whose width is already below 1600px is not reduced. The path allocates an `IntArray` for every sample pixel and `ScaleDetector.kt:335` allocates a same-area luminance byte array; a scaled bitmap may also be live. For a 1600×1600 sample, those arrays alone are about 12.2 MiB, plus about 9.8 MiB for a separate ARGB sample bitmap. A much taller TIFF or PDF render can be substantially larger. The work runs on `Dispatchers.Default`, not the UI dispatcher, but the new third detector pass adds CPU work and can contend with rendering.

**Minimal fix:** Bound total sample pixels or the maximum dimension (both width and height), preserving aspect ratio, and test a tall page. Keep the existing 1600px horizontal detail target if useful, but do not use width as the only resource cap.

## Regression-test assessment and missing cases

- `JpegScaleAndLoupeRegressionTest.kt:80-83` returns successfully when a machine-specific JPEG path is absent or `ImageIO` is unavailable. Consequently, the real-drawing assertion at lines 99-107 is not dependable CI or cross-machine coverage.
- That real-image test calls `ScaleDetector.detectVisualScaleBar` directly on the full-resolution image (`:99`); it does not exercise the ViewModel's production downscale (`DesignViewerViewModel.kt:1766-1776`). Synthetic tests use clean, high-contrast shapes and do not model JPEG artifacts or resampling (`JpegScaleAndLoupeRegressionTest.kt:30-69, 108-137`).
- No negative scale-bar cases, near-miss architectural details, confidence-threshold boundaries, very wide/tall inputs, or competing candidates are asserted.
- Loupe tests check the center crop and right-edge crosshair mapping (`:142-206`) plus top-left source clipping (`:208-225`). They do not cover all four image edges, a zoomed-and-panned pointer-to-document mapping, compact viewport clipping, a real draw result, or high-resolution tile sampling.
- No end-to-end PDF/AI scale-detection regression is represented in this test file. The code path appears compatible by inspection, but that is not a substitute for one fixture that passes through the same scaling and normalized-coordinate flow as the UI.

**Minimal test changes:** Replace the optional machine-local image dependency with a stable checked-in fixture or a deterministic generated JPEG. Test the production downscale on that fixture; add one negative plan/detail fixture and one competing-candidate case. For the loupe, cover left/right/top/bottom edges, short viewports, and pan/zoom plus a high-resolution tile.

## Performance and compatibility

- The ViewModel changed the visual-detector width target from 1200px to 1600px (`DesignViewerViewModel.kt:1766`), increasing sample pixels by up to 78% for comparable aspect ratios. This may preserve thin bar strokes better, but raises pixel conversion, luminance, and detector CPU cost. No benchmark or large-plan test in the inspected regression file quantifies the trade-off.
- The new stepped pass scans top and bottom bands and evaluates candidate runs (`ScaleDetector.kt:664-813`). It uses the existing luminance buffer rather than creating another full-frame pixel buffer; the principal memory peak comes from the ViewModel sample bitmap/array and the detector's luminance array.
- PDF/AI scale-hint parsing remains separate from the visual detector. The rendered-bitmap path still uses normalized endpoints and the current canvas aspect ratio (`DesignViewerViewModel.kt:1741-1792`); I found no source-level incompatibility, but there is no direct PDF regression test for the changed 1600px sampling target.
- The mapping uses the bitmap's aspect ratio for the displayed artwork (`ZoomableCanvas.kt:786-803`) and derives crop scale from bitmap/art width and zoom (`ToolModels.kt:531-594`). With those dimensions matching, the square source crop is appropriately isotropic. The main unverified concern is the lack of rendered-view coverage at clipped edges and with high-resolution tiles.

## Disagreement with documented assumptions

The loupe helper's contract says the crosshair remains locked at every zoom, aspect ratio, and image edge (`ToolModels.kt:527-529`), while the handover describes broad coordinate guarantees and required real-pixel validation (`ANTIGRAVITY_SESSION_HANDOVER.md:192-243, 367-371`). The crop mapping is internally consistent for the tested geometry, but the current tests do not establish that full UI-level guarantee: only the right edge checks the mapped source coordinate, the portrait case checks placement offsets, and the real JPEG assertion can be skipped. Treat the all-edges/all-aspects guarantee as unverified until the missing integration cases pass.

The project documentation's 116.dp / 2.5× loupe description (`VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md:64`) matches the 58.dp radius and 2.5× argument in the current UI. I found no disagreement with those nominal size/magnification values.
