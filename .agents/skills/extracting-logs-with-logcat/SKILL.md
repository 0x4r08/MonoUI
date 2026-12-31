---
name: extracting-logs-with-logcat
description: "Use this skill to capture and filter Android device logs with `adb logcat`: dump snapshots using `-d`, select the crash buffer with `-b crash`, filter by process with `--pid` and `pidof -s`, and strip `Log.d` in release with R8 `-assumenosideeffects`. Use for crash triage, smoke-test evidence, and MonoUI `SecurityException` or `FATAL EXCEPTION` checks; Do NOT use for screenshots, input injection, or installing APKs."
---

# Extracting Logs With logcat (skydoves upstream, adapted)

Snapshot and stream device logs safely for MonoUI QA. Provenance and license are
recorded in `../EXTERNAL_SOURCES.md`; full flag tables are in
`references/logcat-recipes.md`.

## Prerequisites

```bash
adb get-state      # must print: device
```

`-v json` requires Android 11+ (API 30+). MonoUI's `minSdk = 31` satisfies it.
`adb shell pidof -s com.monoui.app` requires API 24+ (toybox); API 31+ is fine.

## Three fundamental operations

| Command | Behavior |
|---|---|
| `adb logcat` | Stream until interrupted |
| `adb logcat -d` | Dump current buffers and exit (CI snapshot) |
| `adb logcat -c` | Clear selected buffers before reproducing a bug |

Capture-on-failure pattern:

```bash
adb logcat -c
./scripts/verify_device.sh
adb logcat -d -v threadtime > /tmp/monoui-main.txt
adb logcat -d -b crash -v threadtime > /tmp/monoui-crash.txt
```

## Buffer selection

`-b` chooses a ring buffer: `main`, `system`, `crash`, `events`, `radio`, `kernel`,
`all`, or `default` (main + system + crash). Use:

```bash
adb logcat -d -b crash -v threadtime        # unhandled exceptions / tombstones
adb logcat -d -b events -v descriptive      # am_*/wm_*/input_focus events
adb logcat -d -b main -b system -b crash    # explicit bundle
adb logcat -d -b all -v color
```

## Filter at the logcat level

Do not pipe a full device stream into host `grep`. Use tag:priority specs; `*:S`
silences everything and preceding specs re-enable tags. Quote specs in scripts so
the shell does not expand `*`:

```bash
adb logcat -d "ActivityManager:I MonoUI:D *:S"
adb logcat -d "*:E"
adb logcat -d "*:W"
```

Priority ladder: `V` verbose, `D` debug, `I` info, `W` warning, `E` error,
`F` fatal, `S` silent. Format flags: `-v threadtime` (default), `brief`, `raw`,
`long`, `time`, `thread`, `json`, plus modifiers `year`, `UTC`, `usec`, `color`,
`descriptive`, `epoch`, `monotonic`, `printable`, `uid`, `zone`.

## Time and PID filters

```bash
adb logcat -d -t 200                                    # last 200 lines, then exit
adb logcat -d -T '12-29 10:00:00.000'                   # since timestamp
adb logcat -d --pid="$(adb shell pidof -s com.monoui.app)"
```

`-T COUNT` keeps streaming after the initial lines; `-t COUNT` exits. Strip CR
from device output when assigning in scripts: `PID="$(adb shell pidof -s com.monoui.app | tr -d '\r')"`.
If the process may restart, re-resolve PID in a loop or capture by buffer.

## Rotation and sizing

```bash
adb logcat -g                             # show buffer sizes/usages
adb logcat -G 16M                         # grow selected buffer until reboot
adb logcat -b crash -f /tmp/monoui.log -r 1024 -n 8
```

Host-side `adb logcat -f PATH` writes on the host; device-side
`adb shell logcat -f /data/local/tmp/app.log` writes on the device. Always wrap
long-running streams with a wall-clock timeout in scripts.

## R8 rule for release builds

MonoUI ships no `android.util.Log` debug spam in release. If future code adds
`Log.v/d/i`, add to `app/proguard-rules.pro` (not in this skill's scope):

```proguard
-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
    public static *** i(...);
    public static boolean isLoggable(java.lang.String, int);
}
```

Keep `w`, `e`, `wtf`. Never strip `kotlin.jvm.internal.Intrinsics`; MonoUI is pure
Java anyway and must not add Kotlin.

## MonoUI crash and permission checks

```bash
adb logcat -c
adb shell am force-stop com.monoui.app
adb shell am start -W -n com.monoui.app/.MainActivity
adb logcat -d -b crash -v threadtime | grep -E 'FATAL EXCEPTION|AndroidRuntime' || true
adb logcat -d -v threadtime | grep -E 'SecurityException|Permission Denial' || true
```

These patterns mirror `scripts/verify_device.sh`. `adb shell am force-stop` keeps
local `monoui_prefs` state (favorites, icon style, wallpaper/live seed
preferences); `pm clear` would wipe it (see `installing-and-managing-apps`).
MonoUI v2.0.0 has no runtime permission grant step; only install-time
`SET_WALLPAPER` is expected.

## Mandatory rules

- MUST pass filters as logcat arguments, not `adb logcat | grep`.
- MUST quote `*:S` filter strings in bash/zsh.
- MUST use `-t COUNT` for tail-and-exit; `-T COUNT` streams forever.
- MUST clear `-c` before a scenario when attaching the dump as evidence.
- MUST distinguish host-side `-f` from device-side `adb shell logcat -f`.
- MUST keep `w`/`e`/`wtf` logs and never strip Kotlin intrinsics.
- MUST bound long captures with `timeout` and extract `crash` buffer on failures.

## References

- `references/logcat-recipes.md`: full buffer/format/rotation tables and CI patterns.
- `.agents/skills/injecting-input-and-state/SKILL.md`: reproduce crashes via UI events.
- `.agents/skills/installing-and-managing-apps/SKILL.md`: reset/install before logging.
