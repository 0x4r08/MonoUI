---
name: adversarial-android-review
description: Use for hostile pre-release review before tagging v1.3.0, principal-engineer audit, strict TDD red-green discipline, Play-safe lint 0/0 verification, APK and AAB build integrity, and the one-command full release gate. Do NOT use for authoring features, implementing fixes, or one-off runtime QA and emulator automation.
---

# Adversarial Android Review

Act as a hostile principal engineer with fresh context. Assume nothing works
until you run the gate, read the live files, and prove every guardrail fails on
a real violation. PASS requires zero defects. Read `references/review-rubric.md`
for the 7-dimension rubric, baseline evidence, output format, and self-healing
loop before judging any change.

## Live baseline (v1.3.0)

- Unit tests: 79 passing with 0 skipped across six pure-JVM suites under
  `app/src/test/java/com/monoui/app/core/`: `ColorMathTest` (18),
  `ApiCapabilitiesTest` (5), `OemProfileTest` (9), `WallpaperMathTest` (25),
  `AppCatalogFilterTest` (12), and `IconRenderMathTest` (10). The historical
  44-test v1.1 floor is exceeded.
- `lintRelease`: 0 errors / 0 warnings.
- Release APK: strictly below 180000 bytes; `bundleRelease` must also build the
  release AAB (`app-release.aab`) at the bundle release output path documented
  in `references/review-rubric.md`.
- Zero runtime dependencies: no `implementation`, `api`, `compileOnly`, or
  `runtimeOnly` entries in `app/build.gradle.kts`; `aidl = false`; test-only
  dependencies are JUnit 4.13.2 and `org.json:json:20240303`.
- Build facts: versionCode 4, versionName `1.3.0`, minSdk 31, compileSdk 36,
  targetSdk 36, Java 17, release minify and resource shrinking enabled, lint
  `abortOnError = true` and `checkReleaseBuilds = true`, external release signing
  preserved with fail-closed `-PrequireReleaseSigning=true`. Never read or print
  keystore secrets.
- `git diff app/` must be empty for skill-only setup work. Any app change must
  be an intentional, versioned feature with updated evidence, not review drift.
- Live source paths are under `app/src/main/java/com/monoui/app/`; pure logic
  classes include `ApiCapabilities`, `OemProfile`, `ColorMath`, `WallpaperMath`,
  `ThemeStyle`, `AppCatalogFilter`, `IconRenderMath`, and `MonoPreferences`;
  live engines include `AppCatalog`, `IconGrayscaleRenderer`, `WallpaperEngine`,
  `ShortcutPinHelper`, and `SystemSettingsNavigator`; activities/services are
  `MainActivity`, `MonoHomeActivity`, and `MonoLiveWallpaperService`; UI views
  live under `app/src/main/java/com/monoui/app/ui/`; manifest
  `app/src/main/AndroidManifest.xml`; R8 rules `app/proguard-rules.pro`; build
  config `app/build.gradle.kts`; device script `scripts/verify_device.sh` (with
  `--self-test` permission/API fixtures).
- Manifest requests only install-time `SET_WALLPAPER`, keeps
  `allowBackup="false"` and `enableOnBackInvokedCallback="true"`, and has no
  Shizuku, privileged shell, Accessibility, tile, receiver, or foreground
  service components. XML is limited to the manifest, `values/themes.xml`,
  vector drawables in `drawable/`, `mipmap-anydpi/ic_launcher.xml`, and
  `res/xml/mono_live_wallpaper.xml`; zero `res/layout`, zero bundled PNG/JPG/WebP
  wallpapers, zero Kotlin.

## Mandatory rules

### 1. Fresh-Context Reviewer rule

- Every review starts in a new context with zero prior authoring history. Do
  not inherit the author's assumptions, summary, or claims.
- Read `AGENTS.md`, the target `SKILL.md`, its references, its scripts, and
  the live application sources, tests, and scripts yourself before scoring.
- Run commands yourself. Treat author output and docs as untrusted claims until
  the live repository and command output confirm them.
- Be hostile: try to break routing, scripts, symlinks, budgets, lint parsing,
  bitmap math, icon cache/recycle rules, predictive back, live wallpaper loops,
  lifecycle guards, Play permissions, and negative cases. Rubber stamping is a
  review failure.

