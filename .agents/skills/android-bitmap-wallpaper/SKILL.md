---
name: android-bitmap-wallpaper
description: "Use for MonoUI B&W wallpaper converter work on gallery photos, ImageDecoder with ALLOCATOR_SOFTWARE, power-of-two setTargetSampleSize, ColorMatrix luminance recipes, bulk Bitmap.setPixels() procedural noise, 3-tier transparent icon pipeline, external icon pack loader with createPackageContext and appfilter.xml including Icon Pack Studio, knockout flood-fill frameless icons with optical bounding box and getMonochrome SRC_IN tint, off-main icon grayscale renderer with LruCache and no recycle crash, live wallpaper color seeds with WallpaperColors hints and static rendering, single-thread ExecutorService decode/apply with Bitmap.recycle, and fixing decode 108MP photo without OOM or HARDWARE bitmap crash. Do NOT use for theme JSON or OEM compatibility policy, Play Store permission audits, APK bloat or dependency policy, or final audit gates."
---

# Android Bitmap, Icon, and Live Wallpaper Pipeline

Read `references/color-matrix-math.md` before editing any ColorMatrix constant,
center-crop calculation, sampling loop, noise generator, 3-tier icon renderer,
knockout helper, icon pack loader, or live wallpaper color seed. It is the
normative math contract for the live v2.0.0 code.

## Live repo ground truth (v2.0.0)

- Gallery/Studio: `WallpaperEngine` decodes gallery photos with software
  `ImageDecoder`, applies one of the four Rec.601 `ColorMatrix` recipes,
  generates zero-asset procedural AMOLED styles (`PURE_AMOLED`, `MINIMAL_GRID`,
  `MONO_NOISE`, `VIGNETTE_SLATE`), applies `BOTH`/`HOME`/`LOCK` through
  `WallpaperManager.setBitmap(bitmap, null, true, flags)` on one single-thread
  executor, and posts results via `Handler(Looper.getMainLooper())`. It saves
  the filtered photo atomically for the live wallpaper service: compress to
  app-private `live_bw_wallpaper.png.tmp`, fsync best-effort, then
  `Files.move(..., REPLACE_EXISTING, ATOMIC_MOVE)` with fallback; clear deletes
  target and temp. `WallpaperMath` owns matrices, crop, downsample, bounds,
  noise, `LiveColorSeed`, hints, and scrim clamp; `ColorMath` owns Rec.601
  luminance 0.299/0.587/0.114 rounded and clamped to 0..255.
- Live wallpaper: `MonoLiveWallpaperService` is a battery-safe static renderer
  with zero polling/animation loops. It decodes the selected seed or app-private
  PNG off-main, draws once, exposes `WallpaperColors` from `onComputeColors()`
  with `HINT_SUPPORTS_DARK_TEXT = 1` or `HINT_SUPPORTS_DARK_THEME = 2`, calls
  `notifyColorsChanged()` in try/catch, and unlocks Canvas plus recycles temp
  bitmaps in `finally`.
- 3-tier icon pipeline: `ExternalIconPackLoader` (Tier 1) discovers installed
  packs through declared theme intent queries, loads `appfilter.xml` from
  `res/xml/` (XmlPullParser + `AppFilterParser.AppFilterBuilder`), `res/raw/`,
  or `assets/`, handles `iconback`/`iconmask`/`iconupon`/`scale` fallback and
  dynamic calendar day icons, and opens packs with `createPackageContext(pkg, 0)`
  (NEVER `CONTEXT_INCLUDE_CODE`). `IconGrayscaleRenderer` runs Tier 1, else
  Tier 2 on API 33+ (`AdaptiveIconDrawable.getMonochrome()` only, background
  discarded, optical crop, `PorterDuff.Mode.SRC_IN` tint), else Tier 3
  (foreground/legacy iterative flood-fill knockout with `IconKnockoutMath`,
  luminance-to-monochrome glyph, optical bounding box and draw scale) on a
  bounded executor (2 threads, shutdown on destroy) with a heap-budgeted
  `LruCache` (2..8 MB, `maxHeap / 24`). `LEGACY_BOXED` soft plate is explicit
  opt-in. `IconRenderMath` owns `IconVisualStyle` values `FRAMELESS_AUTO`
  (default), `EXTERNAL_PACK`, `NOIR_GLYPH`, `LEGACY_BOXED`, `TEXT_ONLY`,
  `IconShape` values `FRAMELESS`, `CIRCLE`, `SQUIRCLE`, `ROUNDED`, sizing
  48..192px, cache budget, FNV-1a shortcut id, badge contrast, and fallback
  initials.
