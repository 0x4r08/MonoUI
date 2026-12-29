# MonoUI Adversarial Release Review Rubric

Use this rubric in a fresh context with zero prior authoring history. The
reviewer is a hostile principal engineer: read live files, run the gate and
validator, attempt real negative tests, and require zero defects before
`VERDICT: PASS`. This rubric applies to MonoUI v1.3.0 and future app changes.

## Baseline evidence (v1.3.0)

Verified on the live repository:

- Unit tests: 79 passing with 0 skipped across six pure-JVM suites under
  `app/src/test/java/com/monoui/app/core/`: `ColorMathTest` (18),
  `ApiCapabilitiesTest` (5), `OemProfileTest` (9), `WallpaperMathTest` (25),
  `AppCatalogFilterTest` (12), and `IconRenderMathTest` (10). The historical
  44-test v1.1 floor is exceeded; all six suites must stay at 100 percent with
  zero skipped/failures/errors.
- `lintRelease`: 0 errors / 0 warnings; report text `No issues found.` and
  empty lint XML issue list.
- Release APK: strictly below 180000 bytes at
  `app/build/outputs/apk/release/app-release.apk`; release AAB at
  `app/build/outputs/bundle/release/app-release.aab` must build via
  `bundleRelease`. Build config `app/build.gradle.kts` enables release minify
  and resource shrinking with `app/proguard-rules.pro`.
- Zero runtime dependencies: `app/build.gradle.kts` has no `implementation`,
  `api`, `compileOnly`, or `runtimeOnly` entries and sets `aidl = false`. Only
  `testImplementation("junit:junit:4.13.2")` and
  `testImplementation("org.json:json:20240303")` are permitted.
- Build facts: namespace/applicationId `com.monoui.app`, compileSdk 36,
  minSdk 31, targetSdk 36, Java 17, versionCode 4, versionName `1.3.0`,
  framework-only programmatic UI, no XML layout directory, release minify and
  resource shrinking, lint `abortOnError`/`checkReleaseBuilds`. External release
  signing resolves env first then `MONOUI_KEYSTORE_PROPS`/`keystore.properties`,
  fails closed with `-PrequireReleaseSigning=true`, and never logs secrets.
- `git diff app/` must be completely empty for skill-only setup work; for
  intentional v1.3.0 app work, use the full gate and emulator evidence below.
- Live architecture paths: `app/src/main/AndroidManifest.xml`;
  `app/proguard-rules.pro`; `app/build.gradle.kts`; `scripts/verify_device.sh`
  (with `--self-test` offline permission/API fixtures); Java sources under
  `app/src/main/java/com/monoui/app/` including `MainActivity`,
  `MonoHomeActivity`, `wallpaper/MonoLiveWallpaperService`, `core/ApiCapabilities`,
  `core/OemProfile`, `core/ColorMath`, `core/ThemeStyle`, `core/WallpaperMath`,
  `core/WallpaperEngine`, `core/AppCatalogFilter`, `core/AppCatalog`,
  `core/IconRenderMath`, `core/IconGrayscaleRenderer`, `core/MonoPreferences`,
  `core/ShortcutPinHelper`, `core/SystemSettingsNavigator`, and programmatic UI
  under `app/src/main/java/com/monoui/app/ui/`.
- Live v1.3.0 features present in the tree: Play-safe zero-Shizuku manifest and
  zero runtime dependencies; B&W HOME launcher `MonoHomeActivity` with favorites
  cap 6, searchable app drawer, Text-Only mode, and predictive back; static
  `MonoLiveWallpaperService` with WallpaperColors hints; `WallpaperEngine`
  software ImageDecoder + ColorMatrix pipeline plus atomic app-private live
  wallpaper PNG; off-main `IconGrayscaleRenderer` with heap-budgeted LruCache;
  `ShortcutPinHelper` optional pinned shortcuts; `SystemSettingsNavigator`
  built-in settings fallbacks; universal API 31-37 tiering in
  `ApiCapabilities`/`OemProfile`; responsive 600dp centered UI. Label only
  genuinely future work as planned.

