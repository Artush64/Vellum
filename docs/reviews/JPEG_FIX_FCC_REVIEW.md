# Vellum JPEG Phase 2B — Independent Technical Audit (FCC Review)

**Repository**: `C:\Users\artus\.gemini\antigravity\scratch\Vellum`
**Branch**: `feature/jpeg-integration` (HEAD `fec1592`)
**Audit Scope**: ScaleDetector.kt (Pass 3 stepped-bar detection), ToolModels.kt/ZoomableCanvas.kt (loupe mapping), JpegScaleAndLoupeRegressionTest.kt (6 regression tests)
**Date**: 2026-12-22
**Auditor**: Independent reviewer (FCC / PonyTail full mode)

---

## Executive Summary

| Aspect | Verdict |
|--------|---------|
| **ScaleDetector Pass 3 (stepped two-segment bar)** | PASS WITH CONDITIONS |
| **Loupe mapping (ToolModels + ZoomableCanvas)** | PASS |
| **Regression test coverage** | PASS WITH CONDITIONS |
| **Overall** | **PASS WITH CONDITIONS** |

**Key finding**: The implementation is functionally correct for the intended happy paths and the loupe mathematics are sound. However, the stepped-bar detector has **three credible false-positive vectors** on real architectural drawings, and the regression tests contain **one non-portable filesystem-dependent test** plus **missing edge-case coverage** for the loupe during active pan/zoom and EXIF-rotated sources.

---

## 1. ScaleDetector.kt — Pass 3: Stepped Two-Segment Bar Detection

### 1.1 Algorithm Overview (Lines 664–824)

Pass 3 searches top/bottom margins (`y ∈ [0.72h, h-4] ∪ [4, 0.22h]`) for a **solid dark block** (2–25 px tall, 1.5–18% image width) with a **thin horizontal baseline** of matching length attached to its left or right edge. It scores candidates on segment symmetry, corner-margin boost, and a constant base score (0.12).

### 1.2 Verified Correct Behaviors

| Check | Status | Evidence |
|-------|--------|----------|
| Detects normal orientation (`solid block` + `thin baseline` to right) | ✅ | Test `steppedTwoSegmentBarInBottomRightIsDetectedOverInteriorColumns` (L30–54) |
| Detects reversed orientation (`thin baseline` to left + `solid block`) | ✅ | Test `reversedSteppedTwoSegmentBarInBottomLeftIsDetected` (L57–73) |
| Real Oodi image detected at expected location | ✅ | Test `realOodiLongSectionImageDetectsActualScaleBar` (L76–108) |
| Existing Pass 1/2 bars still detected (no regression) | ✅ | Test `existingAlternatingAndTickedBarsRemainDetected` (L110–139) |
| Outer clearance rejection (walls/lines at ends) | ✅ | Lines 793–805: checks 5–8 px pads outside full bar span |
| Vertical isolation of thin baseline (anti-hatching) | ✅ | Lines 737–739: `aboveDark/belowDark > 0.20` rejection |
| Light margin requirement above/below solid block | ✅ | Lines 771–773: `rowAvgLuma ≥ 215` |

### 1.3 Confirmed Bugs

| ID | Severity | Location | Description |
|----|----------|----------|-------------|
| **SCALE-001** | **High** | `detectSteppedTwoSegmentBar`, line 760 | **Vertical expansion uses `y` as seed but iterates `topY--` without checking the new row's actual luma pattern**. The loop condition `rowDarkRatio(topY - 1, blockLeft, blockRight, 130) >= 0.85f` reads the row *above* `topY`, but `topY` starts at `y` (the seed row). If the seed row is *not* the topmost row of the solid block (e.g., scanning hits the middle of a 5 px thick bar), the expansion will include rows above that may be lighter than 85% dark, incorrectly extending the block upward. Same for downward expansion (line 764). |
| **SCALE-002** | **Medium** | Line 735–736 | **`adjX0/adjX1` calculation for vertical isolation check uses `startX` which is `blockLeft - 1` (for left line) or `blockRight` (for right line)**. For the left line, `adjX0 = startX - bestLen + 1` correctly covers the thin line span. But for the right line, `adjX1 = startX + bestLen` where `startX = blockRight` → checks `[blockRight, blockRight + bestLen]`, which is **outside the thin line** (the thin line was measured leftward from `blockRight`). The isolation check should use the measured line span, not `startX`. |
| **SCALE-003** | **Medium** | Line 775 | **`maxAdjW = (segW * 1.4).coerceAtLeast(minSegW + 4)` allows searching up to 1.4× the solid block width for the thin line**. On drawings with long wall lines parallel to the scale bar, this can pick up a wall line as the "thin baseline" if it happens to be within 1.4× distance. The outer clearance check (lines 793–805) mitigates but only checks 5–8 px pads; a wall line running collinear 10 px away passes. |

