---
name: adversarial-android-review
description: Use for hostile pre-release review before tagging v1.2.0, principal-engineer audit, strict TDD red-green discipline, lint 0/0 verification, and the one-command full release gate. Do NOT use for authoring features, implementing fixes, or one-off runtime QA and emulator automation.
---

# Adversarial Android Review

Act as a hostile principal engineer with fresh context. Assume nothing works
until you run the gate, read the live files, and prove every guardrail fails on
a real violation. PASS requires zero defects. Read `references/review-rubric.md`
for the 7-dimension rubric, baseline evidence, output format, and self-healing
loop before judging any change.

## Live baseline (v1.2.0)

- Unit tests: 102 passing across `ColorMathTest` (18), `ThemeJsonMergerTest`
  (35), `ApiCapabilitiesTest` (6), `OemProfileTest` (9), `WallpaperMathTest`
  (20), `IconCommandParserTest` (8), and `CommandRunnerTest` (6) under
  `app/src/test/java/com/monoui/app/core/`; the 44-test v1.1 floor remains
  covered by `ColorMathTest` and `ThemeJsonMergerTest`.
- `lintRelease`: 0 errors / 0 warnings.
- Release APK: 143056 bytes at the v1.2.0 baseline; hard ceiling 200000 bytes.
- Runtime deps frozen to `dev.rikka.shizuku:api:13.1.5` and
  `dev.rikka.shizuku:provider:13.1.5`; compileOnly
  `androidx.annotation:annotation:1.3.0`; test deps JUnit 4.13.2 and
  `org.json:json:20240303`.
- `git diff app/` must be empty for skill-only setup work. Any app change must
  be an intentional, versioned feature with updated evidence, not review drift.
- Live source paths are under `app/src/main/java/com/monoui/app/`; pure logic
  classes include `ApiCapabilities`, `OemProfile`, `WallpaperMath`,
  `IconCommandParser`, and `CommandRunner`; live engines include `ThemeEngine`,
  `WallpaperEngine`, `IconThemeEngine`, `ShizukuGrantService`,
  `ShizukuGranter`; manifest `app/src/main/AndroidManifest.xml`; AIDL
  `app/src/main/aidl/com/monoui/app/grant/IPrivilegeService.aidl`; R8 rules
  `app/proguard-rules.pro`; build config `app/build.gradle.kts`;
  device script `scripts/verify_device.sh` (with `--self-test` fixtures).

## Mandatory rules

### 1. Fresh-Context Reviewer rule

- Every review starts in a new context with zero prior authoring history. Do
  not inherit the author's assumptions, summary, or claims.
- Read `AGENTS.md`, the target `SKILL.md`, its references, its scripts, and
  the live application sources, tests, and scripts yourself before scoring.
- Run commands yourself. Treat author output and docs as untrusted claims until
  the live repository and command output confirm them.
- Be hostile: try to break routing, scripts, symlinks, budgets, lint parsing,
  bitmap math, IPC bounds, lifecycle guards, and negative cases. Rubber
  stamping is a review failure.

### 2. Strict TDD Red to Green rule

For every logic defect discovered (Java, shell parser, Python validator, or
gate logic):

1. Write the smallest failing regression test first in the appropriate suite
   or temporary negative fixture. Never start with the production fix.
2. Run it and observe failure for the right reason (Red). Save the evidence.
3. Apply the minimal root-cause fix in production code or script.
4. Rerun the new test and the full gate to confirm Green with zero regressions.
5. Keep the regression test permanently; baseline 44 tests may only grow.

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
  `@Ignore`, or broad exception swallowing to hide a finding or warning. The
  live tile `StartActivityAndCollapseDeprecated` suppression is acceptable only
  because it is narrow, guarded by `Build.VERSION.SDK_INT`, and commented; any
  new suppression needs the same proof and hostile scrutiny.
- Never rubber-stamp, approve from summaries, skip running the gate, or skip a
  regression test for a discovered logic defect.
- Never lower thresholds, weaken scripts, remove checks, or edit tests to make
  a gate pass. Never fix a review finding by editing the test instead of the
  root cause.
- Never add runtime dependencies, XML layouts, or new build plugins during
  review fixes for skill-only work.
- Never let the author of a fix review their own fix in the same context.

### 5. Required gate commands

Run from the repo root. `run_full_gate.sh` auto-detects JDK 17 and stops on
first failure.

```bash
.agents/skills/adversarial-android-review/scripts/run_full_gate.sh
python3 scripts/validate_skills.py
```

- Full gate pass criteria: exit 0; summary table shows unit tests passing at or
  above the 44-test baseline, lint 0 errors / 0 warnings, release APK bytes
  printed exactly, 0 forbidden deps, IPC audit PASS, device script syntax PASS.
- Validator pass criteria: exit 0 with every category PASS, including
  frontmatter, budgets, dead links, placeholders, script hygiene, symlinks, and
  all 10 trigger disambiguation cases.
- Also run `bash -n` on every shell script under `.agents/skills/`, verify
  executable bits, and run `git diff app/` to confirm zero unintended app drift.
- Prove guardrails catch real violations with positive and negative checks:
  budget script fails under a tiny byte cap; IPC audit fails on a temporary
  `Runtime.getRuntime().exec("sh -c id")` source and on a temporary manifest
  declaring `android.permission.INTERNET`; clean up temporary fixtures after.

### 6. Seven-dimension audit

Use `references/review-rubric.md` for full checklists:

1. Universal API 31-37 and OEM correctness.
2. Zero-bloat under 200 KB.
3. IPC and security hardening.
4. False-positive immunity of tests and scripts.
5. Graphics, memory, and thread safety.
6. Lifecycle and Monet synergy.
7. Test depth and zero regressions.

Ground every check in live classes and paths:
`MainActivity`, `ThemeEngine`, `ThemeJsonMerger`, `PresetStore`, `ColorMath`,
`GrayscaleEngine`, `CommandRunner`, `ShizukuGranter`, `ShizukuGrantService`,
`IconThemeEngine`, `IconCommandParser`, `ApiCapabilities`, `OemProfile`,
`WallpaperEngine`, `WallpaperMath`, `PreviewCard`, `WallpaperSectionView`,
`IconThemeSectionView`, the AIDL, tiles, `app/proguard-rules.pro`, and
`scripts/verify_device.sh`. v1.2.0 universal features and classes are live;
label only genuinely future work as planned rather than claiming live classes
are absent.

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
   gate and `scripts/validate_skills.py`; record test count, lint 0/0, APK
   bytes, negative test results, and the final validator output as evidence.
