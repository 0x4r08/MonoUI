# Forbidden Dependencies and Framework Replacements

MonoUI (`com.monoui.app`) v2.0.0 ships pure Java 17 against the Android
Framework SDK with **zero runtime dependencies**. The live `app/build.gradle.kts`
is the source of truth:

- Runtime `implementation`, `api`, `compileOnly`, and `runtimeOnly`: none. No
  Shizuku artifacts, no `androidx.annotation` compileOnly shim, no AIDL
  (`aidl = false`), and no ViewPager2/AndroidX artifact.
- `testImplementation`: only `junit:junit:4.13.2` and
  `org.json:json:20240303` (test JVM only; never shipped in the APK). Android
  supplies `org.json` at runtime if ever needed.
- Live tests: 183 tests at v2.0.0 across twelve pure-JVM suites (gate floor
  at least 120, 0 skipped) under
  `app/src/test/java/com/monoui/app/core/`: `ColorMathTest`,
  `ApiCapabilitiesTest`, `OemProfileTest`, `WallpaperMathTest`,
  `AppCatalogFilterTest`, `IconRenderMathTest`, `AppFilterParserTest`,
  `IconKnockoutMathTest`, `AppCategorizerTest`, `CalcEvaluatorTest`,
  `PinCryptoTest`, and `HomeLayoutMathTest`, 0 skipped.
- Release budget: APK strictly below 320000 bytes (v1.3.0 reference 123998
  bytes; v2.0.0 target 180000-260000 bytes) at
  `app/build/outputs/apk/release/app-release.apk`; release AAB at
  `app/build/outputs/bundle/release/app-release.aab` must build. XML is limited
  to the manifest, `res/values/themes.xml`, vector drawables in `res/drawable/`,
  `res/mipmap-anydpi/ic_launcher.xml`, and `res/xml/mono_live_wallpaper.xml`.
  Zero `res/layout`, zero bundled PNG/JPG/WebP, zero `kotlin/`.
- No `androidx.appcompat`, `androidx.activity`, `androidx.exifinterface`,
  `androidx.viewpager2`, `com.google.android.material`, `kotlin-stdlib`,
  `glide`, `coil`, `gson`, Shizuku, or any other dependency may be added in any
  configuration that ships. Never bundle third-party icon-pack assets
  (Icon Pack Studio, Everywhere Transparently, Arcticons, Lawnicons); external
  packs load dynamically through the Tier 1 loader.

## Replacement map

