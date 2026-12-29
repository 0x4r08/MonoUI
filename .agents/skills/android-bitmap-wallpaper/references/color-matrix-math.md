# ColorMatrix, Crop, Sampling, and Noise Math Reference

Normative math contract for MonoUI's planned v1.2.0 Wallpaper Studio
(`WallpaperStudioActivity` and its helpers are planned v1.2.0, not present in
live v1.1.0). Any bitmap path added to app code must follow these formulas and
the live `ColorMath` Rec.601 weights.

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

```java
static int[] centerCropRect(int srcW, int srcH, int targetW, int targetH) {
    if (srcW <= 0 || srcH <= 0 || targetW <= 0 || targetH <= 0) {
        throw new IllegalArgumentException("Dimensions must be positive");
    }
    long sw = srcW;
    long sh = srcH;
    long tw = targetW;
    long th = targetH;
    if (sw * th >= sh * tw) {
        // Wider source: height-limited, crop X.
        long cropW = Math.max(1L, Math.min(sw, (tw * sh) / th));
        long cropH = sh;
        long cropX = (sw - cropW) / 2L;
        return new int[] {(int) cropX, 0, (int) cropW, (int) cropH};
    }
    // Taller source: width-limited, crop Y.
    long cropW = sw;
    long cropH = Math.max(1L, Math.min(sh, (th * sw) / tw));
    long cropY = (sh - cropH) / 2L;
    return new int[] {0, (int) cropY, (int) cropW, (int) cropH};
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

- Given header bounds `W`, `H` and a positive cap `C`, the smallest sample `s`
  is the first power of two where `ceil(max(W, H) / s)` is at most `C`.
- Equivalently, since both axes scale by `s`, check `max(W, H)` divided by
  `s` with ceiling division.
- Apply `setTargetSampleSize(sample)`,
  `setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE)`, and
  `setMutableRequired(true)` in `onHeaderDecoded` before decode work allocates
  pixels. `decodeBitmap` returns an immutable bitmap by default, and
  `ALLOCATOR_DEFAULT` may choose `Config.HARDWARE`; always set
  `ALLOCATOR_SOFTWARE` and request mutability with `setMutableRequired(true)`
  (or copy into an explicitly allocated mutable `ARGB_8888` destination).
  `getPixels()` can read an immutable software bitmap, but `setPixels()` on an
  immutable or HARDWARE bitmap throws `IllegalStateException`.
- After decode, verify `max(bitmap.getWidth(), bitmap.getHeight())` is at most
  `C`, and that the bitmap is software-backed and mutable; fail closed
  otherwise.
- Never decode full resolution then scale; never pick a non-power-of-two.
- Phones use their normalized portrait cap; tablets/foldables use cap 3840.

```java
static int chooseSampleSize(int width, int height, int cap) {
    if (width <= 0 || height <= 0 || cap <= 0) {
        throw new IllegalArgumentException("Bounds and cap must be positive");
    }
    long maxDim = Math.max(width, height);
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

- `12000x9000` (108MP class) with cap 3840: sample 1 gives 12000, sample 2
  gives 6000, sample 4 gives 3000, so result is 4.
- A source already within the cap returns sample 1.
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

```java
static void fillNoise(Bitmap bitmap, int seed) {
    int x = (seed == 0) ? 0x6D2B79F5 : seed;
    int w = bitmap.getWidth();
    int h = bitmap.getHeight();
    int[] pixels = new int[w * h];
    for (int i = 0; i < pixels.length; i++) {
        x ^= x << 13;
        x ^= x >>> 17;
        x ^= x << 5;
        int v = x & 0xFF;
        pixels[i] = 0xFF000000 | (v << 16) | (v << 8) | v;
    }
    bitmap.setPixels(pixels, 0, w, 0, 0, w, h);
}
```

- Bitmap must be software-backed mutable `ARGB_8888` (`setMutableRequired(true)`
  during decode or a mutable copy); `setPixels` on a HARDWARE or immutable
  bitmap throws and crashes the job.
- Run `fillNoise` on the single-thread `ExecutorService`, never the main thread.
- Test determinism: same seed twice yields equal pixel arrays; distinct nonzero
  seeds diverge; alpha byte is always `0xFF`.
