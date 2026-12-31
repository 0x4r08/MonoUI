# Logcat Recipes and Tables

Adapted from skydoves `android-testing-skills` `adb/observability/extracting-logs-with-logcat`
(see `../../EXTERNAL_SOURCES.md` for commit SHA and license).

## Buffers

| Buffer | Contents |
|---|---|
| `main` | App-side logs (default) |
| `system` | Framework / `system_server` |
| `crash` | Tombstones + unhandled exception output |
| `events` | Structured binary events decoded with `-v descriptive` |
| `radio` | Radio / telephony |
| `kernel` | Kernel ring |
| `all` | Every buffer |
| `default` | Implicit main + system + crash |

## Format flags

| Format | Output |
|---|---|
| `brief` | Priority, tag, PID |
| `long` | All metadata with blank lines |
| `process` | PID only |
| `raw` | Message only |
| `tag` | Priority and tag only |
| `thread` | Priority, PID, TID |
| `threadtime` | Default: date, time, priority, tag, PID, TID |
| `time` | Date, time, priority, tag, PID |
| `json` | One JSON object per line (device API 30+) |

Modifiers: `color`, `descriptive`, `epoch`, `monotonic`, `printable`, `uid`,
`usec`, `UTC`, `year`, `zone`. Stack with repeated `-v` flags, e.g.
`-v threadtime -v year -v UTC`.

## Priority ladder

| Letter | Level |
|---|---|
| `V` | Verbose |
| `D` | Debug |
| `I` | Info |
| `W` | Warning |
| `E` | Error |
| `F` | Fatal |
| `S` | Silent |

Canonical filter: `adb logcat "ActivityManager:I MonoUI:D *:S"`. Environment
variable `ANDROID_LOG_TAGS` applies a host-side default filter.

## Tail and time filters

| Flag | Behavior |
|---|---|
| `-d` | Dump and exit |
| `-c` | Clear buffer(s) |
| `-t COUNT` | Print last COUNT entries and exit |
| `-T COUNT` | Print last COUNT entries then keep streaming |
| `-T 'MM-DD HH:MM:SS.mmm'` | Entries on/after timestamp |
| `--pid PID` | Only that process; use `pidof -s PKG` |

`pidof -s` returns one PID. Without `-s`, multiple PIDs are space-separated and
`--pid` will not accept the list. Re-resolve PID on restart:

```bash
while true; do
  PID="$(adb shell pidof -s com.monoui.app 2>/dev/null | tr -d '\r')"
  if [ -n "$PID" ]; then
    adb logcat --pid="$PID" -v threadtime
  fi
  sleep 1
done
```

## Rotation and buffer sizing

| Flag | Meaning |
|---|---|
| `-f PATH` | Write to file instead of stdout |
| `-r KBYTES` | Rotate every KBYTES (requires `-f`) |
| `-n COUNT` | Keep COUNT rotated files |
| `-G SIZE` | Resize selected ring, e.g. `16M` |
| `-g` | Print buffer sizes and exit |

Host vs device path:

```bash
adb logcat -b main -f /tmp/monoui-app.log -r 1024 -n 8
adb shell logcat -b main -f /data/local/tmp/monoui-app.log -r 1024 -n 8
```

## Structured capture

```bash
adb logcat -v json -v UTC -v year -d -b all > /tmp/monoui-run.jsonl
jq -c 'select(.priority == "ERROR")' /tmp/monoui-run.jsonl
```

## Capture-on-failure script

```bash
adb logcat -c
./gradlew testDebugUnitTest
RC=$?
if [ "$RC" -ne 0 ]; then
  mkdir -p /tmp/monoui-qa
  adb logcat -d -v threadtime > /tmp/monoui-qa/logcat.txt
  adb logcat -d -b crash -v threadtime > /tmp/monoui-qa/crash.txt
  adb logcat -d -b events -v descriptive > /tmp/monoui-qa/events.txt
fi
exit "$RC"
```

## R8 stripping

```proguard
-assumenosideeffects class android.util.Log {
    public static *** v(...);
    public static *** d(...);
    public static *** i(...);
    public static boolean isLoggable(java.lang.String, int);
}
```

Keep warning/error/fatal logging. Do not strip `kotlin.jvm.internal.Intrinsics`.

## MonoUI-specific log expectations

- `scripts/verify_device.sh` asserts zero `FATAL EXCEPTION` / `AndroidRuntime`
  crashes and zero `ANR in com.monoui.app` on permission-less cold launches of
  `MainActivity` and `MonoHomeActivity`.
- Play-safe v2.0.0 has no runtime permission grants or Shizuku step; verify
  only install-time `SET_WALLPAPER` via `dumpsys package` and expect no
  `SecurityException` / `Permission Denial` from MonoUI.
- There are no Quick Settings tiles or background services in v2.0.0; use
  `adb logcat -b events -v descriptive` for `wm_*` / `am_*` state changes and
  `dumpsys wallpaper` to confirm static live wallpaper rendering.