## Output format

Begin with a single `PASS` or `FAIL` verdict for the review. Report each
dimension with a `PASS` or `FAIL` line. Report every defect using the mandatory
format:

```
PASS/FAIL + [Severity] File:Line — Root Cause — Required Fix
```

Severity is exactly `BLOCKER`, `MAJOR`, or `MINOR`:

- `BLOCKER`: build failure, security/Play policy violation, false-pass
  guardrail, hallucinated live path, regression of baseline
  tests/lint/APK/AAB, or broken routing.
- `MAJOR`: violated contract rule, missing negative test, unsafe bitmap/
  icon/lifecycle pattern, premature bitmap recycle, polling loop, weak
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

## Dimension 1: Zero-Shizuku Play/UPI Purity

Checklist:

- Manifest `app/src/main/AndroidManifest.xml` declares exactly one permission:
  `android.permission.SET_WALLPAPER` in the exact android namespace. Reject any
  other permission, including `INTERNET`, `WRITE_SECURE_SETTINGS`,
  `moe.shizuku.manager.permission.API_V23`, `QUERY_ALL_PACKAGES`,
  `BIND_ACCESSIBILITY_SERVICE`, `READ_MEDIA_IMAGES`, `READ_EXTERNAL_STORAGE`,
  `WRITE_EXTERNAL_STORAGE`, `REQUEST_DELETE_PACKAGES`, `RECEIVE_BOOT_COMPLETED`,
  and any foreground-service permission. Reject `uses-permission-sdk-23` extras
  and `tools:name` spoofs; only exact `android:name` counts.
- `application` sets `android:allowBackup="false"` exactly under the android
  namespace; `tools:allowBackup="false"` does not satisfy it. Manifest keeps
  `enableOnBackInvokedCallback="true"`.
- Components are only `MainActivity` (LAUNCHER, `singleTop`), `MonoHomeActivity`
  (HOME, `Theme.MonoUI.Home`, `singleTask`, `clearTaskOnLaunch`,
  `stateNotNeeded`, `excludeFromRecents`), and `MonoLiveWallpaperService`
  (`BIND_WALLPAPER`, metadata `res/xml/mono_live_wallpaper.xml`). No Shizuku
  provider, tile service, AccessibilityService, broadcast receiver, or extra
  exported component.
- Queries are exactly MAIN/LAUNCHER, MAIN/HOME, SET_WALLPAPER, PICK_IMAGES, and
  the eleven OEM wallpaper/personalization packages resolved by live code
  (`com.google.android.apps.wallpaper`, `com.android.wallpaper`,
  `com.motorola.personalize`, `com.samsung.android.app.dressroom`,
  `com.samsung.android.themestore`, `com.android.thememanager`,
  `com.miui.miwallpaper`, `com.oplus.wallpapers`,
  `com.heytap.themestore`, `com.nothing.wallpaper`, `com.bbk.theme`). No
  `QUERY_ALL_PACKAGES`, no Shizuku package query, no unqueried package.
- Zero Shizuku or privileged code anywhere under `app/src/main/`, including
  comments: case-insensitive Shizuku references, `IPrivilegeService`,
  `WRITE_SECURE_SETTINGS`, `ShizukuGrant`, `pm grant`, `content update`,
  `Runtime.getRuntime().exec(`, `Runtime.exec(`, `ProcessBuilder`, `sh -c`,
  `/system/bin/sh`. No AIDL files and no privileged shell bridge.
- `app/build.gradle.kts` has zero `implementation`/`api`/`compileOnly`/
  `runtimeOnly` dependencies, `aidl = false`, and only the two test dependencies.
  `app/proguard-rules.pro` keeps only `MainActivity`, `MonoHomeActivity`, and
  `MonoLiveWallpaperService` lifecycle callbacks; no Shizuku keep rules.
