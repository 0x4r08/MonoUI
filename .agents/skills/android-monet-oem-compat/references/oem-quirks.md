# OEM Quirks, Package Queries, and Intent Fallbacks

Live MonoUI v1.3.0 manifest (`app/src/main/AndroidManifest.xml`) keeps
`android:allowBackup="false"`, requests only install-time
`android.permission.SET_WALLPAPER`, and declares queries for MAIN/LAUNCHER,
MAIN/HOME, SET_WALLPAPER, PICK_IMAGES, and only the OEM
wallpaper/personalization packages actually queried by live
`OemProfile`/`SystemSettingsNavigator` code. There is no Shizuku package query,
no `QUERY_ALL_PACKAGES`, no privileged settings permission, and no shell
execution. Add a package query only when production code actually resolves that
package through `PackageManager` (`getLaunchIntentForPackage`, `resolveActivity`,
`queryIntentActivities`, `getPackageInfo`). Implicit `startActivity` calls do not
need a package query; explicit package launches and launch-intent lookups do.

## Manifest query allowlist (exact live set)

- Intent queries: `android.intent.action.MAIN` plus
  `android.intent.category.LAUNCHER` (app catalog);
  `android.intent.action.MAIN` plus `android.intent.category.HOME` (launcher/role
  detection); `android.intent.action.SET_WALLPAPER` (wallpaper/style resolution);
  `android.provider.action.PICK_IMAGES` (Photo Picker resolution).
- Package queries: `com.google.android.apps.wallpaper`, `com.android.wallpaper`,
  `com.motorola.personalize`, `com.samsung.android.app.dressroom`,
  `com.samsung.android.themestore`, `com.android.thememanager`,
  `com.miui.miwallpaper`, `com.oplus.wallpapers`,
  `com.heytap.themestore`, `com.nothing.wallpaper`, `com.bbk.theme`.

## Vendor matrix

| Vendor / OEM | Launcher and API context | Theme/OS behavior and live Monet caveat | Grayscale guidance and built-in settings fallback | Required handling |
| :--- | :--- | :--- | :--- | :--- |
| Google Pixel | Stock Android 12-17 (API 31-37); follows the API matrix. `GOOGLE` package order: `com.google.android.apps.wallpaper`, `com.android.wallpaper`. | SystemUI owns Monet keys; OS behavior is `accent_color` legacy on API 31-32, `theme_style` with monochrome mapped to SPRITZ on API 33, native `MONOCHROMATIC` on API 34+. MonoUI never writes those keys; it only supplies optional live wallpaper `WallpaperColors` hints and truthfully warns that pure seeds may be ignored by some engines. | `OemProfile.getGrayscaleGuidance(GOOGLE, sdk)` points to Settings, Accessibility, Color correction (or Digital Wellbeing Bedtime mode); `SystemSettingsNavigator.openColorCorrectionSettings` tries the color-space action behind resolve/try-catch then Accessibility, Display, and Settings. | Tier through live `ApiCapabilities`; use `MediaStore.ACTION_PICK_IMAGES` at API 33+ with `ACTION_OPEN_DOCUMENT` fallback; optional static live wallpaper hints; no Pixel-only feature branches. |
| Motorola (Hello UI) | One supported OEM family among many; Hello UI Settings and personalization surface. Package order: `com.motorola.personalize`, `com.google.android.apps.wallpaper`. | Color/personalization surfaces may differ from AOSP; MonoUI does not write theme JSON or claim palette changes. Static live wallpaper hints and OEM shortcut intents are the only live hooks. | Standard Accessibility Color correction path; `SystemSettingsNavigator.openWallpaperAndStyle` tries Motorola personalization launch intent then explicit `ACTION_SET_WALLPAPER`, generic `ACTION_SET_WALLPAPER`, Display settings, and Settings. | Preserve `Theme.DeviceDefault.DayNight` and app catalog/launcher parity; use `OemProfile` shortcut order and ordered fallbacks; never require privileged grants. |
| Samsung One UI 6 / 7 / 8 / 8.5+ | One UI Wallpaper and style, including Color Palette. Package order: `com.samsung.android.app.dressroom`, `com.samsung.android.themestore`. | Color Palette is user-facing and may ignore or rewrite AOSP-style palette seeds; pure grey/black/white live wallpaper seeds can fall back to a muted blue, and changes usually apply after screen off/on. `OemProfile.getLiveWallpaperColorNote(SAMSUNG)` states this. Dual Messenger creation/change can revert Color Palette to default. | `OemProfile.getGrayscaleGuidance(SAMSUNG, sdk)` gives Settings, Accessibility, Vision enhancements, Color correction; settings navigation opens built-in Color Correction screens, never an AccessibilityService. | After Dual Messenger changes, tell the user to re-check Color Palette in Settings, Wallpaper and style. Treat palette changes as unverified until visually confirmed. Use `SystemSettingsNavigator.openWallpaperAndStyle`; One UI Auto Blocker may block sideloads, use Play or temporarily allow install. |
| Xiaomi / Redmi / POCO HyperOS | HyperOS Settings and theme/wallpaper surfaces. Package order: `com.android.thememanager`, `com.miui.miwallpaper`. | HyperOS/MIUI Monet may ignore pure grey/black/white seeds and fall back to muted blue; changes usually need screen off/on. Theme surfaces are HyperOS-specific; never promise AOSP JSON writes. `OemProfile.getLiveWallpaperColorNote(XIAOMI)` states this. | `OemProfile.getGrayscaleGuidance(XIAOMI, sdk)` gives Settings, Additional settings, Accessibility, Vision, Color correction. Built-in Color Correction settings and wallpaper/style intents are offered instead of privileged commands. | Show HyperOS compatibility/grayscale guidance and honest live color note; use `OemProfile` shortcut order and fallback chain; never add `com.miui.securitycenter` package query unless code actually resolves it. |
| OnePlus / OPPO / Realme (ColorOS, OxygenOS, Realme UI) | ColorOS-family settings and theme surfaces. Package order: `com.oplus.wallpapers`, `com.heytap.themestore`. | ColorOS/OxygenOS Monet may ignore pure grey/black/white seeds and fall back to muted blue; changes usually need screen off/on. Verify any color result visually and do not force one vendor's theme keys. | `OemProfile.getGrayscaleGuidance(OPLUS, sdk)` gives Settings, Additional settings, Accessibility, Vision, Color correction (wording may vary). Fallback chain reaches built-in Accessibility/Display/Settings screens. | Use `OemProfile` package order and `SystemSettingsNavigator` fallbacks; no privileged settings/Shizuku route; no `pm grant` flow. |
| Nothing OS | AOSP-like Android releases with minimal theme differences. Package order: `com.nothing.wallpaper`, `com.google.android.apps.wallpaper`. | Follow stock API 31-37 knowledge and honest live Monet caveat; no Nothing-only theme keys or settings writes. | Standard Accessibility Color correction guidance; generic wallpaper/style fallback chain. | Use generic `ACTION_SET_WALLPAPER`/`Settings.ACTION_DISPLAY_SETTINGS`/`Settings.ACTION_SETTINGS` fallbacks; keep adaptive monochrome icon and local grayscale renderer. |
| Vivo / iQOO (OriginOS, Funtouch OS) | OriginOS/Funtouch OS settings and accessibility surfaces. Package order: `com.bbk.theme`. | Theme behavior is vendor-specific; do not promise AOSP palette writes. `OemProfile.getLiveWallpaperColorNote(VIVO)` gives the generic honest live Monet caveat. | `OemProfile.getGrayscaleGuidance(VIVO, sdk)` gives Settings, Accessibility, Vision, Color correction (OriginOS/Funtouch wording may vary). Built-in settings fallbacks avoid privileged grants. | Use Vivo shortcut then generic wallpaper/display/settings fallbacks; keep safe default when intent cannot resolve; no Shizuku/ADB permission steps. |

