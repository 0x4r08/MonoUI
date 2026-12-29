---
name: android-monet-oem-compat
description: "Use for Android 12, 13, 14, 15, 16, 17 (API 31-37) capability tiering, accent_color/theme_style/MONOCHROMATIC OS behavior, ROLE_HOME, predictive back with OnBackInvokedDispatcher, Photo Picker gating, edge-to-edge and WindowInsets, Android 16/17 600dp resizability, WallpaperColors hints and static live wallpaper, Color Correction fallbacks, MainActivity Monet theme rotation, config-change, and Activity recreation, and OEM vendor quirks for Pixel, Motorola, Samsung One UI, Xiaomi/Redmi/POCO HyperOS, OnePlus/OPPO/Realme, Nothing OS, or Vivo/iQOO. Do NOT use for MonoUI dependency or APK/AAB budget checks, Play Store permission audits, or bitmap ColorMatrix math."
---

# Android 12-17 Capability Tiering and OEM Compatibility

Use before changing API-gated code, launcher/role flows, Photo Picker,
predictive back, edge-to-edge insets, large-screen layout, live wallpaper color
hints, settings navigation, or OEM guidance. Read
`references/api-31-37-matrix.md` for the complete API 31-37 tier table and
`references/oem-quirks.md` for vendor behavior, manifest queries, intent
fallbacks, and troubleshooting.

## Live v1.3.0 zero-privilege baseline

- `app/build.gradle.kts`: minSdk 31 (Android 12), compileSdk 36, targetSdk 36,
  Java 17, versionCode 4, versionName `1.3.0`.
- Live pure-Java `ApiCapabilities`
  (`app/src/main/java/com/monoui/app/core/ApiCapabilities.java`) and
  `OemProfile` (same package) have zero Android imports and take explicit
  `sdkInt`/strings. Live tests: `ApiCapabilitiesTest` (5) and `OemProfileTest`
  (9) inside the 75-test six-suite JVM baseline.
- `ApiCapabilities` exposes `MIN_SUPPORTED_SDK = 31`,
  `MAX_TESTED_SDK = 37`, `supportsSystemPhotoPicker`, `supportsThemedIcons`,
  `supportsAutoForcedThemedIcons`, `supportsPredictiveBackApi`,
  `supportsWallpaperColorHints`, `supportsRoleHome`, `requiresEdgeToEdge`, and
  `enforcesLargeScreenResizability`.
- v1.3.0 is Play-safe and zero-privilege: it does **not** write SystemUI theme
  JSON (`theme_customization_overlay_packages`), does not use Shizuku,
  privileged settings permissions, AIDL, or Quick Settings tiles. The
  `accent_color`/`theme_style`/`MONOCHROMATIC` facts in the matrix explain
  OS-owned behavior and OEM troubleshooting only; never add a live writer or
  claim MonoUI applies those keys.
- Optional static-render live wallpaper seeds system palette hints through
  `WallpaperMath.LiveColorSeed` and `WallpaperMath.computeLiveWallpaperHints`.
  WallpaperColors hints exist from API 27 and are always available on API 31-37.
  `MonoLiveWallpaperService` has zero polling or animation loops and exposes
  custom `WallpaperColors` via `onComputeColors()` plus `notifyColorsChanged()`
  inside try/catch.
- `MainActivity` (Studio Hub) and `MonoHomeActivity` apply
  `WindowInsets.Type.systemBars()` non-cumulatively, center a max-600dp column
  through `UiFactory.cappedContentWidth(...)`, and keep transparent bars in
  `app/src/main/res/values/themes.xml`. `MonoHomeActivity` handles
  `systemBars() | ime()` insets non-cumulatively.
- `MonoHomeActivity` is the B&W `CATEGORY_HOME` launcher: `Theme.MonoUI.Home`,
  `singleTask`, `clearTaskOnLaunch`, `stateNotNeeded`, `excludeFromRecents`, and
  a 600dp centered layout. It registers an API 33+ `OnBackInvokedCallback`
  through `OnBackInvokedDispatcher` to close the drawer/clear search, never
  finishes on Home back, and avoids `KEYCODE_BACK` handling. Manifest sets
  `enableOnBackInvokedCallback="true"`.
- `SystemSettingsNavigator` opens built-in settings without restricted
  permissions: `ROLE_HOME` request via `RoleManager` with Home/Settings
  fallbacks, Color Correction with resolve/try-catch fallbacks, OEM wallpaper and
  style shortcuts, live wallpaper picker, and App Info.
- `app/src/main/res/mipmap-anydpi/ic_launcher.xml` declares a `monochrome` layer
  pointing at `@drawable/ic_launcher_monochrome`. Local B&W icon rendering uses
  `IconGrayscaleRenderer`/`IconRenderMath` styles (`MONO_LIGHT`, `MONO_DARK`,
  `MONO_NOIR`, `TEXT_ONLY`) and optional pinned shortcuts through
  `ShortcutPinHelper`; there is no Shizuku themed-icon toggle.

## Mandatory checks before editing

- Capability gates: check `ApiCapabilities` before API 33+ Photo Picker or
  themed-icon behavior and before API 33+ predictive back; check
  `requiresEdgeToEdge`/`enforcesLargeScreenResizability` for API 35/36 policies.
  Do not scatter device-model checks; `OemProfile` supplies vendor hints and
  fallbacks with a safe `GENERIC` default.
