# N3C Phase 2 — Consolidated Review & Targeted Corrections

**Validation Branch:** `validate/n3c-phase2`  
**Base (Phase 1):** `73ed76ccca3510d775f8db4a2f7e240016295b1c`  
**Head (Phase 2 commit):** `8c7d587b35f443c0369460f95c860ae1cd499fc7`  
**Independent Reviews Consolidated:**
- FCC Review: `docs/reviews/N3C_PHASE2_FCC_REVIEW.md` (main repo) — Verdict: `PASS WITH CONDITIONS`
- Copilot Review: `docs/reviews/N3C_PHASE2_COPILOT_REVIEW.md` — Verdict: `READY TO MERGE` / `APPROVED FOR MERGE`

**Consolidated Verdict:** **PASS WITH CONDITIONS** (minimal, justified corrections applied uncommitted on `validate/n3c-phase2`; awaiting commit/push to trigger a fresh `macos-15` CI run and physical iPad QA before a separate merge decision).

---

## 1. Repository & Worktree State

- **Isolated validation worktree:** `C:\Users\artus\.gemini\antigravity\scratch\Vellum-validate-n3c-phase2` (`validate/n3c-phase2` @ `8c7d587b35f443c0369460f95c860ae1cd499fc7`).
- **Original development worktree:** `C:\Users\artus\.gemini\antigravity\scratch\Vellum` (`feature/jpeg-integration` @ `fec1592357700ea32490ff1decf0e10c7cc66e30`) — **untouched**.
- **Scope of edits in `validate/n3c-phase2` (uncommitted):**
  - `iosApp/Vellum/Resources/Localizable.xcstrings` (`89` → `92` keys; EN + NL)
  - `iosApp/Vellum/BridgeClient.swift`
  - `iosApp/Vellum/DocumentInspectors.swift`
  - `iosApp/VellumTests/LocalizationParityTests.swift`
  - `docs/reviews/N3C_PHASE2_CONSOLIDATED_REVIEW.md` *(this report)*
- **Preserved unchanged:** `Info.plist`, `project.yml`, `KeychainStore.swift`, `L10n.swift`, `InfoPlist.xcstrings`, bundle ID, Keychain service/account (`com.vellumstudio.app.secrets` / `vellum_bridge_pin`), `UserDefaults` key (`vellum_ios_prefs_v1["lang"]`), UTIs, Bridge routes, Android code, and Bridge server code.

---

## 2. String Inventory Reconciliation (`82` vs `89` → `92`)

Both FCC and Copilot reported **"82 keys"** in `Localizable.xcstrings`. Direct JSON parsing of `iosApp/Vellum/Resources/Localizable.xcstrings` at commit `8c7d587b35f443c0369460f95c860ae1cd499fc7` disproved that figure:

- **Actual count at `8c7d587`:** **89 keys** in `Localizable.xcstrings` + **1 key** in `InfoPlist.xcstrings` (`NSLocalNetworkUsageDescription`) = **90 catalog keys**.
- **Why both reviews differed:** FCC's own category table summed to **80** (`13+21+8+5+5+6+3+6+13`), and Copilot's summed to **81** (`13+21+8+5+5+6+4+6+13`), yet both wrote `82`. Both miscounted and misgrouped keys instead of parsing the JSON catalog.
- **After targeted corrections in this review:** **92 keys** in `Localizable.xcstrings` + **1 key** in `InfoPlist.xcstrings` = **93 catalog keys**.

| Prefix | Count at `8c7d587` | Added Here | Count After Corrections |
|--------|-------------------:|-----------:|------------------------:|
| `a11y.*` | 11 | 0 | 11 |
| `action.*` | 1 | 0 | 1 |
| `app.*` | 1 | 0 | 1 |
| `bridge.*` | 20 | +1 (`bridge.error.http_status_detail`) | 21 |
| `common.*` | 8 | 0 | 8 |
| `file.*` | 1 | 0 | 1 |
| `home.*` | 7 | 0 | 7 |
| `idml.*` | 1 | 0 | 1 |
| `indd.*` | 4 | 0 | 4 |
| `keychain.*` | 6 | 0 | 6 |
| `nav.*` | 1 | 0 | 1 |
| `settings.*` | 4 | 0 | 4 |
| `svg.*` | 6 | +2 (`svg.error.invalid_utf8_cdata`, `svg.error.parse_failed`) | 8 |
| `viewer.*` | 18 | 0 | 18 |
| **Total (`Localizable.xcstrings`)** | **89** | **+3** | **92** |
| `InfoPlist.xcstrings` | 1 | 0 | 1 |
| **Grand total** | **90** | **+3** | **93** |

---

## 3. Finding-by-Finding Classification