| Tempting dependency | Why it is rejected in MonoUI | Built-in Android Framework replacement | Live MonoUI anchor |
| :--- | :--- | :--- | :--- |
| `androidx.appcompat:appcompat` | Large resource/theme/lifecycle graph and XML-first styling; violates zero-bloat and programmatic UI rules | `android.app.Activity` with platform `android:Theme.DeviceDefault.DayNight` in `app/src/main/res/values/themes.xml` plus `windowActionBar=false` and `windowNoTitle=true`; build widgets with `LinearLayout`, `FrameLayout`, `ScrollView`, `HorizontalScrollView` | `MainActivity extends Activity`, `MonoHomeActivity extends Activity`, `UiFactory`, `app/src/main/res/values/themes.xml` |
| `androidx.activity` | Activity Result/back-press extras are unnecessary and add dex/APK bytes | Framework `Activity.startActivityForResult(Intent, int)` with `onActivityResult(int, int, Intent)`; API 33+ predictive back via `OnBackInvokedDispatcher`/`OnBackInvokedCallback` guarded through `ApiCapabilities.supportsPredictiveBackApi`; photo picking via `MediaStore.ACTION_PICK_IMAGES` on API 33+ and `Intent.ACTION_OPEN_DOCUMENT` on API 31-32 | `MainActivity`, `MonoHomeActivity`, `SystemSettingsNavigator`, `WallpaperSectionView` |
| `androidx.viewpager2:viewpager2` | AndroidX dependency adds Kotlin/metadata and APK bytes; Smart Launcher-style paging needs custom horizontal-vs-vertical touch slop | Custom `ui/SnapPageLayout` extending `ViewGroup` with `Scroller`, `VelocityTracker`, and touch-slop interception; no `ViewPager2` or AndroidX | `SnapPageLayout`, `MonoHomeActivity`, `HomePageView`, `CategoryAppPageView`, `WidgetPageView` |
| `androidx.exifinterface` | Duplicate EXIF parser in an extra artifact; the platform class is already present at minSdk 31 | `android.media.ExifInterface` for orientation metadata; `android.graphics.ImageDecoder` for orientation-aware decoding with `ALLOCATOR_SOFTWARE`, `setMutableRequired(true)`, and power-of-two `setTargetSampleSize` | Live `WallpaperEngine` gallery and live wallpaper decode pipeline |
| `com.google.code.gson:gson` | Reflection, extra dex, and duplicate JSON stack; `org.json` already ships in Android | `org.json.JSONObject` and `org.json.JSONArray` for schema-versioned settings/slot/folder/widget JSON with fault-tolerant parsing, or `android.util.JsonReader`/`JsonWriter` for streaming. Keep `org.json:json:20240303` test-only because JVM unit tests lack Android's implementation | `LauncherConfigStore`, `LauncherConfigModels`, `MonoPreferences` |
| `com.github.bumptech.glide:glide` | Image loader, disk/memory caches, and dependency graph that conflict with offline, zero-bloat, and no-INTERNET goals | `ImageDecoder.createSource` plus `ImageDecoder.decodeBitmap` in software allocator, `Bitmap` with `Canvas` and `ColorMatrix`, and bounded executors shut down in `onDestroy()`; recycle in `finally`; icon tiles use `IconGrayscaleRenderer` with a heap-budgeted `LruCache` | Live `WallpaperEngine`, `WallpaperMath`, `IconGrayscaleRenderer`, `WallpaperSectionView` |
| `com.google.android.material:material` | Material3/Compose component library and XML theme dependencies; immediate rejection | Platform widgets (`Button`, `Switch`, `SeekBar`, `TextView`, `EditText`, `LinearLayout`, `LinearLayout.LayoutParams`) styled with `GradientDrawable`, `ColorStateList`, `RippleDrawable`, and `UiFactory` helpers | `UiFactory`, `PreviewCard`, `MainActivity`, `MonoHomeActivity`, `WallpaperSectionView`, `LauncherAndToolsSectionView`, `IconPackSectionView`, `HomeLayoutSectionView` |
| `org.jetbrains.kotlin:kotlin-stdlib` (any Kotlin plugin/library) | Adds `kotlin/` metadata and `.kotlin_module` entries, violates pure Java 17, and breaks the APK budget check | Java 17 only: `java.util.concurrent.ExecutorService`, `android.os.Handler(Looper.getMainLooper())`, Java collections and concurrency utilities; no coroutines | `app/build.gradle.kts` Java 17; `scripts/check_apk_budget.sh` rejects Kotlin metadata |
| `io.coil-kt:coil` (Coil) | Kotlin image loader pulls `kotlin-stdlib` and usually OkHttp/network stack | Same framework pipeline as Glide: `ImageDecoder`, `Bitmap`, `Canvas`, `ColorMatrix`, bounded executor with explicit lifecycle cleanup | Live `WallpaperEngine`, `WallpaperMath`, `IconGrayscaleRenderer`, `WallpaperSectionView` |
| Shizuku / privileged bridge artifacts | Requires external privileged service, forbidden Play permissions, shell bridges, and AIDL; removed completely in v1.3.0 | Play-safe built-in settings intents in `SystemSettingsNavigator` (RoleManager `ROLE_HOME` request, Color Correction with resolve/try-catch fallbacks, Wallpaper & Style OEM shortcuts, Live Wallpaper picker, App Info, safe implicit IPS/Play intents) and static-render `MonoLiveWallpaperService` | `SystemSettingsNavigator`, `OemProfile`, `MonoLiveWallpaperService` |
| `androidx.annotation:annotation` as any dependency | Zero runtime dependencies; no annotation artifact is needed without Shizuku/AIDL | Remove annotations or use standard Java documentation; never add compileOnly/runtime annotation jars | `app/build.gradle.kts` dependency block |

## Zero-cost implementation patterns

- Custom cards and chips: `UiFactory.surfaceCard`, `UiFactory.roundedFill`,
  `UiFactory.roundedStroke`, `UiFactory.chip`, `UiFactory.styleChip`,
  `UiFactory.infoPill`, `UiFactory.cappedContentWidth`.
- Buttons and ripples: `UiFactory.primaryButton`, `UiFactory.secondaryButton`
  over platform `Button`, `GradientDrawable`, `ColorStateList`, `RippleDrawable`.
- Switches and sliders: `UiFactory.tintSwitch`, `UiFactory.tintSeekBar` over
  platform `Switch` and `SeekBar`.