- `SystemSettingsNavigator` uses only built-in settings intents with
  resolve/try-catch fallbacks: `ROLE_HOME` request then `ACTION_HOME_SETTINGS`
  then `ACTION_SETTINGS`; Color Correction literal action only behind
  `resolveActivity` + try/catch then Accessibility/Display/Settings; wallpaper
  OemProfile shortcuts then `ACTION_SET_WALLPAPER` then Display/Settings; live
  wallpaper `ACTION_CHANGE_LIVE_WALLPAPER` with component extra then chooser then
  `ACTION_SET_WALLPAPER`; App Info details settings. No AccessibilityService, no
  privileged settings write. UPI/Play purity also requires no overlay abuse,
  background polling, foreground services, or surprise permissions.
- Run `.agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh`
  default and with `--apk`; both must exit 0 with `RESULT: PASS`. Prove negative
  detection with temporary fixtures outside the repo: manifest declaring
  `INTERNET` fails; `tools:allowBackup="false"` without exact android attribute
  fails; source with `Runtime.getRuntime().exec("sh -c id")` or a Shizuku word
  fails with `file:line`; empty source with zero Java files fails closed;
  permissions file with a forbidden permission fails and a clean file with only
  `SET_WALLPAPER` passes; missing `aapt2`/APK fails closed. Clean up fixtures.
- No secrets or signing material in repo/logs; `-PrequireReleaseSigning=true`
  must fail closed when keystore material is invalid/missing.

## Dimension 2: Launcher Reliability and UX

Checklist:

- `MonoHomeActivity` is a B&W `CATEGORY_HOME` launcher with
  `Theme.MonoUI.Home`, `singleTask`, `clearTaskOnLaunch`, `stateNotNeeded`, and
  `excludeFromRecents`; it never finishes on Home back and closes drawer/clears
  search first. API 33+ registers `OnBackInvokedCallback` through
  `OnBackInvokedDispatcher` guarded by `ApiCapabilities.supportsPredictiveBackApi`;
  no `KEYCODE_BACK` handling. Manifest sets `enableOnBackInvokedCallback="true"`.
- Home role flow: `SystemSettingsNavigator.isDefaultHome` checks
  `RoleManager.isRoleHeld(ROLE_HOME)` then `resolveActivity(MAIN/HOME)`;
  `createDefaultHomeRoleIntent` returns `createRequestRoleIntent(ROLE_HOME)` only
  when available and not held, else null; `openDefaultHomeSettings` falls back
  to `ACTION_HOME_SETTINGS` then `ACTION_SETTINGS` inside try/catch.
- `AppCatalog` queries launchable activities using `queryIntentActivities` with
  `PackageManager.ResolveInfoFlags.of` at API 33+ and the int overload at API
  31-32, excludes MonoUI itself, sorts alphabetically, refreshes via
  `LauncherApps.Callback` registered and unregistered safely, delivers updates
  on main, and launches explicit component intents catching
  `ActivityNotFoundException`/`SecurityException`.
- `AppCatalogFilter` owns alphabetical sort, package exclusion, Unicode/diacritic
  safe search filtering with ranked results, bucket headers, favorites cap 6 via
  `MAX_FAVORITES = 6`, normalization against installed keys, and toggle results;
  `AppCatalogFilterTest` covers the 11 live cases including favorites cap and
  search.
- `IconGrayscaleRenderer` renders off-main on one daemon executor, deduplicates
  pending callbacks, uses a heap-budgeted `LruCache` (2..8 MB or heap/24, 4 bytes
  per ARGB pixel), never recycles cached or attached bitmaps, evicts via
  `evictCache` after view bindings are cleared, and shuts down/deregisters
  pending work. `IconRenderMath` clamps icon sizes 48..192px, creates
  deterministic `mono_pin_..._...` FNV-1a shortcut ids at most 64 chars, selects
  badge foreground through `ColorMath`, and returns Unicode-safe fallback
  initials for null/blank/control/emoji labels.
- Icon styles are exactly `MONO_LIGHT`, `MONO_DARK`, `MONO_NOIR`, `TEXT_ONLY`;
  style name parsing is null-safe/case-insensitive with `MONO_LIGHT` default.
  `TEXT_ONLY` renders a centered fallback initial; other styles apply the
  matching ColorMatrix preset and clip to a rounded plate.
