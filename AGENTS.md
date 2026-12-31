# MonoUI Agent Contract (v2.0.0)

MonoUI (`com.monoui.app`) is an ultra-lightweight offline Black & White Home
Launcher + Wallpaper Studio with a 3-tier frameless transparent icon pipeline and
a lightweight Smart Launcher 6 Pro replica: zero Shizuku, zero root, zero
Accessibility services, zero runtime dependencies, and Play Store-aligned minimal
permissions. Read this file first, then load the exact skill from
`.agents/skills/`.

## Non-negotiable architecture invariants

- **Pure Java 17 + Android Framework SDK.** No Kotlin, no Jetpack/Compose, no
  XML layouts (`app/src/main/res/layout/` is forbidden). Build UI
  programmatically using `UiFactory.dp()`/`UiFactory.sp()` (no raw pixel
  literals) and >= 48dp touch targets. XML is limited to `AndroidManifest.xml`,
  `res/values/themes.xml`, vector drawables in `res/drawable/`,
  `res/mipmap-anydpi/ic_launcher.xml`, and `res/xml/mono_live_wallpaper.xml`
  (required by the `WallpaperService` metadata contract).
- **Zero runtime dependencies (full purity).** `app/build.gradle.kts` has ZERO
  `implementation`, `api`, or `compileOnly` dependencies and `aidl = false`.
  Only `testImplementation("junit:junit:4.13.2")` and
  `testImplementation("org.json:json:20240303")` are permitted. Never add
  appcompat, activity, material, exifinterface, Kotlin stdlib, Glide, Coil,
  Gson, ViewPager2, or any other runtime artifact.
- **Budgets.** Release APK must stay strictly < 320000 bytes (v1.3.0 reference
  123998 bytes; v2.0.0 target 180000-260000 bytes); `bundleRelease` must build
  `app/build/outputs/bundle/release/app-release.aab`; all twelve pure-JVM test
  suites stay green with 0 skipped and 0 failures (183 live tests at v2.0.0
  baseline; gate floor >= 120); `lintRelease` stays 0 errors / 0 warnings.
- **Version reach.** Live build is minSdk 31 (Android 12), compile/targetSdk 36,
  Java 17, versionCode 5 / versionName "2.0.0". v2.0.0 supports API 31-37
  (Android 12-17) on phones, foldables, and tablets via pure-Java
  `ApiCapabilities`/`OemProfile`/`WallpaperMath`/`HomeLayoutMath` tiering and
  OEM guidance; never hardcode one phone model. `ApiCapabilities` gates include
  `supportsNativeMonochromeLayer` (API 33+), `supportsRenderEffectBlur`
  (API 31+), and `supportsAppCategory` (API 26+).
- **3-tier frameless transparent icon pipeline.** Zero bundled icon packs.
  - Tier 1: `ExternalIconPackLoader` discovers installed icon packs (including
    Icon Pack Studio exports such as `Everywhere Transparently`) via manifest
    `<queries>` theme intents (ADW/Nova/Tesla/AndDoes/GO/OnePlus + only
    `ginlemon.iconpackstudio` package check), loads `appfilter.xml` from
    `res/xml/` (via `XmlPullParser` + `AppFilterParser.AppFilterBuilder`),
    `res/raw/`, or `assets/` via XXE-hardened bounded pure-Java
    `AppFilterParser` (2 MB stream cap, 30000 item cap, validated drawables),
    and opens the pack with `createPackageContext(pkg, 0)` (NEVER
    `CONTEXT_INCLUDE_CODE`). Handles `iconback`/`iconmask`/`iconupon`/`scale`
    fallback and dynamic calendar day icons. Uninstall/update falls back
    seamlessly to `FRAMELESS_AUTO` without losing slots.
  - Tier 2 (API 33+): `IconGrayscaleRenderer` extracts
    `AdaptiveIconDrawable.getMonochrome()` only (background discarded), crops
    transparent margins via `IconKnockoutMath.computeOpaqueBoundingBox`, and
    tints with `PorterDuff.Mode.SRC_IN` to `#FFFFFF` (or `#000000` on light
    wallpaper seeds).
  - Tier 3 (API 31-37): extracts `AdaptiveIconDrawable.getForeground()` only or
    renders legacy drawable, iteratively knocks out corner/edge-matched plate
    color to alpha (`IconKnockoutMath.knockoutBackgroundToAlpha`, non-recursive
    flood fill), converts luminance to alpha-masked monochrome glyph, and
    optically centers using `computeOpticalDrawScale`. `LEGACY_BOXED` remains an
    explicit opt-in for dense artwork icons.
  - `IconGrayscaleRenderer` renders off-main on a bounded executor (2 threads,
    shutdown on destroy), uses heap-budgeted `LruCache` keyed by component +
    style + pack + tint + shape + px + day, never recycles cached/attached
    bitmaps, clears ImageView bindings before eviction on
    `onTrimMemory`/`onDestroy`.
