# Vellum — Claude for Open Source Application Research Brief

> **Document Purpose:** Comprehensive, evidence-based research brief prepared for drafting a final application to Anthropic's **Claude for Open Source Program**. This is **not** the final application text.  
> **Repository:** <https://github.com/Artush64/Vellum>  
> **Public `main` Commit:** `fec1592357700ea32490ff1decf0e10c7cc66e30` (PR #1 merged `2026-12-21T21:30:11Z`)  
> **Local Working Branch (Uncommitted):** `feature/jpeg-integration` (JPEG Phase 2A + Phase 2B — not yet pushed to GitHub)  
> **Verification Date:** `2026-12-22`

---

## 1. Executive Summary

- **What Vellum is:** An offline-first design, CAD, and architecture review workspace built for large tablets—primarily a native Android tablet app (Kotlin + Jetpack Compose + OpenGL ES 2.0), accompanied by a Python LAN desktop companion (**Vellum Bridge**) for live Archicad 3D streaming and an early-stage native iPadOS companion port (`iosApp/`, SwiftUI + PDFKit + PencilKit + SceneKit/ModelIO).
- **Who is applying:** An independent architecture student in Belgium building Vellum alongside their studies to solve practical multi-format document review and site-visit workflow problems encountered in architectural education.
- **What Anthropic's program offers:** **6 months of complimentary Claude Ultra** (up to **10,000 approved recipients** on a rolling basis; individual, non-transferable use; no automatic renewal; decisions final; no rejection emails).
- **Honest eligibility reality (critical):**
  1. **Maintainer Track (Section 2.1):** Vellum and the applicant do **not** currently meet any of the six published numerical or foundation routes (0 dependent repos, 0 dependent packages, 0 published package downloads, 0 public merged PRs outside the applicant's own repo, 0 external contributors, unindexed OpenSSF Criticality Score).
  2. **Mandatory General Eligibility Blocker (Section 2.3):** The public GitHub repository `Artush64/Vellum` currently has **no `LICENSE` file** (`license: null`). Public repository visibility does **not** constitute an OSI-approved open-source license. It is also missing a root **`README.md`** and a GitHub repository description.
  3. **Only viable application route:** Add an OSI-approved `LICENSE` file and a concise `README.md` (plus confirm age ≥ 18 and Anthropic non-affiliation), then apply honestly under the **Discretionary Ecosystem Impact Track (Section 2.2)**. Because Anthropic's discretionary track emphasizes projects the broader open-source ecosystem depends on, acceptance for an early-stage standalone app is uncertain and should be framed around verifiable technical substance rather than volume metrics or student-discount framing.

---

## 2. Applicant Background

### Verified Facts
- **Academic & developer context:** Architecture student in Belgium developing Vellum independently alongside architectural studies (`AGENTS.md`, user brief).
- **GitHub profile:** <https://github.com/Artush64>
  - Account created: **`2024-08-09T17:31:33Z`** (**2 years, 4 months, and 13 days old** as of `2026-12-22` — satisfies the ≥ 2-year GitHub account requirement in Section 2.3).
  - Public repositories (`2`):
    1. `Artush64/Vellum` (Kotlin, created `2026-12-21T02:02:54Z`, 0 stars, 0 forks, `license: null`).
    2. `Artush64/AI-clipper-saas` (Python, created `2026-07-13T00:14:29Z`, 0 stars, 0 forks, `license: null`).
  - Followers / following: `0` / `0`.
- **Regional workflow context:** Vellum defaults to **Dutch (`nl`)** with full runtime **English (`en`)** parity and includes Dutch RD New (`EPSG:28992`) GIS coordinate support alongside WGS84 (`EPSG:4326`) and Web Mercator (`EPSG:3857`) (`AGENTS.md`, `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md`).

### Not Established / Do Not Invent
- No university endorsement, faculty sponsorship, institutional partnership, or confirmed studio pilot exists in the repository or public sources.
- No verified external student testimonials or active external user counts exist.
- Age (≥ 18), non-affiliation with Anthropic, and any non-public or alternate-account open-source contributions must be confirmed directly by the applicant (see Section 12).

---

## 3. Origin and Motivation of Vellum

### Practical Problem in Architectural Education
During studio reviews, desk crits, and site visits, architecture and urban-design students routinely juggle files across incompatible, expensive desktop ecosystems (`AGENTS.md`, `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md`, `companion/README_FOR_FRIENDS.md`):
- Vector sheets and presentation boards in Adobe Illustrator (`.ai`) and PDF (`.pdf`) with nested layers.
- Raster diagrams and post-production renders in Adobe Photoshop (`.psd`), TIFF (`.tif`/`.tiff`), SVG (`.svg`), and JPEG (`.jpg`/`.jpeg`).
- Publication layouts in Adobe InDesign (`.indd` and `.idml`).
- 3D BIM and massing models from Archicad (`.pln`/`.pla`, which are closed proprietary formats) or exported meshes (`.dae`, `.obj`, `.stl`, `.glb`).
- Spatial/urban context layers in GIS formats (`.geojson`, `.gpkg`).

Opening these formats on a tablet during a critique or on a site without reliable Wi-Fi normally requires multiple apps, manual re-exports, cloud uploads, or paid desktop licenses.

### How Vellum Addresses the Problem
- **Single offline-first tablet workspace:** Parsing, rendering, layer toggling/compositing, 3D viewing, S Pen sketching, calibrated measuring, GIS overlays, review pins, version snapshots, and exports run locally on-device with zero cloud lock-in or telemetry (`VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md`).
- **Practical studio bridge (optional):** **Vellum Bridge** (`companion/vellum_bridge.py`) is an optional Python stdlib LAN companion that pulls live 3D geometry from an open Archicad project via the open-source **Tapir** add-on (`Get3DGeometryOfElements`) and saves it locally on the tablet for offline use (`companion/README_FOR_FRIENDS.md`).
- **Realistic long-term vision:** Publish Vellum on **Google Play** and the **Apple App Store** so fellow architecture students, architects, designers, and urban planners can use it reliably. A freemium model is planned later (Wave 8 in `ANTIGRAVITY_SESSION_HANDOVER.md`), keeping local documents and the offline core accessible without a subscription.

---

## 4. Target Users and Student Impact

- **Intended primary audience:** Architecture and urban-design students, architects, spatial/graphic designers, and urban planners working on large tablets (Android tablets with S Pen; iPadOS with Apple Pencil as a lighter companion viewer).
- **Concrete student benefits grounded in implemented features:**
  - Review `.ai`, `.pdf`, `.psd`, `.indd`, `.idml`, `.svg`, `.tif`, and 3D `.dae`/`.obj`/`.stl`/`.glb` files offline on site or in studio without cloud subscriptions.
  - Annotate drawings with palm-rejected S Pen tools (pen, highlighter, line, arrow, eraser, barrel-button modifiers).
  - Perform calibrated architectural scale measurements (`m`, `cm`, `mm`), area/path takeoffs, and automatic scale-bar detection; export quantity registers as CSV, A4 PDF, or GeoJSON.
  - Switch instantly between Dutch and English and between Dark Studio and Light Studio themes.
  - Bundle related drawings and markups into portable offline `.zip` review packs with SHA-256 document identity fingerprinting.
- **Honest adoption status:** Public release has **not** happened yet. External student adoption, peer testing feedback, and classroom/institutional interest are **`UNKNOWN` / not documented**. Do **not** claim existing student adoption without applicant confirmation.

---

## 5. Technical Overview

Vellum is **three components at markedly different maturity levels** inside one repository (`VELLUM_TECHNICAL_AUDIT.md`, verified against local source counts on `2026-12-22`):

### 5.1 Android Tablet App (`app/`) — Primary Platform (Advanced Beta)
- **Stack:** Kotlin `2.0.21`, AGP `8.7.2`, Gradle `8.10.2`, JDK `17`, Jetpack Compose (BOM `2024.11.00`), Material 3, OpenGL ES 2.0, `compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`.
- **Minimal dependencies:** Zero heavy third-party frameworks (no Room, no Hilt/Dagger, no Retrofit/OkHttp; uses Kotlin Coroutines `1.9.0`, `HttpURLConnection`, and `org.json`).
- **Source footprint (local working tree vs `main`):**
  - Main Kotlin files: **`92`** local (`90` on `main` at Wave 4 audit).
  - JVM unit test files: **`28`** local (`26` on `main` at Wave 4 audit).
  - Android instrumentation test files: **`4`** local (`3` on `main` at Wave 4 audit).
  - Non-null assertion (`!!`) count in `app/src/main/java`: **`0`**.
- **Architecture:** Single-ViewModel unidirectional data flow (`DesignViewerViewModel` → immutable `StateFlow<ViewerUiState>`), pure-Kotlin JVM-testable `model/` and `parser/` packages (`SafeXml`, `AiParser`, `AiPdfLayerPatcher`, `PsdParser`, `InddParser`, `IdmlParser`, `SvgParser`, `TiffParser`, `ColladaParser`, `Model3DParser`, `GeoOverlayParser`), and Wave 3 extracted coordinators (`UndoRedoHistory`, `CanvasDomainOps`, `DocumentSaveCoordinator`, `DocumentExportCoordinator`).
- **Release engineering:** R8 minification, resource shrinking, and signed APK/AAB generation (`release_dist/`, signing keys excluded from Git).

### 5.2 Vellum Bridge Desktop Companion (`companion/vellum_bridge.py`)
- **Stack:** Python `3.11` standard library only (`53,895` bytes), HTTP server on port `8765`, UDP LAN discovery on port `8766`.
- **Capabilities:** Sync folder (`Documents\VellumSync`), optional PIN auth, Archicad instance scanning, live 3D pull via the open-source Tapir add-on, and an InDesign ExtendScript helper (`scripts/Export_For_DesignViewer.jsx`) to embed all-page previews.
- **Security (hardened in Wave 5A.1, `fec1592`):** Loopback/LAN checks, PIN auth, CSRF/path-traversal protection, and `py_compile` verification.

### 5.3 iPadOS Companion Port (`iosApp/`) — Early-Stage SwiftUI MVP
- **Stack:** SwiftUI, `PDFKit`, `PencilKit`, `SceneKit` + `ModelIO` (note: **not** custom Metal shaders—`VELLUM_TECHNICAL_AUDIT.md` flagged earlier wording drift in `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md`), generated with XcodeGen (`iosApp/project.yml`).
- **Source footprint (`main` at `fec1592`):** `10` Swift main files + `2` XCTest files (`KeychainTransactionTests.swift`, `SvgSecurityTests.swift` added in Wave 5A.1).
- **CI:** `.github/workflows/ios-build.yml` runs on GitHub Actions `macos-15`, generating the Xcode project, running XCTest, and uploading an unsigned `Vellum-iPadOS-IPA` artifact.
- **Maturity gap:** Significantly less complete than Android (no AI/PSD layer editing, no `.glb` parity, no 3D section plane/measure/BIM grouping, no measure/GIS/review pins, `PKCanvasView` overlay not yet page-anchored to `PDFView` zoom/scroll, and no physical iPad runtime verification yet).

### 5.4 Security, Privacy & Known Technical Debt
- **Strengths:** 100% offline core; `SafeXml` XXE rejection; Android Keystore (`SecureSecretStore`); `.gitleaks.toml` secret-scanning config; Wave 5A.1 (`fec1592`) transactional iOS Keychain (`KeychainStore.swift`), SVG `WKWebView` JS-disabled CSP sanitization with atomic CDATA CSS validation, and cross-platform Bridge security hardening (`SecurityHardeningTest.kt`, `KeychainTransactionTests.swift`, `SvgSecurityTests.swift`).
- **Known technical debt (transparent engineering assessment):**
  - `DesignViewerViewModel.kt` is a large monolithic file (~`3,698` lines on local branch; `3,495` lines at Wave 4 audit), planned for decomposition in Wave 6.
  - `app/src/main/res/xml/network_security_config.xml` was tightened in Wave 5A.1 (`fec1592`).
  - No GitHub Actions CI workflow exists for **Android** yet (only iPadOS has `.github/workflows/ios-build.yml`).
  - Android `targetSdk = 35` lags behind Android 17 (API 37) running on the developer's test tablet.

---

## 6. Verified Features and Development Status

> **Note on branch separation:** Items marked **(local `feature/jpeg-integration`)** are implemented in the local working tree and are **not yet committed or pushed to public `main` (`fec1592`)**.

| Feature / Area | Platform | Status | Evidence & Notes |
| :--- | :--- | :--- | :--- |
| **PDF rendering, navigation & zoom** | Android | **Implemented and verified** | `AiPdfRenderer.kt`, `DiskRenderCache.kt`, `Wave4AndroidReliabilityTest.kt`, physical Tab S10+ `ACTION_VIEW` stability (`CRASH=0`, ~121 MB PSS). |
| **Illustrator (`.ai`) & OCG layer patching** | Android | **Implemented and verified** *(complex real-world `.ai` files need more testing)* | `AiParser.kt`, `AiPdfLayerPatcher.kt`, `AiParserTest.kt`, `LayerReorderTest.kt`, physical `ACTION_VIEW` open (`CRASH=0`). |
| **Photoshop (`.psd`) layer parser & compositor** | Android | **Implemented and verified** *(multi-GB PSDs unverified)* | `PsdParser.kt`, `PsdDocument`, `PsdParserTest.kt`, physical `ACTION_VIEW` re-test (`140 MB` PSS, `CRASH=0`). |
| **IDML (`.idml`) spread & story extraction** | Android | **Implemented and verified** | `IdmlParser.kt`, `IdmlViewerPane.kt`, `IdmlParserTest.kt`, physical `ACTION_VIEW` open (`CRASH=0`). |
| **SVG (`.svg`) rendering** | Android | **Implemented and verified** | `SvgParser.kt`, `SvgAndroidRenderer.kt`, `AndroidRuntimeValidationTest.kt`. |
| **TIFF (`.tif`/`.tiff`) decoding** | Android | **Implemented and verified** *(JVM; large geo-TIFFs unverified on device)* | `TiffParser.kt`, `ExtraFormatsTest.kt`, `Wave2PerformanceBenchmarkTest.kt`. |
| **Bilingual EN/NL UI & Dual Themes** | Android | **Implemented and verified** | `AppStrings.kt`, `Theme.kt`, EN/NL parity tests in `StudioHardeningAndProTest.kt` & `Wave3ModularityTest.kt`. |
| **Offline core & zero-cloud design** | Android | **Implemented and verified** | All parsers, renderers, local stores, and exports work offline. |
| **Wave 5A.1 Security Hardening** | Android + iPadOS + Bridge | **Implemented and verified** *(in CI/unit tests; not on physical iPad)* | Merged to `main` via PR #1 (`fec1592`); `SecurityHardeningTest.kt`, `KeychainTransactionTests.swift`, `SvgSecurityTests.swift`; GitHub Actions run `50903673454` `success`. |
| **Android JVM unit test suite** | Android | **Implemented and verified** | `129/129` passed (`27` suites, `0` failures/errors/skipped) on local `feature/jpeg-integration` (`111/111` at Wave 4 baseline on `main`). |
| **Android emulator instrumentation tests** | Android | **Implemented and verified** | Wave 4: `13/13` passed (`DesignViewer_Tablet` API 35 AVD). Phase 2B JPEG: `3/3` passed on same AVD (note: corrupt-JPEG `DocumentLoader` sub-assertion needs fix — flagged in independent review). |
| **Signed APK / AAB release builds** | Android | **Implemented and verified** | `release_dist/Vellum-v1.0.0-release.apk`, `release_dist/Vellum-v1.0.0-playstore.aab`, `Vellum-v1.0.0-release.aab` (`apksigner` / `jarsigner` verified at Wave 4). |
| **3D viewer (`.dae`, `.obj`, `.stl`, `.glb`)** | Android | **Implemented but not fully verified** | `Model3DGlSurface.kt`, `ColladaParser.kt`, `Model3DGrouping.kt`, `ACTION_VIEW` crash-free on Tab S10+ (`0` GL errors); unlocked visual inspection, section plane & 3D measure ergonomics still pending. |
| **InDesign (`.indd`) preview & inspector** | Android | **Implemented but not fully verified** | `InddParser.kt`, `InddViewerPane.kt`; shows embedded XMP previews (requires *All Pages* preview setting for full docs). |
| **S Pen input, palm rejection & barrel modifiers** | Android | **Implemented but not fully verified** | Emulator multi-pointer test passed (`Wave4AndroidReliabilityTest`); hands-on physical S Pen writing latency and ergonomics still pending. |
| **Measure, takeoff, pins, compare, GIS, workspaces, batch export** | Android | **Implemented but not fully verified** | Unit-tested in pure Kotlin; full hands-on physical tablet UX pass still pending. |
| **Vellum Bridge live Archicad 3D pull** | Companion | **Implemented but not fully verified** | Local HTTP/auth/traversal tests passed (`companion/vellum_bridge.py`); live Archicad 30 + Tapir streaming over Wi-Fi not yet verified. |
| **JPEG (`.jpg`/`.jpeg`) integration (Phase 2A + 2B)** | Android | **Partially implemented** *(local `feature/jpeg-integration`, uncommitted)* | Format detection, streaming import, EXIF 1–8 math (`ImageTransformMath.kt`), `JpegImageDecoder.kt`, `JpegSession`, and `BatchExporter` cleanup built; 2 review items open (cancellation race window + corrupt-JPEG test path). UI wiring (Phase 2C) and `docId`-only calibration (Phase 2D) not started. |
| **Archicad `.pln`/`.pla` support** | Android | **Partially implemented** *(format limitation)* | Closed proprietary format; embedded preview + `.dae`/Bridge export guidance only. |
| **iPadOS app (`iosApp/`)** | iPadOS | **Partially implemented** *(CI compiles & runs XCTest; no device test)* | Basic viewing, Wave 5A.1 Keychain/SVG hardening, `BridgeClient`, `SceneKit`/`ModelIO` 3D. Missing AI/PSD layers, `.glb` parity, page-anchored `PencilKit`, and physical iPad runtime validation. |
| **Android GitHub Actions CI** | Android | **Planned or proposed** | Not yet created (`.github/workflows/` currently only has `ios-build.yml`). |
| **ViewModel decomposition (Wave 6)** | Android | **Planned or proposed** | Documented in `VELLUM_TECHNICAL_AUDIT.md` & `ANTIGRAVITY_SESSION_HANDOVER.md`. |
| **AI Project Assistant** | Android | **Planned or proposed** *(deferred)* | Backend foundation exists (`ProjectAssistantEngine`, `ProjectAiCloudClient`), UI intentionally hidden behind "Coming soon". **Not** tied to Claude Ultra integration. |
| **Free/Pro architecture (Wave 8), Obsidian Markdown export (Wave 9), Store release (Wave 10)** | Cross-platform | **Planned or proposed** | Roadmap items only (`ANTIGRAVITY_SESSION_HANDOVER.md`). |

---

## 7. Open-Source Repository Health

All external metrics verified live on **`2026-12-22`** via the GitHub REST API, GitHub web UI, and `deps.dev` API.

| Metric | Verified Value | Source / Method | Date Checked |
| :--- | :--- | :--- | :--- |
| **Repository URL** | `https://github.com/Artush64/Vellum` | GitHub REST API | `2026-12-22` |
| **Visibility** | Public (`private: false`) | GitHub REST API (`/repos/Artush64/Vellum`) | `2026-12-22` |
| **Description** | `null` (empty) | GitHub REST API | `2026-12-22` |
| **Default Branch** | `main` (`fec1592`) | GitHub REST API | `2026-12-22` |
| **Primary Language** | `Kotlin` | GitHub REST API | `2026-12-22` |
| **Repository Created** | `2026-12-21T02:02:54Z` *(~1 day before check)* | GitHub REST API | `2026-12-22` |
| **Last Push** | `2026-12-21T21:31:30Z` | GitHub REST API | `2026-12-22` |
| **Commits on `main`** | **`12`** (earliest local commit: `2026-12-19 04:20:18 +0100`; latest: `2026-12-21 22:30:11 +0100`) | `git rev-list --count HEAD` + `git log` | `2026-12-22` |
| **Stars** | **`0`** | GitHub REST API | `2026-12-22` |
| **Forks** | **`0`** | GitHub REST API | `2026-12-22` |
| **Watchers / Subscribers** | **`0`** | GitHub REST API | `2026-12-22` |
| **Releases** | **`0`** | GitHub REST API (`/releases`) | `2026-12-22` |
| **Contributors** | **`1`** (`Artush64`, 12 commits) | GitHub REST API (`/contributors?anon=true`) | `2026-12-22` |
| **External Contributors** | **`0`** | GitHub REST API (`/contributors?anon=true`) | `2026-12-22` |
| **Merged PRs in `Artush64/Vellum`** | **`1`** (PR #1, authored & merged by `Artush64` — **self-merged, NOT external**) | GitHub REST API (`/pulls?state=all`) | `2026-12-22` |
| **Merged PRs into Repos NOT Owned by `Artush64` (last 12 mo)** | **`0`** | GitHub Search API (`author:Artush64 type:pr is:merged merged:>=2025-12-22`) | `2026-12-22` |
| **Issues (non-PR)** | **`0` open / `0` closed** | GitHub REST API (`/issues?state=all`) | `2026-12-22` |
| **License File (`LICENSE`)** | **`null` — MISSING (NO OSI-approved license yet)** | GitHub REST API (`license: null`) & local root listing | `2026-12-22` |
| **Root `README.md`** | **MISSING** | Local root file listing (`read_file` returned file not found) | `2026-12-22` |
| **Internal Documentation Quality** | Extensive (`AGENTS.md`, `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md`, `VELLUM_TECHNICAL_AUDIT.md`, `STORE_RELEASE_GUIDE.md`, `companion/README_FOR_FRIENDS.md`, `docs/LEARNING_LOG.md`) | Local repository inspection | `2026-12-22` |
| **GitHub Actions Workflows** | `1` active (`Build Vellum iPadOS`, `.github/workflows/ios-build.yml`); **`7` runs (`5` success, `2` initial failure)**; latest `main` run **`50903673454`** (`success`, `2026-12-21T21:30:14Z`) | GitHub REST API (`/actions/workflows`, `/actions/runs`) | `2026-12-22` |
| **Dependent Repositories** | **`0`** | GitHub Dependency Graph (`.../network/dependents`) | `2026-12-22` |
| **Dependent Packages** | **`0`** | GitHub Dependency Graph (`.../network/dependents`) | `2026-12-22` |
| **Published Packages / Monthly Downloads** | **`0` / Not published** (no npm/PyPI/crates.io/RubyGems/Packagist/Maven package or Play/App Store listing) | Repo inspection (`build.gradle.kts`, `STORE_RELEASE_GUIDE.md`) | `2026-12-22` |
| **OpenSSF Criticality Score** | **`UNKNOWN` (not indexed — HTTP `404`)** | `https://api.deps.dev/v3/projects/github.com%2FArtush64%2FVellum` | `2026-12-22` |

> **Important distinction:** `Artush64/Vellum` was published on GitHub on `2026-12-21`, so its public history is only ~1 day old. It is **publicly viewable**, **not yet legally open-source** until an OSI-approved `LICENSE` file is committed.

---

## 8. Anthropic Eligibility Assessment

### Official Program Details (Checked `2026-12-22`)
- **Application page:** <https://claude.com/contact-sales/claude-for-oss>
- **Terms and Conditions:** <https://www.anthropic.com/claude-for-oss-terms>
- **Benefit:** **6 months** of complimentary **Claude Ultra** (cap: **10,000 approved recipients** unless increased; rolling review; 90-day activation window after approval email; individual non-transferable use; no account sharing; overages charged at standard pricing; does not auto-renew; existing paid plans pause and resume after 6 months).
- **Application form fields (`claude.com/contact-sales/claude-for-oss` & Terms Section 3.1):**
  - First name\*, Last name\*, Email\*
  - Select repo on GitHub (GitHub OAuth verification; email sent to GitHub account email)
  - "Tell us about the project's reach and impact: e.g. download numbers, GitHub activity, who depends on it, or the gap it fills in the ecosystem."\*(Terms Section 3.1 specifies **≤ 500 words** for qualification/ecosystem significance explanation)
  - "How will you use the subscription for your project?"\*
  - Other info (optional)
- **Important Terms details:** Anthropic only contacts approved applicants (no rejection notifications); all decisions are final and discretionary; Anthropic evaluates the *substance* of activity and disqualifies inflated/automated/trivial metrics.
- **What Anthropic does NOT explicitly specify:** Review SLA/timeline, how many of the 10,000 slots remain, the exact dollar value or usage limits of Claude Ultra, exact weighting used for discretionary Ecosystem Impact selections, or how future freemium/dual-license store releases are evaluated (provided at least one maintained project is under an OSI-approved license).

### Eligibility Table

| Official Route / Requirement | Requirement (Exact Official Text Summary) | Verified Project / Applicant Evidence | Status |
| :--- | :--- | :--- | :--- |
| **Maintainer — Dependent Repos** (2.1) | ≥ **500** dependent repositories (GitHub dependency graph or public registry) | **`0` dependent repositories** on GitHub Dependency Graph | Does not meet requirement |
| **Maintainer — Dependent Packages** (2.1) | ≥ **100** dependent packages (GitHub dependency graph or public registry) | **`0` dependent packages** on GitHub Dependency Graph | Does not meet requirement |
| **Maintainer — Monthly Downloads** (2.1) | ≥ **200,000** combined monthly downloads across public package registries | Not published to any package registry (`0` downloads) | Does not meet requirement |
| **Core Contributor** (2.1) | Listed committer/maintainer on a recognized foundation or language project (CPython, Rust, Node.js TSC, Apache PMC, CNCF, Kubernetes, Linux kernel, Django, Rails, etc.) | No public indication on `Artush64` profile | Does not meet requirement *(confirm if applicant holds any unlisted role)* |
| **Active Contributor** (2.1) | ≥ **100** merged PRs into public repos the applicant does **not** own in the last **12 months** | **`0`** public merged PRs outside `Artush64` (1 self-merged PR in own repo) | Does not meet requirement |
| **Community Builder** (2.1) | One repo with ≥ **20** unique external contributors with merged PRs in the last **12 months** | **`0`** external contributors on `Artush64/Vellum` | Does not meet requirement |
| **Critical Infrastructure** (2.1) | OpenSSF Criticality Score **≥ 0.4** | **`UNKNOWN` / not indexed** (`deps.dev` HTTP `404`); repo created `2026-12-21` | Does not meet requirement |
| **Ecosystem Impact Track** (2.2 — Discretionary) | Project the open-source ecosystem meaningfully depends on (discretionary written explanation ≤ 500 words) | Early-stage standalone end-user app (0 dependents/users yet), though technically substantive in offline architecture/CAD parsing | Potentially meets requirement |
| **General — Natural Person** (2.3) | Natural person (not company/partnership/entity) | Individual student developer (`Artush64`) | Meets requirement |
| **General — Age ≥ 18** (2.3) | At least 18 years old or age of majority | Not stated in repository/GitHub | Unknown / needs applicant confirmation |
| **General — Supported Region** (2.3) | Resident of supported country/region, not sanctioned | Applicant is a student in **Belgium (EU)**; Anthropic Ireland Ltd serves EU | Meets requirement *(subject to individual export/sanctions check)* |
| **General — GitHub Account Age** (2.3) | Existing GitHub account in good standing, **≥ 2 years old** | `Artush64` created `2024-08-09` (**~2.37 years old**) | Meets requirement |
| **General — Recent Public Activity** (2.3) | Public OSS contribution activity within **90 days** | Active commits, PR #1, and CI runs on **`2026-12-21`** (1 day ago) | Meets requirement |
| **General — OSI-Approved License** (2.3) | Maintain/contribute to ≥ 1 project under an **OSI-approved license** (MIT, Apache 2.0, BSD, GPL, etc.) | **`license: null`** — no `LICENSE` file in `Artush64/Vellum` or `Artush64/AI-clipper-saas` | **Does not meet requirement** *(hard blocker until fixed)* |
| **General — Not Anthropic Affiliated** (2.3) | Not an employee, contractor, agent, or immediate family/household member | Not documented | Unknown / needs applicant confirmation |

### Assessment Summary
- **Strongest possible application route:** **Discretionary Ecosystem Impact Track (Section 2.2)**, **after** adding an OSI-approved `LICENSE` file to satisfy Section 2.3.
- **Weakest areas:** Repository is brand-new publicly (`2026-12-21`), has zero stars/forks/users/dependents/external contributors, is an **end-user app** rather than transitive developer infrastructure, and currently lacks both a `LICENSE` file and a root `README.md`.
- **Is applying now reasonable?** **No — fix the `LICENSE` and `README.md` blockers first.** Once fixed, submitting an honest discretionary application is low-cost, but expectations should remain realistic: Anthropic's Terms explicitly favor projects with broad downstream ecosystem impact.
- **Evidence that would most strengthen the application later:** An OSI-approved `LICENSE` + polished `README.md` with screenshots; Android GitHub Actions CI badge; first public GitHub Release / Play Store beta; real peer testing feedback from architecture students; and/or extracting Vellum's pure-Kotlin parsers (e.g., `AiPdfLayerPatcher`, `PsdParser`, `ColladaParser`, `TiffParser`) as reusable, documented libraries/modules with external contributors.

---

## 9. Strongest Application Arguments

1. **Personal Motivation:** Built by an architecture student in Belgium directly out of day-to-day studio review and site-visit friction—needing one fast, offline tablet workspace for `.ai`, `.pdf`, `.psd`, `.indd`, `.idml`, `.svg`, `.tif`, GIS, and 3D Archicad models without juggling proprietary desktop apps or cloud subscriptions.
2. **Student Impact:** Designed to make multi-format drawing review, S Pen markup, calibrated architectural measuring (`m`/`cm`/`mm`), and 3D section-plane inspection accessible offline to fellow students, architects, and urban planners—with bilingual EN/NL support and zero telemetry.
3. **Technical Ambition:** Substantial engineering depth in a single solo-built codebase: `90+` main Kotlin files with `0` `!!` assertions, zero heavy third-party Android dependencies, pure-Kotlin binary/XML parsers (`AiParser`, `AiPdfLayerPatcher`, `PsdParser`, `InddParser`, `IdmlParser`, `TiffParser`, `ColladaParser`, `GeoOverlayParser`), an OpenGL ES 2.0 3D engine with BIM grouping & section planes, a Python LAN bridge to Archicad/Tapir, a SwiftUI iPadOS companion with GitHub Actions `macos-15` CI, and Wave 5A.1 cross-platform security hardening (`KeychainStore`, SVG CSP/JS-disabled sanitization, Bridge hardening).
4. **Open-Source Contribution:** Publishing Vellum openly (once licensed under an OSI-approved license) makes clean, zero-dependency pure-Kotlin design/CAD parsers, Android/Compose tablet ergonomics (S Pen palm rejection), and architecture-specific GIS/3D tooling available for inspection, reuse, and community contributions.
5. **Long-Term Vision:** Stabilize Android (ViewModel decomposition, JPEG integration, Android CI), raise iPadOS reliability (page-anchored PencilKit, `.glb`, parity), publish on Google Play and the Apple App Store, and grow practical feedback and contributions from students and practitioners.
6. **How Claude Ultra Would Help the Developer *(development/maintenance only — NOT embedded in Vellum)*:**
   - Systematically review and decompose the monolithic `DesignViewerViewModel.kt` (~3,700 lines) into maintainable state holders without regressions.
   - Audit and harden cross-platform security (Android `network_security_config`, iPadOS parser/WebView hardening, Bridge LAN protocol).
   - Expand automated testing across Android (unit + Compose UI + instrumentation) and iPadOS (`XCTest`).
   - Debug complex binary/rendering edge cases (PDF `/OCG` stream patching, PSD compositing, EXIF/tiled JPEG decoding, COLLADA 3D geometry).
   - Improve documentation, code maintainability, and public release readiness for Google Play and the App Store.

---

## 10. Proposed Application Strategy

### Mandatory Pre-Submission Checklist
1. **Add an OSI-approved `LICENSE` file** (e.g., MIT, Apache 2.0, or GPLv3 — confirm compatibility with future freemium/Pro store plans before choosing).
2. **Add a concise, clear root `README.md`** explaining Vellum's purpose, screenshots (`docs/screenshots/`), supported formats, build/test steps, Android vs iPadOS maturity, and how to contribute.
3. **Add a GitHub repository description** (currently `null`) and relevant topics (`android`, `kotlin`, `jetpack-compose`, `architecture`, `cad`, `offline-first`, `opengl-es`, `swiftui`).
4. **Verify `Artush64/Vellum` email & GitHub OAuth** match the applicant's intended Claude account.

### Framing Recommendations
- **Lead with verifiable engineering substance, not a student-discount request:** Frame the student origin as the *source of domain authenticity* (real architectural workflows solved in code), then substantiate it with concrete technical artifacts (Wave 5A.1 PR #1, CI runs, pure-Kotlin parsers, test counts).
- **Be candid about early-stage adoption:** State plainly that `Artush64/Vellum` was only recently published (`2026-12-21`) with 0 external contributors/stars so far, and clearly separate the mature Android beta from the early-stage iPadOS companion MVP.
- **Highlight the ecosystem gap honestly:** There are very few actively maintained, offline-first, open-source tablet viewers spanning Adobe (`.ai`/`.psd`/`.indd`/`.idml`), BIM/3D (`.dae`/`.obj`/`.stl`/`.glb`), and GIS (`.geojson`/`.gpkg`) formats without cloud lock-in.

### Claims to Avoid (Strict Guardrails)
- Do **not** claim Vellum meets any Maintainer Track numerical threshold.
- Do **not** claim the repository is "open-source licensed" until an OSI-approved `LICENSE` file is actually committed to `main`.
- Do **not** invent users, downloads, stars, student testimonials, university endorsements, or partnerships.
- Do **not** count the applicant's own commits (`12`) or self-merged PR (#1) as external contributions.
- Do **not** present planned features (Wave 6–11, Play Store/App Store launch, Obsidian export) or uncommitted local JPEG Phase 2A/2B work as live on `main`.
- Do **not** claim Claude is integrated into Vellum itself (the deferred AI Project Assistant is unrelated and currently hidden).
- Do **not** describe iPadOS `Model3DViewer.swift` as custom Metal shaders (it uses SceneKit + ModelIO).

---

## 11. Recommended Evidence and Links

- **GitHub Repository:** <https://github.com/Artush64/Vellum>
- **Merged Security Hardening PR #1 (Wave 5A.1):** <https://github.com/Artush64/Vellum/pull/1>
- **Latest Passing `main` CI Run (`50903673454`):** <https://github.com/Artush64/Vellum/actions/runs/50903673454>
- **CI Workflow File:** `.github/workflows/ios-build.yml`
- **Core Project Documentation (in repo):**
  - `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md` — full feature & architecture reference
  - `VELLUM_TECHNICAL_AUDIT.md` — honest cross-platform engineering audit & risk register
  - `AGENTS.md` — coding guardrails, tech stack, and build checklist
  - `STORE_RELEASE_GUIDE.md` — Play Store / App Store release preparation
  - `companion/README_FOR_FRIENDS.md` — Vellum Bridge + Tapir setup guide
- **Representative Technical Directories (in repo):**
  - `app/src/main/java/com/designviewer/app/parser/` — pure-Kotlin format parsers
  - `app/src/main/java/com/designviewer/app/model/` — pure-Kotlin domain & math
  - `iosApp/VellumTests/` — XCTest security suite (`KeychainTransactionTests.swift`, `SvgSecurityTests.swift`)
  - `companion/vellum_bridge.py` — stdlib Python LAN bridge
  - `docs/screenshots/` — UI reference screenshots (`01`–`09`)

---

## 12. Questions for the Applicant

Only genuinely missing facts that cannot be determined from the repository or public sources:

1. **General Eligibility (Section 2.3):** Can you confirm you are **at least 18 years old** (or age of majority in Belgium) and are **not** an employee, contractor, or agent of Anthropic (or immediate family/household member)?
2. **Open-Source License Choice:** Which OSI-approved license (e.g., **MIT**, **Apache 2.0**, or **GPLv3**) do you plan to add to `Artush64/Vellum`, and does it align with your planned freemium/Pro Play Store & App Store model?
3. **Target Initial Release:** When do you realistically plan to ship the first public beta/release on Google Play (and later TestFlight / App Store)?
4. **First Users & Testing:** Who is your expected first group of users (e.g., fellow architecture studio students), and has anyone besides you already tested Vellum on a tablet or expressed interest?
5. **Other Open-Source Work:** Have you authored any public open-source contributions, PRs, or packages under another account, GitLab, or platform outside `Artush64`?
6. **Application Timing:** Do you want to apply immediately (after adding `LICENSE` + `README.md`) or wait until you have a first public release and initial student/community feedback?

---

## 13. Sources and Verification Dates

| Source | Type | Verified Date |
| :--- | :--- | :--- |
| <https://claude.com/contact-sales/claude-for-oss> | Official Anthropic program & application page | `2026-12-22` |
| <https://www.anthropic.com/claude-for-oss-terms> | Official Anthropic Terms & Conditions | `2026-12-22` |
| <https://github.com/Artush64/Vellum> | Public GitHub repository | `2026-12-22` |
| <https://github.com/Artush64/Vellum/network/dependents> | GitHub Dependency Graph (dependents) | `2026-12-22` |
| `https://api.github.com/repos/Artush64/Vellum` (+ `/contributors`, `/releases`, `/pulls`, `/issues`, `/actions/workflows`, `/actions/runs`) | GitHub REST API | `2026-12-22` |
| `https://api.github.com/users/Artush64` (+ `/repos`, `/search/issues`) | GitHub REST API | `2026-12-22` |
| `https://api.deps.dev/v3/projects/github.com%2FArtush64%2FVellum` | deps.dev API (HTTP `404` / not indexed) | `2026-12-22` |
| Local repo: `AGENTS.md`, `VELLUM_COMPLETE_PROJECT_DOCUMENTATION.md`, `VELLUM_TECHNICAL_AUDIT.md`, `STORE_RELEASE_GUIDE.md`, `DESIGNVIEWER_COMPLETE_BRIEF.md`, `ANTIGRAVITY_SESSION_HANDOVER.md`, `companion/README_FOR_FRIENDS.md`, `git log`, `git show --stat fec1592` | Repository files & Git history | `2026-12-22` |
