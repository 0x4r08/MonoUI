---
name: injecting-input-and-state
description: Use this skill to drive an Android device or emulator from the host shell with `adb shell input` (tap, swipe, text, key events), resize displays with `wm size` and `wm density`, set `window_animation_scale 0`, launch Activities with `am start`, and reset state with `pm clear`. Use when testing foldable or tablet layout on an API 36 emulator via ADB, reproducing screen-size/density bugs, or scripting MonoUI UI journeys. Do NOT use for logcat-only crash capture, APK install/uninstall workflows, or editing MonoUI production code.
---

# Injecting Input and State (skydoves upstream, adapted)

Drive a connected device from the host shell. Upstream provenance and license are
in `../EXTERNAL_SOURCES.md`; full tables are in `references/adb-shell-cheatsheet.md`.

## Prerequisites and quoting

```bash
adb get-state   # must print: device
```

Platform Tools 23+ uses ssh-style double-shell quoting through `adb shell`. Quote
once for the host shell and once for the device shell when passing spaces or shell
metacharacters. Example: `adb shell input text 'hello%sworld'`.

## 1. Input events

```bash
adb shell input tap 540 1200
adb shell input swipe 540 1600 540 600 500
adb shell input swipe 540 1200 540 1200 1000   # long-press in place
adb shell input keyevent KEYCODE_BACK
adb shell input keyevent 66                    # Enter
adb shell input text 'Pure%sMonochrome'        # spaces MUST be %s
```

- `input text` does not accept raw spaces; encode each space as `%s`.
- Unicode is unreliable through `input text`; use UiAutomator in instrumentation.
- Source prefixes: `touchscreen`, `touchpad`, `dpad`, `keyboard`, `mouse`, `stylus`.
- Key codes: `3` HOME, `4` BACK, `66` ENTER, `67` DEL, `82` MENU, `187` RECENTS.

## 2. Hermetic animation preamble

Set all three scales to zero before UI assertions, and restore if needed:

```bash
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell settings get global window_animation_scale   # verify 0 or 0.0
```

## 3. Display size and density (`wm`)

```bash
adb shell wm size
adb shell wm size 1280x1600      # override
adb shell wm size reset          # ALWAYS restore in teardown
adb shell wm density
adb shell wm density 320
adb shell wm density reset
```

`wm size`/`wm density` trigger a configuration change and recreate the foreground
Activity. For MonoUI this must exercise `MainActivity` and `MonoHomeActivity`
recreation and keep studio/launcher state without crashing. Live v1.3.0
implements the 600dp centered-column tablet/foldable layout through
`UiFactory.cappedContentWidth`; this configuration exercises both Activity
recreation/state preservation and the centered column.

### Foldable or tablet layout test on API 36 emulator

Calculate width in dp as `pixels / (density / 160)`. `1280x1600` at density `320`
is `640x800dp` (tablet width). `1080x2400` at density `420` is `411x914dp` (phone).
On live v1.3.0, this 640dp configuration verifies Activity recreation and state
preservation and that the content column is capped at 600dp centered
(600dp = 1200px at density 320; on a wider 2560x1600 profile the column stays
1200px wide centered with side margins).

```bash
SERIAL=emulator-5554            # replace with the serial from: adb devices
adb -s "$SERIAL" shell wm size 1280x1600
adb -s "$SERIAL" shell wm density 320
adb -s "$SERIAL" shell am force-stop com.monoui.app
adb -s "$SERIAL" shell am start -W -n com.monoui.app/.MainActivity
adb -s "$SERIAL" shell uiautomator dump /sdcard/monoui-window.xml
adb -s "$SERIAL" exec-out cat /sdcard/monoui-window.xml > /tmp/monoui-window.xml
adb -s "$SERIAL" shell wm size reset
adb -s "$SERIAL" shell wm density reset
```

Use a shell `trap` to guarantee both `reset` calls even when assertions fail.

## 4. Settings and app state

| Operation | Command |
|---|---|
| Read a setting | `adb shell settings get global window_animation_scale` |
| Write a setting | `adb shell settings put secure accessibility_display_daltonizer_enabled 1` |
| Kill process, keep data | `adb shell am force-stop com.monoui.app` |
| Wipe app data/cache | `adb shell pm clear com.monoui.app` |
| Modern stop | `adb shell cmd activity stop-app com.monoui.app` |

`pm clear com.monoui.app` wipes `monoui_prefs` (favorites, icon style,
wallpaper filter/style/target/mode, live color seed, and photo URI state) and
all local state. Use it only for deliberate clean-room tests; Play-safe v1.3.0
has no runtime permission to re-grant. `am force-stop` preserves local state.

## 5. Launching Activities

```bash
adb shell am start -S -W -n com.monoui.app/.MainActivity
adb shell am start -n com.monoui.app/.MainActivity --es screen settings --ez debug true
adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME
```

Intent extras: `--es` string, `--ez` boolean, `--ei` int, `--el` long, `--ef` float,
`--eu` URI, `--ecn` component. `-S` force-stops first; `-W` waits for launch.

## 6. Modern `cmd` wrapper (API 24+, required on API 30+)

`svc wifi`/`svc bluetooth`/`svc data` silently no-op on API 30+. Use:

```bash
adb shell cmd wifi set-wifi-enabled disabled
adb shell cmd wifi status
adb shell cmd connectivity airplane-mode enable
adb shell cmd uimode night yes
adb shell cmd appops set com.monoui.app RUN_IN_BACKGROUND deny
```

## Mandatory rules

- MUST use `cmd` instead of `svc` on API 30+.
- MUST encode spaces as `%s` in `input text`; double-shell quote metacharacters.
- MUST call `wm size reset` and `wm density reset` in teardown after overrides.
- MUST set all three animation scales to `0` before UI-asserting runs.
- MUST use `pm clear` only when a full data wipe is intended; `force-stop` preserves data.
- MUST NOT use `Thread.sleep` to wait for UI readiness; prefer `am start -W` and dump/layout readiness.

## Verification

- [ ] `settings get global window_animation_scale` returns `0` or `0.0`.
- [ ] Every `wm size`/`wm density` override has matching `reset` commands.
- [ ] Both MainActivity and MonoHomeActivity keep state across the 640dp-wide
      recreation and center a content column capped at 600dp (verify via UI
      hierarchy bounds on a wide `wm size` profile such as 2560x1600 at density 320).
- [ ] No permission grant/revoke or Shizuku setup step is required for MonoUI.
- [ ] No `svc wifi`/`svc bluetooth`/`svc data` remains in scripts.

## References

- `references/adb-shell-cheatsheet.md`: key codes, intent flags, settings keys, `cmd` services.
- `.agents/skills/extracting-logs-with-logcat/SKILL.md`: crash/log capture after input.
- `.agents/skills/installing-and-managing-apps/SKILL.md`: install, inspect, and reset commands.
