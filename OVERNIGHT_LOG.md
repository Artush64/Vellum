# Overnight app-quality log

This rolling log records verified changes and checks for the autonomous DesignViewer quality pass. Code and documentation changes stay inside this project. The user explicitly overrode the earlier `AGENTS.md` screenshot restriction and authorized tablet screenshots for this review; captures are kept in the local temp directory, not committed.

## 2026-12-19 — Review-pack import limits

- **Issue:** Import expanded every ZIP entry into memory without a compressed-size, per-entry, total-expanded-size, or entry-count limit. URI imports also read the entire source stream without a bound, allowing malformed or highly compressed packages to exhaust memory.
- **Change:** Added a 16 MiB compressed-input limit, 8 MiB per-entry limit, 32 MiB total expanded-data limit, and 512-entry limit. URI reads now stop at the compressed-input cap. Duplicate file entries are rejected. Limit failures return a safe error before any stores are modified.
- **Regression coverage:** Added an oversized ZIP-entry test that asserts a safe size-limit failure and an unchanged workspace store.
- **Verification:** Confirmed the new test failed before the production change with the expected missing size-limit behavior; after the change, `./gradlew.bat testDebugUnitTest --tests com.designviewer.app.DocumentIdentityAndPersistenceTest --no-daemon` passed (BUILD SUCCESSFUL). The pre-change baseline `testDebugUnitTest` also completed successfully (BUILD SUCCESSFUL; tasks were up-to-date).
## 2026-12-19 — Distinguish Recent from All Files

- **Issue:** On the connected Galaxy Tab S10+, `All files` and `Recent` showed the same eight documents in the same grid.
- **Change:** `Recent` now selects the six most recently opened entries, independent of the chosen sort order. Format counts and filters use that same six-item subset. `All files` continues to show the full retained list.
- **Regression coverage:** Added a test with seven files and a non-recency sort; it asserts that only the six latest remain and are sorted by the selected sort option.
- **Verification:** Confirmed the new test failed against the original behavior, then `./gradlew.bat testDebugUnitTest --tests com.designviewer.app.HomeGalleryTest --no-daemon` passed (BUILD SUCCESSFUL).
- **Live evidence:** Captured and inspected the tablet's `All files` and `Recent` screens before the change; the displayed contents were identical. Captures are in the local temp directory only and are not committed. Reinstall and recapture after the debug build to verify the fix visually.

## UI inspiration checked

- Concepts — https://concepts.app/en/: keep the artwork/canvas as the primary surface, with controls secondary and unobtrusive.
- Shapr3D — https://www.shapr3d.com/: favor focused, direct interaction and a clean model workspace over dashboard-like chrome.
- Morpholio Trace — https://www.morpholioapps.com/trace/: prioritize full-screen drawing and PDF markup, with tools readily available but not covering the work.

These are references for interaction/layout principles, not a request to copy their visual identity.

- **Remaining:** Run the full suite after all changes, build/install/launch the debug APK on the connected tablet if still available, and inspect logcat for crashes. Continue the file-format and feature audit; use screenshots only as needed for visual verification.