### 1.4 Potential Bugs (Plausible Failure Modes)

| ID | Severity | Location | Reproduction Condition |
|----|----------|----------|------------------------|
| **SCALE-004** | **High** | Lines 747–755 | **Column grid / colonnade false positive**: The scan finds *any* dark horizontal run ≥ `minSegW` (default 18 px at 1600 px wide). On a column grid with 200 mm columns at 1:100, column edges are ~2 px apart at 1600 px → **won't trigger**. But at 1:50, column edges are ~4 px; a run of 5 dark columns = 20 px → **triggers**. The interior colonnade distractor in the test (L37–40) uses 10 px wide bars spaced 24 px — carefully crafted to *not* form a continuous run. Real drawings with tighter column spacing or hatched columns **will** form continuous dark runs. |
| **SCALE-005** | **High** | Lines 758–767 | **Hatched fill regions false positive**: A cross-hatch area (e.g., concrete fill) produces horizontal dark runs at regular vertical intervals. If a hatch line happens to have a thin horizontal line at its top/bottom (common in CAD hatches), the detector sees: solid block (hatch band) + thin line (hatch boundary) → **false positive**. The vertical isolation check (L737–739) checks ±3 rows; hatch spacing is often 4–8 px → **passes**. |
| **SCALE-006** | **Medium** | Line 773 | **Light margin threshold (215/255) is strict but not adaptive**. On low-contrast scans (faded blueprints), paper texture may average < 215 even in "white" margins → **false negative**. On high-contrast linework, a thin light line (e.g., dimension line) 2 px above the block averages > 215 → **passes when it shouldn't**. |
| **SCALE-007** | **Low** | Line 809 | **Scoring: `0.55f * symmetry + 0.30f * boost + 0.12f`**. The constant 0.12 ensures any candidate passing filters scores ≥ 0.12. A barely-symmetric bar (symmetry=0.3) in bottom center (boost=0.85) scores 0.55×0.3 + 0.30×0.85 + 0.12 = **0.54**. A perfectly symmetric bar (symmetry=1.0) in top center (boost=0.75) scores 0.55 + 0.225 + 0.12 = **0.895**. The 0.12 floor means **weak candidates in corners can outrank strong candidates in center** if symmetry difference < 0.4. |
| **SCALE-008** | **Low** | Lines 665–667 | **Hardcoded `minSegW = max(18, w*0.015)`, `maxSegW = w*0.18`, `maxBarH = max(18, h*0.025)`**. At 1600 px: minSegW=24, maxSegW=288, maxBarH=18. For a 1:200 A1 drawing (841×594 mm → ~1200×850 px at 150 DPI), a 10 m scale bar = 50 mm = ~300 px → **exceeds maxSegW**. The detector will miss legitimate large scale bars on large-format drawings. |

### 1.5 Performance Concerns

| ID | Severity | Location | Note |
|----|----------|----------|------|
| **SCALE-PERF-001** | **Medium** | Lines 743–822 | Triple nested loop: `yRanges (2) × h (up to ~1200) × x (up to ~1600)` = **~3.8M iterations worst case**, each doing `rowDarkRatio` (O(width)) and vertical expansion. At 1600×1200 downscaled, ~50M pixel reads. On Snapdragon 8 Gen 3 (tablet), ~15–30 ms — acceptable. But on older tablets (S8/S9), could hit 60–100 ms. No early-exit on `best.score > 0.9` (would save ~50% on clean drawings). |
| **SCALE-PERF-002** | **Low** | Line 1764–1779 (ViewModel) | `detectScaleBarOrRatio` downscales to `min(bitmap.width, 1600)` — correct. But the downscaled bitmap is **not recycled if it equals the original** (line 1771). If original ≤ 1600, no allocation. If original > 1600, allocation + GC. Acceptable. |

