---
name: monoui-zero-bloat-java
description: "Use for any MonoUI feature, dependency, layout, or Java change; APK size or dependency regressed check; MainActivity rotation or Activity recreation crash after a Monet theme apply; B&W wallpaper/gallery photo features; and immediate rejection of Material3, Compose, XML libraries, XML layouts, Kotlin, Glide, Coil, Gson, or androidx libraries. Do NOT use for Shizuku IPC internals, bitmap color math, or OEM Android compatibility matrices."
---

# MonoUI Zero-Bloat Java

Apply before editing any MonoUI (`com.monoui.app`) app file. Read `references/forbidden-deps.md` whenever a feature suggests a library, image loader, JSON library, or XML layout; run `scripts/check_apk_budget.sh` before claiming a change is done.

## Live v1.2.0 baseline (do not drift)

- Build: `app/build.gradle.kts` has namespace/applicationId `com.monoui.app`, compileSdk 36, minSdk 31, targetSdk 36, Java 17, `aidl = true`, release `isMinifyEnabled = true` plus `isShrinkResources = true`, and lint `abortOnError = true` plus `checkReleaseBuilds = true`. Release signing resolves `MONOUI_KEYSTORE_*` environment variables first, then `MONOUI_KEYSTORE_PROPS` or root `keystore.properties`; `-PrequireReleaseSigning=true` fails closed with `GradleException` when no valid keystore/file exists, and builds without that flag fall back to debug signing. Never commit `*.jks`, `*.keystore`, `keystore.properties`, or `*.pk8` and never print passwords.
- Runtime dependencies are frozen to exactly `dev.rikka.shizuku:api:13.1.5` and `dev.rikka.shizuku:provider:13.1.5`. `compileOnly("androidx.annotation:annotation:1.3.0")` exists only for Shizuku annotations. Test-only dependencies are `junit:junit:4.13.2` and `org.json:json:20240303`. Any other `implementation`/`api` dependency is a regression; never upgrade `androidx.annotation` past 1.3.0 because newer releases are Kotlin-based and pull `kotlin-stdlib` metadata.
- Pure Java 17 plus Android Framework SDK only. No Kotlin source, no Jetpack/Compose/AppCompat/Material, and no XML layouts. Never create a `res/layout` directory; build UI programmatically. The only live XML resources are `app/src/main/res/drawable/ic_launcher_foreground.xml`, `app/src/main/res/drawable/ic_launcher_monochrome.xml`, `app/src/main/res/drawable/ic_tile_gray.xml`, `app/src/main/res/drawable/ic_tile_mono.xml`, `app/src/main/res/mipmap-anydpi/ic_launcher.xml`, and `app/src/main/res/values/themes.xml`.
- Forbidden libraries include `androidx.appcompat`, `androidx.activity`, `androidx.exifinterface`, `com.google.android.material`, `kotlin-stdlib`, `glide`, `coil`, and `gson`, plus any new runtime dependency. Reject Material3, Compose, and XML-layout requests immediately and propose the Framework replacement in `references/forbidden-deps.md`; do not make a partial dependency edit or suppress lint.

## Mandatory rules

