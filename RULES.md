# Project Rules: GlassUI (Personal Privacy-First Android App)

## 1. Strict Security Rules (NEVER violate)
- NEVER add `android.permission.INTERNET` or `ACCESS_NETWORK_STATE` to AndroidManifest.xml. The app must remain 100% offline.
- Set `android:exported="false"` on every Service, BroadcastReceiver, and Activity unless Android explicitly requires it (e.g., MainActivity launcher or system-bound services).
- NEVER log, store, or cache notification content, OTPs, titles, or media text to Logcat, SharedPreferences, files, or databases. Keep them in RAM only and clear immediately on dismiss.
- NEVER use WebView, dynamic code loading, reflection hacks, or unverified third-party libraries.
- Use ONLY official Google AndroidX and Jetpack Compose libraries.

## 2. Minimal & Optimized Code Rules
- Write the shortest, cleanest, idiomatic Kotlin + Jetpack Compose code that solves the task.
- NO over-engineering: no Hilt/Dagger, no Clean Architecture boilerplate (no unnecessary UseCase/Mapper/Repository layers), no unused abstractions.
- Single-module project (`:app`) organized cleanly by feature folders (`core/glass`, `ui/onboarding`, `feature/island`, `feature/launcher`, `feature/edge`, `feature/quickpanel`).
- Optimize for low RAM and smooth 60/120fps: avoid unnecessary recompositions (`remember`, `derivedStateOf`, immutable state data classes), zero polling loops, zero background wake locks.
- Target `compileSdk = 35`, `targetSdk = 35`, `minSdk = 31` (Android 12 to Android 15), JDK 17.
