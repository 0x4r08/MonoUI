# MonoUI Emulator QA Workflow

This reference complements the vendored `android-emulator-skill` scripts with the
exact deterministic commands for the live MonoUI repository. See
`../../EXTERNAL_SOURCES.md` for upstream provenance.

## 1. Deterministic build

MonoUI requires JDK 17. When the default `java` is older, point `JAVA_HOME` at a
JDK 17 installation before Gradle:

```bash
export JAVA_HOME="$HOME/.local/opt/jdk17"
export PATH="$JAVA_HOME/bin:$PATH"
java -version                # must report 17.x
./gradlew testDebugUnitTest lintRelease assembleRelease bundleRelease
```

Expected v2.0.0 baseline: 189 unit tests pass across twelve pure-JVM suites
with 0 skipped (release gate floor at least 120; historical 44-test v1.1 and
79-test v1.3.0 baselines exceeded), lint report has 0 errors and 0 warnings,
the release APK is strictly below 320000 bytes (target 180000-260000 bytes),
and `bundleRelease` produces the release AAB under
`app/build/outputs/bundle/release/app-release.aab`.

Install the release APK on a device with:

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

## 2. ADB shell quoting

Platform Tools 23+ uses ssh-style double-shell quoting through `adb shell`. If an
argument contains spaces or shell metacharacters, quote once for the host shell
and once for the device shell. Examples:

```bash
adb shell input text 'Pure%sMonochrome'
adb shell am start -n com.monoui.app/.MainActivity --es screen settings
adb shell wm size 1280x1600
```

For commands where the device-side shell would interpret tokens, wrap the remote
argument in single quotes that survive the local shell.

## 3. Hermetic preamble

```bash
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell settings get global window_animation_scale
```

Optionally restore the prior values after the run. Do not use sleeps as
synchronization; prefer `am start -W` and UI dump readiness.

## 4. UI hierarchy with uiautomator

```bash
adb shell am force-stop com.monoui.app
adb shell am start -W -n com.monoui.app/.MainActivity
adb shell uiautomator dump /sdcard/monoui-window.xml
adb exec-out cat /sdcard/monoui-window.xml > /tmp/monoui-qa/window.xml
adb shell rm -f /sdcard/monoui-window.xml
```

`screen_mapper.py` wraps this dump and parses interactive nodes. `navigator.py`
finds nodes by text/resource-id/class and emits `input tap` / `input text`.
MonoUI has no XML resource layouts, so most nodes expose `text` and `class`
rather than `resource-id`. Prefer visible text discovered from the dump (for
example `B&W HOME LAUNCHER & TOOLS`, `ICON STYLE`, `Frameless B&W`, `Icon Pack`,
`Noir Glyph`, `Soft Plate`, `Text Only`, `B&W WALLPAPER STUDIO`, or settings
actions)
rather than hardcoding stale v1.2 labels such as `Open Icon Style`.

## 5. Foldable and tablet layout checks

Live v2.0.0 MonoUI presents a centered column capped at 600dp wide on
tablets/foldables (>= 600dp width) and remains usable on phones via
`UiFactory.cappedContentWidth`, used by both `MainActivity` and
`MonoHomeActivity`, with Smart Launcher pages, 3-tier frameless icons, widgets,
categories, calculator, and PIN hidden apps. Compute width in dp as
`pixels / (density / 160)`.

```bash
SERIAL=emulator-5554
cleanup() {
  adb -s "$SERIAL" shell wm size reset || true
  adb -s "$SERIAL" shell wm density reset || true
}
trap cleanup EXIT

adb -s "$SERIAL" shell wm size 2560x1600
adb -s "$SERIAL" shell wm density 320        # 1280x800dp tablet profile; 600dp column = 1200px centered
adb -s "$SERIAL" shell am force-stop com.monoui.app
adb -s "$SERIAL" shell am start -W -n com.monoui.app/.MainActivity
adb -s "$SERIAL" shell uiautomator dump /sdcard/monoui-window.xml
adb -s "$SERIAL" exec-out cat /sdcard/monoui-window.xml > /tmp/monoui-qa/tablet.xml
adb -s "$SERIAL" shell wm size reset
adb -s "$SERIAL" shell wm density reset
```

Configuration changes from `wm size`/`wm density` recreate the foreground
Activity. `MainActivity` preserves preview filter/style/target/URI/icon style/
scrim/live seed state through `onSaveInstanceState`/`onRestoreInstanceState`
plus `MonoPreferences`. `MonoHomeActivity` is intentionally
`stateNotNeeded="true"`: recreation reloads persisted preferences and returns
to the clean Home surface (the app drawer closes and drawer search clears
rather than restoring transient drawer state). Assert the content column width
is capped at 600dp and horizontally centered from the UI hierarchy bounds on
both 640dp and 1280dp wide profiles; also check phone profile 1080x2400 at
density 420 keeps the full available width with 20dp page padding.

For a phone-profile check use `wm size 1080x2400` and `wm density 420`
(about 411x914dp), then reset both.

## 6. Crash and permission capture

```bash
adb logcat -c
adb shell am force-stop com.monoui.app
adb shell am start -W -n com.monoui.app/.MainActivity
adb logcat -d -b crash -v threadtime > /tmp/monoui-qa/crash.txt
adb logcat -d -v threadtime | grep -E 'SecurityException|Permission Denial' || true
```

Expect zero `SecurityException` and zero `FATAL EXCEPTION` lines on the
permission-less cold launch; Play-safe v2.0.0 declares only install-time
`SET_WALLPAPER` and has no runtime permission grant or Shizuku step to run.
The repository's device-agnostic `scripts/verify_device.sh` prints device
manufacturer/model/API (asserts API >= 31), verifies only install-time
`SET_WALLPAPER` and forbidden-permission absence, cold launches `MainActivity`
and `MonoHomeActivity`, confirms the live wallpaper service is resolvable, and
verifies Left Rail Home, App Page tabs, live Search+Calculator, predictive back,
frameless icon corner pixels, Hidden Apps PIN set/unlock/lockout after 5
failures, and widget add-cancel-add-remove; it runs fail-closed crash/ANR/
SecurityException checks and prints the on-device checklist.
`scripts/verify_device.sh --self-test` runs offline permission-dump fixtures
and v2 capability-tier API fixtures without a device.

## 7. Cleanup checklist

- [ ] `wm size reset` and `wm density reset` both executed.
- [ ] Animation scales restored if the device is shared.
- [ ] Temporary device dump removed from `/sdcard`.
- [ ] No `/tmp/monoui-qa` artifacts copied into the repo.
- [ ] `git status --short` shows no unexpected changes after QA.

## 8. Upstream script notes

- `scripts/common.py` handles `ANDROID_HOME`, PATH `adb`, and auto serial resolution.
- `scripts/emu_health_check.sh` was normalized to `set -euo pipefail` and uses
  `${ANDROID_HOME:-}` guards so unset variables do not abort checks.
- The upstream Windows-only `.ps1` helper was omitted; Linux/macOS bash is the
  supported host path for this repo.
- Dead upstream `--json` flags on `app_launcher.py`, `build_and_test.py`, and
  `emulator_manage.py` were removed because they never emitted JSON; only
  `screen_mapper.py` advertises `--json` and emits real JSON.
