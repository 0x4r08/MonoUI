# Android 12-17 (API 31-37) Capability Matrix

Live MonoUI v2.0.0 build facts from `app/build.gradle.kts`: minSdk 31,
compileSdk 36, targetSdk 36, Java 17, versionCode 5, versionName `2.0.0`.
v2.0.0 is zero-privilege and zero-runtime-dependency: live pure-Java
`ApiCapabilities` and `OemProfile` live under
`app/src/main/java/com/monoui/app/core/`, alongside `ColorMath`, `WallpaperMath`,
`AppCatalogFilter`, `IconRenderMath`, `AppFilterParser`, `IconKnockoutMath`,
`AppCategorizer`, `CalcEvaluator`, `PinCrypto`, `HomeLayoutMath`,
`LauncherConfigModels`, `LauncherConfigStore`, `ExternalIconPackLoader`,
`WidgetHostController`, `WallpaperBlurHelper`, `MonoPreferences`, `AppCatalog`,
`IconGrayscaleRenderer`, `WallpaperEngine`, `ShortcutPinHelper`,
`SystemSettingsNavigator`, and `ThemeStyle`. Live launcher/runtime anchors are
`MainActivity`, `MonoHomeActivity`, `SnapPageLayout`, `HomePageView`,
`CategoryAppPageView`, `WidgetPageView`, `SearchCalcOverlayView`, and
`MonoLiveWallpaperService` under `app/src/main/java/com/monoui/app/`. There is
no SystemUI theme JSON writer, no Shizuku/AIDL, no Quick Settings tiles, no
AccessibilityService, and no NotificationListenerService. All twelve pure-JVM
suites with at least 120 tests lock API 31-37 behavior; release APK stays
strictly below 320000 bytes.

## Master matrix

