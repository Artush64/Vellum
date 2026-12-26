# Vellum — Stage N3C: iPadOS Localization Architecture Audit

**Date:** 2026-12-22  
**Repository:** `C:\Users\artus\.gemini\antigravity\scratch\Vellum`  
**Branch / HEAD:** `feature/jpeg-integration` @ `fec1592357700ea32490ff1decf0e10c7cc66e30`  
**Mode:** Audit & architecture planning only — **no source, config, build, or signing files modified.**

---

## 1. Current-State Analysis

### Repository & Build Configuration (Verified)
- **iOS target:** `iosApp/project.yml` (XcodeGen), `deploymentTarget.iOS: "16.0"`, `SWIFT_VERSION: "5.9"`, `PRODUCT_BUNDLE_IDENTIFIER: com.vellumstudio.app`, `MARKETING_VERSION: "1.0.0"`, `CURRENT_PROJECT_VERSION: "1"`.
- **CI:** `.github/workflows/ios-build.yml` runs on `macos-15` (installs XcodeGen, runs `xcodegen generate`, runs `VellumTests` on an iOS Simulator, builds an unsigned Release `Vellum-iPadOS.ipa`). Swift cannot be compiled locally on Windows.
- **Native localization resources currently present:** **None** (`0` `.xcstrings`, `0` `.lproj`, `0` `Localizable.strings`, `0` `InfoPlist.strings`).
- **Existing Android reference:** Android (`app/src/main/java/com/designviewer/app/ui/i18n/AppStrings.kt`) supports instant EN/NL runtime switching (`482` assigned properties per language block, parity-tested via `StudioHardeningAndProTest`).

### Current iPadOS Language Mechanism (Verified)
- `iosApp/Vellum/Theme.swift:3-6`: `enum VellumLanguage: String, CaseIterable, Codable { case en; case nl }`.
- `iosApp/Vellum/Theme.swift:55-98`: `struct VellumStrings` with **31** computed properties using inline `language == .nl ? "..." : "..."` ternaries.
- `iosApp/Vellum/Models.swift:114, 147, 251, 277`: `OfflineLibraryStore.language` defaults to **`.en`** (no system-language detection on first launch) and persists inside `UserDefaults` dictionary key **`vellum_ios_prefs_v1["lang"]`** *(must NOT be renamed)*.
- `iosApp/Vellum/HomeView.swift:356-359`: In-app language `Picker` in `SettingsSheet` allows manual switching between `"English"` and `"Nederlands"`, calling `store.savePrefs()` on `Done`.

---

## 2. Complete Inventory of Localization Gaps

### A. Outdated Terminology in `Theme.swift` (vs Approved Vellum Standards)

| Line | Property | Current Value | Approved Standard |
| :--- | :--- | :--- | :--- |
| `64` | `desktopBridge` | `"Desktop Bridge"` (EN & NL) | **Vellum Bridge** (`Connect to computer` / `Verbind met computer` for action buttons) |
| `69-70` | `emptySubtitle` | `"…pull a live Archicad model…"` / `"…haal live een Archicad-model op…"` | Replace `"pull"` with **import** (`Import live 3D from Archicad` / `Live 3D importeren uit Archicad`) |
| `73` | `pullLive3d` | `"Pull Live 3D"` / `"Live 3D ophalen"` | **Import live 3D from Archicad** / **Live 3D importeren uit Archicad** |
| `78-79` | `offlineSavedHint` | `"Pulled… 100% offline"` / `"Opgehaalde… 100% offline"` | **Imported… work without an internet connection** |

### B. Inline `store.language == .nl` Ternaries Outside `Theme.swift`

| File | Lines | String / Purpose |
| :--- | :--- | :--- |
| `BridgeSyncSheet.swift` | `28` | `"Zoeken op Wi-Fi…" / "Scanning Wi-Fi…"` |
| `BridgeSyncSheet.swift` | `65` | `"Handmatig IP / PIN" / "Manual IP / PIN"` |
| `DocumentInspectors.swift` | `71` | `"Kon SVG-bestand niet lezen." / "Could not read SVG file."` |
| `DocumentInspectors.swift` | `77` | SVG security/render error message |
| `DocumentInspectors.swift` | `555` | Empty INDD preview fallback guidance |
| `DocumentInspectors.swift` | `571, 575, 579` | INDD preview scope / status notes |