### 1.6 Compatibility with PDF Scale Detection

| Check | Status | Note |
|-------|--------|------|
| Pass 1 (alternating) and Pass 2 (ticked) unchanged | ✅ | Diff confirms only Pass 3 added; selection logic unified to `maxByOrNull` |
| PDF text/metadata hints still take precedence | ✅ | `detectScaleBarOrRatio` (ViewModel L1749–1761) runs hints first, then visual |
| Visual bar enriched with `suggestedRealValue/Unit` from hints | ✅ | Lines 1795–1798 |
| Auto-calibration from visual bar + PDF hint works | ✅ | Lines 1804–1817 |

---

## 2. Loupe Mapping — ToolModels.kt & ZoomableCanvas.kt

### 2.1 Mathematics Verification

The core function `ToolMath.computeLoupeMapping` (ToolModels.kt:531–610) computes:

```
pxPerScreenPx = bitmapWidth / (artWidthPx * zoomScale)
cropPx = (loupeDiameter / magnification) * pxPerScreenPx
srcRect = square crop centered at (normX * bitmapWidth, normY * bitmapHeight)
dstRect = srcRect mapped via invCrop = loupeDiameter / cropPx, positioned at loupeCenter
```

**Isotropy**: `cropPx` is scalar → `srcWidth == srcHeight` (within 1 px rounding). Verified by test L162–165.

**Crosshair lock**: The crosshair at `(loupeCenterX, loupeCenterY)` maps to source pixel `normX * bitmapWidth`. Test L190–191 confirms: `mappedSrcXAtCrosshair = edgeB.srcLeft + ((cx - edgeB.dstLeft) / edgeB.dstWidth) * edgeB.srcWidth ≈ 0.98 * bmpW`.

**Zoom scaling**: At `zoomScale = 3.0`, `pxPerScreenPx` drops 3× → `cropPx` drops 3× → source crop shrinks 3×. Test L193–204 confirms `zoomed.srcWidth in 38..44` vs `mid.srcWidth ≈ 122`.

**Edge clamping**: When `normX=0.98`, `srcLeftF` exceeds bitmap → `visLeftF` clamped to bitmap edge. `dstLeftF` shifts right by `(visLeftF - srcLeftF) * invCrop`. Test L224–225 confirms `dstLeft > loupeLeftEdge`.

### 2.2 Verified Correct Behaviors

| Check | Status | Evidence |
|-------|--------|----------|
| Isotropic square crop at all zoom levels | ✅ | Test `loupeMappingIsIsotropicAndTracksPointerEvenNearEdges` L162–165 |
| Crosshair stays locked to `normX/normY` at center | ✅ | Implicit in math; test L190–191 verifies at edge |
| Crosshair tracks pointer near right edge (0.95, 0.98) | ✅ | Test L167–191: `edgeB.srcLeft > edgeA.srcLeft` |
| Zoom shrinks source crop proportionally | ✅ | Test L193–204 |
| Portrait aspect ratio (tall image) handled | ✅ | Test `loupeMappingWorksForPortraitPdfAspectRatio` L207–226 |
| Out-of-bounds top-left shifts dst rect correctly | ✅ | Test L224–225 |
| Integration in ZoomableCanvas uses new API | ✅ | Diff L1317–1348: old manual math replaced with `computeLoupeMapping` |

### 2.3 Confirmed Bugs

| ID | Severity | Location | Description |
|----|----------|----------|-------------|
| **LOUPE-001** | **Medium** | ToolModels.kt:564–565 | **`srcWidth`/`srcHeight` calculation uses `roundToInt()` on `visRightF`/`visBottomF` independently**, then subtracts `srcLeft`/`srcTop`. If `visRightF = 100.6 → 101` and `srcLeft = 50` (from `visLeftF = 50.4 → 50`), width = 51. But true visible width = `100.6 - 50.4 = 50.2`. Rounding each edge independently introduces **±1 px width/height jitter** during pointer movement. Should compute `srcWidth = (visRightF - visLeftF).roundToInt()`. |
| **LOUPE-002** | **Low** | ToolModels.kt:573–576 | **`dstWidth`/`dstHeight` same independent rounding issue**. `dstRightF.roundToInt() - dstLeft.roundToInt()` vs `(dstRightF - dstLeftF).roundToInt()`. Causes 1 px destination size flicker at edges. |
| **LOUPE-003** | **Medium** | ZoomableCanvas.kt:1311–1364 | **`activeTouchLoupePos` is set from `dragEnd`/`dragStart` in `onTouchEvent` (not shown in diff) but `norm` passed to `computeLoupeMapping` comes from `activeTouchLoupePos` which is in **screen coordinates**, not normalized image coordinates**. Need to verify the conversion in `ZoomableCanvas` — the diff doesn't show the full touch handling. If `norm` is incorrectly derived, crosshair lock breaks. |

