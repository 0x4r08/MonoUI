---
name: android-bitmap-wallpaper
description: Use for MonoUI B&W wallpaper converter work on gallery photos, ImageDecoder with ALLOCATOR_SOFTWARE, power-of-two setTargetSampleSize, ColorMatrix luminance recipes, bulk Bitmap.setPixels() procedural noise, off-main icon grayscale renderer with LruCache and no recycle crash, live wallpaper color seeds with WallpaperColors hints and static rendering, single-thread ExecutorService decode/apply with Bitmap.recycle, and fixing decode 108MP photo without OOM or HARDWARE bitmap crash. Do NOT use for theme JSON or OEM compatibility policy, Play Store permission audits, APK bloat or dependency policy, or final audit gates.
---

# Android Bitmap, Icon, and Live Wallpaper Pipeline

Read `references/color-matrix-math.md` before editing or authoring any
ColorMatrix constant, center-crop calculation, power-of-two sampling loop,
procedural noise generator, icon grayscale renderer, or live wallpaper color
seed. It is the normative math contract for the live v1.3.0 code.

## Live repo ground truth (v1.3.0)

- Live Wallpaper Studio:
  `app/src/main/java/com/monoui/app/core/WallpaperEngine.java` runs gallery
  decode/filter/apply and zero-asset procedural generation (`PURE_AMOLED`,
  `MINIMAL_GRID`, `MONO_NOISE`, `VIGNETTE_SLATE`) on one single-thread executor,
  targets `BOTH`/`HOME`/`LOCK` via `WallpaperManager.setBitmap(bitmap, null, true, flags)`,
  and posts previews/apply results through `Handler(Looper.getMainLooper())`.
  It also saves the filtered photo atomically for the live wallpaper service:
  compress to app-private `live_bw_wallpaper.png.tmp`, fsync best-effort, then
  `Files.move(..., REPLACE_EXISTING, ATOMIC_MOVE)` with non-atomic fallback to
  `live_bw_wallpaper.png`; `clearLiveWallpaperPhoto` deletes target and temp and
  switches preferences back to procedural mode.
  `app/src/main/java/com/monoui/app/core/WallpaperMath.java` owns the pure
  Rec.601 matrices, crop rect (`left, top, right, bottom`), downsample factor,
  target bounds, deterministic noise, `LiveColorSeed`, hint bitmask, and scrim
  clamp; `app/src/main/java/com/monoui/app/core/ColorMath.java` uses Rec.601
  weights 0.299/0.587/0.114 rounded and clamped to 0..255; `WallpaperMathTest`
  locks them.
- Live live wallpaper: `MonoLiveWallpaperService` (under
  `app/src/main/java/com/monoui/app/wallpaper/`) is a battery-safe static
  renderer with zero polling or animation loops. It decodes selected
  `LiveColorSeed` values or the app-private PNG off-main, draws once, exposes
  custom `WallpaperColors` via `onComputeColors()` with hint bitmask
  `HINT_SUPPORTS_DARK_TEXT = 1` or `HINT_SUPPORTS_DARK_THEME = 2`, calls
  `notifyColorsChanged()` inside try/catch, and always unlocks the Canvas and
  recycles temporary bitmaps in `finally`.
- Live icon pipeline: `app/src/main/java/com/monoui/app/core/IconGrayscaleRenderer.java`
  renders installed app icons as uniform grayscale tiles off-main on one
  executor with a heap-budgeted `LruCache` (2 to 8 MB, `maxHeap / 24`), uses
  `ColorMatrix`, never recycles cached or view-attached bitmaps, evicts on
  `onTrimMemory`/shutdown, and its static `renderForShortcut` requires a
  background thread. `IconRenderMath` owns sizing 48 to 192px, cache byte
  budget, FNV-1a shortcut id (`mono_pin_` prefix plus 8 hex, max 64 chars),
  badge foreground via `ColorMath`, and Unicode-safe fallback initials; styles
  are `MONO_LIGHT`, `MONO_DARK`, `MONO_NOIR`, and `TEXT_ONLY`.
- `app/src/main/java/com/monoui/app/ui/WallpaperSectionView.java` exposes the
  picker, filters, procedural swatches, target chips, and guarded Apply button;
  `app/src/main/java/com/monoui/app/ui/PreviewCard.java` draws the cached
  backdrop bitmap behind preview controls. Clear bindings before recycling;
  `MainActivity.onDestroy()` shuts engines down and clears/recycles cached
  preview bitmaps.
- Wallpaper and icon code never writes System settings or theme JSON. v1.3.0
  is zero-privilege: no `Settings.Secure` writes, no privileged settings
  permission, no Shizuku, no shell commands, no AIDL.
- Live build is Java 17, minSdk 31, targetSdk 36, zero runtime dependencies,
  framework-only UI, no XML layouts, and zero bundled raster wallpapers. Do not
  add Glide, Coil, exifinterface, Material, Compose, or Kotlin.

## Mandatory rules

### 1. Threading and lifecycle isolation