- UI/lifecycle: `WallpaperSectionView` and `IconPackSectionView` expose picker,
  filters, swatches, target chips, pack discovery, 4-icon comparison preview,
  style/shape/size controls, and guarded Apply. `PreviewCard` draws the cached
  backdrop behind preview controls. Clear view bindings before recycling;
  `MainActivity.onDestroy()` shuts engines down and clears/recycles cached
  preview bitmaps. No code writes System settings or theme JSON; no privileged
  settings permission, Shizuku, shell command, or AIDL.
- Build: Java 17, minSdk 31, targetSdk 36, zero runtime dependencies, pure
  framework UI, no XML layouts, zero bundled raster wallpapers/icons, and never
  bundle Icon Pack Studio/Everywhere Transparently/Arcticons/Lawnicons assets.
  Do not add Glide, Coil, exifinterface, Material, Compose, ViewPager2, or
  Kotlin.

## Mandatory rules

### 1. Threading and lifecycle isolation

- Never decode a bitmap, pixel loop, render an icon tile, load a pack appfilter, or call `WallpaperManager.setBitmap()` on the UI thread.
- Own one bounded executor per Activity/engine (single-thread decode/apply, two-thread icon renderer), shut down in `onDestroy()` with `shutdownNow()`, clear the field, and reject new work afterward; leave no queued callback touching a destroyed view.
- Submit decode, ColorMatrix rendering, noise, live photo export, and wallpaper apply as one background job; run `WallpaperManager.setBitmap()` on that executor too.
- Deliver results to UI only through main-thread callbacks guarded with `if (!isFinishing() && !isDestroyed()) { ... }`; the icon renderer guards callbacks with its destroyed flag and main handler.

### 2. OOM-proof decode with ImageDecoder

- Use `ImageDecoder.createSource(contentResolver, uri)` or
  `ImageDecoder.createSource(file)` and `ImageDecoder.decodeBitmap(source, listener)`
  only.
- In `onHeaderDecoded`, always call
  `decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE)`,
  `decoder.setMutableRequired(true)`, and `decoder.setTargetSampleSize(sample)`
  before decode. `decodeBitmap` is immutable by default and
  `ALLOCATOR_DEFAULT` may allocate `Config.HARDWARE`. `getPixels()` can read an
  immutable software bitmap, but `setPixels()` and pixel writes throw
  `IllegalStateException` unless mutable.
- HARDWARE bitmaps reject `getPixels()`, `setPixels()`, and pixel access with
  `IllegalStateException`; never permit the default allocator to choose them.
- Compute `sample` from header bounds as a power of two (1, 2, 4, 8, 16, ...):
  the smallest value keeping the capped long edge within target cap, using the
  exact algorithm in `references/color-matrix-math.md`.
- Never call `BitmapFactory.decodeStream`, decode a 108MP source full-size
  first, or allocate a full-size intermediate copy before sampling. After
  decode verify software-backed, mutable (`isMutable()`), and
  long edge within cap; fail closed with IOException otherwise. Live
  `WallpaperEngine` applies the 3840px safety cap, 1024px preview cap, and
  recycles/rejects HARDWARE or immutable failures.

### 3. Bulk pixel work and procedural noise

- Read pixels in one `Bitmap.getPixels()` call into `int[]`, transform the array, and write back in one bulk `Bitmap.setPixels()` call; avoid repeated `setPixel()` and per-pixel `Canvas` draw calls.
- Procedural noise: fill one opaque ARGB `int[]` and call `setPixels` once; follow deterministic xorshift32 constraints (nonzero 32-bit seed, 13/17/5 shifts, `x & 0xFF` byte, opaque alpha, identical seed yields identical bitmap); keep noise on the same executor and never time-seed unless persisted.

### 4. Exact ColorMatrix recipes

- Apply one exact 4x5 `ColorMatrix` from `references/color-matrix-math.md` using a `Paint` with `ColorMatrixColorFilter` or a software `Canvas` pass.
- Use exact constants/rows: TRUE_GRAYSCALE, NOIR_HIGH_CONTRAST, OLED_DIMMED, SOFT_MATTE (matrix-unit offsets -76.5 and 20.4); do not invent ad-hoc luminance/contrast/tint constants.
- Preserve alpha with alpha row `[0, 0, 0, 1, 0]` in all four recipes; Rec.601 luminance is `L = 0.299 * R + 0.587 * G + 0.114 * B`; match live `ColorMath` weights and clamp output channels to 0..255 on draw; icon tiles reuse the same matrix arrays through `WallpaperMath.buildGrayscaleColorMatrix`.

### 5. Geometry: phone portrait versus tablet/foldable

