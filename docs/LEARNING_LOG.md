# Vellum — Engineering Learning Log

This guide explains the key Android and tablet-engineering concepts used inside **Vellum** in plain, accessible English. Each section follows the same 7-part structure so it stays useful as the project grows.

---

## 1. Android Lifecycle

1. **What it is:** The series of states an Android app screen (`Activity`) goes through—created, started, visible in the foreground, paused, stopped in the background, and destroyed.
2. **Why Vellum needs it:** A user reviewing a drawing on a Galaxy Tab S10+ constantly switches apps (e.g., to Messages, Files, or Camera), locks the screen, or rotates the tablet. Vellum must pause GPU rendering and release temporary work cleanly without crashing or draining the battery.
3. **How it works conceptually:** Android notifies the app whenever its visibility changes. Active work (like OpenGL 3D rendering frames or coroutine jobs) should pause when the app leaves the foreground and resume smoothly when it comes back.
4. **Files / components involved:** `MainActivity.kt`, `Model3DGlSurface.kt` (`LifecycleEventEffect`), `DesignViewerViewModel.kt`.
5. **How we tested it:** On the physical Galaxy Tab S10+ (`SM-X820`, Android 17 / API 37), we switched through 10 documents/3D models, pressed Home to send Vellum to the background, returned to Vellum, and verified `Activities: 1`, `AppContexts: 5`, `TOTAL PSS` dropping from `216,960 KB` back to `152,243 KB`, and `CRASH_LEN=0`.
6. **Alternatives & trade-offs:** Keeping everything running in the background avoids resume delay, but burns battery and causes Android to kill the app sooner under memory pressure.
7. **Most important lesson:** Always tie heavy GPU, file, and coroutine resources to lifecycle boundaries—never assume an app stays in the foreground forever.

---

## 2. Activity & Process Recreation

1. **What it is:** Android can destroy and recreate your `Activity` (or the entire app process) whenever the screen rotates, split-screen resizes, or the device runs low on RAM while the app is in the background.
2. **Why Vellum needs it:** If a user opens a file picker, takes a photo for a review pin, or rotates the tablet while a dialog is open, losing that pending action breaks their workflow.
3. **How it works conceptually:** Small pieces of UI state (like IDs and flags) are saved into a lightweight `Bundle` via `onSaveInstanceState` or Compose's `rememberSaveable`, then restored automatically when Android recreates the screen.
4. **Files / components involved:** `MainActivity.kt` (`pendingPhotoPinId`, `pendingExportWorkspaceId`, `pendingRelinkWorkspaceId`, `pendingRelinkDocId`), `DesignViewerApp.kt`, `HomeScreen.kt`.
5. **How we tested it:** Verified automatically in `ComposeUiJourneysTest.journey6_stateRestoration_preservesHomeFiltersAcrossRecreation` using `StateRestorationTester.emulateSavedInstanceStateRestore()`, confirming both the search text (`site_plan`) and list view mode survive recreation.
6. **Alternatives & trade-offs:** Storing state only in plain `remember { mutableStateOf(...) }` is slightly simpler, but resets to defaults the moment Android recreates the screen.
7. **Most important lesson:** Never store large bitmaps or file bytes in saved state; save only tiny keys/IDs and reload heavy data from disk or `ViewModel`.

---

## 3. Storage Access Framework (SAF) & Android File Permissions

