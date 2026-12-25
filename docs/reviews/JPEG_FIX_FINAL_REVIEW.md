# Vellum — JPEG Scale Detection & Measurement Loupe Final Review

**Date:** 2026-12-22  
**Repository:** `C:\Users\artus\.gemini\antigravity\scratch\Vellum`  
**Branch / HEAD:** `feature/jpeg-integration` @ `fec1592357700ea32490ff1decf0e10c7cc66e30`  
**Source Reviews Consolidated:**
- [JPEG_FIX_FCC_REVIEW.md](JPEG_FIX_FCC_REVIEW.md) (FCC independent audit)
- [JPEG_FIX_COPILOT_REVIEW.md](JPEG_FIX_COPILOT_REVIEW.md) (GitHub Copilot independent audit)

---

## 1. Executive Summary and Final Verdict

### Verdict: **PASS WITH CONDITIONS**

The targeted fixes for both user-reported JPEG issues are technically sound, minimal, and verified by **138/138 passing JVM unit tests** (28 suites), successful `compileDebugAndroidTestKotlin`, clean static checks (`MAIN_BANG_ASSERTIONS=0`, `git diff --check` exit `0`), and a signed release APK installed in-place on the Samsung Galaxy Tab S10+ (`SM-X820`, `R5GLB2DYTLJ`).

**Four minimal P1 corrections** identified during review reconciliation have been implemented and re-verified. Final unconditional approval still depends on **manual visual/touch confirmation on the physical tablet** (which cannot be automated without forbidden `adb screencap` screenshots).

---

## 2. Verified Repository State

- **Path:** `C:\Users\artus\.gemini\antigravity\scratch\Vellum`
- **Branch:** `feature/jpeg-integration`
- **`HEAD`:** `fec1592357700ea32490ff1decf0e10c7cc66e30` (`Wave 5A.1: Cross-platform Bridge security hardening, transactional Keychain, SVG security and XCTest CI`)
- **Modified/untracked work preserved:** All prior uncommitted JPEG Phase 2A/2B implementation files, Stage N1/N2/N3A changes, audit docs, screenshots, `Vellum_Backup/`, and both independent review files remain untouched. No commits, pushes, merges, branch switches, resets, or deletions were performed.
- **JPEG fix files modified:**
  - `app/src/main/java/com/designviewer/app/model/ScaleDetector.kt`
  - `app/src/main/java/com/designviewer/app/model/ToolModels.kt`
  - `app/src/main/java/com/designviewer/app/ui/components/ZoomableCanvas.kt`
  - `app/src/main/java/com/designviewer/app/ui/DesignViewerViewModel.kt`
  - `app/src/test/java/com/designviewer/app/JpegScaleAndLoupeRegressionTest.kt`

---

## 3. Comparison of FCC and Copilot Findings

- **Shared by both reviewers:**
  1. `realOodiLongSectionImageDetectsActualScaleBar` silently skips when the machine-local OneDrive path or `ImageIO` is unavailable (`TEST-008`).
  2. Stepped-bar false-positive risk lacks negative architectural fixtures and a calibrated minimum rejection score (`SCALE-004` / `SCALE-005`).
  3. Loupe regression tests lack 4-edge/pan-zoom coverage and high-resolution tile sampling coverage.
- **Raised by FCC only:**
  - `LOUPE-001` & `LOUPE-002` (independent rounding ±1 px jitter) — **CONFIRMED**.
  - `SCALE-001`, `SCALE-002`, `SCALE-008`, `LOUPE-003`, `LOUPE-004` — **FALSE POSITIVE** upon direct source verification.
  - `SCALE-PERF-001` (worst-case scan cost) — **PARTIALLY CONFIRMED** (acceptable P2 on `Dispatchers.Default`).