- Never decode a bitmap, run a pixel loop, render an icon tile, or call
  `WallpaperManager.setBitmap()` on the UI thread.
- Own one single-thread `ExecutorService` per Activity/controller, created
  lazily and shut down in `onDestroy()` with `shutdownNow()`, clearing the field
  and rejecting new work afterward. `WallpaperEngine.shutdown()`,
  `IconGrayscaleRenderer.shutdown()`, `AppCatalog.destroy()`, and
  `MonoLiveWallpaperService` cleanup must leave no queued callback touching a
  destroyed view.
- Submit decode, ColorMatrix rendering, noise generation, live photo export, and
  wallpaper apply as one background job. Run `WallpaperManager.setBitmap()` on
  that executor too; it writes storage and can stall.
- Deliver results to UI only through main-thread callbacks guarded with
  `if (!isFinishing() && !isDestroyed()) { ... }`; `IconGrayscaleRenderer`
  guards callbacks with its destroyed flag and main handler.
- Never leak an Activity through a queued callback after `onDestroy()`.

### 2. OOM-proof decode with ImageDecoder

- Use `ImageDecoder.createSource(contentResolver, uri)` or
  `ImageDecoder.createSource(file)` and `ImageDecoder.decodeBitmap(source, listener)`
  only.
- In `onHeaderDecoded`, always call
  `decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE)`,
  `decoder.setMutableRequired(true)`, and `decoder.setTargetSampleSize(sample)`
  before decode. `ImageDecoder.decodeBitmap` is immutable by default, and
  `ALLOCATOR_DEFAULT` may allocate a `Config.HARDWARE` bitmap. Set
  `ALLOCATOR_SOFTWARE` explicitly; decode remains immutable unless
  `setMutableRequired(true)` is set. `getPixels()` can read an immutable software
  bitmap, but `setPixels()` and pixel writes throw `IllegalStateException` unless
  the software bitmap is mutable.
- HARDWARE bitmaps reject `getPixels()`, `setPixels()`, and pixel access with
  `IllegalStateException`. Never permit the default allocator to choose them.
- Compute `sample` from header bounds before decoding as a power of two
  (1, 2, 4, 8, 16, and so on): the smallest value keeping the capped long edge
  within the target cap. Use the exact algorithm in
  `references/color-matrix-math.md`.
- Never call `BitmapFactory.decodeStream`, never decode a 108MP source at full
  resolution first, and never allocate an intermediate full-size copy before
  sampling.
- After decode, assert the bitmap is software-backed, mutable (`isMutable()`),
  and its long edge fits the cap; fail closed with an IOException instead of
  allocating oversized output. Live `WallpaperEngine.decodeSoftwareBitmap` and
  `decodeLiveWallpaperFile` apply the 3840px safety cap plus a 1024px preview cap
  for thumbnail decode, request `ALLOCATOR_SOFTWARE` and
  `setMutableRequired(true)`, and recycle/reject HARDWARE or immutable failures.

### 3. Bulk pixel work and procedural noise

- Read pixels in one `Bitmap.getPixels()` call into an `int[]`, transform the
  array, and write back in one bulk `Bitmap.setPixels()` call. Avoid repeated
  `setPixel()` and per-pixel `Canvas` draw calls.
- For procedural noise, fill one opaque ARGB `int[]` and call `setPixels` once.
  Follow the deterministic xorshift32 constraints in the reference: nonzero
  32-bit seed, 13/17/5 shifts, byte `x & 0xFF`, opaque alpha, and identical seed
  produces an identical bitmap.
- Keep noise generation on the same single-thread executor. Never seed from
  `System.nanoTime()` unless the seed is persisted for reproducibility.

### 4. Exact ColorMatrix recipes

- Apply one exact 4x5 `ColorMatrix` from `references/color-matrix-math.md` using
  a `Paint` with `ColorMatrixColorFilter` or a software `Canvas` pass.
- Use the exact constants and rows: TRUE_GRAYSCALE, NOIR_HIGH_CONTRAST,
  OLED_DIMMED, SOFT_MATTE. Do not invent ad-hoc luminance, contrast, or tint
  constants.
- Preserve alpha with the alpha row `[0, 0, 0, 1, 0]` in all four recipes.
- Rec.601 luminance is `L = 0.299R + 0.587G + 0.114B`. Match live `ColorMath`
  weights and clamp output channels to 0..255 on draw. Icon tiles reuse the same
  matrix arrays through `WallpaperMath.buildGrayscaleColorMatrix`.

### 5. Geometry: phone portrait versus tablet/foldable

- Determine device class from `Configuration.smallestScreenWidthDp >= 600`.
- On phones (smallest width below 600dp), normalize output to a portrait
  wallpaper frame: height greater than width, matching the display aspect, even
  when applied while temporarily rotated to landscape.
- On tablets and foldables at 600dp or wider, preserve the source's natural
  bounds/aspect and cap the long edge at 3840px; never stretch. Live
  `WallpaperMath.computeTargetWallpaperBounds` implements this with a 1080x2400
  fallback for invalid window bounds.
