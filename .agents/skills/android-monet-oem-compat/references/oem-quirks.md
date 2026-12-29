# OEM Quirks, Package Queries, and Intent Fallbacks

Live MonoUI v1.1.0 manifest (`app/src/main/AndroidManifest.xml`) declares only `moe.shizuku.privileged.api` in its package queries. Keep that as the baseline. Add a package query only when production code actually queries or resolves that package through `PackageManager` (`getLaunchIntentForPackage`, `resolveActivity`, `queryIntentActivities`, `getPackageInfo`). Never add `QUERY_ALL_PACKAGES`, and never list a package that MonoUI does not query. Implicit `startActivity` calls do not need a package query; explicit package launches and launch-intent lookups do.

## Vendor matrix

| Vendor / OEM | UI and API context | Monet/theme behavior | Shizuku and ADB friction | Required handling and fallback |
| :--- | :--- | :--- | :--- | :--- |
| Google Pixel | Stock Android 12-17 (API 31-37) following the platform matrix. | `system_palette`, `accent_color`, `theme_style` per API tier; `MONOCHROMATIC` gated to API 34+; themed icons opt-in API 33-35, auto-generated Android 16 QPR2+ and API 37. | Shizuku works with Wireless debugging; Play Store present. | Tier via planned v1.2.0 `ApiCapabilities`; use `MediaStore.ACTION_PICK_IMAGES` at API 33+ with `ACTION_OPEN_DOCUMENT` fallback; no Pixel-only feature branches. |
| Motorola (Hello UI, Moto G37 Power) | Live MonoUI target; Hello UI Settings and color palette surface. | Uses `theme_customization_overlay_packages` JSON with `system_palette`, `theme_style`, and `color_source=preset` (live `ThemeEngine` / `ThemeJsonMerger`). Preserve unknown keys such as `accent_color`, `font`, `adaptive_icon_shape`. | Shizuku via Wireless debugging works on supported builds; `WRITE_SECURE_SETTINGS` still requires the on-device grant or ADB. | Keep the 4-arg `ThemeJsonMerger` tests green; preserve unknown keys; use `Theme.DeviceDefault.DayNight`; fall back to ADB command from `OnboardingView.ADB_COMMAND` if Shizuku is stopped. |
| Samsung One UI 6 / 7 / 8 / 8.5+ | One UI Wallpaper and style, including Color Palette. Samsung can ignore or rewrite AOSP `android.theme.customization.*` values. | Color Palette is user-facing; do not promise that writing `theme_customization_overlay_packages` changes Samsung theme colors. Dual Messenger quirk: creating or changing Dual Messenger can revert Color Palette to the default palette. | Battery/background management may kill Shizuku; One UI Auto Blocker can interfere with sideload/ADB installs; Wireless debugging may be restricted on some builds. | After any Dual Messenger setup or change, re-apply and verify Color Palette in Settings, Wallpaper and style, Color palette. Use Play Store or temporarily disable Auto Blocker for ADB installs. Treat AOSP JSON writes as unverified until visually confirmed. |
| Xiaomi / Redmi / POCO HyperOS | HyperOS Settings, Developer options, security center. | Color/theme surfaces are HyperOS-specific; do not assume AOSP JSON overlay keys apply. | Developer options has separate `USB debugging` and `USB debugging (Security settings)`. The security-settings debug option is generally required for Shizuku/ADB permission operations and may require a signed-in Xiaomi account and SIM. HyperOS can kill Shizuku in the background. | Enable both USB debugging options, keep the screen unlocked during grant, allow Shizuku to run in the background without battery restriction. If the security option stays unavailable, use the ADB command from a PC. Open `com.miui.securitycenter` only if that package is queried and listed in manifest queries. |
| OnePlus / OPPO / Realme (ColorOS, OxygenOS, Realme UI) | ColorOS-family Developer options and security center. | Color/theme surfaces differ from AOSP JSON; verify any theme write visually and tier OEM hints instead of forcing Motorola keys. | Developer options includes `Disable permission monitoring` (turn permission monitoring off) which is commonly required so Shizuku or `pm grant` is not blocked. Wireless debugging and background startup may also be restricted. | Enable `Disable permission monitoring` together with USB debugging and Wireless debugging; restart Shizuku after changing it. If the toggle is missing or ineffective, use ADB `pm grant` from a PC. |
| Nothing OS | AOSP-like Android releases with minimal theme customization differences. | Follow stock API 31-37 rules and keep `monochrome` layer for themed icons; do not add Nothing-only theme JSON keys. | Standard Wireless debugging and Shizuku flow; Play Store present; no known extra permission-monitoring toggle needed. | Use standard `Intent(Settings.ACTION_SETTINGS)` fallback; keep ADB grant path; do not query Nothing-specific packages unless code actually resolves them. |
| Vivo / iQOO (OriginOS, Funtouch OS) | OriginOS/Funtouch OS Developer options and permission manager. | Theme behavior is vendor-specific; do not promise AOSP overlay keys apply. | Strict background and permission management can stop Shizuku; some builds expose `USB debugging (Security settings)` or permission-monitoring controls. | Enable USB debugging and any security-settings/permission-monitoring option present on the build, keep screen unlocked during grant, and exempt Shizuku from battery restrictions. If Shizuku cannot start, use the ADB fallback from a PC. |