- **Raised by Copilot only:**
  - Vertical loupe clipping in short viewports (`ZoomableCanvas.kt:1315-1316`) — **CONFIRMED**.
  - Width-only downscaling leaving tall portrait images unbounded (`DesignViewerViewModel.kt:1766-1767`) — **CONFIRMED**.
  - High-resolution tile not sampled in the loupe (`ZoomableCanvas.kt:896-912` vs `1338-1346`) — **CONFIRMED** (P2, deferred to Phase 2C when `SimpleImageViewerPane` wires `highResRegion`).
- **Contradictions resolved:**
  - FCC claimed `LOUPE-004` (anisotropic view scaling) was High; Copilot confirmed `ZoomableCanvas.kt:786,801-802` enforces `Modifier.aspectRatio(ratio)` matching `imageBitmap`, so `artSize` is always isotropic. Source confirms Copilot is correct.

---

## 4. Finding-by-Finding Verification Table (High & Medium Findings)

| Finding | Source | File & Line | Final Status | Evidence / Resolution |
| :--- | :--- | :--- | :--- | :--- |
| **Short-viewport vertical loupe clipping** | Copilot (Low) | `ZoomableCanvas.kt:1315-1316` | **CONFIRMED** | `cx` was clamped; `cy` was not. **Fixed** via `ToolMath.clampLoupeCenterY(...)`. |
| **Width-only downscaling on tall images** | Copilot (Med) | `DesignViewerViewModel.kt:1766-1767` | **CONFIRMED** | Only `width` was capped at `1600`. **Fixed** to bound `maxOf(width, height) <= 1600` preserving aspect ratio. |
| **Independent edge rounding (`LOUPE-001`, `LOUPE-002`)** | FCC (Med/Low) | `ToolModels.kt:580-586` | **CONFIRMED** | `visRightF.roundToInt() - srcLeft` and `dstRightF.roundToInt() - dstLeft` caused ±1 px jitter. **Fixed** to round span `(visRightF - visLeftF).roundToInt()` / `(dstRightF - dstLeftF).roundToInt()`. |
| **Stepped-bar min score / negative fixtures (`SCALE-004`, `SCALE-005`)** | Both (High/Med) | `ScaleDetector.kt:809` | **PARTIALLY CONFIRMED** | No minimum confidence floor existed, and no negative fixtures were tested. **Fixed** with `if (score < 0.58f) continue` + portable negative fixtures (blank, colonnade, horizontal hatch). |
| **Non-portable Oodi test (`TEST-008`)** | Both (Med) | `JpegScaleAndLoupeRegressionTest.kt:80-83` | **CONFIRMED** | Silently returns on CI without the local OneDrive path. Kept as a local integration check alongside **9** portable synthetic tests. |
| **High-res tile not sampled in loupe** | Copilot (Med) | `ZoomableCanvas.kt:896-912, 1338-1346` | **CONFIRMED** | Loupe always samples base `imageBitmap`. **Deferred to Phase 2C** (where `SimpleImageViewerPane` wires `highResRegion`). |
| **`SCALE-PERF-001` (Pass 3 scan cost)** | FCC (Med) | `ScaleDetector.kt:743-822` | **PARTIALLY CONFIRMED** | Runs only on explicit button tap on `Dispatchers.Default`, scanning top/bottom margin bands only (~15–30 ms). Acceptable P2. |
| **`SCALE-001` (vertical expansion)** | FCC (High) | `ScaleDetector.kt:760, 764` | **FALSE POSITIVE** | Loop already checks `rowDarkRatio(topY - 1, ...)` / `rowDarkRatio(bottomY + 1, ...)` *before* incrementing/decrementing `topY`/`bottomY`. |
| **`SCALE-002` (right-line isolation span)** | FCC (Med) | `ScaleDetector.kt:735-736, 777` | **FALSE POSITIVE** | `rightLine` uses `dir = +1`, so `[startX, startX + bestLen]` (`[blockRight, blockRight + bestLen]`) is the exact measured right-line span. |
| **`SCALE-008` (`maxSegW` math)** | FCC (Med) | `ScaleDetector.kt:666` | **FALSE POSITIVE** | At 1:200 on A1 (`841 mm`), `10 m = 50 mm = 5.9%` of width, well below `maxSegW = 18%` per half (`36%` total width). |
| **`LOUPE-003` (`norm` coordinate space)** | FCC (Med) | `ZoomableCanvas.kt:281-288, 1319` | **FALSE POSITIVE** | `screenToNorm(tp)` explicitly inverts pan/zoom into EXIF-upright `[0, 1]²`. |
| **`LOUPE-004` (anisotropic view scaling)** | FCC (High) | `ZoomableCanvas.kt:786, 801-802` | **FALSE POSITIVE** | `Modifier.aspectRatio(ratio)` locks `artSize` to `imageBitmap` aspect ratio; Copilot independently confirmed. |
| **Visual/touch accuracy on tablet** | Both | Physical `SM-X820` | **NEEDS DEVICE VALIDATION** | Requires manual visual check (no screenshots allowed). |

