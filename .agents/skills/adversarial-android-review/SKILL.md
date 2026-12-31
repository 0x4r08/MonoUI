---
name: adversarial-android-review
description: Use for hostile pre-release review before tagging v2.0.0, principal-engineer audit, strict TDD red-green discipline, Play-safe lint 0/0 verification, APK and AAB build integrity, 3-tier icon pipeline and Smart Launcher replica review, and the one-command full release gate. Do NOT use for authoring features, implementing fixes, or one-off runtime QA and emulator automation.
---

# Adversarial Android Review

Act as a hostile principal engineer with fresh context. Assume nothing works
until you run the gate, read the live files, and prove every guardrail fails on
a real violation. PASS requires zero defects across all seven dimensions. Read
`references/review-rubric.md` for the full 7-dimension rubric, baseline
evidence, output format, and self-healing loop before judging any change.

## Live baseline (v2.0.0)

- Unit tests: 189 passing at v2.0.0 baseline with 0 skipped across twelve
  pure-JVM suites under `app/src/test/java/com/monoui/app/core/`: `ColorMathTest`,
  `ApiCapabilitiesTest`, `OemProfileTest`, `WallpaperMathTest`,
  `AppCatalogFilterTest`, `IconRenderMathTest`, `AppFilterParserTest`,
  `IconKnockoutMathTest`, `AppCategorizerTest`, `CalcEvaluatorTest`,
  `PinCryptoTest`, and `HomeLayoutMathTest`. `run_full_gate.sh` enforces the
  `BASELINE_TESTS=120` gate floor and rejects skipped/failures/errors.
- `lintRelease`: 0 errors / 0 warnings.
- Release APK: strictly below 320000 bytes (v2.0.0 target 180000-260000 bytes;
  v1.3.0 reference 123998 bytes); `bundleRelease` must also build the release
  AAB (`app-release.aab`) at `app/build/outputs/bundle/release/app-release.aab`.
- Zero runtime dependencies: no `implementation`, `api`, `compileOnly`, or
  `runtimeOnly` entries in `app/build.gradle.kts`; `aidl = false`; test-only
  dependencies are JUnit 4.13.2 and `org.json:json:20240303`. Never add
  ViewPager2, appcompat, Material, Kotlin, Glide, Coil, Gson, or Shizuku.
- Build facts: versionCode 5, versionName `2.0.0`, minSdk 31, compileSdk 36,
  targetSdk 36, Java 17, release minify and resource shrinking enabled, lint
  `abortOnError = true` and `checkReleaseBuilds = true`, external release signing
  preserved with fail-closed `-PrequireReleaseSigning=true`. Never read or print
  keystore secrets.
- `git diff app/` must be empty for skill-only setup work. Any app change must
  be an intentional, versioned feature with updated evidence, not review drift.
- Live source paths are under `app/src/main/java/com/monoui/app/`; pure logic
  classes include `ApiCapabilities`, `OemProfile`, `ColorMath`, `WallpaperMath`,
  `ThemeStyle`, `AppCatalogFilter`, `IconRenderMath`, `AppFilterParser`,
  `IconKnockoutMath`, `AppCategorizer`, `CalcEvaluator`, `PinCrypto`,
  `HomeLayoutMath`, `LauncherConfigModels`, and `MonoPreferences`; live engines
  include `ExternalIconPackLoader`, `AppCatalog`, `IconGrayscaleRenderer`,
  `WidgetHostController`, `LauncherConfigStore`, `WallpaperBlurHelper`,
  `WallpaperEngine`, `ShortcutPinHelper`, and `SystemSettingsNavigator`;
  activities/services are `MainActivity`, `MonoHomeActivity`, and
  `MonoLiveWallpaperService`; UI views live under
  `app/src/main/java/com/monoui/app/ui/` including `SnapPageLayout`,
  `HomePageView`, `CategoryAppPageView`, `WidgetPageView`,
  `SearchCalcOverlayView`, `FolderPopupDialog`, `PinLockDialog`,
  `SlotEditorDialog`, `IconPackSectionView`, and `HomeLayoutSectionView`;
  manifest `app/src/main/AndroidManifest.xml`; R8 rules
  `app/proguard-rules.pro`; build config `app/build.gradle.kts`; device script
  `scripts/verify_device.sh` (with `--self-test` permission and v2 capability
  API fixtures; automated emulator flow verifies Home/App tabs,
  Search+Calculator, predictive back, frameless icon corner pixels, Hidden PIN
  set/unlock/lockout-after-5-failures, and widget add-cancel-add-remove).
