# OEM Quirks, Package Queries, and Intent Fallbacks

Live MonoUI v1.2.0 manifest (`app/src/main/AndroidManifest.xml`) keeps `android:allowBackup="false"`, requests only `WRITE_SECURE_SETTINGS` and `SET_WALLPAPER`, and declares queries for `moe.shizuku.privileged.api`, the MAIN/HOME home-launcher intent, the SET_WALLPAPER intent, the PICK_IMAGES intent, and the OEM wallpaper/personalization packages actually queried by `IconThemeEngine`/`ShizukuGranter`/`MainActivity`. Add a package query only when production code actually queries or resolves that package through `PackageManager` (`getLaunchIntentForPackage`, `resolveActivity`, `queryIntentActivities`, `getPackageInfo`). Never add `QUERY_ALL_PACKAGES`, and never list a package that MonoUI does not query. Implicit `startActivity` calls do not need a package query; explicit package launches and launch-intent lookups do.

## Vendor matrix

| Vendor / OEM | UI and API context | Monet/theme behavior | Shizuku and ADB friction | Required handling and fallback |
| :--- | :--- | :--- | :--- | :--- |
| Google Pixel | Stock Android 12-17 (API 31-37) following the platform matrix. | `system_palette` plus legacy `accent_color` on API 31-32; `theme_style` on API 33 (MONOCHROMATIC -> SPRITZ, accent_color removed); native `MONOCHROMATIC` on API 34+; themed icons opt-in API 33-35, auto-generated Android 16 QPR2+ and API 37. | Shizuku works with Wireless debugging; Play Store present. | Tier via live `ApiCapabilities`; use `MediaStore.ACTION_PICK_IMAGES` at API 33+ with `ACTION_OPEN_DOCUMENT` fallback; no Pixel-only feature branches. |
| Motorola (Hello UI) | One supported OEM family among many; Hello UI Settings and color palette surface. | Uses `theme_customization_overlay_packages` JSON through live `ThemeEngine` / `ThemeJsonMerger.mergeForApi` tier rules; preserve unrelated OEM keys such as `font`, `adaptive_icon_shape`, nested values. | Shizuku via Wireless debugging works on supported builds; `WRITE_SECURE_SETTINGS` still requires the on-device grant or ADB. | Preserve the 4-arg `ThemeJsonMerger` compatibility tests and tier tests; preserve unknown keys; use `Theme.DeviceDefault.DayNight`; OEM shortcut order from `OemProfile`; fall back to ADB command from `OnboardingView.ADB_COMMAND` if Shizuku is stopped. |
| Samsung One UI 6 / 7 / 8 / 8.5+ | One UI Wallpaper and style, including Color Palette. Samsung can ignore or rewrite AOSP `android.theme.customization.*` values. | Color Palette is user-facing; do not promise that writing `theme_customization_overlay_packages` changes Samsung theme colors. `OemProfile` returns the truthful Color Palette / Dual Messenger compatibility note. Dual Messenger quirk: creating or changing Dual Messenger can revert Color Palette to the default palette. | Battery/background management may kill Shizuku; One UI Auto Blocker can interfere with sideload/ADB installs; Wireless debugging may be restricted on some builds. | After any Dual Messenger setup or change, re-apply and verify Color Palette in Settings, Wallpaper and style, Color palette. Use Play Store or temporarily disable Auto Blocker for ADB installs. Treat AOSP JSON writes as unverified until visually confirmed. OEM shortcuts: `com.samsung.android.app.dressroom` then `com.samsung.android.themestore`. |
| Xiaomi / Redmi / POCO HyperOS | HyperOS Settings, Developer options, security center. | Color/theme surfaces are HyperOS-specific; do not assume AOSP JSON overlay keys apply. `OemProfile` shows the HyperOS/MIUI compatibility note and Hardware Grayscale hint. | Developer options has separate `USB debugging` and `USB debugging (Security settings)`. The security-settings debug option is generally required for Shizuku/ADB permission operations and may require a signed-in Xiaomi account and SIM. HyperOS can kill Shizuku in the background. | Enable both USB debugging options, keep the screen unlocked during grant, allow Shizuku to run in the background without battery restriction. `OnboardingView` surfaces the Xiaomi Shizuku tip. If the security option stays unavailable, use the ADB command from a PC. Open `com.miui.securitycenter` only if that package is queried and listed in manifest queries. OEM shortcut order: `com.android.thememanager`, `com.miui.miwallpaper`. |
| OnePlus / OPPO / Realme (ColorOS, OxygenOS, Realme UI) | ColorOS-family Developer options and security center. | Color/theme surfaces differ from AOSP JSON; verify any theme write visually and tier OEM hints via `OemProfile` instead of forcing one vendor's keys. | Developer options includes `Disable permission monitoring` (turn permission monitoring off) which is commonly required so Shizuku or `pm grant` is not blocked. Wireless debugging and background startup may also be restricted. | Enable `Disable permission monitoring` together with USB debugging and Wireless debugging; restart Shizuku after changing it. `OnboardingView` surfaces the OPLUS Shizuku tip. If the toggle is missing or ineffective, use ADB `pm grant` from a PC. OEM shortcut order: `com.oplus.wallpapers`, `com.heytap.themestore`. |
| Nothing OS | AOSP-like Android releases with minimal theme customization differences. | Follow stock API 31-37 rules and keep `monochrome` layer for themed icons; do not add Nothing-only theme JSON keys. | Standard Wireless debugging and Shizuku flow; Play Store present; no known extra permission-monitoring toggle needed. | Use generic `ACTION_SET_WALLPAPER`/`Settings.ACTION_DISPLAY_SETTINGS`/`Settings.ACTION_SETTINGS` fallbacks; keep ADB grant path; OEM shortcut order: `com.nothing.wallpaper`, `com.google.android.apps.wallpaper`. |
| Vivo / iQOO (OriginOS, Funtouch OS) | OriginOS/Funtouch OS Developer options and permission manager. | Theme behavior is vendor-specific; do not promise AOSP overlay keys apply. `OemProfile` shows the Material You/Hardware Grayscale compatibility note. | Strict background and permission management can stop Shizuku; some builds expose `USB debugging (Security settings)` or permission-monitoring controls. | Enable USB debugging and any security-settings/permission-monitoring option present on the build, keep screen unlocked during grant, and exempt Shizuku from battery restrictions. If Shizuku cannot start, use the ADB fallback from a PC. OEM shortcut: `com.bbk.theme`. |

