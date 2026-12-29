---
name: monoui-zero-bloat-java
description: "Use for any MonoUI feature, Java or UI source change, zero-runtime-dependency policy, layout or build change, APK or AAB size and dependency regression, MainActivity or launcher rotation and Activity recreation crash, B&W wallpaper or gallery photo features, Text Only icon launcher and favorites, and immediate rejection of Material3, Compose, XML libraries, XML layouts, Kotlin, Glide, Coil, Gson, or androidx libraries. Do NOT use for Play Store permission audits, bitmap ColorMatrix math, OEM Android compatibility matrices, or release review orchestration."
---

# MonoUI Zero-Bloat Java

Apply before editing any MonoUI (`com.monoui.app`) app file. Read
`references/forbidden-deps.md` whenever a feature suggests a library, image
loader, JSON library, or XML layout; run `scripts/check_apk_budget.sh` before
claiming a change is done.

## Live v1.3.0 baseline (do not drift)

- Build: `app/build.gradle.kts` has namespace/applicationId `com.monoui.app`,
  compileSdk 36, minSdk 31, targetSdk 36, Java 17, versionCode 4,
  versionName `1.3.0`, `aidl = false`, release `isMinifyEnabled = true` plus
  `isShrinkResources = true`, and lint `abortOnError = true` plus
  `checkReleaseBuilds = true`. Release signing resolves `MONOUI_KEYSTORE_*`
  environment variables first, then `MONOUI_KEYSTORE_PROPS` or root
  `keystore.properties`; `-PrequireReleaseSigning=true` fails closed with
  `GradleException` when no valid keystore/file exists, and builds without that
  flag fall back to debug signing. Never commit `*.jks`, `*.keystore`,
  `keystore.properties`, or `*.pk8` and never read or print passwords.
- Zero runtime dependencies: `app/build.gradle.kts` contains no
  `implementation`, `api`, `compileOnly`, or `runtimeOnly` entries and no AIDL.
  Test-only dependencies are exactly `junit:junit:4.13.2` and
  `org.json:json:20240303`; they never ship. Any other dependency or dependency
  configuration is a regression.
- Pure Java 17 plus Android Framework SDK only. No Kotlin source, no
  Jetpack/Compose/AppCompat/Material, and no XML layouts. Never create a
  `res/layout` directory; build UI programmatically. The only live XML resources
  are `app/src/main/AndroidManifest.xml`,
  `app/src/main/res/values/themes.xml`, vector drawables in
  `app/src/main/res/drawable/`, `app/src/main/res/mipmap-anydpi/ic_launcher.xml`,
  and `app/src/main/res/xml/mono_live_wallpaper.xml`. Zero bundled PNG, JPG, or
  WebP wallpapers or icons.
- Forbidden libraries include `androidx.appcompat`, `androidx.activity`,
  `androidx.exifinterface`, `com.google.android.material`, `kotlin-stdlib`,
  `glide`, `coil`, `gson`, Shizuku artifacts, and any new runtime dependency.
  Reject Material3, Compose, and XML-layout requests immediately and propose the
  Framework replacement in `references/forbidden-deps.md`; do not make a partial
  dependency edit or suppress lint.
- Keep JVM tests green: 79 live tests across `ColorMathTest` (18),
  `ApiCapabilitiesTest` (5), `OemProfileTest` (9), `WallpaperMathTest` (25),
  `AppCatalogFilterTest` (12), and `IconRenderMathTest` (10), all six suites at
  100 percent with 0 skipped. Keep `lintRelease` at 0 errors and 0 warnings, and
  keep the release APK strictly below 180000 bytes. Never weaken minify,
  shrinkResources, lint `abortOnError`, or `checkReleaseBuilds`.
- `bundleRelease` must produce the release AAB at the Gradle bundle output path;
  both release APK and AAB must build cleanly. Never add Kotlin metadata,
  unshrinkable resources, or AIDL.

## Mandatory rules

- UI dimensions use `UiFactory.dp(Context, float)` and
  `UiFactory.sp(Context, float)` in `app/src/main/java/com/monoui/app/ui/UiFactory.java`.
  Never introduce raw pixel literals; the only acceptable
  `TypedValue.COMPLEX_UNIT_PX` call is paired with `UiFactory.sp(...)` as already
  done in `MainActivity` and `UiFactory`.
- Touch targets: every clickable or toggleable control has at least 48dp minimum
  height and width (`UiFactory.TOUCH_TARGET_DP = 48f`). Preserve 48dp minimums
  on buttons, chips, switch rows, edit text, wallpaper/photo controls, launcher
  favorites, search, and drawer rows.
- Wide screens: on tablets, foldables, or windows at least 600dp wide, the live
  `MainActivity` Studio Hub and `MonoHomeActivity` cap the content column at
  600dp and center it horizontally through `UiFactory.cappedContentWidth(...)`;
  never let cards or launcher grids span a full-width 1000dp+ window.
