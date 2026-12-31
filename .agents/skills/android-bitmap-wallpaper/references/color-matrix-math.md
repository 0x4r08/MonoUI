# ColorMatrix, Crop, Sampling, Noise, Icon, and Live Wallpaper Math Reference

Normative math contract for MonoUI v2.0.0's live Wallpaper Studio, 3-tier
frameless icon renderer, knockout/optical helpers, and static live wallpaper
(`WallpaperMath`, `WallpaperEngine`, `WallpaperSectionView`, `PreviewCard`,
`IconGrayscaleRenderer`, `IconRenderMath`, `ExternalIconPackLoader`,
`AppFilterParser`, `IconKnockoutMath`, `MonoLiveWallpaperService`). Any bitmap
path in app code must follow these formulas and the live `ColorMath` Rec.601
weights; unit tests lock them in `WallpaperMathTest`, `IconRenderMathTest`,
`AppFilterParserTest`, and `IconKnockoutMathTest`.

## 1. Rec.601 luminance

```
L = 0.299 * R + 0.587 * G + 0.114 * B
```

- Inputs `R`, `G`, `B` are integers in 0..255; weights sum to 1.000.
- `L` is real-valued in 0..255; clamp to 0..255 when packing.
- Alpha is never part of luminance and is preserved unchanged.
- Live `app/src/main/java/com/monoui/app/core/ColorMath.java` uses these exact
  weights with `Math.round` and clamps long results to 0..255.
- Live `ColorMathTest` anchors: red `0.299 * 255 = 76.245` rounds to 76
  (`0xFF4C4C4C`), green `0.587 * 255 = 149.685` rounds to 150 (`0xFF969696`),
  blue `0.114 * 255 = 29.07` rounds to 29 (`0xFF1D1D1D`), black 0, white 255.
- `IconRenderMath.selectBadgeForeground(plateArgb)` reuses
  `ColorMath.isLightColor` (luminance threshold 128) to return crisp black
  `0xFF000000` on light plates and white `0xFFFFFFFF` on dark plates.

## 2. Exact 4x5 ColorMatrix constants

`android.graphics.ColorMatrix` stores 20 floats row-major: rows R, G, B, A;
columns R, G, B, A, offset. The fifth column (offset) is in 0..255 color
units. Output channels clamp to 0..255 when drawn or filtered. All four
recipes preserve source alpha by keeping alpha row `[0, 0, 0, 1, 0]`.

The luminance formulas below are written in normalized 0..1 units
(`L01 = L / 255`). A ColorMatrix multiplies 0..255 channel samples directly,
so every constant term must be multiplied by 255 to produce its matrix offset:
`output = gain * L + constant * 255`. For example, normalized offset `-0.30`
becomes matrix offset `-0.30 * 255 = -76.5`.

### TRUE_GRAYSCALE

Rows: `[0.299, 0.587, 0.114, 0, 0]` repeated for R, G, B; alpha row
`[0, 0, 0, 1, 0]`.

```java
private static final float[] TRUE_GRAYSCALE = {
    0.299f, 0.587f, 0.114f, 0f, 0f,
    0.299f, 0.587f, 0.114f, 0f, 0f,
    0.299f, 0.587f, 0.114f, 0f, 0f,
    0f,     0f,     0f,     1f, 0f
};
```

### NOIR_HIGH_CONTRAST

Normalized formula (0..1 luminance): `1.5 * L01 - 0.30`.
Matrix formula (0..255 units): `1.5 * L - 76.5` (offset `-0.30 * 255 = -76.5`).

- `1.5 * 0.299 = 0.4485`
- `1.5 * 0.587 = 0.8805`
- `1.5 * 0.114 = 0.171`
- offset = `-0.30 * 255 = -76.5` (0..255 matrix units)

Rows: `[0.4485, 0.8805, 0.171, 0, -76.5]` repeated for R, G, B; alpha row
`[0, 0, 0, 1, 0]`.

```java
private static final float[] NOIR_HIGH_CONTRAST = {
    0.4485f, 0.8805f, 0.171f, 0f, -76.5f,
    0.4485f, 0.8805f, 0.171f, 0f, -76.5f,
    0.4485f, 0.8805f, 0.171f, 0f, -76.5f,
    0f,      0f,      0f,     1f, 0f
};
```

