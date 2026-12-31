---
name: monoui-zero-bloat-java
description: "Use for any MonoUI feature, Java or UI source change, zero-runtime-dependency policy, layout or build change, APK or AAB size and dependency regression, MainActivity or launcher rotation and Activity recreation crash, Smart Launcher 6 replica snap pages categories, AppWidgetHost widgets, offline calculator evaluator, B&W wallpaper or gallery photo features, Text Only icon launcher and favorites, and immediate rejection of Material3, Compose, ViewPager2, XML libraries, XML layouts, Kotlin, Glide, Coil, Gson, or androidx libraries. Do NOT use for Play Store permission audits, bitmap ColorMatrix math, OEM Android compatibility matrices, or release review orchestration."
---

# MonoUI Zero-Bloat Java

Apply before editing any MonoUI (`com.monoui.app`) app file. Read
`references/forbidden-deps.md` whenever a feature suggests a library, image
loader, JSON library, ViewPager2, or XML layout; run
`scripts/check_apk_budget.sh` before claiming a change is done.

## Live v2.0.0 baseline (do not drift)

- Build: `app/build.gradle.kts` has namespace/applicationId `com.monoui.app`,
  compileSdk 36, minSdk 31, targetSdk 36, Java 17, versionCode 5,
  versionName `2.0.0`, `aidl = false`, release `isMinifyEnabled = true` plus
  `isShrinkResources = true`, and lint `abortOnError = true` plus
  `checkReleaseBuilds = true`. Release signing resolves `MONOUI_KEYSTORE_*`
  environment variables first, then `MONOUI_KEYSTORE_PROPS` or root
  `keystore.properties`; `-PrequireReleaseSigning=true` fails closed with
  `GradleException` when no valid keystore/file exists, and builds without that
  flag fall back to debug signing. Never commit `*.jks`, `*.keystore`,
  `keystore.properties`, or `*.pk8` and never read or print passwords.
- Zero runtime dependencies: `app/build.gradle.kts` contains no
  `implementation`, `api`, `compileOnly`, or `runtimeOnly` entries and no AIDL.
  Test-only dependencies are exactly `junit:junit:4.13.2` and
  `org.json:json:20240303`; they never ship. Any other dependency or dependency
  configuration is a regression.
- Pure Java 17 plus Android Framework SDK only. No Kotlin source, no
  Jetpack/Compose/AppCompat/Material/ViewPager2, and no XML layouts. Never create
  a `res/layout` directory; build UI programmatically. The only live XML
  resources are `app/src/main/AndroidManifest.xml`,
  `app/src/main/res/values/themes.xml`, vector drawables in
  `app/src/main/res/drawable/`, `app/src/main/res/mipmap-anydpi/ic_launcher.xml`,
  and `app/src/main/res/xml/mono_live_wallpaper.xml`. Zero bundled PNG, JPG, or
  WebP wallpapers or icons. NEVER copy or bundle Icon Pack Studio,
  Everywhere Transparently, Arcticons, or Lawnicons assets; external packs load
  dynamically at runtime.
- Forbidden libraries include `androidx.appcompat`, `androidx.activity`,
  `androidx.exifinterface`, `androidx.viewpager2`, `com.google.android.material`,
  `kotlin-stdlib`, `glide`, `coil`, `gson`, Shizuku artifacts, and any new
  runtime dependency. Reject Material3, Compose, ViewPager2, and XML-layout
  requests immediately and propose the Framework replacement in
  `references/forbidden-deps.md`; do not make a partial dependency edit or
  suppress lint.
