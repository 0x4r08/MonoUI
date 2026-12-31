# MonoUI v2.0.0

MonoUI is a free, offline, zero-setup **Black & White Home Launcher + Wallpaper Studio** for Android 12 through Android 17 (API 31-37) — phones, foldables, and tablets. It ships a **3-tier frameless transparent icon pipeline** (external icon packs such as Icon Pack Studio exports, native monochrome layers, and smart foreground knockout) plus a lightweight **Smart Launcher 6 Pro replica** with modular snap pages, auto-categorized apps, widgets, folders, PIN-locked hidden apps, search, and a built-in calculator. There is no Shizuku, no root, no Accessibility service, no internet permission, and no computer needed. Zero runtime dependencies; only `SET_WALLPAPER` is requested.

## What's new in v2.0.0

- **3-tier frameless transparent icons (zero bundled icon packs):**
  - **Tier 1 — External icon packs:** discovers installed launcher packs (Icon Pack Studio exports like `Everywhere Transparently`, Arcticons, Lawnicons, Whicons, ADW/Nova-compatible packs) via standard theme intent queries, safely parses `appfilter.xml` from `res/xml`, `res/raw`, or `assets` with an XXE-hardened bounded parser, supports `scale`/`iconback`/`iconmask`/`iconupon` fallback and dynamic calendar day icons, and loads glyphs with `createPackageContext(pkg, 0)` (never `CONTEXT_INCLUDE_CODE`). If a pack is uninstalled, MonoUI falls back to built-in frameless icons without losing your layout.
  - **Tier 2 — Native monochrome (Android 13+):** uses `AdaptiveIconDrawable.getMonochrome()` only (background plate discarded), optically crops and tints crisp `#FFFFFF` (or `#000000` on light wallpapers) with `PorterDuff.Mode.SRC_IN`.
  - **Tier 3 — Smart knockout (Android 12-17):** uses `AdaptiveIconDrawable.getForeground()` only or samples corner plate pixels on legacy icons, iteratively floods matching plate color to transparency, converts luminance to an alpha-masked monochrome glyph, and optically centers every glyph. `Soft Plate` (`LEGACY_BOXED`) remains an explicit opt-in for dense artwork icons like games.
- **Smart Launcher 6 Pro replica:**
  - Pure-Java `SnapPageLayout` with optional **Widget Page** (swipe right), **Home Page** (default), and **Auto-Categorized App Page** (swipe left or up), with vertical-scroll-friendly touch slop separation.
  - **Home Page defaults to Left Rail:** optional top weather widget slot, thin large `TextClock`, date, next-alarm readout (via `ACTION_NEXT_ALARM_CLOCK_CHANGED`, zero polling), vertical left icon rail (up to 7 apps), bottom thumb-zone 2x5 grid, and search pill. Switch live to `Classic Grid`, `Bottom Reach`, or `Arch Dock`.
  - **Auto-categorized apps:** `Communication`, `Internet`, `Games`, `Media`, `Utilities`, `Settings`, custom categories, `All`, and PIN-gated `Hidden`, with offline heuristics and user overrides.
  - **Real widgets, widget stacks, popup widgets:** `AppWidgetHost` bind/configure flow, header widget slot, Widget Page stacks, and double-tap popup widgets; leaked widget IDs are deleted on cancel.
  - **Folders, double-tap actions, PIN hidden apps:** AMOLED folder popups, per-slot secondary app or popup widget on double-tap, and Hidden Apps protected by salted 10,000-round SHA-256 PIN with exponential lockout backoff (no plaintext PIN stored).
  - **Search + offline calculator:** ranked app search plus recursive-descent arithmetic (`+ - * / %`, parentheses, decimals, unary minus) with copy-to-clipboard.
  - **Gestures, blur, Ultra Immersive:** swipe up/down/left/right, double-tap empty area, pinch; API 31+ `RenderEffect` wallpaper blur guarded by cross-window blur support; Ultra Immersive hides system bars with transient reveal; AMOLED `#000000` surfaces.
- **Preserved v1.3.0 strengths:** B&W Wallpaper Studio (photo `ColorMatrix` filters + Pure AMOLED / Minimal Grid / Mono Noise / Vignette Slate procedural styles), static `MonoLiveWallpaperService` with `WallpaperColors` hints, optional pinned B&W shortcuts, predictive back that never exits Home, 600dp capped tablet/foldable layout, OEM-aware settings shortcuts, and `SET_WALLPAPER`-only Play-safe permissions.

## Icon Pack Studio (`Everywhere Transparently`) setup

MonoUI never bundles third-party icons. Icon Pack Studio exports are for personal use on your own device:

1. Open **Icon Pack Studio** -> **Library** -> select **Everywhere Transparently** (or your pack).
2. Pack menu -> **Export as APK** -> save/install the exported APK on the device.
3. Return to **MonoUI Studio -> Icon Packs**; the exported pack appears under discovered packs. Select it (or keep **Built-in Frameless B&W**, the default).
4. Optional: toggle **Force B&W on Pack** for colored packs; monochrome transparent packs need no forced filter. Choose shape (`Frameless`, `Circle`, `Squircle`, `Rounded`) and icon size (32-64dp).
5. If the pack is uninstalled or updated, MonoUI refreshes automatically and falls back seamlessly to built-in frameless icons.

## Features

