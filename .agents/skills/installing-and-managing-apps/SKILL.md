---
name: installing-and-managing-apps
description: "Use this skill to install, inspect, reset, and manage Android apps via `adb install` and `pm`: `-r`, `-d`, `-t`, `-g`, `adb install-multiple`, `pm clear`, `pm list packages`, `pm grant`/`pm revoke` for apps with runtime permissions, and package inspection. Use for Play-safe MonoUI v2.0.0 release APK/AAB installs, SET_WALLPAPER-only permission inspection, and hermetic monoui_prefs resets; Do NOT use for UI input or gesture automation, logcat capture, or editing app code."
---

# Installing and Managing Apps (skydoves upstream, adapted)

Host-side APK install and on-device PackageManager workflows for MonoUI QA.
Provenance and license are in `../EXTERNAL_SOURCES.md`; detailed tables are in
`references/adb-package-management.md`.

## Prerequisites

```bash
adb get-state   # must print: device
```

The APK must be signed. MonoUI release builds resolve external signing material
first and otherwise fall back to the debug keystore, so reinstall with `-r`
after `./gradlew assembleRelease`. For Play delivery build
`./gradlew bundleRelease`; upload the resulting AAB, while `adb install` uses
the release APK.

## 1. Install MonoUI

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
adb install -r -d /tmp/monoui-older.apk          # allow version downgrade
adb install -r -t -g app-debug.apk               # test APK + all manifest permissions
adb install-multiple -r base.apk split_arm64.apk # split APK set
```

Always pass `-r` in repeatable CI runs; without it `INSTALL_FAILED_ALREADY_EXISTS`.
`-g` grants runtime permissions for apps that declare them. MonoUI v2.0.0 is
Play-safe and declares only the install-time `SET_WALLPAPER` permission, so it
has no runtime permission dialog and needs no ADB permission grants.

## 2. Inspect MonoUI permissions (no grants)

```bash
adb shell dumpsys package com.monoui.app | grep -A4 "requested permissions"
adb shell dumpsys package com.monoui.app | grep -A2 SET_WALLPAPER
```

A healthy v2.0.0 install lists only `android.permission.SET_WALLPAPER`.
There is no Shizuku service, no privileged settings permission, and no ADB
permission grant step. For generic apps that do declare runtime permissions,
`adb shell pm grant PKG PERMISSION` and `adb shell pm revoke PKG PERMISSION` are
the standard host-side tools; for MonoUI v2.0.0 they are unnecessary and must
not be used as a QA workaround.

## 3. Reset state correctly

| Command | Process killed | App data/prefs |
|---|---|---|
| `adb shell am force-stop com.monoui.app` | Yes | Preserved |
| `adb shell pm clear com.monoui.app` | Yes | Wiped |
| `adb shell cmd activity stop-app com.monoui.app` | Yes | Preserved |

`pm clear` wipes MonoUI's `monoui_prefs` SharedPreferences, including slots,
folders, widget stacks, custom categories, hidden keys, PIN hash/lockout state,
icon pack/style/shape/scale settings, layout/blur/immersive/gesture settings,
wallpaper filter/style/target/mode, live color seed, and saved photo URI state.
Use it only for deliberate clean-room tests; prefer `am force-stop` when you
want a cold launch with state intact.

## 4. Inspect installed packages

```bash
adb shell pm list packages -3
adb shell pm list packages -f com.monoui.app
adb shell pm path com.monoui.app
adb shell dumpsys package com.monoui.app | head -200
```

`-3` third-party, `-s` system, `-d` disabled, `-e` enabled, `-u` include uninstalled,
`-i` installer, `-f` APK path, `--user ID` profile.

## 5. Enable, disable, uninstall

```bash
adb shell pm disable-user --user 0 com.monoui.app
adb shell pm enable com.monoui.app
adb uninstall com.monoui.app
adb shell pm uninstall -k com.monoui.app         # keep data/cache
adb shell pm uninstall --user 0 com.monoui.app
```

## 6. Diagnose common install errors

| Error | Fix |
|---|---|
| `INSTALL_FAILED_ALREADY_EXISTS` | Add `-r` |
| `INSTALL_FAILED_VERSION_DOWNGRADE` | Add `-d` (debuggable packages) |
| `INSTALL_FAILED_TEST_ONLY` | Add `-t` |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Uninstall old signature or match signing key |
| `INSTALL_FAILED_USER_RESTRICTED` | Install `--user 0` or allow USB installs |
| `INSTALL_FAILED_INVALID_APK` on split set | Use `adb install-multiple` |
| `INSTALL_FAILED_INSUFFICIENT_STORAGE` | Check `adb shell df /data` and clean |

## 7. Quoting rule

Platform Tools 23+ treats `adb shell` arguments like `ssh(1)`: quote twice when
passing spaces or metacharacters. Example: `adb shell setprop key "'two words'"`.

## 8. Deterministic MonoUI v2.0.0 QA sequence

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell am force-stop com.monoui.app
adb shell am start -W -n com.monoui.app/.MainActivity
adb logcat -c                                        # clear before next step
adb shell am force-stop com.monoui.app
adb shell am start -W -n com.monoui.app/.MonoHomeActivity
```

`scripts/verify_device.sh` is device-agnostic and Play-safe v2.0.0:
it prints the device manufacturer/model/API and asserts API >= 31, verifies
only install-time `SET_WALLPAPER` permission and forbidden-permission absence,
confirms there is no Shizuku and no ADB permission grants, cold launches
`MainActivity` and `MonoHomeActivity`, verifies the live wallpaper service is
resolvable, checks Left Rail Home, App Page tabs, live Search+Calculator,
predictive back, frameless icon corner pixels, Hidden Apps PIN
set/unlock/lockout-after-5-failures, and widget add-cancel-add-remove, runs
fail-closed logcat crash/ANR/SecurityException checks, and prints the on-device
checklist. Its `--self-test` mode runs offline permission-dump and v2
capability-tier API fixtures without a device.

## Mandatory rules

- MUST pass `-r` on reinstall; MUST use `install-multiple` for split APKs.
- MUST use `pm clear` only when a full data wipe of `monoui_prefs` is intended.
- MUST preserve local MonoUI state by preferring `am force-stop` for cold launches.
- MUST verify MonoUI permissions with `dumpsys package`; only install-time
  `SET_WALLPAPER` is expected, and no permission grants or Shizuku setup are allowed.
- MUST NOT expect runtime permission dialogs or claim privileged permission grants.

## References

- `references/adb-package-management.md`: complete flag and error tables.
- `.agents/skills/injecting-input-and-state/SKILL.md`: post-install UI automation.
- `.agents/skills/extracting-logs-with-logcat/SKILL.md`: crash log capture.
