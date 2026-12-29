# MonoUI v1.2.0

MonoUI is an ultra-lightweight, offline Android Black & White theme studio for Android 12 through Android 17 (API 31-37) — phones, foldables, and tablets. It combines universal SystemUI Monet/B&W theming, a zero-asset B&W Wallpaper Studio, a B&W Themed Icons controller, a hardware full-screen grayscale toggle, and two Quick Settings tiles. Built with pure Java 17 + framework views, programmatic AMOLED UI, no internet permission, and no background services.

## Features

- **Universal Android 12-17 tiering:** API 31-32 write the legacy `system_palette` + `accent_color` path and use `ACTION_OPEN_DOCUMENT`; API 33 uses `theme_style` with Monochrome mapped to `SPRITZ`, removes legacy `accent_color`, and enables the system Photo Picker; API 34+ use native `MONOCHROMATIC` and `PendingIntent` tile launches; API 36-37 add auto-themed-icon awareness and responsive 600dp centered large-screen layouts.
- **Monochrome & Monet theme engine:** writes `theme_customization_overlay_packages` tier-aware while preserving unrelated OEM customization keys (fonts, icon shapes, grids, nested values) and keeping `color_source` equal to `preset`.
- **OEM compatibility layer:** pure-Java detection for Pixel, Motorola, Samsung One UI, Xiaomi/Redmi/POCO HyperOS, OnePlus/OPPO/Realme, Nothing, Vivo/iQOO, and generic AOSP; vendor-aware Wallpaper & Style / Icon Style shortcut chains with guaranteed fallbacks; truthful inline compatibility notes (Samsung Color Palette / Dual Messenger revert, HyperOS/ColorOS Shizuku tips).
- **One-tap presets:** Pure Monochrome (`FFFFFF` / `MONOCHROMATIC`), Stealth Dark (`1A1A1A` / `MONOCHROMATIC`), Muted Slate (`808080` / `SPRITZ`), plus an API-aware style chip row and validated 6-digit hex input.
- **B&W Wallpaper Studio:** converts a picked gallery photo on a background thread with framework `ImageDecoder`, `ColorMatrix`, `Canvas`, and `WallpaperManager` (True Grayscale, Noir, OLED Dimmed, Soft Matte) and generates four zero-asset procedural AMOLED B&W wallpapers (Pure AMOLED, Minimal Grid, Mono Noise, Vignette Slate) for Both, Home only, or Lock only without touching the active Monet theme JSON.
- **B&W Icons controller:** detects the active default home launcher, attempts a guarded Shizuku `content update` themed-icon toggle with anti-false-positive output parsing, offers a 1-tap OEM-aware Open Icon Style fallback, and ships a crisp `monochrome` adaptive icon layer.
- **One-Tap Full B&W Setup:** coordinates SystemUI Monochrome, B&W wallpaper, and B&W icons while skipping unsupported API steps or unavailable Shizuku safely.
- **Live Quick Settings preview:** shows the selected B&W wallpaper backdrop behind the squircle tiles, volume slider, switch, and four monochrome mock app icons.
- **Hardware full-screen grayscale** controlled through Android's display daltonizer.
- **Quick Settings tiles:** lock-screen-protected `Mono Theme` and `Full-Screen Grayscale`, kept in sync with the app.
- **Immutable first-run backup** (including a factory-null setting) and safe `Reset to Default` restore for all four managed color keys.

## Install

Download the latest signed APK from the [Releases page](https://github.com/0x4r08/MonoUI/releases).

```bash
adb install -r MonoUI-v1.2.0.apk
```

## First-run setup (no computer or terminal)

MonoUI needs `android.permission.WRITE_SECURE_SETTINGS`, which Android does not expose through a normal runtime permission dialog. The recommended on-device flow uses **Shizuku**:

1. Install **Shizuku** from [shizuku.rikka.app/download](https://shizuku.rikka.app/download/) (or Google Play).
2. Open Shizuku and start its service using **Wireless debugging** (Android 11+; one-time pairing). Rooted devices can use Sui instead.
3. Open **MonoUI**, tap **Grant via Shizuku**, and allow MonoUI in the Shizuku prompt.
4. MonoUI runs a one-shot shell-identity Shizuku `UserService` that grants itself `WRITE_SECURE_SETTINGS`. The grant is recorded by Android and **persists across reboots**; Shizuku is not needed afterward for theme/wallpaper/grayscale features. The B&W Icons toggle additionally uses Shizuku best-effort when available and otherwise offers Open Icon Style.

If Shizuku is not available, a manual ADB fallback is available under **Advanced: ADB fallback**:

```bash
adb shell pm grant com.monoui.app android.permission.WRITE_SECURE_SETTINGS
```

## Permissions

- `android.permission.WRITE_SECURE_SETTINGS` — writes the SystemUI theme setting and display daltonizer setting.
- `android.permission.SET_WALLPAPER` — install-time permission for the B&W Wallpaper Studio; no runtime dialog.
- `moe.shizuku.manager.permission.API_V23` — declared by the Shizuku provider library so MonoUI can receive the Shizuku binder; no runtime dialog or user data access.

No internet permission, no storage/media permission (gallery picking uses system Photo Picker / Open Document URI grants), and no background services.

## Build

Requires JDK 17 and Android SDK platform 36 (`ANDROID_HOME` set or `local.properties` with `sdk.dir`).

```bash
./gradlew testDebugUnitTest lintRelease assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release.apk`.

### Release signing

Release builds resolve signing material in this order:

1. Environment variables `MONOUI_KEYSTORE_PATH`, `MONOUI_KEYSTORE_PASSWORD`, `MONOUI_KEY_ALIAS`, and `MONOUI_KEY_PASSWORD`.
2. A properties file selected by `MONOUI_KEYSTORE_PROPS` (or the default `keystore.properties` in the repo root, which is ignored by Git) with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`.

Official releases pass `-PrequireReleaseSigning=true`, which fails closed with a Gradle error if no valid keystore configuration/file is found:

```bash
MONOUI_KEYSTORE_PROPS=/path/to/keystore.properties \
  ./gradlew clean :app:assembleRelease -PrequireReleaseSigning=true
```

Without `-PrequireReleaseSigning=true`, contributor and generic CI builds fall back to the debug signing key so clean checkouts remain reproducible without private keys. Never commit `*.jks`, `*.keystore`, `keystore.properties`, or `*.pk8` files, and never print or log keystore passwords.

## Device verification

```bash
./scripts/verify_device.sh
./scripts/verify_device.sh --self-test
```

The device-agnostic script prints the connected device manufacturer/model/API and asserts Android 12+ (API 31+), backs up the original theme setting to `/tmp/monoui-qa/backup_theme.txt`, installs the release APK, verifies the install-time `SET_WALLPAPER` grant and absence of forbidden permissions, revokes and verifies absence of `WRITE_SECURE_SETTINGS` for the permission-less cold launch, grants it again and verifies the grant/relaunch with fail-closed `SecurityException`/crash/ANR checks, exercises Pure Monochrome and procedural B&W wallpaper apply through the live UI while checking API-tier theme keys, `dumpsys wallpaper` state change, and theme JSON preservation, restores the original setting with remote-shell-safe quoting plus read-back verification, and prints the device-agnostic checklist. The offline `--self-test` exercises large-dump SIGPIPE immunity and API tier-key fixtures.
