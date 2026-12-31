# ADB Shell Cheatsheet

Adapted from skydoves `android-testing-skills` `adb/control/injecting-input-and-state`
(see `../../EXTERNAL_SOURCES.md` for commit SHA and license). MonoUI package:
`com.monoui.app`; launcher component: `com.monoui.app/.MainActivity`.

## Input grammar

`input [SOURCE] COMMAND [ARG...]`

| Command | Effect |
|---|---|
| `input tap X Y` | Tap at screen coordinates |
| `input swipe X1 Y1 X2 Y2 [MS]` | Drag; default duration about 300 ms |
| `input draganddrop X1 Y1 X2 Y2 [MS]` | Drag-and-drop event sequence |
| `input keyevent KEYCODE [KEYCODE...]` | Send key event(s); numeric or mnemonic |
| `input text TEXT` | Type; encode spaces as `%s` |
| `input motionevent DOWN X Y` | Inject raw motion events |

## Key codes

| Mnemonic | Code | Use |
|---|---:|---|
| `KEYCODE_HOME` | 3 | Home |
| `KEYCODE_BACK` | 4 | Back |
| `KEYCODE_DPAD_UP/DOWN/LEFT/RIGHT/CENTER` | 19-23 | Focus traversal |
| `KEYCODE_VOLUME_UP/DOWN/MUTE` | 24/25/164 | Volume |
| `KEYCODE_POWER` | 26 | Power |
| `KEYCODE_TAB` | 61 | Tab |
| `KEYCODE_ENTER` | 66 | Submit |
| `KEYCODE_DEL` | 67 | Backspace |
| `KEYCODE_MENU` | 82 | Menu |
| `KEYCODE_APP_SWITCH` | 187 | Recents |
| `KEYCODE_SLEEP` | 223 | Sleep |
| `KEYCODE_WAKEUP` | 224 | Wake |

## `wm` (window manager)

| Command | Effect |
|---|---|
| `wm size` | Read logical size |
| `wm size 1080x2400` | Override size (triggers Activity recreation) |
| `wm size reset` | Restore physical default |
| `wm density` | Read dpi |
| `wm density 320` | Override density |
| `wm density reset` | Restore default dpi |
| `wm dismiss-keyguard` | Dismiss insecure keyguard |
| `wm user-rotation lock 0` | Lock rotation (0/1/2/3 = 0/90/180/270 degrees) |

Width in dp = width px / (density / 160). Live MonoUI v2.0.0 centers a content
column capped at 600dp on tablets/foldables (600dp or wider) through
`UiFactory.cappedContentWidth` in both MainActivity and MonoHomeActivity; verify
with UI hierarchy bounds after a wide `wm size`/`wm density` override and reset
both in teardown.

## `settings` keys

| Namespace | Key | Purpose |
|---|---|---|
| `global` | `window_animation_scale` | Set to `0` for stable UI tests |
| `global` | `transition_animation_scale` | Set to `0` |
| `global` | `animator_duration_scale` | Set to `0` |
| `system` | `font_scale` | Type-scale tests; e.g. `1.3` |
| `secure` | `accessibility_display_daltonizer_enabled` | System color correction (read-only for MonoUI QA) |
| `secure` | `accessibility_display_daltonizer` | System color correction mode (MonoUI never writes) |
| `secure` | `long_press_timeout` | Stabilise long-press tests |
| `global` | `policy_control` | e.g. `immersive.full=*` |

Namespaces are `global`, `system`, `secure`. Commands: `settings get`, `settings put`,
`settings delete`, `settings list`, `settings reset`.

## `am start` intent flags

| Token | Effect |
|---|---|
| `-a ACTION` | Intent action |
| `-d URI` | Data URI |
| `-t MIME` | MIME type |
| `-c CATEGORY` | Category |
| `-n PKG/.Activity` | Explicit component |
| `-f FLAGS` | Hex intent flags |
| `--es KEY VALUE` | String extra |
| `--ez KEY true` | Boolean extra |
| `--ei KEY 42` | Int extra |
| `--el KEY 123` | Long extra |
| `--ef KEY 1.5` | Float extra |
| `--eu KEY URI` | URI extra |
| `--ecn KEY COMPONENT` | ComponentName extra |
| `-S` | Force-stop target before start |
| `-W` | Wait for launch completion |

## Modern `cmd` services (API 24+, required on API 30+)

| Invocation | Effect |
|---|---|
| `cmd activity stop-app PKG` | Modern force-stop |
| `cmd activity broadcast ...` | Modern broadcast |
| `cmd package install -r -t -g PATH` | Modern install |
| `cmd package compile -m speed -f PKG` | Force AOT compile |
| `cmd appops set PKG OP allow` | Toggle an AppOp |
| `cmd jobscheduler run -f PKG JOB_ID` | Run a JobService now |
| `cmd uimode night yes` | Dark mode on |
| `cmd locale set-app-locales PKG --locales en-US` | Per-app locale (API 33+) |
| `cmd statusbar expand-notifications` | Open notification shade |
| `cmd wifi set-wifi-enabled enabled` | Wi-Fi toggle on modern releases |
| `cmd connectivity airplane-mode enable` | Airplane mode |
| `cmd testharness enable` | Hermetic test-harness state |

`svc wifi`, `svc bluetooth`, and `svc data` are no-ops on API 30+.

## Teardown discipline

- Wrap override tests in `trap 'adb -s "$SERIAL" shell wm size reset; adb -s "$SERIAL" shell wm density reset' EXIT`.
- Re-read `wm size` and `wm density` after reset; physical size is labeled
  `Physical size` and override is labeled `Override size` only while active.
- Never leave animation scales at zero on a shared physical device unless the user agrees.