| API / Android | Launcher and ROLE_HOME | Predictive back | Photo Picker | Themed icons and local icons | WallpaperColors hints / live wallpaper | Edge-to-edge | 600dp+ resizability |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| API 31 / Android 12 | `MonoHomeActivity` is a `CATEGORY_HOME` B&W launcher with `Theme.MonoUI.Home`, `singleTask`, `clearTaskOnLaunch`, `stateNotNeeded`, `excludeFromRecents`, favorites cap 6, searchable drawer, and 600dp centered column. `supportsRoleHome(31)` is true (API 29+); `SystemSettingsNavigator` requests `ROLE_HOME` via `RoleManager`, falling back to `ACTION_HOME_SETTINGS` then `ACTION_SETTINGS`. | `supportsPredictiveBackApi(31)` is false. There is no `OnBackInvokedCallback` registration; Home back must still never finish. Manifest sets `enableOnBackInvokedCallback="true"` for newer APIs. | `supportsSystemPhotoPicker(31)` is false. Use `Intent.ACTION_OPEN_DOCUMENT` with `image/*`; no storage or media permissions. Manifest keeps the PICK_IMAGES query for API 33+ code paths. | Platform themed icons unavailable; guidance points to built-in grayscale. `IconGrayscaleRenderer` renders uniform local grayscale icons off-main with `ColorMatrix` and a heap-budgeted `LruCache`; `IconRenderMath` supports `MONO_LIGHT`, `MONO_DARK`, `MONO_NOIR`, `TEXT_ONLY`, 48..192px, FNV-1a ids, badge contrast, Unicode-safe initials. | `supportsWallpaperColorHints(31)` is true (API 27+). `WallpaperMath.LiveColorSeed` seeds `PURE_DARK`, `SOFT_SLATE`, `WARM_ASH`, `MONO_LIGHT`; `computeLiveWallpaperHints` returns 1 (dark text) for light or 2 (dark theme) for dark backgrounds. `MonoLiveWallpaperService` static-render only, no polling loops; `clampScrimAlpha` maps 0..85 percent to 0..217 alpha. | Not enforced at API 31 (`requiresEdgeToEdge(31, 36)` false). `MainActivity` opts in below API 35 with `setDecorFitsSystemWindows(false)` and consumes `WindowInsets.Type.systemBars()` non-cumulatively; `themes.xml` keeps transparent bars. | Not target-enforced; live UI centers a max-600dp column via `UiFactory.cappedContentWidth` in both `MainActivity` and `MonoHomeActivity`. |
| API 32 / Android 12L | Same as API 31: `MonoHomeActivity`, `ROLE_HOME` supported (`supportsRoleHome(32)` true), Home/Settings fallbacks, favorites cap 6, 600dp column. | `supportsPredictiveBackApi(32)` false; Home back never finishes. | `supportsSystemPhotoPicker(32)` false; `ACTION_OPEN_DOCUMENT` only; no media/storage permissions. | Unavailable platform themed icons; same local `IconGrayscaleRenderer` styles and `ShortcutPinHelper` optional pinned shortcuts with off-main render and main-thread `requestPinShortcut`. | WallpaperColors hints true (API 27+); static live wallpaper seeds and 0..85 to 0..217 scrim clamp as API 31. | Not enforced (`requiresEdgeToEdge(32, 36)` false); opt-in insets pattern applies. | Large-screen multitasking exists in 12L but resizability is not target-enforced; 600dp centered cap applies. |
| API 33 / Android 13 | `ROLE_HOME` supported; `SystemSettingsNavigator.openDefaultHomeSettings` uses role request then `ACTION_HOME_SETTINGS` then `ACTION_SETTINGS`; `MonoHomeActivity` handles `systemBars()` plus `ime()` non-cumulatively; `SnapPageLayout` hosts Widget/Home/App pages with predictive back chain. | `supportsPredictiveBackApi(33)` true. `MonoHomeActivity` registers an `OnBackInvokedCallback` via `OnBackInvokedDispatcher` (dialogs -> Search/Calc -> Edit Mode -> Widget/App page -> Home); clean Home back is silently consumed and never calls `finish()`. No `KEYCODE_BACK` handling. | `supportsSystemPhotoPicker(33)` true; `MediaStore.ACTION_PICK_IMAGES` when resolvable with `Intent.ACTION_OPEN_DOCUMENT` fallback. Manifest declares the PICK_IMAGES intent query; never add `READ_MEDIA_IMAGES` or storage permissions. | Public themed-icon opt-in exists (`supportsThemedIcons(33)` true) and `supportsNativeMonochromeLayer(33)` true: Tier 2 reads `AdaptiveIconDrawable.getMonochrome()` only, drops background, crops optically, and tints with `PorterDuff.Mode.SRC_IN`. Adaptive icon keeps the `monochrome` layer referencing `@drawable/ic_launcher_monochrome`; `supportsAppCategory(33)` true. | WallpaperColors hints true; `MonoLiveWallpaperService.onComputeColors()` returns `WallpaperColors` with hints 1/2 and calls `notifyColorsChanged()` inside try/catch; zero animation/polling loops. `supportsRenderEffectBlur(33)` true; blur guard uses `isCrossWindowBlurEnabled()`. | Not enforced (`requiresEdgeToEdge(33, 36)` false); keep opt-in insets handling. | Not target-enforced; live 600dp centered column applies. |
| API 34 / Android 14 | `ROLE_HOME` supported; launcher role/intent fallbacks unchanged; `MonoHomeActivity` predictive back callback persists. | `supportsPredictiveBackApi(34)` true; callback registered; clean Home never finishes. | `supportsSystemPhotoPicker(34)` true; `ACTION_PICK_IMAGES` with `ACTION_OPEN_DOCUMENT` fallback. | `supportsThemedIcons(34)` true; launcher/user opt-in. Local B&W icons and `ShortcutPinHelper.requestPinShortcut` remain the zero-permission path; no Shizuku or overlay permission. | WallpaperColors hints true; static live wallpaper only; `IconRenderMath` cache budget clamps to 2..8 MB (heap/24), evicted on trim/destroy after clearing view bindings. | Not enforced (`requiresEdgeToEdge(34, 36)` false); opt-in insets pattern still applies. | Not target-enforced yet; 600dp centered layout and phone/tablet wallpaper bounds tests on large profiles. |
| API 35 / Android 15 | `ROLE_HOME` supported; Home role request and settings fallbacks live in `SystemSettingsNavigator`. | `supportsPredictiveBackApi(35)` true; OnBackInvokedCallback path active. | `supportsSystemPhotoPicker(35)` true; Photo Picker with Open Document fallback. | `supportsThemedIcons(35)` true (user opt-in); `supportsAutoForcedThemedIcons(35)` false. Adaptive monochrome layer and local grayscale renderer remain. | WallpaperColors hints true; live wallpaper static render only; hint bitmask 1/2 and scrim clamp 0..217 verified by `WallpaperMathTest`. | Enforced for apps targeting 35+; MonoUI targets 36, so `requiresEdgeToEdge(35, 36)` is true. `MainActivity`/`MonoHomeActivity` consume non-cumulative `WindowInsets.Type.systemBars()` (and `ime()` in Home); below 35 code opts in with `setDecorFitsSystemWindows(false)`. | Not yet enforced by the API 36 large-screen rule; 600dp adaptive layout ready and tested with emulator `wm size`/`wm density`. |
| API 36 / Android 16 | `ROLE_HOME` supported; same `MonoHomeActivity` launcher and role fallbacks; predictive back callback active (`supportsPredictiveBackApi(36)` true); `WidgetHostController` bind/config/stack lifecycles balanced. | OnBackInvokedCallback registered; `enableOnBackInvokedCallback="true"` matches platform default; never `finish()` on Home back. | `supportsSystemPhotoPicker(36)` true; Photo Picker primary, Open Document fallback. | `supportsThemedIcons(36)` true; `supportsAutoForcedThemedIcons(36)` true for Android 16 QPR2+/17 auto-generated third-party themed icons; `supportsNativeMonochromeLayer(36)` true and `AppCategorizer` maps `ApplicationInfo.category` ints plus offline rules. Keep `monochrome` adaptive layer, `IconVisualStyle` values, and `TEXT_ONLY`; no privileged toggle. | WallpaperColors hints true; static live wallpaper + optional app-private `live_bw_wallpaper.png` decoded/render off-main; `supportsRenderEffectBlur(36)` true with cross-window guard; zero polling or foreground service. | Enforced for target 35+ (target 36); non-cumulative system-bars/ime insets required, no fixed padding hacks. | Enforced for target 36+ at 600dp and above (`enforcesLargeScreenResizability(36, 36)` true); orientation/resizability restrictions ignored. Both activities cap/center at 600dp; wallpaper output preserves natural tablet aspect capped at 3840px. |
| API 37 / Android 17 | `ROLE_HOME` supported; same launcher/role fallbacks; predictive back callback active. | OnBackInvokedCallback registered; clean Home back never finishes. | `supportsSystemPhotoPicker(37)` true; Photo Picker primary with Open Document fallback. | `supportsThemedIcons(37)` true and `supportsAutoForcedThemedIcons(37)` true; auto-generation continues. Local grayscale renderer and monochrome layer remain. | WallpaperColors hints true (API 27+ contract); static live wallpaper only; seed/hint/scrim constants remain locked by `WallpaperMathTest`. | Enforced for target 35+ (target 36); non-cumulative insets in both activities. | 600dp+ resizability enforced with target 36+; both activities 600dp centered; test tablets/foldables. |