### C. Hardcoded English-Only Strings, Accessibility Labels & Errors

| File | Lines | Hardcoded Items |
| :--- | :--- | :--- |
| `HomeView.swift` | `207-208` | Alert title `"Import Error"`, button `"OK"` |
| `HomeView.swift` | `261` | Toolbar button `"Back"` |
| `HomeView.swift` | `326` | Card subtitle `"\(max(1, file.sizeBytes / 1024)) KB · Offline"` |
| `HomeView.swift` | `336-337` | Context menu `"Unpin"` / `"Pin"`, `"Delete"` |
| `HomeView.swift` | `340` | VoiceOver label `"\(file.fileName), \(file.format.rawValue), available offline"` |
| `HomeView.swift` | `352` | Settings picker `"Theme"` |
| `BridgeSyncSheet.swift` | `69` | SecureField placeholder `"PIN (optional)"` |
| `BridgeSyncSheet.swift` | `110` | Section header `"Sync Folder (\(files.count))"` (needs pluralization / format arg) |
| `BridgeSyncSheet.swift` | `186` | Fallback error `"Could not securely save Bridge PIN to Keychain."` |
| `PdfAiViewer.swift` | `47, 57, 77, 82, 90` | VoiceOver hints/labels: `"Disable/Enable Apple Pencil markup"`, `"Undo"`, `"Previous page"`, `"Page X of Y"`, `"Next page"` |
| `Model3DViewer.swift` | `52, 59, 64, 71, 76, 80, 198` | Camera preset labels, `"Camera view …"`, `"Render"`, `"3D Shading Mode"`, `"Ortho"`/`"Persp"`, `"Orthographic/Perspective projection"`, `"Element \(idx + 1)"` |
| `Models.swift` | `97-102` | `CameraPreset3D` raw values (`"Iso"`, `"Top"`, `"Front"`, `"Side"`) used directly as UI labels |
| `DocumentInspectors.swift` | `94, 543, 644` | `errorDescription`, `"Page \(idx + 1)"`, `"No readable XML story frames extracted."` |
| `BridgeClient.swift` | `168, 171, 178, 240, 280, 294, 312, 327` | Hardcoded English `NSError` messages (`"Invalid Bridge URL"`, `"Invalid status payload"`, `"Configured InDesign previews"`, etc.) |
| `KeychainStore.swift` | `16+` | `KeychainError.errorDescription` (hardcoded English) |
| `Info.plist` | `50` | `NSLocalNetworkUsageDescription` (English only — system permission prompt) |

---

## 3. Recommended Architecture & Justification

**Recommendation (PonyTail Rung 4 — Native Platform): Apple String Catalogs (`Localizable.xcstrings` + `InfoPlist.xcstrings`) + thin `L10n` bundle helper + existing `vellum_ios_prefs_v1["lang"]` preference.**

1. **String Catalogs (`iosApp/Vellum/Resources/Localizable.xcstrings` & `InfoPlist.xcstrings`):**
   - Single JSON file per table containing both `en` and `nl` side by side — easy to review in Git diffs, zero third-party dependencies, native Xcode 15+/16+ support, and full runtime compatibility with **`iOS 16.0`**.
   - Native pluralization (`variations.plural`) for strings like `Sync Folder (%lld)` / `Element %lld` / `Page %lld of %lld`.
   - Localizes `NSLocalNetworkUsageDescription` in `InfoPlist.xcstrings` (impossible with a Swift struct).
2. **First-launch system language detection:**
   - When `vellum_ios_prefs_v1["lang"]` is absent, read `Locale.preferredLanguages.first?.lowercased().hasPrefix("nl") == true ? .nl : .en`.
   - Once the user selects a language in Settings, keep storing it in the existing **`vellum_ios_prefs_v1["lang"]`** key (zero migration needed, preserves all existing user settings).