- Compute center-crop with the reference invariants: `scale` is the maximum of
  width and height scale factors; wider sources crop X, taller sources crop Y;
  use long integer math and clamp to source bounds. Never upscale past source
  bounds unless portrait phone normalization explicitly requires it.

### 6. Memory, recycle, and icon cache discipline

- Wrap every owned bitmap decode/transform in a guaranteed release path such as
  `try { ... } finally { bitmap.recycle(); }`.
- Recycle intermediate source and stage bitmaps on the background thread after
  the final copy, atomic PNG export, or `WallpaperManager.setBitmap()` call
  completes. Keep `Canvas.unlockCanvasAndPost`/unlock in `finally` in the live
  wallpaper service even on draw failure.
- If a bitmap is attached to a view, detach or replace the drawable before
  recycling. Never recycle a bitmap still owned by a visible `ImageView`.
- `IconGrayscaleRenderer` owns a heap-budgeted `LruCache` using 4 bytes per
  ARGB pixel: budget is `maxHeap / 24` clamped to 2 MB..8 MB; clear view
  bindings before evicting; never recycle cached entries while displayed; evict
  on `onTrimMemory`/UI-hidden/critical and `shutdown()`. `renderForShortcut`
  returns a caller-owned fresh bitmap and must reject calls on the main looper.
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
  disabled after a failure. Shortcut pinning and other one-shot icon actions use
  equivalent fail-closed handling.

### 8. Live wallpaper seeds, hints, and static rendering

- `WallpaperMath.LiveColorSeed` values: `PURE_DARK` primary `0xFF000000`,
  secondary `0xFF1A1A1A`, tertiary `0xFF404040`, dark background true;
  `SOFT_SLATE` `0xFF3E4A59`, `0xFF20262E`, `0xFF6B7C93`, dark true; `WARM_ASH`
  `0xFF4F4A45`, `0xFF24211E`, `0xFF8C8279`, dark true; `MONO_LIGHT`
  `0xFFE5E5E5`, `0xFFBDBDBD`, `0xFF757575`, dark false. Null/unknown names fall
  back to `PURE_DARK`.
- `computeLiveWallpaperHints(darkBackground)` returns
  `HINT_SUPPORTS_DARK_TEXT = 1` for light backgrounds and
  `HINT_SUPPORTS_DARK_THEME = 2` for dark backgrounds. `clampScrimAlpha(percent)`
  clamps 0..85 percent and rounds to ARGB black alpha 0..217.
- `MonoLiveWallpaperService` renders only when created or when preferences
  notify a change; zero frame loops, zero `Handler.postDelayed` polling, zero
  foreground service. Decode/render off-main, recycle temp bitmaps in
  `finally`, and catch failures around `WallpaperColors`/`notifyColorsChanged`.

### 9. No theme settings writes and verification gate

- Wallpaper and icon updates must not touch System settings or theme JSON.
  v1.3.0 has zero privileged settings permissions and never writes
  `theme_customization_overlay_packages`; verify with the Play audit instead of
  theme backup/restore checks.
- JDK 17 is required. `run_full_gate.sh` auto-detects JDK 17; for direct
  `./gradlew` commands export it first:

```bash
export JAVA_HOME="$HOME/.local/opt/jdk17"
export PATH="$JAVA_HOME/bin:$PATH"
java -version                # must report 17.x
./gradlew testDebugUnitTest --console=plain
./gradlew lintRelease --console=plain
./gradlew assembleRelease --console=plain
./gradlew bundleRelease --console=plain
.agents/skills/adversarial-android-review/scripts/run_full_gate.sh
```

- Pass criteria: 75 unit tests across six suites pass with 0 skipped (the
  44-test v1.1 floor is exceeded), lint remains 0 errors / 0 warnings, release
  APK stays strictly below 180000 bytes, release AAB builds, and the full gate
  exits 0 with passing budget and Play safety audit results.
- For any logic defect found in Wallpaper Studio, icon rendering, or live
  wallpaper math, write the failing regression test first, then fix the root
  cause; use `.agents/skills/adversarial-android-review/SKILL.md` before tagging
  v1.3.0.

## Forbidden shortcuts

- Main-thread decode, main-thread `WallpaperManager.setBitmap()`, main-thread
  icon rendering, or main-thread pixel loops.
- `BitmapFactory` full-resolution decode, HARDWARE allocator, per-pixel
  `setPixel()` loops, or unbounded `int[]` allocation without sampling.
- Skipping `recycle()` on any owned intermediate bitmap, missing Canvas unlock
  in `finally`, or leaking an Activity through a non-static callback after
  `onDestroy()`.
- Recycling cached or view-attached icon bitmaps, or polling/animation loops in
  `MonoLiveWallpaperService`.
- Restoring privileged settings writes, theme JSON writes, or shell execution
  for wallpapers or icons.
- Adding image libraries, Kotlin, XML layouts, or bundled raster wallpapers to
  dodge framework bitmap work.