Negative and over-range results clamp to 0..255 during draw. The negative
offset crushes shadows to black and the 1.5 gain pushes highlights to white.

### OLED_DIMMED

Formula: `0.75 * L`.

- `0.75 * 0.299 = 0.22425`
- `0.75 * 0.587 = 0.44025`
- `0.75 * 0.114 = 0.0855`
- offset = `0`

Rows: `[0.22425, 0.44025, 0.0855, 0, 0]` repeated for R, G, B; alpha row
`[0, 0, 0, 1, 0]`.

```java
private static final float[] OLED_DIMMED = {
    0.22425f, 0.44025f, 0.0855f, 0f, 0f,
    0.22425f, 0.44025f, 0.0855f, 0f, 0f,
    0.22425f, 0.44025f, 0.0855f, 0f, 0f,
    0f,       0f,       0f,      1f, 0f
};
```

### SOFT_MATTE

Normalized formula (0..1 luminance): `0.80 * L01 + 0.08`.
Matrix formula (0..255 units): `0.80 * L + 20.4` (offset `0.08 * 255 = 20.4`).

- `0.80 * 0.299 = 0.2392`
- `0.80 * 0.587 = 0.4696`
- `0.80 * 0.114 = 0.0912`
- offset = `0.08 * 255 = 20.4` (0..255 matrix units)

Rows: `[0.2392, 0.4696, 0.0912, 0, 20.4]` repeated for R, G, B; alpha row
`[0, 0, 0, 1, 0]`.

```java
private static final float[] SOFT_MATTE = {
    0.2392f, 0.4696f, 0.0912f, 0f, 20.4f,
    0.2392f, 0.4696f, 0.0912f, 0f, 20.4f,
    0.2392f, 0.4696f, 0.0912f, 0f, 20.4f,
    0f,      0f,      0f,      1f, 0f
};
```

### Application contract

Apply one recipe to a software bitmap using:

```java
ColorMatrix matrix = new ColorMatrix(TRUE_GRAYSCALE);
Paint paint = new Paint();
paint.setColorFilter(new ColorMatrixColorFilter(matrix));
```

- Never mutate the static float arrays; copy via `new ColorMatrix(array)`.
- Do not add a second matrix, tint, or alpha row that overwrites alpha.
- Keep bitmap `Config.ARGB_8888` and software-backed for any later pixel pass.
- `WallpaperMath.buildGrayscaleColorMatrix` returns a cloned 20-float array for
  `TRUE_GRAYSCALE`, `NOIR_HIGH_CONTRAST`, `OLED_DIMMED`, and `SOFT_MATTE`;
  `IconGrayscaleRenderer` applies the same matrices for `LEGACY_BOXED`/plate
  styles and any "Force B&W on Pack" pass, while default monochrome tiers use
  pure glyph tinting with `PorterDuff.Mode.SRC_IN` rather than mutating crisp
  white monochrome pack pixels.
- If a recipe changes, update constants, tests, and live docs in one change.

## 3. Center-crop invariants

Source dimensions `W x H`; target dimensions `targetW x targetH` (both
positive). Uniform cover scale:

```
scale = max(targetW / W, targetH / H)
```

- A wider source (source aspect `W/H` greater than `targetW/targetH`, checked
  as `(long) W * targetH >= (long) H * targetW`) is height-limited and crops
  X: keep full height, crop left/right symmetrically.
- A taller/narrower source (else branch) is width-limited and crops Y: keep
  full width, crop top/bottom symmetrically.
- Centered crop: odd leftover pixel goes to the right or bottom because offsets
  use integer floor division `(sourceSize - cropSize) / 2`.
- Compute all products in `long` before division or casting to `int`; clamp
  crop dimensions to `[1, sourceDimension]` and offsets to at least zero.
- Never stretch: one scale factor applies to both axes. The cropped source
  rectangle aspect must equal `targetW:targetH` within integer rounding.
- Draw with `Canvas.drawBitmap(src, srcRect, dstRect, paint)` using checked
  integer rectangles so source pixels stay in bounds.