1. **What it is:** Android's modern, privacy-safe system file picker. Instead of giving an app blanket access to all files on the tablet, Android grants a temporary or persistable `content://` URI permission only for the file the user explicitly picked.
2. **Why Vellum needs it:** Users open `.ai`, `.pdf`, `.psd`, `.indd`, `.idml`, `.dae`, `.obj`, `.stl`, and `.glb` files from Downloads, SD cards, USB drives, or cloud folders on modern Android (API 26–37) where direct `file://` paths are blocked.
3. **How it works conceptually:** `ACTION_OPEN_DOCUMENT` (or `ACTION_VIEW` from another app) returns a `content://` URI. Vellum reads bytes through `ContentResolver.openInputStream(uri)` and requests persistable read/write permissions when supported so recent files can reopen later.
4. **Files / components involved:** `MainActivity.kt`, `DocumentSaver.kt`, `DocumentSaveCoordinator.kt`, `AndroidManifest.xml`.
5. **How we tested it:** Verified on the physical Galaxy Tab S10+ by launching `MainActivity` with real Android 17 `content://media/external/file/<id>` `ACTION_VIEW` intents across all 9 formats (`.pdf`, `.ai`, `.psd`, `.indd`, `.idml`, `.dae`, `.obj`, `.stl`, `.glb`), all succeeding with `CRASH_LEN=0`.
6. **Alternatives & trade-offs:** Legacy "All files access" permission (`MANAGE_EXTERNAL_STORAGE`) allows raw paths, but Google Play strictly restricts it and users rightly distrust apps asking for full disk access.
7. **Most important lesson:** Always treat `content://` URIs as the primary file identity and handle missing/revoked permissions gracefully with relinking rather than crashing.

---

## 4. MediaStore

1. **What it is:** Android's indexed database for shared user media and downloads (images, PDFs, downloads in `Pictures/` and `Download/`).
2. **Why Vellum needs it:** When a user exports a PNG, JPEG, or PDF from Vellum on Android 10+ (Scoped Storage), writing into `MediaStore` makes the exported file immediately visible in Samsung Gallery and the Files app—without needing legacy storage permissions.
3. **How it works conceptually:** The app inserts metadata (`DISPLAY_NAME`, `MIME_TYPE`, `RELATIVE_PATH = "Pictures/DesignViewer"`), opens an output stream to the returned `content://` URI, writes the bytes, and clears `IS_PENDING` so the file appears atomically once complete.
4. **Files / components involved:** `PngExporter.kt`, `DocumentExportCoordinator.kt`, `BatchExporter.kt`.
5. **How we tested it:** Indexed our Wave 4 sample folder via Android 17 `MediaStore` (`content call ... scan_volume`) on `R5GLB2DYTLJ` and queried the resulting `content://` URIs to verify real Scoped Storage access. Manual visual check of exported files in Samsung Gallery remains on the hands-on checklist.
6. **Alternatives & trade-offs:** Writing only to app-private `filesDir` avoids MediaStore, but users can't easily find their exported images in Gallery.
7. **Most important lesson:** Writing through MediaStore with proper `MIME_TYPE` and `RELATIVE_PATH` is the clean, Play-Store-safe way to share exports on modern Android.

---

## 5. S Pen & `MotionEvent` Input

1. **What it is:** Low-level touch and stylus events delivered by Android (`MotionEvent`), including pointer index, tool type (`TOOL_TYPE_STYLUS`, `TOOL_TYPE_ERASER`, `TOOL_TYPE_FINGER`), contact size (`touchMajor`), and barrel button state (`BUTTON_STYLUS_PRIMARY`).
2. **Why Vellum needs it:** When sketching or measuring on a 12.4-inch Galaxy Tab S10+, the user's palm rests directly on the glass. If the palm is treated as a finger tap or cancels the stylus stroke, drawing feels broken.
3. **How it works conceptually:** Vellum checks raw `MotionEvent` properties before Jetpack Compose gestures consume them. In Wave 4, we found and fixed a subtle multi-pointer edge case: previously, `PointerInputUtils.isHardwarePalmEvent` only checked pointer index `0` for `TOOL_TYPE_STYLUS`. If the user's palm landed first (index `0`) and the S Pen landed second (index `1`), the event could be mistakenly rejected as a palm. Checking *all* pointers protects active stylus strokes regardless of landing order.
4. **Files / components involved:** `PointerInputUtils.kt`, `ZoomableCanvas.kt`, `ToolRail.kt`, `ToolBottomBars.kt`.
5. **How we tested it:** Added `Wave4AndroidReliabilityTest.stylusPointerAtIndex1_isNotRejectedWhenPalmAtIndex0` (real `MotionEvent.obtain` test on Android runtime) and `Wave4ReliabilityTest.pointerInputUtils_palmThresholdScalesWithTabletDensity` (`320 dpi` -> `112 px`). Hands-on physical S Pen writing feel remains for the user to confirm.
6. **Alternatives & trade-offs:** Relying only on Compose's `PointerType` loses Android's raw `touchMajor` palm-size and `FLAG_CANCELED` hardware signals.
7. **Most important lesson:** Always iterate over *every* pointer (`0 until event.pointerCount`) when inspecting multi-touch `MotionEvent`s—never assume the stylus is always pointer `0`.

