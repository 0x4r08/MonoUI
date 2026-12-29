# Forbidden Dependencies and Framework Replacements

MonoUI (`com.monoui.app`) ships pure Java 17 against the Android Framework SDK. The live `app/build.gradle.kts` is the source of truth:

- Runtime `implementation`: only `dev.rikka.shizuku:api:13.1.5` and `dev.rikka.shizuku:provider:13.1.5`. Their resolved runtime graph is `androidx.annotation:annotation:1.3.0`, `dev.rikka.shizuku:aidl:13.1.5`, and `dev.rikka.shizuku:shared:13.1.5`.
- `compileOnly`: `androidx.annotation:annotation:1.3.0` (Shizuku annotations only; never `implementation` and never upgraded to a Kotlin-based release).
- `testImplementation`: `junit:junit:4.13.2` and `org.json:json:20240303` (test JVM only; never shipped in the APK). Android supplies `org.json` at runtime.
- Live tests: 101 tests across `app/src/test/java/com/monoui/app/core/` (`ColorMathTest`, `ThemeJsonMergerTest`, `ApiCapabilitiesTest`, `OemProfileTest`, `WallpaperMathTest`, `IconCommandParserTest`, `CommandRunnerTest`); release APK v1.2.0 baseline 143196 bytes, ceiling 200000 bytes.
- No `androidx.appcompat`, `androidx.activity`, `androidx.exifinterface`, `com.google.android.material`, `kotlin-stdlib`, `glide`, `coil`, or `gson` may be added in any configuration that ships.

## Replacement map

| Tempting dependency | Why it is rejected in MonoUI | Built-in Android Framework replacement | Live MonoUI anchor |
| :--- | :--- | :--- | :--- |
| `androidx.appcompat:appcompat` | Large resource/theme/lifecycle graph and XML-first styling; violates zero-bloat and programmatic UI rules | `android.app.Activity` with platform `android:Theme.DeviceDefault.DayNight` in `app/src/main/res/values/themes.xml` plus `windowActionBar=false` and `windowNoTitle=true`; build widgets with `LinearLayout`, `FrameLayout`, `ScrollView`, `HorizontalScrollView` | `MainActivity extends Activity`; `UiFactory`; `app/src/main/res/values/themes.xml` |
| `androidx.activity` | Activity Result/back-press extras are unnecessary for one Activity and add dex/APK bytes | Framework `Activity.startActivityForResult(Intent, int)` with `onActivityResult(int, int, Intent)` (or plain framework Activity result APIs). Live photo picking uses `MediaStore.ACTION_PICK_IMAGES` on API 33+ via `ApiCapabilities.supportsSystemPhotoPicker` and `Intent.ACTION_OPEN_DOCUMENT` on API 31-32 | `MainActivity.launchPhotoPicker` and `onActivityResult`; `WallpaperSectionView` |
| `androidx.exifinterface` | Duplicate EXIF parser in an extra artifact; the platform class is already present at minSdk 31 | `android.media.ExifInterface` for orientation metadata; `android.graphics.ImageDecoder` for orientation-aware decoding with `ALLOCATOR_SOFTWARE`, `setMutableRequired(true)`, and power-of-two `setTargetSampleSize` | Live `WallpaperEngine` gallery decode pipeline |
| `com.google.code.gson:gson` | Reflection, extra dex, and duplicate JSON stack; `org.json` already ships in Android | `org.json.JSONObject` and `org.json.JSONArray` for small settings payloads, or `android.util.JsonReader`/`JsonWriter` for streaming. Keep `org.json:json:20240303` test-only because JVM unit tests lack Android's implementation | `ThemeJsonMerger`, `ThemeEngine`, `ThemeJsonMergerTest` |
| `com.github.bumptech.glide:glide` | Image loader, disk/memory caches, and dependency graph that conflicts with offline, zero-bloat, and no-INTERNET goals | `ImageDecoder.createSource` plus `ImageDecoder.decodeBitmap` in software allocator, `Bitmap` with `Canvas` and `ColorMatrix`, and one `ExecutorService` shut down in `onDestroy`; recycle in `finally` | Live `WallpaperEngine`, `WallpaperMath`, `WallpaperSectionView` |
| `com.google.android.material:material` | Material3/Compose component library and XML theme dependencies; immediate rejection | Platform widgets (`Button`, `Switch`, `SeekBar`, `TextView`, `EditText`, `LinearLayout`, `LinearLayout.LayoutParams`) styled with `GradientDrawable`, `ColorStateList`, `RippleDrawable`, and `UiFactory` helpers | `UiFactory`, `PreviewCard`, `MainActivity` |
| `org.jetbrains.kotlin:kotlin-stdlib` (any Kotlin plugin/library) | Adds `kotlin/` metadata and `.kotlin_module` entries, violates pure Java 17, and breaks the APK budget check | Java 17 only: `java.util.concurrent.ExecutorService`, `android.os.Handler(Looper.getMainLooper())`, Java collections and concurrency utilities; no coroutines | `app/build.gradle.kts` Java 17; `scripts/check_apk_budget.sh` rejects Kotlin metadata |
| `io.coil-kt:coil` (Coil) | Kotlin image loader pulls `kotlin-stdlib` and usually OkHttp/network stack | Same framework pipeline as Glide: `ImageDecoder`, `Bitmap`, `Canvas`, `ColorMatrix`, single-thread executor with explicit lifecycle cleanup | Live `WallpaperEngine`, `WallpaperMath`, `WallpaperSectionView` |
| `androidx.annotation:annotation` as `implementation` or newer version | Runtime copy is wasted bytes; newer releases are Kotlin-based and introduce `kotlin-stdlib` metadata | Keep only `compileOnly("androidx.annotation:annotation:1.3.0")` as pinned in the live build file; do not promote or upgrade it | `app/build.gradle.kts` comments and dependency block |