| # | Location | Finding | Classification | Impact | Action Taken |
|---|----------|---------|----------------|--------|--------------|
| 1 | `BridgeClient.swift:291–295` | `configureIndesignPreviews()` returned raw server `obj?["message"]` (English) on HTTP 2xx instead of the localized confirmation key. | **Confirmed bug** | Dutch users saw an English server confirmation message even though `bridge.info.indd_configured` already exists. | **Fixed:** Always return `L10n.string("bridge.info.indd_configured")` on 2xx success. |
| 2 | `BridgeClient.swift:325–329` | Non-2xx HTTP errors passed raw server `error` / `message` straight to the UI with no localized framing. | **Valid improvement** | Unframed English/technical server messages lacked localized context in NL/EN. | **Fixed:** Added `BridgeClient.formatHttpError(statusCode:serverMessage:)`. Non-empty trimmed server text is wrapped in `bridge.error.http_status_detail` (`Vellum Bridge error (HTTP %1$lld): %2$@` / `Vellum Bridge-fout (HTTP %1$lld): %2$@`), preserving diagnostics; blank/nil falls back to `bridge.error.http_status`. |
| 3 | `DocumentInspectors.swift:160, 359` | Hardcoded English fallback strings `"parse failed"` and `"Invalid UTF-8 in CDATA"` inside `SvgSecurity` / `SvgAllowlistParser`. | **Confirmed bug** | Fallback SVG error details remained English when `L10n.currentLanguage == .nl`. | **Fixed:** Replaced with `L10n.string("svg.error.parse_failed")` and `L10n.string("svg.error.invalid_utf8_cdata")`. |
| 4 | `BridgeClient.swift:92` | UDP discovery fallback `"Desktop"` when `machine` is missing/empty. | **Optional future enhancement** | Negligible; `"Desktop"` is identical/natural in both EN and NL. | **No change.** |
| 5 | `HomeView.swift:187,191`, `Model3DViewer.swift:246`, `BridgeSyncSheet.swift:195,211,221,232` | System-generated `error.localizedDescription` (`URLError`, file I/O, SceneKit) displayed in alerts/error banners. | **Optional future enhancement (intentional OS diagnostics)** | Preserves actionable OS/system diagnostics localized by iOS itself when available. | **No change.** |
| 6 | `KeychainStore.swift:81–86` (FCC `COND-001`, Copilot Optional #1) | Missing optional `accessGroup` parameter on `KeychainStore`. | **Optional future enhancement (YAGNI)** | Zero current impact — the app has no App Group or app extension sharing the Bridge PIN. | **Skipped** per PonyTail Rung 1 (YAGNI). Revisit only if an App Group/extension is introduced. |
| 7 | `L10n.swift:8` (FCC `COND-002`) | Claimed eager init of `storedLanguage = detectSystemLanguage()` reads `Bundle.main.preferredLocalizations` too early. | **False positive** | Swift `static var` is already lazily initialized once in a thread-safe manner, and `detectSystemLanguage()` reads `Locale.preferredLanguages` (not `Bundle.main.preferredLocalizations`). | **No change.** |
| 8 | `Info.plist:49–50` (FCC `OBS-001`, Copilot Optional #2) | Suggested deleting hardcoded `NSLocalNetworkUsageDescription` from `Info.plist` because `InfoPlist.xcstrings` exists. | **False positive / regression risk** | Apple requires the base `Info.plist` key as the fallback/declaration; removing it risks losing the usage description in tooling or edge-case builds. | **Rejected (kept `Info.plist` entry intact).** |
| 9 | `LocalizationParityTests.swift` (Copilot/audit suggestions) | Formatting & error-path assertions did not cover `bridge.error.http_status_detail`, `a11y.file_card_offline`, `viewer.parts_count`, `indd.preview_banner`, `BridgeClient.formatHttpError`, or `SvgSecurityError.malformedXml` fallback. | **Valid improvement** | Leaving new error helpers and multi-arg formatters untested risks silent placeholder regressions. | **Fixed:** Added targeted EN+NL assertions in `testPluralizedAndFormattedStrings()` and `testLocalizedErrorsFollowActiveLanguage()`, and added the 3 new keys to `allRequiredKeys` (92 total). |

---

## 4. Verification & CI Evidence Separation

- **Original CI run (`8c7d587b35f443c0369460f95c860ae1cd499fc7`, BEFORE today's edits):**
  - GitHub Actions `macos-15` Run `51190312979` — `conclusion = success` (`xcodegen generate`, `Run VellumTests on iOS Simulator`, unsigned Release IPA build).
  - Does **not** cover the uncommitted corrections applied in this review.
- **Local Windows verification (executed on uncommitted edits):**
  - `Localizable.xcstrings` valid JSON parse: **92 keys**, **0** missing/blank EN or NL values.
  - `InfoPlist.xcstrings` valid JSON parse: **1 key** (`NSLocalNetworkUsageDescription`).
  - `allRequiredKeys` in `LocalizationParityTests.swift` exact 1:1 parity with `Localizable.xcstrings`: **92/92** (`0` missing, `0` extra).
  - Format-specifier parity verified across EN and NL for all formatted keys.
  - `git diff --check`: exit `0`.
  - Original `feature/jpeg-integration` worktree verified untouched (`56` status entries, `HEAD` `fec1592357700ea32490ff1decf0e10c7cc66e30`).
- **Not yet executed:**
  - `swift` / `xcodebuild test` on the **new** uncommitted edits (Windows host has no macOS/Xcode toolchain; committing/pushing to trigger `macos-15` CI is prohibited in this task).
  - Physical iPad QA (live language switching, sheets/alerts, VoiceOver, EN/NL local-network permission prompt, cold-restart persistence, iOS 16 hardware).

---

## 5. Remaining Limitations & Next Steps

1. **Commit & push** the targeted corrections to `validate/n3c-phase2` (only when authorized by the user) to trigger a fresh `macos-15` CI run covering the 3 new keys and `BridgeClient.formatHttpError` / `SvgSecurity` tests.
2. **Physical iPad QA** remains required before calling N3C fully validated on hardware.
3. **Separate merge decision** for `validate/n3c-phase2` after the fresh CI run passes.
4. **Deferred:** Stage N3D cross-platform terminology audit (do not start in this task).

## 6. Final Verdict

**PASS WITH CONDITIONS** — Ready for a fresh `macos-15` CI verification run on `validate/n3c-phase2` once committed/pushed, followed by a separate merge decision.

---

## Addendum — Bridge Error Localization (Post-`6e6df3c`)

- **Branch / base HEAD:** `validate/n3c-phase2` @ `6e6df3c8ffe4e38add7f664c8ca94b4f4eabaca7` (changes uncommitted; not pushed or merged).
- **Previous CI run:** GitHub Actions `macos-15` Run [51201130717](https://github.com/Artush64/Vellum/actions/runs/51201130717) (`6e6df3c8`, `conclusion = success`) — does **not** cover the addendum edits below.
- **Problem addressed:** Known Vellum Bridge errors (such as `Invalid pairing PIN` / `Invalid PIN` and `Too many failed PIN attempts`) displayed English server text inside localized HTTP framing when Dutch was selected.
- **Exact changes:**
  1. `companion/vellum_bridge.py`: Kept existing `"ok": False` and `"error"` fields unchanged and added backwards-compatible `"errorCode"` identifiers on 6 known auth/validation error responses (`invalid_pin`, `too_many_pin_attempts`, `invalid_filename`, `file_not_found`, `unknown_endpoint`, `cross_origin_blocked`).
  2. `iosApp/Vellum/Resources/Localizable.xcstrings`: Added 6 EN/NL keys (`92` → **`98`** keys; `InfoPlist.xcstrings` remains `1` key, total `99`):
     - `bridge.error.cross_origin_blocked`
     - `bridge.error.file_not_found`
     - `bridge.error.invalid_filename`
     - `bridge.error.invalid_pin`
     - `bridge.error.too_many_pin_attempts`
     - `bridge.error.unknown_endpoint`
  3. `iosApp/Vellum/BridgeClient.swift`: Updated `formatHttpError(statusCode:errorCode:serverMessage:)` to map known `errorCode` values first, fall back to HTTP `401`/`429` for older Bridge servers without `errorCode`, and preserve trimmed server diagnostic text inside localized `bridge.error.http_status_detail` framing for unexpected/future errors (or `HTTP %lld` when blank/nil). Passed `errObj?["errorCode"] as? String` from `request(...)`.
  4. `iosApp/VellumTests/LocalizationParityTests.swift`: Added all 6 keys to `allRequiredKeys` (`98` total) and added `testBridgeKnownAndUnknownHttpErrorLocalization()` asserting full EN/NL strings for `invalid_pin`, `401` fallback, `too_many_pin_attempts`, `429` fallback, `file_not_found`, `invalid_filename`, unknown `errorCode`, unknown `500` detail, blank/nil `502`/`503`, and language switching.
- **Verification status:**
  - *Verified locally (Windows):* `Localizable.xcstrings` JSON parse (`98` keys, `0` missing/blank EN/NL, `0` format-specifier mismatches), `allRequiredKeys` exact 1:1 parity (`98/98`), `InfoPlist.xcstrings` (`1` key), `python -m py_compile companion/vellum_bridge.py` (if Python available), and `git diff --check`.
  - *Not yet executed:* `xcodebuild test` / `VellumTests` on `macos-15` for these new uncommitted edits (no macOS/Xcode on this host; commit/push prohibited in this task).
  - *Untested:* Physical iPad QA against a live Vellum Bridge server.
