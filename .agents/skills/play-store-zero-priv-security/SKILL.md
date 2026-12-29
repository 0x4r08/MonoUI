---
name: play-store-zero-priv-security
description: "Use for MonoUI Play Store zero-privilege and UPI-safe security audits: manifest permission allowlist, allowBackup, zero-Shizuku/privileged-code purity, merged APK permission dumps with aapt2, Gradle zero-runtime-dependency and AIDL checks, ProGuard keep rules, and fail-closed audit_play_safety fixtures. Do NOT use for MonoUI Java feature design, B&W bitmap ColorMatrix math, API 31-37 OEM compatibility matrices, or pre-release review orchestration."
---

# Play Store Zero-Privilege Security

Use before shipping any MonoUI (`com.monoui.app`) change that touches the manifest,
Gradle build, ProGuard rules, permissions, components, queries, or build outputs.
Read `references/play-policy-checklist.md` for the full allowlist and negative
fixture matrix, and run `scripts/audit_play_safety.sh` from the repo root.

## Live v1.3.0 security baseline

- Manifest `app/src/main/AndroidManifest.xml` declares exactly one permission:
  install-time `android.permission.SET_WALLPAPER`. There is no `INTERNET`,
  storage/media, Shizuku, Accessibility, package-delete, boot, or foreground
  service permission.
- `android:allowBackup="false"` is set exactly in the `android` namespace on
  `application`; `tools:allowBackup` never substitutes for it.
  `android:enableOnBackInvokedCallback="true"` is also live.
- Queries are limited to MAIN/LAUNCHER, MAIN/HOME, SET_WALLPAPER, PICK_IMAGES,
  and the OEM wallpaper/personalization packages actually queried by live code:
  `com.google.android.apps.wallpaper`, `com.android.wallpaper`,
  `com.motorola.personalize`, `com.samsung.android.app.dressroom`,
  `com.samsung.android.themestore`, `com.android.thememanager`,
  `com.miui.miwallpaper`, `com.oplus.wallpapers`, `com.heytap.themestore`,
  `com.nothing.wallpaper`, and `com.bbk.theme`. Never add `QUERY_ALL_PACKAGES`
  or a package that production code never resolves.
- Components: `MainActivity` (LAUNCHER, `singleTop`), `MonoHomeActivity`
  (`CATEGORY_HOME`, `Theme.MonoUI.Home`, `singleTask`, `clearTaskOnLaunch`,
  `stateNotNeeded`, `excludeFromRecents`), and `MonoLiveWallpaperService`
  (`BIND_WALLPAPER`, metadata `res/xml/mono_live_wallpaper.xml`). There is no
  Shizuku provider, Quick Settings tile service, AccessibilityService, or
  broadcast receiver.
- `app/build.gradle.kts` has zero runtime dependencies: no `implementation`,
  `api`, `compileOnly`, or `runtimeOnly` entries; `aidl = false`. Only
  `testImplementation("junit:junit:4.13.2")` and
  `testImplementation("org.json:json:20240303")` are allowed.
- `app/proguard-rules.pro` keeps only `MainActivity`, `MonoHomeActivity`, and
  `MonoLiveWallpaperService` (plus its `Engine`) lifecycle entry points. It has
  zero Shizuku, AIDL, or privileged keep rules.
- Zero Shizuku or privileged code exists anywhere in `app/src/main/`, including
  comments: case-insensitive Shizuku references, `IPrivilegeService`,
  `WRITE_SECURE_SETTINGS`, `ShizukuGrant`, `pm grant`, `content update`,
  `Runtime.getRuntime().exec(`, `Runtime.exec(`, `ProcessBuilder`, `sh -c`, and
  `/system/bin/sh` are all forbidden.

## Fail-closed audit script

`scripts/audit_play_safety.sh` checks the live repository by default and prints
every violation with `file:line`. It ends with machine-readable
`RESULT: PASS` only when all checks pass; any violation exits nonzero with
`RESULT: FAIL`.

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
- Never add Shizuku artifacts, shell execution, AccessibilityService, tile
  services, broadcast receivers, foreground services, AIDL, or privileged
  Settings writes. Use `SystemSettingsNavigator` built-in settings intents and
  ordered fallbacks instead.
- Keep `allowBackup="false"` and never enable backup or cloud transfer; keep
  favorites, wallpaper seed, icon style, and `monoui_prefs` local-only.
- Never add runtime Gradle dependencies, Kotlin, XML layouts, or bundled raster
  wallpapers/icons. XML is limited to the manifest, `values/themes.xml`, vector
  drawables in `drawable/`, `mipmap-anydpi/ic_launcher.xml`, and
  `res/xml/mono_live_wallpaper.xml`.
- Never read, echo, log, or commit keystore files or passwords. Release signing
  stays external through the documented env/properties resolution and
  `-PrequireReleaseSigning=true` fails closed.
- For Play delivery, `bundleRelease` must produce the release AAB
  (`app-release.aab` under the Gradle bundle output), the release APK must stay
  strictly below 180000 bytes, `lintRelease` must report 0 errors and
  0 warnings, and the 75 live tests across six pure-JVM suites must pass with
  0 skipped.

## Negative proof before claiming safety

Run temporary fixtures outside the repo and clean them up:

1. Manifest with `INTERNET` or `QUERY_ALL_PACKAGES` fails with `RESULT: FAIL`.
2. `tools:name="android.permission.INTERNET"` alongside
   `android:name="android.permission.SET_WALLPAPER"` is ignored and passes;
   `tools:allowBackup="false"` without `android:allowBackup="false"` fails.
3. Source containing a Shizuku word, `Runtime.getRuntime().exec(`,
   `ProcessBuilder("sh", "-c", ...)`, or multiline shell calls fails.
4. An empty source directory or a source tree with zero Java files fails closed.
5. `--permissions-file` containing any permission besides `SET_WALLPAPER`, or
   containing no permission lines, fails closed; a clean file with only
   `SET_WALLPAPER` passes.
6. `--apk` with missing `aapt2`, missing APK, or a permission dump containing an
   extra permission fails closed.
7. Gradle with `implementation`, `api`, `compileOnly`, `aidl = true`, or an
   unexpected `testImplementation` fails; clean zero-runtime Gradle passes.
8. ProGuard containing a Shizuku rule fails; clean ProGuard passes.

## References

- `references/play-policy-checklist.md`: permission allowlist, source pattern
  table, binary audit procedure, and fixture expectations.
- `.agents/skills/android-monet-oem-compat/SKILL.md`: OEM settings shortcut
  packages and API 31-37 fallback contracts.
- `.agents/skills/adversarial-android-review/SKILL.md`: full Play-safe release
  gate and seven-dimension review.
