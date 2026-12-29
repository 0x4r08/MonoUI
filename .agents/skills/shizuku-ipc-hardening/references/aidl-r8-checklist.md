# Shizuku AIDL, R8, and Manifest Checklist

Ground truth is the live MonoUI v1.1.0 tree. Read this before changing AIDL, `ShizukuGrantService`, `ShizukuGranter`, `app/proguard-rules.pro`, or `app/src/main/AndroidManifest.xml`.

## Live AIDL (exact current file)

`app/src/main/aidl/com/monoui/app/grant/IPrivilegeService.aidl`:

```aidl
package com.monoui.app.grant;

interface IPrivilegeService {
    // Reserved Shizuku UserService destroy transaction.
    void destroy() = 16777114;

    boolean grantSecureSettings() = 1;
}
```

- Transaction `16777114` is Shizuku's reserved destroy transaction; keep it byte-for-byte.
- Bind a new transaction number instead of reusing `1` when adding methods (planned v1.2.0 `setThemedIcons` or other UserService expansion).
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
```

## Required explicit AIDL and UserService keeps

The broad `-keep class com.monoui.app.grant.** { *; }` currently covers the grant package, but keep explicit rules when adding AIDL methods, generated classes, or a planned v1.2.0 expanded UserService. ProGuard `<init>` tokens are intentional. Keep the existing `rikka.shizuku.**` and `moe.shizuku.**` rules too.

```proguard
# AIDL interface and generated Binder classes (reflection/asInterface in release).
-keep class com.monoui.app.grant.IPrivilegeService { *; }
-keep class com.monoui.app.grant.IPrivilegeService$Stub { *; }
-keep class com.monoui.app.grant.IPrivilegeService$Stub$Proxy { *; }
-keep class com.monoui.app.grant.IPrivilegeService$Default { *; }

# Shizuku instantiates the UserService by class name; support both constructors.
-keep class com.monoui.app.grant.ShizukuGrantService {
    public <init>();
    public <init>(android.content.Context);
}
-keepclassmembers class com.monoui.app.grant.ShizukuGrantService {
    public boolean grantSecureSettings();
    public void destroy();
}

# Keep the client class referenced by reflection/Shizuku callbacks.
-keep class com.monoui.app.grant.ShizukuGranter { *; }
```

- Release build facts: `app/build.gradle.kts` sets `isMinifyEnabled = true`, `isShrinkResources = true`, and `aidl = true`; keep those enabled.
- After R8 changes, build `assembleRelease`, install, and verify the Shizuku grant still binds and returns; never rely on debug builds alone because debug is not minified.
- If planned v1.2.0 adds `setThemedIcons` or another AIDL method, add explicit keep members for the new method names and add tests; label those APIs planned v1.2.0 and absent from live v1.1.0 until implemented.

## Manifest and provider checklist

Live `app/src/main/AndroidManifest.xml` baseline:

- Single protected permission: `android.permission.WRITE_SECURE_SETTINGS` with `tools:ignore="ProtectedPermissions"`.
- Package queries element declares only `moe.shizuku.privileged.api` for the on-device Shizuku install/grant flow. Add another package only when production code actually queries or resolves it; never add `QUERY_ALL_PACKAGES`.
- Application has `android:allowBackup="false"` with `tools:ignore="DataExtractionRules"`; keep it false (no backup extraction rules needed).
- No `INTERNET`, `READ_MEDIA_IMAGES`, `READ_EXTERNAL_STORAGE`, or `WRITE_EXTERNAL_STORAGE`; `scripts/audit_shizuku_ipc.sh` enforces this.
- `MainActivity` exported true with MAIN/LAUNCHER; `MonoThemeTileService` and `GrayscaleTileService` exported true with `android.permission.BIND_QUICK_SETTINGS_TILE` and `QS_TILE` intent filter; provider `rikka.shizuku.ShizukuProvider` has authorities `${applicationId}.shizuku`, `android:enabled="true"`, `android:exported="true"`, `android:multiprocess="false"`, and `android:permission="android.permission.INTERACT_ACROSS_USERS_FULL"`.
- No manifest component declares `ShizukuGrantService`; it is a UserService bound by Shizuku, not an exported app component.
- Do not weaken exported/permission attributes while editing.

## Process and IPC hardening checklist

- Forbidden patterns in production Java: `Runtime.getRuntime().exec(`, `"sh", "-c"`, `/system/bin/sh`, and `new ProcessBuilder("sh"`. The audit script fails on all four.
- Allowed grant argv only: `/system/bin/pm`, `grant`, `--user`, `0`, `com.monoui.app`, `android.permission.WRITE_SECURE_SETTINGS` via `ProcessBuilder(String[])`.
- Dynamic package names must match `^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$` and have length at most 128; reject before building argv.
- Timeout: at most 5 seconds overall; call `destroyForcibly()` on timeout and return false. The live service's current 10-second `waitFor` plus `destroy()` is a known gap to fix on edit.
- Bounded capture: at most 4096 chars combined stdout and stderr; redirect error stream or read both, truncate/drain safely, close streams, never unbounded `readLine`.
- Exit-code-0 trap: treat output containing `SecurityException`, `Permission Denial`, `Error while accessing provider`, or `Could not find provider` as failure even when `exitValue()` is 0. This applies to `pm grant` and any `content update` command used by planned v1.2.0 features.
- UserService unbind: `Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)` belongs in `finally`; reset `binding`; catch `RemoteException` around `service.destroy()` and `Throwable` around binder calls.
- `destroy()` transaction: call after grant completes (try/catch `RemoteException`), matching live `ShizukuGranter.onServiceConnected`.

## Android 16/17 Shizuku compatibility and ADB fallback

- Android 16 (API 36) and Android 17 (API 37) can stop, uninstall, or break older Shizuku builds. MonoUI must never crash: keep `ShizukuGranter` listener registration and binder calls wrapped with `Throwable`; `isShizukuRunning()` uses `Shizuku.pingBinder()` and rejects `Shizuku.isPreV11()`; `grantViaUserService()` rejects `Shizuku.getVersion()` below 10.
- Onboarding behavior to preserve: `OnboardingView.updateShizukuState(installed, running, authorized)` shows not-installed, not-running, running, and ready states; `MainActivity.openShizuku()` follows the live fallback chain: `getLaunchIntentForPackage("moe.shizuku.privileged.api")`, then `market://details?id=moe.shizuku.privileged.api`, then `https://shizuku.rikka.app/download/`, then a toast pointing to `shizuku.rikka.app/download`.
- ADB fallback stays visible in the collapsible Advanced panel: `OnboardingView.ADB_COMMAND` is `"adb shell pm grant com.monoui.app android.permission.WRITE_SECURE_SETTINGS"`; repo-root `scripts/verify_device.sh` runs the same `adb shell pm grant` and checks cold launch plus relaunch with zero `SecurityException` and zero crashes.
- If Shizuku fails on API 36/37: update Shizuku, restart Wireless debugging and Shizuku, verify `ShizukuGranter.isShizukuRunning()` and `hasShizukuPermission()`, and fall back to the PC ADB command. Do not hide or remove the Advanced panel.
- See the android-monet-oem-compat skill's OEM quirks reference for HyperOS, ColorOS, and One UI permission toggles that block both Shizuku and ADB grants.