- Keep JVM tests green (102 tests currently across `ColorMathTest`, `ThemeJsonMergerTest`, `ApiCapabilitiesTest`, `OemProfileTest`, `WallpaperMathTest`, `IconCommandParserTest`, and `CommandRunnerTest`; the 44-test v1.1 baseline remains covered), keep `lintRelease` at 0 errors and 0 warnings, and keep the release APK under 200000 bytes (current v1.2.0 baseline 143056 bytes at `app/build/outputs/apk/release/app-release.apk`). Never weaken minify, shrinkResources, lint `abortOnError`, or `checkReleaseBuilds`.
- UI dimensions use `UiFactory.dp(Context, float)` and `UiFactory.sp(Context, float)` in `app/src/main/java/com/monoui/app/ui/UiFactory.java`. Never introduce raw pixel literals; the only acceptable `TypedValue.COMPLEX_UNIT_PX` call is paired with `UiFactory.sp(...)` as already done in `MainActivity` and `UiFactory`.
- Touch targets: every clickable or toggleable control has at least 48dp minimum height and width (`UiFactory.TOUCH_TARGET_DP = 48f`, `MainActivity.MIN_TOUCH_DP = 48f`). Preserve 48dp minimums on buttons, chips, switch rows, edit text, and wallpaper/photo controls.
- Wide screens: on tablets, foldables, or windows at least 600dp wide, the live `MainActivity` and `OnboardingView` cap the scrollable content column at 600dp and center it horizontally through `UiFactory.cappedContentWidth(...)`; never let cards span a full-width 1000dp+ window.
- Activity recreation: `MainActivity` survives Monet-triggered recreation and config changes by saving `STATE_HEX` (`state_hex`), `STATE_STYLE` (`state_style`), `STATE_LAST_VALID_HEX` (`state_last_valid_hex`), `STATE_MONO_INTENT` (`state_mono_intent`), wallpaper filter/style/target/URI keys, and icon enabled/status keys in `onSaveInstanceState`, restoring the last valid accent before the raw editor text in `onRestoreInstanceState`. Keep these keys and restore order; never drop state or the preview accent on recreation.
- Listener recursion: keep `isSyncingUi` guards around programmatic `Switch.setChecked` and tile state sync (see `MainActivity.syncUiState()`, `handlePermissionLoss()`, and the grayscale `OnCheckedChangeListener`) and keep `isUpdatingEditor` around `EditText.setText`. Any new listener that writes to views must use the same guard.
- `UiFactory` stays stateless: no static `Context`, `View`, `Activity`, or `Bitmap` references; views own their resources and `onDestroy` cleans up async work.
- Live v1.2.0 B&W wallpaper and gallery photo features in `WallpaperEngine`, `WallpaperMath`, `WallpaperSectionView`, and `PreviewCard` obey this skill: no Glide, Coil, or exifinterface; no XML layouts; no raw px; decode with framework `ImageDecoder` (`ALLOCATOR_SOFTWARE`, `setMutableRequired(true)`, power-of-two `setTargetSampleSize`), use `Canvas` and `ColorMatrix`, recycle in `finally`, and keep `color_source` equal to `preset` when theme state is written. Delegate fine-grained bitmap math to the bitmap skill.
- Never add `INTERNET`, storage or media permissions, `allowBackup="true"`, or new exported components for a UI or dependency change. The manifest baseline is `app/src/main/AndroidManifest.xml`: only `WRITE_SECURE_SETTINGS` and install-time `SET_WALLPAPER`, explicit `android:exported` components, `allowBackup="false"`, and package/intent queries for Shizuku, the home-launcher intent, wallpaper picker/resolution, and OEM shortcut packages actually queried by `IconThemeEngine`.

## Verification gate

Run from repo root. Default shell `java` may be Java 8; the script auto-detects JDK 17 and exports `JAVA_HOME`/`PATH` before calling `./gradlew`.

```bash
.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh
.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh --apk app/build/outputs/apk/release/app-release.apk --max-bytes 200000
.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh --max-bytes 1000
```

Pass criteria: the first two commands exit 0 and print final lines `apk_bytes` below 200000 (v1.2.0 baseline 143056), `forbidden_deps=0`, and `RESULT: PASS`. The third command must exit non-zero, proving the budget gate works. The script also fails if the APK is missing, if unzip lists png/jpg/jpeg/webp files under `res/drawable*` or `assets/` or any `kotlin/` or `.kotlin_module` entry, if any `res/layout` directory exists outside `.git`/build outputs, or if `:app:dependencies --configuration releaseRuntimeClasspath` reports a forbidden artifact. For manual Gradle runs, set `JAVA_HOME="$HOME/.local/opt/jdk17"` and prepend `$JAVA_HOME/bin` to `PATH`, or use another installed JDK 17+.