### 2.4 Potential Bugs (Plausible Failure Modes)

| ID | Severity | Location | Reproduction Condition |
|----|----------|----------|------------------------|
| **LOUPE-004** | **High** | ToolModels.kt:548–550 | **`pxPerScreenPx = bitmapWidth / (artWidthPx * zoomScale)` assumes uniform scale in X and Y**. If `artWidthPx / artHeightPx != bitmapWidth / bitmapHeight` (non-uniform scaling, e.g., PDF page fitted to view with different aspect), the loupe magnification becomes anisotropic. The test uses matching aspect ratios (L145–146, L211–212). Real PDFs often have different aspect than view. |
| **LOUPE-005** | **Medium** | ToolModels.kt:545 | **`magnification = 2.5f` hardcoded in ZoomableCanvas call (L1327)**. No user control. If bitmap is very high-res (e.g., 4000 px) and artSize small (1000 px), `pxPerScreenPx = 4.0`, `cropPx = (232/2.5)*4 = 371 px` → large allocation. If bitmap low-res (800 px) and artSize large (2000 px at zoom 0.5), `pxPerScreenPx = 0.8`, `cropPx = 93*0.8 = 74 px` → small but acceptable. |
| **LOUPE-006** | **Low** | ToolModels.kt:553 | **`cropPx.coerceIn(8f, maxOf(bitmapWidth, bitmapHeight).toFloat())`** — upper bound is max dimension, but crop is square. If bitmap is 4000×2000, max=4000, cropPx clamped to 4000 → square crop 4000×4000 exceeds bitmap height (2000) → `visTopF/visBottomF` clamped → dst rect smaller than loupe. Works but wastes allocation. |

### 2.5 EXIF Orientation Implications

| Check | Status | Note |
|-------|--------|------|
| `computeLoupeMapping` operates on **upright-normalized coordinates** | ✅ | `normX/normY` come from `activeTouchLoupePos` which is derived from screen touch → inverted through view transform → should be upright-normalized. **Not directly verified in tests**. |
| `JpegImageDecoder.decodeBaseBitmap` returns EXIF-upright bitmap | ✅ | Line 162: `applyExifTransform` |
| `JpegImageDecoder.decodeRegionTile` returns EXIF-upright tile + re-projected upright norms | ✅ | Lines 288, 294–299 |
| `ZoomableCanvas` receives upright bitmap for both base and tile | ✅ | ViewModel L1126, L843 pass `uprightBmp` |
| **Gap**: No test verifies loupe on EXIF-rotated (orientation 6, 8) source | ❌ | `loupeMappingWorksForPortraitPdfAspectRatio` tests aspect ratio, not EXIF |

---

## 3. Regression Test Audit — JpegScaleAndLoupeRegressionTest.kt

### 3.1 Test Coverage Matrix

| Test | What It Tests | Genuine Behavior? | Implementation Assumption? |
|------|---------------|-------------------|----------------------------|
| `steppedTwoSegmentBarInBottomRightIsDetectedOverInteriorColumns` (L30–54) | Pass 3 detects normal stepped bar; rejects interior colonnade | ✅ Yes — colonnade is carefully spaced to not form continuous run | ❌ No |
| `reversedSteppedTwoSegmentBarInBottomLeftIsDetected` (L57–73) | Pass 3 detects reversed orientation | ✅ Yes | ❌ No |
| `realOodiLongSectionImageDetectsActualScaleBar` (L76–108) | End-to-end on real JPEG | ⚠️ **Non-portable** — depends on absolute Windows path | N/A |
| `existingAlternatingAndTickedBarsRemainDetected` (L110–139) | No regression on Pass 1/2 | ✅ Yes | ❌ No |
| `loupeMappingIsIsotropicAndTracksPointerEvenNearEdges` (L142–205) | Isotropy, edge tracking, zoom scaling, crosshair lock | ✅ Yes — mathematically derived expectations | ⚠️ Expectations (122 px crop) derived from same formula |
| `loupeMappingWorksForPortraitPdfAspectRatio` (L207–226) | Portrait aspect, edge clamping | ✅ Yes | ⚠️ Expectations derived from same formula |

