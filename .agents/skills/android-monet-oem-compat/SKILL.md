---
name: android-monet-oem-compat
description: "Use for Android 12, 13, 14, 15, 16, 17 (API 31-37) Monet accent_color, theme_style, and MONOCHROMATIC behavior; Photo Picker and Themed Icons gating; edge-to-edge and WindowInsets; Android 16/17 600dp resizability; MainActivity Monet theme rotation, config-change, and Activity recreation; and OEM vendor quirks for Pixel, Motorola, Samsung One UI, Xiaomi/Redmi/POCO HyperOS, OnePlus/OPPO/Realme, Nothing OS, or Vivo/iQOO. Do NOT use for MonoUI dependency or APK budget checks, Shizuku AIDL/UserService hardening, or bitmap ColorMatrix math."
---

# Android 12-17 Monet and OEM Compatibility

Use before changing theme JSON, photo picker, themed icons, tile launch, edge-to-edge, or large-screen code. Read `references/api-31-37-matrix.md` for the complete API 31-37 tier table and `references/oem-quirks.md` for vendor behavior, manifest queries, intent fallbacks, and troubleshooting.

## Live baseline (v1.1.0)

- `app/build.gradle.kts`: minSdk 31 (Android 12), compileSdk 36, targetSdk 36, versionName `1.1.0`.
- `app/src/main/java/com/monoui/app/core/ThemeJsonMerger.java` has the live 4-arg signature `merge(String existingJson, String hexColor, ThemeStyle style, long timestampMillis)`. It writes `system_palette`, `theme_style`, `color_source` equal to `preset`, and `_applied_timestamp`, while preserving every unknown key verbatim. `ThemeJsonMergerTest` locks this behavior. It does not inspect `Build.VERSION.SDK_INT`.
- `MainActivity` calls `getWindow().setDecorFitsSystemWindows(false)` only when `Build.VERSION.SDK_INT` is below `Build.VERSION_CODES.VANILLA_ICE_CREAM`, always consumes `insets.getInsets(WindowInsets.Type.systemBars())` in its `setOnApplyWindowInsetsListener`, and recomputes padding non-cumulatively.
- `app/src/main/res/values/themes.xml` inherits `android:Theme.DeviceDefault.DayNight` with transparent status and navigation bars and `windowLightStatusBar=false` / `windowLightNavigationBar=false`.
- `app/src/main/res/mipmap-anydpi/ic_launcher.xml` already declares a `monochrome` layer pointing at `@drawable/ic_launcher_foreground`.
- `MonoThemeTileService` and `GrayscaleTileService` in `app/src/main/java/com/monoui/app/tiles/` guard `startActivityAndCollapse(PendingIntent)` with `Build.VERSION_CODES.UPSIDE_DOWN_CAKE`; the Intent overload is used below API 34.

## Capability tiering (planned v1.2.0)

- Planned v1.2.0 introduces pure-Java `ApiCapabilities` and `OemProfile` classes (planned v1.2.0, not present in the live tree). Do not cite them as live v1.1.0 files or classes. Keep both free of Android imports and pass `sdkInt` explicitly so JVM tests cover API 31-37.
- Any planned v1.2.0 `sdkInt`-aware overload of `ThemeJsonMerger` must take `int sdkInt` as an explicit parameter (and `targetSdk` where relevant) rather than reading `Build.VERSION.SDK_INT` inside core logic. The live 4-arg signature remains the v1.1.0 contract until deliberately changed with tests.
- Check `ApiCapabilities` before every API 33+ call or expectation (`MediaStore.ACTION_PICK_IMAGES`, themed-icon behavior) and before every API 34+ call or value (`MONOCHROMATIC` theme style, `TileService.startActivityAndCollapse(PendingIntent)`). Do not scatter device-model checks; `OemProfile` supplies vendor-specific UI hints and fallbacks with a safe AOSP default.
- Planned v1.2.0 gate contract (not present): `supportsMonochromeStyle(int sdkInt)` is true for sdkInt 34 and above; `supportsPhotoPicker(int sdkInt)` is true for sdkInt 33 and above; `supportsThemedIcons(int sdkInt)` is true for sdkInt 33 and above with opt-in semantics through API 35 and auto-generation on Android 16 QPR2+ and API 37; `usesPendingIntentTileLaunch(int sdkInt)` is true for sdkInt 34 and above; `requiresEdgeToEdge(int sdkInt, int targetSdk)` is true for sdkInt 35 and above with targetSdk 35 and above; `enforcesLargeScreenResizability(int sdkInt, int targetSdk)` is true for sdkInt 36 and above with targetSdk 36 and above.
- On API 31-33 do not emit `MONOCHROMATIC`; follow the API-tier Monet key rules in `references/api-31-37-matrix.md` and keep unknown keys plus `color_source=preset` on every tier.