## OS-owned Monet key knowledge (reference only, never written)

MonoUI v2.0.0 does not write `theme_customization_overlay_packages` or any
SystemUI theme setting; there is no privileged settings permission, Shizuku
bridge, or settings JSON writer in the app. Use these OS facts only to explain
OEM behavior and avoid false promises:

- API 31-32 (Android 12/12L): AOSP SystemUI theme customization historically
  used `system_palette` plus legacy `accent_color` and did not consume
  `theme_style`; `MONOCHROMATIC` is not available there.
- API 33 (Android 13): `theme_style` becomes available; AOSP maps a monochrome
  request to `SPRITZ` rather than native `MONOCHROMATIC`, and legacy
  `accent_color` is ignored.
- API 34-37 (Android 14-17): native `MONOCHROMATIC` is available in
  `theme_style`; Samsung One UI and other OEMs can ignore or override AOSP
  values, and `accent_color` is no longer the active path.
- MonoUI's only OS-facing color influence is the optional static live wallpaper
  color seed through `WallpaperColors` hints (1 = supports dark text on a light
  background, 2 = supports dark theme on a dark background). Some OEM Monet
  engines ignore pure grey/black/white seeds and fall back to a muted blue;
  color changes often need a screen off/on cycle. `OemProfile.getLiveWallpaperColorNote`
  exposes this caveat truthfully.

## Live ApiCapabilities gates (present and tested)

`ApiCapabilities` and `OemProfile` are live pure-Java classes with zero Android
imports, explicit `sdkInt`/string arguments, and JVM tests covering API 31-37.
`ApiCapabilities.MIN_SUPPORTED_SDK = 31` and `MAX_TESTED_SDK = 37`.

