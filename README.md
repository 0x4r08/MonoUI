# MonoUI

MonoUI is an ultra-lightweight, offline Android theme studio for turning SystemUI into true Black & White or custom Material You colors, with a hardware full-screen grayscale toggle and two Quick Settings tiles. Built for a Moto G37 Power (Android 14/15/16), pure Java 17 + framework views, programmatic AMOLED UI, no internet permission and no background services.

## Features

- **Monochrome & Monet theme engine** writes `theme_customization_overlay_packages` while preserving unrelated Motorola customization keys (fonts, icon shapes, grids, nested values).
- **One-tap presets:** Pure Monochrome (`FFFFFF` / `MONOCHROMATIC`), Stealth Dark (`1A1A1A` / `MONOCHROMATIC`), Muted Slate (`808080` / `SPRITZ`).
- **All five styles:** `MONOCHROMATIC`, `SPRITZ`, `TONAL_SPOT`, `VIBRANT`, `EXPRESSIVE`, plus a 6-digit hex field with live validation and preview.
- **Live Quick Settings preview** of accent luminance, squircle tile contrast, volume slider and switch tint.
- **Hardware full-screen grayscale** controlled through Android's display daltonizer.
- **Quick Settings tiles:** lock-screen-protected `Mono Theme` and `Full-Screen Grayscale`, kept in sync with the app.
- **Immutable first-run backup** (including a factory-null setting) and safe `Reset to Default` restore.

## Install

Download the latest signed APK from the [Releases page](https://github.com/0x4r08/MonoUI/releases).

```bash
adb install -r MonoUI-v1.1.0.apk
```

## First-run setup (no computer or terminal)

MonoUI needs `android.permission.WRITE_SECURE_SETTINGS`, which Android does not expose through a normal runtime permission dialog. The recommended on-device flow uses **Shizuku**:

1. Install **Shizuku** from [shizuku.rikka.app/download](https://shizuku.rikka.app/download/) (or Google Play).
2. Open Shizuku and start its service using **Wireless debugging** (Android 11+; one-time pairing). Rooted devices can use Sui instead.
3. Open **MonoUI**, tap **Grant via Shizuku**, and allow MonoUI in the Shizuku prompt.
4. MonoUI runs a one-shot shell-identity Shizuku `UserService` that grants itself `WRITE_SECURE_SETTINGS`. The grant is recorded by Android and **persists across reboots**; Shizuku is not needed afterward.

If Shizuku is not available, a manual ADB fallback is available under **Advanced: ADB fallback**:

```bash
adb shell pm grant com.monoui.app android.permission.WRITE_SECURE_SETTINGS
```

## Permissions

- `android.permission.WRITE_SECURE_SETTINGS` — writes the SystemUI theme setting and display daltonizer setting.
- `moe.shizuku.manager.permission.API_V23` — declared by the Shizuku provider library so MonoUI can receive the Shizuku binder; no runtime dialog or user data access.

No internet permission, no storage permission, no background services.

## Build

Requires JDK 17 and Android SDK platform 36 (`ANDROID_HOME` set or `local.properties` with `sdk.dir`).

```bash
./gradlew testDebugUnitTest lintRelease assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release.apk`.

## Device verification

```bash
./scripts/verify_device.sh
```

The script backs up the original theme setting to `backup_moto_theme.txt`, installs the release APK, checks cold-launch crashes, grants the permission via ADB for automated testing, relaunches, verifies zero `SecurityException`, and prints the on-device checklist.
