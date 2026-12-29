# MonoUI Adversarial Release Review Rubric

Use this rubric in a fresh context with zero prior authoring history. The
reviewer is a hostile principal engineer: read live files, run the gate and
validator, attempt real negative tests, and require zero defects before
`VERDICT: PASS`. This rubric applies to skill ecosystem changes before tagging
v1.2.0 and to any future MonoUI app change.

## Baseline evidence (v1.1.0)

Verified on the live repository before skills setup:

- Unit tests: 44 passing, composed of 18 tests in
  `app/src/test/java/com/monoui/app/core/ColorMathTest.java` and 26 tests in
  `app/src/test/java/com/monoui/app/core/ThemeJsonMergerTest.java`.
- `lintRelease`: 0 errors / 0 warnings; report text `No issues found.` and
  empty lint XML issue list.
- Release APK: exactly 100796 bytes; hard ceiling 200000 bytes (Zero-Bloat
  budget). Build config `app/build.gradle.kts` enables release minify and
  resource shrinking with `app/proguard-rules.pro`.
- Runtime dependencies are only `dev.rikka.shizuku:api:13.1.5` and
  `dev.rikka.shizuku:provider:13.1.5`; compileOnly
  `androidx.annotation:annotation:1.3.0`; test dependencies JUnit 4.13.2 and
  `org.json:json:20240303`.
- Build facts: namespace/applicationId `com.monoui.app`, compileSdk 36,
  minSdk 31, targetSdk 36, versionName 1.1.0, Java 17, framework-only
  programmatic UI, no XML layout directory.
- `git diff app/` must be completely empty for skill-only setup work; unit
  count, lint 0/0, and exact APK bytes must match baseline identically.
- Live architecture paths: `app/src/main/AndroidManifest.xml`;
  `app/src/main/aidl/com/monoui/app/grant/IPrivilegeService.aidl`;
  `app/proguard-rules.pro`; `scripts/verify_device.sh`; Java sources
  `app/src/main/java/com/monoui/app/MainActivity.java`,
  `app/src/main/java/com/monoui/app/core/ColorMath.java`,
  `app/src/main/java/com/monoui/app/core/GrayscaleEngine.java`,
  `app/src/main/java/com/monoui/app/core/PresetStore.java`,
  `app/src/main/java/com/monoui/app/core/ThemeEngine.java`,
  `app/src/main/java/com/monoui/app/core/ThemeJsonMerger.java`,
  `app/src/main/java/com/monoui/app/core/ThemeStyle.java`,
  `app/src/main/java/com/monoui/app/grant/ShizukuGranter.java`,
  `app/src/main/java/com/monoui/app/grant/ShizukuGrantService.java`,
  `app/src/main/java/com/monoui/app/tiles/MonoThemeTileService.java`,
  `app/src/main/java/com/monoui/app/tiles/GrayscaleTileService.java`, and
  programmatic UI under `app/src/main/java/com/monoui/app/ui/`.
- Planned v1.2.0 items such as Wallpaper Studio, themed icons via Shizuku, and
  API 31-37 capability/OEM tiering classes (`ApiCapabilities`, `OemProfile`)
  are planned v1.2.0 and not present in the live tree; label them as planned.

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

- Verify `app/build.gradle.kts` stays minSdk 31, compileSdk 36, targetSdk 36,
  versionName 1.1.0, Java 17; v1.2.0 planned support across API 31-37 uses pure
  Java capability/OEM tiering with zero hardcoded single-phone assumptions.
- Planned v1.2.0 classes `ApiCapabilities` and `OemProfile` are labeled planned
  and not present in live v1.1.0; any added version must gate API 33+ features
  (photo picker `ACTION_PICK_IMAGES`, themed icons) and API 34+ features
  (`MONOCHROMATIC` style, `TileService` `PendingIntent` overload) through
  explicit `sdkInt` checks before calling them.
- Any planned `ThemeJsonMerger` overload taking `sdkInt` must pass `sdkInt`
  explicitly and preserve live behavior for the existing
  `merge(String, String, ThemeStyle, long)` signature and its 26 tests.
- Live `ThemeStyle` allowlist is exactly `MONOCHROMATIC`, `SPRITZ`,
  `TONAL_SPOT`, `VIBRANT`, `EXPRESSIVE`; unknown or blank styles fall back to
  `MONOCHROMATIC`. Do not add unchecked style strings to system settings.