- `ShortcutPinHelper` supports `ShortcutManager.requestPinShortcut`; renders a
  fresh shortcut icon off-main via `IconGrayscaleRenderer.renderForShortcut`
  (which throws on main looper), truncates labels by code points, posts
  `requestPinShortcut` to main, catches `IllegalArgumentException`,
  `IllegalStateException`, and `SecurityException` (plus safe runtime failure),
  returns failure messages without crashing, and recycles caller-owned shortcut
  bitmaps.
- `MonoPreferences` uses SharedPreferences `monoui_prefs`, stores favorites,
  icon style, show clock, auto-launch single match, home scrim 0..85, wallpaper
  filter/style/target/mode, live color seed, live photo flag/URI/revision, and
  notifies live wallpaper listeners. State survives rotation/recreation in
  `MainActivity`/`MonoHomeActivity`; no raw pixel literals; 48dp minimum touch
  targets; 600dp centered cap via `UiFactory.cappedContentWidth`.
- `MonoHomeActivity`/`MainActivity` `onDestroy` clears ImageView bindings before
  eviction, deregisters `LauncherApps.Callback`, preference listeners, back
  callbacks, shuts down executors, and clears/recycles preview bitmaps. Review
  for stale callbacks, leaks, crashes, and lost state.

## Dimension 3: Graphics, Caching, and Battery

Checklist:

- `WallpaperEngine` follows `.agents/skills/android-bitmap-wallpaper/SKILL.md`
  and `references/color-matrix-math.md` exactly, with `WallpaperMathTest` and
  `ColorMathTest` locking math.
- No bitmap decode, pixel loop, noise generation, icon render, or
  `WallpaperManager.setBitmap()` on main thread; use one single-thread
  `ExecutorService` per engine shut down in `onDestroy()`, guard UI callbacks,
  and recycle owned bitmaps in `finally`.
- Decode only with `ImageDecoder` using `ALLOCATOR_SOFTWARE`,
  `setMutableRequired(true)`, and a power-of-two `setTargetSampleSize` computed
  from header bounds/cap via `WallpaperMath.computeDownsampleFactor` (1, 2, 4,
  8, ... smallest keeping capped dimension within cap). No `BitmapFactory`
  full-resolution decode, no HARDWARE bitmaps, mutable software bitmap required
  for `setPixels()`, no 108MP OOM path. Preview decode tightens to a 1024px long
  edge; wallpaper decode permits up to 3840px safety cap.
- Bulk pixel work only: one `getPixels()` and one `setPixels()`; deterministic
  xorshift32 noise uses nonzero 32-bit seed (zero mapped to `0x6D2B79F5`), exact
  13/17/5 shifts, `x & 0xFF` byte, opaque ARGB array, single `setPixels` call,
  identical seed equals identical bitmap, luminance bounded by `minLum`/`maxLum`.
  Reject time-seeded nondeterminism.
- Every owned/intermediate bitmap has a guaranteed recycle path in `finally`,
  runs off main, and never recycles a bitmap still attached to a visible view;
  `PreviewCard` backdrop is cleared before recycling cached preview bitmaps in
  `MainActivity.onDestroy()`. Double-tap Apply lock uses single in-flight job,
  disabled button, atomic `AtomicBoolean.compareAndSet(false, true)`, guard
  reset and button re-enable on main after completion; one-tap/icon actions use
  equivalent fail-closed guards.
- Geometry: phone portrait normalization below 600dp smallest width;
  tablets/foldables at 600dp or wider keep natural bounds with long edge capped
  at 3840px; center-crop returns `[left, top, right, bottom]` using max of scale
  factors, wider source crops X, taller source crops Y, long math and clamps; no
  stretch. `WallpaperMathTest` covers phone rotated landscape, tablet landscape,
  oversized 8K tablet cap, and invalid bounds fallback.