- Manifest requests only install-time `SET_WALLPAPER`, keeps
  `allowBackup="false"` and `enableOnBackInvokedCallback="true"`, and has no
  Shizuku, privileged shell, AccessibilityService,
  NotificationListenerService, exact-alarm, location, foreground service,
  tile, or receiver components. Queries cover MAIN/LAUNCHER, MAIN/HOME,
  SET_WALLPAPER, PICK_IMAGES, standard icon-pack theme intents,
  `ginlemon.iconpackstudio` installed-state check, and actual OEM packages.
  Zero `CONTEXT_INCLUDE_CODE`, zero unhardened XML parsers, zero shell
  execution. XML is limited to the manifest, `values/themes.xml`, vector
  drawables in `drawable/`, `mipmap-anydpi/ic_launcher.xml`, and
  `res/xml/mono_live_wallpaper.xml`; zero `res/layout`, zero bundled
  PNG/JPG/WebP, zero Kotlin, and zero bundled third-party icon-pack assets.

## Mandatory rules

### 1. Fresh-Context Reviewer rule

- Every review starts in a new context with zero prior authoring history. Do
  not inherit the author's assumptions, summary, or claims.
- Read `AGENTS.md`, the target `SKILL.md`, its references, its scripts, and the
  live application sources, tests, and scripts yourself before scoring.
- Run commands yourself. Treat author output and docs as untrusted claims until
  the live repository and command output confirm them.
- Be hostile: try to break routing, scripts, symlinks, budgets, lint parsing,
  bitmap math, knockout flood fill, optical crop, icon-pack XML hardening,
  icon cache/recycle rules, Smart Launcher paging/gestures, predictive back,
  alarm receiver lifecycle, widget IDs, PIN crypto/backoff, calculator limits,
  blur guards, live wallpaper loops, lifecycle guards, Play permissions, AAB
  structure, and negative cases. Rubber stamping is a review failure.

### 2. Strict TDD Red to Green rule

For every logic defect discovered (Java, shell parser, Python validator, or
gate logic):

1. Write the smallest failing regression test first in the appropriate suite
   or temporary negative fixture. Never start with the production fix.
2. Run it and observe failure for the right reason (Red). Save the evidence.
3. Apply the minimal root-cause fix in production code or script.
4. Rerun the new test and the full gate to confirm Green with zero regressions.
5. Keep the regression test permanently; the 189-test v2.0.0 baseline may only
   grow (release gate floor remains 120).

- Never weaken, delete, skip, mock away, or rewrite a test expectation to make
  a defect pass. Never hardcode output to appease a guardrail.
- Never commit a logic fix without its regression test; if a script defect is
  fixed, add or preserve a negative fixture proving the bad input fails.

### 3. Mandatory defect output format

Start with an explicit `PASS` or `FAIL` verdict. Report every defect as:

```
[Severity] File:Line — Root Cause — Required Fix
```

- Severity is exactly one of `BLOCKER`, `MAJOR`, `MINOR`.
- `File:Line` points to the live file and line that causes the defect.
- Root Cause states why it is wrong, not just what looks odd.
- Required Fix states the concrete correction and any regression test needed.
- Example shape:
  `[BLOCKER] .agents/skills/adversarial-android-review/SKILL.md:42 — Example root cause — Example required fix`
- End with `VERDICT: PASS` only when zero defects exist across all 7
  dimensions. Any defect, including `MINOR`, yields `VERDICT: FAIL`.
- Report counts per dimension as `PASS` or `FAIL`; never leave a dimension
  unscored.

### 4. Prohibited reviewer and author behaviors

- Never add lazy `@SuppressLint`, `@SuppressWarnings`, lint baselines, test
  `@Ignore`, or broad exception swallowing to hide a finding or warning. Any
  narrow suppression needs concrete proof it is guarded by API level and
  commented; prefer fixing the root cause.
- Never rubber-stamp, approve from summaries, skip running the gate, or skip a
  regression test for a discovered logic defect.
- Never lower thresholds, weaken scripts, remove checks, or edit tests to make
  a gate pass. Never fix a review finding by editing the test instead of the
  root cause.
- Never add runtime dependencies, XML layouts, Kotlin, ViewPager2, AIDL,
  privileged code, `CONTEXT_INCLUDE_CODE`, or new build plugins during review
  fixes for skill-only work.
- Never bundle Icon Pack Studio, Everywhere Transparently, Arcticons, or
  Lawnicons assets; external packs are loaded dynamically or not at all.
- Never let the author of a fix review their own fix in the same context.

### 5. Required gate commands

Run from the repo root. `run_full_gate.sh` auto-detects JDK 17 and stops on
first failure.

