# Vellum — Release, Clean-Reinstall & Store Guide

This workspace now contains **both** the signed Android App/Play Store deliverables and the native iPadOS/iOS app (`iosApp/`), sharing the unified Vellum studio icon and Vellum Bridge wireless live-streaming companion (`companion/vellum_bridge.py`).

---

## 1. Clean Uninstall & Fresh Reinstall Test (Galaxy Tab S10+)

To test Vellum cleanly as an ordinary end user on your Android tablet:

1. **Uninstall** the existing Vellum app from your Samsung Galaxy Tab S10+ (`Settings → Apps → Vellum → Uninstall` or long-press the app icon → *Uninstall*).
2. Open the **My Files** app → **Downloads**.
3. Tap **`Vellum-v1.0.0-release.apk`** (already pushed to `/sdcard/Download/Vellum-v1.0.0-release.apk`) and allow installing from My Files if prompted.
4. Launch **Vellum**, verify the new studio **V** app icon and sidebar brand mark, grant local file access when opening a design, and test:
   - Offline file opening (`.ai`, `.pdf`, `.psd`, `.indd`, `.idml`, `.svg`, `.tif`, `.dae`, `.obj`, `.glb`, `.stl`).
   - **Desktop Sync** → Wi-Fi auto-discovery → **Pull Live 3D** from Archicad (saved locally offline afterward).
   - **3D Camera Controls** (`Iso`, `Top`, `Front`, `Side`, `Shaded`, `Clay`, `Wire`, `Grid`, `ViewCube`).

---

## 2. Google Play Store Release Deliverables

Generated in `release_dist/`:

| Artifact | Purpose |
| :--- | :--- |
| `release_dist/Vellum-v1.0.0-playstore.aab` | Signed, R8-minified & resource-shrunk Android App Bundle ready to upload directly to **Google Play Console** |
| `release_dist/Vellum-v1.0.0-release.apk` | Signed standalone Release APK for direct tablet distribution & testing |
| `release_dist/play_store_icon_512.png` | 512×512 PNG store listing icon |

**Signing Key:** `keystore/vellum-release.jks` (excluded from Git via `.gitignore`). Keep a safe backup of this `.jks` file and `keystore.properties`—Google Play requires the same upload key for future updates.

---

## 3. Native iPadOS / iOS App (`iosApp/`) & iPad Testing (From Windows)

Because iOS `.ipa` binaries must be compiled with Apple's Xcode toolchain (macOS only), this repository includes a ready-to-run **GitHub Actions `macos-15` workflow** (`.github/workflows/ios-build.yml`) plus the complete native SwiftUI + Metal + PDFKit + PencilKit project (`iosApp/`):

> **Verified CI Build Status (`Artush64/Vellum`):**
> - **Workflow:** `Build Vellum iPadOS` — GitHub Actions run **`50714555550`** (**SUCCESS**)
> - **Commit:** `e8ef92f3ce500a116fc75177ecbbe463ea2f7a56`
> - **Artifact:** `Vellum-iPadOS-IPA` (~`2.56 MB`, expires `21 March 2027`)
> - **Resolution:** The previous Xcode simulator runtime mismatch during `CompileAssetCatalog` was resolved by using the `macos-15` runner's preinstalled Xcode and logging its active SDK/runtime versions.
> - **Verified vs Pending:** XcodeGen project generation, Release compilation, and unsigned IPA packaging/upload are **verified**. Code signing, device installation (Sideloadly/AltStore/TestFlight), and real-device iPad functionality are **not yet verified**.

### A. Build & Install on Your iPad Without Owning a Mac
1. Push this repository to a **GitHub** repo (private or public).
2. On GitHub, open the **Actions** tab → select **Build Vellum iPadOS** → click **Run workflow**.
3. Within ~4 minutes, download the **`Vellum-iPadOS-IPA`** zip artifact containing `Vellum-iPadOS.ipa` (plus the 1024×1024 `AppIcon-1024.png` bundled inside).
4. On Windows, install **Sideloadly** or **AltStore Classic** (`altstore.io`), connect your iPad via USB with your free Apple ID, and drop **`Vellum-iPadOS.ipa`** to sideload cleanly onto your iPad.
5. Just like Android, you can **delete Vellum on your iPad and re-install** `Vellum-iPadOS.ipa` anytime to verify first-launch onboarding, offline storage, VoiceOver accessibility, Apple PencilKit markup, Metal 3D orbit/presets, and Vellum Bridge Wi-Fi auto-discovery.

### B. Publishing to TestFlight / Apple App Store
1. Enroll in the **Apple Developer Program** ($99/year).
2. Add your Apple Team ID (`DEVELOPMENT_TEAM`) in `iosApp/project.yml` (or sign via Xcode / Xcode Cloud / Codemagic using your App Store Connect distribution certificate & provisioning profile).
3. Archive and upload `Vellum` to **App Store Connect → TestFlight / App Store**.
