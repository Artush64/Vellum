# Vellum — UI Motion Validation Log (Phases 0–6)

**Date:** 2026-12-26  
**Worktree:** `vellum_phase_zero_investigation` (base commit `0c4f732`, uncommitted)  
**Build System:** Gradle 8.10.2, AGP 8.7.2, JDK 17 (run via temporary `subst V:` to avoid Windows `MAX_PATH`)

---

## 1. Automated Verification Results (Phase 6)

| Check | Result | Details |
|---|---|---|
| Full Unit Tests (`testDebugUnitTest`) | ✅ PASS | **183 / 183 tests passing across 31 suites** (0 failures, 0 errors, 0 skipped) |
| `LayerReorderTest` | ✅ PASS | **6 / 6 passing** after `.gitattributes` binary rule + restored `test_samples/sample_sublayers.ai` (2,255 bytes) |
| `VellumMotionMathTest` | ✅ PASS | **11 / 11 passing** (bending tilt/reveal, blurred slide, menu origin sign, magnetic slider, toggle squash, dot matrix loader) |
| Debug Build (`assembleDebug`) | ✅ PASS | `BUILD SUCCESSFUL in 5m 15s` (combined with `testDebugUnitTest`) |
| Static `!!` scan (`app/src/main/java/**/*.kt`) | ✅ PASS | **0 matches** (pre-existing `MeasureManager.kt:59` resolved) |
| `VellumIntro` count | ✅ PASS | Exactly **1 declaration** (`VellumTransitions.kt:123`) and **1 invocation** (`DesignViewerApp.kt:357`) |
| Signed Release Build (`assembleRelease` / `bundleRelease`) | ✅ PASS | APK **2.38 MB** (`2,498,398` B), AAB **5.30 MB** (`5,558,772` B); `apksigner` exit **0**, `jarsigner` exit **0**; pushed to `/sdcard/Download/Vellum-v1.0.0-release.apk`, cold launch PID **`15933`**, crash logcat empty |

---

## 2. Phase-by-Phase Verification

- **Phase 0 (Foundation Closeout):** Single themed `VellumIntro`, duplicate `.staggerIn(0)` removed, `RevealOverlay` tap-origin propagation with `isAttached && size > 0` guard and center fallback, `.gitattributes` fixture protection added, `LayerReorderTest` 6/6 passing.
- **Phase 1 (Image & Document Interactions):** `RevealOverlay(enableBendingZoom)` (disabled for `Model3D` GL view), `Modifier.bendingCardPress` on `HomeGalleryCard`, `Modifier.blurredPageSlide` on `AiViewerPane` and `InddViewerPane` (API 31+ `RenderEffect` blur, slide+fade fallback on API 26–30, zero overhead when settled).
- **Phase 2 (Navigation & Overlays):** `DvFastExitDialog` (110 ms exit vs entrance) wired into `ExportDialog`, `BatchExportDialog`, and `PageNavigatorDialog`; origin-aware `DvMenuContainer` vertical entrance offset with explicit `TransformOrigin`s in `FloatingTopChrome`; shared traveling tooltip `Popup` in `ToolRail`.
- **Phase 3 (Controls & Feedback):** `DvSwitch` Toggle Squash, `DvSlider` Magnetic Detents (`0/25/50/75/100%` with haptic tick), `DvTextButton(isLoading)` button-to-progress using `VellumDotMatrixLoader(compact = true)` (wired in `BatchExportDialog`), `DvToast` Pulse to Confirm, and `Modifier.pulseConfirm`.
- **Phase 4 (Loading & Content):** `VellumDotMatrixLoader` replacing `CircularProgressIndicator` in `DesignViewerApp`'s loading overlay, `ThumbnailGridPlaceholder` calm skeleton pulse handing off immediately when thumbnails load, `HomeSearchBar` focus border/padding transition, `staggerIn` on Home grid/controls.
- **Phase 5 (Advanced Patterns):** `FloatingLayersPanel` Gap Opening Reorder (`gapAbove`/`gapBelow` animated spacing alongside accent insertion line), preserved existing `DvLayerDetail` expand-in-place, `HomeProjectsView` attach picker expand-in-place, rotating folder chevrons, and native Android 12+ overscroll edge elasticity (no duplicate primitives added).

All new primitives check `LocalDvMotion.current.reduced`.

---

## 3. Physical Galaxy Tab S10+ (`R5GLB2DYTLJ`) Status

### Phase 0 Baseline (Recorded Earlier on Connected `R5GLB2DYTLJ`)
- Cold launch PID: `27946`, crash logcat: empty
- Memory: `169,348 KB` PSS (~165.4 MB)
- Frame stats: 317 frames, **1 janky (0.32%)**, legacy janky **43 (13.56%)**, **0 missed vsync**, p50 **7 ms**, p90 **10 ms**, GPU p50 **2 ms**

### Current Phases 0–6 Build — ✅ **VERIFIED ON `R5GLB2DYTLJ`** (2026-12-26)
| Check | Result | vs Phase 0 Baseline |
|---|---|---|
| Install (`app-debug.apk`) | ✅ `Success` (Streamed Install) | — |
| Cold launch (`pidof com.designviewer.app`) | ✅ PID **`11145`** running | PID `27946` |
| `logcat -d -b crash` | ✅ Empty (0 crashes) | Empty |
| App error logcat (`--pid=11145`) | ✅ Only platform `[perfctl] FPSGO ver:0` lines; 0 exceptions | Same |
| Memory (`dumpsys meminfo`) | ✅ **167,480 KB PSS (~163.6 MB)** (Native 26,112 KB, Java 17,692 KB, Graphics 37,624 KB) | Slightly lower (`169,348 KB`) |
| Frame stats (`dumpsys gfxinfo`) | ✅ 317 frames, **1 janky (0.32%)**, legacy janky 55 (17.35%), **0 missed vsync**, p50 **7 ms**, p90 **15 ms**, p95 **19 ms**, GPU p50 **2 ms**, GPU p99 **4 ms** | **0 regression** (`0.32%` jank, `0` missed vsync) |

*No screenshots were taken per `AGENTS.md` rule #7.*

### Pending Manual Interactive Checks (Human Observation)
- Single `VellumIntro` logo flight and tap-origin `RevealOverlay` expansion with Bending Photo Zoom.
- `Blurred Page Slide` smoothness across multi-page PDF/AI and INDD documents.
- `ToolRail` traveling tooltip with S Pen hover, barrel buttons, and palm rejection.
- `DvSlider` magnetic detent haptic feel, `DvSwitch` press squash, `FloatingLayersPanel` gap opening drag-and-drop.
- TalkBack navigation and system reduced-motion toggle verification.

---

## 4. Known Notes

- `motion-implementation-plan.md` and `PROJECT_CONSTITUTION.md` do not exist in this repository.
- Main repo (`C:\Users\artus\.gemini\antigravity\scratch\Vellum`) remains untouched.
- Nothing was committed, pushed, or merged.