- ColorMatrix constants match reference exactly in 0..255 matrix units:
  TRUE_GRAYSCALE weight rows 0.299/0.587/0.114 offset 0; NOIR_HIGH_CONTRAST
  rows 0.4485/0.8805/0.171 offset -76.5; OLED_DIMMED rows
  0.22425/0.44025/0.0855 offset 0; SOFT_MATTE rows 0.2392/0.4696/0.0912 offset
  20.4; alpha row `[0, 0, 0, 1, 0]` everywhere. `WallpaperMath.buildGrayscaleColorMatrix`
  returns fresh cloned arrays; `ColorMath` Rec.601 weights round/clamp 0..255.
- `IconGrayscaleRenderer` cache budget invariant: `computeCacheByteBudget`
  clamps `maxHeap / 24` to 2..8 MB, negative/non-positive heap returns 2 MB;
  `computeIconByteCount` is overflow-safe positive; `getCachedIcon` never returns
  recycled bitmaps; `onTrimMemory` evicts at UI hidden or level 10+; `shutdown`
  shuts executor, clears pending, evicts; no cached/attached bitmap recycle.
- Live wallpaper battery safety: `MonoLiveWallpaperService` has zero polling,
  animation, delayed-post, or foreground/background service loops; decodes/renders
  off-main when needed; `onComputeColors` returns `WallpaperColors` with hint
  `HINT_SUPPORTS_DARK_TEXT = 1` for light seeds and
  `HINT_SUPPORTS_DARK_THEME = 2` for dark seeds, calls `notifyColorsChanged()`
  in try/catch; Canvas unlock and temporary bitmap recycle happen in `finally`.
- `WallpaperMath.LiveColorSeed` values match reference exactly (`PURE_DARK`,
  `SOFT_SLATE`, `WARM_ASH`, `MONO_LIGHT` ARGB triples and dark flags);
  `fromName` null-safe/case-insensitive with `PURE_DARK` fallback;
  `clampScrimAlpha` clamps 0..85 to 0..217 (e.g., 0->0, 85->217); some OEM
  Monet engines ignore pure seeds and may show muted blue after screen off/on,
  documented via `OemProfile.getLiveWallpaperColorNote`.
- Live photo export: `WallpaperEngine.saveLiveWallpaperPhotoAsync` writes PNG to
  app-private `live_bw_wallpaper.png.tmp`, best-effort fsync, atomic move to
  `live_bw_wallpaper.png` with `REPLACE_EXISTING` + `ATOMIC_MOVE` and fallback;
  error deletes temp; source/output recycled in `finally`;
  `clearLiveWallpaperPhoto` deletes target/temp and restores procedural mode;
  `decodeLiveWallpaperFile` enforces software/mutable/power-of-two checks and
  caller-owned recycle. No theme settings or SystemUI JSON writes anywhere.

## Dimension 4: Universal API 31-37 and OEM Correctness

Checklist:

- `app/build.gradle.kts` keeps minSdk 31, compileSdk 36, targetSdk 36, Java 17;
  support across API 31-37 uses pure capability/OEM tiering with zero hardcoded
  single-phone assumptions.
- Live pure classes `ApiCapabilities`, `OemProfile`, `WallpaperMath`,
  `ColorMath`, `AppCatalogFilter`, and `IconRenderMath` have zero `android.*`
  imports and take explicit `sdkInt`/string arguments.
- `ApiCapabilities` API and boundaries:
  `supportsSystemPhotoPicker` false at 32/true 33+;
  `supportsThemedIcons` false 32/true 33+;
  `supportsAutoForcedThemedIcons` false 35/true 36+;
  `supportsPredictiveBackApi` false 32/true 33+;
  `supportsWallpaperColorHints` true API 27+ (always true 31-37);
  `supportsRoleHome` true API 29+ (always true 31-37);
  `requiresEdgeToEdge` both sdk and target 35+ (live target 36 enforced 35-37);
  `enforcesLargeScreenResizability` both 36+ at 600dp.
  `ApiCapabilitiesTest` covers these boundaries; `OemProfileTest` covers vendor
  detection, ordered packages, notes/tips.