---

## 6. Compose State Restoration

1. **What it is:** Keeping Jetpack Compose UI state (active navigation tab, search query, grid/list toggle, open dialogs) intact across configuration changes and recreated activities.
2. **Why Vellum needs it:** Nobody wants their Home Gallery search filter, format pill, or open settings dialog to suddenly vanish when rotating the tablet or resizing a split-screen window.
3. **How it works conceptually:** `rememberSaveable` serializes simple values (booleans, strings, enums) into the Activity's saved-state registry, while `remember` discards them on recreation.
4. **Files / components involved:** `HomeScreen.kt`, `DesignViewerApp.kt`, `ComposeUiJourneysTest.kt`.
5. **How we tested it:** Automated `StateRestorationTester` test in `ComposeUiJourneysTest.journey6_stateRestoration_preservesHomeFiltersAcrossRecreation`.
6. **Alternatives & trade-offs:** Lifting every single UI flag into `ViewModel` works too, though it clutters the `ViewModel` with purely visual toggles that don't affect domain data.
7. **Most important lesson:** Use `rememberSaveable` for lightweight screen-local UI state, and `ViewModel` + disk stores for document data.

---

## 7. Memory Management & Bitmap Recycling

1. **What it is:** Controlling how much RAM and native graphics memory Vellum holds for decoded images, PDF renders, and PSD layers.
2. **Why Vellum needs it:** A single uncompressed `4000×3000` ARGB_8888 bitmap takes **48 MB** of RAM. Switching between large PDFs, PSDs, and 3D models without releasing old bitmaps quickly causes slow garbage collection or `OutOfMemoryError` crashes.
3. **How it works conceptually:** Vellum uses a bounded LRU memory cache, downsampled disk cache decoding (`DiskRenderCache.getSampled`), and explicit `try { ... } finally { bitmap.recycle() }` blocks in coordinators and renderers so native pixel buffers are freed immediately after export or switching.
4. **Files / components involved:** `DocumentExportCoordinator.kt`, `DiskRenderCache.kt`, `AiPdfRenderer.kt`, `DesignViewerViewModel.kt`.
5. **How we tested it:** Measured real PSS memory on the physical Galaxy Tab S10+ across 10 consecutive format switches (`PDF -> AI -> PSD -> INDD -> IDML -> DAE -> OBJ -> STL -> GLB -> PDF -> Home`). Peak was `269,318 KB` during `.ai`; after returning Home and resuming, PSS dropped back to `152,243 KB` (slightly below the initial `154,161 KB` baseline).
6. **Alternatives & trade-offs:** Caching full-resolution bitmaps forever makes switching instant, but blows up memory on large architectural sets.
7. **Most important lesson:** Measure memory *over repeated switches*, not just at startup. Healthy memory returns close to baseline after leaving heavy documents.

---

## 8. 3D Rendering & Touch Interaction

1. **What it is:** Displaying 3D models (`.dae`, `.obj`, `.stl`, `.glb`) using OpenGL ES 2.0 on the tablet's GPU, synchronized with touch orbit/pan/zoom gestures and section-plane clipping.
2. **Why Vellum needs it:** Architecture students and designers need smooth 3D inspection of Archicad exports offline on the tablet without lag or blank frames.
3. **How it works conceptually:** Vertex buffers (VBOs) are uploaded to the GPU once per model and drawn on demand (`RENDERMODE_WHEN_DIRTY`). In `HomeFileCards.kt`, we also caught and fixed a real bug where `.dae` was missing from `resolveHomeFormat`, which caused COLLADA models in the Home Gallery to fall back to the `.ai` format badge/filter when `formatName` wasn't already `"Archicad 3D"`.
4. **Files / components involved:** `Model3DGlSurface.kt`, `Model3DViewerPane.kt`, `ColladaParser.kt`, `Model3DParser.kt`, `HomeFileCards.kt`.
5. **How we tested it:**
   - JVM tests: `Wave4ReliabilityTest.resolveHomeFormat_recognizesDaeAndAll3DFormats` & `allWave43DFixtures_parseWithoutError` (`.dae`, `.obj`, `.stl`, `.glb`).
   - Physical tablet (`SM-X820`, Android 17): Opened `.dae`, `.obj`, `.stl`, and `.glb` via `ACTION_VIEW` with `CRASH_LEN=0` and zero OpenGL errors in `logcat`.