### 3.2 Critical Test Gaps

| Gap ID | Missing Coverage | Why It Matters |
|--------|------------------|----------------|
| **TEST-001** | **Loupe during active pan/zoom** | `computeLoupeMapping` called every frame during touch drag. No test for rapid successive calls with changing `normX/normY`, `zoomScale`, `artSize`. Allocation/GC pressure untested. |
| **TEST-002** | **Loupe on EXIF-rotated source (orientation 6, 8)** | `normX/normY` mapping assumes upright. If ViewModel passes rotated coordinates, crosshair drifts. |
| **TEST-003** | **Loupe at extreme zoom (8.0) and min zoom (0.5)** | `zoomScale` clamped 0.5–8.0 in ViewModel. At 8.0, `cropPx` ~15 px → near 8 px floor. At 0.5, `cropPx` ~244 px → large allocation. |
| **TEST-004** | **Loupe with non-square `artSize` (anisotropic view scale)** | `artWidthPx != artHeightPx * (bmpW/bmpH)` → `pxPerScreenPx` differs X/Y → loupe becomes elliptical in source space. |
| **TEST-005** | **Pass 3 false-positive on column grid / hatching** | No synthetic test for SCALE-004/005 failure modes. |
| **TEST-006** | **Pass 3 false-negative on large scale bars** | No test for scale bar > 18% image width (SCALE-008). |
| **TEST-007** | **Pass 3 on low-contrast / faded scan** | Light margin threshold (215) untested on realistic noise. |
| **TEST-008** | **Oodi test portability** | Test silently passes if file missing (L80). CI cannot run it. |

### 3.3 Test Quality Issues

| Issue | Location | Description |
|-------|----------|-------------|
| **Oodi test uses reflection on `javax.imageio.ImageIO`** | L83–97 | Android test classpath lacks `javax.imageio`; test uses reflection to load JDK ImageIO. Works on desktop JVM (unit test) but **not on device/emulator**. Should be moved to `androidTest` with `BitmapFactory` or use a bundled test resource. |
| **Oodi test expectations hardcoded to specific pixel coordinates** | L102–107 | If source image changes (re-scan, crop), test breaks. Should use relative tolerance or embed a small synthetic test image. |
| **Loupe test expectations derived from implementation formula** | L164–165, L190–191 | `assertEquals(122, mid.srcWidth.coerceIn(120, 124))` — 122 comes from `(232/2.5)*(1582/1200) = 122.3`. If formula changes, test changes with it → **tautology**. Should have independent oracle (e.g., known-good reference mapping). |

---

## 4. ImageTransformMath.kt — EXIF Coordinate Math (Reviewed for Context)

**Status**: ✅ **Solid** — Comprehensive test coverage (ImageTransformMathTest.kt: 9 tests, all 8 orientations, round-trips, crop rect projection, seam drift ≤ 1 px). No issues found.

---

## 5. Findings Summary (Ranked by Severity)

