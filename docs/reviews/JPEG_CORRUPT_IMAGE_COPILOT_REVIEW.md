# Independent Audit: Corrupt JPEG Handling and Instrumentation Coverage

## Repository and audit scope

- Audited checkout: `C:\Users\artus\.gemini\antigravity\scratch\Vellum`
- Branch / HEAD: `feature/jpeg-integration` / `fec1592357700ea32490ff1decf0e10c7cc66e30`
- Working tree: already contains many modified and untracked JPEG implementation, test, and documentation files. The audit added only this report; no source or test was changed.
- The active Copilot worktree is a separate checkout at `C:\Users\artus\copilot-worktrees\Vellum\artush64-vigilant-broccoli`, branch `artush64-jpeg-fix-review`, HEAD `afce8d8ae67a74c59a45331d3463aef890999dc5`; it has no JPEG decoder or JPEG instrumentation-test sources. The audit therefore targets the scratch checkout containing the implementation under review.
- User reports normal JPEGs open on the physical Galaxy Tab S10+. No tests were run by this audit; existing local result artifacts were inspected instead.

## Expected failure behavior

An empty file, invalid JPEG signature, or file without usable image bounds should fail to open, release any temporary copy, leave loading state, and show the existing error dialog. A valid image with damaged or unsupported EXIF may reasonably open in normal orientation if its pixels decode. If pixel data is incomplete but the platform decoder returns a partial bitmap, the app should either reject it or explicitly communicate that it is partial; silently presenting it as a complete drawing is not a good default. Unsupported high-resolution region decoding may safely fall back to the sampled preview.

## Call chain and current handling

1. `MainActivity` calls `DesignViewerViewModel.openUri()` after document selection.
2. `openUri()` calls `DocumentLoader.loadFromUri()` on `Dispatchers.IO` (`DesignViewerViewModel.kt:522-537`).
3. `DocumentLoader` reads up to 32 initial bytes and selects JPEG by extension or signature (`DocumentLoader.kt:38-46`). For JPEG it checks only the first three signature bytes (`:68-70`), copies the full input stream to `jpeg_doc_*.jpg`, and calls `JpegImageDecoder.inspectMetadata()` (`:72-78`).
4. `inspectMetadata()` asks `BitmapFactory` for bounds without decoding pixels and rejects non-positive dimensions (`JpegImageDecoder.kt:59-66`). It reads EXIF orientation, defaults to normal on `IOException`, and normalizes unsupported numeric values (`:67-78`).
5. `openUri()` samples the base bitmap, retries once at a smaller maximum dimension after `OutOfMemoryError`, and converts a null decode into an error (`DesignViewerViewModel.kt:794-819`). The outer failure path sets `isLoading = false` and `errorMessage` (`:884-896`); `DesignViewerApp` renders that state in an error dialog (`DesignViewerApp.kt:1302-1315`).
6. On unsuccessful load, `DocumentLoader` attempts to delete its temporary copy (`DocumentLoader.kt:90-92`). If the loader returned but base decoding later fails, `openUri()` deletes the unowned copy in `finally` (`DesignViewerViewModel.kt:895-900`). Both paths ignore `File.delete()`'s result.
7. Region tile decode converts OOM and `IOException`/`IllegalArgumentException`/`IllegalStateException` to explicit result variants (`JpegImageDecoder.kt:302-313`). The ViewModel disables the high-resolution region or reports low memory while retaining the preview (`DesignViewerViewModel.kt:1138-1151`).

This provides reasonable handling for bad signatures, absent bounds, common decoder failures, and base-image OOM. The user-facing open-failure state is present and loading is cleared. It does not prove that all truncated files are rejected or that every platform decoder exception is normalized into a handled result.

## Confirmed issues

### Medium — The corrupt-input test accepts any throwable as the expected rejection

`JpegPhase2BInstrumentedTest.kt:288-303` supplies a six-byte file that passes the three-byte JPEG signature check, then sets `threw = true` for any `Throwable`. This includes `OutOfMemoryError`, cancellation, and unrelated programming/runtime failures. Such a failure can satisfy the test's “expected corrupt JPEG” assertion. The test does verify that no `jpeg_doc_*` file remains (`:304-309`), but its assertion does not establish that failure was the intended bounds-validation error.

**Minimal next step:** Assert the expected exception class and stable error condition (the current fixture should fail at the positive-bounds check), while retaining the temp-file-set assertion. Do not catch fatal VM errors as successful rejection.

### Medium — Truncation after a valid image header is untested and decode completeness is not checked