- Check OEM guidance in `.agents/skills/android-monet-oem-compat/` covers
  Pixel, Motorola, Samsung One UI, Xiaomi HyperOS, OnePlus/OPPO/Realme, Nothing,
  and Vivo/iQOO with accurate intent fallbacks and `queries` packages. Do not
  invent package names not supported by evidence.
- Live manifest `queries` declares `moe.shizuku.privileged.api`; any added
  package visibility entries must be minimal and justified.
- Live tiles `MonoThemeTileService` and `GrayscaleTileService` use a guarded
  `Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE` branch with
  immutable `PendingIntent` on API 34+ and deprecated `Intent` only below 34.
  New unguarded deprecated calls are BLOCKER for API 31-37 coverage.
- On Android 16/17, edge-to-edge and 600dp-or-larger resizability policies are
  enforced; `MainActivity` already applies
  `WindowInsets.Type.systemBars()` padding on every dispatch. Review new
  screens for inset handling instead of fixed padding hacks.

## Dimension 2: Zero-Bloat under 200 KB

Checklist:

- Release APK must stay under 200000 bytes; v1.1.0 baseline is exactly 100796
  bytes. Run `run_full_gate.sh` and confirm the printed byte count; any
  unexplained delta for skill-only work is BLOCKER.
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
- Verify no `app/src/main/res/layout/` XML layouts and no bundled wallpaper
  images or `assets/` bloat inside the APK; live `res/` contains only
  `drawable/ic_launcher_foreground.xml`, `drawable/ic_tile_gray.xml`,
  `drawable/ic_tile_mono.xml`, `mipmap-anydpi/ic_launcher.xml`, and
  `values/themes.xml`.
- Verify programmatic UI uses `UiFactory.dp()`/`UiFactory.sp()` with 48dp
  minimum touch targets (`MIN_TOUCH_DP = 48f` in live `MainActivity`); the
  600dp max centered column is a required UI rule for new v1.2.0 work and is
  not yet implemented in live v1.1.0, so do not claim it exists without code
  evidence.
- Check release config keeps `isMinifyEnabled = true`,
  `isShrinkResources = true`, lint `abortOnError = true`,
  `checkReleaseBuilds = true`, and R8 keep rules for `MainActivity`, both
  `TileService` classes, `rikka.shizuku.**`, `moe.shizuku.**`, and
  `com.monoui.app.grant.**`.

## Dimension 3: IPC and Security Hardening

Checklist:

- Manifest `app/src/main/AndroidManifest.xml` keeps `allowBackup="false"`,
  only `WRITE_SECURE_SETTINGS` with `tools:ignore="ProtectedPermissions"`, zero
  `INTERNET`, zero `READ_MEDIA_IMAGES`, `READ_EXTERNAL_STORAGE`,
  `WRITE_EXTERNAL_STORAGE`, and no exported components beyond launcher activity,
  QS tiles bound by `BIND_QUICK_SETTINGS_TILE`, and Shizuku provider protected
  by `INTERACT_ACROSS_USERS_FULL`.
- AIDL `app/src/main/aidl/com/monoui/app/grant/IPrivilegeService.aidl` keeps
  reserved `destroy()` transaction 16777114 and `grantSecureSettings()` = 1.
- `ShizukuGrantService` uses `ProcessBuilder(String[])` with the fixed
  allowlist `/system/bin/pm grant --user 0 com.monoui.app
  android.permission.WRITE_SECURE_SETTINGS`, no shell interpolation, and fails
  closed by returning false on timeout or exception. Live v1.1.0 waits 10
  seconds with `process.destroy()` and reads stream output without an explicit
  cap; any planned v1.2.0 parameterized grant or content-update flow must enforce
  a timeout of at most 5 seconds with `destroyForcibly()`, bound captured output
  to at most 4096 chars, and validate package names with
  `^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$` plus length at most 128.
- For planned v1.2.0 themed icons or parameterized commands, reject strings
  passed to `sh -c`, `Runtime.getRuntime().exec(String)`,
  `new ProcessBuilder("sh"`, or `new ProcessBuilder("sh", "-c"`.
- Guard `content update` exit-code-0 false positives: inspect stdout and stderr
  for `SecurityException`, `Permission Denial`,
  `Error while accessing provider`, and `Could not find provider`; exit 0 with
  those markers is a failure.
- `ShizukuGranter` binds the one-shot UserService only when Shizuku is running
  and authorized, calls `destroy()` after grant, unbinds in all paths via
  `unbindQuietly()`, and `MainActivity.onDestroy()` calls
  `shizukuGranter.destroy()`. Any new binding path must unbind in `finally`.