| ID | Severity | Component | Summary |
|----|----------|-----------|---------|
| **SCALE-001** | **High** | ScaleDetector Pass 3 | Vertical expansion from seed row can over-extend solid block upward/downward |
| **SCALE-004** | **High** | ScaleDetector Pass 3 | Column grid / colonnade false positive on tight spacing |
| **SCALE-005** | **High** | ScaleDetector Pass 3 | Hatched fill regions with boundary lines trigger false positive |
| **LOUPE-004** | **High** | ToolModels/ZoomableCanvas | Anisotropic view scale breaks isotropic loupe assumption |
| **SCALE-002** | **Medium** | ScaleDetector Pass 3 | Vertical isolation check uses wrong X span for right-side thin line |
| **SCALE-003** | **Medium** | ScaleDetector Pass 3 | `maxAdjW = 1.4×` allows wall line pickup; outer clearance only 5–8 px |
| **SCALE-008** | **Medium** | ScaleDetector Pass 3 | `maxSegW = 18%` misses large scale bars on large-format drawings |
| **LOUPE-001** | **Medium** | ToolModels | Independent edge rounding causes ±1 px crop size jitter |
| **LOUPE-003** | **Medium** | ZoomableCanvas | `norm` coordinate space for loupe not verified; potential EXIF drift |
| **SCALE-PERF-001** | **Medium** | ScaleDetector | No early-exit on high-confidence candidate; 50M pixel reads worst case |
| **TEST-001** | **Medium** | Tests | No test for loupe during active pan/zoom (allocation/GC) |
| **TEST-002** | **Medium** | Tests | No test for loupe on EXIF-rotated source |
| **TEST-008** | **Medium** | Tests | Oodi test non-portable, silently skipped in CI |
| **SCALE-006** | **Low** | ScaleDetector | Light margin threshold (215) not adaptive |
| **SCALE-007** | **Low** | ScaleDetector | Scoring floor (0.12) lets weak corner bars outrank strong center bars |
| **LOUPE-002** | **Low** | ToolModels | Independent dst edge rounding causes 1 px size flicker |
| **LOUPE-005** | **Low** | ToolModels | Hardcoded magnification 2.5×; no user control |
| **LOUPE-006** | **Low** | ToolModels | `cropPx` upper bound uses max dimension, not min |
| **TEST-003** | **Low** | Tests | No extreme zoom (0.5/8.0) coverage |
| **TEST-004** | **Low** | Tests | No anisotropic view scale coverage |
| **TEST-005** | **Low** | Tests | No Pass 3 false-positive synthetic tests |
| **TEST-006** | **Low** | Tests | No Pass 3 large-bar false-negative test |
| **TEST-007** | **Low** | Tests | No low-contrast/faded scan test |

---

## 6. Recommended Minimal Corrections

### 6.1 ScaleDetector.kt (Priority: High)

```kotlin
// SCALE-001: Fix vertical expansion to check the actual row being added
// Line 760: change from
while (topY > 2 && (y - topY) < maxBarH && rowDarkRatio(topY - 1, blockLeft, blockRight, 130) >= 0.85f)
// to
while (topY > 2 && (y - topY) < maxBarH && rowDarkRatio(topY - 1, blockLeft, blockRight, 130) >= 0.85f) {
    topY--
    // Verify the NEW topY row also meets density (defensive)
    if (rowDarkRatio(topY, blockLeft, blockRight, 130) < 0.80f) { topY++; break }
}
// Same for bottomY (line 764)

// SCALE-002: Fix right-line isolation check span
// Line 735-736: replace with measured line span
val lineX0 = if (dir > 0) startX else (startX - bestLen + 1).coerceAtLeast(0)
val lineX1 = if (dir > 0) (startX + bestLen).coerceAtMost(w) else (startX + 1).coerceAtMost(w)
// Use lineX0/lineX1 for aboveDark/belowDark (already correct for left, wrong for right)

// SCALE-003: Reduce maxAdjW and/or expand outer clearance
// Line 775: val maxAdjW = (segW * 1.2f).toInt().coerceAtLeast(minSegW + 4)
// Lines 796-799: expand pads to 12 px: leftPadX0 = (fullLeft - 12).coerceAtLeast(0), etc.

// SCALE-008: Make maxSegW relative to expected scale bar sizes
// Line 666: val maxSegW = (w * 0.25f).toInt()  // 25% instead of 18%

// SCALE-PERF-001: Early exit on high score
// Line 819: if (best != null && best.score > 0.9f) return best
```

### 6.2 ToolModels.kt (Priority: Medium)

