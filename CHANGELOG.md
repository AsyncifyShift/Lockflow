# Changelog

## 1.1.0 — Seamless Instant Lock Replacement
- Added **Three Modes**: **Fast Cover** (default, secure), **Replace Mode** (opt-in cosmetic lock with live `KeyguardManager.isDeviceSecure` check, warning confirmation, `ACTION_SECURITY_SETTINGS` deep link, and optional PBKDF2 + Android Keystore app-level PIN / `BiometricPrompt`), and **Advanced** (documented Shizuku / rooted LSPosed experimental path).
- Added persistent zero-launch `LockAccessibilityService` (`TYPE_ACCESSIBILITY_OVERLAY`) attached hidden once and shown immediately on `ACTION_SCREEN_OFF` before wake.
- Enhanced `LockScreenService` with dynamic `SCREEN_OFF`, `SCREEN_ON`, `ACTION_USER_PRESENT`, `ACTION_TIME_TICK`, and `ACTION_CONFIGURATION_CHANGED` receivers plus permission revocation safety alert notification.
- Added `LockCompositeCache` (`LruCache`, zero-flash cached splash JPEG `windowBackground`, minute composite pre-renderer) and `LockPerfMetrics` (`Choreographer` + `Trace` latency tracking targeting < 100 ms).
- Added always-visible **Emergency** dialer shortcut (`ACTION_DIAL`) on secure lock screens and updated `OnboardingScreen` and `SettingsScreen` with Platform Truth, OEM autostart guidance, and hidden latency debug screen.
- Added Robolectric tests for PBKDF2 PIN hashing, progressive lockout delays, composite caching, wake metrics, and `LockMode` serialization.

## 1.0.0 — Initial Release
- 3-layer Depth Clock with on-device ML Kit Subject Segmentation, feathered PNG caching, overlap detection, parallax tilt, and manual brush mask editor.
- Multi-page edit mode with pinch-zoom/pan wallpaper alignment, snap guides, and 9 customizable clock styles using open-licensed fonts.
- Frosted glass widgets row (Open-Meteo weather, battery, next alarm, calendar, now playing, custom text).
- Stacked NotificationListenerService cards with Room history and privacy controls.
- Adaptive MediaSession music player with Palette tinting, Album-Art mode, and full-screen player.
- Safe-mode escape toggle, Volume Up + Down long press, and 2-crash auto-disable protection.
- JSON backup/restore including depth settings and cached cutout references.