## Package queries (real packages only)

| Package name | Why it might be queried | Manifest rule |
| :--- | :--- | :--- |
| `moe.shizuku.privileged.api` | Shizuku launch intent, install state, and `market://` flow (live `ShizukuGranter.SHIZUKU_PACKAGE` and `MainActivity.openShizuku`). | Already declared in `app/src/main/AndroidManifest.xml`; keep it. |
| `com.android.settings` | Explicit Settings launch when code checks the package or resolves an Activity. | Add a `package` entry in manifest queries only if code calls `getLaunchIntentForPackage`, `resolveActivity`, or another PackageManager query for it. `Intent(Settings.ACTION_SETTINGS)` without an explicit package needs no query. |
| `com.android.vending` | Play Store package lookup if code checks or explicitly resolves Play. | Add only when queried; `market://details?id=moe.shizuku.privileged.api` works without listing Play. |
| `com.google.android.apps.wallpaper` | Pixel wallpaper picker explicit launch if code resolves or queries it. | Add only when queried; always fall back to `Settings.ACTION_SETTINGS`. |
| `com.miui.securitycenter` | HyperOS security/permission settings explicit launch if code resolves or queries it. | Add only when queried; always fall back to `Settings.ACTION_SETTINGS`. |
| `com.samsung.android.themecenter` | Samsung Theme Center entry if code resolves or queries it. | Add only when queried; always fall back to `Settings.ACTION_SETTINGS`. |

Do not add any other package name unless it is verified on-device and actually queried by MonoUI code.

## Ordered intent fallback chains

### Shizuku install/open flow (mirror live `MainActivity.openShizuku`)

1. `getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api")`; if non-null, `startActivity(launch)` inside `try/catch (ActivityNotFoundException)`.
2. `new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=moe.shizuku.privileged.api"))`; `startActivity` inside `try/catch (ActivityNotFoundException)`.
3. `new Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))`; `startActivity` inside `try/catch (ActivityNotFoundException)`.
4. Final fallback: show guidance to open `shizuku.rikka.app/download` (live toast text: `Open shizuku.rikka.app/download to install Shizuku`).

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
- **Shizuku stopped, uninstalled, or incompatible on Android 16/17:** live `ShizukuGranter` catches `Throwable`, reports installed/running/authorized state, and `requestGrant` fails gracefully if Shizuku is not running or version is below 10. Never crash `MainActivity`; keep the onboarding state refresh and the Advanced ADB fallback visible. Incompatibility on newer Android releases usually requires an updated Shizuku build or the ADB grant.
- **Play Store missing or install blocked:** use the `https://shizuku.rikka.app/download/` download page, or install via ADB. On Samsung One UI, Auto Blocker or similar policy may block sideloading; use Play or temporarily allow install.
- **No single-device assumptions:** planned v1.2.0 `OemProfile` classifies manufacturer/brand and only adjusts hints/fallbacks; every feature still goes through `ApiCapabilities` and the API 31-37 matrix. Live v1.1.0 has no `OemProfile` class.
