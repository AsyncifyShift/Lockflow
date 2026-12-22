# LockFlow

An open-source, single-purpose Android lock screen focused on frosted glass aesthetics, multi-layer **Depth Clock** typography, instant zero-flash wake coverage, adaptive music controls, and safety-first unlock flows.

> LockFlow's layout is inspired by modern editorial lock screen ergonomics while using exclusively open-licensed fonts (Inter, Outfit, Plus Jakarta Sans, Playfair Display, Oswald, Space Grotesk, Instrument Serif), Material Symbols Rounded, and original assets.

## Platform Truth

Android does **not** allow third-party apps to delete or read the system keyguard. LockFlow makes the real lock screen invisible in two honest ways:
1. **Cover it instantly before wake** using a pre-attached, hidden `TYPE_ACCESSIBILITY_OVERLAY` window shown on `ACTION_SCREEN_OFF` (while the screen is still dark), backed by a pre-rendered composite bitmap and a zero-flash cached wallpaper JPEG theme background.
2. **Operate over None / Swipe system lock** when the user explicitly opts into **Replace Mode**.

LockFlow **never** promises OS-level lock replacement without root, and **never** reads or captures your real device PIN, pattern, or biometric credentials.

## Three Modes

| Mode | Security | How it works |
| --- | --- | --- |
| **1. Fast Cover Mode** *(default)* | **Full Android security** | Keeps system PIN/biometrics active. LockFlow covers the keyguard on `SCREEN_OFF`. Swiping up calls `KeyguardManager.requestDismissKeyguard` so the real PIN/biometric screen handles unlocking. |
| **2. Replace Mode** *(opt-in)* | **Cosmetic lock only** | Set Android Screen Lock to **None** or **Swipe**. LockFlow is the only visible screen. Includes a warning confirmation, live `KeyguardManager.isDeviceSecure` check, deep link to Security Settings, and optional **app-level** PIN/Biometric (`PBKDF2WithHmacSHA256` salted hash + Android Keystore HMAC pepper + progressive backoff) that gates only LockFlow's own content (notifications, music, camera). **NOT device security.** |
| **3. Advanced Mode** *(experimental)* | User-managed | Optional **Shizuku** integration (for extra non-root permissions) and a separate **LSPosed** module (rooted devices only) to hook SystemUI's keyguard and skip drawing it. Shipped separately and marked experimental. |

## Instant Wake Architecture (Target < 100 ms)

- **Foreground service (`specialUse`)** keeps the process warm and dynamically registers `ACTION_SCREEN_OFF`, `ACTION_SCREEN_ON`, `ACTION_USER_PRESENT`, `ACTION_TIME_TICK`, and `ACTION_CONFIGURATION_CHANGED`.
- **On `SCREEN_OFF`** (screen already dark), LockFlow immediately reveals the pre-attached `TYPE_ACCESSIBILITY_OVERLAY` `ComposeView` (created once, kept `alpha = 0` / `GONE`) so it is fully laid out before the user presses power.
- **Zero-flash fallback activity** (`setShowWhenLocked`, `setTurnScreenOn`, `singleInstance`, `excludeFromRecents`, `overridePendingTransition(0, 0)`, cached `last_wallpaper_splash.jpg` `windowBackground`, transparent splash icon) activates automatically if Accessibility is off.
- **Pre-rendered composite bitmap** (wallpaper + clock + depth cutout) updates once per minute tick and on config changes; wallpaper and cutout bitmaps stay warm in an `LruCache`.
- **No network or segmentation at lock time:** weather is cached in the background; depth cutouts are generated once and cached as PNGs.
- **Latency telemetry:** measured via `Choreographer` + `Trace` sections (`LockFlow_ScreenOffToReady`, `LockFlow_ScreenOnToFirstFrame`). Tap **Settings** title 5 times (or toggle in Settings) to inspect live timings.

## Safety & Emergency Controls

