# MonoUI Adversarial Release Review Rubric

Use this rubric in a fresh context with zero prior authoring history. The
reviewer is a hostile principal engineer: read live files, run the gate and
validator, attempt real negative tests, and require zero defects before
`VERDICT: PASS`. This rubric applies to MonoUI v1.2.0 and future app changes.

## Baseline evidence (v1.2.0)

Verified on the live repository:

- Unit tests: 102 passing across `ColorMathTest` (18),
  `ThemeJsonMergerTest` (35), `ApiCapabilitiesTest` (6), `OemProfileTest` (9),
  `WallpaperMathTest` (20), `IconCommandParserTest` (8), and
  `CommandRunnerTest` (6) under `app/src/test/java/com/monoui/app/core/`. The
  original 44-test v1.1 baseline remains covered by `ColorMathTest` and
  `ThemeJsonMergerTest`.
- `lintRelease`: 0 errors / 0 warnings; report text `No issues found.` and
  empty lint XML issue list.
- Release APK: 143056 bytes at the v1.2.0 baseline; hard ceiling 200000 bytes
  (Zero-Bloat budget). Build config `app/build.gradle.kts` enables release
  minify and resource shrinking with `app/proguard-rules.pro`.
- Runtime dependencies are only `dev.rikka.shizuku:api:13.1.5` and
  `dev.rikka.shizuku:provider:13.1.5`; compileOnly
  `androidx.annotation:annotation:1.3.0`; test dependencies JUnit 4.13.2 and
  `org.json:json:20240303`.
- Build facts: namespace/applicationId `com.monoui.app`, compileSdk 36,
  minSdk 31, targetSdk 36, Java 17, framework-only programmatic UI, no XML
  layout directory. Check live version metadata directly in
  `app/build.gradle.kts`.
- `git diff app/` must be completely empty for skill-only setup work; for
  intentional v1.2.0 app work, use the full gate and emulator evidence below.
- Live architecture paths: `app/src/main/AndroidManifest.xml`;
  `app/src/main/aidl/com/monoui/app/grant/IPrivilegeService.aidl`;
  `app/proguard-rules.pro`; `scripts/verify_device.sh` (with `--self-test`
  offline fixtures); Java sources under
  `app/src/main/java/com/monoui/app/` including `MainActivity`,
  `core/ApiCapabilities`, `core/OemProfile`, `core/ThemeJsonMerger`,
  `core/ThemeEngine`, `core/PresetStore`, `core/ColorMath`,
  `core/GrayscaleEngine`, `core/WallpaperMath`, `core/WallpaperEngine`,
  `core/IconCommandParser`, `core/CommandRunner`, `core/IconThemeEngine`,
  `grant/ShizukuGranter`, `grant/ShizukuGrantService`,
  `tiles/MonoThemeTileService`, `tiles/GrayscaleTileService`, and programmatic
  UI under `app/src/main/java/com/monoui/app/ui/`.
- Live v1.2.0 features present in the tree: universal API 31-37 tiering in
  `ApiCapabilities`/`OemProfile`, API-aware `ThemeJsonMerger.mergeForApi`,
  B&W Wallpaper Studio (`WallpaperMath`/`WallpaperEngine`/
  `WallpaperSectionView`/`PreviewCard`), B&W icon controller
  (`IconCommandParser`/`CommandRunner`/`IconThemeEngine`/
  `IconThemeSectionView`), hardened `setThemedIcons` AIDL/UserService, and
  responsive 600dp centered UI. Label only genuinely future work as planned.

## Output format

Begin with a single `PASS` or `FAIL` verdict for the review. Report each
dimension with a `PASS` or `FAIL` line. Report every defect using the mandatory
format:

```
PASS/FAIL + [Severity] File:Line — Root Cause — Required Fix
```

Severity is exactly `BLOCKER`, `MAJOR`, or `MINOR`:

- `BLOCKER`: build failure, security hole, false-pass guardrail, hallucinated
  live path, regression of baseline tests/lint/APK bytes, or broken routing.
- `MAJOR`: violated contract rule, missing negative test, unsafe bitmap/IPC/
  lifecycle pattern, weak disambiguation, or incomplete rubric evidence.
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

## Dimension 1: Universal API 31-37 and OEM correctness

Checklist:

- Verify `app/build.gradle.kts` keeps minSdk 31, compileSdk 36, targetSdk 36,
  Java 17; live v1.2.0 support across API 31-37 uses pure Java capability/OEM
  tiering with zero hardcoded single-phone assumptions.
- Live pure classes `ApiCapabilities`, `OemProfile`, `WallpaperMath`, and
  `IconCommandParser` have zero `android.*` imports and take explicit
  `sdkInt`/string arguments; `ApiCapabilitiesTest` and `OemProfileTest` cover
  API 31-37 boundaries, style mapping, available styles, OEM detection,
  shortcut ordering, compatibility notes, and Shizuku tips.
- Gate API 33+ features (`ACTION_PICK_IMAGES` via
  `supportsSystemPhotoPicker`, themed-icon controls via `supportsThemedIcons`)
  and API 34+ features (`MONOCHROMATIC` style via
  `supportsMonochromaticStyle`, `TileService` `PendingIntent` via
  `requiresTilePendingIntent`/the `UPSIDE_DOWN_CAKE` guard) through explicit
  checks. API 31-32 hide themed-icon controls and use `ACTION_OPEN_DOCUMENT`.
- `ThemeJsonMerger.mergeForApi(..., int sdkInt)` writes API 31-32
  `system_palette` + `accent_color` + `color_source=preset` + timestamp with no
  `theme_style`; API 33 `system_palette` + effective `theme_style`
  (MONOCHROMATIC -> SPRITZ) + `color_source=preset` + timestamp with
  `accent_color` removed; API 34+ `system_palette` + `theme_style`
  (including MONOCHROMATIC) + `color_source=preset` + timestamp with
  `accent_color` removed. Unrelated OEM keys are preserved verbatim.
- Monochrome state is tier-consistent: API 31-32 require persisted mono intent
  plus neutral grayscale legacy palette/accent and `color_source=preset`;
  API 33 requires persisted mono intent plus stored `SPRITZ` and
  `color_source=preset` (explicit SPRITZ is inactive); API 34+ require stored
  `MONOCHROMATIC`. The Mono Quick Settings tile transitions on/off reliably on
  every tier.
- `ThemeStyle` allowlist is exactly `MONOCHROMATIC`, `SPRITZ`, `TONAL_SPOT`,
  `VIBRANT`, `EXPRESSIVE`; unknown or blank styles fall back to
  `MONOCHROMATIC`. Do not add unchecked style strings to system settings.
- OEM guidance in `.agents/skills/android-monet-oem-compat/` covers Pixel,
  Motorola, Samsung One UI, Xiaomi HyperOS, OnePlus/OPPO/Realme, Nothing, and
  Vivo/iQOO with accurate intent fallbacks and manifest `queries` packages
  actually queried by live code. Do not invent package names.
- Manifest `queries` declares Shizuku, MAIN/HOME, SET_WALLPAPER, PICK_IMAGES
  intents, and OEM wallpaper/personalization packages resolved by
  `IconThemeEngine`; entries must be minimal and justified.
- Tiles use a guarded `Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE`
  branch with immutable `PendingIntent` on API 34+ and deprecated `Intent` only
  below 34. New unguarded deprecated calls are BLOCKER for API 31-37 coverage.
- On Android 16/17, edge-to-edge and 600dp-or-larger resizability policies are
  enforced; `MainActivity` applies `WindowInsets.Type.systemBars()` padding on
  every dispatch, caps/centers content at 600dp through
  `UiFactory.cappedContentWidth`, and wallpaper bounds preserve natural
  tablet/foldable aspect / portrait phone normalization. Review new screens
  for inset handling instead of fixed padding hacks.

## Dimension 2: Zero-Bloat under 200 KB

Checklist:

- Release APK must stay under 200000 bytes; v1.2.0 baseline is 143056 bytes.
  Run `run_full_gate.sh` and confirm the printed byte count; any unexplained
  delta for skill-only work is BLOCKER.
- Run `.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh`; it
  must print machine-readable `apk_bytes=N`, `forbidden_deps=N`, and
  `RESULT: PASS`, with zero forbidden deps and byte count matching the live
  APK.
- Verify runtime dependency freeze directly in `app/build.gradle.kts`: only
  Shizuku api/provider 13.1.5 are runtime `implementation` entries;
  `androidx.annotation:annotation:1.3.0` stays `compileOnly`; test deps stay
  JUnit 4.13.2 and `org.json:json:20240303` (test artifact must not ship).
