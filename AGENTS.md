# MonoUI Agent Contract

MonoUI (`com.monoui.app`) is an ultra-lightweight offline Android theme studio.
Read this file first, then load the exact skill from `.agents/skills/` for the task.

## Non-negotiable architecture invariants

- **Pure Java 17 + Android Framework SDK.** No Kotlin, no Jetpack/Compose, no
  XML layouts (`app/src/main/res/layout/` is forbidden). Build UI programmatically
  using `UiFactory.dp()`/`UiFactory.sp()` (no raw pixel literals) and >= 48dp targets.
- **Dependency freeze.** Runtime dependencies are only
  `dev.rikka.shizuku:api:13.1.5` and `dev.rikka.shizuku:provider:13.1.5`.
  `androidx.annotation:annotation:1.3.0` is compile-only; test deps are JUnit
  4.13.2 and `org.json:json:20240303`. Never add appcompat, activity, material,
  exifinterface, Kotlin stdlib, Glide, Coil, or Gson.
- **Budgets.** Release APK must stay < 200000 bytes (baseline 100796 bytes at
  v1.1.0), unit tests stay green (baseline 44), and `lintRelease` stays 0 errors /
  0 warnings with `git diff app/` empty for skill-only work.
- **Version reach.** Live build is minSdk 31 (Android 12), compile/targetSdk 36,
  Java 17. v1.2.0 extends universal support across API 31-37 (Android 12-17) via
  pure-Java capability/OEM tiering; never hardcode one phone model.
- **Security.** Manifest keeps `allowBackup="false"`, zero `INTERNET` or storage
  permissions, and only `WRITE_SECURE_SETTINGS` (granted by Shizuku shell-UID
  one-shot `UserService` or ADB fallback). All shell execution uses allowlisted
  `ProcessBuilder(String[])`, never `sh -c` / `Runtime.exec(String)`.
- **Lifecycle.** Live v1.1.0 `MainActivity` preserves hex/style/last-valid
  state across Monet-triggered recreation, guards UI listener recursion with
  `isSyncingUi`, and handles `WindowInsets.Type.systemBars()`. A centered
  max-600dp column on tablets is a planned v1.2.0/new-work UI requirement and
  is not implemented in live v1.1.0 yet.
- **Project layout.** Core `app/src/main/java/com/monoui/app/core/`, Shizuku
  `.../grant/` with AIDL `app/src/main/aidl/com/monoui/app/grant/IPrivilegeService.aidl`,
  tiles `.../tiles/`, UI `.../ui/`; R8 rules in `app/proguard-rules.pro`.

## Skill routing table (canonical source: `.agents/skills/`)

| Task type | Load this skill |
| :--- | :--- |
| Any MonoUI feature, Java/UI change, forbidden library request (Material3/Compose/XML), APK size or dependency regression, MainActivity rotation/recreation crash | `.agents/skills/monoui-zero-bloat-java/SKILL.md` |
| Android 12-17 (API 31-37) Monet JSON keys, edge-to-edge, themed icons, photo picker, >= 600dp resizability, Pixel/Motorola/Samsung/HyperOS/OnePlus/Nothing/Vivo quirks | `.agents/skills/android-monet-oem-compat/SKILL.md` |
| Shizuku AIDL/`UserService`, shell-UID grant hardening, `content update` exit-0 trap, Manifest permissions/queries, R8 keeps | `.agents/skills/shizuku-ipc-hardening/SKILL.md` |
| B&W wallpaper studio, gallery photo decode, 108MP/OOM/HARDWARE bitmap crash, ImageDecoder/ColorMatrix/ExecutorService/recycle | `.agents/skills/android-bitmap-wallpaper/SKILL.md` |
| TDD red-green, hostile fresh-context pre-release review before v1.2.0, lint 0/0, full release gate | `.agents/skills/adversarial-android-review/SKILL.md` |
| ADB input, `wm size`/`wm density`, foldable/tablet API 36 emulator layout, animation scales, `pm clear` vs force-stop | `.agents/skills/injecting-input-and-state/SKILL.md` |
| Scripted emulator QA, `uiautomator` screen mapping/navigation, AVD lifecycle, health check | `.agents/skills/android-emulator-skill/SKILL.md` |
| `adb logcat` crash buffer, `--pid`, buffer filters, R8 log stripping | `.agents/skills/extracting-logs-with-logcat/SKILL.md` |
| `adb install` flags, `pm grant`/`revoke`, package reset/inspection, install errors | `.agents/skills/installing-and-managing-apps/SKILL.md` |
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
0 warnings), `assembleRelease`, `check_apk_budget.sh`, `audit_shizuku_ipc.sh`,
and `bash -n scripts/verify_device.sh`, stopping on the first failure and printing
a compact summary with exact APK bytes. On a connected device, use
`./scripts/verify_device.sh` for the manual Motorola theme backup/checklist.

Baseline expected output: 44 tests passing, lint `0 errors / 0 warnings`, zero
forbidden dependencies, release APK 100796 bytes (unless an intentional app
change updates it under the < 200000 byte ceiling).