## Package queries (real packages only)

| Package name | Why it is queried | Manifest rule |
| :--- | :--- | :--- |
| `com.google.android.apps.wallpaper` | Pixel/Google/generic/Motorola/Nothing wallpaper picker shortcut lookup in `OemProfile.getStyleShortcutPackages`. | Declared package query; keep alongside intent queries. |
| `com.android.wallpaper` | Generic AOSP wallpaper picker shortcut lookup. | Declared package query. |
| `com.motorola.personalize` | Motorola personalization shortcut lookup. | Declared package query. |
| `com.samsung.android.app.dressroom` | Samsung One UI Wallpaper and style shortcut lookup. | Declared package query. |
| `com.samsung.android.themestore` | Samsung theme store shortcut lookup. | Declared package query. |
| `com.android.thememanager` | Xiaomi/HyperOS theme manager shortcut lookup. | Declared package query. |
| `com.miui.miwallpaper` | Xiaomi/HyperOS wallpaper shortcut lookup. | Declared package query. |
| `com.oplus.wallpapers` | OPLUS wallpaper shortcut lookup. | Declared package query. |
| `com.heytap.themestore` | OPPO/Realme theme store shortcut lookup. | Declared package query. |
| `com.nothing.wallpaper` | Nothing OS wallpaper shortcut lookup. | Declared package query. |
| `com.bbk.theme` | Vivo/iQOO theme shortcut lookup. | Declared package query. |
| `com.android.settings` | Explicit Settings launch only if code checks or resolves the package. | Current fallback uses implicit `Settings.ACTION_HOME_SETTINGS`, `ACTION_DISPLAY_SETTINGS`, `ACTION_ACCESSIBILITY_SETTINGS`, and `ACTION_SETTINGS`, so do not add a package query unless code queries it. |
| `com.miui.securitycenter` | HyperOS security/permission settings explicit launch only if code resolves it. | Add only when actually queried; always fall back to `Settings.ACTION_SETTINGS`. |
| `com.samsung.android.themecenter` | Samsung Theme Center entry only if code resolves it. | Add only when actually queried; always fall back to `Settings.ACTION_SETTINGS`. |

