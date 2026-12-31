---
name: play-store-zero-priv-security
description: "Use for MonoUI Play Store zero-privilege and UPI-safe security audits: manifest permission allowlist, allowBackup, zero-Shizuku/privileged-code purity, merged APK and AAB permission dumps with aapt2, Gradle zero-runtime-dependency and AIDL checks, ProGuard keep rules, XXE-hardened XML parsing, and PIN hidden apps crypto salted SHA-256 MessageDigest.isEqual exponential backoff checks, plus fail-closed audit_play_safety fixtures. Do NOT use for MonoUI Java feature design, B&W bitmap ColorMatrix math, API 31-37 OEM compatibility matrices, or pre-release review orchestration."
---

# Play Store Zero-Privilege Security

Use before shipping any MonoUI (`com.monoui.app`) v2.0.0 change that touches the
manifest, Gradle build, ProGuard rules, permissions, components, queries, XML
parsers, PIN storage, or build outputs. Read
`references/play-policy-checklist.md` for the full allowlist and negative
fixture matrix, and run `scripts/audit_play_safety.sh` from the repo root.

## Live v2.0.0 security baseline

- Manifest `app/src/main/AndroidManifest.xml` declares exactly one permission:
  install-time `android.permission.SET_WALLPAPER`. There is no `INTERNET`,
  `QUERY_ALL_PACKAGES`, storage/media, Shizuku, Accessibility,
  `BIND_NOTIFICATION_LISTENER_SERVICE`, `SCHEDULE_EXACT_ALARM`,
  `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`, package-delete, boot, or
  `FOREGROUND_SERVICE` family permission.
- `android:allowBackup="false"` is set exactly in the `android` namespace on
  `application`; `tools:allowBackup` never substitutes for it.
  `android:enableOnBackInvokedCallback="true"` is also live.
- Queries are limited to MAIN/LAUNCHER, MAIN/HOME, SET_WALLPAPER, PICK_IMAGES,
  standard icon-pack theme intents (`org.adw.launcher.THEMES`,
  `org.adw.launcher.icons.ACTION_PICK_ICON`, `com.novalauncher.THEME`,
  `com.teslacoilsw.launcher.THEME`, `com.anddoes.launcher.THEME`,
  `com.gau.go.launcherex.theme`, `net.oneplus.launcher.icons.ICONPACK`),
  `ginlemon.iconpackstudio` only for the installed-state check behind the setup
  button label, and the OEM wallpaper/personalization packages actually queried
  by live code: `com.google.android.apps.wallpaper`, `com.android.wallpaper`,
  `com.motorola.personalize`, `com.samsung.android.app.dressroom`,
  `com.samsung.android.themestore`, `com.android.thememanager`,
  `com.miui.miwallpaper`, `com.oplus.wallpapers`, `com.heytap.themestore`,
  `com.nothing.wallpaper`, and `com.bbk.theme`. Never add `QUERY_ALL_PACKAGES`
  or a package that production code never resolves.
- Components: `MainActivity` (LAUNCHER, `singleTop`), `MonoHomeActivity`
  (`CATEGORY_HOME`, `Theme.MonoUI.Home`, `singleTask`, `clearTaskOnLaunch`,
  `stateNotNeeded`, `excludeFromRecents`), and `MonoLiveWallpaperService`
  (`BIND_WALLPAPER`, metadata `res/xml/mono_live_wallpaper.xml`). There is no
  Shizuku provider, Quick Settings tile service, AccessibilityService,
  NotificationListenerService, broadcast receiver, or foreground service.
- `app/build.gradle.kts` has zero runtime dependencies: no `implementation`,
  `api`, `compileOnly`, or `runtimeOnly` entries; `aidl = false`. Only
  `testImplementation("junit:junit:4.13.2")` and
  `testImplementation("org.json:json:20240303")` are allowed. Never add
  ViewPager2, appcompat, Material, Kotlin, Glide, Coil, Gson, or Shizuku.
- `app/proguard-rules.pro` keeps only `MainActivity`, `MonoHomeActivity`, and
  `MonoLiveWallpaperService` (plus its `Engine`) lifecycle entry points. It has
  zero Shizuku, AIDL, or privileged keep rules.
