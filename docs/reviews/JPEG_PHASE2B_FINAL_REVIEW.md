# Vellum — JPEG Phase 2B Final Verification & Review

**Date:** 2026-12-22  
**Repository:** `C:\Users\artus\.gemini\antigravity\scratch\Vellum`  
**Branch / HEAD:** `feature/jpeg-integration` @ `fec1592357700ea32490ff1decf0e10c7cc66e30`  
**Source Reviews Consolidated:**
- [JPEG_CANCELLATION_FCC_REVIEW.md](JPEG_CANCELLATION_FCC_REVIEW.md) (FCC cancellation & concurrency audit)
- [JPEG_CORRUPT_IMAGE_COPILOT_REVIEW.md](JPEG_CORRUPT_IMAGE_COPILOT_REVIEW.md) (GitHub Copilot corrupt JPEG & instrumentation audit)
- [JPEG_FIX_FINAL_REVIEW.md](JPEG_FIX_FINAL_REVIEW.md) (Prior JPEG scale & loupe final review)

---

## 1. Executive Summary & Final Verdict

### Verdict: **PASS**

All confirmed Phase 2B cancellation, EXIF fallback, cleanup-observability, and corrupt-JPEG instrumentation assertion issues have been fixed with minimal targeted edits. JVM unit tests pass (**139/139** across **28 suites**), all **5/5** updated Android instrumentation tests in `JpegPhase2BInstrumentedTest` **executed and passed** on the `DesignViewer_Tablet` API 35 emulator (`emulator-5554`), `assembleRelease` succeeds, and static checks are clean (`MAIN_BANG_ASSERTIONS=0`, `git diff --check` exit `0`).

**Phase 2B is approved and ready to close.** Physical tablet `R5GLB2DYTLJ` remained completely untouched (preserving the release-signed app and all user data).

---

## 2. Independent Verification of FCC & Copilot Findings

| Finding | Source | File & Line | Status | Verification & Resolution |
| :--- | :--- | :--- | :--- | :--- |
| **`CANCEL-001` — `scaleDetectJob` never assigned** | FCC (Med) | `DesignViewerViewModel.kt:277, 505, 528, 1747` | **CONFIRMED** | `detectScaleBarOrRatio()` launched directly on `viewModelScope` without assigning `scaleDetectJob`. **Fixed**: assigned to `scaleDetectJob`, added `scaleDetectJob?.cancel()` + `scaleDetectJob = null` in `openUri()`, and added a `finally` block resetting `isDetectingScale = false` when cancelled on the same doc. |
| **`CANCEL-002` — `jpegCleanupScope` lifecycle** | FCC (Low) | `DesignViewerViewModel.kt:268` | **CONFIRMED (Design Note)** | Intentionally uses `SupervisorJob() + Dispatchers.IO` so temp-file deletion and native decoder release survive `onCleared()`. **Fixed**: added concise KDoc documenting the invariant. |
| **`CANCEL-003` / `CANCEL-004`** | FCC (Low) | `JpegImageDecoder.kt:271`, `ViewModel:1134` | **NO BUG** | Short lock check and correct tile-recycle condition; left untouched per PonyTail Full. |
| **`RISK-001` — OOM during scale-bar downscale** | FCC (Med) | `DesignViewerViewModel.kt:1764-1782` | **DEFERRED** | Already bounded to `maxDim = 1600` on longest side. No speculative fallback added. |
| **Broad `catch (_: Throwable)` + private-storage false positive** | Copilot (Med) | `JpegPhase2BInstrumentedTest.kt:294-303` | **CONFIRMED** | Test created `corruptFile` in `context.cacheDir` (inside `context.applicationInfo.dataDir`), so `DocumentLoader.loadFromUri()` threw `SecurityException` before reaching JPEG decoding; `catch (_: Throwable)` hid it. **Fixed**: moved fixtures to `externalCacheDir` (`externalTestDir()`) and asserted `IllegalArgumentException` containing `"bounds"`. |
| **Missing post-SOF truncation & empty/invalid-sig tests** | Copilot (Med) | `JpegPhase2BInstrumentedTest.kt` | **CONFIRMED** | Added `invalidSignatureAndEmptyJpegAreRejectedWithoutTempLeaks` and `truncatedAfterSofHeaderAndMalformedExifAreHandledSafely`. |
| **Malformed EXIF only caught `IOException`** | Copilot (Low) | `JpegImageDecoder.kt:67-74` | **CONFIRMED** | Added `catch (_: RuntimeException)` fallback to `ExifInterface.ORIENTATION_NORMAL` so damaged EXIF never crashes or leaks. |
| **Silent `File.delete()` failure** | Copilot (Low) | `DocumentLoader.kt:58,90`, `JpegImageDecoder.kt:210`, `ViewModel:897` | **CONFIRMED** | Added `android.util.Log.w(...)` only when `tempFile.exists() && !tempFile.delete()`. Non-throwing, zero noise on normal paths. |
| **Missing Android CI / emulator workflow** | Copilot (Info) | `.github/workflows/` | **CONFIRMED (Documented)** | Only `ios-build.yml` exists. Emulator CI not added (high runtime/complexity); manual emulator command documented below. |

---

## 3. Corrections Implemented

1. **`app/src/main/java/com/designviewer/app/ui/DesignViewerViewModel.kt`:**
   - Added KDoc explaining `jpegCleanupScope` intentionally survives `viewModelScope` cancellation for guaranteed cleanup.
   - Added `scaleDetectJob = null` after `scaleDetectJob?.cancel()` in `openUri()`.
   - Assigned `detectScaleBarOrRatio()` coroutine to `scaleDetectJob`, cancelled any prior job, and added a `finally` reset for `isDetectingScale` on the active document.
   - Added `Log.w("VellumJpeg", ...)` if orphan temp-file deletion returns `false`.
