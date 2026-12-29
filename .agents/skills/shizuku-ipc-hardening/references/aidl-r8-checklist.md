# Shizuku AIDL, R8, and Manifest Checklist

Ground truth is the live MonoUI v1.2.0 tree. Read this before changing AIDL, `ShizukuGrantService`, `ShizukuGranter`, `CommandRunner`, `IconCommandParser`, `IconThemeEngine`, `app/proguard-rules.pro`, or `app/src/main/AndroidManifest.xml`.

## Live AIDL (exact current file)

`app/src/main/aidl/com/monoui/app/grant/IPrivilegeService.aidl`:

```aidl
package com.monoui.app.grant;

interface IPrivilegeService {
    // Reserved Shizuku UserService destroy transaction.
    void destroy() = 16777114;

    boolean grantSecureSettings() = 1;

    String setThemedIcons(String launcherPkg, boolean enable) = 2;
}
```

- Transaction `16777114` is Shizuku's reserved destroy transaction; keep it byte-for-byte.
- Existing transactions `1` (`grantSecureSettings`) and `2` (`setThemedIcons`) stay fixed; bind a new transaction number instead of reusing an existing one when adding methods later.
- Keep the AIDL interface minimal; no Binder transaction accepts shell command strings.

## Live `app/proguard-rules.pro` (exact current state)

```proguard
# MonoUI R8 keep rules.
# The manifest declares these components, and Android invokes their entry points
# by reflection/framework callbacks. Keep them and their lifecycle methods intact.

# MainActivity: launcher entry point and lifecycle callbacks.
-keep class com.monoui.app.MainActivity { *; }
-keepclassmembers class com.monoui.app.MainActivity {
    protected void onCreate(android.os.Bundle);
    protected void onStart();
    protected void onResume();
    protected void onPause();
    protected void onStop();
    protected void onDestroy();
    protected void onSaveInstanceState(android.os.Bundle);
    protected void onRestoreInstanceState(android.os.Bundle);
    protected void onNewIntent(android.content.Intent);
    public void onConfigurationChanged(android.content.res.Configuration);
}

# Quick Settings tiles: TileService framework callbacks.
-keep class com.monoui.app.tiles.MonoThemeTileService { *; }
-keep class com.monoui.app.tiles.GrayscaleTileService { *; }
-keepclassmembers class com.monoui.app.tiles.MonoThemeTileService {
    public void onStartListening();
    public void onClick();
    public void onTileAdded();
    public void onTileRemoved();
}
-keepclassmembers class com.monoui.app.tiles.GrayscaleTileService {
    public void onStartListening();
    public void onClick();
    public void onTileAdded();
    public void onTileRemoved();
}

# Shizuku on-device grant flow: the client library uses reflection/binder helpers,
# and Shizuku instantiates ShizukuGrantService by class name in a separate process.
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-keep class com.monoui.app.grant.** { *; }

# AIDL interface and generated Binder classes used across the UserService boundary.
-keep class com.monoui.app.grant.IPrivilegeService { *; }
-keep class com.monoui.app.grant.IPrivilegeService$Stub { *; }
-keep class com.monoui.app.grant.IPrivilegeService$Stub$Proxy { *; }
-keep class com.monoui.app.grant.IPrivilegeService$Default { *; }

# Shizuku instantiates the UserService by class name; keep both constructors and methods.
-keep class com.monoui.app.grant.ShizukuGrantService {
    public <init>();
    public <init>(android.content.Context);
}
-keepclassmembers class com.monoui.app.grant.ShizukuGrantService {
    public boolean grantSecureSettings();
    public java.lang.String setThemedIcons(java.lang.String, boolean);
    public void destroy();
}
```

- The explicit AIDL, stub/proxy/default, constructor, `grantSecureSettings`, `setThemedIcons`, and `destroy` keeps are live alongside the broad `-keep class com.monoui.app.grant.** { *; }` rule. ProGuard `<init>` tokens are intentional. Keep the existing `rikka.shizuku.**` and `moe.shizuku.**` rules too.
- Release build facts: `app/build.gradle.kts` sets `isMinifyEnabled = true`, `isShrinkResources = true`, and `aidl = true`; keep those enabled.
- After R8 changes, build `assembleRelease`, install, and verify the Shizuku grant binds and returns (and `setThemedIcons` is present in the dex keep surface); never rely on debug builds alone because debug is not minified.
- If another AIDL method is added later, allocate a new transaction id, add explicit keep members, preserve the no-shell-string boundary, add hostile tests, and update this live checklist.

## Manifest and provider checklist

Live `app/src/main/AndroidManifest.xml` baseline:

- Permissions: `android.permission.WRITE_SECURE_SETTINGS` with `tools:ignore="ProtectedPermissions"` plus install-time `android.permission.SET_WALLPAPER`. Keep zero INTERNET and zero storage/media permissions.
- Package and intent queries declare `moe.shizuku.privileged.api`, MAIN/HOME, SET_WALLPAPER, PICK_IMAGES, and the OEM wallpaper/personalization packages queried by `OemProfile`/`IconThemeEngine`. Add another package only when production code actually queries or resolves it; never add `QUERY_ALL_PACKAGES`.
- Application has `android:allowBackup="false"` with `tools:ignore="DataExtractionRules"`; keep it false (no backup extraction rules needed).
- No `INTERNET`, `READ_MEDIA_IMAGES`, `READ_EXTERNAL_STORAGE`, or `WRITE_EXTERNAL_STORAGE`; `scripts/audit_shizuku_ipc.sh` enforces this.
- `MainActivity` exported true with MAIN/LAUNCHER; `MonoThemeTileService` and `GrayscaleTileService` exported true with `android.permission.BIND_QUICK_SETTINGS_TILE` and `QS_TILE` intent filter; provider `rikka.shizuku.ShizukuProvider` has authorities `${applicationId}.shizuku`, `android:enabled="true"`, `android:exported="true"`, `android:multiprocess="false"`, and `android:permission="android.permission.INTERACT_ACROSS_USERS_FULL"`.
- No manifest component declares `ShizukuGrantService`; it is a UserService bound by Shizuku, not an exported app component.
- Do not weaken exported/permission attributes while editing.

## Process and IPC hardening checklist

- Forbidden patterns in production Java: `Runtime.getRuntime().exec(`, `"sh", "-c"`, `/system/bin/sh`, and `new ProcessBuilder("sh"`. The audit script fails on all four.
- Live process runner: `app/src/main/java/com/monoui/app/core/CommandRunner.java` uses `ProcessBuilder(String[])` only, 5000ms process timeout, `destroyForcibly()` on timeout, 4096-char bounded combined capture that drains the stream, joins the reader with a fixed bounded 500ms normal-exit cleanup budget independent of the command deadline before closing on normal exit, and closes streams to unblock the reader on timeout. `CommandRunnerTest` covers trailing exit-0 output capture, expired-deadline drain behavior, output bounds, timeout child-kill proof (PID sentinel), and invalid arguments.
- Allowed grant argv only: `/system/bin/pm`, `grant`, `--user`, `0`, `com.monoui.app`, `android.permission.WRITE_SECURE_SETTINGS` via `ProcessBuilder(String[])`; allowed themed-icon argv only from `IconCommandParser.buildContentUpdateArgs("content", "update", "--uri", "content://SAFE_PKG.grid_control/icon_themed", "--bind", "boolean_value:b:enabled")`.
- Dynamic package names must match `^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$` and have length at most 128; `IconCommandParser.sanitizeLauncherPackage` rejects injection, traversal, Unicode, and malformed payloads before argv construction.
- Exit-code-0 trap: `IconCommandParser.parseCommandOutput` treats `Error while accessing provider`, `SecurityException`, `Permission Denial`, `exception`, `Could not find provider`, `failed`, and `Unknown URL` markers as `OEM_LAUNCHER_BLOCKED` even when exit code is 0; generic non-zero exit is `ERROR`; clean exit 0 is `APPLIED`. This applies to `pm grant` and `content update`; `ShizukuGrantService` routes both through the parser.
- UserService unbind: `ShizukuGranter` and `IconThemeEngine` call `Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)` in `finally`; reset binding/in-flight; catch `RemoteException` around `service.destroy()` and `Throwable` around binder calls.
- `destroy()` transaction: call after grant/setThemedIcons completes (try/catch `RemoteException`/`Throwable`), matching live `ShizukuGranter.onServiceConnected` and `IconThemeEngine.toggleInternal`.

## Android 16/17 Shizuku compatibility and ADB fallback

- Android 16 (API 36) and Android 17 (API 37) can stop, uninstall, or break older Shizuku builds. MonoUI must never crash: keep `ShizukuGranter` listener registration and binder calls wrapped with `Throwable`; `isShizukuRunning()` uses `Shizuku.pingBinder()` and rejects `Shizuku.isPreV11()`; `grantViaUserService()` rejects `Shizuku.getVersion()` below 10.
- Onboarding behavior to preserve: `OnboardingView.updateShizukuState(installed, running, authorized)` shows not-installed, not-running, running, and ready states, and shows the `OemProfile.getShizukuSetupTip(...)` tip on Xiaomi/OPLUS; `MainActivity.openShizuku()` follows the live fallback chain: `getLaunchIntentForPackage("moe.shizuku.privileged.api")`, then `market://details?id=moe.shizuku.privileged.api`, then `https://shizuku.rikka.app/download/`, then a toast pointing to `shizuku.rikka.app/download`.
- ADB fallback stays visible in the collapsible Advanced panel: `OnboardingView.ADB_COMMAND` is `"adb shell pm grant com.monoui.app android.permission.WRITE_SECURE_SETTINGS"`; repo-root `scripts/verify_device.sh` uses the same `adb shell pm grant`, revokes and verifies absence of `WRITE_SECURE_SETTINGS` for the permission-less cold launch, verifies the grant afterward, checks crashes/SecurityException/ANR with fail-closed logcat, verifies `SET_WALLPAPER` and forbidden-permission absence, checks tier theme keys/wallpaper state change/theme preservation, and restores the original theme backup with read-back verification. `scripts/verify_device.sh --self-test` runs offline fixture checks.
- If Shizuku fails on API 36/37: update Shizuku, restart Wireless debugging and Shizuku, verify `ShizukuGranter.isShizukuRunning()` and `hasShizukuPermission()`, and fall back to the PC ADB command. Do not hide or remove the Advanced panel. `IconThemeEngine` returns `SHIZUKU_UNAVAILABLE` and the UI offers Open Icon Style.
- See the android-monet-oem-compat skill's OEM quirks reference for HyperOS, ColorOS, and One UI permission toggles that block both Shizuku and ADB grants.