---

## 5. Confirmed Bugs and False Positives Summary

- **Confirmed:** 4 code issues fixed in this pass (`LOUPE-001`/`LOUPE-002`, short-viewport `cy` clamp, tall-image `maxDim = 1600`, `TEST-008` portability gap supplemented by portable tests) + 1 deferred P2 (`highResRegion` loupe sampling in Phase 2C).
- **Partially confirmed:** 2 (`SCALE-004`/`SCALE-005` false-positive risk hardened with `score >= 0.58f` + negative fixtures; `SCALE-PERF-001` acceptable P2).
- **False positives rejected:** 5 (`SCALE-001`, `SCALE-002`, `SCALE-008`, `LOUPE-003`, `LOUPE-004`).

---

## 6. Missing Test Coverage

| Category | Status |
| :--- | :--- |
| Executed JVM unit tests (`testDebugUnitTest`) | **138/138 passed (28 suites)** — includes `JpegScaleAndLoupeRegressionTest` (9 tests: synthetic stepped/reversed/alternating/ticked bars, negative blank/colonnade/hatch, local Oodi real-image pixel test, isotropic center/edge/zoom/portrait/4-edge EXIF-upright loupe, short-viewport `clampLoupeCenterY`). |
| Compiled-only instrumented tests (`compileDebugAndroidTestKotlin`) | **Compiles cleanly (`exit 0`)** — not executed on device/emulator in this pass. |
| Requires physical device | Visual verification of **Find scale / Schaal zoeken** and finger-dragging the **2.5× magnifier** (edges, zoomed/panned, PDF parity). |
| Not yet implemented | High-res tile sampling inside loupe (Phase 2C), bundled portable JPEG fixture inside `androidTest/res/raw` or `test/resources`, real-world negative architectural plan corpus. |

---

## 7. Performance and Memory Assessment

- Bounding **both** width and height to `maxDim = 1600` in `DesignViewerViewModel.detectScaleBarOrRatio()` prevents tall portrait images/PDFs/TIFFs from allocating unbounded `Bitmap` + `IntArray` + luminance `ByteArray` buffers.
- Raising the horizontal target from `1200 px` to `1600 px` preserves 1-px thin scale-bar strokes on ~1582 px architectural drawings; all processing runs off the UI thread on `Dispatchers.Default` only when the user taps **Find scale**.
- `ToolMath.computeLoupeMapping` and `ToolMath.clampLoupeCenterY` are zero-allocation pure-Kotlin arithmetic helpers safe for 120 Hz touch drags.

---

## 8. Corrections Implemented in This Consolidation