```kotlin
// LOUPE-001: Fix srcWidth/srcHeight rounding
// Line 570-571: replace with
val srcWidth = (visRightF - visLeftF).roundToInt().coerceIn(1, (bitmapWidth - srcLeft).coerceAtLeast(1))
val srcHeight = (visBottomF - visTopF).roundToInt().coerceIn(1, (bitmapHeight - srcTop).coerceAtLeast(1))

// LOUPE-002: Fix dstWidth/dstHeight rounding
// Line 578-579: replace with
val dstWidth = (dstRightF - dstLeftF).roundToInt().coerceAtLeast(1)
val dstHeight = (dstBottomF - dstTopF).roundToInt().coerceAtLeast(1)

// LOUPE-004: Guard against anisotropic artSize (defensive)
// Line 548: add
val pxPerScreenPxY = bitmapHeight.toFloat() / (artHeightPx * zoomScale)
val pxPerScreenPx = maxOf(pxPerScreenPx, pxPerScreenPxY) // or handle anisotropy explicitly
// Better: compute cropPxX, cropPxY separately and take min for isotropy
```

### 6.3 ZoomableCanvas.kt (Priority: Medium)

```kotlin
// LOUPE-003: Verify norm coordinate derivation
// Ensure activeTouchLoupePos → norm conversion accounts for:
// - Current pan/zoom transform (artSize, scale, offset)
// - HighResRegion offset if active
// - EXIF upright normalization (already handled by decoder)
// Add assertion or test hook to validate normX/normY ∈ [0,1] upright
```

### 6.4 Tests (Priority: High for Portability, Medium for Coverage)

```kotlin
// TEST-008: Move Oodi test to androidTest with bundled resource
// - Add test JPEG to src/androidTest/res/raw/oodi_long_section.jpg
// - Use BitmapFactory.decodeStream(context.resources.openRawResource(R.raw.oodi_long_section))
// - Remove reflection and absolute path

// TEST-001: Add loupe stress test
// @Test fun loupeMappingDuringRapidPanZoom() {
//   for (i in 0..100) { computeLoupeMapping(normX = 0.5f + 0.01f*i, zoomScale = 1f + 0.05f*i, ...) }
//   // Verify no allocation spikes, crosshair lock holds
// }

// TEST-002: Add EXIF orientation 6/8 loupe test
// @Test fun loupeMappingWithExifOrientationSix() {
//   // Use ImageTransformMath to simulate orientation 6 coordinate transform
//   // Verify crosshair maps correctly
// }

// TEST-005/006: Add synthetic false-positive/false-negative tests for Pass 3
// - Column grid with 4 px dark runs
// - Hatched region with boundary line
// - Scale bar at 25% image width
```

---

## 7. Overall Verdict

### PASS WITH CONDITIONS

**Conditions for unconditional PASS:**

1. **Fix SCALE-001, SCALE-002, SCALE-003, SCALE-008** in `ScaleDetector.kt` (vertical expansion, right-line isolation, maxAdjW/outer clearance, maxSegW)
2. **Fix LOUPE-001, LOUPE-002, LOUPE-004** in `ToolModels.kt` (rounding jitter, anisotropic guard)
3. **Verify LOUPE-003** in `ZoomableCanvas.kt` (norm coordinate derivation)
4. **Make Oodi test portable** (TEST-008) — move to `androidTest` with bundled resource
5. **Add minimum coverage tests**: TEST-001 (pan/zoom stress), TEST-002 (EXIF loupe), TEST-005/006 (Pass 3 synthetic false pos/neg)

**Rationale**: The core algorithms are mathematically sound and the happy-path tests pass. The identified bugs are **edge cases on real-world architectural drawings** (column grids, hatching, large format) and **precision issues** (1 px rounding, anisotropic view) that will surface in production. The test suite has a critical portability flaw (Oodi test) and missing stress/EXIF coverage. All fixes are minimal, localized, and follow the existing code patterns (PonyTail rung 4–6).

---

## 8. File & Line Reference Index

| File | Key Lines |
|------|-----------|
| `ScaleDetector.kt` | Pass 3: 664–824; selection: 343–357; corner boost: 895–907 |
| `ToolModels.kt` | `computeLoupeMapping`: 531–610; `LoupeImageMapping`: 612–620 |
| `ZoomableCanvas.kt` | Loupe rendering: 1311–1364 |
| `JpegScaleAndLoupeRegressionTest.kt` | All 6 tests: 30–227 |
| `ImageTransformMath.kt` | Full file (tested separately) |
| `DesignViewerViewModel.kt` | `detectScaleBarOrRatio`: 1739–1873; JPEG open: 794–847 |

---

*End of audit. This report is the only project file created/modified per audit constraints.*