- Live `WallpaperMath.computeCenterCropRect` returns `[left, top, right, bottom]`
  (right/bottom exclusive) so the result maps directly to `android.graphics.Rect`;
  all four arguments must be positive or `IllegalArgumentException` is thrown.

```java
public static int[] computeCenterCropRect(int srcW, int srcH, int targetW, int targetH) {
    if (srcW <= 0 || srcH <= 0 || targetW <= 0 || targetH <= 0) {
        throw new IllegalArgumentException("Dimensions must be positive");
    }
    long sw = srcW;
    long sh = srcH;
    long tw = targetW;
    long th = targetH;
    long cropW;
    long cropH;
    long cropX;
    long cropY;
    if (sw * th >= sh * tw) {
        // Wider source: height-limited, crop X.
        cropW = Math.max(1L, Math.min(sw, (tw * sh) / th));
        cropH = sh;
        cropX = (sw - cropW) / 2L;
        cropY = 0L;
    } else {
        // Taller source: width-limited, crop Y.
        cropW = sw;
        cropH = Math.max(1L, Math.min(sh, (th * sw) / tw));
        cropX = 0L;
        cropY = (sh - cropH) / 2L;
    }
    return new int[] {(int) cropX, (int) cropY, (int) (cropX + cropW), (int) (cropY + cropH)};
}
```

Invariants to unit-test:

- Wider source example `4000x3000` to phone portrait `1080x1920`: crop X,
  `cropW = 1080 * 3000 / 1920 = 1687`, `cropH = 3000`, centered X offset 1156.
  Scaled height equals target; scaled width exceeds target before crop.
- Taller source example `3000x4000` to landscape `1920x1080`: crop Y,
  `cropW = 3000`, `cropH = 1080 * 3000 / 1920 = 1687`, centered Y offset 1156.
- Square source to square target keeps full bounds with zero offsets.
- Extreme aspect ratios keep crop sizes at least 1 and inside source bounds.

## 4. Power-of-two downsampling rules

`ImageDecoder.setTargetSampleSize(int)` accepts a positive sample size; use
only powers of two for predictable decoding: 1, 2, 4, 8, 16, 32, and so on.

- Live signature: `WallpaperMath.computeDownsampleFactor(int srcW, int srcH,
  int reqW, int reqH)` validates all four dimensions are positive, uses
  `cap = max(3840, reqW, reqH)` to avoid 50MP/108MP OOM, and returns the
  smallest power-of-two sample `s` where `ceil(max(srcW, srcH) / s) <= cap`.
- Apply `setTargetSampleSize(sample)`,
  `setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE)`, and
  `setMutableRequired(true)` in `onHeaderDecoded` before decode work allocates
  pixels. `decodeBitmap` returns an immutable bitmap by default, and
  `ALLOCATOR_DEFAULT` may choose `Config.HARDWARE`; always set
  `ALLOCATOR_SOFTWARE` and request mutability with `setMutableRequired(true)`
  (or copy into an explicitly allocated mutable `ARGB_8888` destination).
  `getPixels()` can read an immutable software bitmap, but `setPixels()` on an
  immutable or HARDWARE bitmap throws `IllegalStateException`.
- After decode, verify the bitmap is software-backed and mutable and that
  `max(bitmap.getWidth(), bitmap.getHeight())` is within the active allowed
  long-edge cap: full wallpaper decode uses
  `allowedLongEdge = max(3840, max(reqW, reqH))` (via
  `computeDownsampleFactor`), while preview decode additionally tightens the
  sample until the decoded long edge is at most 1024px so its
  `allowedLongEdge = max(1024, max(reqW, reqH))` (with 480x300 preview bounds
  this is 1024px). Fail closed otherwise.
- Never decode full resolution then scale; never pick a non-power-of-two.
- Phones use their normalized portrait target; tablets/foldables preserve
  natural bounds capped at 3840. Preview decode additionally tightens to a
  1024px long edge inside `WallpaperEngine`. The live wallpaper file decode
  (`decodeLiveWallpaperFile`) uses the same listener with
  `ALLOCATOR_SOFTWARE`, `setMutableRequired(true)`, and power-of-two sample.