- **Smart Launcher 6 Pro replica.** `MonoHomeActivity` (`CATEGORY_HOME`,
  `Theme.MonoUI.Home`, singleTask, clearTaskOnLaunch, stateNotNeeded,
  excludeFromRecents) hosts a custom pure-Java `SnapPageLayout` (no ViewPager2,
  no AndroidX): optional Widget Page + Home Page + Auto-Categorized App Page.
  `HomePageView` defaults to `LEFT_RAIL` (top optional weather widget slot,
  thin large `TextClock`, date line, `AlarmManager.getNextAlarmClock()` line
  refreshed only via `ACTION_NEXT_ALARM_CLOCK_CHANGED`, vertical left rail up to
  7 icons + bottom 2x5 thumb grid + search pill) with `CLASSIC_GRID`,
  `BOTTOM_CLUSTER`, and `FLOWER_ARCH` presets from pure `HomeLayoutMath`.
  `CategoryAppPageView` provides the 6 SL6 categories (`Communication`,
  `Internet`, `Games`, `Media`, `Utilities`, `Settings`) plus custom categories,
  `All`, and PIN-gated `Hidden` using pure `AppCategorizer` heuristics/overrides.
  `WidgetHostController` owns `AppWidgetHost` with fixed `HOST_ID`, balanced
  `startListening`/`stopListening`, bind/configure flows, header widget, Widget
  Page stacks, and popup widgets, deleting leaked IDs on cancel/failure.
  `SearchCalcOverlayView` combines ranked search with pure recursive-descent
  `CalcEvaluator` (no ScriptEngine/reflection). `PinCrypto` uses 16-byte
  `SecureRandom` salt + 10000-round SHA-256 + `MessageDigest.isEqual` +
  exponential lockout backoff and never stores/logs plaintext PIN digits.
  `LauncherConfigStore` persists schema-versioned fault-tolerant JSON in
  `MODE_PRIVATE` SharedPreferences and migrates v1.3.0 `favorite_keys` into
  initial `LEFT_RAIL` slots. `WallpaperBlurHelper` applies API 31+ `RenderEffect`
  and guards `Window.setBackgroundBlurRadius` with
  `WindowManager.isCrossWindowBlurEnabled()`. App page supports folders,
  double-tap secondary app/popup widget, long-press actions, Ultra Immersive,
  and predictive back that never finishes Home.
- **Preserved v1.3.0 strengths.** B&W Wallpaper Studio (`WallpaperEngine`
  software `ImageDecoder` + `ColorMatrix` photo pipeline, procedural AMOLED
  styles, atomic app-private `live_bw_wallpaper.png` export),
  `MonoLiveWallpaperService` static renderer with `onComputeColors()` and
  `notifyColorsChanged()`, `ShortcutPinHelper` using the frameless renderer,
  `SystemSettingsNavigator` (ROLE_HOME, Color Correction, Wallpaper & Style,
  App Info, safe implicit IPS/Play intents), `OemProfile`, `ColorMath`, and
  `WallpaperMath` pure-JVM anchors.