The corrupt fixture is truncated before it contains usable image bounds (`JpegPhase2BInstrumentedTest.kt:294-300`). No test covers a JPEG with a valid SOF and dimensions but truncated entropy-coded pixels or a missing EOI marker. Metadata inspection only validates positive bounds (`JpegImageDecoder.kt:59-66`); base decoding treats any non-null `BitmapFactory.decodeFile()` result as success (`:149-162`). There is no explicit check for complete pixel data or a partial-decode warning. Whether Android's decoder returns null or a usable partial bitmap depends on the actual framework/codec behavior, so this is an unverified product risk rather than a confirmed decoder defect.

**Minimal next step:** Add a small real JPEG fixture truncated after SOF and another truncated in image data (or missing EOI). On supported Android API levels, assert either a meaningful open error or the explicitly selected partial-image policy; also assert the loading state settles and no temp file remains.

### Low — Cleanup is attempted but failure is silent

`DocumentLoader.kt:90-92` and `DesignViewerViewModel.kt:895-900` call `File.delete()` without checking its boolean result; session cleanup also wraps deletion in `runCatching` and ignores the result (`JpegImageDecoder.kt:200-211`). Normal failure cleanup is covered for one fixture, but a failed deletion would leave a cache copy without a surfaced diagnostic.

**Minimal next step:** Keep deletion best-effort if desired, but record or otherwise make a failed cleanup observable and test the cleanup owner’s behavior without depending on filesystem permission quirks.

## Potential risks requiring device/API verification

### Medium — Bounds success does not establish full JPEG validity

The first-three-byte signature (`DocumentLoader.kt:68-70`) identifies a candidate format, not a complete JPEG. Bounds decoding plus positive dimensions rejects many short/corrupt files, but cannot by itself prove that the later scan data is intact. The decoder's null/error path is surfaced; a non-null partial bitmap would bypass the error dialog. Test truncated scan data and malformed segment lengths on the Android APIs the app supports before claiming corrupted files are consistently rejected.

### Low — Corrupt EXIF handling is only partially specified

`inspectMetadata()` falls back to `ORIENTATION_NORMAL` only when `ExifInterface` throws `IOException` (`JpegImageDecoder.kt:67-76`); other thrown failures are allowed to reach the loader cleanup and open-error path. Numeric orientations are normalized by `ImageTransformMath`, and the JVM math tests cover invalid integer values, but no Android test feeds malformed EXIF bytes to `ExifInterface`. Verify that damaged EXIF either falls back to normal orientation or produces a clean user-visible failure, without crashing or leaking the copy.

### Low — Extremely large declared dimensions have no explicit rejection policy

`inspectMetadata()` checks only `rawW > 0 && rawH > 0` (`JpegImageDecoder.kt:61-66`). Base decoding does use sampled output capped at `MAX_BASE_DIM_PX = 2560`, with one 1280px OOM retry (`JpegImageDecoder.kt:28-29, 149-162`; `DesignViewerViewModel.kt:798-817`), which reduces normal decoded-bitmap size. No test constructs valid JPEG bounds declaring the format's upper-end dimensions, malformed zero dimensions, or enormous aspect ratios. Decoder-internal work and hostile/invalid dimension behavior therefore remain unverified; do not infer a crash from the absence of a pixel-count guard alone.

## Existing automated coverage and execution evidence

### JVM unit tests

- `JpegPhase2ATest.kt` covers extension/signature selection and a misleading `.jpg` extension (`:25-63, 140-147`), document metadata, and format integration. It does not invoke `BitmapFactory`, `ExifInterface`, `DocumentLoader`, or the ViewModel's open-failure path.
- `ImageTransformMathTest.kt` exercises pure EXIF orientation and crop math; it does not exercise EXIF parsing or Android image decoding.
- `JpegScaleAndLoupeRegressionTest.kt` contains scale/loupe behavior tests, not malformed JPEG decoding. Its real-image case reads a hard-coded machine-local JPEG and returns successfully if the file or JDK `ImageIO` is unavailable (`:74-85`), so it can silently skip without JUnit reporting a skip. The file existed in this environment during the audit, but that does not make the fixture portable.
- Persisted unit XML shows 8 `JpegPhase2ATest` cases and 9 `JpegScaleAndLoupeRegressionTest` cases recorded with zero failures/skips at `2026-12-22T21:29:43`. These are inspected prior-run artifacts, not tests executed by this audit.

### Android instrumentation

