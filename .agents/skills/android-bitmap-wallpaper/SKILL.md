---
name: android-bitmap-wallpaper
description: Use for MonoUI B&W wallpaper converter work on gallery photos, ImageDecoder with ALLOCATOR_SOFTWARE, power-of-two setTargetSampleSize, ColorMatrix luminance recipes, bulk Bitmap.setPixels() procedural noise, single-thread ExecutorService decode/apply with Bitmap.recycle, and fixing decode 108MP photo without OOM or HARDWARE bitmap crash. Do NOT use for theme JSON/OEM compatibility, Shizuku IPC hardening, APK bloat or dependency policy, or final audit gates.
---

# Android Bitmap Wallpaper Pipeline

Read `references/color-matrix-math.md` before editing or authoring any
ColorMatrix constant, center-crop calculation, power-of-two sampling loop, or
procedural noise generator. It is the normative math contract for the live
v1.2.0 Wallpaper Studio code.

## Live repo ground truth (v1.2.0)

- Live Wallpaper Studio: `app/src/main/java/com/monoui/app/core/WallpaperEngine.java`
  runs gallery decode/filter/apply and zero-asset procedural generation
  (`PURE_AMOLED`, `MINIMAL_GRID`, `MONO_NOISE`, `VIGNETTE_SLATE`) on one
  single-thread executor, targets `BOTH`/`HOME`/`LOCK` via
  `WallpaperManager.setBitmap(bitmap, null, true, flags)`, and posts previews
  and apply results through `Handler(Looper.getMainLooper())`.
  `app/src/main/java/com/monoui/app/core/WallpaperMath.java` owns the pure
  Rec.601 matrices, crop rect (`left, top, right, bottom`), downsample factor,
  target bounds, and deterministic noise; `WallpaperMathTest` locks them.
  `app/src/main/java/com/monoui/app/ui/WallpaperSectionView.java` exposes the
  picker, filters, procedural swatches, target chips, and guarded Apply button;
  `app/src/main/java/com/monoui/app/ui/PreviewCard.java` draws the cached
  backdrop bitmap behind the preview controls. `MainActivity.onDestroy()`
  shuts the executor down and clears/recycles the cached preview bitmap.
- Live theme write path: `MainActivity` calls `ThemeEngine.applyTheme`, which
  captures the first-run backup with `PresetStore.saveBackupIfAbsent` and
  merges the setting through `ThemeJsonMerger.mergeForApi(..., sdkInt)`.
- `app/src/main/java/com/monoui/app/core/ThemeJsonMerger.java` defines
  `ThemeJsonMerger.KEY_COLOR_SOURCE` as
  `"android.theme.customization.color_source"`. Its merge paths write
  `"preset"` and preserve every unrelated OEM key; the four managed color keys
  are `system_palette`, `accent_color`, `theme_style`, and `color_source`.
- `app/src/main/java/com/monoui/app/core/ThemeEngine.java` owns
  `SETTING_KEY = "theme_customization_overlay_packages"`. Never bypass it with
  direct `Settings.Secure` writes from wallpaper code.
- `app/src/main/java/com/monoui/app/core/ColorMath.java` uses Rec.601 weights:
  0.299 red, 0.587 green, 0.114 blue, rounded and clamped to 0..255.
- Live build is Java 17, minSdk 31, targetSdk 36, framework-only UI, no XML
  layouts, and dependency-frozen. Do not add Glide, Coil, exifinterface,
  Material, Compose, or Kotlin.

## Mandatory rules

### 1. Threading and lifecycle isolation

- Never decode a bitmap, run a pixel loop, or call
  `WallpaperManager.setBitmap()` on the UI thread.
- Own one single-thread `ExecutorService` per Activity or controller, created
  lazily and shut down in `onDestroy()` with `shutdownNow()`, clearing the
  field and rejecting new work afterward.
- Submit decode, ColorMatrix rendering, noise generation, and wallpaper apply
  as one background job. Run `WallpaperManager.setBitmap()` on that executor
  too; it writes storage and can stall.