```bash
.agents/skills/adversarial-android-review/scripts/run_full_gate.sh
python3 scripts/validate_skills.py
bash -n scripts/verify_device.sh
./scripts/verify_device.sh --self-test
```

- Full gate pass criteria: exit 0; summary table shows unit tests passing at or
  above the 120-test gate floor across twelve suites (189 live at v2.0.0
  baseline) with 0 skipped/failures/errors, lint 0 errors / 0 warnings,
  release APK bytes printed exactly and
  strictly below 320000, release AAB built with exact bytes and valid
  `base/manifest/AndroidManifest.xml`/`base/dex/classes.dex`, 0 forbidden
  runtime deps, Play safety audit PASS (static + merged APK + AAB), and device
  script syntax PASS.
- Validator pass criteria: exit 0 with every category PASS, including
  frontmatter, budgets, dead links, placeholders, script hygiene, symlinks,
  documentation contracts, color matrix/mutability contracts, guardrail
  regressions, and every trigger disambiguation case.
- Also run `bash -n` on every shell script under `.agents/skills/`, verify
  executable bits, and run `git diff app/` to confirm zero unintended app drift.
- Prove guardrails catch real violations with positive and negative checks:
  budget fails under a tiny byte cap and on a fake runtime dependency; the Play
  audit fails on temporary source containing `Runtime.getRuntime().exec(...)`,
  a Shizuku word, `CONTEXT_INCLUDE_CODE`, unhardened `SAXParserFactory`/
  `DocumentBuilderFactory`, on a temporary manifest declaring `INTERNET`,
  `BIND_NOTIFICATION_LISTENER_SERVICE`, `SCHEDULE_EXACT_ALARM`, location, or
  `FOREGROUND_SERVICE`, on `allowBackup="true"`, on a permissions file
  containing a forbidden permission, and on empty source; run clean minimal
  fixtures that pass, and prove `--aab` rejects malformed bundles. Clean up
  temporary fixtures after.

### 6. Seven-dimension audit

Use `references/review-rubric.md` for full checklists:

1. Play Store, Zero-Shizuku and UPI/BHIM purity.
2. Icon pack security and 3-tier visual quality.
3. Smart Launcher UX, paging, and gestures.
4. Widget host, calculator, and PIN security.
5. Memory, threading, and lifecycle.
6. Skills, guardrails, documentation, and binary/build accuracy.
7. Test depth and zero regressions.

Ground every check in live classes and paths: `MainActivity`,
`MonoHomeActivity`, `MonoLiveWallpaperService`, `SnapPageLayout`,
`HomePageView`, `CategoryAppPageView`, `WidgetPageView`,
`SearchCalcOverlayView`, `IconPackSectionView`, `HomeLayoutSectionView`,
`SystemSettingsNavigator`, `AppCatalog`, `AppCatalogFilter`,
`ExternalIconPackLoader`, `IconGrayscaleRenderer`, `IconRenderMath`,
`IconKnockoutMath`, `AppFilterParser`, `AppCategorizer`, `CalcEvaluator`,
`PinCrypto`, `HomeLayoutMath`, `LauncherConfigModels`, `LauncherConfigStore`,
`WidgetHostController`, `WallpaperBlurHelper`, `MonoPreferences`,
`ShortcutPinHelper`, `WallpaperEngine`, `WallpaperMath`, `ColorMath`,
`ThemeStyle`, `ApiCapabilities`, `OemProfile`, `PreviewCard`,
`WallpaperSectionView`, `LauncherAndToolsSectionView`, `UiFactory`,
`android:allowBackup` in `app/src/main/AndroidManifest.xml`,
`app/build.gradle.kts`, `app/proguard-rules.pro`, and `scripts/verify_device.sh`.
v2.0.0 features and classes are live; label only genuinely future work as
planned rather than claiming live classes are absent.

### 7. Self-healing loop and exit condition

1. Fresh Reviewer runs the gate and validator read-only, audits all 7
   dimensions, and emits `VERDICT: FAIL` with the defect list in exact format.
2. Fixer edits only files named in the defect report, writes failing
   regression tests first for logic defects, fixes root causes, and reruns the
   full gate.
3. Spawn a new Fresh Reviewer to re-audit the full scope plus every prior
   defect. Never accept the Fixer's summary alone.
4. Repeat up to 4 rounds, then escalate unresolved blockers.
5. Exit only on `VERDICT: PASS` with zero defects and 100% pass on the full
   gate and `scripts/validate_skills.py`; record test count (12 suites, 189
   live tests at v2.0.0 baseline, gate floor 120), lint 0/0, APK/AAB bytes,
   negative test results, `--self-test` result, and final validator output as
   evidence.