- Determine device class from `Configuration.smallestScreenWidthDp >= 600`.
- Phones (below 600dp) normalize output to a portrait frame: height greater
  than width, matching display aspect, even if applied while landscape.
- Tablets/foldables at 600dp+ preserve natural bounds/aspect and cap long edge
  at 3840px; never stretch. Live `WallpaperMath.computeTargetWallpaperBounds`
  uses a 1080x2400 fallback for invalid window bounds.
- Center-crop invariants: `scale` is max of width/height scale factors; wider
  sources crop X, taller crop Y; use long math and clamp to source bounds.
  Never upscale past source bounds except for phone portrait normalization.

### 6. Memory, recycle, and LruCache discipline

- Wrap every owned bitmap decode/transform in
  `try { ... } finally { bitmap.recycle(); }`.
- Recycle intermediate source and stage bitmaps on the background thread after
  final copy, atomic PNG export, or `WallpaperManager.setBitmap()` completes.
  Keep Canvas unlock in `finally` in the live wallpaper service even on failure.
- Detach or replace a view drawable before recycling; never recycle a bitmap
  still owned by a visible `ImageView`. Null fields after recycle.
- `IconGrayscaleRenderer` owns a heap-budgeted `LruCache` using 4 bytes per
  ARGB pixel: budget `maxHeap / 24` clamped to 2..8 MB. Clear ImageView bindings
  before evicting; never recycle cached entries while displayed; evict on
  `onTrimMemory`/UI-hidden/critical and `shutdown()`. Cache key includes
  component, style, pack package, tint, shape, px, and day of month; dedupe
  pending callbacks. `renderForShortcut` returns a caller-owned fresh bitmap
  and throws on the main looper. Shut down the bounded 2-thread executor on
  destroy and drop callbacks.

### 7. 3-tier transparent icon pipeline (v2.0.0)

- Tier 1 external pack: `ExternalIconPackLoader` uses
  `createPackageContext(pkg, 0)` only (never `CONTEXT_INCLUDE_CODE`), parses
  appfilter with XXE-hardened `AppFilterParser` (2 MB/30000-item caps, validated
  drawables, scale clamp 0.4..1.3), resolves drawables via `getIdentifier` +
  `getDrawableForDensity`/`getDrawable` inside try/catch for
  `NameNotFoundException`, `Resources.NotFoundException`, `SecurityException`,
  and `OutOfMemoryError`, and caches pack data invalidated when the pack updates
  or uninstalls (fallback to `FRAMELESS_AUTO` without losing slots/settings).
  Deterministic `iconback`/`iconmask`/`iconupon` fallback is seeded by
  `componentKey.hashCode()`; dynamic calendar prefixes resolve day of month.
  Never bundle third-party icon assets.
- Tier 2 native monochrome (API 33+, `supportsNativeMonochromeLayer`): inspect
  `AdaptiveIconDrawable`; if `getMonochrome()` is non-null, render it ONLY
  (completely discard `getBackground()`), measure opaque bounds, crop/scale
  optically, and tint pure `#FFFFFF` (or `#000000` on light wallpaper seeds)
  with `PorterDuff.Mode.SRC_IN`.
- Tier 3 knockout (all APIs 31-37, or null Tier 2): for adaptive drawables
  render `getForeground()` ONLY (discard background); for legacy drawables
  render the full drawable. Run `IconKnockoutMath.sampleCornerPlateColor`
  (samples corner/edge-midpoint bands, whole-image opaque area, and outer
  perimeter; corner path requires opaque area >= 60%, corner >= 30%, perimeter
  >= 25%, aggregate edge >= 50%; perimeter/edge fallback for large-radius
  rounded plates with transparent corner bands requires opaque area >= 75%,
  perimeter >= 25%, all four edge bands >= 55%; confidence = round(100 *
  colorConsistency * weighted coverage evidence), clamped 0..100, and zero for
  transparent/frameless icons, hollow/square/rounded outlines, outline+glyph,
  sparse corner/edge blocks, ring/circle/plus/bar/corner-speck; renderer treats
  >= 45 as plate), and only with opaque plate detected run
  `knockoutBackgroundToAlpha` using an iterative edge-connected flood fill
  (queue/stack, NEVER recursive DFS) with smooth feathering; renderer snapshots
  original pixels and restores the frameless original glyph if knockout leaves
  zero or erases >99% of visible pixels (false-positive fail-safe). Then
  `convertToMonochromeGlyph` assigns Rec.601 luminance-derived pure glyph RGB
  directly (direct RGB glyph assignment, no tint pass; optional high-contrast
  S-curve), then `computeOpaqueBoundingBox` and `computeOpticalDrawScale`
  (aspect-preserving, clamped 0.5..3.0, fills 76%-84% of slot) and draw at
  optical destination. `LEGACY_BOXED` soft monochrome plate with grayscale
  composite stays an explicit opt-in for dense artwork.