- Deliver results to UI only through main-thread callbacks guarded with
  `if (!isFinishing() && !isDestroyed()) { ... }`.
- Never touch destroyed views and never leak an Activity through a queued
  callback after `onDestroy()`.

### 2. OOM-proof decode with ImageDecoder

- Use `ImageDecoder.createSource(contentResolver, uri)` and
  `ImageDecoder.decodeBitmap(source, listener)` only.
- In `onHeaderDecoded`, always call
  `decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE)`,
  `decoder.setMutableRequired(true)`, and `decoder.setTargetSampleSize(sample)`
  before decode. `ImageDecoder.decodeBitmap` is immutable by default, and
  `ALLOCATOR_DEFAULT` may allocate a `Config.HARDWARE` bitmap. Set
  `ALLOCATOR_SOFTWARE` explicitly; decode remains immutable unless
  `setMutableRequired(true)` is set (or you allocate a mutable `ARGB_8888`
  destination). `getPixels()` can read an immutable software bitmap, but
  `setPixels()` and pixel writes throw `IllegalStateException` unless the
  software bitmap is mutable.
- HARDWARE bitmaps reject `getPixels()`, `setPixels()`, and pixel access with
  `IllegalStateException`, and can change allocator defaults. Never permit the
  default allocator to choose them.
- Compute `sample` from header bounds before decoding as a power of two
  (1, 2, 4, 8, 16, and so on): the smallest value keeping the capped long edge
  within the target cap. Use the exact algorithm in
  `references/color-matrix-math.md`.
- Never call `BitmapFactory.decodeStream`, never decode a 108MP source at full
  resolution first, and never allocate an intermediate full-size copy before
  sampling.
- After decode, assert the bitmap is software-backed, mutable (`isMutable()`),
  and its long edge fits the cap; fail closed with an error message instead of
  allocating oversized output.
- Live `WallpaperEngine.decodeSoftwareBitmap` applies the 3840px long-edge
  safety cap plus a 1024px preview cap for thumbnail decode, always requests
  `ALLOCATOR_SOFTWARE` and `setMutableRequired(true)`, and rejects HARDWARE or
  immutable/failed bitmaps.

### 3. Bulk pixel work and procedural noise

- Read pixels in one `Bitmap.getPixels()` call into an `int[]`, transform the
  array, and write back in one bulk `Bitmap.setPixels()` call. Avoid repeated
  `setPixel()` and per-pixel `Canvas` draw calls.
- For procedural noise, fill one opaque ARGB `int[]` and call `setPixels`
  once. Follow the deterministic xorshift32 constraints in the reference:
  nonzero 32-bit seed, 13/17/5 shifts, byte `x & 0xFF`, opaque alpha, and
  identical seed produces an identical bitmap.
- Keep noise generation on the same single-thread executor. Never seed from
  `System.nanoTime()` unless the seed is persisted for reproducibility.

### 4. Exact ColorMatrix recipes

- Apply one exact 4x5 `ColorMatrix` from `references/color-matrix-math.md`
  using a `Paint` with `ColorMatrixColorFilter` or a software `Canvas` pass.
- Use the exact constants and rows: TRUE_GRAYSCALE, NOIR_HIGH_CONTRAST,
  OLED_DIMMED, SOFT_MATTE. Do not invent ad-hoc luminance, contrast, or tint
  constants.
- Preserve alpha with the alpha row `[0, 0, 0, 1, 0]` in all four recipes.
- Rec.601 luminance is `L = 0.299R + 0.587G + 0.114B`. Match live `ColorMath`
  weights and clamp output channels to 0..255 on draw.

### 5. Geometry: phone portrait versus tablet/foldable

- Determine device class from `Configuration.smallestScreenWidthDp >= 600`.
- On phones (smallest width below 600dp), normalize output to a portrait
  wallpaper frame: height greater than width, matching the display aspect, even
  when applied while temporarily rotated to landscape.
- On tablets and foldables at 600dp or wider, preserve the source's natural
  bounds/aspect and cap the long edge at 3840px; never stretch. Live
  `WallpaperMath.computeTargetWallpaperBounds` implements this with a
  1080x2400 fallback for invalid window bounds.
