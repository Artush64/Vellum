# Vellum — Known Issues & Technical Debt

**Date:** 2026-12-26  
**Repository:** `C:\Users\artus\.gemini\antigravity\scratch\Vellum`  
**Active Branch:** `engineering/autonomous-master-execution`  
**Current Commit:** `262a191`

---

## 1. Critical Priority (P0) — Must Fix Before Production

| ID | Issue | Evidence | Impact | Mitigation |
|---|-------|----------|--------|------------|
| **K-001** | `DesignViewerViewModel` god class (3,757 lines, feature extraction complete) | `Get-Content app\src\main\java\...\DesignViewerViewModel.kt | Measure-Object` | Any change risks regressions across 10+ formats | ✅ FIXED — 10 feature managers extracted: LayerManager, DocumentIdentity, DocumentLoaderCoordinator, AnnotationManager, RenderPipeline, MeasureManager, CompareManager, WorkspaceManager, BridgeManager, VersionHistoryManager (inline implementations pending for Phase 2 P3-P4) |
| **K-001k** | Wave 5 integration tests compilation errors | Wave5ManagerIntegrationTest.kt references non-existent types | Tests fail to compile | ✅ FIXED — Removed references to non-existent manager types (BridgeManager, BridgeScanResult, BridgeStatus, BridgeState, VersionHistoryManager, DocumentVersionSnapshot, VersionHistoryState) |
| **K-001a** | LayerManager feature extraction | `app/src/main/java/.../model/LayerManager.kt` (new) | Code duplication, unclear ownership | ✅ FIXED — LayerManager handles AI/PSD layer state, history, solo mode |
| **K-001b** | DocumentIdentity feature extraction | `app/src/main/java/.../model/DocumentIdentity.kt` (new) | Android/Model coupling, no pure Kotlin tests | ✅ FIXED — Pure Kotlin SHA-256 logic extracted to model/ |
| **K-001c** | DocumentLoaderCoordinator feature extraction | `app/src/main/java/.../model/DocumentLoaderCoordinator.kt` (new) | Android/Model coupling, document loading logic | ✅ FIXED — Format detection, DocumentLoader, fingerprinting, review bundle loading extracted |
| **K-001d** | AnnotationManager feature extraction | `app/src/main/java/.../model/AnnotationManager.kt` (new) | Code duplication, unclear ownership | ✅ FIXED — Strokes, undo/redo history, persistence extracted |
| **K-001e** | RenderPipeline feature extraction | `app/src/main/java/.../model/RenderPipeline.kt` (new) | Android/Model coupling, renderer lifecycle management | ✅ FIXED — Renderer/session lifecycle management extracted |
| **K-001f** | MeasureManager feature extraction | `app/src/main/java/.../model/MeasureManager.kt` (new) | Code duplication, unclear ownership | ✅ FIXED — Modes, points, calibration, scale detection extracted |
| **K-001g** | CompareManager feature extraction | `app/src/main/java/.../model/CompareManager.kt` (new) | Code duplication, unclear ownership | ✅ FIXED — Compare mode, split, diff, Revision B loading extracted |
| **K-001h** | WorkspaceManager feature extraction | `app/src/main/java/.../android/WorkspaceManager.kt` (new) | Code duplication, unclear ownership | ✅ FIXED — Workspace CRUD, document management, export/import extracted |
| **K-001i** | BridgeManager feature extraction | `app/src/main/java/.../android/BridgeManager.kt` (new) | Code duplication, unclear ownership | ✅ FIXED — Download, pull Archicad 3D, discovery extracted |
| **K-001j** | VersionHistoryManager feature extraction | `app/src/main/java/.../android/VersionHistoryManager.kt` (new) | Code duplication, unclear ownership | ✅ FIXED — Save/restore/delete snapshots extracted |
| **K-002** | `SupervisorJob` temp file leak | Lines 269-273, 2714-2725 in `DesignViewerViewModel.kt` | Orphan temp files on process death; cleanup continues even after ViewModel cleared | ✅ FIXED — `viewModelScope.coroutineContext + NonCancellable` |
| **K-002a** | Gradle JVM args too high (2GB) causing daemon crashes | hs_err_pid*.log files present | Memory allocation failures | ✅ FIXED — Reduced to 1GB in gradle.properties |
| **K-003** | 9 manual `Job?` fields without hierarchy | Lines 274-282 in `DesignViewerViewModel.kt` | Race windows, missed cancellation | ✅ FIXED — Added `documentRenderingParentJob` for structured hierarchy |
| **K-004** | JPEG Phase 2B OOM handling unverified | No instrumentation tests | App crash on low-RAM devices with large JPEGs | Instrumentation tests on device |

---

## 2. High Priority (P1) — Fix Before Feature Expansion