- Photo Picker: API 31-32 `Intent.ACTION_OPEN_DOCUMENT`; API 33+
  `MediaStore.ACTION_PICK_IMAGES` with fallback guarded by `TIRAMISU` and
  `supportsSystemPhotoPicker`; manifest PICK_IMAGES query; zero storage/media
  permissions.
- Predictive back: API 33+ `OnBackInvokedCallback` in `MonoHomeActivity`, never
  finishes on Home back; API 31-32 path does not finish; no `KEYCODE_BACK`.
- Edge-to-edge: `MainActivity`/`MonoHomeActivity` consume
  `WindowInsets.Type.systemBars()` non-cumulatively (`MonoHomeActivity` also
  `ime()`); below API 35 window opts in with `setDecorFitsSystemWindows(false)`;
  target 36 enforces edge-to-edge API 35-37; transparent bars in `themes.xml`.
- 600dp resizability: both activities cap/center content at 600dp via
  `UiFactory.cappedContentWidth`; wallpaper bounds preserve natural
  tablet/foldable aspect and normalize phone portrait; verify with emulator
  `wm size`/`wm density`.
- OEM guidance in `.agents/skills/android-monet-oem-compat/` covers Pixel,
  Motorola, Samsung One UI, Xiaomi/Redmi/POCO HyperOS, OnePlus/OPPO/Realme,
  Nothing, Vivo/iQOO with accurate built-in settings fallbacks and honest live
  Monet caveats. Manifest package queries exactly match packages queried by
  `OemProfile`/`SystemSettingsNavigator`; do not invent packages or add
  `QUERY_ALL_PACKAGES`.
- Themed icons: adaptive `ic_launcher_monochrome.xml` backs the launcher
  `monochrome` layer; API 31-32 guidance points to built-in grayscale; API 33+
  opt-in, API 36+ auto-forced; local icon replacement is
  `IconGrayscaleRenderer` plus optional `ShortcutPinHelper`, with zero
  privileged toggle or overlay permission.
- No stale claims: docs and code must not claim a live SystemUI theme JSON
  writer, theme-key application, Shizuku toggle, Quick Settings tiles,
  AccessibilityService, or privileged settings permission.

## Dimension 5: Binary, AAB, and Build Integrity

Checklist:

- Release APK must be strictly below 180000 bytes; run `run_full_gate.sh` and
  confirm printed bytes; any unexplained delta for skill-only work is BLOCKER.
- Release AAB must exist at
  `app/build/outputs/bundle/release/app-release.aab`, be a readable zip with
  `base/manifest/AndroidManifest.xml` and `base/dex/classes.dex`, and build from
  `./gradlew bundleRelease`; record exact AAB bytes in gate evidence.
- Run `.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh`; it
  must print machine-readable `apk_bytes=N`, `forbidden_deps=0`, and
  `RESULT: PASS`, with zero forbidden deps and APK bytes matching `wc -c`.
- Verify zero runtime dependency freeze directly in `app/build.gradle.kts`: no
  `implementation`, `api`, `compileOnly`, or `runtimeOnly` entries; `aidl = false`;
  test deps are exactly JUnit 4.13.2 and `org.json:json:20240303` (must not
  ship). Reject forbidden artifacts: appcompat, activity, exifinterface,
  material, kotlin-stdlib, glide, coil, gson, Shizuku/rikka, Compose, Kotlin, or
  any new runtime artifact.
- Verify XML allowlist only: `app/src/main/AndroidManifest.xml`,
  `app/src/main/res/values/themes.xml`, vector drawables in
  `app/src/main/res/drawable/`, `app/src/main/res/mipmap-anydpi/ic_launcher.xml`,
  and `app/src/main/res/xml/mono_live_wallpaper.xml`. Zero `res/layout*`
  directories/symlinks and zero bundled PNG/JPG/JPEG/WebP, `kotlin/`, or
  `.kotlin_module` entries in APK.
- Verify programmatic UI uses `UiFactory.dp()`/`UiFactory.sp()` with 48dp
  minimum touch targets; `MainActivity` and `MonoHomeActivity` implement 600dp
  max centered column via `UiFactory.cappedContentWidth`; no raw pixel literals.
