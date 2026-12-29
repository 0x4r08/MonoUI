# MonoUI Agent Contract (v1.3.0)

MonoUI (`com.monoui.app`) is an ultra-lightweight offline Black & White Home
Launcher + Wallpaper Studio: zero Shizuku, zero root, zero Accessibility
services, zero runtime dependencies, and Play Store-aligned minimal permissions.
Read this file first, then load the exact skill from `.agents/skills/`.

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
  Gson, or any other runtime artifact.
- **Budgets.** Release APK must stay strictly < 180000 bytes (v1.2.0 reference
  143056 bytes); `bundleRelease` must build
  `app/build/outputs/bundle/release/app-release.aab`; unit tests stay green
  (75 tests live at v1.3.0 across six pure-JVM suites, 0 skipped; 44-test
  v1.1 floor preserved); `lintRelease` stays 0 errors / 0 warnings with
  `git diff app/` empty for skill-only work.
- **Version reach.** Live build is minSdk 31 (Android 12), compile/targetSdk 36,
  Java 17, versionCode 4 / versionName "1.3.0". v1.3.0 supports API 31-37
  (Android 12-17) on phones, foldables, and tablets via pure-Java
  `ApiCapabilities`/`OemProfile`/`WallpaperMath` tiering and OEM guidance;
  never hardcode one phone model.
- **B&W Launcher & Wallpaper Studio.** Live v1.3.0 `MonoHomeActivity`
  (`CATEGORY_HOME`, `Theme.MonoUI.Home`, singleTask, stateNotNeeded,
  excludeFromRecents) provides uniform grayscale icons for 100% of launchable
  apps, favorites dock (cap 6), alphabetical searchable app drawer, Text-Only
  Minimal mode, predictive back that never finishes Home, and 600dp centered
  layout. `AppCatalog` queries MAIN/LAUNCHER without `QUERY_ALL_PACKAGES` and
  refreshes via `LauncherApps.Callback`. `IconGrayscaleRenderer` renders
  off-main with `ColorMatrix` + heap-budgeted `LruCache` and never recycles
  cached/attached bitmaps. `MonoLiveWallpaperService` is a battery-safe static
  renderer exposing custom `WallpaperColors` via `onComputeColors()` and
  `notifyColorsChanged()`. `WallpaperEngine` keeps the software `ImageDecoder`
  + `ColorMatrix` photo B&W pipeline, procedural AMOLED styles, and atomic
  app-private `live_bw_wallpaper.png` export. `ShortcutPinHelper` offers
  optional pinned B&W shortcuts; `SystemSettingsNavigator` opens built-in
  Color Correction, Home role, Wallpaper & Style, Live Wallpaper picker, and
  App Info with ordered fallbacks. `ColorMath` and `WallpaperMath` remain the
  pure-JVM math anchors.
- **Security & Play safety.** Manifest requests ONLY
  `android.permission.SET_WALLPAPER`, keeps `allowBackup="false"` and
  `enableOnBackInvokedCallback="true"`, declares queries for MAIN/LAUNCHER,
  MAIN/HOME, SET_WALLPAPER, PICK_IMAGES, and OEM packages actually queried by
  live code; never `QUERY_ALL_PACKAGES`. Zero Shizuku, zero privileged code,
  zero AccessibilityService, and zero shell execution (`Runtime.exec`,
  `ProcessBuilder`, `sh -c`). Forbidden permissions include INTERNET,
  WRITE_SECURE_SETTINGS, moe.shizuku.manager.permission.API_V23,
  QUERY_ALL_PACKAGES, BIND_ACCESSIBILITY_SERVICE, READ_MEDIA_IMAGES/
  READ_EXTERNAL_STORAGE/WRITE_EXTERNAL_STORAGE, REQUEST_DELETE_PACKAGES,
  RECEIVE_BOOT_COMPLETED, and foreground-service permissions.
  `.agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh`
  enforces this fail-closed on source and merged APK permissions.