```java
public static int computeDownsampleFactor(int srcW, int srcH, int reqW, int reqH) {
    if (srcW <= 0 || srcH <= 0 || reqW <= 0 || reqH <= 0) {
        throw new IllegalArgumentException("Dimensions must be positive");
    }
    long maxDim = Math.max(srcW, srcH);
    long cap = Math.max(3840, Math.max(reqW, reqH));
    long sample = 1L;
    while ((maxDim + sample - 1L) / sample > cap) {
        sample <<= 1;
        if (sample > Integer.MAX_VALUE) {
            throw new IllegalStateException("Sample size overflow");
        }
    }
    return (int) sample;
}
```

- `12000x9000` (108MP class) with cap at least 3840: sample 1 gives 12000,
  sample 2 gives 6000, sample 4 gives 3000, so result is 4.
- A source already within the cap (for example 3840x2160 4K or tiny/exact
  sources) returns sample 1.
- Apply the same sample computation per source bounds; never assume a fixed
  sample for all photos.

## 5. Deterministic xorshift32 procedural noise

Constraints for reproducible, bulk-written noise:

- State `x` is a Java 32-bit `int` with wraparound; seed must be nonzero.
  Reject zero or normalize it to a fixed nonzero constant (for example
  `0x6D2B79F5`) because xorshift32 at zero stays zero forever.
- Update order is exactly these three statements, each on its own line:
  left shift 13, unsigned right shift 17, left shift 5.

```java
x ^= x << 13;
x ^= x >>> 17;
x ^= x << 5;
```

- Extract one byte with `x & 0xFF` (range 0..255).
- Output pixel is opaque ARGB gray: `0xFF000000 | (v << 16) | (v << 8) | v`.
- Fill a full `int[]` sized `width * height`, then call
  `Bitmap.setPixels(pixels, 0, width, 0, 0, width, height)` exactly once.
- Identical seed, dimensions, and algorithm must produce an identical bitmap
  across runs and devices. Never consume time-based or unseeded randomness.
  If a random seed is desired, persist it for reproducibility and tests.
- Live `WallpaperMath.generateNoisePixels(int width, int height, int seed,
  int minLum, int maxLum)` clamps `minLum`/`maxLum` to 0..255 (swapping if
  inverted), maps the xorshift byte into `[minLum, maxLum]`, and packs opaque
  gray pixels; width/height must be positive.

```java
public static int[] generateNoisePixels(int width, int height, int seed, int minLum, int maxLum) {
    if (width <= 0 || height <= 0) {
        throw new IllegalArgumentException("Dimensions must be positive");
    }
    int low = clampChannel(minLum);
    int high = clampChannel(maxLum);
    if (low > high) {
        int swap = low;
        low = high;
        high = swap;
    }
    int x = seed == 0 ? 0x6D2B79F5 : seed;
    int span = high - low;
    int pixelCount = width * height;
    int[] pixels = new int[pixelCount];
    for (int i = 0; i < pixelCount; i++) {
        x ^= x << 13;
        x ^= x >>> 17;
        x ^= x << 5;
        int raw = x & 0xFF;
        int lum = low + (int) (((long) raw * span) / 255);
        pixels[i] = 0xFF000000 | (lum << 16) | (lum << 8) | lum;
    }
    return pixels;
}
```

- Bitmap must be software-backed mutable `ARGB_8888` (`setMutableRequired(true)`
  during decode or a mutable copy); `setPixels` on a HARDWARE or immutable
  bitmap throws and crashes the job.
- `WallpaperEngine` calls `generateNoisePixels` on its single-thread
  `ExecutorService` (seed `0x4D4F495A`, luminance 6..44) and writes the array
  to the output bitmap with one `Bitmap.setPixels` call, never on the main thread.
- Test determinism: same seed twice yields equal pixel arrays; distinct nonzero
  seeds diverge; alpha byte is always `0xFF`; zero seed uses the fixed nonzero
  fallback; values stay inside the requested luminance bounds.

## 6. LiveColorSeed, WallpaperColors hints, and scrim alpha

`WallpaperMath.LiveColorSeed` defines four static live wallpaper seeds (ARGB
primary, secondary, tertiary, dark-background flag):