## Zero-cost implementation patterns

- Custom cards and chips: `UiFactory.surfaceCard`, `UiFactory.roundedFill`, `UiFactory.roundedStroke`, `UiFactory.chip`, `UiFactory.styleChip`, `UiFactory.infoPill`, `UiFactory.cappedContentWidth`.
- Buttons and ripples: `UiFactory.primaryButton`, `UiFactory.secondaryButton` over platform `Button`, `GradientDrawable`, `ColorStateList`, `RippleDrawable`.
- Switches and sliders: `UiFactory.tintSwitch`, `UiFactory.tintSeekBar` over platform `Switch` and `SeekBar`.
- Settings JSON: `ThemeJsonMerger.mergeForApi` writes tier-appropriate keys (`system_palette` plus `accent_color` on API 31-32 without `theme_style`; `system_palette` plus effective `theme_style` on API 33+, removing legacy `accent_color`) and preserves unknown OEM keys. The 4-arg `merge` signature stays for compatibility. Across the API the four managed color keys are `system_palette`, `accent_color`, `theme_style`, and `color_source` (`preset`). `restoreBackup` preserves backup values verbatim and bumps only the timestamp; `stripColorKeys` removes all four managed color keys and bumps the timestamp while preserving unknown keys; `extractPalette` and `extractStyle` are read-only extractors.
- Preview color: `ColorMath` computes luminance gray, Spritz blending, and direct RGB using pure Java; preview draws through `PreviewCard` on `Canvas` over the selected `WallpaperEngine` backdrop bitmap.
- Date/time or concurrency needs: `ExecutorService`, `Handler`, and Java 17 standard library, not coroutines or RxJava.

## Rejection and proof checklist

1. When a request names Material3, Compose, XML layout, AppCompat, Glide, Coil, Gson, ExifInterface, or any new dependency, reject it in the first response and offer the replacement above.
2. Confirm `app/build.gradle.kts` still has only the two Shizuku runtime dependencies, compileOnly annotation 1.3.0, and the two test dependencies.
3. Confirm no `res/layout*` directory exists in source (outside `.git` and build outputs).
4. Run `.agents/skills/monoui-zero-bloat-java/scripts/check_apk_budget.sh` from the repo root; require exit 0 and final lines `forbidden_deps=0` and `RESULT: PASS`.
5. Live v1.2.0 contains the pure `ApiCapabilities`, `OemProfile`, `WallpaperMath`, and `IconCommandParser` classes plus the Wallpaper Studio, photo picker, B&W icon controller, and `CommandRunner`; keep future changes labeled accurately as live or planned.