## Package queries (real packages only)

| Package name | Why it is queried | Manifest rule |
| :--- | :--- | :--- |
| `moe.shizuku.privileged.api` | Shizuku install state, launch intent, and `market://` flow (`ShizukuGranter`, `MainActivity.openShizuku`, `IconThemeEngine`). | Declared in `app/src/main/AndroidManifest.xml`; keep it. |
| `com.google.android.apps.wallpaper` | Pixel/Google/generic/Motorola/Nothing wallpaper picker shortcut lookup in `OemProfile.getStyleShortcutPackages` and `IconThemeEngine.openThemedIconSettings`. | Declared package query; keep alongside the intent query. |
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
| `com.android.settings` | Explicit Settings launch only if code checks the package or resolves an Activity. | Current fallback uses implicit `Settings.ACTION_DISPLAY_SETTINGS`/`ACTION_SETTINGS` intents, so do not add a package entry unless code queries it. |
| `com.android.vending` | Play Store package lookup only if code checks or explicitly resolves Play. | `market://details?id=moe.shizuku.privileged.api` works without listing Play; do not add unless queried. |
| `com.miui.securitycenter` | HyperOS security/permission settings explicit launch only if code resolves it. | Add only when queried; always fall back to `Settings.ACTION_SETTINGS`. |
| `com.samsung.android.themecenter` | Samsung Theme Center entry only if code resolves it. | Add only when queried; always fall back to `Settings.ACTION_SETTINGS`. |

Do not add any other package name unless it is verified on-device and actually queried by MonoUI code. Intent queries declared live: MAIN/HOME (launcher detection), SET_WALLPAPER (Photo/wallpaper fallback resolution), and PICK_IMAGES (photo picker resolution).

## Ordered intent fallback chains

### Shizuku install/open flow (mirror live `MainActivity.openShizuku`)