3. **Instant runtime switching (without app restart):**
   - Expose `var locale: Locale { Locale(identifier: language.rawValue) }` on `OfflineLibraryStore`.
   - Apply `.environment(\.locale, store.locale)` on `HomeView()` (and explicitly on `.sheet` root content for iOS 16 reliability).
   - Add one ~25-line `enum L10n` helper that resolves `Bundle.main.path(forResource: lang.rawValue, ofType: "lproj")` and falls back to `Bundle.main`, providing `L10n.string(_ key: String, language: VellumLanguage, _ args: CVarArg...) -> String` for non-View code (`BridgeClient`, `KeychainStore`, `LocalizedError`, VoiceOver format strings, and unit tests).

---

## 4. Comparison of Native Localization Approaches

| Criterion | `.xcstrings` (Recommended) | `.lproj/*.strings` + `.stringsdict` | Expand Swift `VellumStrings` Struct |
| :--- | :--- | :--- | :--- |
| **iOS 16.0 runtime support** | Yes (compiled to `.strings`/`.stringsdict` at build time) | Yes | Yes |
| **Dependencies** | None (native Xcode) | None | None |
| **Pluralization & format args** | Built-in (`variations.plural`) | Requires separate `.stringsdict` XML | Manual Swift logic |
| **`Info.plist` permission prompts** | Yes (`InfoPlist.xcstrings`) | Yes (`InfoPlist.strings`) | **No** |
| **Diff readability & parity** | High (single file, EN & NL together) | Medium (4+ separate files) | High, but mixes copy into code |
| **XcodeGen compatibility** | Needs CI verification (`macos-15` Xcode 15+/16+) | Universal on all XcodeGen versions | N/A |
| **Fallback path** | Clean fallback to `.lproj/*.strings` if XcodeGen version quirk occurs | — | Not recommended |

---

## 5. Migration Plan (Phased, Minimal Diffs)

- **Phase 1 — Foundation (`project.yml` + Catalogs + `L10n`):**
  1. Add `knownRegions: [en, nl]` and `developmentLanguage: en` to `iosApp/project.yml`.
  2. Create `iosApp/Vellum/Resources/Localizable.xcstrings` and `InfoPlist.xcstrings` with canonical Vellum terminology (`Vellum Bridge`, `Connect to computer`, `Import live 3D from Archicad`, `Works without an internet connection`).
  3. Add `iosApp/Vellum/L10n.swift` (~25 lines).
  4. Update `OfflineLibraryStore` (`Models.swift`) with first-launch `Locale.preferredLanguages` default + `var locale: Locale`, and attach `.environment(\.locale, store.locale)` in `VellumApp.swift`.
- **Phase 2 — Migrate Views & Errors:**
  1. Migrate `Theme.swift` (`VellumStrings` becomes thin `L10n` wrapper or is replaced cleanly).
  2. Migrate `HomeView.swift`, `BridgeSyncSheet.swift`, `PdfAiViewer.swift`, `Model3DViewer.swift` (and `CameraPreset3D` display titles), `DocumentInspectors.swift`, `BridgeClient.swift`, and `KeychainStore.swift`.
- **Phase 3 — Tests & CI Verification:**
  1. Add `iosApp/VellumTests/LocalizationParityTests.swift`.
  2. Push to trigger `.github/workflows/ios-build.yml` (`macos-15`): verify `xcodegen generate`, `VellumTests`, and unsigned Release IPA build.

---

## 6. Required Code & Resource Changes (For Future Implementation Stage)

**New files:**
- `iosApp/Vellum/Resources/Localizable.xcstrings`
- `iosApp/Vellum/Resources/InfoPlist.xcstrings`
- `iosApp/Vellum/L10n.swift`
- `iosApp/VellumTests/LocalizationParityTests.swift`

**Files to modify:**
- `iosApp/project.yml` (add `knownRegions` / `developmentLanguage`)
- `iosApp/Vellum/VellumApp.swift` (propagate `.environment(\.locale, store.locale)`)
- `iosApp/Vellum/Models.swift` (system-language default + `locale` + `CameraPreset3D` display key)
- `iosApp/Vellum/Theme.swift` (remove hardcoded ternaries / align terminology)
- `iosApp/Vellum/HomeView.swift`, `BridgeSyncSheet.swift`, `PdfAiViewer.swift`, `Model3DViewer.swift`, `DocumentInspectors.swift`, `BridgeClient.swift`, `KeychainStore.swift`

