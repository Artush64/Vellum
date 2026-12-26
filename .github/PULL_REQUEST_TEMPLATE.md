## Summary

<!-- Briefly describe what changed and why. -->

## Related Issue / Phase

<!-- e.g. Closes #12, or Phase X / K-00X -->

## Verification Checklist

- [ ] **Offline-first preserved:** no network requirement added to parsing, rendering, or core workflows
- [ ] **EN/NL string parity:** user-visible strings added to both `EnglishStrings.kt` and `DutchStrings.kt` (and parity test updated if applicable)
- [ ] **Dark & Light Studio themes:** UI uses `LocalDvColors.current` tokens (no hardcoded hex colors)
- [ ] **Safety:** zero `!!` non-null assertions in `app/src/main/java`
- [ ] **Motion & accessibility:** animations respect `LocalDvMotion.current.reduced`, touch targets are ≥ 44–48 dp, S Pen hover/palm rejection preserved
- [ ] **Tests & build:** `./gradlew testDebugUnitTest assembleDebug` passed (or note XCTest / Bridge checks)

## Test Results

<!-- Paste exact unit test count and build status. If tested on a physical tablet, note PID and crash logcat status. Do NOT attach tablet screenshots without consent. -->