- Handle Android 16/17 Shizuku absent/stopped/dead binder via catch Throwable
  and retain the ADB/documentable fallback (`scripts/verify_device.sh`); no
  crash in onboarding when Shizuku is missing.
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
  baseline, parse lint XML for zero `Error`/`Fatal` and zero `Warning` or accept
  lint txt only when it says `No issues found.`, capture exact APK bytes with
  `wc -c`, require budget script lines `apk_bytes=N`, `forbidden_deps=0`, and
  `RESULT: PASS`, cross-check reported APK bytes against captured bytes, require
  IPC audit exit 0 and `RESULT: PASS`, and run `bash -n scripts/verify_device.sh`.
  On failure print the failing row, executed PASS/FAIL, and remaining SKIP rows;
  on success print one compact summary table. Handle paths with spaces and
  auto-detect JDK 17 through `JAVA_HOME` and documented candidates.
- `scripts/validate_skills.py`: pure Python 3 stdlib only; must fail on missing
  or malformed frontmatter, name/directory mismatch, description length outside
  ranges, missing `Do NOT use` exclusion in custom skills, SKILL.md over 250
  lines or 2000 words, dead relative path tokens, unresolved markdown links,
  forbidden placeholder markers, angle placeholder text, shell scripts missing
  shebang/strict mode/executable bit/syntax, broken or circular symlinks,
  missing per-skill links, and each failing trigger disambiguation case. It must
  run from any working directory and exit nonzero when any check fails.
- Check that no script caches stale build reports from a previous run to claim
  success, no check swallows failures, and no validator silently skips missing
  skill directories.
- Verify negative tests are run and cleaned up; leaving temporary fixtures in
  the repo is a hygiene defect.

## Dimension 5: Graphics, Memory, and Thread Safety

Checklist:

- Live v1.1.0 has no wallpaper decode or bitmap pipeline; planned v1.2.0
  Wallpaper Studio must follow `.agents/skills/android-bitmap-wallpaper/SKILL.md`
  and its `references/color-matrix-math.md` exactly.
- No bitmap decoding, pixel loop, or `WallpaperManager.setBitmap()` on the main
  thread; use one single-thread `ExecutorService` shut down in `onDestroy()`
  and guard UI callbacks with `!isFinishing() && !isDestroyed()`.
- Decode only with `ImageDecoder` using `ALLOCATOR_SOFTWARE`,
  `setMutableRequired(true)`, and a power-of-two `setTargetSampleSize` computed
  from header bounds and cap (1, 2, 4, 8, 16, ... smallest keeping capped
  dimension within cap). No `BitmapFactory` full-resolution decode, no HARDWARE
  bitmaps, require a mutable software bitmap for `setPixels()`, and no 108MP
  OOM path.
- Bulk pixel work only: one `getPixels()` and one `setPixels()`; deterministic
  xorshift32 noise uses nonzero 32-bit seed, exact 13/17/5 shifts, `x & 0xFF`
  byte, opaque ARGB array, single `setPixels` call, identical seed equals
  identical bitmap. Reject time-seeded nondeterminism.
- Every owned/intermediate bitmap has a guaranteed recycle path including
  `finally { bitmap.recycle(); }`, runs off main thread, and never recycles a
  bitmap still attached to a visible view.
- Double-tap Apply lock uses single in-flight job, disabled button, and atomic
  guard (`AtomicBoolean.compareAndSet(false, true)`); guard reset and button
  re-enabled in `finally` on the main thread.
- Geometry: phone portrait normalization below 600dp smallest width; tablets/
  foldables at 600dp or wider keep natural bounds with long edge capped at
  3840px; center-crop uses max of scale factors, wider source crops X, taller
  source crops Y, long integer math and clamps; no stretch.
- ColorMatrix constants match reference exactly in 0..255 matrix units:
  TRUE_GRAYSCALE weight rows 0.299/0.587/0.114 offset 0; NOIR_HIGH_CONTRAST
  rows 0.4485/0.8805/0.171 offset -76.5; OLED_DIMMED rows
  0.22425/0.44025/0.0855 offset 0; SOFT_MATTE rows 0.2392/0.4696/0.0912 offset
  20.4; alpha row `[0, 0, 0, 1, 0]` everywhere.
- Theme integrity: wallpaper updates must not clobber managed keys or
  `"color_source": "preset"`; never bypass `ThemeEngine`/`ThemeJsonMerger`
  with direct `Settings.Secure` writes.

