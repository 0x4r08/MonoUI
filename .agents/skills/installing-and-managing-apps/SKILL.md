---
name: installing-and-managing-apps
description: "Use this skill to install, inspect, reset, and manage Android apps via `adb install` and `pm`: `-r`, `-d`, `-t`, `-g`, `adb install-multiple`, `pm clear`, `pm grant`, `pm revoke`, and `pm list packages`. Use for MonoUI release APK installs, `WRITE_SECURE_SETTINGS` grants or revocations, and hermetic app-data resets; Do NOT use for UI input or gesture automation, logcat capture, or editing app code."
---

# Installing and Managing Apps (skydoves upstream, adapted)

Host-side APK install and on-device PackageManager workflows for MonoUI QA.
Provenance and license are in `../EXTERNAL_SOURCES.md`; detailed tables are in
`references/adb-package-management.md`.

## Prerequisites

```bash
adb get-state   # must print: device
```

The APK must be signed. MonoUI release builds are signed with the debug keystore
by `app/build.gradle.kts`, so reinstall with `-r` after `./gradlew assembleRelease`.

## 1. Install MonoUI

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
adb install -r -d /tmp/monoui-older.apk          # allow version downgrade
adb install -r -t -g app-debug.apk               # test APK + all manifest permissions
adb install-multiple -r base.apk split_arm64.apk # split APK set
```

Always pass `-r` in repeatable CI runs; without it `INSTALL_FAILED_ALREADY_EXISTS`.
`-g` grants runtime permissions, but MonoUI's `WRITE_SECURE_SETTINGS` is a
protected permission granted only via Shizuku or `pm grant`.

## 2. Grant or revoke MonoUI's protected permission

```bash
adb shell pm grant com.monoui.app android.permission.WRITE_SECURE_SETTINGS
adb shell pm revoke com.monoui.app android.permission.WRITE_SECURE_SETTINGS
adb shell dumpsys package com.monoui.app | grep -A2 WRITE_SECURE_SETTINGS
```

This matches the ADB fallback in `OnboardingView.ADB_COMMAND` and
`scripts/verify_device.sh`. During normal use prefer the on-device Shizuku flow.

## 3. Reset state correctly

| Command | Process killed | App data/prefs |
|---|---|---|
| `adb shell am force-stop com.monoui.app` | Yes | Preserved |
| `adb shell pm clear com.monoui.app` | Yes | Wiped |
| `adb shell cmd activity stop-app com.monoui.app` | Yes | Preserved |

`pm clear` wipes MonoUI's `monoui_prefs` SharedPreferences, including the immutable
first-run backup and last-applied preset. Use it only for deliberate clean-room
tests; prefer `am force-stop` when you want a cold launch with state intact.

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

## 8. Deterministic MonoUI QA sequence

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell am force-stop com.monoui.app
adb shell am start -W -n com.monoui.app/.MainActivity
adb logcat -c                                        # clear before next step
adb shell pm grant com.monoui.app android.permission.WRITE_SECURE_SETTINGS
adb shell am start -S -W -n com.monoui.app/.MainActivity
```

`scripts/verify_device.sh` is device-agnostic and automates the full QA flow:
it prints the device manufacturer/model/API and asserts API >= 31, backs up the
current `theme_customization_overlay_packages` value into
`/tmp/monoui-qa/backup_theme.txt`, verifies install-time `SET_WALLPAPER` and
forbidden-permission absence, revokes and verifies `WRITE_SECURE_SETTINGS`
absence before the permission-less cold launch, grants and verifies the
permission for the relaunch, runs fail-closed logcat crash/ANR/SecurityException
checks, exercises Pure Monochrome and procedural B&W wallpaper apply through the
live UI (asserting API-tier theme keys, `dumpsys wallpaper` state change, and
theme preservation), restores the original theme backup with remote-shell-safe
quoting plus read-back verification, and prints the on-device checklist. Its
`--self-test` mode runs offline large-dump and tier-assertion fixtures without a
device.

## Mandatory rules

- MUST pass `-r` on reinstall; MUST use `install-multiple` for split APKs.
- MUST use `pm clear` only when a full data wipe is intended.
- MUST preserve MonoUI's first-run backup by preferring `am force-stop` for cold launches.
- MUST verify the grant with `dumpsys package` or the app's onboarding state.

## References

- `references/adb-package-management.md`: complete flag and error tables.
- `.agents/skills/injecting-input-and-state/SKILL.md`: post-install UI automation.
- `.agents/skills/extracting-logs-with-logcat/SKILL.md`: crash log capture.
