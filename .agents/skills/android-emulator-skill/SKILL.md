---
name: android-emulator-skill
description: Production-ready scripts for Android emulator QA covering environment health checks, semantic UI navigation via `uiautomator`, gestures, key events, app lifecycle, build/test wrappers, log monitoring, and AVD management. Use for emulator smoke tests, screen mapping, and scripted Android UI automation; Do NOT use for editing MonoUI app code, Monet/OEM policy decisions, logcat-only triage, or raw input/wm shell recipes.
---

# Android Emulator Skill (upstream, adapted)

Accessibility-driven emulator automation with structured output instead of pixel
guessing. Upstream commit and license are recorded in `../EXTERNAL_SOURCES.md`.
For MonoUI-specific QA order and cleanup, read
`references/emulator-qa-workflow.md`.

## Safety boundary

- Read-only against MonoUI source. Never edit `app/src/main/**` or
  `app/build.gradle.kts` from emulator scripts.
- Write temporary UI dumps, screenshots, and logs under `/tmp/monoui-qa`.
- ADB device scripts (`app_launcher.py`, `log_monitor.py`, `screen_mapper.py`,
  `navigator.py`, `gesture.py`, `keyboard.py`) target the single connected
  device automatically; if multiple devices are connected, pass
  `--serial SERIAL` on those commands. `build_and_test.py`,
  `emulator_manage.py`, and `emu_health_check.sh` do not take `--serial`.

## Quick start

```bash
# 1. Verify host tools, ADB, emulator, JDK, Python, and connected devices.
bash scripts/emu_health_check.sh

# 2. Launch MonoUI on the emulator.
python3 scripts/app_launcher.py --launch com.monoui.app

# 3. Map visible UI elements.
python3 scripts/screen_mapper.py

# 4. Tap a button by visible text.
python3 scripts/navigator.py --find-text "Wallpaper" --tap

# 5. Type into an EditText.
python3 scripts/navigator.py --find-class EditText --enter-text "FFFFFF"
```

All scripts accept `--help` for options; `screen_mapper.py` supports `--json`
for machine-readable output. Shared ADB helpers live in `scripts/common.py`.

## Production scripts

| Script | Purpose | Key options |
|---|---|---|
| `scripts/emu_health_check.sh` | Check env, ADB, emulator, JDK, Python, devices | `--help` |
| `scripts/build_and_test.py` | Gradle wrapper for build and test tasks | `--task`, `--test`, `--clean`, `--verbose` |
| `scripts/log_monitor.py` | Filtered `adb logcat` monitoring (Python-side `--grep`) | `--package`, `--tag`, `--priority`, `--grep`, `--clear`, `--serial` |
| `scripts/screen_mapper.py` | Dump UI hierarchy and list interactive nodes | `--verbose`, `--json`, `--serial` |
| `scripts/navigator.py` | Find and act by text, id, or class | `--find-text`, `--find-id`, `--find-class`, `--index`, `--tap`, `--enter-text`, `--tap-at`, `--serial` |
| `scripts/gesture.py` | Swipes, scrolls, directions | `--swipe`, `--scroll`, `--duration`, `--serial` |
| `scripts/keyboard.py` | Key events and text input | `--key`, `--text`, `--serial` |
| `scripts/app_launcher.py` | Launch, terminate, install, uninstall, list | `--launch`, `--activity`, `--terminate`, `--install`, `--uninstall`, `--list`, `--state`, `--serial` |
| `scripts/emulator_manage.py` | List, boot, shutdown AVDs | `--list`, `--boot`, `--shutdown` |

## Expected workflow

1. Run `emu_health_check.sh` and confirm the JDK is 17+ for MonoUI Gradle builds.
2. Start or boot the target API 36 AVD; wait for `adb get-state` = `device`.
3. Build once with JDK 17 on `JAVA_HOME`/`PATH` (see
   `references/emulator-qa-workflow.md` section 1), run
   `./gradlew testDebugUnitTest lintRelease assembleRelease bundleRelease`, and
   confirm the release APK and AAB exist under `app/build/outputs/`.
4. Install/launch `com.monoui.app` via `app_launcher.py` or
   `scripts/verify_device.sh` when running the full checklist.
5. Use `screen_mapper.py --json` then `navigator.py` (`--find-*` plus
   `--tap`/`--enter-text`) and `keyboard.py` for UI steps.
6. On failure, capture `log_monitor.py` output plus `adb logcat -d -b crash` to
   `/tmp/monoui-qa`, then reset emulator state.

## Common patterns

- **Auto-device detection**: for scripts that accept `--serial`, omit it when
  one device is attached; pass `--serial SERIAL` when several are attached.
- **Output formats**: concise human output by default; `screen_mapper.py --json`
  emits machine-readable JSON.
- **Semantic navigation**: prefer text/resource-id/content-desc over coordinates.
- **State cleanup**: uninstall/reinstall or `pm clear com.monoui.app` only in
  deliberate clean-room runs; `pm clear` removes local `monoui_prefs` state
  (favorites, icon style, wallpaper/live seed preferences).
- **Determinism**: use `am start -W` waits, animation scales `0`, and teardown of
  any `wm size`/`wm density` override.

## Requirements

- Android SDK Platform-Tools (`adb`), Android Emulator, JDK 17+ (MonoUI), Python 3.
- `uiautomator` available on the device image (API 36 emulator images include it).

## References

- `references/emulator-qa-workflow.md`: MonoUI emulator QA checklist, deterministic
  build, `uiautomator`, `wm size`, animation scales, crash capture, and cleanup.
- `.agents/skills/android-cli/SKILL.md`: Google CLI layout/screen inspection.
- `.agents/skills/injecting-input-and-state/SKILL.md`: raw input and `wm` recipes.
- `.agents/skills/extracting-logs-with-logcat/SKILL.md`: logcat buffers and filters.