| Seed | Label | Primary | Secondary | Tertiary | Dark background |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `PURE_DARK` | Pure Neutral | `0xFF000000` | `0xFF1A1A1A` | `0xFF404040` | true |
| `SOFT_SLATE` | Cool Slate | `0xFF3E4A59` | `0xFF20262E` | `0xFF6B7C93` | true |
| `WARM_ASH` | Warm Ash | `0xFF4F4A45` | `0xFF24211E` | `0xFF8C8279` | true |
| `MONO_LIGHT` | Silver Light | `0xFFE5E5E5` | `0xFFBDBDBD` | `0xFF757575` | false |

- `LiveColorSeed.fromName(String)` is null-safe, case-insensitive, trims input,
  and falls back to `PURE_DARK` on null/blank/unknown values.
- Hint bitmask constants: `HINT_SUPPORTS_DARK_TEXT = 1` and
  `HINT_SUPPORTS_DARK_THEME = 2`, matching `WallpaperColors` color hint
  semantics (API 27+; always available across minSdk 31-37).
- `computeLiveWallpaperHints(boolean darkBackground)` returns 1 for a light
  background (dark text requested) and 2 for a dark background (dark theme
  requested).
- `clampScrimAlpha(int percent)` clamps percent to 0..85 inclusive and returns
  `Math.round(clamped * 255 / 100)`: 0 -> 0, 45 -> 115, 85 -> 217. Never accept
  negative or capped percentages to produce out-of-range alpha; values above 85
  clamp to 217 and values below 0 clamp to 0.
- `MonoLiveWallpaperService.onComputeColors()` returns a `WallpaperColors`
  carrying the seed colors and computed hint; `notifyColorsChanged()` is called
  in try/catch. Static render only: no frame polling, no animation loop, no
  foreground service.
- Some OEM Monet engines ignore pure grey/black/white seeds and fall back to a
  muted blue; color changes often apply after screen off/on. This caveat is
  surfaced through `OemProfile.getLiveWallpaperColorNote`.

## 7. 3-tier transparent icon pipeline and math contracts (v2.0.0)

- `IconRenderMath.IconVisualStyle` values: `FRAMELESS_AUTO` (default),
  `EXTERNAL_PACK`, `NOIR_GLYPH`, `LEGACY_BOXED`, `TEXT_ONLY`; parse null-safe
  and case-insensitive with `FRAMELESS_AUTO` fallback. `IconRenderMath.IconShape`
  values: `FRAMELESS` (default, unclipped transparent), `CIRCLE`, `SQUIRCLE`,
  `ROUNDED`.
- `IconRenderMath.computeIconPixelSize(float density, float targetDp)` rejects
  non-finite/non-positive inputs with `IllegalArgumentException`; otherwise
  returns `round(targetDp * density)` clamped to 48..192px (`MIN_ICON_PX = 48`,
  `MAX_ICON_PX = 192`).
- `IconRenderMath.computeCacheByteBudget(long maxHeapBytes)` returns
  `maxHeap / 24` clamped to 2 MB..8 MB; non-positive heap returns the 2 MB
  minimum. `computeIconByteCount(width, height)` accounts positive ARGB_8888
  bytes as `width * height * 4`, overflow-safe and at least 1.
- `IconRenderMath.buildShortcutId(String componentKey)` returns `mono_pin_` +
  sanitized trimmed component key (alphanumeric/underscore only, fallback `app`)
  + `_` + 8 lowercase hex chars of 32-bit FNV-1a over the full untrimmed UTF-8
  component key; total length capped at 64 characters by truncating the
  sanitized prefix. Same key yields same id; keys differing only in whitespace/
  unsafe characters diverge because the hash uses the full original key.
- `IconRenderMath.selectBadgeForeground(plateArgb)` returns `0xFF000000` on
  light plates and `0xFFFFFFFF` on dark plates via `ColorMath.isLightColor`.
- `IconRenderMath.buildFallbackInitial(label)` skips leading whitespace/control
  code points, uppercase-maps the first printable code point, preserves full
  surrogate pairs for emoji without splitting UTF-16 halves, and returns `?`
  for null/blank/control-only labels.