- `JpegPhase2BInstrumentedTest.kt` generates real JPEGs on-device using `Bitmap.compress` and `ExifInterface` (`:37-83`). It verifies all eight EXIF orientations and base/tile pixels (`:117-204`), a 6000×4000 sampled/tile stress case (`:209-255`), session cleanup/cancellation, and one corrupt-loader/temp-cleanup case (`:258-311`).
- This is the right test layer for `BitmapFactory`, `BitmapRegionDecoder`, `ExifInterface`, and cache-file behavior. However, its only corrupt fixture is the six-byte pre-bounds case described above. It does not cover invalid signature, empty input, post-SOF truncation, damaged EXIF, invalid SOF dimensions, decoder OOM, or unsupported/progressive region decode.
- Existing connected-test XML and log record 3 instrumentation cases, 0 failures, 0 skips on `DesignViewer_Tablet(AVD) - 15` at `2026-12-21T22:17:06`. This confirms a prior emulator run was recorded; no instrumentation run was performed for this audit.
- The stress fixture allocates `IntArray(rawW * rawH)` and then a bitmap (`:49, 70`). At 6000×4000 the `IntArray` alone is approximately 96 MiB, with the bitmap and encoding buffers adding memory pressure. This may make the instrumentation test unreliable on constrained emulators even though the saved emulator result passed.

### Test configuration and CI

- JUnit 4.13.2 is configured for JVM tests; Android tests use `AndroidJUnitRunner`, AndroidX JUnit 1.2.1, and runner 1.6.2 (`app/build.gradle.kts:26, 81-82, 101-105`). `unitTests.isReturnDefaultValues = true` means JVM tests must not treat Android framework stubs as real decoder behavior.
- The only workflow in `.github/workflows` is `ios-build.yml`; it builds and tests iPadOS only (`.github/workflows/ios-build.yml:1-15`). No workflow runs Android JVM or connected instrumentation tests. Android test reproducibility therefore depends on local/emulator execution, not the checked-in CI.
- Prior `gradle_test_output.txt` and `gradle_compile_output.txt` record a Kotlin compile failure caused by duplicate `georeferenceOk` declarations. They are historical artifacts, not proof of the current source's build status, and were not rerun for this read-only audit.

## Minimal recommended regression matrix

| Case | Test layer | Expected assertion |
|---|---|---|
| Empty file and non-JPEG bytes with `.jpg` name | Android instrumentation through `DocumentLoader` | Specific rejection; no `jpeg_doc_*` temp remains; open state is not stuck |
| Current six-byte pre-SOF truncation | Android instrumentation through `DocumentLoader` | Expected bounds-validation exception, not arbitrary `Throwable`; temp copy removed |
| Valid SOF with truncated scan data / missing EOI | Android instrumentation through `BitmapFactory` and loader/ViewModel | Either explicit failure or documented partial-image behavior; no crash or silent success |
| Valid JPEG with missing EXIF, malformed EXIF segment, and out-of-range orientation | Android instrumentation through `ExifInterface` and loader | Normal-orientation fallback where recoverable, otherwise clean error and cleanup |
| Zero/invalid dimensions and upper-end JPEG dimensions | Android instrumentation with a small crafted header fixture | Reject invalid bounds; bound output/decode behavior for large dimensions without allocating a giant uncompressed fixture |
| Unsupported/progressive region decode after valid base decode | Android instrumentation | Base preview remains; high-resolution tile is disabled; no crash |
| Dimension/sample-size edge arithmetic | JVM unit test for pure helper only | Positive bounded sample size across valid dimensions; no Android APIs in this test |

Use deterministic, checked-in tiny JPEG byte fixtures for malformed segment cases, or generate them from a stable valid JPEG and truncate/patch known offsets. Keep decoder-specific assertions in instrumentation tests. Replace the machine-local `ImageIO` dependency with a portable fixture or explicitly mark the test skipped when unavailable; a normal return must not masquerade as coverage.

## Recommended next steps

1. Tighten the corrupt instrumentation assertion to the expected failure type/message and retain the cache-directory before/after check.
2. Add one post-SOF truncation fixture and malformed-EXIF fixture on Android instrumentation; choose and assert the intended partial-decode policy.
3. Add Android unit/instrumentation tasks to CI or document a reproducible emulator/API command and make its result a release gate.
4. Reduce stress-fixture peak memory (for example, draw directly into a bitmap instead of staging a full `IntArray`) so decoder coverage runs on a modest emulator.
5. Treat cleanup deletion as best-effort but observable if `File.delete()` fails.