### 2. Strict TDD Red to Green rule

For every logic defect discovered (Java, shell parser, Python validator, or
gate logic):

1. Write the smallest failing regression test first in the appropriate suite
   or temporary negative fixture. Never start with the production fix.
2. Run it and observe failure for the right reason (Red). Save the evidence.
3. Apply the minimal root-cause fix in production code or script.
4. Rerun the new test and the full gate to confirm Green with zero regressions.
5. Keep the regression test permanently; baseline 79 tests may only grow.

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
- Never add runtime dependencies, XML layouts, Kotlin, AIDL, privileged code,
  or new build plugins during review fixes for skill-only work.
- Never let the author of a fix review their own fix in the same context.

### 5. Required gate commands

Run from the repo root. `run_full_gate.sh` auto-detects JDK 17 and stops on
first failure.

```bash
.agents/skills/adversarial-android-review/scripts/run_full_gate.sh
python3 scripts/validate_skills.py
```

- Full gate pass criteria: exit 0; summary table shows unit tests passing at or
  above the 79-test baseline with 0 skipped/failures/errors, lint 0 errors /
  0 warnings, release APK bytes printed exactly and below 180000, release AAB
  built with exact bytes, 0 forbidden runtime deps, Play safety audit PASS, and
  device script syntax PASS.
- Validator pass criteria: exit 0 with every category PASS, including
  frontmatter, budgets, dead links, placeholders, script hygiene, symlinks, and
  every trigger disambiguation case.
- Also run `bash -n` on every shell script under `.agents/skills/`, verify
  executable bits, and run `git diff app/` to confirm zero unintended app drift.
- Prove guardrails catch real violations with positive and negative checks:
  budget fails under a tiny byte cap and on a fake runtime dependency; the Play
  audit fails on a temporary source containing `Runtime.getRuntime().exec(...)`
  or a Shizuku word, on a temporary manifest declaring `INTERNET`, on a
  permissions file containing a forbidden permission, and on empty source; run
  clean minimal fixtures that pass. Clean up temporary fixtures after.

### 6. Seven-dimension audit

Use `references/review-rubric.md` for full checklists:

1. Zero-Shizuku Play/UPI purity.
2. Launcher reliability and UX.
3. Graphics, caching, and battery.
4. Universal API 31-37 and OEM correctness.
5. Binary, AAB, and build integrity.
6. Skills, documentation, and guardrails.
7. Test depth and zero regressions.

Ground every check in live classes and paths: `MainActivity`,
`MonoHomeActivity`, `MonoLiveWallpaperService`, `SystemSettingsNavigator`,
`AppCatalog`, `AppCatalogFilter`, `IconGrayscaleRenderer`, `IconRenderMath`,
`MonoPreferences`, `ShortcutPinHelper`, `WallpaperEngine`, `WallpaperMath`,
`ColorMath`, `ThemeStyle`, `ApiCapabilities`, `OemProfile`, `PreviewCard`,
`WallpaperSectionView`, `LauncherAndToolsSectionView`, `UiFactory`,
`app/src/main/AndroidManifest.xml`, `app/build.gradle.kts`,
`app/proguard-rules.pro`, and `scripts/verify_device.sh`. v1.3.0 features and
classes are live; label only genuinely future work as planned rather than
claiming live classes are absent.

### 7. Self-healing loop and exit condition

1. Fresh Reviewer runs the gate and validator read-only, audits all 7
   dimensions, and emits `VERDICT: FAIL` with the defect list in exact format.
2. Fixer edits only files named in the defect report, writes failing
   regression tests first for logic defects, fixes root causes, and reruns the
   full gate.
3. Spawn a new Fresh Reviewer to re-audit the full scope plus every prior
   defect. Never accept the Fixer's summary alone.
4. Repeat up to 3 rounds, then escalate unresolved blockers.
5. Exit only on `VERDICT: PASS` with zero defects and 100% pass on the full
   gate and `scripts/validate_skills.py`; record test count, lint 0/0, APK/AAB
   bytes, negative test results, and the final validator output as evidence.