- Launcher and Home role: resolve current HOME via `RoleManager.isRoleHeld` or
  `PackageManager.resolveActivity(MAIN/HOME)`, request the role with
  `createRequestRoleIntent(ROLE_HOME)` when available, then fall back to
  `Settings.ACTION_HOME_SETTINGS` and `Settings.ACTION_SETTINGS`. Never crash if
  a settings screen is absent; every start catches
  `ActivityNotFoundException`/`SecurityException`.
- Photo Picker: API 31-32 use `Intent.ACTION_OPEN_DOCUMENT`; API 33+ use
  `MediaStore.ACTION_PICK_IMAGES` with framework fallback when unresolved,
  guarded by `Build.VERSION.SDK_INT >= TIRAMISU` and
  `ApiCapabilities.supportsSystemPhotoPicker`. Manifest declares the
  PICK_IMAGES intent query; never add `READ_MEDIA_IMAGES`,
  `READ_EXTERNAL_STORAGE`, or `WRITE_EXTERNAL_STORAGE`; rely on URI grants.
- Predictive back: API 33+ (`supportsPredictiveBackApi`) registers
  `OnBackInvokedCallback`; keep `enableOnBackInvokedCallback="true"`. Do not add
  `KEYCODE_BACK` handling, and never call `finish()` from Home back.
- Edge-to-edge and insets: consume `WindowInsets.Type.systemBars()` (and
  `ime()` in MonoHomeActivity) non-cumulatively. Target 36 means Android 15-17
  enforce edge-to-edge (`requiresEdgeToEdge(sdk, 36)` true at 35+); below API 35
  the window opts in with `setDecorFitsSystemWindows(false)`. Keep transparent
  bars in `themes.xml` and avoid deprecated status-bar color flags.
- Large screens: Android 16/17 with targetSdk 36 enforce resizability at 600dp
  and above (`enforcesLargeScreenResizability` true at 36+). Cap and center
  content at 600dp in both `MainActivity` and `MonoHomeActivity`; preserve
  tablet/foldable wallpaper aspect while phone output normalizes to portrait.
  Verify foldable/tablet layouts with the emulator/layout skills.
- Live wallpaper hints: `WallpaperMath.computeLiveWallpaperHints(darkBackground)`
  returns `HINT_SUPPORTS_DARK_TEXT = 1` for a light background and
  `HINT_SUPPORTS_DARK_THEME = 2` for a dark background. `clampScrimAlpha`
  clamps scrim percent to 0..85 and maps it to ARGB black alpha 0..217. Keep
  `MonoLiveWallpaperService` static-render only, decode/render off-main, and
  unlock Canvas plus recycle bitmaps in `finally`.
- Color Correction and grayscale: `SystemSettingsNavigator` tries the literal
  `com.android.settings.ACCESSIBILITY_COLOR_SPACE_SETTINGS` only behind
  `resolveActivity` plus try/catch, then `ACTION_ACCESSIBILITY_SETTINGS`,
  `ACTION_DISPLAY_SETTINGS`, and `ACTION_SETTINGS`. `OemProfile.getGrayscaleGuidance`
  provides vendor paths; MonoUI never ships an AccessibilityService or writes
  display daltonizer settings.
- Wallpaper and style shortcuts: iterate `OemProfile.getStyleShortcutPackages`
  in order (launch intent, then explicit `ACTION_SET_WALLPAPER` with package
  when resolvable), then generic `ACTION_SET_WALLPAPER`, then
  `ACTION_DISPLAY_SETTINGS`, then `ACTION_SETTINGS`. Manifest package queries
  must exactly match packages that live code queries (see `references/oem-quirks.md`);
  never add `QUERY_ALL_PACKAGES` or an unqueried package.
- Live Monet caveat: some OEM Monet engines ignore pure grey/black/white
  WallpaperColors seeds and fall back to muted blue; color changes often need a
  screen off/on cycle. `OemProfile.getLiveWallpaperColorNote` states this
  truthfully per vendor. Never promise theme JSON writes or exact palette
  results.
- Security baseline: `app/src/main/AndroidManifest.xml` requests only
  install-time `SET_WALLPAPER`, keeps `allowBackup="false"`, has zero internet,
  storage, media, Shizuku, Accessibility, tile, or foreground-service
  permissions, and no privileged shell execution.

## References and verification

- `references/api-31-37-matrix.md`: API 31-37 matrix for launcher/ROLE_HOME,
  predictive back, Photo Picker, themed icons, WallpaperColors hints and static
  live wallpaper, edge-to-edge, 600dp resizability, OS-owned Monet key facts,
  live anchors, and `ApiCapabilities` gates.
- `references/oem-quirks.md`: Pixel, Motorola, Samsung One UI, Xiaomi/Redmi/POCO
  HyperOS, OnePlus/OPPO/Realme, Nothing OS, and Vivo/iQOO matrix, manifest query
  justification, ordered intent fallbacks, and troubleshooting.
- Verify JVM behavior with `./gradlew :app:testDebugUnitTest` (75 tests across
  six suites, 0 skipped) and `lintRelease` 0 errors / 0 warnings using JDK 17;
  run `.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh`, the
  Play audit at
  `.agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh`,
  and `./scripts/verify_device.sh --self-test` when relevant. Capability/OEM
  code needs pure-JVM tests for every API 31-37 tier before device QA.
  Skill-only work must leave app files untouched.
