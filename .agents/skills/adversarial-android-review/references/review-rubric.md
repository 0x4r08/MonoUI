# MonoUI Adversarial Release Review Rubric (v2.0.0)

Use this rubric in a fresh context with zero prior authoring history. The
reviewer is a hostile principal engineer: read live files, run the gate and
validator, attempt real negative tests, and require zero defects before
`VERDICT: PASS`. This rubric applies to MonoUI v2.0.0 and future app changes.

## Baseline evidence (v2.0.0)

Verified on the live repository:

- Unit tests: 192 passing at v2.0.0 baseline with 0 skipped across twelve
  pure-JVM suites under `app/src/test/java/com/monoui/app/core/`: `ColorMathTest`,
  `ApiCapabilitiesTest`, `OemProfileTest`, `WallpaperMathTest`,
  `AppCatalogFilterTest`, `IconRenderMathTest`, `AppFilterParserTest`,
  `IconKnockoutMathTest`, `AppCategorizerTest`, `CalcEvaluatorTest`,
  `PinCryptoTest`, and `HomeLayoutMathTest`. The historical 44-test v1.1 floor
  and 79-test v1.3.0 baseline are exceeded; all twelve suites must stay at 100
  percent with zero skipped/failures/errors. `run_full_gate.sh` enforces the
  `BASELINE_TESTS=120` release gate floor (192 live tests at v2.0.0 baseline).
- `lintRelease`: 0 errors / 0 warnings; report text `No issues found.` and
  empty lint XML issue list.
- Release APK: strictly below 320000 bytes (<320000) at
  `app/build/outputs/apk/release/app-release.apk`; v2.0.0 target is
  180000-260000 bytes and v1.3.0 reference was 123998 bytes. Release AAB at
  `app/build/outputs/bundle/release/app-release.aab` must build via
  `bundleRelease` and contain `base/manifest/AndroidManifest.xml` and
  `base/dex/classes.dex`. Build config `app/build.gradle.kts` enables release
  minify and resource shrinking with `app/proguard-rules.pro`.
- Zero runtime dependencies: `app/build.gradle.kts` has no `implementation`,
  `api`, `compileOnly`, or `runtimeOnly` entries and sets `aidl = false`. Only
  `testImplementation("junit:junit:4.13.2")` and
  `testImplementation("org.json:json:20240303")` are permitted. Never add
  ViewPager2, appcompat, Material, Kotlin, Glide, Coil, Gson, Shizuku, or AIDL.
- Build facts: namespace/applicationId `com.monoui.app`, compileSdk 36,
  minSdk 31, targetSdk 36, Java 17, versionCode 5, versionName `2.0.0`,
  framework-only programmatic UI, no XML layout directory, release minify and
  resource shrinking, lint `abortOnError`/`checkReleaseBuilds`. External release
  signing resolves env first then `MONOUI_KEYSTORE_PROPS`/`keystore.properties`,
  fails closed with `-PrequireReleaseSigning=true`, and never logs secrets.
- `git diff app/` must be completely empty for skill-only setup work; for
  intentional v2.0.0 app work, use the full gate and emulator evidence below.
- Live architecture paths: `app/src/main/AndroidManifest.xml`;
  `app/proguard-rules.pro`; `app/build.gradle.kts`; `scripts/verify_device.sh`
  (with `--self-test` offline permission/API fixtures); Java sources under
  `app/src/main/java/com/monoui/app/` including `MainActivity`,
  `MonoHomeActivity`, `wallpaper/MonoLiveWallpaperService`, `core/ApiCapabilities`,
  `core/OemProfile`, `core/ColorMath`, `core/ThemeStyle`, `core/WallpaperMath`,
  `core/WallpaperEngine`, `core/AppCatalogFilter`, `core/AppCatalog`,
  `core/IconRenderMath`, `core/IconGrayscaleRenderer`, `core/AppFilterParser`,
  `core/IconKnockoutMath`, `core/AppCategorizer`, `core/CalcEvaluator`,
  `core/PinCrypto`, `core/HomeLayoutMath`, `core/LauncherConfigModels`,
  `core/LauncherConfigStore`, `core/ExternalIconPackLoader`,
  `core/WidgetHostController`, `core/WallpaperBlurHelper`, `core/MonoPreferences`,
  `core/ShortcutPinHelper`, `core/SystemSettingsNavigator`, and programmatic UI
  under `app/src/main/java/com/monoui/app/ui/` including `SnapPageLayout`,
  `HomePageView`, `CategoryAppPageView`, `WidgetPageView`,
  `SearchCalcOverlayView`, `FolderPopupDialog`, `PinLockDialog`,
  `SlotEditorDialog`, `IconPackSectionView`, `HomeLayoutSectionView`,
  `PreviewCard`, `WallpaperSectionView`, `LauncherAndToolsSectionView`, and
  `UiFactory`.
- Live v2.0.0 features present in the tree: Play-safe zero-Shizuku manifest with
  sole `SET_WALLPAPER` permission and zero runtime dependencies; 3-tier
  frameless transparent icon pipeline (external pack loader, native monochrome
  extraction, iterative knockout fallback) with heap-budgeted LruCache; Smart
  Launcher 6 Pro replica pages (`SnapPageLayout`, LEFT_RAIL default + presets,
  six categories + custom + PIN-locked Hidden, folders, double-tap actions,
  widgets/stacks/popups, search + offline calculator, gestures, blur, Ultra
  Immersive); preserved B&W Wallpaper Studio, static live wallpaper, shortcuts,
  SystemSettingsNavigator, and API 31-37 capability/OEM tiering. Label only
  genuinely future work as planned.

## Output format

Begin with a single `PASS` or `FAIL` verdict for the review. Report each of the
seven dimensions with a `PASS` or `FAIL` line. Report every defect using the
mandatory format:

```
PASS/FAIL + [Severity] File:Line — Root Cause — Required Fix
```

Severity is exactly `BLOCKER`, `MAJOR`, or `MINOR`:

- `BLOCKER`: build failure, security/Play policy violation, false-pass
  guardrail, hallucinated live path, regression of baseline
  tests/lint/APK/AAB, bundled copyrighted icon assets, or broken routing.
- `MAJOR`: violated contract rule, missing negative test, unsafe bitmap/
  icon/XML/lifecycle pattern, premature bitmap recycle, polling loop, weak
  disambiguation, or incomplete rubric evidence.
- `MINOR`: high-signal documentation/hygiene defect still requiring a root
  cause fix; any defect still forces `VERDICT: FAIL` because exit requires zero
  defects.

Final lines:

```
VERDICT: PASS
Defects: 0
```

or

```
VERDICT: FAIL
Defects: N
[BLOCKER] File:Line — Root Cause — Required Fix
[MAJOR] File:Line — Root Cause — Required Fix
[MINOR] File:Line — Root Cause — Required Fix
```

Never emit vague findings such as "consider improving" without file, line,
root cause, and concrete fix. Never mark a dimension PASS without reading the
live evidence and running the relevant command.

## Dimension 1: Play Store, Zero-Shizuku and UPI/BHIM Purity

Checklist:

- Manifest `app/src/main/AndroidManifest.xml` declares exactly one permission:
  `android.permission.SET_WALLPAPER` in the exact android namespace. Reject any
  other permission, including `INTERNET`, `WRITE_SECURE_SETTINGS`,
  `moe.shizuku.manager.permission.API_V23`, `QUERY_ALL_PACKAGES`,
  `BIND_ACCESSIBILITY_SERVICE`, `BIND_NOTIFICATION_LISTENER_SERVICE`,
  `SCHEDULE_EXACT_ALARM`, `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`,
  `READ_MEDIA_IMAGES`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`,
  `REQUEST_DELETE_PACKAGES`, `RECEIVE_BOOT_COMPLETED`, and any
  `FOREGROUND_SERVICE` family permission. Reject `uses-permission-sdk-23`
  extras and `tools:name` spoofs; only exact `android:name` counts.
- `application` sets `android:allowBackup="false"` exactly under the android
  namespace; `tools:allowBackup="false"` does not satisfy it. Manifest keeps
  `enableOnBackInvokedCallback="true"`.
- Components are only `MainActivity` (LAUNCHER, `singleTop`), `MonoHomeActivity`
  (HOME, `Theme.MonoUI.Home`, `singleTask`, `clearTaskOnLaunch`,
  `stateNotNeeded`, `excludeFromRecents`), and `MonoLiveWallpaperService`
  (`BIND_WALLPAPER`, metadata `res/xml/mono_live_wallpaper.xml`). No Shizuku
  provider, tile service, AccessibilityService, NotificationListenerService,
  broadcast receiver, foreground service, or extra exported component.
- Queries are exactly MAIN/LAUNCHER, MAIN/HOME, SET_WALLPAPER, PICK_IMAGES,
  standard icon-pack theme intents (`org.adw.launcher.THEMES`,
  `org.adw.launcher.icons.ACTION_PICK_ICON`, `com.novalauncher.THEME`,
  `com.teslacoilsw.launcher.THEME`, `com.anddoes.launcher.THEME`,
  `com.gau.go.launcherex.theme`, `net.oneplus.launcher.icons.ICONPACK`),
  `ginlemon.iconpackstudio` only for the live installed-state check, and the
  eleven OEM wallpaper/personalization packages resolved by live code
  (`com.google.android.apps.wallpaper`, `com.android.wallpaper`,
  `com.motorola.personalize`, `com.samsung.android.app.dressroom`,
  `com.samsung.android.themestore`, `com.android.thememanager`,
  `com.miui.miwallpaper`, `com.oplus.wallpapers`, `com.heytap.themestore`,
  `com.nothing.wallpaper`, `com.bbk.theme`). No `QUERY_ALL_PACKAGES`, no
  Shizuku package query, no unqueried package.
- Zero Shizuku or privileged code anywhere under `app/src/main/`, including
  comments: case-insensitive Shizuku references, `IPrivilegeService`,
  `WRITE_SECURE_SETTINGS`, `ShizukuGrant`, `pm grant`, `content update`,
  `Runtime.getRuntime().exec(`, `Runtime.exec(`, `ProcessBuilder`, `sh -c`,
  `/system/bin/sh`, `CONTEXT_INCLUDE_CODE`,
  `BIND_NOTIFICATION_LISTENER_SERVICE`, `SCHEDULE_EXACT_ALARM`,
  `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`, and `FOREGROUND_SERVICE*`.
  No AIDL files and no privileged shell bridge. Never pass
  `CONTEXT_INCLUDE_CODE` to `createPackageContext`; packs open with flag `0`.
- XML hardening: every Java file with `SAXParserFactory.newInstance()` or
  `DocumentBuilderFactory.newInstance()` sets both `disallow-doctype-decl` and
  `FEATURE_SECURE_PROCESSING` (external entities off, bounded pre-scan
  fallback). `AppFilterParser` is pure Java with 2 MB stream, 30000 item,
  validated drawable-name (at most 128 chars), scale clamp 0.4..1.3, and XXE/
  entity/DoS tests. Any unhardened factory call is BLOCKER.
- PIN crypto: `PinCrypto` accepts only 4..8 ASCII digits, uses 16-byte
  `SecureRandom` salt, 10000-round SHA-256 stored as
  `iterations:saltHex:hashHex`, verifies with constant-time
  `MessageDigest.isEqual`, applies exponential backoff after 5 failures (30s,
  60s, 120s, capped 300s), resets on success, and never stores, logs, or
  returns plaintext PIN digits anywhere (prefs, JSON, logs, or test fixtures
  outside negative proofs).
- `app/build.gradle.kts` has zero `implementation`/`api`/`compileOnly`/
  `runtimeOnly` dependencies, `aidl = false`, and only the two test dependencies.
  `app/proguard-rules.pro` keeps only `MainActivity`, `MonoHomeActivity`, and
  `MonoLiveWallpaperService` lifecycle callbacks; no Shizuku keep rules.
- No bundled copyrighted/GPL icon-pack assets: zero Icon Pack Studio,
  Everywhere Transparently, Arcticons, or Lawnicons resources; zero bundled
  PNG/JPG/WebP in APK. Icon Pack Studio exports are personal-use only and load
  dynamically as installed external packs.
- `SystemSettingsNavigator` uses only built-in settings intents with
  resolve/try-catch fallbacks: `ROLE_HOME` request then `ACTION_HOME_SETTINGS`
  then `ACTION_SETTINGS`; Color Correction literal action only behind
  `resolveActivity` + try/catch then Accessibility/Display/Settings; wallpaper
  OemProfile shortcuts then `ACTION_SET_WALLPAPER` then Display/Settings; live
  wallpaper `ACTION_CHANGE_LIVE_WALLPAPER` with component extra then chooser then
  `ACTION_SET_WALLPAPER`; App Info details settings; implicit IPS/Play intents.
  No AccessibilityService, no privileged settings write. UPI/Play purity also
  requires no overlay abuse, background polling, foreground services,
  notification access, exact alarms, or location access.
- Run `.agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh`
  default and with `--apk` and `--aab`; all must exit 0 with `RESULT: PASS`.
  Prove negative detection with temporary fixtures outside the repo: manifest
  declaring `INTERNET`, `QUERY_ALL_PACKAGES`, `BIND_NOTIFICATION_LISTENER_SERVICE`,
  `SCHEDULE_EXACT_ALARM`, location, or `FOREGROUND_SERVICE*` fails;
  `tools:allowBackup="false"` without exact android attribute fails; source
  with `Runtime.getRuntime().exec("sh -c id")`, a Shizuku word,
  `CONTEXT_INCLUDE_CODE`, or unhardened `SAXParserFactory`/
  `DocumentBuilderFactory` fails with `file:line`; empty source with zero Java
  files fails closed; permissions file with a forbidden permission fails and a
  clean file with only `SET_WALLPAPER` passes; missing `aapt2`/APK and malformed
  AAB fail closed. Clean up fixtures.
- No secrets or signing material in repo/logs; `-PrequireReleaseSigning=true`
  must fail closed when keystore material is invalid/missing.

## Dimension 2: Icon Pack Security and 3-Tier Visual Quality

Checklist:

- `AppFilterParser` pure Java has zero `android.*` imports, uses XXE-hardened
  SAX/DOM features (`disallow-doctype-decl` + `FEATURE_SECURE_PROCESSING`,
  external entities disabled, bounded pre-scan fallback), and enforces 2 MB
  stream cap, 30000 item cap, drawable name regex/length cap (128), safe
  `ComponentInfo{pkg/.Cls}` shorthand normalization, and malformed item
  tolerance. `AppFilterBuilder` serves both compiled `res/xml` (fed by
  `XmlPullParser`) and raw/assets streams.
- `AppFilterParserTest` locks valid appfilter parsing, calendar day lookup
  (`day=15` to prefix + 15), exact component and package fallback lookup, miss
  returns null, scale clamp 0.4..1.3, XXE/DOCTYPE/ENTITY rejection, traversal
  drawable rejection, oversized stream rejection, item-cap handling, malformed
  item tolerance.
- `ExternalIconPackLoader` discovers packs via declared theme intent queries,
  dedupes by package, skips MonoUI itself, opens pack contexts with
  `createPackageContext(pkg, 0)` only (never `CONTEXT_INCLUDE_CODE`), tries
  `res/xml/appfilter.xml` via `XmlPullParser` + `AppFilterBuilder` then
  `res/raw` then `assets`, wraps cross-package resource calls in try/catch for
  `NameNotFoundException`, `Resources.NotFoundException`, `SecurityException`,
  `OutOfMemoryError`, supports `iconback`/`iconmask`/`iconupon`/`scale`
  deterministic fallback seeded by component hash, dynamic calendar day icons,
  and invalidates cached data on pack update/uninstall with seamless fallback to
  `FRAMELESS_AUTO` and zero lost slots/settings. No bundled assets.
- Tier 2 (API 33+ via `ApiCapabilities.supportsNativeMonochromeLayer`):
  `IconGrayscaleRenderer` reads `AdaptiveIconDrawable.getMonochrome()` only,
  completely discards `getBackground()`, crops transparent margins using
  `IconKnockoutMath.computeOpaqueBoundingBox`, optically scales, and tints pure
  `#FFFFFF` (or `#000000` on light wallpaper seeds) with
  `PorterDuff.Mode.SRC_IN` (Tier 2 only; Tier 3 uses direct RGB assignment);
  null monochrome falls through to Tier 3.
- Tier 3 (API 31-37): adaptive icons use `getForeground()` only and discard
  `getBackground()`; legacy icons use full drawable. `IconKnockoutMath`:
  `sampleCornerPlateColor` samples corner bands, edge-midpoint bands, whole-image
  opaque area, and outer 1px perimeter; corner path requires opaque area >= 60%,
  corner >= 30%, perimeter >= 25%, aggregate edge >= 50%; perimeter/edge-midpoint
  fallback for large-radius rounded plates (radius 42/60) with transparent corner
  bands requires opaque area >= 75%, perimeter >= 25%, all four edge bands >= 55%;
  confidence = round(100 * colorConsistency * (0.50 * areaCoverage + 0.20 *
  perimeterCoverage + 0.15 * cornerCoverage + 0.15 * aggregateEdgeCoverage)),
  clamped 0..100 and non-saturated; returns {0,0,0,0} for hollow/square/rounded
  outlines, outline+colored glyph, sparse corner/edge blocks,
  ring/circle/plus/bar/corner speck, and truly transparent/frameless icons;
  renderer treats >= 45 as plate and keeps the >99% erasure fail-safe.
  `knockoutBackgroundToAlpha` uses iterative
  edge-connected flood fill (queue/stack, NEVER recursive DFS; 192x192 test
  proves no StackOverflowError), smooth feathering between threshold and
  threshold+featherRange, and preserves interior enclosed glyph details (white
  logo on dark plate, black ring on white interior). Before knockout the
  renderer snapshots the original glyph, and if knockout leaves zero visible
  pixels or erases >99% of visible pixels
  (`afterOpaque * 100 < beforeOpaque`) it restores the frameless original glyph
  (false-positive fail-safe). `convertToMonochromeGlyph` uses Rec.601 luminance
  (`0.299*r + 0.587*g + 0.114*b`), assigns pure glyphRgb directly to RGB
  channels (direct RGB glyph assignment, no tint pass) with smooth alpha and
  optional high-contrast S-curve; `computeOpaqueBoundingBox` returns visible
  bounds or full bounds when empty; `computeOpticalDrawScale` is
  aspect-preserving, clamped 0.5..3.0, targeting about 76%-84% slot fill so tiny
  and edge-to-edge icons normalize consistently, then draws at optical
  destination.
- `IconVisualStyle` values are exactly `FRAMELESS_AUTO` (default),
  `EXTERNAL_PACK`, `NOIR_GLYPH`, `LEGACY_BOXED`, `TEXT_ONLY`; parsing is
  null-safe/case-insensitive with `FRAMELESS_AUTO` default. `IconShape` values
  are `FRAMELESS` (unclipped transparent), `CIRCLE`, `SQUIRCLE`, `ROUNDED`.
  `LEGACY_BOXED` soft plate remains explicit opt-in; default `FRAMELESS_AUTO`
  must show zero chunky white/boxed plates. "Force B&W on Pack" defaults off so
  monochrome packs remain crisp; optional grayscale pass uses the exact
  `ColorMatrix` recipes.
- Visual proof: synthetic Tier 1 pack install renders the pack glyph; uninstall
  falls back to `FRAMELESS_AUTO` with zero crash/lost slots; Tier 2/3 dark
  wallpaper pixel check confirms transparent/frameless corners (wallpaper
  visible, not solid white rounded-square boxes) and crisp white glyph pixels;
  LEGACY_BOXED and FRAMELESS_AUTO render distinctly.
  Icon test suite covers all four ColorMatrix matrix recipes in 0..255 matrix
  units: TRUE_GRAYSCALE offsets 0; NOIR_HIGH_CONTRAST matrix-unit offset -76.5;
  OLED_DIMMED offset 0; SOFT_MATTE matrix-unit offset 20.4; alpha row
  `[0, 0, 0, 1, 0]` everywhere; `ColorMath` Rec.601 `L = 0.299 * R + 0.587 * G +
  0.114 * B` rounds/clamps 0..255.

## Dimension 3: Smart Launcher UX, Paging and Gestures

Checklist:

- `SnapPageLayout` is a custom pure-Java `ViewGroup` horizontal snap pager using
  `Scroller`/`VelocityTracker`, with proper horizontal-vs-vertical touch-slop
  interception so vertical scrolling inside `WidgetPageView` and
  `CategoryAppPageView` works without fighting page swipes. Zero `ViewPager2`,
  zero AndroidX, zero Kotlin. Supports 2 or 3 pages depending on
  `show_widget_page` and snaps cleanly with velocity flings.
- `MonoHomeActivity` is a `CATEGORY_HOME` launcher with `Theme.MonoUI.Home`,
  `singleTask`, `clearTaskOnLaunch`, `stateNotNeeded`, and
  `excludeFromRecents`; it never finishes on Home back. API 33+ registers
  `OnBackInvokedCallback` through `OnBackInvokedDispatcher` guarded by
  `ApiCapabilities.supportsPredictiveBackApi`: close dialog -> close Search/Calc
  overlay -> exit Edit Mode -> return from Widget/App page to Home -> silently
  consume clean Home; never double-back exit, never `finish()`, no
  `KEYCODE_BACK` handling. Manifest sets `enableOnBackInvokedCallback="true"`.
- Home role flow: `SystemSettingsNavigator.isDefaultHome` checks
  `RoleManager.isRoleHeld(ROLE_HOME)` then `resolveActivity(MAIN/HOME)`;
  `createDefaultHomeRoleIntent` returns `createRequestRoleIntent(ROLE_HOME)` only
  when available and not held, else null; `openDefaultHomeSettings` falls back
  to `ACTION_HOME_SETTINGS` then `ACTION_SETTINGS` inside try/catch.
- `HomePageView` default is `LEFT_RAIL`: thin large `TextClock`, date line, subtle
  alarm readout from `AlarmManager.getNextAlarmClock()` (hidden when null,
  refreshed only through `AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED` receiver
  registered in `onStart()` and unregistered in `onStop()`/`onDestroy()`, zero
  polling, no `SCHEDULE_EXACT_ALARM`), optional top weather widget slot
  (tappable edit-mode placeholder, zero `INTERNET`), vertical left rail up to 7
  icons, bottom 2x5 thumb grid, search pill. Presets `CLASSIC_GRID`,
  `BOTTOM_CLUSTER`, `FLOWER_ARCH` plus `LEFT_RAIL` come from pure
  `HomeLayoutMath` with deterministic normalized slot bounds strictly inside
  [0,1], non-overlapping on 360dp compact phone and 800dp tablet profiles.
  `HomeLayoutMath` reserves the bottom search-pill band so LEFT_RAIL 2x5 grid
  and preset slots never overlap the search pill or clip outside safe bounds.
- Per-slot gestures: single tap launches app/folder, double tap launches
  secondary app or popup widget dialog, long press opens `SlotEditorDialog`.
  Empty-area gestures: swipe up to App Page, swipe down to Search/Calc overlay,
  double tap configured action, pinch opens Edit Mode/Studio; `GestureDetector`
  + `ScaleGestureDetector` wired with no gesture stealing vertical page scroll.
- `CategoryAppPageView`: bottom/side category tabs for the six SL6 categories
  (`Communication`, `Internet`, `Games`, `Media`, `Utilities`, `Settings`), user
  custom categories (`custom_...`), `All`, and PIN-gated `Hidden`; top slim
  search trigger; grid/list renders frameless transparent glyphs (no chunky
  boxes); long-press actions open, add to Home, move category, create custom
  category, hide/unhide (PIN setup first if unset), create B&W shortcut, App
  Info. `AppCategorizer` maps `ApplicationInfo.category` ints 0..7
  (GAME->GAMES, AUDIO/VIDEO/IMAGE->MEDIA, SOCIAL->COMMUNICATION,
  NEWS/MAPS->INTERNET, PRODUCTIVITY->UTILITIES) plus offline keyword/package
  rules; user overrides ALWAYS beat auto-classification; custom categories
  preserved; hidden keys canonicalized consistently (trim + shorthand `.Cls`
  to `pkg.Cls` normalization) across storage/filter/category grouping so hidden
  apps and aliases cannot leak into visible or custom buckets and remain
  isolated in Hidden tab. `AppCategorizerTest` locks all of these including
  hidden canonical isolation.
- `WidgetPageView`, folders, and popup dialogs: `FolderPopupDialog`,
  `PinLockDialog`, `SlotEditorDialog` use AMOLED `#0D0D0D` surfaces, 1dp
  `#2A2A2A` border, >= 48dp targets, and clean detachment in `onDestroy()`.
  `WidgetPageView` supports AppWidgetHost cards, swipeable Widget Stacks with
  dot indicator and cycling, and Add Widget/Stack controls.
- `SearchCalcOverlayView`: live search ranked via `AppCatalogFilter`, inline
  calculator card from pure `CalcEvaluator` (recursive-descent, no
  ScriptEngine/reflection; digits, dot, `+ - * x / %` with postfix percent,
  parentheses, unary +/-, whitespace; rejects >64 chars or depth >16; plain
  words/single literals return `isExpression=false`; division by zero/NaN/Infinity
  returns valid=false `Undefined`; trailing `.0`/`-0` stripped, 0.1+0.2 rounded
  to `0.3`; tap copies result). `CalcEvaluatorTest` locks arithmetic and safety.
- Wallpaper blur and Ultra Immersive: `WallpaperBlurHelper` uses API 31+
  `RenderEffect.createBlurEffect` and guards `Window.setBackgroundBlurRadius`
  with `WindowManager.isCrossWindowBlurEnabled()` plus listener added in
  `onStart()`/removed in `onStop()`, zero crashes when disabled; blur slider
  0..32px, Ultra Immersive uses `WindowInsetsController` transient bars with
  clean cleanup. `MonoPreferences`/`LauncherConfigStore` preserve layout,
  pages, blur, scrim, immersive, gestures, icon pack/style/shape/scale,
  categories, folders, slots, widget stacks, hidden keys, and PIN hash state
  across rotation/recreation/process death; schema-versioned JSON parsing is
  fault-tolerant (corrupt JSON degrades to defaults) and migrates v1.3.0
  favorites into initial LEFT_RAIL slots.

## Dimension 4: Widget Host, Calculator and PIN Security

Checklist:

- `WidgetHostController` wraps `AppWidgetHost` with fixed positive
  `HOST_ID = 0x4D4F4E4F` and `AppWidgetManager`. `startListening()` in
  `MonoHomeActivity.onStart()` and `stopListening()` in `onStop()` are balanced
  and wrapped in try/catch `RuntimeException`.
- Add-widget flow: `allocateAppWidgetId()` -> `ACTION_APPWIDGET_PICK` or
  lightweight provider picker -> `check bindAppWidgetIdIfAllowed` -> if false
  `ACTION_APPWIDGET_BIND` via `startActivityForResult` -> configure flow via
  `startAppWidgetConfigureActivityForResult`; persist appWidgetId ONLY on
  `RESULT_OK`; delete leaked IDs with `deleteAppWidgetId(id)` on cancel or
  failure. No leaked appWidgetIds on cancel/remove; stale/orphaned IDs cleaned
  when provider package uninstalled. AppWidget IDs use reference-counted
  ownership: `LauncherConfigModels.countWidgetIdOwners`/
  `isWidgetIdReferencedElsewhere` count header, widget-stack occurrences
  (including duplicates), and HomeSlot double-tap popup references;
  `MonoHomeActivity.deleteWidgetIfUnreferenced` calls `deleteWidgetId` only when
  the owner count reaches zero. Header weather widget slot, Widget Page stacks,
  and double-tap popup widget (Dialog hosting `createView` detached cleanly on
  dismiss) all covered; no `INTERNET` permission.
- Calculator: `CalcEvaluator` safe recursive descent (no ScriptEngine/reflection)
  with the exact limits and outputs in Dimension 3; `CalcEvaluatorTest` covers
  non-expressions (`chrome`, `whatsapp`, `123`, empty, null), `2+3*4->14`,
  `(2+3)*4->20`, `200*15%->30`, `50%->0.5`, `-5+8->3`, `0.1+0.2->0.3`,
  `10/4->2.5`, `100/2->50`, `1/0->Undefined`, >64 chars rejected, depth >16
  rejected without StackOverflowError.
- PIN security: `PinCrypto` pure Java strict 4..8 ASCII digits, 16-byte
  `SecureRandom` salt, 10000-round SHA-256 stored
  `iterations:saltHex:hashHex`, constant-time `MessageDigest.isEqual`,
  exponential lockout backoff after 5 failures (30s, 60s, 120s, capped 300s),
  success resets counter to 0; same PIN salted twice yields distinct hashes;
  stored format never contains plaintext PIN digits; never logs plaintext PIN.
  `PinCryptoTest` covers valid/invalid formats, distinct hashes, wrong/right
  verification, backoff progression and reset, and no plaintext digits. Hidden
  apps require PIN setup before hiding; wrong PIN triggers lockout notice after
  5 tries; correct PIN reveals Hidden tab apps.
- `PinLockDialog` set/verify/change/reset flows fail closed, never display or
  store plaintext, and clear fields/bindings on dismiss; hidden keys stay out of
  visible categories.

## Dimension 5: Memory, Threading and Lifecycle

Checklist:

- Zero bitmap decode, pixel loop, noise generation, icon render, pack
  appfilter/XML load, or `WallpaperManager.setBitmap()` on the main thread.
  Bounded executors (single-thread decode/apply, 2-thread icon renderer) are
  created lazily and shut down with `shutdownNow()` in `onDestroy()`, rejecting
  new work; callbacks guard destroyed views.
- `IconGrayscaleRenderer` cache discipline: `computeCacheByteBudget` clamps
  `maxHeap / 24` to 2..8 MB, non-positive heap returns 2 MB,
  `computeIconByteCount` overflow-safe positive, LruCache sizeOf pixel bytes,
  key `componentKey|style|packPkg|tintRgb|shape|iconPx|dayOfMonth`, pending
  callback dedupe, off-main render, `getCachedIcon` never returns recycled
  bitmaps, `onTrimMemory` evicts at UI hidden or level 10+, shutdown shuts
  executor/clears pending/evicts without recycling cached entries. Callers clear
  ImageView bindings before evicting; no cached or view-attached bitmap is
  recycled. `renderForShortcut` returns caller-owned fresh bitmap and throws on
  main looper.
- `WallpaperEngine` follows `android-bitmap-wallpaper` reference exactly:
  `ImageDecoder` only with `ALLOCATOR_SOFTWARE`, `setMutableRequired(true)`,
  power-of-two `setTargetSampleSize` via `WallpaperMath.computeDownsampleFactor`
  (cap 3840, preview cap 1024), no `BitmapFactory` full decode, no HARDWARE
  bitmaps, one `getPixels()` and one `setPixels()` bulk path, deterministic
  xorshift32 noise (nonzero seed, zero mapped to `0x6D2B79F5`, exact 13/17/5
  shifts, `x & 0xFF`, opaque ARGB, identical seed yields identical pixels,
  bounded min/max luminance), owned intermediates recycled in `finally`.
  Double-tap Apply lock uses single in-flight job, disabled button, atomic
  `AtomicBoolean.compareAndSet(false, true)`, guard reset and button re-enable
  on main after completion; shortcut pin/one-shot icon actions use equivalent
  checks.
- Geometry and matrices: phone portrait normalization below 600dp; tablets/
  foldables at 600dp+ preserve natural bounds with 3840px cap; center-crop
  returns `[left, top, right, bottom]` using max scale factors, wider crops X,
  taller crops Y, long math/clamps, no stretch. ColorMatrix constants match
  `references/color-matrix-math.md` exactly in 0..255 matrix units:
  TRUE_GRAYSCALE weights 0.299/0.587/0.114 offset 0; NOIR_HIGH_CONTRAST rows
  0.4485/0.8805/0.171 offset -76.5; OLED_DIMMED rows 0.22425/0.44025/0.0855
  offset 0; SOFT_MATTE rows 0.2392/0.4696/0.0912 offset 20.4; alpha row
  `[0, 0, 0, 1, 0]` everywhere; buildGrayscaleColorMatrix returns fresh cloned
  arrays; Rec.601 luminance rounds/clamps 0..255. Reference distinguishes
  normalized formulas from 0..255 matrix units and requires
  `setMutableRequired(true)` with software decode.
- Live wallpaper battery safety: `MonoLiveWallpaperService` has zero polling,
  animation, delayed-post, or foreground/background loops; decodes/renders
  off-main; `onComputeColors` returns `WallpaperColors` with hints 1 (dark
  text) for light seeds and 2 (dark theme) for dark seeds; `notifyColorsChanged`
  in try/catch; Canvas unlock and temp bitmap recycle in `finally`;
  `LiveColorSeed` exact ARGB values (`PURE_DARK`, `SOFT_SLATE`, `WARM_ASH`,
  `MONO_LIGHT`) and `clampScrimAlpha` 0..85 to 0..217; atomic app-private
  `live_bw_wallpaper.png` export with temp/fsync/atomic move and cleanup;
  `decodeLiveWallpaperFile` software/mutable/power-of-two checks and
  caller-owned recycle.
- `ExternalIconPackLoader` work is off-main or boundedly cached and never runs
  XML parse/drawable decode on main; `IconGrayscaleRenderer` never recycles
  cached/attached bitmaps; `WidgetHostController` binding/configure flows
  release resources on cancel/activity result; `SnapPageLayout` releases
  scrollers/velocity trackers and detaches listeners.
- Blur and lifecycle: `WallpaperBlurHelper` guards cross-window blur with
  `WindowManager.isCrossWindowBlurEnabled()`, adds listener in `onStart()` and
  removes in `onStop()`/`onDestroy()`, clamps radius 0..32px, and never crashes
  on disabled GPU drivers. `MainActivity`/`MonoHomeActivity` preserve state
  across rotation/recreation (including `onSaveInstanceState`, config change,
  process death and corrupt JSON fallback), apply insets non-cumulatively,
  cap/center content at 600dp via `UiFactory.cappedContentWidth`, clear ImageView
  bindings and recycle preview bitmaps in `onDestroy()`, deregister
  `LauncherApps.Callback`, alarm receiver, preference listeners, back callbacks,
  blur listeners, and shut down all executors.
- `SystemSettingsNavigator`/`ApiCapabilities` checks: API 31-37 gates,
  `supportsNativeMonochromeLayer` 33+, `supportsRenderEffectBlur` 31+,
  `supportsAppCategory` 26+, `supportsSystemPhotoPicker` 32 false/33 true,
  `supportsThemedIcons` 32 false/33 true, `supportsAutoForcedThemedIcons` 35
  false/36 true, `supportsPredictiveBackApi` 32 false/33 true,
  `supportsWallpaperColorHints` 27+, `supportsRoleHome` 29+,
  `requiresEdgeToEdge` 35+ with target 35+, `enforcesLargeScreenResizability`
  36+ with target 36+. Photo Picker uses `ACTION_PICK_IMAGES` API 33+ with
  `ACTION_OPEN_DOCUMENT` fallback and zero storage/media permissions; insets and
  transparent bars match `themes.xml`; OEM guidance covers Pixel, Motorola,
  Samsung One UI, Xiaomi/Redmi/POCO HyperOS, OnePlus/OPPO/Realme, Nothing OS,
  Vivo/iQOO with honest Monet caveats and actual package queries.

## Dimension 6: Skills, Guardrails, Documentation and Build Accuracy

Checklist:

- Every guardrail script fails closed on real violations and never prints a
  passing result when inputs are missing, empty, malformed, or stale.
- `check_apk_budget.sh`: default max 320000 bytes; positive live run passes and
  prints machine-readable `apk_bytes=N`, `forbidden_deps=0`, `RESULT: PASS`;
  `--max-bytes 1000` fails nonzero; missing APK fails; forbidden dependency
  output or static Gradle `implementation`/`api`/`compileOnly` fails;
  `releaseRuntimeClasspath` without `No dependencies` fails closed; layout
  directory/symlink detection fails; APK raster/kotlin/layout entries fail.
- `audit_play_safety.sh`: default live repo passes; `--apk`/`--aab` with only
  `SET_WALLPAPER` and `allowBackup="false"` passes; negative fixtures (Shizuku/
  exec/multiline/spaced ProcessBuilder/sh, `CONTEXT_INCLUDE_CODE`,
  `BIND_NOTIFICATION_LISTENER_SERVICE`, `SCHEDULE_EXACT_ALARM`,
  `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`, `FOREGROUND_SERVICE*`,
  unhardened `SAXParserFactory.newInstance()`/`DocumentBuilderFactory.newInstance()`
  without `disallow-doctype-decl` + `FEATURE_SECURE_PROCESSING`, empty source,
  zero Java files, manifest forbidden permissions/spoofs/non-manifest root,
  permissions-file forbidden/empty, missing/bad aapt2/APK, missing/malformed
  AAB, Gradle runtime deps or aidl true, ProGuard Shizuku rule) all fail
  nonzero with `file:line` where applicable and `RESULT: FAIL`; clean minimal
  fixtures including hardened XML pass. Options `--root`, `--src`, `--manifest`,
  `--gradle`, `--proguard`, `--permissions-file`, `--apk`, `--aab` work.
- `run_full_gate.sh`: stops on first failure, propagates nonzero, no `|| true`
  around checks, parses JUnit XML test count accurately (sum tests across all
  files), rejects below the 120-test gate floor or any skipped/failures/errors,
  parses lint XML for zero Error/Fatal and Warning (or txt `No issues found.`),
  captures exact APK/AAB bytes, rejects APK at or above 320000, requires budget
  lines with matching APK bytes and 0 forbidden deps, requires Play safety audit
  `RESULT: PASS` with `--apk` and `--aab`, runs `bash -n scripts/verify_device.sh`,
  prints failing row plus remaining SKIP rows, compact summary table on success,
  handles paths with spaces, auto-detects JDK 17. `--check-test-results`
  fixtures accept 120 and reject skipped/failures/errors/below 120.
- `scripts/validate_skills.py`: pure Python 3 stdlib only; fails on missing or
  malformed frontmatter, name/directory mismatch, description length outside
  ranges, missing exclusion in custom skills, SKILL.md over 250 lines or 2000
  words, dead relative path tokens, broken markdown links, forbidden
  placeholder markers, angle placeholder text, shell scripts missing shebang/
  strict mode/executable bit/syntax, broken/circular symlinks, missing per-skill
  links, stale v1.2 claims in skills/README/AGENTS, missing contract docs,
  stale baselines (requires 320000 in guarded contract docs), obsolete
  installing docs, and every failing trigger disambiguation case including v2
  cases (external icon pack/appfilter/Icon Pack Studio, knockout flood fill,
  Smart Launcher snap pages/categories, PIN hidden apps, calculator evaluator).
  It must run from any working directory and exit nonzero when any check fails.
  Color matrix/mutability/guardrail regression contracts and negative self-tests
  stay green and reject old normalized offsets, missing
  `setMutableRequired(true)`, missing 320000 baseline, and unhardened XML.
- Stale-claim guard catches old affirmative wording such as live v1.2 baseline,
  Shizuku runtime dependency freeze, four-key managed theme claims, obsolete
  restore/manual-only wording, old hardening-gap claims, planned-but-absent
  v1.2 statements, and removed JSON writer/Quick Settings tile/granter claims.
  It must allow negative forbidden-list mentions like "no Shizuku" and
  "`WRITE_SECURE_SETTINGS` forbidden" without false positives.
- Skills documentation must describe live v2.0.0 accurately: 192 live tests at
  v2.0.0 across twelve suites (gate floor at least 120), APK strictly below
  320000 bytes (<320000), AAB, zero
  runtime dependencies, Play-safe single permission, 3-tier frameless transparent
  icon pipeline (ExternalIconPackLoader, IconKnockoutMath, IconRenderMath
  IconVisualStyle/IconShape), Smart Launcher 6 Pro replica (SnapPageLayout,
  LEFT_RAIL, categories, widgets, folders, PIN hidden apps, CalcEvaluator,
  PinCrypto, LauncherConfigStore, WallpaperBlurHelper), preserved v1.3.0
  strengths, no removed classes or stale v1.2/v1.3 contracts. Icon Pack Studio
  instructions are honest personal-use export guidance (Library, Everywhere
  Transparently, menu, Export as APK) with zero bundled assets. Emulator CLI
  contracts (`--serial` scope, `--help` flags, dead flag rejection) remain
  unchanged and tested.
- `scripts/verify_device.sh` is Play-safe device-agnostic: asserts API >=31,
  verifies only `SET_WALLPAPER` install-time permission and forbidden permission
  absence, no Shizuku or permission grant/revoke steps, cold launches
  `MainActivity` and `MonoHomeActivity`, and its automated emulator flow verifies
  Left Rail Home, App Page tabs, live Search+Calculator, predictive back,
  frameless icon corner pixels, Hidden Apps PIN
  set/unlock/lockout-after-5-failures, widget add-cancel-add-remove, live
  wallpaper service registration, and fail-closed logcat crash/ANR/
  SecurityException checks. Its `--self-test` covers offline permission-dump
  fixtures and v2 capability-tier API fixtures (API 31-37 gates, including
  600dp column-cap anchors). No old theme backup/restore or privileged grant
  claims; `bash -n` passes.
- Binary/build accuracy: release APK `aapt2 dump permissions` prints ONLY
  `SET_WALLPAPER`; `aapt2 dump badging` shows versionCode 5, versionName `2.0.0`,
  minSdk 31, targetSdk 36; APK strictly below 320000 bytes (<320000); AAB exists
  and is valid zip with manifest/dex; `releaseRuntimeClasspath` prints `No
  dependencies`; zero `kotlin/`, `.kotlin_module`, PNG/JPG/WebP, `res/layout`;
  programmatic UI uses `UiFactory.dp()`/`UiFactory.sp()` with >=48dp targets and
  600dp centered column; release config keeps minify/shrinkResources and lint
  abort/checkReleaseBuilds; R8 keeps limited to `MainActivity`,
  `MonoHomeActivity`, `MonoLiveWallpaperService` and its `Engine` lifecycle
  methods.
- Check no script caches stale build reports from a previous run to claim
  success, no check swallows failures, no validator silently skips missing
  skill directories. Negative tests are run and cleaned up; leaving temporary
  fixtures in the repo is a hygiene defect.

## Dimension 7: Test Depth and Zero Regressions

Checklist:

- All twelve live suites pass 100 percent with 0 skipped/failures/errors:
  `ColorMathTest`, `ApiCapabilitiesTest`, `OemProfileTest`, `WallpaperMathTest`,
  `AppCatalogFilterTest`, `IconRenderMathTest`, `AppFilterParserTest`,
  `IconKnockoutMathTest`, `AppCategorizerTest`, `CalcEvaluatorTest`,
  `PinCryptoTest`, `HomeLayoutMathTest`; total 192 live tests at v2.0.0
  baseline (release gate floor at least 120), above the historical 44-test
  v1.1 floor and 79-test v1.3.0 baseline.
- Test coverage depth: `ColorMathTest` locks Rec.601 luminance rounding, hex
  parsing, preview accent styles/contrast; `ApiCapabilitiesTest` locks API 31-37
  boundaries including `supportsNativeMonochromeLayer` 33+,
  `supportsRenderEffectBlur` 31+, `supportsAppCategory` 26+,
  edge-to-edge/600dp gates; `OemProfileTest` locks vendor detection, ordered
  shortcut packages, grayscale guidance, live color notes; `WallpaperMathTest`
  locks matrices, center-crop, downsample, bounds, noise, LiveColorSeed values,
  hints 1/2, scrim 0..217; `AppCatalogFilterTest` locks sort/exclusion/search
  ranking/buckets/favorites normalization/category filtering;
  `IconRenderMathTest` locks sizing 48..192, cache budget 2..8 MB, FNV-1a
  shortcut ids max 64, badge foreground, Unicode-safe initials, IconVisualStyle/
  IconShape parsing; `AppFilterParserTest` locks XML parsing/XXE/limits;
  `IconKnockoutMathTest` locks knockout/flood-fill/optical crop/scale;
  `AppCategorizerTest` locks category mapping/overrides/custom/hidden;
  `CalcEvaluatorTest` locks arithmetic/non-expression/safety limits;
  `PinCryptoTest` locks salted iterated SHA-256/backoff/no plaintext;
  `HomeLayoutMathTest` locks four presets/non-overlap/clamping/stack wrap.
- Every review-discovered logic bug has a failing-first regression test added
  before the fix and kept permanently; tests cover boundary cases and failure
  paths, not tautologies.
- No skipped tests, no weakened assertions, no deleted baseline tests, no new
  test framework or dependency beyond JUnit 4.13.2 and test-only
  `org.json:json:20240303`; no `@Ignore` or new hiding suppressions.
- Full gate evidence shows passing test count at or above the 120-test gate
  floor (192 live at v2.0.0 baseline) with 0 skipped,
  0 failures, 0 errors, lint 0 errors / 0 warnings, zero forbidden deps, exact
  APK bytes strictly below 320000 (<320000), AAB bytes/structure valid, Play
  safety audit PASS with APK/AAB, device script syntax PASS, and
  `verify_device.sh --self-test` PASS. Full API 36 emulator E2E passes cleanly,
  including synthetic external icon pack APK install/uninstall fallback, Tier
  2/3 frameless transparent pixel proof (no chunky white boxes), LEFT_RAIL and
  preset layouts, snap pages, categories, folders, double-tap, calculator,
  hidden-app PIN lockout, widgets/stacks/popups, blur/Ultra Immersive,
  predictive back, memory trim, rotation, 2560x1600 tablet, 720x1600 compact,
  idle CPU/PSS stability, and zero FATAL EXCEPTION/ANR/SecurityException logcat.
- Positive and negative script tests are documented and performed; validator
  reports all categories PASS including symlinks, trigger disambiguation, stale
  documentation guards, documentation contracts, color matrix/mutability
  contracts, and guardrail regressions.

## Self-healing loop

1. Fresh Reviewer runs `run_full_gate.sh`, `python3 scripts/validate_skills.py`,
   `bash -n` on every skill script, and `scripts/verify_device.sh --self-test`,
   reads live files, and emits `VERDICT: FAIL` with defects in the mandatory
   format if anything fails.
2. Fixer owns only files named in defects, adds failing regression test first
   for logic defects, fixes root cause, never weakens checks, and reruns the
   full gate.
3. Dispatch a new Fresh Reviewer with zero prior history to re-audit all 7
   dimensions and every prior defect; do not accept author claims.
4. Commit only after gate and validator pass 100 percent; repeat up to 4
   rounds as needed, then escalate unresolved blockers.
5. Exit only with `VERDICT: PASS`, zero defects, all trigger cases and
   validator checks passing, valid symlinks, and recorded baseline evidence:
   192 live tests across twelve suites at v2.0.0 baseline (gate floor at least
   120) with 0 skipped, lint 0/0, release
   APK strictly below 320000 bytes (<320000), AAB built and valid, zero runtime
   dependencies, clean Play safety audit, and clean `verify_device.sh
   --self-test`.