- Pure math and logic: `ColorMath` owns Rec.601 luminance, hex parsing, and
  preview accent; `WallpaperMath` owns matrices, crop, sampling, noise, live
  color seeds, hint bitmask, and scrim clamp; `IconRenderMath` owns icon sizes,
  cache budget, FNV-1a shortcut ids, badge foreground, styles, shapes, and
  fallback initials; `AppCatalogFilter` owns alphabetical sort, search, bucket
  headers, and normalization; `AppFilterParser`,
  `IconKnockoutMath`, `AppCategorizer`, `CalcEvaluator`, `PinCrypto`,
  `HomeLayoutMath`, and `LauncherConfigModels` own XML parsing, knockout math,
  categories, calculator evaluation, PIN hashing/backoff, layout geometry, and
  JSON models. Keep these zero-Android pure-Java classes testable on the JVM.
- Launcher catalog and icons: `AppCatalog` queries MAIN/LAUNCHER via
  `ResolveInfoFlags.of` on API 33+ and the int overload on API 31-32, registers
  and unregisters `LauncherApps.Callback`, and launches explicit components;
  `ExternalIconPackLoader` queries declared theme intents and opens packs with
  `createPackageContext(pkg, 0)` (never `CONTEXT_INCLUDE_CODE`);
  `IconGrayscaleRenderer` renders off-main with the 3-tier frameless pipeline
  and a heap-budgeted `LruCache` (2 to 8 MB, heap/24), never recycling cached or
  attached bitmaps.
- Widgets: `WidgetHostController` wraps `AppWidgetHost` and
  `AppWidgetManager`; balanced `startListening()`/`stopListening()`, bind and
  configure flows, header widget slot, widget stacks, popup widgets, and leaked
  ID deletion on cancel/failure.
- Live wallpaper: `MonoLiveWallpaperService` is static-render only with
  `WallpaperColors` hints from `WallpaperMath.computeLiveWallpaperHints` and
  `notifyColorsChanged()` in try/catch; `WallpaperEngine` atomically writes the
  photo to app-private `live_bw_wallpaper.png` via temp plus rename and deletes
  it on clear. `WallpaperBlurHelper` blends API 31+ `RenderEffect` with guarded
  cross-window blur.
- Date/time, alarms, or concurrency needs: `AlarmManager.getNextAlarmClock`
  with `ACTION_NEXT_ALARM_CLOCK_CHANGED` (zero polling), `ExecutorService`,
  `Handler`, and Java 17 standard library, not coroutines or RxJava.

## Rejection and proof checklist

1. When a request names Material3, Compose, ViewPager2, XML layout, AppCompat,
   Glide, Coil, Gson, ExifInterface, Shizuku, or any new dependency, reject it
   in the first response and offer the replacement above.
2. Confirm `app/build.gradle.kts` has zero `implementation`, `api`, or
   `compileOnly` entries, `aidl = false`, and only the two allowed
   `testImplementation` lines (JUnit 4.13.2 and org.json 20240303).
3. Confirm no `res/layout*` directory exists in source (outside `.git` and build
   outputs), no `.aidl` files exist, XML stays within the allowlist, and zero
   icon-pack assets are bundled.
4. Run `.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh` from
   the repo root; require exit 0 and final lines `forbidden_deps=0` and
   `RESULT: PASS` with `apk_bytes` below 320000.
5. Run `.agents/skills/play-store-zero-priv-security/scripts/audit_play_safety.sh`
   default and with `--apk`; require exit 0 and `RESULT: PASS`.
6. Live v2.0.0 contains `ApiCapabilities`, `OemProfile`, `ColorMath`,
   `WallpaperMath`, `AppCatalogFilter`, `IconRenderMath`, `AppFilterParser`,
   `IconKnockoutMath`, `AppCategorizer`, `CalcEvaluator`, `PinCrypto`,
   `HomeLayoutMath`, `LauncherConfigModels`, `LauncherConfigStore`,
   `ExternalIconPackLoader`, `WidgetHostController`, `WallpaperBlurHelper`,
   `MonoPreferences`, `ThemeStyle`, `AppCatalog`, `IconGrayscaleRenderer`,
   `WallpaperEngine`, `ShortcutPinHelper`, `SystemSettingsNavigator`,
   `MainActivity`, `MonoHomeActivity`, `MonoLiveWallpaperService`,
   `SnapPageLayout`, `HomePageView`, `CategoryAppPageView`, `WidgetPageView`,
   `SearchCalcOverlayView`, and programmatic UI views; label only future work
   as planned.