- Tier 1 (`EXTERNAL_PACK` or active pack in `FRAMELESS_AUTO`):
  `ExternalIconPackLoader` discovers installed packs via declared theme intents,
  dedupes by package, skips MonoUI itself, and opens each pack with
  `createPackageContext(pkg, 0)` only (NEVER `CONTEXT_INCLUDE_CODE`). It loads
  `appfilter.xml` from `res/xml/` via `XmlPullParser` feeding
  `AppFilterParser.AppFilterBuilder`, falling back to `res/raw/` or `assets/`
  through `AppFilterParser.parseXmlStream`. `AppFilterParser` is XXE-hardened
  (disallow-doctype-decl, FEATURE_SECURE_PROCESSING, external entities off,
  bounded pre-scan fallback), caps stream at 2 MB and items at 30000, validates
  drawable names to at most 128 chars matching identifier rules, normalizes
  `ComponentInfo{pkg/.Cls}` shorthand, and clamps scale to 0.4..1.3 (default
  1.0). Lookup order: dynamic calendar day (`dayOfMonth` with prefix), exact
  component, package fallback. `iconback`/`iconmask`/`iconupon` fallback is
  seeded deterministically by `componentKey.hashCode()`. Drawables resolve via
  `getIdentifier` + `getDrawableForDensity`/`getDrawable` inside try/catch for
  `NameNotFoundException`, `Resources.NotFoundException`, `SecurityException`,
  `OutOfMemoryError`. Pack updates/uninstalls invalidate cached data and fall
  back to `FRAMELESS_AUTO` without losing slots. Never bundle third-party pack
  assets (Icon Pack Studio exports are personal-use only).
- Tier 2 (API 33+ and `supportsNativeMonochromeLayer`): inspect
  `AdaptiveIconDrawable`; when `getMonochrome()` is non-null, render it ONLY,
  discard `getBackground()` completely, measure opaque bounds, optically crop/
  scale, and tint pure `#FFFFFF` (or `#000000` on light wallpaper seeds) with
  `PorterDuff.Mode.SRC_IN` (Tier 2 only; Tier 3 uses direct RGB assignment).
- Tier 3 (all APIs 31-37, or null Tier 2, or legacy drawable): adaptive icons
  render `getForeground()` ONLY (discard background); legacy icons render full
  drawable. `IconKnockoutMath.sampleCornerPlateColor(pixels, w, h)` samples the
  four corner bands, four edge-midpoint bands, whole-image opaque area, and the
  outer 1px perimeter using band `Math.max(1, Math.min(w, h) / 14)`. It returns
  `int[]{r, g, b, confidencePercent in 0..100}` only when substantial consistent
  plate evidence exists. The corner path requires opaque `areaCoverage >= 60%`
  (`MIN_CORNER_PLATE_AREA_COVERAGE = 0.60`), `cornerCoverage >= 30%`,
  `perimeterCoverage >= 25%`, and `aggregateEdgeCoverage >= 50%`. The
  perimeter/edge-midpoint fallback is needed for large-radius rounded plates
  (e.g. radius 42 or 60) with transparent corner bands and requires opaque
  `areaCoverage >= 75%`, `perimeterCoverage >= 25%`, all four edge-midpoint
  bands present, and each edge band >= 55%. Otherwise it returns
  `{0, 0, 0, 0}` (confidence 0) when no plate evidence exists: truly
  transparent/frameless icons, hollow/square/rounded outlines, outline plus a
  colored glyph, sparse corner/edge blocks, and ring/circle/plus/bar/corner-speck
  shapes are rejected. Confidence is `round(100 * colorConsistency * evidence)`
  clamped to 0..100, where `evidence = 0.50 * areaCoverage +
  0.20 * perimeterCoverage + 0.15 * cornerCoverage +
  0.15 * aggregateEdgeCoverage` (weights sum to 1.0; non-saturated, never
  inflated). The renderer treats confidence >= 45 as a plate and still applies
  the >99% erasure fail-safe. With confidence, run
  `knockoutBackgroundToAlpha(pixels, w, h, bgR, bgG, bgB, threshold,
  featherRange)`: iterative edge-connected perimeter flood fill (queue or stack,
  NEVER recursive DFS) removing plate pixels whose RGB Euclidean distance to the
  plate color is within threshold+featherRange, protecting interior enclosed
  details, with smooth alpha feathering (alpha 0 at threshold to original alpha
  at threshold+featherRange). Before knockout the renderer snapshots the
  original glyph pixels; if knockout leaves zero visible pixels or erases >99%
  of visible pixels (`afterOpaque == 0 || afterOpaque * 100 < beforeOpaque`,
  e.g. ring/circle/plus/bar false positives), it restores the frameless
  original instead of emitting a blank tile. Then
  `convertToMonochromeGlyph(pixels, w, h, glyphRgb, highContrast)` maps each
  alpha>0 pixel through Rec.601 luminance (`0.299*r + 0.587*g + 0.114*b`) into
  a crisp alpha-masked glyph by direct RGB glyph assignment to glyphRgb (white
  or black; no tint pass), preserving smooth source-alpha antialiasing, and
  optionally applying an S-curve contrast threshold for noir mode.
  Optical destination uses `computeOpaqueBoundingBox(pixels, w, h, alphaMin)`
  returning `[left, top, right, bottom]` of pixels with alpha >= alphaMin (full
  bounds if empty). `computeOpticalDrawScale(contentW, contentH, targetBoxPx, userScale)`
  computes an aspect-preserving scale clamped 0.5..3.0 so the visible glyph
  fills about 76%-84% of the icon slot, adjusted by user icon scale.