- Keep JVM tests green: 189 live tests at v2.0.0 across twelve pure-JVM suites
  (release gate floor at least 120, 0 skipped) under
  `app/src/test/java/com/monoui/app/core/`: `ColorMathTest`,
  `ApiCapabilitiesTest`, `OemProfileTest`, `WallpaperMathTest`,
  `AppCatalogFilterTest`, `IconRenderMathTest`, `AppFilterParserTest`,
  `IconKnockoutMathTest`, `AppCategorizerTest`, `CalcEvaluatorTest`,
  `PinCryptoTest`, and `HomeLayoutMathTest`, all at 100 percent with 0 skipped
  or failures. Keep `lintRelease` at 0 errors and 0 warnings, and keep the
  release APK strictly below 320000 bytes (v1.3.0 reference 123998 bytes;
  v2.0.0 target 180000-260000 bytes). Never weaken minify, shrinkResources, lint
  `abortOnError`, or `checkReleaseBuilds`.
- `bundleRelease` must produce the release AAB at the Gradle bundle output path;
  both release APK and AAB must build cleanly. Never add Kotlin metadata,
  unshrinkable resources, or AIDL.

## Mandatory rules

- UI dimensions use `UiFactory.dp(Context, float)` and
  `UiFactory.sp(Context, float)` in `app/src/main/java/com/monoui/app/ui/UiFactory.java`.
  Never introduce raw pixel literals; the only acceptable
  `TypedValue.COMPLEX_UNIT_PX` call is paired with `UiFactory.sp(...)` as already
  done in `MainActivity` and `UiFactory`.
- Touch targets: every clickable or toggleable control has at least 48dp minimum
  height and width (`UiFactory.TOUCH_TARGET_DP = 48f`). Preserve 48dp minimums
  on buttons, chips, switch rows, edit text, category tabs, folders, dialogs,
  search, and drawer/grid rows.
- Wide screens: on tablets, foldables, or windows at least 600dp wide, the live
  `MainActivity` Studio Hub and `MonoHomeActivity` cap the content column at
  600dp and center it horizontally through `UiFactory.cappedContentWidth(...)`;
  never let cards or launcher grids span a full-width 1000dp+ window.
- Pure-JVM logic stays free of `android.*` imports and testable on the JVM:
  `ApiCapabilities`, `OemProfile`, `ColorMath`, `WallpaperMath`,
  `AppCatalogFilter`, `IconRenderMath`, `AppFilterParser`, `IconKnockoutMath`,
  `AppCategorizer`, `CalcEvaluator`, `PinCrypto`, `HomeLayoutMath`, and
  `LauncherConfigModels`. Keep `CalcEvaluator` a safe recursive-descent parser
  (no ScriptEngine, no reflection; reject expressions over 64 chars or nesting
  deeper than 16; non-expressions such as words return `isExpression = false`).
- Smart Launcher replica UI: `ui/SnapPageLayout.java` is a custom horizontal
  snap `ViewGroup` using `Scroller`/`VelocityTracker` and touch-slop
  horizontal-vs-vertical interception; zero `ViewPager2`/AndroidX. Pages are
  optional Widget Page, Home Page, and Auto-Categorized App Page. `HomePageView`
  defaults to `LEFT_RAIL` (thin large `TextClock`, date, `AlarmManager`
  next-alarm line updated via `ACTION_NEXT_ALARM_CLOCK_CHANGED` with zero
  polling, optional weather widget slot, left rail up to 7 icons, bottom 2x5
  thumb grid, search pill) and supports `CLASSIC_GRID`, `BOTTOM_CLUSTER`, and
  `FLOWER_ARCH` from `HomeLayoutMath`, which reserves the bottom search-pill
  band so the 2x5 grid and presets never overlap the pill. `CategoryAppPageView`
  shows the six SL6 categories plus custom categories, All, and PIN-gated
  Hidden; `AppCategorizer` maps `ApplicationInfo.category` ints 0..7 and offline
  keyword rules, with user overrides winning and hidden keys canonicalized
  (trim + `.Cls` to `pkg.Cls`) consistently so hidden apps never leak into
  visible or custom buckets.