**Preserved untouched (do NOT rename):**
- `PRODUCT_BUNDLE_IDENTIFIER`: `com.vellumstudio.app`
- Keychain service: `com.vellumstudio.app.secrets`
- UserDefaults key: `vellum_ios_prefs_v1` (and nested `"lang"` key)
- Offline library dir / index: `VellumOffline`, `library_index.json`
- Document UTIs & Vellum Bridge LAN protocol routes

---

## 7. Testing Strategy

- **Automated CI (`iosApp/VellumTests/LocalizationParityTests.swift`):**
  - Assert every key in `Localizable.xcstrings` has non-blank `en` and `nl` values (or use compiled `.lproj` bundle lookup via `L10n.string`).
  - Assert format specifier counts/types (`%@`, `%lld`) match between `en` and `nl`.
  - Assert `L10n.string(forKey:language:)` switches cleanly between `.en` and `.nl` at runtime.
  - Assert `OfflineLibraryStore` respects persisted `vellum_ios_prefs_v1["lang"]` override and falls back cleanly to system language when absent.
- **SwiftUI Previews:** Render key views under `.environment(\.locale, Locale(identifier: "nl"))` and `"en"`.
- **Manual / Simulator QA:** Verify live language switching propagates into `.sheet` modals (`SettingsSheet`, `BridgeSyncSheet`), check `NSLocalNetworkUsageDescription` prompt in Dutch and English, and confirm VoiceOver reads localized labels.

---

## 8. Risks & Compatibility Considerations

1. **No local Swift compiler on Windows:** Implementation must be validated through GitHub Actions `macos-15` CI (`.github/workflows/ios-build.yml`).
2. **XcodeGen + `.xcstrings` inclusion:** Verify `xcodegen generate` includes `.xcstrings` files in `PBXResourcesBuildPhase`. If the runner's XcodeGen version has any quirk, fall back directly to `en.lproj/Localizable.strings` + `nl.lproj/Localizable.strings` + `Localizable.stringsdict` (same `L10n` API).
3. **iOS 16 `.sheet` locale propagation:** SwiftUI `.sheet` presentations on iOS 16 can occasionally miss parent environment overrides; attach `.environment(\.locale, store.locale)` inside sheet roots as a safeguard.
4. **Dynamic error strings:** `BridgeClient` and `KeychainStore` run outside SwiftUI `View` context and must use `L10n.string(...)` explicitly (passing `store.language` or defaulting to preferred app language).

---

## 9. Facts vs Recommendations vs Untested Assumptions

- **Verified Facts:**
  - `iosApp/` has zero `.xcstrings` / `.lproj` files; all copy lives in `Theme.swift` (31 keys) plus scattered inline ternaries and hardcoded English strings listed in Section 2.
  - `iosApp/project.yml` targets `iOS 16.0` / `Swift 5.9` with `com.vellumstudio.app` and builds via XcodeGen on `macos-15` CI.
  - Language preference is already persisted in `vellum_ios_prefs_v1["lang"]` and defaults to `.en`.
- **Recommendations:**
  - Use `Localizable.xcstrings` + `InfoPlist.xcstrings` + ~25-line `L10n` helper + first-launch `Locale.preferredLanguages` detection + `LocalizationParityTests.swift`.
  - Align iPadOS terminology with Android/docs (`Vellum Bridge`, `Connect to computer`, `Import live 3D from Archicad`, `Works without an internet connection`) during migration.
- **Untested Assumptions (verify on `macos-15` CI / physical iPad):**
  - Exact XcodeGen version on `macos-15` includes `.xcstrings` cleanly in `PBXResourcesBuildPhase`.
  - `.environment(\.locale, ...)` updates all iOS 16 sheets immediately without dismissal/reopen.
  - Physical iPad runtime rendering, VoiceOver, and `NSLocalNetworkUsageDescription` prompt display.