| Live ApiCapabilities API | Rule | Required tests |
| :--- | :--- | :--- |
| `supportsSystemPhotoPicker(int sdkInt)` | True at API 33 and above; false at API 31-32. | Boundaries 32 false, 33 true. |
| `supportsThemedIcons(int sdkInt)` | True at API 33 and above (launcher/user opt-in at 33-35, auto-force awareness at 36+). | Boundaries 32 false, 33 true. |
| `supportsAutoForcedThemedIcons(int sdkInt)` | True at API 36 and above (Android 16 QPR2+/17 auto-generates third-party themed icons). | Boundaries 35 false, 36 true, 37 true. |
| `supportsPredictiveBackApi(int sdkInt)` | True at API 33 and above; `OnBackInvokedCallback` path in `MonoHomeActivity`. | Boundaries 32 false, 33 true. |
| `supportsWallpaperColorHints(int sdkInt)` | True at API 27 and above; always true across API 31-37. | API 26 false, API 31 true, API 37 true. |
| `supportsRoleHome(int sdkInt)` | True at API 29 and above; always true across API 31-37. | API 28 false, API 31 true, API 37 true. |
| `requiresEdgeToEdge(int sdkInt, int targetSdk)` | True when both sdkInt and targetSdk are 35+; live target 36 is enforced on API 35-37. | API 34 false, API 35 with target 35 true, API 35 with target 34 false. |
| `enforcesLargeScreenResizability(int sdkInt, int targetSdk)` | True when both sdkInt and targetSdk are 36+ at 600dp and above. | API 35 false, API 36 with target 36 true, API 37 true. |
| `supportsNativeMonochromeLayer(int sdkInt)` | True at API 33 and above; gates Tier 2 `AdaptiveIconDrawable.getMonochrome()` extraction (background discarded) before Tier 3 knockout. | Boundaries 32 false, 33 true, 37 true. |
| `supportsRenderEffectBlur(int sdkInt)` | True at API 31 and above; always true across live API 31-37; gates `RenderEffect.createBlurEffect` and cross-window blur helper. | API 30 false, API 31 true, API 37 true. |
| `supportsAppCategory(int sdkInt)` | True at API 26 and above; always true across live API 31-37; gates `ApplicationInfo.category` reads for `AppCategorizer`. | API 25 false, API 26 true, API 31 true. |
| `OemProfile` | Pure-Java vendor classification from manufacturer/brand with safe `GENERIC` default; drives ordered style packages, grayscale guidance, and honest live wallpaper color notes; never a hardcoded single-phone feature branch. | Unknown vendor falls back safely; known vendors map to `references/oem-quirks.md`. |

## v2.0.0 feature contracts across API 31-37

- **Adaptive monochrome extraction:** API 33+ (`supportsNativeMonochromeLayer`)
  reads `AdaptiveIconDrawable.getMonochrome()` only, discards `getBackground()`,
  crops transparent margins via `IconKnockoutMath.computeOpaqueBoundingBox`, and
  tints `#FFFFFF` (or `#000000` on light seeds) with `PorterDuff.Mode.SRC_IN`.
  API 31-32 or null monochrome uses Tier 3 foreground/legacy iterative
  flood-fill knockout (`IconKnockoutMath.knockoutBackgroundToAlpha`,
  non-recursive; never recursive DFS). `LEGACY_BOXED` stays explicit opt-in.
- **RenderEffect and cross-window blur:** API 31+ can apply
  `RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP)` to the
  target view; `Window.setBackgroundBlurRadius` is always guarded by
  `WindowManager.isCrossWindowBlurEnabled()` and a cross-window blur listener
  registered in `onStart()` and removed in `onStop()`. Blur radius clamps to
  0..32px through `HomeLayoutMath.clampBlurRadius`; disabled/unsupported devices
  receive a null effect and zero crash.
- **Alarm readout with zero polling:** `AlarmManager.getNextAlarmClock()` is
  read on Home layout/update and refreshed only by
  `AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED` receiver registered in
  `onStart()` and unregistered in `onStop()`/`onDestroy()`. No
  `Handler.postDelayed` polling loop, no `SCHEDULE_EXACT_ALARM` permission.
- **App categories:** `ApiCapabilities.supportsAppCategory` is true from API 26+
  (all live APIs); `AppCategorizer` maps integer `ApplicationInfo.category`
  values 0..7 to GAMES/MEDIA/COMMUNICATION/INTERNET/UTILITIES plus offline
  keyword rules, then applies user overrides and hidden-key isolation.
- **Icon-pack discovery queries:** manifest declares the ADW/Nova/Tesla/AndDoes/
  GO/OnePlus theme intent actions and the optional
  `ginlemon.iconpackstudio` package check. No `QUERY_ALL_PACKAGES`; packs load
  with `createPackageContext(pkg, 0)` and never `CONTEXT_INCLUDE_CODE`.

## Live MonoUI anchors