- Optional shape clip from `IconShape` (`FRAMELESS` unclipped transparent,
  `CIRCLE`, `SQUIRCLE`, `ROUNDED`); never draw a chunky boxed plate in default
  `FRAMELESS_AUTO`. `IconVisualStyle` values are `FRAMELESS_AUTO`,
  `EXTERNAL_PACK`, `NOIR_GLYPH`, `LEGACY_BOXED`, `TEXT_ONLY`; parse null-safe
  with `FRAMELESS_AUTO` default. "Force B&W on Pack" is off by default so
  monochrome packs stay crisp.

### 8. Double-tap Apply locking

- Guard Apply with a single in-flight job: disable button on start and use
  `AtomicBoolean.compareAndSet(false, true)` before submitting; ignore extra
  taps; re-enable/reset in `finally` after posting completion to main.
- Never allocate an ExecutorService per tap or leave the button disabled after
  failure. Shortcut pinning and one-shot icon actions use equivalent fail-closed
  handling.

### 9. Live wallpaper seeds, hints, and static rendering

- `WallpaperMath.LiveColorSeed` values: `PURE_DARK` `0xFF000000`/`0xFF1A1A1A`/
  `0xFF404040` dark true; `SOFT_SLATE` `0xFF3E4A59`/`0xFF20262E`/`0xFF6B7C93`
  dark true; `WARM_ASH` `0xFF4F4A45`/`0xFF24211E`/`0xFF8C8279` dark true;
  `MONO_LIGHT` `0xFFE5E5E5`/`0xFFBDBDBD`/`0xFF757575` dark false. Unknown/null
  names fall back to `PURE_DARK`.
- `computeLiveWallpaperHints(darkBackground)` returns
  `HINT_SUPPORTS_DARK_TEXT = 1` for light backgrounds and
  `HINT_SUPPORTS_DARK_THEME = 2` for dark. `clampScrimAlpha(percent)` clamps
  0..85 percent to ARGB black alpha 0..217.
- `MonoLiveWallpaperService` renders only on creation or preference change;
  zero frame loops, zero `Handler.postDelayed` polling, zero foreground service.
  Decode/render off-main, recycle temp bitmaps in `finally`, catch failures
  around `WallpaperColors`/`notifyColorsChanged`.

### 10. No theme writes and verification gate

- Wallpaper/icon updates must not touch System settings or theme JSON. v2.0.0 has
  zero privileged settings permissions and never writes
  `theme_customization_overlay_packages`; verify with Play audit instead of
  theme backup/restore checks.
- JDK 17 is required. `run_full_gate.sh` auto-detects JDK 17; for direct Gradle:

```bash
export JAVA_HOME="$HOME/.local/opt/jdk17"
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew testDebugUnitTest lintRelease assembleRelease bundleRelease --console=plain
.agents/skills/adversarial-android-review/scripts/run_full_gate.sh
```

- Pass criteria: 192 live tests at v2.0.0 across twelve pure-JVM suites pass
  with 0 skipped/failures (release gate floor at least 120), lint 0 errors /
  0 warnings, release APK strictly below
  320000 bytes (target 180000-260000 bytes; v1.3.0 reference 123998 bytes),
  release AAB builds, and the full gate exits 0 with passing budget and Play
  safety audit results. For any logic defect in Wallpaper Studio, icon
  rendering, knockout math, or live wallpaper math, write the failing
  regression test first, then fix the root cause; use
  `.agents/skills/adversarial-android-review/SKILL.md` before tagging v2.0.0.

## Forbidden shortcuts

- Main-thread decode, `WallpaperManager.setBitmap()`, icon rendering, pack
  appfilter loading, or pixel loops.
- `BitmapFactory` full-resolution decode, HARDWARE allocator, per-pixel
  `setPixel()` loops, or unbounded `int[]` allocation without sampling.
- Skipping `recycle()` on owned intermediates, missing Canvas unlock in
  `finally`, or leaking an Activity through a non-static callback after
  `onDestroy()`.
- Recursive DFS knockout, recycling cached or view-attached icon bitmaps,
  polling/animation loops in `MonoLiveWallpaperService`, or bundling any
  third-party icon-pack assets.
- `CONTEXT_INCLUDE_CODE`, unhardened XML parsing, privileged settings writes,
  theme JSON writes, or shell execution for wallpapers or icons.
- Adding image libraries, Kotlin, ViewPager2, XML layouts, or bundled raster
  wallpapers to dodge framework bitmap work.