- Zero Shizuku or privileged code exists anywhere in `app/src/main/`, including
  comments: case-insensitive Shizuku references, `IPrivilegeService`,
  `WRITE_SECURE_SETTINGS`, `ShizukuGrant`, `pm grant`, `content update`,
  `Runtime.getRuntime().exec(`, `Runtime.exec(`, `ProcessBuilder`, `sh -c`,
  `/system/bin/sh`, and `CONTEXT_INCLUDE_CODE` are all forbidden. The
  `CONTEXT_INCLUDE_CODE` flag is never passed to
  `createPackageContext(pkg, 0)`; external icon packs load with flags `0`.
- XML parsing is XXE/entity/DoS hardened. `AppFilterParser` (pure Java) and
  every `SAXParserFactory.newInstance()` or
  `DocumentBuilderFactory.newInstance()` file must set both
  `disallow-doctype-decl` and `FEATURE_SECURE_PROCESSING` (plus external
  general/parameter entities disabled and a bounded pre-scan fallback). Bound
  appfilter inputs to 2 MB, at most 30000 items, and validated drawable names of
  at most 128 chars.
- PIN handling: `PinCrypto` accepts strictly 4..8 ASCII digits, generates a
  16-byte `SecureRandom` salt, stores `iterations:saltHex:hashHex` using
  10000-round SHA-256, verifies with constant-time `MessageDigest.isEqual`, and
  enforces exponential lockout backoff (30s, 60s, 120s, capped at 300s) after 5
  failures. Never store, log, or return plaintext PIN digits; no plaintext PIN
  may appear in `monoui_prefs`, JSON, logs, or test fixtures outside negative
  proofs. Hidden apps are gated behind this PIN.

## Fail-closed audit script

`scripts/audit_play_safety.sh` checks the live repository by default and prints
every violation with `file:line`. It ends with machine-readable
`RESULT: PASS` only when all checks pass; any violation exits nonzero with
`RESULT: FAIL`. It enforces manifest permissions/allowBackup, Shizuku/shell/
privileged patterns, `CONTEXT_INCLUDE_CODE`, notification-listener/exact-alarm/
location/foreground-service source patterns, unhardened SAX/DOM factory
detection, zero runtime Gradle dependencies, and ProGuard rules.

```bash
.agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh
.agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh \
  --apk "$APK_PATH"
.agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh \
  --permissions-file /tmp/monoui-permissions.txt
```

Fixture options: `--root DIR`, `--src DIR`, `--manifest PATH`, `--gradle PATH`,
`--proguard PATH`, `--permissions-file FILE`, `--apk PATH`, `--aab PATH`.
`--apk` locates `aapt2` through `ANDROID_HOME`, `ANDROID_SDK_ROOT`, `PATH`, then
`local.properties` `sdk.dir` and common SDK paths; missing or failing `aapt2`
fails closed. `--aab` verifies the archive exists, is a readable zip with
`base/manifest/AndroidManifest.xml` and `base/dex/classes.dex`, parses the
embedded manifest (proto XML with plain XML fallback), and enforces only
`SET_WALLPAPER` plus `allowBackup="false"`; unreadable or unverifiable bundles
fail closed.

## Mandatory rules

- Never add any permission other than `android.permission.SET_WALLPAPER`,
  including via `uses-permission-sdk-23` or a `tools:name` spoof. Ignore
  `tools:name` values when auditing; only the exact `android:name` counts.
- Never add Shizuku artifacts, shell execution, AccessibilityService,
  NotificationListenerService, tile services, broadcast receivers, foreground
  services, exact alarms, location permissions, AIDL, `CONTEXT_INCLUDE_CODE`,
  or privileged Settings writes. Use `SystemSettingsNavigator` built-in
  settings intents and ordered fallbacks instead. Use `AlarmManager.getNextAlarmClock`
  plus `ACTION_NEXT_ALARM_CLOCK_CHANGED` for the alarm line with zero polling.