Do not add any other package name unless it is verified on-device and actually
queried by MonoUI code. Never add a Shizuku package or `QUERY_ALL_PACKAGES`.

## Ordered intent fallback chains

### Default Home role (`SystemSettingsNavigator.openDefaultHomeSettings`)

1. `RoleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)` when the role is
   available and not already held; start inside try/catch.
2. `new Intent(Settings.ACTION_HOME_SETTINGS)` if the role intent is null or
   cannot start.
3. Final fallback `new Intent(Settings.ACTION_SETTINGS)`; never crash if every
   target is absent. `isDefaultHome` checks `RoleManager.isRoleHeld` and falls
   back to `PackageManager.resolveActivity(MAIN/HOME)`.

### Color Correction and grayscale (`SystemSettingsNavigator.openColorCorrectionSettings`)

1. Literal action `com.android.settings.ACCESSIBILITY_COLOR_SPACE_SETTINGS` is
   attempted only after `Intent.resolveActivity(packageManager)` succeeds, and
   `startActivity` is wrapped in try/catch.
2. `new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)`.
3. `new Intent(Settings.ACTION_DISPLAY_SETTINGS)`.
4. Final fallback `new Intent(Settings.ACTION_SETTINGS)`.
5. `OemProfile.getGrayscaleGuidance(family, sdkInt)` gives users the vendor path
   (for example Samsung Vision enhancements or HyperOS Additional settings).
   Never introduce an AccessibilityService, overlay permission, or privileged
   daltonizer write.

### Wallpaper and style (`SystemSettingsNavigator.openWallpaperAndStyle`)

1. For each package in `OemProfile.getStyleShortcutPackages(family)` in order:
   try `getLaunchIntentForPackage(pkg)`; if null, try explicit
   `new Intent(Intent.ACTION_SET_WALLPAPER).setPackage(pkg)` only after
   `resolveActivity` succeeds. Catch `ActivityNotFoundException` and
   `SecurityException` for every start.
2. Generic `new Intent(Intent.ACTION_SET_WALLPAPER)`.
3. `new Intent(Settings.ACTION_DISPLAY_SETTINGS)`.
4. Final fallback `new Intent(Settings.ACTION_SETTINGS)`; never crash if every
   target is absent.

### Live wallpaper picker (`SystemSettingsNavigator.openLiveWallpaperPicker`)

1. `new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)` with
   `EXTRA_LIVE_WALLPAPER_COMPONENT` set to the MonoUI
   `MonoLiveWallpaperService` component, attempted only after `resolveActivity`
   succeeds and inside try/catch.
2. `new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)` after resolve.
3. Final fallback `new Intent(Intent.ACTION_SET_WALLPAPER)`.

### App Info (`SystemSettingsNavigator.openAppInfo`)

1. `new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))`.
2. Final fallback `new Intent(Settings.ACTION_SETTINGS)`.

### Predictive back (`MonoHomeActivity`)

1. On API 33+ (`ApiCapabilities.supportsPredictiveBackApi`), register an
   `OnBackInvokedCallback` through `OnBackInvokedDispatcher`: close the open
   drawer, else clear search, else silently consume back on clean Home. Never
   call `finish()`.
2. On API 31-32, Home back must also never finish the launcher.
3. Do not add `KEYCODE_BACK` handling; manifest keeps
   `enableOnBackInvokedCallback="true"` for API 33-35 consistency with API 36+
   defaults. Deregister the back callback in `onDestroy()`.

## Troubleshooting notes

- **Samsung Dual Messenger color revert:** enabling or changing Dual Messenger
  can reset One UI Color Palette. Re-open Settings, Wallpaper and style, Color
  palette, re-apply, and verify after Dual Messenger changes. Do not assume a
  palette survived; notify the user to re-check.
- **Live wallpaper color seeds look blue on OEMs/emulators:** some OEM Monet
  engines ignore pure grey/black/white `WallpaperColors` seeds and fall back to
  muted blue; color changes often apply after screen off/on. Show
  `OemProfile.getLiveWallpaperColorNote(family)` and never claim MonoUI wrote
  SystemUI theme keys.
- **Color Correction screen missing or renamed:** the color-space action is
  best-effort behind resolve/try-catch; the chain falls back to Accessibility,
  Display, and Settings, and `OemProfile.getGrayscaleGuidance` gives vendor
  wording. Never crash and never add an AccessibilityService.
- **Wallpaper/style shortcut absent:** `SystemSettingsNavigator` falls through
  to generic `ACTION_SET_WALLPAPER`, then Display settings, then Settings. Do
  not add package queries for packages live code does not resolve.
- **Play Store missing or install blocked:** install the Play-safe APK/AAB via a
  standard distribution channel or ADB install; on Samsung One UI Auto Blocker
  may block sideloading, so use Play or temporarily allow install. No privileged
  permission grant or background service is required.
- **No single-device assumptions:** live `OemProfile` classifies
  manufacturer/brand from `Build.MANUFACTURER`/`Build.BRAND`; it only adjusts
  hints, ordered shortcuts, grayscale guidance, and color notes. Every feature
  still goes through `ApiCapabilities` and the API 31-37 matrix.