- Widgets: `WidgetHostController` wraps `AppWidgetHost` with fixed `HOST_ID`
  0x4D4F4E4F and `AppWidgetManager`; `startListening()`/`stopListening()` are
  balanced in `onStart()`/`onStop()` inside try/catch `RuntimeException`;
  allocate/delete appWidgetIds fail closed (delete leaked IDs on cancel/fail);
  `LauncherConfigModels.countWidgetIdOwners`/`isWidgetIdReferencedElsewhere`
  track AppWidget ownership across header, widget-stack occurrences, and HomeSlot
  double-tap popup references, and `deleteWidgetIfUnreferenced` deletes an ID
  only when its owner count reaches zero; header weather slot, Widget Page
  stacks, and popup widgets detach cleanly on dismiss. No widget work requires
  `INTERNET`.
- Icons: `IconGrayscaleRenderer` implements the 3-tier frameless transparent
  pipeline (Tier 1 `ExternalIconPackLoader` via `createPackageContext(pkg, 0)`
  and never `CONTEXT_INCLUDE_CODE`; Tier 2 API 33+ `getMonochrome()` only with
  background discarded, optical crop, `PorterDuff.Mode.SRC_IN` tint (Tier 2
  only); Tier 3 foreground/legacy iterative non-recursive flood-fill knockout,
  `convertToMonochromeGlyph` direct RGB glyph assignment, >99%-erasure fail-safe
  restoring the frameless original, optical destination; `LEGACY_BOXED`
  explicit opt-in). It
  renders off-main on a bounded executor (2 threads, shut down in `onDestroy`)
  with a heap-budgeted `LruCache` (2 to 8 MB, heap/24; key includes component,
  style, pack, tint, shape, px, day), never recycles cached or attached
  bitmaps, and clears ImageView bindings before evicting or shutting down.
  Delegate fine-grained bitmap/knockout math to the bitmap skill.
- Security logic: `PinCrypto` accepts only 4..8 ASCII digits, stores
  `iterations:saltHex:hashHex` (16-byte `SecureRandom` salt, 10000-round
  SHA-256), verifies with constant-time `MessageDigest.isEqual`, and applies
  exponential lockout backoff after 5 failures; never store, log, or return
  plaintext PIN digits. `LauncherConfigStore` persists schema-versioned
  fault-tolerant JSON in `MODE_PRIVATE` SharedPreferences and migrates v1.3.0
  favorite keys into initial `LEFT_RAIL` slots. `WallpaperBlurHelper` uses
  `RenderEffect.createBlurEffect` on API 31+ and guards
  `Window.setBackgroundBlurRadius` with `WindowManager.isCrossWindowBlurEnabled()`.
- Activity recreation and lifecycle: `MainActivity` preserves wallpaper
  filter/style/target/URI/mode, icon style/pack/shape/scale, layout
  preset/blur/scrim/immersive/gesture settings, live color seed, and auto-launch
  state across rotation and Monet-triggered recreation. Keep UI listener guards
  (`isSyncingUi`/`isUpdatingEditor` where present) around programmatic updates.
  `MonoHomeActivity` preserves favorites/slots, icon style, search/drawer state
  where appropriate; predictive back closes dialogs, closes Search/Calc, exits
  Edit Mode, returns from Widget/App page to Home, consumes silently on clean
  Home, and never calls `finish()` or handles `KEYCODE_BACK`. `onDestroy()`
  clears ImageView bindings before cache eviction and deregisters
  `LauncherApps.Callback`, alarm-clock receiver, preference listeners, back
  callbacks, blur listeners, and executors.
- `UiFactory` stays stateless: no static `Context`, `View`, `Activity`, or
  `Bitmap` references; views own their resources and `onDestroy` cleans up async
  work. `MainActivity.onDestroy()` shuts down engines, clears view bindings, and
  clears/recycles cached preview bitmaps.
