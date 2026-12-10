# GlassUI (`com.rishav.glassui`)

A lightweight, **100% offline** Android customization suite combining a liquid Dynamic Island overlay with Nothing OS-inspired Home Screen and Lock Screen widgets.

[![Release](https://img.shields.io/badge/release-v1.0.0-brightgreen)](https://github.com/RishavK1811/GlassUI/releases/tag/v1.0.0)
[![Platform](https://img.shields.io/badge/platform-Android-blue)](https://github.com/RishavK1811/GlassUI/releases/tag/v1.0.0)
[![Privacy](https://img.shields.io/badge/network-100%25%20Offline-orange)](https://github.com/RishavK1811/GlassUI/releases/tag/v1.0.0)
[![Signing](https://img.shields.io/badge/APK%20Signature-V3%20Signed-informational)](https://github.com/RishavK1811/GlassUI/releases/tag/v1.0.0)

---

## Download (`v1.0.0`)

1. Open the **[GlassUI v1.0.0 Release Page](https://github.com/RishavK1811/GlassUI/releases/tag/v1.0.0)**.
2. Download **`GlassUI-v1.0.0.apk`** (`2.55 MiB`) and **`GlassUI-v1.0.0.apk.sha256`**.
3. Verify file integrity before installing:

```bash
sha256sum -c GlassUI-v1.0.0.apk.sha256
```

Expected SHA-256 checksum:

```text
096aea1d2b5f9c36302da119486d4a0007eed97f242a7222bdc7ec4961323fab  GlassUI-v1.0.0.apk
```

---

## Key Features

- **Dynamic Island Overlay (`IslandOverlayService`):**
  - Smooth spring morphing and liquid-style pill transitions.
  - Real-time audio waveform rendering (22 FPS), incoming call controls, and charging/system event states.
  - Automatic physical camera-cutout awareness in landscape orientation.
- **Nothing OS Home Screen Widgets:**
  - **Nothing Clock** widget (`NothingClockWidgetProvider`) with dot-matrix styling.
  - **Nothing Battery Ring** widget (`NothingBatteryWidgetProvider`) with clean visual battery indicator.
  - **Nothing Photo Frame** widget (`NothingPhotoWidgetProvider`) supporting `Original`, `Nothing B&W`, and `Dot B&W` filters with tap cycling.
- **Nothing OS Lock Screen Strip (`LockScreenWidgetsOverlay`):**
  - Independent Lock Screen styles (`Glass`, `AMOLED`, and `Outline`).
  - Fast detachment on unlock/screen-off (`<80ms` target) with zero idle background drain when inactive.
- **Privacy & Customization Controls:**
  - App blocklist management (`PrivacyBlocklistSheet`) so sensitive apps stay excluded from notification/overlay surfacing.

---

## Security & Privacy Architecture

GlassUI is designed around **local-only execution** and **minimal attack surface**:

- **Zero Network Access:** No `INTERNET` permission, no telemetry/analytics SDKs, and `0` network bytes transferred in runtime `netstats` checks.
- **Hardened Build & Signing:** Signed with APK Signature Scheme v3, `android:allowBackup="false"`, and non-debuggable release configuration (`run-as` blocked on release builds).
- **Audited Codebase:** Checked with Gitleaks (secret scanning), Semgrep (`p/kotlin` and `p/security-audit`), `aapt2` manifest inspection, and ADB runtime/broadcast fuzz testing.

---

## Required Android Permissions

Depending on which features you enable, Android will ask for only the permissions required for local device UI behavior:

- **Display over other apps (`SYSTEM_ALERT_WINDOW`)** — required to render the Dynamic Island overlay and Lock Screen widget strip.
- **Notification Listener Access** — required only if you enable notification/media/call states inside the Dynamic Island.
- **Accessibility Service** — used strictly locally on device for lock-screen/cutout context and never transmitted externally.

---

## Project Structure

```text
app/src/main/java/com/rishav/glassui/
├── MainActivity.kt
├── core/
│   ├── glass/        # GlassPill, GlassComponents, AppleIcons
│   └── system/       # PendingIntentHelper, SystemPopupController
├── feature/
│   ├── island/       # IslandOverlayService, trackers, waveform, media & live activity UI
│   └── widgets/      # NothingClock, NothingBattery, NothingPhoto & LockScreenWidgetsOverlay
└── ui/
    ├── home/         # GlassAppScreen, WidgetsHubScreen, Settings & PrivacyBlocklistSheet
    ├── onboarding/   # OnboardingScreen
    └── theme/        # Theme.kt
```

---

## Author

**Rishav Kumar**
- GitHub: [@RishavK1811](https://github.com/RishavK1811)
- Portfolio: [rishavkumarportfolio.vercel.app](https://rishavkumarportfolio.vercel.app)
