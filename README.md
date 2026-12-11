# GlassUI

**A 120Hz, privacy-first Dynamic Island overlay and OLED glass utility for Android.**

[![Version](https://img.shields.io/badge/Version-1.1.0-0A84FF?style=flat-square)](https://github.com/RishavK1811/GlassUI/releases/tag/v1.1.0)
[![Platform](https://img.shields.io/badge/Platform-Android%20(Kotlin%20%2B%20Compose)-3DDC84?style=flat-square)](https://developer.android.com/jetpack/compose)
[![Refresh Rate](https://img.shields.io/badge/Rendering-120Hz%20ProMotion%20Engine-FFFFFF?style=flat-square)](#120hz-engine--verified-battery-profile)
[![Privacy](https://img.shields.io/badge/Internet%20Permission-None%20(100%25%20Offline)-10B981?style=flat-square)](#privacy--security-architecture)

GlassUI brings an iOS-inspired Dynamic Island experience to Android punch-hole displays without background battery drain or network permissions. Built with Jetpack Compose and a hardware-accelerated `WindowManager` overlay, it pairs a Nothing OS-inspired obsidian OLED aesthetic (`#060709`) with fluid 120Hz spring physics.

---

## Key Features

### 120Hz Liquid Motion & Floating Squircle Design
- **Native 120Hz Display Pipeline:** Requests hardware 120Hz display mode in both `MainActivity` and the `WindowManager` overlay (`8ms` median frame time).
- **iOS-Grade Open & Close Choreography:** Combines tactile tap-press squish (`0.94f`), a plush `480ms` liquid spring expansion, and a smooth `540ms` deceleration close tail with GPU `graphicsLayer` content cross-fades.
- **Floating 4-Corner Squircle:** Expanded cards render as uniform `42.dp` rounded squircles with a `0.8.dp` hairline border, clean top clearance around the front camera punch-hole, and balanced `12.dp` horizontal margins.
- **OLED Bento Dashboard & Adaptive Icon:** Modular `#060709` glass cards across Home and Settings, accompanied by a frosted adaptive and monochrome launcher icon.

### Smart Context & Landscape Cutout Sync
- **Horizontal Landscape Alignment:** Keeps the Dynamic Island horizontal and cleanly positioned beside the punch-hole camera cutout in Landscape (`ROTATION_90` / `ROTATION_270`)—or centered at the top (`TOP` mode)—across Idle, Music, Calls, Volume, Charging, and Notifications.
- **Dedicated Music Player Filter:** Displays Now Playing pills exclusively for music and audio players (Spotify, YouTube Music, Apple Music, JioSaavn, Wynk, Poweramp, Musicolet, etc.) while ignoring video players, OTT streaming apps, and web browsers (YouTube, MX Player, VLC, Netflix, Chrome, etc.).
- **Zero-Latency Interactive Volume HUD:** Triggers on the very first hardware volume button press (with or without active music), featuring a touch-drag horizontal volume slider, tap-to-mute speaker toggle, and `1.4s` auto-dismiss.
- **Camera Avoidance & Full-Width Event Pills:** Configurable Expanded Card placement (**On Camera**, **Below Punch-Hole**, or **Custom Offset**) with live preview, plus full-width non-clipped Charging and Unlock animations.

---

## 120Hz Engine & Verified Battery Profile

GlassUI is engineered to sleep completely when no island event is active. Audited via Android `dumpsys gfxinfo`, `dumpsys batterystats`, and `top` on a 120Hz device:

| Benchmark Stage | Measured Result | Technical Behavior |
| :--- | :--- | :--- |
| **Idle (Screen On, 10s)** | **`0` frames rendered \| `0.0%` CPU** | Zero recomposition loops or active frame callbacks when idle |
| **Background App Scroll (10s)** | **`0` frames rendered \| `0.0%` CPU** | Strict accessibility event filtering prevents scroll-induced wakeups |
| **Active 120Hz Morph & Volume** | **`8ms` median frame time \| `0` post-settle frames** | Hits native 120Hz (`8.33ms` budget) and halts immediately after settle |
| **Screen-Off Hibernation** | **`0` active wake locks** | Releases all overlay animation work when display turns off |
| **Network Traffic** | **`0 B` sent / `0 B` received** | No `INTERNET` permission declared in `AndroidManifest.xml` |

---

## Privacy & Security Architecture

- **Zero `INTERNET` Permission:** GlassUI cannot transmit data over Wi-Fi or mobile data—zero analytics, zero crash telemetry, and zero cloud dependencies.
- **Tight Active-Only `FLAG_SECURE`:** Applies `FLAG_SECURE` dynamically only while sensitive Dynamic Island popups (notifications, incoming calls) are expanded or active, keeping the rest of your screen recordable when idle.
- **Pre-Pickup Call Auto-Dismiss & Safe Popup Control:** Automatically clears incoming call capsules once answered and manages heads-up suppression via uninstall-safe `AutomaticZenRule` APIs.

---

## Permissions Explained

| Permission / Service | Purpose |
| :--- | :--- |
| **Display Over Other Apps** (`SYSTEM_ALERT_WINDOW`) | Renders the Dynamic Island capsule around the front camera punch-hole. |
| **Notification Access** (`BIND_NOTIFICATION_LISTENER_SERVICE`) | Reads active music session metadata and incoming notification alerts locally. |
| **Accessibility Service** (`BIND_ACCESSIBILITY_SERVICE`) | Listens strictly for hardware volume key presses (`FLAG_REQUEST_FILTER_KEY_EVENTS`) to drive the instant Volume HUD—reads zero screen content. |
| **Phone State / Calls** (`READ_PHONE_STATE`, `ANSWER_PHONE_CALLS`) | Displays incoming/ongoing call capsules with quick accept/decline actions. |

---

## Installation & Setup

1. Download **`GlassUI-v1.1.0.apk`** from the [GitHub Releases](https://github.com/RishavK1811/GlassUI/releases) page and install it on your Android device (Android 10+).
2. Open **GlassUI** and grant **Overlay**, **Notification Access**, and **Accessibility** permissions from the setup cards.
3. *(Optional)* Exempt GlassUI from aggressive OEM battery killing so the overlay stays responsive:
   ```bash
   adb shell dumpsys deviceidle whitelist +com.rishav.glassui
