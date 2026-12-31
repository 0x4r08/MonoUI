# Play Store Zero-Privilege Policy Checklist

Use with `SKILL.md` and `scripts/audit_play_safety.sh` for MonoUI v2.0.0. The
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
| Accessibility / notification access | `android.permission.BIND_ACCESSIBILITY_SERVICE`, `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE` |
| Exact alarms / location | `android.permission.SCHEDULE_EXACT_ALARM`, `android.permission.ACCESS_COARSE_LOCATION`, `android.permission.ACCESS_FINE_LOCATION` |
| Storage / media | `android.permission.READ_MEDIA_IMAGES`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE` |
| Package deletion | `android.permission.REQUEST_DELETE_PACKAGES` |
| Boot / background | `android.permission.RECEIVE_BOOT_COMPLETED`, any `FOREGROUND_SERVICE` family (`FOREGROUND_SERVICE_CAMERA`, `FOREGROUND_SERVICE_DATA_SYNC`, and so on) |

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
  `/system/bin/sh`, `CONTEXT_INCLUDE_CODE`,
  `BIND_NOTIFICATION_LISTENER_SERVICE`, `SCHEDULE_EXACT_ALARM`,
  `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`, and any
  `FOREGROUND_SERVICE` token (optional underscore/space/hyphen variants).
- `CONTEXT_INCLUDE_CODE` is never passed to `createPackageContext`; external
  icon packs open with flag `0` only. No dynamic code loading is permitted.
- Unhardened XML parsing detector: any `.java` file containing
  `SAXParserFactory.newInstance()` (with optional whitespace around the dot and
  call) must also contain both `disallow-doctype-decl` and
  `FEATURE_SECURE_PROCESSING` in the same file; otherwise the audit records an
  `unhardened XML parsing` violation with `file:line`. Any `.java` file with
  `DocumentBuilderFactory.newInstance()` enforces the same pair. Hardened
  `AppFilterParser` uses both features, external entities disabled, a 2 MB
  input cap, a 30000-item cap, and validated drawable names (at most 128 chars,
  no path traversal).
- PIN crypto contract for Hidden Apps: strictly 4..8 ASCII digits, 16-byte
  `SecureRandom` salt, 10000-round SHA-256 stored as
  `iterations:saltHex:hashHex`, constant-time `MessageDigest.isEqual`
  verification, exponential backoff after 5 failures (30s, 60s, 120s, capped at
  300s), and reset on success. No plaintext PIN digits in preferences, JSON,
  logs, or stored format; `PinCryptoTest` locks these invariants.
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
  tile service, AccessibilityService, NotificationListenerService, broadcast
  receiver, or exported background service beyond the live wallpaper service
  contract.
- Manifest queries must match actual `PackageManager`/`LauncherApps` usage:
  MAIN/LAUNCHER, MAIN/HOME, SET_WALLPAPER, PICK_IMAGES, standard icon-pack theme
  intents (`org.adw.launcher.THEMES`,
  `org.adw.launcher.icons.ACTION_PICK_ICON`, `com.novalauncher.THEME`,
  `com.teslacoilsw.launcher.THEME`, `com.anddoes.launcher.THEME`,
  `com.gau.go.launcherex.theme`, `net.oneplus.launcher.icons.ICONPACK`),
  `ginlemon.iconpackstudio` only for the installed-state check, and the eleven
  OEM wallpaper/personalization packages listed in `SKILL.md`. Never add
  `QUERY_ALL_PACKAGES`, a Shizuku package, or an unqueried package.
- `allowBackup="false"`, no cloud backup, no network permission, no external
  storage/media write, no package deletion, no exact alarm or location access.
  All `monoui_prefs` state, slots/folders/widget stacks/categories, favorites,
  PIN hash and lockout state, icon style/pack settings, live wallpaper seed, and
  app-private `live_bw_wallpaper.png` remain local.
- No secrets or signing material in the repo or logs. Release signing resolves
  from external env/properties and `-PrequireReleaseSigning=true` fails closed.
- Play/UPI purity also means no Accessibility overlays, no permission-monitoring
  bypass, no notification-reading service, no background polling or foreground
  services, and no privileged instrumentation. Settings navigation uses built-in
  intents in `SystemSettingsNavigator` with resolve/try-catch fallbacks; the
  alarm line uses `AlarmManager.getNextAlarmClock()` plus
  `ACTION_NEXT_ALARM_CLOCK_CHANGED`, never polling.
- Icon packs are never bundled: only installed external packs discovered through
  declared theme intents load at runtime, and user-exported Icon Pack Studio
  packs remain personal-use assets outside the APK/AAB.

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
- The release APK must be strictly under 320000 bytes (v2.0.0 target
  180000-260000 bytes; v1.3.0 reference 123998 bytes), contain zero bundled
  PNG/JPG/JPEG/WebP assets, zero `kotlin/` or `.kotlin_module` entries, and zero
  `res/layout` entries. `app/build/outputs/bundle/release/app-release.aab` must
  build through `bundleRelease`; the 192 live tests at v2.0.0 across all twelve
  pure-JVM suites must pass with 0 skipped (release gate floor stays at 120)
  and `lintRelease` reports 0 errors / 0 warnings.

## Fixture and negative-test matrix

| Fixture | Expected result |
| :--- | :--- |
| Live repo default run | exit 0, `RESULT: PASS` |
| Manifest only `SET_WALLPAPER` and `allowBackup="false"` | exit 0, `RESULT: PASS` |
| Manifest with `INTERNET`, `QUERY_ALL_PACKAGES`, `WRITE_SECURE_SETTINGS`, `BIND_ACCESSIBILITY_SERVICE`, `BIND_NOTIFICATION_LISTENER_SERVICE`, `SCHEDULE_EXACT_ALARM`, `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`, `FOREGROUND_SERVICE*`, `READ_MEDIA_IMAGES`, `REQUEST_DELETE_PACKAGES`, or `RECEIVE_BOOT_COMPLETED` | nonzero, violation names file and permission, `RESULT: FAIL` |
| `android:allowBackup="true"` or `tools:allowBackup="false"` spoof | nonzero, requires exact `android:allowBackup="false"` |
| Permission dump (`aapt2`, dumpsys, or `--permissions-file`) adding `moe.shizuku.manager.permission.API_V23`, a custom `com.example.*` permission, or omitting `SET_WALLPAPER` | nonzero, names offending permission or missing required entry, `RESULT: FAIL`; empty/unparseable dumps also fail closed |
| Non-manifest XML root | nonzero, message states manifest root requirement |
| Source with Shizuku word, `Runtime.getRuntime().exec(`, spaced or multiline exec, `ProcessBuilder("sh", ...)`, `/system/bin/sh`, `CONTEXT_INCLUDE_CODE`, notification-listener/exact-alarm/location/foreground-service token | nonzero with `file:line`, `RESULT: FAIL` |
| Source with unhardened `SAXParserFactory.newInstance()` or `DocumentBuilderFactory.newInstance()` lacking `disallow-doctype-decl` or `FEATURE_SECURE_PROCESSING` | nonzero with `unhardened XML parsing`, `RESULT: FAIL` |
| Source where every XML factory file sets both `disallow-doctype-decl` and `FEATURE_SECURE_PROCESSING` | exit 0, `RESULT: PASS` |
| Empty source directory or source without `.java` files | nonzero, reports no `.java` files found, `RESULT: FAIL` |
| Clean source plus manifest with `INTERNET` | nonzero on manifest only |
| `--permissions-file` with forbidden extra permission | nonzero, `RESULT: FAIL` |
| `--permissions-file` with only `android.permission.SET_WALLPAPER` | exit 0, `RESULT: PASS` |
| `--permissions-file` with no permission lines | nonzero (fail closed) |
| `--apk` with missing file, missing `aapt2`, extra permission dump, or empty dump | nonzero (fail closed) |
| `--aab` missing or malformed zip or extra permission | nonzero (fail closed) |
| Gradle `implementation`, `api`, `compileOnly`, `aidl = true`, or extra `testImplementation` | nonzero with `file:line`, `RESULT: FAIL` |
| ProGuard rule naming Shizuku | nonzero with `file:line`, `RESULT: FAIL` |
| Clean minimal fixture across all four overrides | exit 0, `RESULT: PASS` |

Always create negative fixtures in a temporary directory outside the repo and
remove them after the proof run. Never weaken the audit to make a fixture pass.