- Check release config keeps `isMinifyEnabled = true`,
  `isShrinkResources = true`, lint `abortOnError = true`,
  `checkReleaseBuilds = true`, external release signing fail-closed behavior,
  and R8 keeps limited to `MainActivity`, `MonoHomeActivity`,
  `MonoLiveWallpaperService` and its `Engine` lifecycle methods; no Shizuku/AIDL
  keep rules.
- Run `audit_play_safety.sh --apk` against the built APK; permissions must be
  exactly `SET_WALLPAPER` with no extra/forbidden entries, and missing `aapt2`
  or bad dump must fail closed.

## Dimension 6: Skills, Documentation, and Guardrails

Checklist:

- Every guardrail script fails closed on real violations and never prints a
  passing result when inputs are missing, empty, malformed, or stale.
- `check_apk_budget.sh`: positive live run passes; `--max-bytes 1000` fails
  nonzero; missing APK fails; forbidden dependency output or static Gradle
  `implementation`/`api`/`compileOnly` fails; `releaseRuntimeClasspath` without
  `No dependencies` fails closed; layout directory/symlink detection fails;
  APK raster/kotlin/layout entries fail. Output contract includes `apk_bytes=N`,
  `forbidden_deps=N`, `RESULT: PASS`.
- `audit_play_safety.sh`: positive live repo default run passes; `--apk` with
  merged permissions passes when only `SET_WALLPAPER`; negative fixtures
  (source Shizuku/exec/multiline/spaced ProcessBuilder/sh, empty source,
  zero Java files, manifest forbidden permissions/spoofs/non-manifest root,
  permissions-file forbidden/empty, missing/bad aapt2/APK, Gradle runtime deps
  or aidl true, ProGuard Shizuku rule) all fail nonzero with `file:line` where
  applicable and `RESULT: FAIL`. Missing source/manifest arguments fail closed;
  scans every production file; options `--root`, `--src`, `--manifest`,
  `--gradle`, `--proguard`, `--permissions-file`, `--apk`, `--aab` work.
- `run_full_gate.sh`: stops on first failure, propagates nonzero, no `|| true`
  around checks, parses JUnit XML test count accurately (sum tests across all
  XML files), rejects below 79-test baseline or any skipped/failures/errors,
  parses lint XML for zero Error/Fatal and Warning (or txt `No issues found.`),
  captures exact APK/AAB bytes, requires budget lines `apk_bytes=N`,
  `forbidden_deps=0`, `RESULT: PASS` with matching bytes, requires Play safety
  audit `RESULT: PASS`, runs `bash -n scripts/verify_device.sh`, prints failing
  row plus remaining SKIP rows, prints compact summary table on success, handles
  paths with spaces, auto-detects JDK 17. `--check-test-results` baseline
  fixtures accept 79 and reject skipped/failures/errors/below 79.
- `scripts/verify_device.sh` is Play-safe device-agnostic: asserts API >= 31,
  verifies only `SET_WALLPAPER` install-time permission and forbidden permission
  absence, no Shizuku or permission grant/revoke steps, cold launches
  `MainActivity` and `MonoHomeActivity`, verifies live wallpaper service
  resolvable, fail-closed logcat crash/ANR/SecurityException checks, and
  `--self-test` offline permission-dump/API fixtures. No old theme backup/restore
  or privileged grant claims.
- `scripts/validate_skills.py`: pure Python 3 stdlib only; fails on missing or
  malformed frontmatter, name/directory mismatch, description length outside
  ranges, missing exclusion in custom skills, SKILL.md over 250 lines or 2000
  words, dead relative path tokens, broken markdown links, forbidden
  placeholder markers, angle placeholder text, shell scripts missing
  shebang/strict mode/executable bit/syntax, broken/circular symlinks, missing
  per-skill links, stale v1.2 claims in skills/README/AGENTS, missing contract
  docs, obsolete installing docs, and each failing trigger disambiguation case.
  It must run from any working directory and exit nonzero when any check fails.
