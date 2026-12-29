# Play Store Zero-Privilege Policy Checklist

Use with `SKILL.md` and `scripts/audit_play_safety.sh` for MonoUI v1.3.0. The
audit is fail-closed: missing files, zero Java source files, unreadable XML,
missing `aapt2`, or empty permission output are violations, not skips.

## Permission allowlist

The only permitted manifest permission is `android.permission.SET_WALLPAPER`.
Any other `uses-permission`, `uses-permission-sdk-23`, or `uses-permission-sdk-m`
entry is a failure. In particular reject all of these families:

| Forbidden permission family | Examples |
| :--- | :--- |
| Network | `android.permission.INTERNET`, `ACCESS_NETWORK_STATE` |
| Privileged settings / Shizuku | `android.permission.WRITE_SECURE_SETTINGS`, `moe.shizuku.manager.permission.API_V23` |
| Package visibility bypass | `android.permission.QUERY_ALL_PACKAGES` |
| Accessibility / overlay abuse | `android.permission.BIND_ACCESSIBILITY_SERVICE` |
| Storage / media | `android.permission.READ_MEDIA_IMAGES`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE` |
| Package deletion | `android.permission.REQUEST_DELETE_PACKAGES` |
| Boot / background | `android.permission.RECEIVE_BOOT_COMPLETED`, any `FOREGROUND_SERVICE` family |

Manifest parsing rules:

- Root element must be `manifest`; any other XML root fails.
- Read only the exact `android` namespace `android:name` on permission elements.
  A `tools:name` attribute is ignored, never trusted.
- Require `android.permission.SET_WALLPAPER` to be present at least once.
- Require `application` to carry `android:allowBackup="false"` in the exact
  android namespace. `tools:allowBackup="false"` without the android attribute
  fails, and `android:allowBackup="true"` fails.

## Purity baseline

- Zero Shizuku or privileged-shell code anywhere under `app/src/main/`,
  including Java, XML, and comments. Scan every regular file; fail closed if
  zero `.java` files are found or if any `.aidl` file exists.
- Forbidden case-insensitive source tokens and patterns:
  `shizuku`, `IPrivilegeService`, `WRITE_SECURE_SETTINGS`, `ShizukuGrant`,
  `pm grant` (whitespace/newline tolerant), `content update` (tolerant),
  `Runtime.getRuntime().exec(` with optional whitespace/newlines,
  `Runtime.exec(`, `ProcessBuilder` and any shell execution, `sh -c`,
  and `/system/bin/sh`.
- `app/build.gradle.kts`:
  - zero `implementation`, `api`, `compileOnly`, `runtimeOnly`,
    `androidTestImplementation`, `debugImplementation`, `releaseImplementation`,
    `testRuntimeOnly`, `annotationProcessor`, `kapt`, `ksp`, or `classpath`
    configurations;
  - `aidl = false` or absent (any `aidl = true` or ambiguous `aidl` fails);
  - only `testImplementation("junit:junit:4.13.2")` and
    `testImplementation("org.json:json:20240303")`.
  - Comments and block comments are stripped before checking declarations.
- `app/proguard-rules.pro`: zero Shizuku, `IPrivilegeService`, `ShizukuGrant`,
  or `WRITE_SECURE_SETTINGS` rules. Live keeps belong to `MainActivity`,
  `MonoHomeActivity`, `MonoLiveWallpaperService`, and its `Engine` callbacks.

## Components, queries, and data safety

- Allowed components only: launcher `MainActivity`, HOME `MonoHomeActivity`,
  and `MonoLiveWallpaperService` guarded by `BIND_WALLPAPER`. No provider,
  tile service, AccessibilityService, broadcast receiver, or exported background
  service beyond the live wallpaper service contract.
- Manifest queries must match actual `PackageManager`/`LauncherApps` usage:
  MAIN/LAUNCHER, MAIN/HOME, SET_WALLPAPER, PICK_IMAGES, and the eleven OEM
  wallpaper/personalization packages listed in `SKILL.md`. Never add
  `QUERY_ALL_PACKAGES` or an unqueried package.
- `allowBackup="false"`, no cloud backup, no network permission, no external
  storage/media write, no package deletion. All `monoui_prefs` state, favorites,
  live wallpaper seed, and app-private `live_bw_wallpaper.png` remain local.
- No secrets or signing material in the repo or logs. Release signing resolves
  from external env/properties and `-PrequireReleaseSigning=true` fails closed.
- Play/UPI purity also means no Accessibility overlays, no permission-monitoring
  bypass, no background polling or foreground services, and no privileged
  instrumentation. Settings navigation uses built-in intents in
  `SystemSettingsNavigator` with resolve/try-catch fallbacks.

## Binary and build auditing

Run on a built release APK:

```bash
.agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh \
  --apk app/build/outputs/apk/release/app-release.apk
```

- Locate `aapt2` in order from `ANDROID_HOME`, `ANDROID_SDK_ROOT`,
  `local.properties` `sdk.dir`, common SDK paths, then `PATH`; choose the newest
  build-tools version. Missing or failing `aapt2` fails closed.
- Parse every permission name generically from `aapt2 dump permissions` or a
  dumpsys permission block (including custom package permissions and shaded
  `moe.shizuku.manager.permission.API_V23`-style namespaces, not only
  `android.permission.*`). Require the exact set
  `{android.permission.SET_WALLPAPER}` and reject any other, extra, or missing
  permission, including one marked granted false; empty or unparseable dumps
  fail closed.
- For `--aab PATH`, require a non-empty readable zip with
  `base/manifest/AndroidManifest.xml` and `base/dex/classes.dex`, then parse the
  embedded manifest (aapt2 proto XML with plain XML fallback) and enforce only
  `SET_WALLPAPER` plus `allowBackup="false"`; anything unreadable or
  unverifiable fails closed.
- The release APK must be strictly under 180000 bytes, contain zero bundled
  PNG/JPG/JPEG/WebP assets, zero `kotlin/` or `.kotlin_module` entries, and zero
  `res/layout` entries. `app/build/outputs/bundle/release/app-release.aab` must
  build through `bundleRelease`.

## Fixture and negative-test matrix

| Fixture | Expected result |
| :--- | :--- |
| Live repo default run | exit 0, `RESULT: PASS` |
| Manifest only `SET_WALLPAPER` and `allowBackup="false"` | exit 0, `RESULT: PASS` |
| Manifest with `INTERNET`, `QUERY_ALL_PACKAGES`, `WRITE_SECURE_SETTINGS`, `BIND_ACCESSIBILITY_SERVICE`, `READ_MEDIA_IMAGES`, `REQUEST_DELETE_PACKAGES`, or `RECEIVE_BOOT_COMPLETED` | nonzero, violation names file and permission, `RESULT: FAIL` |
| `android:allowBackup="true"` or `tools:allowBackup="false"` spoof | nonzero, requires exact `android:allowBackup="false"` |
| Permission dump (`aapt2`, dumpsys, or `--permissions-file`) adding `moe.shizuku.manager.permission.API_V23`, a custom `com.example.*` permission, or omitting `SET_WALLPAPER` | nonzero, names offending permission or missing required entry, `RESULT: FAIL`; empty/unparseable dumps also fail closed |
| Non-manifest XML root | nonzero, message states manifest root requirement |
| Source with Shizuku word, `Runtime.getRuntime().exec(`, spaced or multiline exec, `ProcessBuilder("sh", ...)`, or `/system/bin/sh` | nonzero with `file:line`, `RESULT: FAIL` |
| Empty source directory or source without `.java` files | nonzero, reports no `.java` files found, `RESULT: FAIL` |
| Clean source plus manifest with `INTERNET` | nonzero on manifest only |
| `--permissions-file` with forbidden extra permission | nonzero, `RESULT: FAIL` |
| `--permissions-file` with only `android.permission.SET_WALLPAPER` | exit 0, `RESULT: PASS` |
| `--permissions-file` with no permission lines | nonzero (fail closed) |
| `--apk` with missing file, missing `aapt2`, extra permission dump, or empty dump | nonzero (fail closed) |
| Gradle `implementation`, `api`, `compileOnly`, `aidl = true`, or extra `testImplementation` | nonzero with `file:line`, `RESULT: FAIL` |
| ProGuard rule naming Shizuku | nonzero with `file:line`, `RESULT: FAIL` |
| Clean minimal fixture across all four overrides | exit 0, `RESULT: PASS` |

Always create negative fixtures in a temporary directory outside the repo and
remove them after the proof run. Never weaken the audit to make a fixture pass.
