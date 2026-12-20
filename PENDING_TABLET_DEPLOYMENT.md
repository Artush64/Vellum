# Vellum — Pending Physical Tablet Deployment (Galaxy Tab S10+)

**Status:** Wave 3 signed Release APK installed and launched on Samsung Galaxy Tab S10+ (`R5GLB2DYTLJ`, `SM_X820`) with zero crashes (`PID=28052`, `CRASH_LEN=0`). Manual interactive tablet verification items below remain for hands-on testing.  
**Last Physical Tablet Deployment:** Wave 3 (`release_dist/Vellum-v1.0.0-release.apk`), previous backups preserved under `release_dist/backups/`.

---

## 1. Files Waiting to Be Transferred & Installed
- `release_dist/Vellum-v1.0.0-release.apk` (signed Release APK with Pre-Wave 3 DAE & XML fixes)
- `release_dist/Vellum-v1.0.0-release.aab` (signed Play Store AAB, kept on PC)
- Backup of previous working Wave 2 release preserved at:
  - `release_dist/backups/Vellum-v1.0.0-wave2-release.apk`
  - `release_dist/backups/Vellum-v1.0.0-wave2-release.aab`

---

## 2. Changes Made Since Last Physical Tablet Deployment
1. **Fixed `.dae` (COLLADA) & Android XML Parsing (`SafeXml.kt`, `ColladaParser.kt`):**
   - Guarded `DocumentBuilderFactory.isExpandEntityReferences` and `isXIncludeAware` in `runCatching` so Android's Harmony/Expat `DocumentBuilderFactoryImpl` no longer throws `"This parser does not support specification 'Unknown' version '0.0'"`.
   - Made `SafeXml` zero-copy pre-scan single-pass.
   - Updated `ColladaParser` to use `namespaceAware = true` with `getElementsByTagNameNS("*", ...)` and `localTag()`, supporting COLLADA 1.4.1, 1.5.0, missing/unexpected `version` attributes, prefixed namespaces (`c:COLLADA`), and no-namespace files, with clear errors on non-COLLADA or unsupported geometry files.
2. **Added Comprehensive Tests (`ColladaParserTest.kt`, `AndroidRuntimeValidationTest.kt`, `Wave2PerformanceBenchmarkTest.kt`):**
   - Verified 7 DAE edge cases on JVM + 5 real Android-runtime tests on `DesignViewer_Tablet` (API 35 emulator).
   - Verified isolated 5-warmup + 15-iteration median benchmarks confirming all Wave 2 optimizations are faster with lower allocations.

---

## 3. Deferred Deployment Steps (Run When Galaxy Tab S10+ Is Connected)
```powershell
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$adb = "$env:ANDROID_HOME\platform-tools\adb.exe"
& $adb devices -l   # Confirm R5GLB2DYTLJ (SM_X820)
& $adb -s R5GLB2DYTLJ install -r release_dist\Vellum-v1.0.0-release.apk
& $adb -s R5GLB2DYTLJ push release_dist\Vellum-v1.0.0-release.apk /sdcard/Download/Vellum-v1.0.0-release.apk
& $adb -s R5GLB2DYTLJ shell am start -W -n com.designviewer.app/.MainActivity
& $adb -s R5GLB2DYTLJ logcat -d -b crash
```

---

## 4. Pending Manual Physical-Tablet Test Checklist
1. **DAE 3D Import:** Open a real Archicad `.dae` file on the Galaxy Tab S10+ — confirm it loads in 3D without the `"specification 'Unknown' version '0.0'"` error, orbit/pan/zoom smoothly, and test Section Plane & 3D Measure.
2. **S Pen & 120Hz Canvas:** Open a large `.ai` or `.pdf` plan, draw with S Pen (pen, highlighter, side-button eraser, palm rejection), zoom past 2.1× for high-res tile rendering, and check `PageNavigatorDialog`.
3. **File Picker & MediaStore Export:** Open files via SAF picker, export PNG/JPG/PDF to `Pictures/DesignViewer`, and verify exported files appear in Gallery/Files.
4. **Vellum Bridge (Optional):** Pair with `companion/vellum_bridge.py` over Wi-Fi using the 6-digit PIN and test Pull Live 3D / file sync.
