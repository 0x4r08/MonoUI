# MonoUI v1.3.0

MonoUI is a free, offline, zero-setup **Black & White Home Launcher + Wallpaper Studio** for Android 12 through Android 17 (API 31-37) — phones, foldables, and tablets. There is no Shizuku, no root, no Accessibility service, no Developer Options toggle, and no computer needed. It has zero runtime dependencies and requests only one normal permission: `SET_WALLPAPER`.

## Features

- **B&W Home Launcher (optional):** set MonoUI as your default Home app to render every launchable app with uniform black & white icons. No icon pack and no `QUERY_ALL_PACKAGES` permission are needed.
- **Text-Only Minimal Mode:** hide all icons and use crisp AMOLED typography stacked in the favorites dock and app drawer.
- **Favorites dock + app drawer:** pin up to 6 favorite apps, swipe up anywhere on Home or tap the search bar, filter all apps live, and long-press for Open / Favorites / Create B&W Shortcut / App Info.
- **Predictive back done right:** pressing Back closes the app drawer or clears search; on the clean Home screen MonoUI consumes Back silently and never exits your launcher.
- **B&W Wallpaper Studio:** convert a gallery photo with framework `ImageDecoder` + `ColorMatrix` (True Grayscale, Noir, OLED Dimmed, Soft Matte) or choose one of four zero-asset procedural AMOLED designs (Pure AMOLED, Minimal Grid, Mono Noise, Vignette Slate), applied to Both, Home, or Lock.
- **Optional static Live Wallpaper:** `MonoLiveWallpaperService` renders a battery-safe static B&W wallpaper and exposes custom `WallpaperColors` seeds (Pure Neutral, Cool Slate, Warm Ash, Silver Light) with no animation loops. Some OEM Monet engines ignore pure grey seeds and fall back to a muted blue; colors usually apply after turning the screen off and back on.
- **1-tap native grayscale shortcut:** opens Android's built-in Color Correction (Samsung Vision enhancements / HyperOS Vision / AOSP Accessibility) with safe fallbacks. MonoUI ships no AccessibilityService.
- **Optional pinned B&W shortcuts:** while staying on your OEM launcher, long-press an app in the B&W App Drawer to request a pinned shortcut with a freshly rendered grayscale icon. OEM launchers may add a small badge on pinned shortcuts because the shortcut was requested by a third-party app rather than created natively by the launcher.
- **Android 12-17 support:** API 31-32 use `ACTION_OPEN_DOCUMENT`; API 33+ use the system Photo Picker; predictive back uses `OnBackInvokedCallback` on API 33+; API 35+ edge-to-edge insets are applied non-cumulatively; tablet/foldable content caps at a centered 600dp column.
- **OEM-aware shortcuts:** opens Wallpaper & Style / personalization settings for Pixel, Motorola, Samsung, Xiaomi/Redmi/POCO, OnePlus/OPPO/Realme, Nothing, Vivo/iQOO, and generic AOSP with safe fallbacks.

## Install

Download the latest signed APK or Play Store listing (AAB submitted to Google Play).

```bash
adb install -r MonoUI-v1.3.0.apk
```

## No setup required

1. Open **MonoUI** (Studio hub) to preview styles, set the B&W wallpaper, or change icon style/dim.
2. Tap **Set as Default Home** (Android's Home role prompt) to try the B&W launcher. Tap **Open B&W Home** anytime.
3. In the app drawer, long-press apps to add favorites or create optional B&W shortcuts.
4. For full-screen grayscale, tap **Open Color Correction** and follow the one-line path shown for your device.
5. To return to your previous launcher, open Android Settings → Apps → Default apps → Home app (or the Home role prompt).

Uninstalling uses the normal Android **App Info** screen (long-press any app row → App Info). No extra permissions are requested.

## Permissions & privacy

- `android.permission.SET_WALLPAPER` — the only requested permission; used by the Wallpaper Studio and static live wallpaper. Install-time, no runtime dialog.
- No internet, no storage/media/photo permissions (gallery picks go through system Photo Picker / Open Document URI grants), no Accessibility service, no Shizuku, no root, no boot receiver, no foreground service, no `QUERY_ALL_PACKAGES`, and no `REQUEST_DELETE_PACKAGES`.
- `allowBackup="false"` keeps favorites, preferences, and the app-private live wallpaper PNG on-device.

## Build

Requires JDK 17 and Android SDK platform 36 (`ANDROID_HOME` set or `local.properties` with `sdk.dir`).

```bash
./gradlew testDebugUnitTest lintRelease assembleRelease bundleRelease
```

Artifacts:

- APK: `app/build/outputs/apk/release/app-release.apk` (strictly under 180,000 bytes)
- AAB: `app/build/outputs/bundle/release/app-release.aab`

### Release signing

Release builds resolve signing material in this order:

1. Environment variables `MONOUI_KEYSTORE_PATH`, `MONOUI_KEYSTORE_PASSWORD`, `MONOUI_KEY_ALIAS`, and `MONOUI_KEY_PASSWORD`.
2. A properties file selected by `MONOUI_KEYSTORE_PROPS` (or the default `keystore.properties` in the repo root, which is ignored by Git) with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`.

Official releases pass `-PrequireReleaseSigning=true`, which fails closed with a Gradle error if no valid keystore configuration/file is found:

```bash
MONOUI_KEYSTORE_PROPS=/path/to/keystore.properties \
  ./gradlew clean :app:assembleRelease :app:bundleRelease -PrequireReleaseSigning=true
```

Without `-PrequireReleaseSigning=true`, contributor and generic CI builds fall back to the debug signing key so clean checkouts remain reproducible without private keys. Never commit `*.jks`, `*.keystore`, `keystore.properties`, or `*.pk8` files, and never print or log keystore passwords.

## Verification

```bash
python3 scripts/validate_skills.py
.agents/skills/adversarial-android-review/scripts/run_full_gate.sh
./scripts/verify_device.sh --self-test
./scripts/verify_device.sh
```

`verify_device.sh` is device-agnostic: it prints manufacturer/model/API, asserts Android 12+ (API 31+), installs the release APK, verifies only `SET_WALLPAPER` via aapt2/dumpsys with zero forbidden permissions, cold-launches MainActivity and MonoHomeActivity with fail-closed crash/ANR/SecurityException checks, verifies the clock/search/app drawer, and checks that `MonoLiveWallpaperService` is resolvable.

## Play Console note

Keep store listing screenshots and the privacy declaration focused on **B&W Home Launcher & Wallpaper Studio** (no Shizuku or system-override features exist in v1.3.0). Before publishing, install the signed APK on hardware (e.g., Moto G37 Power) with Shizuku uninstalled and Developer Options off to confirm UPI/BHIM apps open cleanly.