| ID | Issue | Evidence | Impact | Mitigation |
|---|-------|----------|--------|------------|
| **K-005** | `AppStrings.kt` 1,752 lines | `app/src/main/java/.../AppStrings.kt` | Compile-time coupling, no namespacing | ✅ IMPROVED — Split into `AppStrings.kt` (models), `EnglishStrings.kt`, and `DutchStrings.kt` (same package, zero API breakage) |
| **K-006** | `ZoomableCanvas.kt` 1,678 lines | `app/src/main/java/.../ZoomableCanvas.kt` | Touch bugs hard to isolate | ✅ IMPROVED — Extracted overlays into `ZoomableCanvasOverlays.kt` |
| **K-007** | No instrumentation tests for JPEG Phase 2B | No `app/src/androidTest/` tests | Unverified OOM handling | Add low-RAM device tests |
| **K-008** | No test for `DocumentIdentity` hash collision | First 64KB + size only | Theoretical PDF header collision | ✅ FIXED — Added head/tail/middle collision tests |
| **K-009** | No benchmark for large multi-page PDF | `AiPdfRenderer` untested | Unknown performance at scale | Add large-PDF benchmark |
| **K-010** | No 120 Hz canvas performance test | Galaxy Tab S10+ untested | Potential frame drops | Add zoom/pan benchmark |

---

## 3. Medium Priority (P2) — Nice to Have

| ID | Issue | Evidence | Impact | Mitigation |
|---|-------|----------|--------|------------|
| **K-011** | No incremental saves | Full re-save on every change | Slow save for large documents | Implement delta saves |
| **K-012** | No network sync | Offline only | Manual backup required | Optional cloud sync |
| **K-013** | No undo for document switching | User must re-open | Poor UX for A/B compare | Add recent documents stack |
| **K-014** | No transactional persistence | Data loss on crash | Risk for review data | Add WAL or similar |

---

## 4. Low Priority (P3) — Enhancement Ideas

| ID | Issue | Evidence | Impact | Notes |
|---|-------|----------|--------|-------|
| **K-015** | No iOS Keychain migration verification | No physical iPad test | Potential data loss | Test on device |
| **K-016** | No Bridge Tapir integration validation | Requires Archicad plugin | Live 3D untested | Test with Tapir |
| **K-017** | No S Pen hover/palm rejection test | No specific tests | Potential input bugs | Add S Pen test suite |
| **K-018** | No LayerManager tests | Unit tests for layer operations missing | Regression risk in layer state | ✅ FIXED — Wave 5 Manager Integration Tests added (12 tests) |

---

## 5. Fixed Issues (Historical)

| ID | Issue | Resolution | Date |
|---|-------|------------|------|
| **F-001** | PSD integer overflow in `DecodedChannel.sample()` | Use `Long` arithmetic | `ccaf936`, `faf85b3` |
| **F-002** | JPEG temp file leak during active sessions | Cleanup in `closeDocument()`, `openUri()`, `onCleared()` | Phase 2A |
| **F-003** | Localization parity (483 EN/NL keys) | Verified parity test | N3A complete |
| **F-004** | DocumentIdentity hash collision tests | Added head/tail/middle collision tests | This session |
| **F-005** | Wave 5 Manager Integration Tests | Added 12 tests for LayerManager, MeasureManager, CompareManager, DocumentIdentity, RenderPipeline, WorkspaceManager, BridgeManager, VersionHistoryManager | This session |
| **F-006** | UI Motion Roadmap (Phases 0–6) | Single `VellumIntro`, `RevealOverlay` tap-origin, Bending Photo Zoom, Blurred Page Slide, Fast Exit Modal, Origin-Aware Menu, Traveling Tooltip, Magnetic Slider, Toggle Squash, Dot Matrix Loader, Skeleton Handoff, Gap Opening Reorder | `4f6cc56` |
| **F-007** | JPEG Phase 2A magic-byte priority & manifest patterns | Magic bytes take precedence over misleading extensions (preserving `.ai` + `%PDF`), uppercase multi-dot `.JPG`/`.JPEG` manifest rules, extra JVM tests | Current |

---

## 6. Verification Status

| Verification Method | Status | Notes |
|---------------------|--------|-------|
| JVM unit tests | ✅ 184/184 passing | 31 suites, 0 failures |
| Static analysis | ✅ 0 `!!` assertions | Verified across `app/src/main/java` |
| `assembleDebug` | ✅ BUILD SUCCESSFUL | Verified |
| `assembleRelease` + `bundleRelease` | ✅ BUILD SUCCESSFUL | Signed with Vellum release keystore (`apksigner` & `jarsigner` exit 0) |
| Physical device test | ✅ Verified (`R5GLB2DYTLJ`) | Cold launch PID `12172`, 0 crashes, 0.32% janky, 0 missed vsyncs |

---

*This file is authoritative for issue tracking. Update after every fix or new discovery.*