- Reject forbidden artifacts: `androidx.appcompat`, `androidx.activity`,
  `androidx.exifinterface`, `com.google.android.material`, `kotlin-stdlib`,
  `glide`, `coil`, `gson`, and any Compose or Kotlin runtime additions.
- Verify no `app/src/main/res/layout/` XML layouts and no bundled raster
  wallpapers or `assets/` bloat inside the APK; live `res/` contains vector
  drawables (`ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`,
  `ic_tile_gray.xml`, `ic_tile_mono.xml`), `mipmap-anydpi/ic_launcher.xml`
  (with `monochrome` referencing `@drawable/ic_launcher_monochrome`), and
  `values/themes.xml`.
- Verify programmatic UI uses `UiFactory.dp()`/`UiFactory.sp()` with 48dp
  minimum touch targets (`MIN_TOUCH_DP = 48f` in live `MainActivity`); live
  `MainActivity` and `OnboardingView` implement the 600dp max centered column
  via `UiFactory.cappedContentWidth` and must not regress to full-width cards.
- Check release config keeps `isMinifyEnabled = true`,
  `isShrinkResources = true`, lint `abortOnError = true`,
  `checkReleaseBuilds = true`, and R8 keep rules for `MainActivity`, both
  `TileService` classes, `rikka.shizuku.**`, `moe.shizuku.**`, and
  `com.monoui.app.grant.**` plus explicit AIDL/UserService keeps.

## Dimension 3: IPC and Security Hardening

Checklist:

- Manifest `app/src/main/AndroidManifest.xml` keeps `allowBackup="false"`,
  only `WRITE_SECURE_SETTINGS` with `tools:ignore="ProtectedPermissions"` plus
  install-time `SET_WALLPAPER`, zero `INTERNET`, zero `READ_MEDIA_IMAGES`,
  `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, explicit
  `android:exported` on all components, and no exported components beyond
  launcher activity, QS tiles bound by `BIND_QUICK_SETTINGS_TILE`, and Shizuku
  provider protected by `INTERACT_ACROSS_USERS_FULL`.
- AIDL `app/src/main/aidl/com/monoui/app/grant/IPrivilegeService.aidl` keeps
  reserved `destroy()` transaction 16777114, `grantSecureSettings()` = 1, and
  `setThemedIcons(String, boolean)` = 2.
- `CommandRunner`/`ShizukuGrantService` use `ProcessBuilder(String[])` only
  with fixed allowlisted argv (`/system/bin/pm grant --user 0 com.monoui.app
  android.permission.WRITE_SECURE_SETTINGS`, and `IconCommandParser`
  `content update --uri content://SAFE_PKG.grid_control/icon_themed --bind
  boolean_value:b:enabled`), never shell interpolation. Enforce a process
  timeout of at most 5 seconds with `destroyForcibly()` on timeout, bounded
  combined stream capture at 4096 chars that drains fully, and joins the
  reader with a fixed bounded 500ms normal-exit cleanup budget independent of
  the command deadline before closing streams on normal exit (timeout closes
  to unblock); propagate non-zero failures. Validate launcher package names
  against `^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$` plus max 128
  chars before building argv. `CommandRunnerTest` and `IconCommandParserTest`
  cover trailing exit-0 capture, expired-deadline drain, output bounds, timeout
  child-kill proof, injection, and malformed payloads.
- Reject strings passed to `sh -c`, `Runtime.getRuntime().exec(String)`,
  `new ProcessBuilder("sh"`, or `new ProcessBuilder("sh", "-c"`.
- `IconCommandParser.parseCommandOutput` guards `content update` exit-code-0
  false positives: markers `Error while accessing provider`, `SecurityException`,
  `Permission Denial`, `exception`, `Could not find provider`, `failed`, and
  `Unknown URL` classify as `OEM_LAUNCHER_BLOCKED` even when exit code is 0;
  generic non-zero exit is `ERROR`; clean exit 0 is `APPLIED`.
- `ShizukuGranter` and `IconThemeEngine` bind the one-shot UserService only
  when Shizuku is running and authorized/guarded, call `destroy()` after the
  operation, unbind in `finally`, and catch `Throwable`/`RemoteException`;
  `MainActivity.onDestroy()` calls `shizukuGranter.destroy()` and shuts down
  executors. Any new binding path must unbind in `finally`.
- Handle Android 16/17 Shizuku absent/stopped/dead binder via catch Throwable
  and retain the documented ADB fallback (`scripts/verify_device.sh`); no crash
  in onboarding when Shizuku is missing, and `IconThemeEngine` returns
  `SHIZUKU_UNAVAILABLE` with an Open Icon Style fallback.
- Run `.agents/skills/shizuku-ipc-hardening/scripts/audit_shizuku_ipc.sh`; it
  must exit 0 with `RESULT: PASS`. Prove negative detection: temporary Java
  source containing `Runtime.getRuntime().exec("sh -c id")` must fail, and a
  temporary manifest declaring `android.permission.INTERNET` must fail. Clean
  up temporary fixtures.

## Dimension 4: False-Positive Immunity

Checklist:

- Every guardrail script must fail closed on real violations and never print a
  passing result when inputs are missing, empty, malformed, or stale.
- `check_apk_budget.sh`: positive run passes; `--max-bytes 1000` fails nonzero;
  missing APK fails; forbidden dependency detection fails; layout directory
  detection fails; verify it targets release runtime classpath, not test-only
  artifacts. Confirm output contract includes `apk_bytes=N`,
  `forbidden_deps=N`, and `RESULT: PASS`.
- `audit_shizuku_ipc.sh`: positive live repo run passes; negative injection
  source and forbidden-permission manifest fail nonzero; missing source or
  manifest arguments fail closed; it must scan all production Java files, not
  just one hardcoded file.
- `run_full_gate.sh`: must stop on first failure, propagate nonzero exit, never
  wrap checks in `|| true`, parse JUnit XML test count accurately (sum
  `tests="N"` across all result XML files) and reject counts below the 44-test
  floor, parse lint XML for zero `Error`/`Fatal` and zero `Warning` or accept
  lint txt only when it says `No issues found.`, capture exact APK bytes with
  `wc -c`, require budget script lines `apk_bytes=N`, `forbidden_deps=0`, and
  `RESULT: PASS`, cross-check reported APK bytes against captured bytes, require
  IPC audit exit 0 and `RESULT: PASS`, and run `bash -n scripts/verify_device.sh`.
  On failure print the failing row, executed PASS/FAIL, and remaining SKIP rows;
  on success print one compact summary table. Handle paths with spaces and
  auto-detect JDK 17 through `JAVA_HOME` and documented candidates.
- `scripts/verify_device.sh` (device-agnostic): prints manufacturer/model/SDK
  and asserts API >= 31; backs up `theme_customization_overlay_packages` to
  `/tmp/monoui-qa/backup_theme.txt`; verifies install-time `SET_WALLPAPER`,
  forbidden-permission absence, and `WRITE_SECURE_SETTINGS` revocation before
  the permission-less cold launch; fails closed on logcat capture failures;
  uses viewport-relative UI gestures; locates and taps the real Pure Monochrome
  preset and Apply B&W Wallpaper control; asserts tier-specific theme keys
  (API 33 includes `SPRITZ`, `system_palette=FFFFFF`, no `accent_color`); checks
  `dumpsys wallpaper` state actually changed; verifies the theme JSON is
  unchanged after wallpaper apply; restores the original setting with
  remote-shell-safe quoting and read-back verification; uses here-strings/no
  `grep -q` pipelines that can SIGPIPE under pipefail. Its `--self-test` mode
  runs large-dump and tier-assertion fixtures offline.
- `scripts/validate_skills.py`: pure Python 3 stdlib only; must fail on missing
  or malformed frontmatter, name/directory mismatch, description length outside
  ranges, missing exclusion in custom skills, SKILL.md over 250 lines or 2000
  words, dead relative path tokens, unresolved markdown links, forbidden
  placeholder markers, angle placeholder text, shell scripts missing
  shebang/strict mode/executable bit/syntax, broken or circular symlinks,
  missing per-skill links, stale three-key wording, obsolete backup docs, and
  each failing trigger disambiguation case. It must run from any working
  directory and exit nonzero when any check fails.
- Check that no script caches stale build reports from a previous run to claim
  success, no check swallows failures, and no validator silently skips missing
  skill directories.
- Verify negative tests are run and cleaned up; leaving temporary fixtures in
  the repo is a hygiene defect.

## Dimension 5: Graphics, Memory, and Thread Safety

Checklist:

- Live v1.2.0 `WallpaperEngine` must follow
  `.agents/skills/android-bitmap-wallpaper/SKILL.md` and its
  `references/color-matrix-math.md` exactly, with `WallpaperMathTest` locking
  the math contract.
- No bitmap decoding, pixel loop, noise generation, or
  `WallpaperManager.setBitmap()` on the main thread; use one single-thread
  `ExecutorService` shut down in `onDestroy()` and guard UI callbacks with
  `!isFinishing() && !isDestroyed()`.
- Decode only with `ImageDecoder` using `ALLOCATOR_SOFTWARE`,
  `setMutableRequired(true)`, and a power-of-two `setTargetSampleSize` computed
  from header bounds and cap via `WallpaperMath.computeDownsampleFactor` (1, 2,
  4, 8, 16, ... smallest keeping capped dimension within cap). No
  `BitmapFactory` full-resolution decode, no HARDWARE bitmaps, require a
  mutable software bitmap for `setPixels()`, and no 108MP OOM path. Preview
  decode tightens to a 1024px long edge while wallpaper decode permits up to
  the 3840px safety cap.
- Bulk pixel work only: one `getPixels()` and one `setPixels()`; deterministic
  xorshift32 noise uses nonzero 32-bit seed (zero seed mapped to 0x6D2B79F5),
  exact 13/17/5 shifts, `x & 0xFF` byte, opaque ARGB array, single `setPixels`
  call, identical seed equals identical bitmap, luminance bounded by
  `minLum`/`maxLum`. Reject time-seeded nondeterminism.
- Every owned/intermediate bitmap has a guaranteed recycle path including
  `finally { bitmap.recycle(); }`, runs off main thread, and never recycles a
  bitmap still attached to a visible view; `PreviewCard` backdrop is cleared
  before recycling cached preview bitmaps in `MainActivity.onDestroy()`.
- Double-tap Apply lock uses single in-flight job, disabled button, and atomic
  guard (`AtomicBoolean.compareAndSet(false, true)`); guard reset and button
  re-enabled on the main thread after completion. One-Tap setup and icon
  toggles use equivalent in-flight guards.
- Geometry: phone portrait normalization below 600dp smallest width; tablets/
  foldables at 600dp or wider keep natural bounds with long edge capped at
  3840px; center-crop returns `[left, top, right, bottom]` using max of scale
  factors, wider source crops X, taller source crops Y, long integer math and
  clamps; no stretch. `WallpaperMathTest` covers phone rotated landscape,
  tablet landscape, oversized 8K tablet cap, and invalid bounds fallback.
- ColorMatrix constants match reference exactly in 0..255 matrix units:
  TRUE_GRAYSCALE weight rows 0.299/0.587/0.114 offset 0; NOIR_HIGH_CONTRAST
  rows 0.4485/0.8805/0.171 offset -76.5; OLED_DIMMED rows
  0.22425/0.44025/0.0855 offset 0; SOFT_MATTE rows 0.2392/0.4696/0.0912 offset
  20.4; alpha row `[0, 0, 0, 1, 0]` everywhere.
- Theme integrity: wallpaper updates must not clobber managed keys or
  `"color_source": "preset"`; never bypass `ThemeEngine`/`ThemeJsonMerger`
  with direct `Settings.Secure` writes. Wallpaper target `BOTH`/`HOME`/`LOCK`
  maps to `FLAG_SYSTEM`/`FLAG_LOCK` correctly.

## Dimension 6: Lifecycle and Monet Synergy

Checklist:

- `MainActivity` preserves state across Monet-triggered recreation and rotation:
  `onSaveInstanceState` stores `STATE_HEX`, `STATE_STYLE`,
  `STATE_LAST_VALID_HEX`, `STATE_MONO_INTENT`, wallpaper filter/procedural/
  target/URI keys, and icon enabled/status keys; `onRestoreInstanceState`
  validates saved last-valid hex through `ThemeJsonMerger.normalizeHex`,
  restores raw invalid editor text without breaking preview accent, restores
  mono intent, wallpaper selection (handling invalid/expired URI safely), and
  icon UI state.
- `isSyncingUi` guard prevents listener recursion when `syncUiState` updates
  the grayscale `Switch`; `isUpdatingEditor` similarly guards editor text
  watchers. Review any new listener for recursion or lost state.
- `MainActivity.onDestroy()` calls `shizukuGranter.destroy()`, shuts down
  `wallpaperEngine` and `iconThemeEngine`, clears the preview backdrop, and
  recycles cached preview bitmaps; stale async preview callbacks recycle their
  bitmaps and never touch destroyed views.
- Edge-to-edge padding recomputed from `WindowInsets.Type.systemBars()` on
  every dispatch; API 35+ enforced edge-to-edge and API 31-34 opt-in via
  `setDecorFitsSystemWindows(false)`. No fixed inset padding hacks.
- `ThemeEngine.applyTheme` normalizes hex before any write, checks
  `WRITE_SECURE_SETTINGS`, captures first-run backup with
  `PresetStore.saveBackupIfAbsent`, calls
  `ThemeJsonMerger.mergeForApi(..., Build.VERSION.SDK_INT)`, persists last
  applied state and mono intent, syncs the Mono tile, and catches
  `SecurityException` returning false. Invalid hex throws before settings
  change. `MainActivity` preserves MONOCHROMATIC intent before API 33 style
  normalization.
- `ThemeJsonMerger` writes managed keys, `color_source="preset"`, timestamp,
  preserves every unrelated OEM key including nested objects, numbers,
  booleans, and null values, and strips all four managed color keys
  (`system_palette`, `accent_color`, `theme_style`, `color_source`) in
  `stripColorKeys`. `resetToDefault` restores backup verbatim with bumped
  timestamp or strips those four managed color keys; `PresetStore` never
  overwrites first backup.
- Tiles respect lock screen via `isLocked()`/`unlockAndRun`, handle null tile,
  launch `MainActivity` with `NEW_TASK`, `SINGLE_TOP`, `CLEAR_TOP` when
  permission is missing, and refresh after writes; review for crashes or stale
  state across API 31-37.
- Any rotation/recreation crash, dropped hex/style/wallpaper/icon state,
  overwritten backup, or clobbered unrelated key is BLOCKER or MAJOR.

## Dimension 7: Test Depth and Zero Regressions

Checklist:

- The 44-test v1.1 baseline remains covered: 18 in `ColorMathTest` and
  `ThemeJsonMergerTest` retains normalize, merge preservation, managed keys,
  backup restore, extractor fallbacks, malformed JSON, locale independence, and
  tier-aware/color-key coverage (35 tests currently).
- Live v1.2.0 adversarial suites cover `ApiCapabilities` API 31-37 flags/styles,
  `OemProfile` detection/shortcuts/notes/tips, `WallpaperMath` matrices,
  downsample, crop, bounds, noise invariants, `IconCommandParser` payload
  rejection/argv/anti-false-positive parsing, `CommandRunner` trailing output
  capture/bounds/timeout, and mono-intent/legacy neutral palette/tile
  transitions on API 31-34+.
- Every logic defect fix has a Red-then-Green regression test added first and
  kept; tests must cover boundary cases and failure paths, not tautologies.
- No skipped tests, no weakened assertions, no deleted baseline tests, no new
  test framework or dependency beyond JUnit 4.13.2 and test-only
  `org.json:json:20240303`; no `@Ignore` or new hiding suppressions.
- Full gate evidence shows passing test count at or above baseline (102 live),
  lint 0 errors / 0 warnings, zero forbidden deps, exact APK bytes under
  200000, IPC audit PASS, device script syntax PASS, and `verify_device.sh
  --self-test` PASS.
- Positive and negative script tests are documented and performed; validator
  reports all categories PASS including symlinks, trigger disambiguation, and
  stale documentation guards.

## Self-healing loop

1. Fresh Reviewer runs `run_full_gate.sh`, `python3 scripts/validate_skills.py`,
   and `scripts/verify_device.sh --self-test`, reads live files, and emits
   `VERDICT: FAIL` with defects in the mandatory format if anything fails.
2. Fixer owns only files named in defects, adds failing regression test first
   for logic defects, fixes root cause, never weakens checks, and reruns the
   full gate.
3. Dispatch a new Fresh Reviewer with zero prior history to re-audit all 7
   dimensions and every prior defect; do not accept author claims.
4. Commit only after gate and validator pass 100%; repeat as needed, then
   escalate unresolved blockers.
5. Exit only with `VERDICT: PASS`, zero defects, all trigger cases and
   validator checks passing, valid symlinks, and recorded baseline evidence:
   102 tests, lint 0/0, 143056-byte release APK, 0 forbidden deps, clean
   `verify_device.sh --self-test`.