- **Frameless transparent B&W launcher:** every launchable app gets a crisp transparent glyph (no chunky white plates) via external pack, native monochrome layer, or smart knockout.
- **Three modular pages:** Widget Page (optional) <-> Home Page <-> App Page; predictive back closes dialogs, Search/Calculator, Edit Mode, then returns to Home and never exits the HOME activity.
- **Favorites & slots:** migrate your v1.3.0 favorites into Left Rail slots automatically; long-press any Home slot to open the slot editor (change app, double-tap secondary app or popup widget, create/edit/delete folder, clear slot). App Page long-press actions handle Open, Add to Home, Move to Category, Create Custom Category, Hide/Unhide app, Create B&W Shortcut, and App Info.
- **B&W Wallpaper Studio:** gallery photo conversion with framework `ImageDecoder` + `ColorMatrix` (True Grayscale, Noir, OLED Dimmed, Soft Matte) or zero-asset procedural AMOLED wallpapers applied to Both/Home/Lock.
- **Optional static Live Wallpaper:** battery-safe static renderer exposing custom `WallpaperColors` seeds; no animation loops or polling.
- **1-tap native grayscale shortcut:** opens Android's built-in Color Correction with ordered fallbacks; no AccessibilityService.
- **Android 12-17 support:** API 31-32 use `ACTION_OPEN_DOCUMENT`; API 33+ use the system Photo Picker and `OnBackInvokedCallback`; API 35+ edge-to-edge insets are consumed non-cumulatively; tablet/foldable content caps at a centered 600dp column.
- **OEM-aware shortcuts:** opens Wallpaper & Style / personalization for Pixel, Motorola, Samsung, Xiaomi/Redmi/POCO, OnePlus/OPPO/Realme, Nothing, Vivo/iQOO, and generic AOSP with safe fallbacks.

## Install

Download the latest signed APK or Play Store listing (AAB submitted to Google Play).

```bash
adb install -r MonoUI-v2.0.0.apk
```

## No setup required

1. Open **MonoUI** (Studio hub) to preview the Left Rail layout, pick an icon pack or built-in frameless B&W, adjust layout/blur/immersive/gestures, set the B&W wallpaper, or use launcher tools.
2. Tap **Set as Default Home** (Android's Home role prompt) to try the launcher. Tap **Open B&W Home** anytime.
3. On Home: tap the search pill or swipe down for Search + Calculator; swipe up or left for the categorized App Page; swipe right for Widget Page (if enabled); long-press any app for actions; long-press empty Home or pinch for Edit Mode.
4. For full-screen grayscale, tap **Open Color Correction** and follow the one-line path shown for your device.
5. To return to your previous launcher, open Android Settings -> Apps -> Default apps -> Home app (or the Home role prompt).

Uninstalling uses the normal Android **Settings -> Apps -> MonoUI** path (MonoUI excludes itself from its launcher catalog, so no launcher app row is needed). No extra permissions are requested.

## Permissions & privacy

- `android.permission.SET_WALLPAPER` — the only requested permission; used by the Wallpaper Studio and static live wallpaper. Install-time, no runtime dialog.
- No internet, no storage/media/photo permissions (gallery picks go through system Photo Picker / Open Document URI grants), no Accessibility service, no NotificationListenerService, no exact-alarm/location permissions, no Shizuku, no root, no boot receiver, no foreground service, no `QUERY_ALL_PACKAGES`, no `CONTEXT_INCLUDE_CODE`, and no `REQUEST_DELETE_PACKAGES`.
- Manifest icon-pack discovery uses standard theme intent queries (ADW, Nova, Tesla, AndDoes, GO, OnePlus) plus the Icon Pack Studio package (installed-state check only); never `QUERY_ALL_PACKAGES`.
- `allowBackup="false"` keeps favorites, slots, folders, widget stacks, preferences, and the app-private live wallpaper PNG on-device.
- Hidden Apps PIN is stored only as a random-salt, 10,000-round SHA-256 hash with exponential lockout backoff; no plaintext PIN is stored or logged.

## Build

Requires JDK 17 and Android SDK platform 36 (`ANDROID_HOME` set or `local.properties` with `sdk.dir`).

```bash
./gradlew testDebugUnitTest lintRelease assembleRelease bundleRelease
```

Artifacts:

- APK: `app/build/outputs/apk/release/app-release.apk` (strictly under 320,000 bytes; target 180-260 KB)
- AAB: `app/build/outputs/bundle/release/app-release.aab`

### Release signing

Release builds resolve signing material in this order:

1. Environment variables `MONOUI_KEYSTORE_PATH`, `MONOUI_KEYSTORE_PASSWORD`, `MONO_KEY_ALIAS`, and `MONOUI_KEY_PASSWORD`.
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

`verify_device.sh` is device-agnostic: it prints manufacturer/model/API, asserts Android 12+ (API 31+), installs the release APK, verifies only `SET_WALLPAPER` via aapt2/dumpsys with zero forbidden permissions, cold-launches MainActivity and MonoHomeActivity with fail-closed crash/ANR/SecurityException checks, verifies Left Rail Home, App Page category tabs (including horizontal tab-strip swipes), live Search/Calculator (`2+3 = 5`), predictive back staying on Home, frameless icon pixel proof (bright glyph + local-background-matching transparent corners), Hidden Apps PIN set/verify/lockout-after-5-failures, widget add/cancel/remove, and checks that `MonoLiveWallpaperService` is resolvable. `--self-test` covers permission-dump fixtures plus API 31-37 capability tiers (Photo Picker, native monochrome, predictive back, RenderEffect blur, app category, edge-to-edge, 600dp resizability/cap).

The pure-JVM test baseline is 189 tests across 12 suites (0 skipped/failures), kept above the 120-test release floor.

## Play Console note

Keep store listing screenshots and the privacy declaration focused on **B&W Home Launcher & Wallpaper Studio** (no Shizuku, no internet, no system-override features exist in v2.0.0). Before publishing, install the signed APK on hardware (e.g., Moto G37 Power) with Shizuku uninstalled and Developer Options off to confirm UPI/BHIM apps open cleanly.