- **Emergency call button** (always visible in secure modes) opens the system emergency dialer via `ACTION_DIAL`.
- **Safe-mode escape:** Settings toggle, **Volume Up + Volume Down** held together for ~1.8 seconds on the lock screen or overlay, and automatic disable after **2 consecutive crashes**.
- **Permission revocation guard:** if both Accessibility and Overlay permissions are revoked, LockFlow stops covering immediately and posts a high-priority explanation notification while falling back to the system lock.
- **Never blocks Home/Back permanently.**

## Key Features

- **Depth Clock (3-Layer Stack):** Wallpaper → Clock/Date/Widgets → Transparent Subject Cutout PNG aligned with identical Matrix transforms. On-device ML Kit Subject Segmentation with Play Services `ModuleInstall` availability check and sky-contrast silhouette fallback.
- **Manual Mask Brush Editor:** Add/Erase brush modes, adjustable brush size, live cyan mask preview, and undo stack.
- **Multi-Page Edit Mode:** Long-press to edit, swipe between pages, pinch-zoom/pan wallpapers, drag clocks with snap guides, 9 clock styles, solid/gradient/auto palette colors, blend modes, and shadow/glow/outline effects.
- **Stacked Notifications & Adaptive Music Player:** `NotificationListenerService` + Room history + Palette-tinted music cards + Album-Art hero mode (auto-pauses depth) + full-screen blurred player.

## OEM Speed & Battery Tips

- **Xiaomi / HyperOS:** Enable Autostart, lock LockFlow in Recents, set Battery Saver to *No Restrictions*.
- **Oppo / Realme / ColorOS:** Enable Auto-launch and *Allow Background Activity*.
- **Vivo / OriginOS:** Enable *High Background Power Consumption* and Autostart.
- **Samsung One UI:** Set Battery to *Unrestricted* and exclude LockFlow from *Deep Sleeping Apps*.
- **Huawei / EMUI:** Disable *Manage Automatically* under App Launch.

## Testing & Verification Checklist

Run local unit & Robolectric tests (JDK 21 required for Robolectric SDK 36):
```bash
./gradlew :app:testDebugUnitTest
```

### Real-Device Checklist
- [ ] Swipe up **20 times** in a row and confirm no visible stutter before the real system passcode screen appears.
- [ ] Check Settings → **Performance debug metrics** (or Logcat tag `LockFlowPerf`) for `SWIPE -> keyguard` timing and confirm dropped frames stay at `0–1` (`<16ms` jank target).
- [ ] Confirm nothing in LockFlow ever reads, logs, or stores what is typed on the real system passcode screen.
- [ ] Test the **hidden music pill** cycle: collapsed pill at top of stack → tap to expand in place → tap artwork/title for full-screen player → swipe down to return to the collapsed pill (and verify auto-collapse after 12s).
- [ ] Test the **clock customization bottom sheet**: independent Width & Height sliders, **Lock aspect** toggle, Opacity slider, HSV color wheel + hex input, 2/3-stop angled gradient, Auto (Palette) contrast mode, presets, and recent colors with instant live preview.
- [ ] Test turning **Accessibility OFF** in system settings and confirm the cosmetic overlay is fully disabled immediately (only the real system lock screen appears).
- [ ] Test with **Reduce effects** enabled and on a low-end device profile to confirm zero blur lag.
- [ ] Switch between **Fast Cover**, **Replace Mode**, and **Advanced Mode**; verify Replace Mode displays the warning and detects `KeyguardManager.isDeviceSecure`.
- [ ] In Replace Mode with app-level PIN set, verify wrong PINs trigger increasing delays (5s → 15s → 30s → 60s → 300s) and `BiometricPrompt` works when enabled.
- [ ] Test **Emergency** shortcut opens the dialer cleanly on the main lock screen (and is omitted from the cosmetic passcode screen, where the system keyguard retains its own emergency option).
- [ ] Reboot the device and confirm LockFlow restarts automatically and reloads the cached cutout PNG.
- [ ] Turn on **Battery Saver** and verify LockFlow continues showing reliably (or falls back cleanly without blocking unlock).
- [ ] Test **Safe Mode** via Settings toggle **and** by holding **Volume Up + Volume Down** for ~1.8 seconds on the lock screen.

## License

Licensed under the [Apache License 2.0](LICENSE).