- **Security & Play safety.** Manifest requests ONLY
  `android.permission.SET_WALLPAPER`, keeps `allowBackup="false"` and
  `enableOnBackInvokedCallback="true"`, declares queries for MAIN/LAUNCHER,
  MAIN/HOME, SET_WALLPAPER, PICK_IMAGES, standard icon-pack theme intents,
  `ginlemon.iconpackstudio` (only for installed-state check), and OEM packages
  actually queried by live code; never `QUERY_ALL_PACKAGES`. Zero Shizuku, zero
  privileged code, zero AccessibilityService, zero
  NotificationListenerService, zero exact-alarm/location/foreground-service
  permissions, zero `CONTEXT_INCLUDE_CODE`, zero shell execution
  (`Runtime.exec`, `ProcessBuilder`, `sh -c`), and XXE-hardened XML parsing.
  Forbidden permissions include INTERNET, WRITE_SECURE_SETTINGS,
  moe.shizuku.manager.permission.API_V23, QUERY_ALL_PACKAGES,
  BIND_ACCESSIBILITY_SERVICE, BIND_NOTIFICATION_LISTENER_SERVICE,
  SCHEDULE_EXACT_ALARM, ACCESS_COARSE_LOCATION/ACCESS_FINE_LOCATION,
  READ_MEDIA_IMAGES/READ_EXTERNAL_STORAGE/WRITE_EXTERNAL_STORAGE,
  REQUEST_DELETE_PACKAGES, RECEIVE_BOOT_COMPLETED, and foreground-service
  permissions.
  `.agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh`
  enforces this fail-closed on source and merged APK/AAB permissions.
- **Release signing.** `app/build.gradle.kts` resolves release signing from
  `MONOUI_KEYSTORE_PATH`/`MONOUI_KEYSTORE_PASSWORD`/`MONO_KEY_ALIAS`/
  `MONOUI_KEY_PASSWORD` env vars first, then `MONOUI_KEYSTORE_PROPS` or root
  `keystore.properties`; `-PrequireReleaseSigning=true` throws a
  `GradleException` when no valid keystore/file exists (fail closed), while
  builds without that flag fall back to debug signing. Never commit `*.jks`,
  `*.keystore`, `keystore.properties`, or `*.pk8`; never read, print, or commit
  keystore passwords or private keys.
- **Lifecycle.** `MainActivity` (Studio Hub) preserves wallpaper
  filter/style/target/URI/mode, icon style/pack/shape/scale, layout
  preset/blur/scrim/immersive/gesture settings, live color seed, and auto-launch
  state across rotation/recreation, applies `WindowInsets.Type.systemBars()`
  non-cumulatively, centers a max-600dp column via
  `UiFactory.cappedContentWidth`, and clears/recycles cached preview bitmaps
  after clearing view bindings in `onDestroy()`. `MonoHomeActivity` handles
  `systemBars() | ime()` insets non-cumulatively, registers an API 33+
  `OnBackInvokedCallback` (closes dialogs -> closes Search/Calc -> exits Edit
  Mode -> returns from Widget/App page to Home -> consumes silently on clean
  Home and never calls `finish()`), avoids `KEYCODE_BACK` handling, clears
  ImageView bindings before evicting the icon cache, and deregisters
  `LauncherApps.Callback`, `ACTION_NEXT_ALARM_CLOCK_CHANGED` receiver,
  preferences listeners, back callbacks, blur listeners, and executors in
  `onDestroy()`. `MonoLiveWallpaperService` has zero polling or animation loops
  and always unlocks its Canvas and recycles temp bitmaps in `finally`.
- **Project layout.** Pure-JVM logic + engines in
  `app/src/main/java/com/monoui/app/core/`, Home launcher `.../MonoHomeActivity.java`,
  Studio hub `.../MainActivity.java`, live wallpaper
  `.../wallpaper/MonoLiveWallpaperService.java`, UI views `.../ui/`; R8 rules in
  `app/proguard-rules.pro` keep only MainActivity, MonoHomeActivity, and
  MonoLiveWallpaperService lifecycle entry points.

## Skill routing table (canonical source: `.agents/skills/`)