## Dimension 6: Lifecycle and Monet Synergy

Checklist:

- `MainActivity` preserves state across Monet-triggered recreation:
  `onSaveInstanceState` stores `STATE_HEX`, `STATE_STYLE`,
  `STATE_LAST_VALID_HEX`; `onRestoreInstanceState` validates saved last-valid
  hex through `ThemeJsonMerger.normalizeHex` and restores raw invalid editor
  text without breaking preview accent.
- `isSyncingUi` guard prevents listener recursion when `syncUiState` updates
  the grayscale `Switch`; `isUpdatingEditor` similarly guards editor text
  watchers. Review any new listener for recursion or lost state.
- `MainActivity.onDestroy()` calls `shizukuGranter.destroy()`; new executors,
  receivers, or callbacks must also be torn down there.
- Edge-to-edge padding recomputed from `WindowInsets.Type.systemBars()` on
  every dispatch; API 35+ enforced edge-to-edge and API 31-34 opt-in via
  `setDecorFitsSystemWindows(false)`. No fixed inset padding hacks.
- `ThemeEngine.applyTheme` normalizes hex before any write, checks
  `WRITE_SECURE_SETTINGS`, captures first-run backup with
  `PresetStore.saveBackupIfAbsent`, calls `ThemeJsonMerger.merge`, persists last
  applied state, syncs the Mono tile, and catches `SecurityException` returning
  false. Invalid hex throws before settings change.
- `ThemeJsonMerger.merge` writes `KEY_SYSTEM_PALETTE`, `KEY_THEME_STYLE`,
  `KEY_COLOR_SOURCE="preset"`, `KEY_TIMESTAMP`, and preserves every unrelated
  Motorola key including nested objects, numbers, booleans, and null values.
  `resetToDefault` restores backup verbatim with bumped timestamp or strips
  only the three color keys; `PresetStore` never overwrites first backup.
- Tiles respect lock screen via `isLocked()`/`unlockAndRun`, handle null tile,
  launch `MainActivity` with `NEW_TASK`, `SINGLE_TOP`, `CLEAR_TOP` when
  permission is missing, and refresh after writes; review for crashes or stale
  state.
- Any rotation/recreation crash, dropped hex/style state, overwritten backup,
  or clobbered unrelated key is BLOCKER or MAJOR.

## Dimension 7: Test Depth and Zero Regressions

Checklist:

- Baseline 44 tests must pass unchanged: 18 in `ColorMathTest` covering hex
  parsing/normalization, Rec.601 luminance and clamping, preview accents,
  spritz blend, invalid inputs, locale independence, utility shape; 26 in
  `ThemeJsonMergerTest` covering normalize, merge preservation, managed keys
  and `color_source` preset, timestamp, invalid hex no-write, backup restore,
  color-key stripping, extractor fallbacks, malformed JSON, and locale
  independence.
- Every logic defect fix has a Red-then-Green regression test added first and
  kept; tests must cover boundary cases and failure paths, not tautologies.
- No skipped tests, no weakened assertions, no deleted baseline tests, no new
  test framework or dependency beyond JUnit 4.13.2 and test-only
  `org.json:json:20240303`; no `@Ignore` or `@SuppressLint` hiding defects.
- Full gate evidence shows passing test count at or above baseline, lint 0
  errors / 0 warnings, zero forbidden deps, exact APK bytes under 200000,
  IPC audit PASS, device script syntax PASS, and `git diff app/` empty for
  skill-only work.
- Positive and negative script tests are documented and performed; validator
  reports all categories PASS including symlinks and all 10 trigger cases.

## Self-healing loop

1. Fresh Reviewer runs `run_full_gate.sh` and `python3 scripts/validate_skills.py`,
   reads live files, and emits `VERDICT: FAIL` with defects in the mandatory
   format if anything fails.
2. Fixer owns only files named in defects, adds failing regression test first
   for logic defects, fixes root cause, never weakens checks, and reruns the
   full gate.
3. Dispatch a new Fresh Reviewer with zero prior history to re-audit all 7
   dimensions and every prior defect; do not accept author claims.
4. Commit only after gate and validator pass 100%; repeat up to 3 rounds, then
   escalate remaining blockers.
5. Exit only with `VERDICT: PASS`, zero defects, all 10 trigger cases passing,
   valid symlinks, empty `git diff app/` for skill-only work, and recorded
   baseline evidence: 44 tests, lint 0/0, 100796-byte APK, 0 forbidden deps.