- Compute center-crop with the reference invariants: `scale` is the maximum of
  width and height scale factors; wider sources crop X, taller sources crop Y;
  use long integer math and clamp to source bounds. Never upscale past source
  bounds unless portrait phone normalization explicitly requires it.

### 6. Memory and recycle discipline

- Wrap every bitmap decode/transform in a guaranteed release path such as
  `try { ... } finally { bitmap.recycle(); }` for each owned bitmap.
- Recycle intermediate source and stage bitmaps on the background thread after
  the final copy or `WallpaperManager.setBitmap()` call completes.
- If a bitmap is attached to a view, detach or replace the drawable before
  recycling. Never recycle a bitmap still owned by a visible `ImageView`.
- Null bitmap fields after recycle and keep references only for the in-flight
  job.

### 7. Double-tap Apply locking

- Guard Apply with a single in-flight job: disable the Apply button on start
  and use an atomic guard such as
  `AtomicBoolean.compareAndSet(false, true)` before submitting.
- If the guard fails, ignore the tap without queuing a second job.
- Re-enable the button and reset the guard in `finally` after posting the
  completion callback to the main thread.
- Never allocate a new ExecutorService per tap and never leave the button
  disabled after a failure.

### 8. Theme and color_source integrity

- Wallpaper updates must not clobber theme settings. Never write
  `Settings.Secure` `theme_customization_overlay_packages` directly from
  wallpaper code.
- Live `ThemeEngine.applyTheme` writes through `ThemeJsonMerger.mergeForApi`
  using `Build.VERSION.SDK_INT`, sets `KEY_COLOR_SOURCE` to `"preset"`, and
  preserves unrelated keys. `WallpaperEngine` never touches
  `theme_customization_overlay_packages`; any future theme touch must route
  through the merger/engine path and must not clobber managed keys or
  `color_source`.
- Verify after every wallpaper update that the live setting JSON still has
  `"android.theme.customization.color_source": "preset"` and unrelated keys
  survive. Keep the tiered `ThemeJsonMergerTest` coverage and `verify_device.sh`
  preservation check; never weaken them.
- Do not change the `ThemeEngine.applyTheme`, `ThemeJsonMerger.merge`, or
  `ThemeJsonMerger.mergeForApi` contracts to accommodate wallpaper code.

### 9. Verification gate

JDK 17 is required. `run_full_gate.sh` auto-detects JDK 17; for direct
`./gradlew` commands export it first (adjust the path if your JDK 17 lives
elsewhere):

```bash
export JAVA_HOME="$HOME/.local/opt/jdk17"
export PATH="$JAVA_HOME/bin:$PATH"
java -version                # must report 17.x
./gradlew testDebugUnitTest --console=plain
./gradlew lintRelease --console=plain
./gradlew assembleRelease --console=plain
.agents/skills/adversarial-android-review/scripts/run_full_gate.sh
```

- Pass criteria: unit tests stay at or above the 44-test v1.1 floor (102 tests
  live at v1.2.0), lint remains 0 errors / 0 warnings, release APK stays under
  200000 bytes (v1.2.0 baseline 143056), and the full gate exits 0 with passing
  budget and IPC audit results.
- For any logic defect found in Wallpaper Studio, write the failing regression
  test first, then fix the root cause; use
  `.agents/skills/adversarial-android-review/SKILL.md` before tagging v1.2.0.

## Forbidden shortcuts

- Main-thread decode, main-thread `WallpaperManager.setBitmap()`, or
  main-thread pixel loops.
- `BitmapFactory` full-resolution decode, HARDWARE allocator, per-pixel
  `setPixel()` loops, or unbounded `int[]` allocation without sampling.
- Skipping `recycle()` on any intermediate bitmap or leaking an Activity
  through a non-static callback after `onDestroy()`.
- Reimplementing theme JSON writes, dropping `"color_source": "preset"`, or
  dropping unrelated OEM keys.
- Adding image libraries or XML layouts to dodge framework bitmap work.