- Keep every XML parser hardened (`disallow-doctype-decl`,
  `FEATURE_SECURE_PROCESSING`, external entities off, bounded input/entries);
  any unhardened `SAXParserFactory.newInstance()` or
  `DocumentBuilderFactory.newInstance()` is a violation even in temporary test
  helpers under `app/src/main`.
- Keep PIN crypto salted and iterated as above; never replace it with plaintext
  comparison, unsalted hashes, `String.equals`, or a hardcoded PIN.
- Keep `allowBackup="false"` and never enable backup or cloud transfer; keep
  favorites/slots, wallpaper seed, icon pack/style, PIN hashes, and config JSON
  in local-only `monoui_prefs`.
- Never add runtime Gradle dependencies, Kotlin, XML layouts, or bundled raster
  wallpapers/icons. Never bundle Icon Pack Studio, Everywhere Transparently,
  Arcticons, or Lawnicons assets; Icon Pack Studio exports are personal-use only
  and load dynamically via Tier 1. XML is limited to the manifest,
  `values/themes.xml`, vector drawables in `drawable/`,
  `mipmap-anydpi/ic_launcher.xml`, and `res/xml/mono_live_wallpaper.xml`.
- Never read, echo, log, or commit keystore files or passwords. Release signing
  stays external through the documented env/properties resolution and
  `-PrequireReleaseSigning=true` fails closed.
- For Play delivery, `bundleRelease` must produce the release AAB
  (`app-release.aab` under the Gradle bundle output), the release APK must stay
  strictly below 320000 bytes (v2.0.0 target 180000-260000 bytes; v1.3.0
  reference 123998 bytes), `lintRelease` must report 0 errors and 0 warnings,
  and the 192 live tests at v2.0.0 across twelve pure-JVM suites must pass
  with 0 skipped (release gate floor stays at 120).

## Negative proof before claiming safety

Run temporary fixtures outside the repo and clean them up:

1. Manifest with `INTERNET`, `QUERY_ALL_PACKAGES`, `BIND_NOTIFICATION_LISTENER_SERVICE`,
   `SCHEDULE_EXACT_ALARM`, `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`, or
   any `FOREGROUND_SERVICE*` permission fails with `RESULT: FAIL`.
2. `tools:name="android.permission.INTERNET"` alongside
   `android:name="android.permission.SET_WALLPAPER"` is ignored and passes;
   `tools:allowBackup="false"` without `android:allowBackup="false"` fails.
3. Source containing a Shizuku word, `Runtime.getRuntime().exec(`,
   `ProcessBuilder("sh", "-c", ...)`, multiline shell calls, `CONTEXT_INCLUDE_CODE`,
   or a notification-listener/exact-alarm/location/foreground-service token
   fails with `file:line`.
4. Source with `SAXParserFactory.newInstance()` or
   `DocumentBuilderFactory.newInstance()` lacking either `disallow-doctype-decl`
   or `FEATURE_SECURE_PROCESSING` fails with `unhardened XML parsing`; a file
   that sets both features passes.
5. An empty source directory or a source tree with zero Java files fails closed.
6. `--permissions-file` containing any permission besides `SET_WALLPAPER`, or
   containing no permission lines, fails closed; a clean file with only
   `SET_WALLPAPER` passes.
7. `--apk` with missing `aapt2`, missing APK, or a permission dump containing an
   extra permission fails closed; `--aab` rejects missing or malformed bundles.
8. Gradle with `implementation`, `api`, `compileOnly`, `aidl = true`, or an
   unexpected `testImplementation` fails; clean zero-runtime Gradle passes.
9. ProGuard containing a Shizuku rule fails; clean ProGuard passes.

## References

- `references/play-policy-checklist.md`: permission allowlist, source pattern
  table, XML/PIN security contracts, binary audit procedure, and fixture
  expectations.
- `.agents/skills/android-monet-oem-compat/SKILL.md`: OEM settings shortcut
  packages and API 31-37 fallback contracts.
- `.agents/skills/adversarial-android-review/SKILL.md`: full Play-safe release
  gate and seven-dimension review.