## Mandatory checks before editing

- Monet JSON: preserve unknown keys (`accent_color`, `font`, `adaptive_icon_shape`, nested objects, numeric/boolean values) verbatim; never rewrite them. Write only the managed keys and keep `color_source` equal to `preset`. Use `references/api-31-37-matrix.md` to choose tier-appropriate keys and gate `MONOCHROMATIC` to API 34+.
- Photo Picker: API 31-32 use `Intent.ACTION_OPEN_DOCUMENT`; API 33+ use `MediaStore.ACTION_PICK_IMAGES` with framework fallback when unavailable. Never add `READ_MEDIA_IMAGES` or `READ_EXTERNAL_STORAGE`; rely on URI permission grants.
- Themed Icons: keep the existing `monochrome` layer; never promise a programmatic switch on API 31-32; treat API 33-35 as user opt-in, API 36 QPR2+ and API 37 as auto-generated behavior controlled by the launcher.
- TileService: keep the API 31-33 Intent overload and the API 34+ `PendingIntent` overload with `FLAG_IMMUTABLE`; preserve lock-screen `unlockAndRun` and `NEW_TASK | SINGLE_TOP | CLEAR_TOP` so an existing `MainActivity` receives `onNewIntent`.
- Edge-to-edge: always pad from `WindowInsets.Type.systemBars()` non-cumulatively; keep `setDecorFitsSystemWindows(false)` for API below 35, rely on enforcement for target 35+ (MonoUI targets 36 so Android 15, 16, and 17 enforce edge-to-edge), and keep transparent bars in `themes.xml`. Do not use deprecated status-bar color flags.
- Large screens: Android 16/17 with targetSdk 36 enforce resizability at 600dp and above; remove orientation/resizability assumptions. For new or planned v1.2.0 UI, cap content at 600dp centered (not implemented in live v1.1.0), and verify foldable/tablet layouts with the emulator/layout skills.
- Activity recreation: applying Monet settings can recreate or rotate `MainActivity`; keep `STATE_HEX`, `STATE_STYLE`, and `STATE_LAST_VALID_HEX` persistence and `onNewIntent` resync in `MainActivity.java`. Do not keep theme state only in view fields.
- OEM handling: consult `references/oem-quirks.md`. `app/src/main/AndroidManifest.xml` currently declares only `moe.shizuku.privileged.api` in its package queries; add another package only when code actually queries or resolves it, never `QUERY_ALL_PACKAGES`.
- Security baseline unchanged: no `INTERNET`, no storage or media permissions, `allowBackup="false"`, and Shizuku plus ADB fallback remain intact.

## References and verification

- `references/api-31-37-matrix.md`: complete API 31, 32, 33, 34, 35, 36, 37 table for Monet keys, Photo Picker intent, Themed Icons, TileService launch, edge-to-edge, and 600dp resizability, plus live anchors and planned gate names.
- `references/oem-quirks.md`: Pixel, Motorola, Samsung One UI, Xiaomi/Redmi/POCO HyperOS, OnePlus/OPPO/Realme, Nothing OS, and Vivo/iQOO matrix, exact package names, ordered intent fallbacks, and troubleshooting.
- Verify JVM behavior with `./gradlew :app:testDebugUnitTest` (baseline 44 tests) and `lintRelease` 0 errors / 0 warnings using JDK 17; run the zero-bloat script at `.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh` and the IPC audit at `.agents/skills/shizuku-ipc-hardening/scripts/audit_shizuku_ipc.sh` when relevant. Planned v1.2.0 capability code needs pure-JVM tests for every API 31-37 tier before device QA. Skill-only work must leave app files untouched.
