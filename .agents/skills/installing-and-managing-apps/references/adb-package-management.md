# ADB Package Management Reference

Adapted from skydoves `android-testing-skills` `adb/apps/installing-and-managing-apps`
(see `../../EXTERNAL_SOURCES.md` for commit SHA and license). MonoUI package:
`com.monoui.app`.

## `adb install` flags

| Flag | Meaning |
|---|---|
| `-r` | Reinstall keeping data; required for existing package |
| `-d` | Allow versionCode downgrade (debuggable packages on stock) |
| `-t` | Allow test-only APKs |
| `-g` | Grant all manifest runtime permissions |
| `-l` | Forward-lock legacy DRM |
| `-s` | Install on external/SD storage |
| `--user ID` | Install for user profile; `current` is foreground |
| `--install-location 0/1/2` | Default / internal / external |
| `-f` | Internal system memory |
| `-i PKG` | Tag with installer package name |
| `--fastdeploy` | Patch-only incremental deploy |
| `--incremental` | Streamed install needing `.idsig` sidecar |
| `--no-incremental` | Disable streamed install |

Recipes:

```bash
adb install -r app-debug.apk
adb install -r -d app-debug.apk
adb install -r -t -g app-androidTest.apk
adb install -r -d --user current app-debug.apk
adb install-multiple -r -t -g base-master.apk base-arm64_v8a.apk base-xxhdpi.apk
```

MonoUI v2.0.0 release APK installs with `adb install -r
app/build/outputs/apk/release/app-release.apk`. The Play artifact is the AAB
from `./gradlew bundleRelease`; upload it to Play or test via a bundle-aware
tool, while direct device QA installs the APK. `-g` declares no extra effect on
MonoUI because it has no manifest runtime permissions.

## `pm list packages` flags

| Flag | Meaning |
|---|---|
| `-f` | Show associated APK path |
| `-d` | Disabled packages |
| `-e` | Enabled packages |
| `-s` | System packages |
| `-3` | Third-party packages |
| `-i` | Installer package |
| `-u` | Include uninstalled |
| `--user ID` | User-space filter |

## Permissions

MonoUI v2.0.0 is Play-safe: the manifest requests only install-time
`android.permission.SET_WALLPAPER` and no runtime permissions, Shizuku bridge,
or privileged settings permission. Verify with:

```bash
adb shell dumpsys package com.monoui.app | grep -A4 "requested permissions"
adb shell dumpsys package com.monoui.app | grep -A2 SET_WALLPAPER
```

For generic apps that declare runtime permissions, host-side grant/revoke uses:

```bash
adb shell pm grant PKG PERMISSION
adb shell pm revoke PKG PERMISSION
adb shell pm reset-permissions
```

Do not use `pm grant`/`pm revoke` as a MonoUI QA workaround. MonoUI has no
runtime permission grant requirement; only the install-time `SET_WALLPAPER`
permission is expected.

## Reset semantics

| Command | Kills process | Clears data/cache | Notes |
|---|---|---|---|
| `am force-stop PKG` | Yes | No | Keeps `monoui_prefs` state |
| `pm clear PKG` | Yes | Yes | Wipes `monoui_prefs`; clean-room only |
| `cmd activity stop-app PKG` | Yes | No | Modern API 28+ |

`monoui_prefs` stores favorites, icon style, wallpaper filter/style/target/mode,
live color seed, and photo URI state. It contains no theme backup and no
privileged permission state.

## Disable, enable, uninstall

```bash
adb shell pm disable-user --user 0 com.monoui.app
adb shell pm enable com.monoui.app
adb shell pm enable com.monoui.app/.MainActivity
adb uninstall com.monoui.app
adb shell pm uninstall -k com.monoui.app
adb shell pm uninstall --user 0 com.monoui.app
adb shell pm uninstall --versionCode 4 com.monoui.app
```

## Install errors

| Error | Cause | Fix |
|---|---|---|
| `INSTALL_FAILED_ALREADY_EXISTS` | Package already installed | Add `-r` |
| `INSTALL_FAILED_VERSION_DOWNGRADE` | Lower versionCode | Add `-d` |
| `INSTALL_FAILED_USER_RESTRICTED` | Profile blocks install | `--user 0/current`; allow USB installs |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Signing key changed | Uninstall first or match signing key |
| `INSTALL_FAILED_TEST_ONLY` | testOnly manifest without `-t` | Add `-t` |
| `INSTALL_FAILED_INVALID_APK` | Single split of split set | `adb install-multiple` |
| `INSTALL_FAILED_INSUFFICIENT_STORAGE` | No space | `adb shell df /data` and clean |

## Baseline profile (debug/root emulator only)

```bash
adb shell cmd package dump-profiles com.monoui.app
adb pull /data/misc/profman/com.monoui.app.prof.txt /tmp/monoui-qa/profile.txt
```

On non-root user builds use Macrobenchmark instead; MonoUI does not currently
bundle a Baseline Profile.

## Quoting

With Platform Tools 23+, `adb shell` arguments follow `ssh(1)` quoting rules:
double-quote once for the host shell and once for the device shell. Example:
`adb shell setprop key "'two words'"`.
