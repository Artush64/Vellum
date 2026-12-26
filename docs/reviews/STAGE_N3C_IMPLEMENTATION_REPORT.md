# Vellum — Stage N3C Implementation Report (iPadOS Localization)

**Date:** 2026-12-22  
**Validation Branch:** `validate/n3c-phase2` (`8c7d587b35f443c0369460f95c860ae1cd499fc7`)  
**Phase 1 Base Branch:** `validate/n3c-phase1` (`73ed76ccca3510d775f8db4a2f7e240016295b1c`)  
**Main Development Branch:** `feature/jpeg-integration` (`fec1592357700ea32490ff1decf0e10c7cc66e30`) — **untouched**

---

## 1. Executive Summary & Verdict

### Verdict: **PASS (CI-Verified; ready for merge review & physical iPad QA)**

The entire iPadOS application (`iosApp/`) has been migrated to native **Apple String Catalogs** (`Localizable.xcstrings` + `InfoPlist.xcstrings`) backed by a minimal thread-safe `L10n` helper. Both Phase 1 and Phase 2 passed GitHub Actions `macos-15` CI (`xcodegen generate`, `VellumTests` on iOS Simulator, unsigned Release `Vellum-iPadOS.ipa` build & upload).

- **Phase 1 CI Run:** [51188437629](https://github.com/Artush64/Vellum/actions/runs/51188437629) (`conclusion = success`)
- **Phase 2 CI Run:** [51190312979](https://github.com/Artush64/Vellum/actions/runs/51190312979) (`conclusion = success`)

---

## 2. Files Changed on `validate/n3c-phase2` (`8c7d587`)

**From Phase 1 (`73ed76c`):**
- `iosApp/project.yml` — added `developmentLanguage: en`, `knownRegions: [en, nl]`
- `iosApp/Vellum/Resources/InfoPlist.xcstrings` — **1** key (`NSLocalNetworkUsageDescription`, EN + NL)

**Updated/Migrated in Phase 2 (`8c7d587`, `13 files changed, 870 insertions(+), 216 deletions(-)`):**
- `iosApp/Vellum/Resources/Localizable.xcstrings` — **89** EN/NL keys (`0` missing, `0` blank, pluralized `bridge.sync_folder_count`)
- `iosApp/Vellum/L10n.swift` — added `NSLock`-guarded `currentLanguage` synced from `OfflineLibraryStore`
- `iosApp/Vellum/Theme.swift` — replaced inline `language == .nl` ternaries with `L10n` delegation
- `iosApp/Vellum/Models.swift` — first-launch `L10n.detectSystemLanguage()`, `didSet` sync to `L10n.currentLanguage`, `var locale: Locale`, `CameraPreset3D.localizedTitle(_:)`
- `iosApp/Vellum/VellumApp.swift` — `.environment(\.locale, store.locale)` on `HomeView()`
- `iosApp/Vellum/HomeView.swift` — localized alerts, toolbar, card subtitle, context menu, VoiceOver label, theme picker, and explicit `.environment(\.locale, store.locale)` on `.sheet` contents
- `iosApp/Vellum/BridgeSyncSheet.swift` — localized Wi-Fi scanning, manual IP/PIN, pluralized Sync Folder count, `Import live 3D from Archicad`, Keychain fallback error
- `iosApp/Vellum/PdfAiViewer.swift` — localized VoiceOver hints/labels (`Undo`, `Previous/Next page`, `Page X of Y`, markup enable/disable hints)
- `iosApp/Vellum/Model3DViewer.swift` — localized camera presets, `Render`, `3D Shading Mode`, `Ortho`/`Persp`, projection labels, `Element N`, `Parts (N)`
- `iosApp/Vellum/DocumentInspectors.swift` — localized SVG read/security errors, `SvgSecurityError.errorDescription`, INDD preview banners/accessibility, IDML empty state
- `iosApp/Vellum/BridgeClient.swift` — localized `VellumBridge` error/status messages via `L10n`
- `iosApp/Vellum/KeychainStore.swift` — localized `KeychainError.errorDescription` via `L10n`
- `iosApp/VellumTests/LocalizationParityTests.swift` — expanded to **7** XCTest cases

---

## 3. Translation Inventory & Quality Checks

- **`Localizable.xcstrings`:** **89** keys (`en` + `nl`), **`0` missing or blank** (verified via PowerShell `ConvertFrom-Json` parity script).
- **`InfoPlist.xcstrings`:** **1** key (`NSLocalNetworkUsageDescription`, `en` + `nl`).
- **Remaining inline `store.language ==` / `language == .nl` / legacy strings (`"Desktop Bridge"`, `"Pull Live 3D"`, `"Live 3D ophalen"`):** **`0` matches** across `iosApp/Vellum/*.swift`.
- **Intentionally untranslated / preserved:**
  - Language picker endonyms (`"English"`, `"Nederlands"`).
  - Example URL placeholder (`"http://192.168.1.42:8765"`).
  - Format badges & file extensions (`.pdf`, `.ai`, `.psd`, `.indd`, `.idml`, `.svg`, `.tif`, `.obj`, `.dae`, `.stl`, `.usdz`, `INDD`, `HTTP`).
  - Product name (`Vellum`, `Vellum Bridge`).
  - Preserved internal identifiers: `com.vellumstudio.app`, `com.vellumstudio.app.secrets`, `vellum_bridge_pin`, `vellum_ios_prefs_v1["lang"]`, `VellumOffline`, `library_index.json`, UTIs, Bridge API routes.
- **`git diff --check`:** exit `0`.

---

## 4. Verification Status Matrix

| Category | Status | Evidence |
| :--- | :--- | :--- |
| **All 10 Swift files + `.xcstrings` migrated** | **Implemented** | Commit `8c7d587` on `validate/n3c-phase2` |
| **JSON syntax & 89-key EN/NL parity** | **Tested & Passed** | Local `ConvertFrom-Json` check (`missing_or_blank=0`) |
| **XcodeGen + `.xcstrings` compilation** | **Tested & Passed** | CI Run `51190312979` (`Generate Xcode project` & Release IPA build `success`) |
| **XCTest `VellumTests` (incl. 7 `LocalizationParityTests`)** | **Tested & Passed (step-level)** | CI Run `51190312979` (`Run VellumTests on iOS Simulator` → `success`); individual XCTest line output is inside the downloadable CI log zip |
| **Physical iPad runtime & VoiceOver / `NSLocalNetworkUsageDescription` prompt** | **Not Tested** | Requires physical iPad hardware (none connected) |
| **Merge into `feature/jpeg-integration` / `main`** | **Deferred** | Awaiting explicit user approval |

---

## 5. Remaining Risks & Next Steps

1. **Physical iPad runtime QA:** Verify live language switching propagates immediately across open sheets (`SettingsSheet`, `BridgeSyncSheet`), inspect Dutch/English VoiceOver readouts, and verify the iOS local-network permission prompt.
2. **Individual CI test log inspection:** Download the `macos-15` job log zip if per-test timings/names are needed for release sign-off.
3. **Repository integration (user decision):** Merge or cherry-pick `validate/n3c-phase2` when ready, and decide whether to clean up the temporary validation worktrees (`Vellum-validate-n3c-phase1`, `Vellum-validate-n3c-phase2`).
4. **Next roadmap items:** Stage **N3D** (cross-platform terminology audit) and **Phase 2C** (`SimpleImageViewerPane.kt` `highResRegion` + tile-aware loupe on Android).