- Preserved v1.3.0 engines stay rules-bound: `WallpaperEngine`/`WallpaperMath`/
  `WallpaperSectionView`/`PreviewCard` use framework `ImageDecoder`
  (`ALLOCATOR_SOFTWARE`, `setMutableRequired(true)`, power-of-two
  `setTargetSampleSize`), `Canvas`/`ColorMatrix`, recycle in `finally`, and
  never write System settings or theme JSON. `AppCatalog` queries MAIN/LAUNCHER
  through the API 33+ `ResolveInfoFlags.of`/API 31-32 int overload, registers
  and unregisters `LauncherApps.Callback`, and launches explicit components
  safely. `MonoLiveWallpaperService` is a static renderer only with zero
  polling/animation loops, off-main decode/render, `WallpaperColors` hints and
  `notifyColorsChanged()` in try/catch, Canvas unlock plus temp bitmap recycle
  in `finally`. `ShortcutPinHelper` renders frameless shortcut icons off-main,
  posts `requestPinShortcut` on main, and catches `IllegalArgumentException`,
  `IllegalStateException`, and `SecurityException`.
- Never add `INTERNET`, `QUERY_ALL_PACKAGES`, storage/media, notification
  listener, exact-alarm, location, or foreground-service permissions,
  `CONTEXT_INCLUDE_CODE`, `allowBackup="true"`, Shizuku/privileged code, or new
  exported components for a UI or dependency change. The manifest baseline is
  `app/src/main/AndroidManifest.xml`: only install-time `SET_WALLPAPER`,
  `allowBackup="false"`, `enableOnBackInvokedCallback="true"`, explicit
  `android:exported` components, and queries for MAIN/LAUNCHER, MAIN/HOME,
  SET_WALLPAPER, PICK_IMAGES, standard icon-pack theme intents (ADW, Nova,
  Tesla, AndDoes, GO, OnePlus), `ginlemon.iconpackstudio` only for installed
  state checks, and the OEM packages actually queried by
  `OemProfile`/`SystemSettingsNavigator`. Keep R8 rules in
  `app/proguard-rules.pro` limited to `MainActivity`, `MonoHomeActivity`, and
  `MonoLiveWallpaperService` lifecycle entry points (including
  `onActivityResult`, `onStart`, `onStop`, `onTrimMemory`,
  `onSaveInstanceState`, `onRestoreInstanceState`, `onNewIntent`, `onDestroy`,
  `onConfigurationChanged`, `onCreateEngine`).

## Verification gate

Run from repo root. Default shell `java` may be Java 8; the script auto-detects
JDK 17 and exports `JAVA_HOME`/`PATH` before calling `./gradlew`.

```bash
.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh
.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh --max-bytes 320000
.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh --max-bytes 1000
.agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh
.agents/skills/adversarial-android-review/scripts/run_full_gate.sh
```

Pass criteria: the first two budget commands exit 0 and print machine-readable
lines `apk_bytes=N` below 320000, `forbidden_deps=0`, and `RESULT: PASS`. The
third command must exit non-zero, proving the budget gate works. The script
fails if the APK is missing, if the release runtime classpath is not
`No dependencies`, if `app/build.gradle.kts` declares any
`implementation`/`api`/`compileOnly`/`runtimeOnly` dependency, if unzip lists
PNG/JPG/JPEG/WebP entries, `kotlin/`, `.kotlin_module`, or `res/layout` entries,
if any `res/layout` directory or symlink exists outside `.git`/build outputs,
or if the dependency query fails or reports forbidden artifacts. Run the Play
safety audit default and with `--apk`/`--aab` for merged permissions; it must
print `RESULT: PASS`. The full gate enforces a 120-test floor across twelve
suites (189 live tests at v2.0.0 baseline) with 0 skipped, lint 0 errors /
0 warnings, release APK below
320000 bytes, and a valid release AAB. For manual Gradle runs, set
`JAVA_HOME="$HOME/.local/opt/jdk17"` and prepend `$JAVA_HOME/bin` to `PATH`, or
use another installed JDK 17+.