2. **`app/src/main/java/com/designviewer/app/android/JpegImageDecoder.kt`:**
   - Caught `RuntimeException` alongside `IOException` in `inspectMetadata()` to fall back to `ExifInterface.ORIENTATION_NORMAL` on malformed EXIF.
   - Added `Log.w("VellumJpeg", ...)` if session temp-file deletion returns `false`.
3. **`app/src/main/java/com/designviewer/app/android/DocumentLoader.kt`:**
   - Added `Log.w("VellumLoader", ...)` / `Log.w("VellumJpeg", ...)` if temp-file deletion after load error returns `false`.
4. **`app/src/androidTest/java/com/designviewer/app/JpegPhase2BInstrumentedTest.kt`:**
   - Added `externalTestDir()` so `Uri.fromFile` fixtures bypass the private-storage `SecurityException` guard and genuinely test JPEG loading.
   - Tightened pre-SOF corrupt test assertion from `catch (_: Throwable)` to `IllegalArgumentException` (`"bounds"`).
   - Added `invalidSignatureAndEmptyJpegAreRejectedWithoutTempLeaks` and `truncatedAfterSofHeaderAndMalformedExifAreHandledSafely`.
5. **`app/src/test/java/com/designviewer/app/JpegPhase2ATest.kt`:**
   - Added `computeSampleSizeBoundsNormalHugeAndEdgeDimensions`.

---

## 4. Test Coverage Before vs After & Actual Execution Results

| Layer | Before | After | Execution Status |
| :--- | :--- | :--- | :--- |
| **JVM unit tests (`testDebugUnitTest`)** | 138 tests / 28 suites | **139 tests / 28 suites** (+`computeSampleSize`) | **EXECUTED — 139/139 PASS (`0` fail, `0` err, `0` skip)** (`BUILD SUCCESSFUL in 1m 40s`) |
| **Android instrumentation (`connectedDebugAndroidTest` on `DesignViewer_Tablet` API 35 / `emulator-5554`)** | 3 tests (broad `Throwable` catch) | **5 tests** (tightened corrupt + empty/fake-PNG + post-SOF truncation + malformed EXIF) | **EXECUTED — 5/5 PASS (`0` fail, `0` err, `0` skip, `11.967s`)** (`BUILD SUCCESSFUL in 1m 19s`) |
| **Static checks** | `0` `!!`, `git diff --check` 0 | `MAIN_BANG_ASSERTIONS=0`, `DIFF_CHECK_EXIT=0` | **EXECUTED — PASS** |
| **Release build (`assembleRelease`)** | Prior APK | `2,539,934` bytes (`2.42 MB`, `12/22/2026 23:00:48`) | **EXECUTED — `BUILD SUCCESSFUL in 5m 23s`** *(not installed on tablet)* |

---

## 5. CI Assessment

- `.github/workflows/` currently contains only **`ios-build.yml`** (macOS iPadOS build & XCTest).
- Adding Android emulator instrumentation tests to GitHub Actions would add substantial runner setup, KVM/emulator boot time, and flakiness risk, so **no CI workflow was modified**.
- **Manual emulator execution command** (AVD `DesignViewer_Tablet` is available locally):
  ```powershell
  $env:ANDROID_SERIAL = "emulator-5554"
  .\gradlew.bat connectedDebugAndroidTest --no-daemon
  ```

---

## 6. Physical Device Validation & Remaining Risks

- **User-confirmed working on Galaxy Tab S10+ (`SM-X820`):** Normal JPEG opening, PDF opening, scale detection on `Oodi_long_section_1_no_text_1-200.jpg`, and measurement loupe interaction.
- **Not reinstalled in this pass:** Only internal cancellation, malformed-EXIF fallback, and cleanup logging changed; no visual UI flow changed. Tablet data and release install remain completely untouched.
- **Executed Android instrumentation results (`app/build/outputs/androidTest-results/connected/debug/TEST-DesignViewer_Tablet(AVD) - 15-_app-.xml`):**
  - Command: `$env:ANDROID_SERIAL='emulator-5554'; .\gradlew.bat connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.designviewer.app.JpegPhase2BInstrumentedTest" --no-daemon`
  - Emulator: `DesignViewer_Tablet` (`emulator-5554`, `sdk_gphone64_x86_64`, Android `15` / API `35`, shut down cleanly afterward).
  - `allEightExifOrientationsDecodeUprightBaseAndAlignedTiles` (`5.609s`) → **PASS**
  - `largeStressJpegCapsBaseAndTileDimensions` (`4.647s`) → **PASS**
  - `jpegSessionLifecycleHandlesCloseReplacementCancellationAndFailure` (`0.448s`) → **PASS**
  - `truncatedAfterSofHeaderAndMalformedExifAreHandledSafely` (`0.032s`) → **PASS**
  - `invalidSignatureAndEmptyJpegAreRejectedWithoutTempLeaks` (`0.006s`) → **PASS**
- **Remaining risks / optional follow-ups:** Phase 2B has no remaining blocking conditions.
- **Next roadmap options (not started):**
  1. Start **Phase 2C** (`SimpleImageViewerPane.kt` `highResRegion` / `onViewportSettled` wiring + tile-aware loupe sampling).
  2. Proceed to **N3C** (iPadOS localization architecture) and **N3D** (cross-platform terminology audit).