- Activity recreation and lifecycle: `MainActivity` preserves wallpaper
  filter/style/target/URI/mode, icon style, home scrim, live color seed, and
  auto-launch state across rotation and Monet-triggered recreation. Keep UI
  listener guards (`isSyncingUi`/`isUpdatingEditor` where present) around
  programmatic view updates so listeners do not recurse or drop state.
  `MonoHomeActivity` preserves favorites, icon style, search/drawer state where
  appropriate, and never finishes on Home back.
- `UiFactory` stays stateless: no static `Context`, `View`, `Activity`, or
  `Bitmap` references; views own their resources and `onDestroy` cleans up async
  work. `MainActivity.onDestroy()` shuts down engines, clears view bindings, and
  clears/recycles cached preview bitmaps.
- Live B&W wallpaper and gallery photo features in `WallpaperEngine`,
  `WallpaperMath`, `WallpaperSectionView`, and `PreviewCard` obey this skill: no
  Glide, Coil, or exifinterface; no XML layouts; no raw px; decode with framework
  `ImageDecoder` (`ALLOCATOR_SOFTWARE`, `setMutableRequired(true)`, power-of-two
  `setTargetSampleSize`), use `Canvas` and `ColorMatrix`, recycle in `finally`,
  and never write System settings or theme JSON. Delegate fine-grained bitmap
  math to the bitmap skill.
- Live B&W launcher features in `MonoHomeActivity`, `AppCatalog`,
  `AppCatalogFilter`, `IconGrayscaleRenderer`, `IconRenderMath`, `MonoPreferences`,
  `ShortcutPinHelper`, and `LauncherAndToolsSectionView` obey this skill:
  `AppCatalog` queries MAIN/LAUNCHER through the API 33+
  `ResolveInfoFlags.of` / API 31-32 int overload, registers and unregisters
  `LauncherApps.Callback`, and launches explicit components safely.
  `IconGrayscaleRenderer` renders off-main with a heap-budgeted `LruCache`
  (2 to 8 MB, heap/24) and never recycles cached or attached bitmaps; clear
  ImageView bindings before evicting or shutting down. `IconRenderMath` sizes
  icons 48 to 192px, builds deterministic FNV-1a shortcut ids, picks badge
  foreground via `ColorMath`, and returns Unicode-safe fallback initials.
- `MonoLiveWallpaperService` is a static renderer only: zero polling or
  animation loops, off-main decode/render, `WallpaperColors` hints and
  `notifyColorsChanged()` inside try/catch, and Canvas unlock plus temporary
  bitmap recycle in `finally`. `ShortcutPinHelper` renders off-main, posts
  `requestPinShortcut` on main, and catches `IllegalArgumentException`,
  `IllegalStateException`, and `SecurityException`.
- Never add `INTERNET`, storage or media permissions, `allowBackup="true"`,
  Shizuku/privileged code, or new exported components for a UI or dependency
  change. The manifest baseline is `app/src/main/AndroidManifest.xml`: only
  install-time `SET_WALLPAPER`, `allowBackup="false"`,
  `enableOnBackInvokedCallback="true"`, explicit `android:exported` components,
  and queries for MAIN/LAUNCHER, MAIN/HOME, SET_WALLPAPER, PICK_IMAGES, and the
  OEM packages actually queried by `OemProfile`/`SystemSettingsNavigator`. Keep
  R8 rules in `app/proguard-rules.pro` limited to `MainActivity`,
  `MonoHomeActivity`, and `MonoLiveWallpaperService` lifecycle entry points.

## Verification gate

Run from repo root. Default shell `java` may be Java 8; the script auto-detects
JDK 17 and exports `JAVA_HOME`/`PATH` before calling `./gradlew`.

```bash
.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh
.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh --max-bytes 180000
.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh --max-bytes 1000
.agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh
```

Pass criteria: the first two commands exit 0 and print machine-readable lines
`apk_bytes=N` below 180000, `forbidden_deps=0`, and `RESULT: PASS`. The third
command must exit non-zero, proving the budget gate works. The script fails if
the APK is missing, if the release runtime classpath is not `No dependencies`,
if `app/build.gradle.kts` declares any `implementation`/`api`/`compileOnly`/
`runtimeOnly` dependency, if unzip lists PNG/JPG/JPEG/WebP entries, `kotlin/`,
`.kotlin_module`, or `res/layout` entries, if any `res/layout` directory or
symlink exists outside `.git`/build outputs, or if the dependency query fails or
reports forbidden artifacts. Run the Play safety audit default and with `--apk`
for merged permissions. For manual Gradle runs, set
`JAVA_HOME="$HOME/.local/opt/jdk17"` and prepend `$JAVA_HOME/bin` to `PATH`, or
use another installed JDK 17+.