- `LEGACY_BOXED` keeps the old soft monochrome plate look explicitly:
  `ARGB_8888` tiles clipped to a rounded plate, drawable filtered by the
  matching ColorMatrix preset, inset and shaded; `TEXT_ONLY` draws a centered
  fallback initial. Never use the boxed plate for default `FRAMELESS_AUTO`.
- Renderer lifecycle: `IconGrayscaleRenderer` renders off-main on a bounded
  2-thread executor shut down on destroy, dedupes pending callbacks, uses a
  heap-budgeted `LruCache` with 4 bytes per ARGB pixel, cache key
  `componentKey|style|packPkg|tintRgb|shape|iconPx|dayOfMonth`, never recycles
  cached or attached bitmaps, clears ImageView bindings before evicting on
  `onTrimMemory`/hide/critical, and `renderForShortcut` returns a caller-owned
  fresh bitmap and throws if called on the main looper.

## 8. Live wallpaper static render and atomic photo export

- `MonoLiveWallpaperService` renders statically on creation and preference
  change; no polling loop, no animation delay, no background service. Decode or
  render off-main; catch `WallpaperColors`/`notifyColorsChanged` failures.
- In the engine surface draw path, `canvas.unlockCanvasAndPost(canvas)` or
  unlock must run in `finally`; recycle every temporary bitmap (decoded source,
  rendered output, procedural bitmap) after drawing, also in `finally`.
- `WallpaperEngine.saveLiveWallpaperPhotoAsync` decodes the picked URI with
  `ALLOCATOR_SOFTWARE`, `setMutableRequired(true)`, and power-of-two sampling,
  renders center-cropped filtered pixels, writes PNG to app-private
  `live_bw_wallpaper.png.tmp`, best-effort fsync, then atomically moves to
  `live_bw_wallpaper.png` with `ATOMIC_MOVE` + `REPLACE_EXISTING` and fallback
  to non-atomic replace; on error, temp is deleted and source/output bitmaps
  recycle in `finally`.
- `WallpaperEngine.decodeLiveWallpaperFile(File, targetW, targetH)` decodes the
  app-private PNG with software/mutable/power-of-two checks and returns a
  caller-owned bitmap; null/missing returns null; immutable/HARDWARE/oversized
  results recycle and throw IOException.
- `WallpaperEngine.clearLiveWallpaperPhoto(Context)` deletes both target and
  temp files and switches `MonoPreferences` back to procedural mode.
- No live wallpaper or icon path writes System settings or theme JSON. Live
  `WallpaperEngine`, `WallpaperMath`, `ExternalIconPackLoader`,
  `IconGrayscaleRenderer`, and `MonoLiveWallpaperService` remain zero-privilege
  and zero-runtime-dependency; never pass `CONTEXT_INCLUDE_CODE` to
  `createPackageContext`.