1. `getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api")`; if non-null, `startActivity(launch)` inside `try/catch (ActivityNotFoundException)`.
2. `new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=moe.shizuku.privileged.api"))`; `startActivity` inside `try/catch (ActivityNotFoundException)`.
3. `new Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))`; `startActivity` inside `try/catch (ActivityNotFoundException)`.
4. Final fallback: show guidance to open `shizuku.rikka.app/download` (live toast text: `Open shizuku.rikka.app/download to install Shizuku`).

### Themed icons / Icon Style fallback chain (live `IconThemeEngine.openThemedIconSettings`)

1. For each package in `OemProfile.getStyleShortcutPackages(family)` in order: try `getLaunchIntentForPackage(pkg)` with `FLAG_ACTIVITY_NEW_TASK`, then explicit `Intent(Intent.ACTION_SET_WALLPAPER).setPackage(pkg)`, catching `ActivityNotFoundException | SecurityException` at each step.
2. Generic `Intent(Intent.ACTION_SET_WALLPAPER)` (new task when context is not an Activity).
3. `Intent(Settings.ACTION_DISPLAY_SETTINGS)`.
4. Final fallback `Intent(Settings.ACTION_SETTINGS)`; never crash if every target is absent.

### OEM settings explicit intent to ACTION_SETTINGS fallback

1. If code needs a specific OEM screen and that package is queried and listed in manifest queries, call `getLaunchIntentForPackage(packageName)` and start it inside `try/catch (ActivityNotFoundException)`.
2. For generic Settings, try explicit package `new Intent(Settings.ACTION_SETTINGS).setPackage("com.android.settings")` inside `try/catch (ActivityNotFoundException)`.
3. Fallback: `new Intent(Settings.ACTION_SETTINGS)` without a package inside `try/catch (ActivityNotFoundException)`.
4. Do not hardcode unverified OEM Activity class names or components; launch intents resolve real installed components.

### Play and ADB fallbacks

1. Play Store link: `market://details?id=moe.shizuku.privileged.api`.
2. Web download: `https://shizuku.rikka.app/download/`.
3. ADB grant from a computer: `adb shell pm grant com.monoui.app android.permission.WRITE_SECURE_SETTINGS` (live `OnboardingView.ADB_COMMAND` and repo-root `verify_device.sh`).
4. If Play is absent or blocked by OEM policy, use the web download or ADB install; never block onboarding.

## Troubleshooting notes

- **Disable permission monitoring (OnePlus/OPPO/Realme, some Vivo builds):** open Developer options and turn off permission monitoring (`Disable permission monitoring`). Reboot if the toggle does not take effect, then retry Shizuku grant. If the toggle is absent, use the PC ADB grant.
- **USB debugging (Security settings) on Xiaomi/Redmi/POCO HyperOS:** enable plain `USB debugging` and `USB debugging (Security settings)`. If the security option is greyed out, sign in to a Xiaomi account, ensure a SIM is present, toggle USB debugging off/on, and retry. Keep the device unlocked while granting. On failure use PC ADB.
- **Samsung Dual Messenger revert:** enabling or modifying Dual Messenger can reset One UI Color Palette. Re-open Settings, Wallpaper and style, Color palette, re-apply the palette, and verify after Dual Messenger changes. Do not assume an AOSP JSON write survived; notify the user to re-apply if the palette reverted.
- **Shizuku stopped, uninstalled, or incompatible on Android 16/17:** live `ShizukuGranter` catches `Throwable`, reports installed/running/authorized state, and `requestGrant` fails gracefully if Shizuku is not running or version is below 10. `IconThemeEngine` reports `SHIZUKU_UNAVAILABLE` and the UI points to Open Icon Style. Never crash `MainActivity`; keep onboarding state refresh and the Advanced ADB fallback visible. Incompatibility on newer Android releases usually requires an updated Shizuku build or the ADB grant.
- **Play Store missing or install blocked:** use the `https://shizuku.rikka.app/download/` download page, or install via ADB. On Samsung One UI, Auto Blocker or similar policy may block sideloading; use Play or temporarily allow install.
- **No single-device assumptions:** live `OemProfile` classifies manufacturer/brand from `Build.MANUFACTURER`/`Build.BRAND`, and only adjusts hints and fallbacks; every feature still goes through `ApiCapabilities` and the API 31-37 matrix. Live `ThemeEngine` supports a manufacturer/brand-agnostic universal flow.