- Stale-claim guard catches old affirmative wording such as live v1.2 baseline,
  Shizuku runtime dependency freeze, four-key managed theme claims, obsolete
  restore/manual-only wording, old hardening-gap claims, planned-but-absent
  v1.2 statements, and removed JSON writer/Quick Settings tile/granter claims.
  It must allow negative forbidden-list mentions like "no Shizuku" and
  "`WRITE_SECURE_SETTINGS` forbidden" without false positives.
- Skills documentation must describe live v1.3.0 accurately: 79 tests, under
  180000 bytes, AAB, zero runtime dependencies, Play-safe permissions, new
  launcher/icon/live wallpaper/system settings classes, no removed classes or
  stale v1.2 contracts. Emulator CLI contracts (`--serial` scope, `--help`
  flags, dead flag rejection) remain unchanged and tested.
- Check no script caches stale build reports from a previous run to claim
  success, no check swallows failures, and no validator silently skips missing
  skill directories. Negative tests are run and cleaned up; leaving temporary
  fixtures in the repo is a hygiene defect.

## Dimension 7: Test Depth and Zero Regressions

Checklist:

- All six live suites pass 100 percent with 0 skipped/failures/errors:
  `ColorMathTest` (18), `ApiCapabilitiesTest` (5), `OemProfileTest` (9),
  `WallpaperMathTest` (25), `AppCatalogFilterTest` (12), `IconRenderMathTest`
  (10); total 79 tests, above historical 44-test v1.1 floor.
- Test coverage depth:
  `ColorMathTest` locks Rec.601 luminance rounding, hex parsing, preview accent
  styles/contrast; `ApiCapabilitiesTest` locks API 31-37 boundaries and
  edge-to-edge/600dp gates; `OemProfileTest` locks vendor detection, ordered
  shortcut packages, grayscale guidance, and live color notes;
  `WallpaperMathTest` locks matrices, center-crop, downsample, bounds, noise,
  LiveColorSeed values, hints 1/2, and scrim 0..217; `AppCatalogFilterTest`
  locks sort/exclusion/search ranking/buckets/favorites cap 6/normalization;
  `IconRenderMathTest` locks sizing 48..192, cache budget 2..8 MB, FNV-1a
  shortcut ids max 64, badge foreground, and Unicode-safe fallback initials.
- Every logic defect fix has a Red-then-Green regression test added first and
  kept; tests cover boundary cases and failure paths, not tautologies.
- No skipped tests, no weakened assertions, no deleted baseline tests, no new
  test framework or dependency beyond JUnit 4.13.2 and test-only
  `org.json:json:20240303`; no `@Ignore` or new hiding suppressions.
- Full gate evidence shows passing test count at or above 79 (0 skipped, 0
  failures, 0 errors), lint 0 errors / 0 warnings, zero forbidden deps, exact
  APK bytes below 180000, AAB bytes and structure valid, Play safety audit PASS,
  device script syntax PASS, and `verify_device.sh --self-test` PASS.
- Positive and negative script tests are documented and performed; validator
  reports all categories PASS including symlinks, trigger disambiguation, stale
  documentation guards, documentation contracts, and guardrail regressions.

## Self-healing loop

1. Fresh Reviewer runs `run_full_gate.sh`, `python3 scripts/validate_skills.py`,
   and `scripts/verify_device.sh --self-test`, reads live files, and emits
   `VERDICT: FAIL` with defects in the mandatory format if anything fails.
2. Fixer owns only files named in defects, adds failing regression test first
   for logic defects, fixes root cause, never weakens checks, and reruns the
   full gate.
3. Dispatch a new Fresh Reviewer with zero prior history to re-audit all 7
   dimensions and every prior defect; do not accept author claims.
4. Commit only after gate and validator pass 100 percent; repeat as needed,
   then escalate unresolved blockers.
5. Exit only with `VERDICT: PASS`, zero defects, all trigger cases and
   validator checks passing, valid symlinks, and recorded baseline evidence:
   79 tests with 0 skipped, lint 0/0, release APK strictly below 180000 bytes,
   AAB built and valid, zero runtime dependencies, clean Play safety audit, and
   clean `verify_device.sh --self-test`.
