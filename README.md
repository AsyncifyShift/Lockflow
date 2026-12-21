# LockFlow

An open-source, single-purpose Android lock screen focused on refined frosted glass aesthetics, multi-layer **Depth Clock** typography, adaptive music controls, and safety-first unlock flows.

> LockFlow's layout is inspired by modern editorial lock screen ergonomics while using exclusively open-licensed fonts (Inter, Outfit, Plus Jakarta Sans, Playfair Display, Oswald, Space Grotesk, Instrument Serif), Material Symbols Rounded, and original assets.

## Features

- **Depth Clock (3-Layer Stack):** Wallpaper → Clock/Date/Widgets → Transparent Subject Cutout PNG aligned with identical Matrix transforms. Cutouts run once on-device via ML Kit Subject Segmentation (with a sky-contrast silhouette fallback) and are cached to `filesDir/cutouts/` keyed by SHA-256 hash.
- **Manual Mask Brush Editor:** Refine cutouts directly on device with Add/Erase brush modes, adjustable brush size, live cyan mask preview, and undo stack.
- **Multi-Page Edit Mode:** Long-press the lock screen to edit. Swipe horizontally between saved lock screen pages, pinch-zoom and pan wallpapers, drag clocks with center/thirds snap guides, and tap Customize to tune every detail. Cancel discards; Done saves to DataStore.
- **Customizable Clocks:** 9 styles (Bold Sans, Rounded, Thin, Serif Display, Condensed, Outlined, Gradient, Blocky Vertical, Editorial Serif), Single/Stacked/Vertical layouts, weight/size/spacing/opacity sliders, Solid/Gradient/Auto-Palette coloring, Blend Modes, and Shadow/Glow/Outline effects.
- **Wallpaper Filters:** Natural, Black & White, Duotone, Blur (RenderEffect on Android 12+ with fallback), and Dim — picked with the zero-permission Android Photo Picker.
- **Widgets Row:** Live Open-Meteo weather (no API key required), battery status, next alarm, next calendar event, now playing chip, and custom text.
- **Stacked Notifications:** Powered by `NotificationListenerService` with Room history, grouping by app, "N Notifications" pill, swipe-to-dismiss, privacy controls, and long-press actions.
- **Adaptive Music Player:** Detects active `MediaSession`s, extracts album colors via Palette, includes compact card + Album-Art Hero mode (automatically pauses Depth Clock while active) + full-screen blurred player with scrubber, volume, and output switcher.
- **Safety First:** Real hardware unlock via `KeyguardManager.requestDismissKeyguard`, instant Safe Mode toggle, **Volume Up + Volume Down** long-press escape, and automatic disable after 2 consecutive crashes.

## Hard Platform Limits

Android does not allow third-party apps to replace or read the real system keyguard:

1. **Overlay Activity:** LockFlow renders over the keyguard using `setShowWhenLocked(true)` and `setTurnScreenOn(true)`.
2. **Real Security Intact:** Swiping up calls `KeyguardManager.requestDismissKeyguard` so your actual system PIN, pattern, or biometric prompt handles unlocking. LockFlow never reads or requests credentials.
3. **Background Launch (Android 10–15):** A foreground service (`specialUse`) listens dynamically for `SCREEN_OFF` and `SCREEN_ON`, uses `SYSTEM_ALERT_WINDOW` when granted to launch cleanly, and falls back to a `USE_FULL_SCREEN_INTENT` notification.
4. **OEM Battery Killers:** Aggressive vendors (Xiaomi, Samsung, Oppo, Vivo, Huawei) require manual autostart / unrestricted battery exemptions listed in Settings.

## Depth Clock Limitations

- Works best on photos with a clear, high-contrast foreground subject (portraits, statues, mountain peaks, silhouettes).
- Busy or cluttered scenes may need quick touch-ups in the built-in **Brush Editor**.
- Segmentation runs fully on-device and never uploads your wallpaper anywhere.

## Permissions & Why

| Permission | Purpose |
| --- | --- |
| `SYSTEM_ALERT_WINDOW` | Allows launching LockFlow promptly when the screen wakes |
| `BIND_NOTIFICATION_LISTENER_SERVICE` | Shows grouped notifications and detects active music sessions |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Prevents OEMs from killing the screen-event listener service |
| `USE_FULL_SCREEN_INTENT` | Fallback display notification when background launch is restricted |
| `CAMERA` | Controls flashlight torch shortcut via `CameraManager` |
| `ACCESS_COARSE_LOCATION` (optional) | Fetches local Open-Meteo weather (no API key) |
| `READ_CALENDAR` (optional) | Displays next upcoming event in the widgets row |

## Building & Testing

1. Open the project in Android Studio.
2. Build & install on a device running Android 8.0+ (Android 12+ recommended for live blur).
3. Run tests:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
4. **Test Safe Mode:** Toggle Safe Mode in Settings OR hold **Volume Up + Volume Down** for ~2 seconds on the lock activity.
5. **Test Depth Clock:** Pick a portrait/peak wallpaper → long-press to enter Edit Mode → ensure Depth is enabled in the Depth tab → drag the clock partially behind the subject → tilt your phone to verify subtle parallax.

## License

Licensed under the [Apache License 2.0](LICENSE).