- `app/src/main/java/com/monoui/app/core/ApiCapabilities.java` and
  `app/src/test/java/com/monoui/app/core/ApiCapabilitiesTest.java`: pure
  capability flags, API 31-37 boundaries, no Android imports.
- `app/src/main/java/com/monoui/app/core/OemProfile.java` and
  `app/src/test/java/com/monoui/app/core/OemProfileTest.java`: pure OEM
  detection, ordered shortcut packages, grayscale guidance, live Monet caveat.
- `app/src/main/java/com/monoui/app/core/WallpaperMath.java`,
  `ColorMath.java`, and `app/src/test/java/com/monoui/app/core/WallpaperMathTest.java`:
  matrices, crop, sampling, noise, LiveColorSeed hints 1/2, scrim clamp 0..217.
- `app/src/main/java/com/monoui/app/core/AppFilterParser.java`,
  `IconKnockoutMath.java`, `AppCategorizer.java`, `CalcEvaluator.java`,
  `PinCrypto.java`, `HomeLayoutMath.java`, and `LauncherConfigModels.java`:
  zero-Android pure logic with JVM suites covering XML hardening/bounds,
  knockout flood fill, category mapping, recursive-descent calculator safety,
  salted SHA-256 PIN backoff, and preset geometry.
- `app/src/main/java/com/monoui/app/core/ExternalIconPackLoader.java`,
  `WidgetHostController.java`, `WallpaperBlurHelper.java`, and
  `LauncherConfigStore.java`: icon-pack theme discovery/fallback,
  `AppWidgetHost` lifecycle, guarded RenderEffect/cross-window blur, and
  schema-versioned JSON persistence.
- `app/src/main/java/com/monoui/app/ui/SnapPageLayout.java`,
  `HomePageView.java`, `CategoryAppPageView.java`, `WidgetPageView.java`, and
  `SearchCalcOverlayView.java`: custom horizontal snap pages (no ViewPager2),
  LEFT_RAIL/presets, categorized tabs, widget stacks, and search/calculator
  overlay.
- `app/src/main/java/com/monoui/app/core/SystemSettingsNavigator.java`:
  `ROLE_HOME` request and `ACTION_HOME_SETTINGS`/`ACTION_SETTINGS` fallback;
  Color Correction literal action behind resolve/try-catch then Accessibility,
  Display, Settings; OEM wallpaper packages then `ACTION_SET_WALLPAPER` then
  `ACTION_DISPLAY_SETTINGS`; `ACTION_CHANGE_LIVE_WALLPAPER` plus
  `EXTRA_LIVE_WALLPAPER_COMPONENT` then `ACTION_LIVE_WALLPAPER_CHOOSER` then
  `ACTION_SET_WALLPAPER`; App Info details settings.
- `app/src/main/java/com/monoui/app/MainActivity.java` and
  `MonoHomeActivity.java`: 600dp centered layout, non-cumulative insets, state
  preservation across rotation/recreation, predictive-back callback chain in
  `MonoHomeActivity`, `LEFT_RAIL` default and presets, categorized pages,
  folders, hidden PIN tab, widget host lifecycle, alarm receiver registration,
  blur listener cleanup.
- `app/src/main/java/com/monoui/app/wallpaper/MonoLiveWallpaperService.java`:
  `BIND_WALLPAPER` static renderer, zero polling/animation loops,
  `onComputeColors()` `WallpaperColors` hints, `notifyColorsChanged()` in
  try/catch, Canvas unlock and bitmap recycle in `finally`.
- `app/src/main/java/com/monoui/app/core/IconGrayscaleRenderer.java` and
  `IconRenderMath.java`: off-main 3-tier transparent icon rendering with bounded
  executor, LruCache 2..8 MB budget, `IconVisualStyle` values (FRAMELESS_AUTO,
  EXTERNAL_PACK, NOIR_GLYPH, LEGACY_BOXED, TEXT_ONLY) and `IconShape` values
  (FRAMELESS, CIRCLE, SQUIRCLE, ROUNDED), shortcut id, badge contrast,
  Unicode-safe initial.
- `app/src/main/res/values/themes.xml`: `android:Theme.DeviceDefault.DayNight`,
  transparent status/navigation bars; `Theme.MonoUI.Home` for the HOME launcher.
- `app/src/main/res/mipmap-anydpi/ic_launcher.xml`: adaptive icon with
  `monochrome` layer referencing `@drawable/ic_launcher_monochrome`;
  `app/src/main/res/xml/mono_live_wallpaper.xml`: wallpaper service metadata.