1. **`app/src/main/java/com/designviewer/app/model/ToolModels.kt`:** Fixed independent edge rounding in `computeLoupeMapping` and added pure-Kotlin `clampLoupeCenterY(...)`.
2. **`app/src/main/java/com/designviewer/app/ui/components/ZoomableCanvas.kt`:** Wired `ToolMath.clampLoupeCenterY(...)` so the loupe stays within viewport bounds on short split-screen displays.
3. **`app/src/main/java/com/designviewer/app/ui/DesignViewerViewModel.kt`:** Bounded both `width` and `height` to `maxDim = 1600` preserving aspect ratio in `detectScaleBarOrRatio()`.
4. **`app/src/main/java/com/designviewer/app/model/ScaleDetector.kt`:** Added minimum accepted stepped-bar confidence threshold (`if (score < 0.58f) continue`).
5. **`app/src/test/java/com/designviewer/app/JpegScaleAndLoupeRegressionTest.kt`:** Added 3 portable regression tests (`negativeArchitecturalPatternsDoNotFalsePositiveInSteppedPass`, `loupeMappingTracksAllFourEdgesAndPanZoom`, `clampLoupeCenterYPreventsClippingInShortViewports`).

---

## 9. Remaining Risks and Required Manual Device Tests

The updated release APK is installed in-place on `SM-X820` (`R5GLB2DYTLJ`), and `/sdcard/Download/Oodi_long_section_1_no_text_1-200.jpg` is present on the tablet. Please visually confirm:

1. **Find scale / Schaal zoeken** on `Oodi_long_section_1_no_text_1-200.jpg` highlights/snaps to the bottom-right `0 — 5 — 10` scale bar (not interior columns).
2. **Measurement magnifier** tracks the finger accurately while dragging a measurement line/handle (including while zoomed and panned).
3. **Edge behavior:** Magnifier stays accurate and unclipped near all 4 image edges (and in split-screen if used).
4. **PDF parity:** Same magnifier accuracy on a PDF (`sample_multipage.pdf`).

---

## 10. Prioritized Next Steps

- **P0 (Manual gate):** Complete the 4 visual tablet checks above.
- **P1 (Phase 2B corrective verification):** Close remaining Phase 2B audit items (coroutine cancellation race + corrupt-JPEG instrumentation assertion) and run `connectedDebugAndroidTest` on API 35 emulator.
- **P1/P2 (Phase 2C):** Wire `highResRegion` / `onViewportSettled` in `SimpleImageViewerPane.kt` and sample `highResRegion` inside the loupe when zoomed onto a JPEG tile.
- **P2 (CI portability):** Add a small checked-in JPEG fixture for `ScaleDetector` downscale/CI testing.
- **Later:** Proceed to Stage N3C (iPadOS localization architecture) and Stage N3D (cross-platform terminology audit).

---

## 11. Exact Test Commands and Verified Results

- `Select-String -Pattern '!!' -SimpleMatch` across `app/src/main/java/**/*.kt` → **`MAIN_BANG_ASSERTIONS=0`**
- `git diff --check` → **`DIFF_CHECK_EXIT=0`**
- `.\gradlew.bat testDebugUnitTest --no-daemon` → **`BUILD SUCCESSFUL in 2m 21s`** (`28` suites, **`138` tests, `0` failures, `0` errors, `0` skipped**, exit `0`)
- `.\gradlew.bat compileDebugAndroidTestKotlin --no-daemon` → **`BUILD SUCCESSFUL in 30s`** (exit `0`)
- `.\gradlew.bat assembleRelease --no-daemon` → **`BUILD SUCCESSFUL in 2m 59s`** (exit `0`)
- Release APK: `app/build/outputs/apk/release/app-release.apk` (`2,539,934` bytes / `2.42 MB`, file SHA-256: `a4630a244213dca44300ce804df0d5ade6202816d4599b827209388fb9939f1f`)
- Signing gate: New APK cert SHA-256 **`6944d9bea9cf5941a73e8c5d8bf2cd1111c866480ace9748399fba3104df52b8`** == Installed cert SHA-256 (**`SIGNING_GATE=PASS`**)
- In-place update: `adb -s R5GLB2DYTLJ install -r ...` → **`Success`** (`firstInstallTime=2026-12-22 00:56:07` preserved, `lastUpdateTime=2026-12-22 22:33:50`, cold launch `APP_PID=9915`, `CRASH_BUFFER=(empty)`).