6. **Alternatives & trade-offs:** Filament or Sceneform offer PBR graphics out of the box, but add tens of megabytes and heavier maintenance than our focused OpenGL ES 2.0 pipeline.
7. **Most important lesson:** Format classification logic (like file extensions) must stay synchronized across parsers, `HomeFileCards`, and intent filters—always cover every supported extension with a unit test.

---

## 9. Instrumentation Testing vs Physical-Device Testing

1. **What it is:** The difference between:
   - **JVM unit tests:** Fast, run on your PC, test pure Kotlin logic (no Android OS).
   - **Instrumentation tests:** Run inside a real Android OS (usually an emulator) to verify Compose UI, `MotionEvent`, Keystore, `PdfRenderer`, and Android XML parsing.
   - **Physical-device testing:** Run on the actual Samsung Galaxy Tab S10+ hardware (`SM-X820`, Android 17, 120Hz LTPO, S Pen).
2. **Why Vellum needs all three:** Each layer catches bugs the others miss—JVM tests catch math/parser regressions in seconds; emulator tests catch Android Harmony XML & Compose restoration issues; the physical tablet catches real Android 17 behavior, 120Hz frame pacing, One UI chrome, and hardware memory characteristics.
3. **How it works conceptually:** Fast tests run on every change; emulator tests run before release; physical tablet checks validate the final signed APK without wiping user data (`install -r`).
4. **Files / components involved:** `app/src/test/...`, `app/src/androidTest/...`, `PENDING_TABLET_DEPLOYMENT.md`.
5. **How we tested it:** In Wave 4 we explicitly separated every verification result into **Verified on physical tablet**, **Verified on emulator**, **Verified through JVM tests**, and **Not yet verified** so nothing is overstated.
6. **Alternatives & trade-offs:** Testing only on an emulator is fast, but gives false confidence for S Pen hardware, Samsung One UI, and newer Android versions like API 37.
7. **Most important lesson:** Passing compilation or emulator tests is necessary, never sufficient—physical hardware is the source of truth for tablet UX and reliability.

---

## 10. Android Logging & Debugging (`adb`, `logcat`, `dumpsys`)

1. **What it is:** Command-line tools built into the Android SDK (`adb logcat`, `dumpsys meminfo`, `dumpsys gfxinfo`, `dumpsys package`) that reveal crashes, memory usage, frame timing, and installed app metadata directly from the tablet.
2. **Why Vellum needs it:** When a bug happens on a physical tablet (or when validating a release build without a debugger attached), `logcat -b crash` and `dumpsys` provide objective measurements instead of guesses.
3. **How it works conceptually:** `logcat -c` clears old logs; running the scenario and reading `logcat -d -b crash` checks for fatal exceptions; `dumpsys meminfo com.designviewer.app` reports exact RAM buckets (`TOTAL PSS`, `Native Heap`, `Dalvik Heap`, `Activities`); `dumpsys gfxinfo` reports real 120Hz frame render percentiles (on our Tab S10+, median frame time was `5 ms`—comfortably inside the `8.33 ms` 120Hz budget).
4. **Files / components involved:** Used across ADB commands targeting serial `R5GLB2DYTLJ`.
5. **How we tested it:** Captured baseline `gfxinfo`, `meminfo`, and `display` refresh rate (`120.00001 Hz`), plus per-format `meminfo` and `logcat` checks across all 9 formats.
6. **Alternatives & trade-offs:** Android Studio's GUI Profiler gives nice charts during interactive debugging, while `adb dumpsys` is scriptable and reproducible across test runs.
7. **Most important lesson:** Always clear old logs first (`logcat -c`), measure *before* changing code, and record real numbers (`PSS`, `Activities`, `p50/p90/p99`, `CRASH_LEN`).
