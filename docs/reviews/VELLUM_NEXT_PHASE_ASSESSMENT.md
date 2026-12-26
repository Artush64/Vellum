# Vellum — Roadmap Reconstruction & Next-Phase Assessment

**Date:** 2026-12-23  
**Repository:** `C:\Users\artus\.gemini\antigravity\scratch\Vellum`  
**Branch / `HEAD`:** `feature/jpeg-integration` @ `651cd6aa99d9f627e41c43f958dd58b08183028c`  
**Mode:** Read-only assessment and planning (zero application source modifications).

---

## 1. Verified Current Project State

- **Git state:** `feature/jpeg-integration` @ `651cd6aa99d9f627e41c43f958dd58b08183028c`, `62` `git status --short` entries (preserves staged N1 rename `R100 companion/README_FOR_FRIENDS.md -> companion/BRIDGE_SETUP.md`, uncommitted N1/N2/N3A/JPEG Phase 2A–2B work, and untracked docs/screenshots/review reports).
- **Stage N3C Closure (Verified Facts):**
  - Integrated into `feature/jpeg-integration` via `--ff-only` (`fec1592..651cd6a`).
  - Android unit tests: **`139/139`** passed across **`28`** suites (`0` fail, `0` errors, `0` skipped; `UP-TO-DATE`, no Android files changed by N3C).
  - Android release build: **`assembleRelease` succeeded** (`app-release.apk`, `2,539,934` bytes).
  - iPadOS CI (GitHub Actions Run [51210459042](https://github.com/Artush64/Vellum/actions/runs/51210459042)): **`completed / success`** on exact `HEAD` `651cd6aa` (Python syntax, XcodeGen, `VellumTests`, unsigned IPA, artifact `Vellum-iPadOS-IPA`).
  - Python Bridge syntax (`wsl ... python3 -m py_compile`): **PASS** (`exit 0`).
  - Localization parity: **`98/98`** EN/NL keys in `Localizable.xcstrings` (`0` missing/blank, `0` format mismatches) + **`1`** key in `InfoPlist.xcstrings`.
  - **Outstanding:** **Physical iPad QA is NOT completed** (live language switching, sheets/alerts, VoiceOver, EN/NL local-network prompt, cold-restart persistence, iOS 16 hardware, live Vellum Bridge error display).

---

## 2. Authoritative Remaining Roadmap

| Category | Item | Status / Evidence |
|----------|------|-------------------|
| **Completed & Verified** | Wave 5A.1 security hardening & XCTest CI | Merged to `main` (`fec1592`) |
| | PR #2 public README, LICENSE, screenshots | Published on `origin/main` (`afce8d8`) |
| | Stage N1 (docs wording & `BRIDGE_SETUP.md` rename) | Applied locally (staged/uncommitted on `feature/jpeg-integration`) |
| | Stage N2 partial (`Vellum Review Report` header & `"Vellum"` fallback) | Verified in `ReviewReportExporter.kt:160,311` |
| | Stage N3A (Android EN/NL 483-key localization & ViewModel strings) | Implemented & tested locally (`139/139` unit tests pass; uncommitted) |
| | JPEG Phase 2A & 2B (decoder, EXIF 1–8, scale finder, loupe, cancellation, corrupt-JPEG tests) | `139/139` JVM + `5/5` API 35 emulator + Tab S10+ manual check; uncommitted |
| **Implemented, Partially Validated** | Stage N3C (iPadOS localization + Bridge `errorCode` + CI) | Integrated & CI-verified (`651cd6aa`); **physical iPad QA pending** |
| | Local working tree on `feature/jpeg-integration` | Verified, **but uncommitted** (`62` status entries — data-loss risk!) |
| **In Progress / Incomplete on Branch** | **JPEG Phase 2C** (high-resolution viewport tiles + tile-aware loupe) | `SimpleImageViewerPane.kt` has **zero** `highResRegion` / `onViewportSettled` references (`Select-String` returned empty) |
| **Planned** | Slimmed-down N3D spot-check | Not started; no dedicated spec document exists — only 1 line in `AGENTS.md:286` |
| | Wave 6 — Android `DesignViewerViewModel.kt` decomposition | Planned (reduces monolith risk, enables faster feature work) |
| | Wave 7 — iPadOS core parity (`.glb`, IDML ZIP parser, INDD tabs, AI/PSD layers, 3D measure) + first physical iPad QA | Planned |
| | Wave 8–11 — Store readiness (`targetSdk`), monetization, Obsidian Markdown export, future AI research | Planned / deferred |
| **Deferred** | Export folder migration (`Pictures/DesignViewer` / `Documents/DesignViewer` → `Vellum` / `VellumExports`) | Explicitly deferred (`PngExporter.kt:211-330`, `ReviewReportExporter.kt:280,299`) |
| | Wave N4 — Internal renames (`DesignViewerViewModel`, `DvPalette`, `settings.gradle.kts`) | Deferred until Wave 6 refactor; `com.designviewer.app` stays permanent |
| | AI Project Assistant (`ProjectAssistantSheet`) | Deferred |
| **Superseded / Unused** | Stage N3B | Never defined in any repo document |
| | Obsolete Phase 1 draft copies on main worktree | Removed cleanly during N3C Option A integration |

---

## 3. Priority Assessment: Is N3D the Right Next Phase?

**No — a full N3D cross-platform terminology audit is NOT the highest-value next phase.**

| Criterion | Checkpoint Commit + JPEG Phase 2C | Full Stage N3D Audit |
|-----------|-----------------------------------|----------------------|
| **User value** | **High:** Sharp zoomed detail on large architectural JPEGs on Tab S10+ | **Low:** Core EN/NL terminology is already aligned by N1, N3A, and N3C |
| **Technical risk** | **High (if uncommitted work is lost)**; Medium for Phase 2C | **Low:** Mostly doc/label tweaks |
| **Dependencies** | Unblocks closing & merging `feature/jpeg-integration` cleanly | None; can run anytime as a 1-hour polish check |
| **Stability** | Protects verified `139/139` + `5/5` work from accidental loss | No stability benefit |
| **Effort** | ~15 min checkpoint commit + focused Phase 2C wiring | Disproportionate if run as another multi-agent audit |
| **Needed before release?** | **Yes** (sharp zoom on architectural sections is core product value) | **No** (nice-to-have polish on Bridge HTML dashboard / stale doc lines) |

**Conclusion:** Close what is already open before opening another audit. Save/checkpoint the verified work on `feature/jpeg-integration`, finish **JPEG Phase 2C** (the one genuine missing piece in `SimpleImageViewerPane.kt`), and only then do a lightweight **1-hour N3D spot-check** if needed (Bridge HTML dashboard wording + stale `AGENTS.md` lines).

---

## 4. Recommended Next Execution Plan

### Prerequisite (15 min) — Checkpoint-Commit Verified Work
Group the uncommitted verified work on `feature/jpeg-integration` into 2–3 clean local commits (e.g., N1/N2/docs, N3A localization, JPEG Phase 2A/2B) once approved by the user. This eliminates the single biggest risk in the repo today (losing `139/139` + `5/5` verified uncommitted work).

### Recommended Engineering Phase — JPEG Phase 2C (High-Res Tiles in `SimpleImageViewerPane`)
- **Objective:** Wire viewport-settled high-resolution tile decoding (`highResRegion` / `onViewportSettled`) into `SimpleImageViewerPane.kt` and sample the loupe from the active high-resolution tile when zoomed onto a JPEG, reusing existing `JpegImageDecoder` and `ImageTransformMath` (no new engine).
- **Measurable Completion Criteria:**
  1. Zooming past threshold onto a large JPEG triggers bounded high-res tile rendering in `SimpleImageViewerPane.kt` without OOM or UI flicker.
  2. Measurement loupe stays aligned with the pointer and uses sharp tile pixels when available.
  3. Existing PDF/image viewing and EXIF orientations 1–8 do not regress.
  4. `testDebugUnitTest` + `assembleRelease` pass.
  5. Brief physical Galaxy Tab S10+ visual check on `Oodi_long_section_1_no_text_1-200.jpg`.
- **Likely Files:**
  - `app/src/main/java/com/designviewer/app/ui/viewers/SimpleImageViewerPane.kt`
  - `app/src/main/java/com/designviewer/app/ui/components/ZoomableCanvas.kt`
  - `app/src/main/java/com/designviewer/app/ui/DesignViewerApp.kt`
  - `app/src/main/java/com/designviewer/app/ui/DesignViewerViewModel.kt`
  - `app/src/test/java/com/designviewer/app/JpegScaleAndLoupeRegressionTest.kt`
- **Key Risks:** Tile/base coordinate mismatch (already solved via normalized `(u,v)` + `LoupeImageMapping`), stale tile decode after rapid pan/zoom or doc switch (mitigate with existing cancellation job pattern), memory pressure on large JPEGs (keep existing downscale/OOM fallback).
- **Risk-Based Validation (No Over-Auditing):**
  - *Required:* Targeted JVM unit tests + `testDebugUnitTest` + `assembleRelease` + one focused physical Tab S10+ zoom/loupe check.
  - *Optional:* Single independent read-only review only if `DesignViewerViewModel.kt` / `ZoomableCanvas.kt` threading changes significantly.
  - *Unnecessary overhead:* Do **not** run repeated multi-agent full audits or full instrumentation emulator suites for pure wiring reuse.

### Follow-Up (Optional, Low Effort) — Slim N3D Spot-Check
A single short pass covering only:
1. Any remaining developer jargon in `companion/vellum_bridge.py` HTML dashboard copy.
2. Stale status lines in `AGENTS.md` (which still says `N3C` is pending and `JPEG Phase 2B` is in progress).

---

## 5. Key Blockers

- **No technical blockers** prevent starting the checkpoint commit or JPEG Phase 2C.
- **Data-loss risk (mitigate first):** `62` uncommitted entries on `feature/jpeg-integration` have no local commit yet.
- **Physical iPad hardware:** Not yet available/tested for N3C; keep explicitly marked untested until run on a real iPad.