| Task type | Load this skill |
| :--- | :--- |
| Any MonoUI feature, Java/UI change, forbidden library request (Material3/Compose/XML), APK/AAB size or dependency regression, launcher/rotation crash | `.agents/skills/monoui-zero-bloat-java/SKILL.md` |
| Play Store permissions/policy, zero-Shizuku/UPI-safe audit, merged APK/AAB permission dump, manifest/Gradle purity, XXE/PIN crypto checks | `.agents/skills/play-store-zero-priv-security/SKILL.md` |
| Android 12-17 (API 31-37) tiers, ROLE_HOME, predictive back, Photo Picker, edge-to-edge, 600dp layouts, RenderEffect/getMonochrome/AlarmClock, icon pack queries, OEM quirks | `.agents/skills/android-monet-oem-compat/SKILL.md` |
| B&W wallpaper studio, 3-tier frameless icon pipeline, knockout math, optical crop, icon pack scaling, live wallpaper seeds/channel, gallery photo decode/108MP/OOM/HARDWARE crash | `.agents/skills/android-bitmap-wallpaper/SKILL.md` |
| TDD red-green, hostile fresh-context pre-release review before v2.0.0, lint 0/0, full Play-safe release gate | `.agents/skills/adversarial-android-review/SKILL.md` |
| ADB input, `wm size`/`wm density`, foldable/tablet API 36 emulator layout, animation scales, `pm clear` vs force-stop | `.agents/skills/injecting-input-and-state/SKILL.md` |
| Scripted emulator QA, `uiautomator` screen mapping/navigation, AVD lifecycle, health check | `.agents/skills/android-emulator-skill/SKILL.md` |
| `adb logcat` crash buffer, `--pid`, buffer filters, R8 log stripping | `.agents/skills/extracting-logs-with-logcat/SKILL.md` |
| `adb install` flags, package reset/inspection, install errors | `.agents/skills/installing-and-managing-apps/SKILL.md` |
| Google `android` CLI SDK/AVD commands, live `android layout` and annotated screenshots | `.agents/skills/android-cli/SKILL.md` |

External skill provenance, upstream URLs, commit SHAs, and licenses:
`.agents/skills/EXTERNAL_SOURCES.md`.

## Discovery and editing rules

- `.agents/skills/` is the single source of truth. `.claude/skills` and
  `.opencode/skills` are relative symlinks to `../.agents/skills`; never duplicate
  skill files into those directories.
- Every `SKILL.md` stays <= 250 lines with strict YAML frontmatter (`name` equals
  folder kebab-case, description 80-900 chars for custom skills with explicit
  `Do NOT use for...` exclusions). Put dense matrices in `references/*.md` and
  deterministic checks in executable `scripts/*.sh`.
- New executable scripts require `#!/usr/bin/env bash`, `set -euo pipefail`,
  executable bit, `bash -n` pass, and both positive and negative tests.
- Icon Pack Studio, Everywhere Transparently, Arcticons, and Lawnicons assets
  must NEVER be copied or bundled into MonoUI.

## Verification gate

Run from the repo root (JDK 17 required; the gate auto-detects it):

```bash
python3 scripts/validate_skills.py
.agents/skills/adversarial-android-review/scripts/run_full_gate.sh
```

`run_full_gate.sh` runs `testDebugUnitTest`, `lintRelease` (asserts 0 errors /
0 warnings), `assembleRelease`, `bundleRelease`, `check_apk_budget.sh` (APK
< 320000 bytes), `audit_play_safety.sh` (static + merged APK permissions +
AAB), and `bash -n scripts/verify_device.sh`, stopping on the first failure and
printing a compact summary with exact APK/AAB bytes. `./scripts/verify_device.sh
--self-test` runs offline permission-dump/API fixtures. On a connected device
or API 36 emulator, use the device-agnostic `./scripts/verify_device.sh` for
API>=31, permission, crash, launcher pages/icons/calculator/PIN/widgets, and
live-wallpaper checks. Baseline expected output: all twelve JVM suites passing
(183 tests at v2.0.0 baseline) with 0 skipped, lint `0 errors / 0 warnings`,
zero runtime deps, release APK under 320000 bytes, and release AAB built.