- **Release signing.** `app/build.gradle.kts` resolves release signing from
  `MONOUI_KEYSTORE_PATH`/`MONOUI_KEYSTORE_PASSWORD`/`MONO_KEY_ALIAS`/
  `MONOUI_KEY_PASSWORD` env vars first, then `MONOUI_KEYSTORE_PROPS` or root
  `keystore.properties`; `-PrequireReleaseSigning=true` throws a
  `GradleException` when no valid keystore/file exists (fail closed), while
  builds without that flag fall back to debug signing. Never commit `*.jks`,
  `*.keystore`, `keystore.properties`, or `*.pk8`; never read, print, or commit
  keystore passwords or private keys.
- **Lifecycle.** `MainActivity` (Studio Hub) preserves wallpaper filter/style/
  target/URI/mode, icon style, home scrim, live color seed, and auto-launch
  state across rotation/recreation, applies `WindowInsets.Type.systemBars()`
  non-cumulatively, centers a max-600dp column via
  `UiFactory.cappedContentWidth`, and clears/recycles cached preview bitmaps
  after clearing view bindings in `onDestroy()`. `MonoHomeActivity` handles
  `systemBars() | ime()` insets non-cumulatively, registers an API 33+
  `OnBackInvokedCallback` (closes drawer/clears search; silently consumes back
  on clean Home and never calls `finish()`), avoids `KEYCODE_BACK` handling,
  clears ImageView bindings before evicting the icon cache, and deregisters
  `LauncherApps.Callback`, preferences listeners, back callbacks, and
  executors in `onDestroy()`. `MonoLiveWallpaperService` has zero polling or
  animation loops and always unlocks its Canvas and recycles temp bitmaps in
  `finally`.
- **Project layout.** Core pure-JVM + engines `app/src/main/java/com/monoui/app/core/`,
  B&W home launcher `.../MonoHomeActivity.java` + Studio hub
  `.../MainActivity.java`, live wallpaper `.../wallpaper/MonoLiveWallpaperService.java`,
  UI views `.../ui/`; R8 rules in `app/proguard-rules.pro` keep only
  MainActivity, MonoHomeActivity, and MonoLiveWallpaperService lifecycle
  entry points.

## Skill routing table (canonical source: `.agents/skills/`)

| Task type | Load this skill |
| :--- | :--- |
| Any MonoUI feature, Java/UI change, forbidden library request (Material3/Compose/XML), APK/AAB size or dependency regression, launcher/rotation crash | `.agents/skills/monoui-zero-bloat-java/SKILL.md` |
| Play Store permissions/policy, zero-Shizuku/UPI-safe audit, merged APK permission dump, manifest/Gradle purity | `.agents/skills/play-store-zero-priv-security/SKILL.md` |
| Android 12-17 (API 31-37) tiers, ROLE_HOME, predictive back, Photo Picker, edge-to-edge, 600dp layouts, Pixel/Motorola/Samsung/HyperOS/Oplus/Nothing/Vivo quirks, Color Correction shortcuts | `.agents/skills/android-monet-oem-compat/SKILL.md` |
| B&W wallpaper studio, icon grayscale renderer, live wallpaper seeds/static rendering, gallery photo decode/108MP/OOM/HARDWARE crash, ImageDecoder/ColorMatrix/recycle | `.agents/skills/android-bitmap-wallpaper/SKILL.md` |
| TDD red-green, hostile fresh-context pre-release review before v1.3.0, lint 0/0, full Play-safe release gate | `.agents/skills/adversarial-android-review/SKILL.md` |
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

## Verification gate

Run from the repo root (JDK 17 required; the gate auto-detects it):

```bash
python3 scripts/validate_skills.py
.agents/skills/adversarial-android-review/scripts/run_full_gate.sh
```

`run_full_gate.sh` runs `testDebugUnitTest`, `lintRelease` (asserts 0 errors /
0 warnings), `assembleRelease`, `bundleRelease`, `check_apk_budget.sh` (APK
< 180000 bytes), `audit_play_safety.sh` (static + merged APK permissions), and
`bash -n scripts/verify_device.sh`, stopping on the first failure and printing
a compact summary with exact APK/AAB bytes. `./scripts/verify_device.sh --self-test`
runs offline permission-dump/API fixtures. On a connected device, use the
device-agnostic `./scripts/verify_device.sh` for API>=31, permission, crash,
launcher, and live-wallpaper checks. Baseline expected output: 75 tests
passing, lint `0 errors / 0 warnings`, zero runtime deps, release APK under
180000 bytes, and release AAB built.
