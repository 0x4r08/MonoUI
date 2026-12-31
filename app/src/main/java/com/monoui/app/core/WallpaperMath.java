package com.monoui.app.core;

/**
 * Pure-Java graphics math for the Wallpaper Studio: Rec.601 ColorMatrix recipes,
 * center-crop geometry, power-of-two downsampling, target wallpaper bounds, and
 * deterministic xorshift32 noise. Zero Android imports so all logic is JVM-testable.
 */
public final class WallpaperMath {

    public enum BwFilterPreset {
        TRUE_GRAYSCALE,
        NOIR_HIGH_CONTRAST,
        OLED_DIMMED,
        SOFT_MATTE
    }

    public enum ProceduralStyle {
        PURE_AMOLED,
        MINIMAL_GRID,
        MONO_NOISE,
        VIGNETTE_SLATE
    }

    public enum WallpaperTarget {
        BOTH,
        HOME,
        LOCK
    }

    /**
     * WallpaperColors seed palette for MonoLiveWallpaperService. Values match
     * Android's WallpaperColors color hint contract for light/dark surfaces.
     */
    public enum LiveColorSeed {
        PURE_DARK("Pure Neutral", 0xFF000000, 0xFF1A1A1A, 0xFF404040, true),
        SOFT_SLATE("Cool Slate", 0xFF3E4A59, 0xFF20262E, 0xFF6B7C93, true),
        WARM_ASH("Warm Ash", 0xFF4F4A45, 0xFF24211E, 0xFF8C8279, true),
        MONO_LIGHT("Silver Light", 0xFFE5E5E5, 0xFFBDBDBD, 0xFF757575, false);

        public final String label;
        public final int primaryArgb;
        public final int secondaryArgb;
        public final int tertiaryArgb;
        public final boolean darkBackground;

        LiveColorSeed(String label, int primaryArgb, int secondaryArgb, int tertiaryArgb,
                boolean darkBackground) {
            this.label = label;
            this.primaryArgb = primaryArgb;
            this.secondaryArgb = secondaryArgb;
            this.tertiaryArgb = tertiaryArgb;
            this.darkBackground = darkBackground;
        }

        /** Null-safe, case-insensitive lookup with PURE_DARK as the safe default. */
        public static LiveColorSeed fromName(String name) {
            if (name == null) {
                return PURE_DARK;
            }
            String normalized = name.trim();
            for (LiveColorSeed seed : values()) {
                if (seed.name().equalsIgnoreCase(normalized)) {
                    return seed;
                }
            }
            return PURE_DARK;
        }
    }

    /** WallpaperColors.HINT_SUPPORTS_DARK_TEXT. */
    public static final int HINT_SUPPORTS_DARK_TEXT = 1;
    /** WallpaperColors.HINT_SUPPORTS_DARK_THEME. */
    public static final int HINT_SUPPORTS_DARK_THEME = 2;
    private static final int MAX_SCRIM_PERCENT = 85;
    private static final int ARGB_ALPHA_MAX = 255;

    private static final float[] TRUE_GRAYSCALE = {
        0.299f, 0.587f, 0.114f, 0f, 0f,
        0.299f, 0.587f, 0.114f, 0f, 0f,
        0.299f, 0.587f, 0.114f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    };
    private static final float[] NOIR_HIGH_CONTRAST = {
        0.4485f, 0.8805f, 0.171f, 0f, -76.5f,
        0.4485f, 0.8805f, 0.171f, 0f, -76.5f,
        0.4485f, 0.8805f, 0.171f, 0f, -76.5f,
        0f, 0f, 0f, 1f, 0f
    };
    private static final float[] OLED_DIMMED = {
        0.22425f, 0.44025f, 0.0855f, 0f, 0f,
        0.22425f, 0.44025f, 0.0855f, 0f, 0f,
        0.22425f, 0.44025f, 0.0855f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    };
    private static final float[] SOFT_MATTE = {
        0.2392f, 0.4696f, 0.0912f, 0f, 20.4f,
        0.2392f, 0.4696f, 0.0912f, 0f, 20.4f,
        0.2392f, 0.4696f, 0.0912f, 0f, 20.4f,
        0f, 0f, 0f, 1f, 0f
    };

    private static final int FALLBACK_WIDTH = 1080;
    private static final int FALLBACK_HEIGHT = 2400;
    private static final int MAX_DECODE_LONG_EDGE = 3840;
    private static final int NONZERO_SEED_FALLBACK = 0x6D2B79F5;
    private static final int WALLPAPER_MATRIX_LENGTH = 20;
    private static final int CHANNEL_MAX = 255;

    private WallpaperMath() {
    }

    /** Returns a fresh 20-float 4x5 ColorMatrix for the requested B&W preset. */
    public static float[] buildGrayscaleColorMatrix(BwFilterPreset preset) {
        if (preset == null) {
            return TRUE_GRAYSCALE.clone();
        }
        switch (preset) {
            case NOIR_HIGH_CONTRAST:
                return NOIR_HIGH_CONTRAST.clone();
            case OLED_DIMMED:
                return OLED_DIMMED.clone();
            case SOFT_MATTE:
                return SOFT_MATTE.clone();
            case TRUE_GRAYSCALE:
            default:
                return TRUE_GRAYSCALE.clone();
        }
    }

    /**
     * Applies a 4x5 row-major ColorMatrix to an opaque RGB pixel, rounding and
     * clamping each output channel to [0, 255].
     */
    public static int[] applyMatrixToRgb(float[] matrix, int r, int g, int b) {
        if (matrix == null || matrix.length < WALLPAPER_MATRIX_LENGTH) {
            throw new IllegalArgumentException("ColorMatrix must contain 20 floats");
        }
        int red = applyRow(matrix, 0, r, g, b);
        int green = applyRow(matrix, 5, r, g, b);
        int blue = applyRow(matrix, 10, r, g, b);
        return new int[] {red, green, blue};
    }

    private static int applyRow(float[] matrix, int offset, int r, int g, int b) {
        double value = matrix[offset] * r
            + matrix[offset + 1] * g
            + matrix[offset + 2] * b
            + matrix[offset + 3] * CHANNEL_MAX
            + matrix[offset + 4];
        long rounded = Math.round(value);
        if (rounded < 0L) {
            return 0;
        }
        if (rounded > CHANNEL_MAX) {
            return CHANNEL_MAX;
        }
        return (int) rounded;
    }

    /**
     * Returns the smallest power-of-two sample factor keeping the decoded long edge
     * within the 3840px safety cap (or the requested minimum dimensions when larger).
     */
    public static int computeDownsampleFactor(int srcW, int srcH, int reqW, int reqH) {
        if (srcW <= 0 || srcH <= 0 || reqW <= 0 || reqH <= 0) {
            throw new IllegalArgumentException("Dimensions must be positive");
        }
        long maxDim = Math.max(srcW, srcH);
        long cap = Math.max(MAX_DECODE_LONG_EDGE, Math.max(reqW, reqH));
        long sample = 1L;
        while ((maxDim + sample - 1L) / sample > cap) {
            sample <<= 1;
            if (sample > Integer.MAX_VALUE) {
                throw new IllegalStateException("Sample size overflow");
            }
        }
        return (int) sample;
    }

    /**
     * Computes a centered source crop rectangle [left, top, right, bottom] matching
     * the target aspect ratio without stretching. Uses long math and symmetric floor offsets.
     */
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
            cropW = Math.max(1L, Math.min(sw, (tw * sh) / th));
            cropH = sh;
            cropX = (sw - cropW) / 2L;
            cropY = 0L;
        } else {
            cropW = sw;
            cropH = Math.max(1L, Math.min(sh, (th * sw) / tw));
            cropX = 0L;
            cropY = (sh - cropH) / 2L;
        }
        return new int[] {(int) cropX, (int) cropY, (int) (cropX + cropW), (int) (cropY + cropH)};
    }

    /**
     * Resolves safe output wallpaper dimensions. Phones are portrait-normalized so a
     * temporarily rotated window never stretches the wallpaper; tablets/foldables keep
     * their natural orientation and aspect, capped at 3840px on the longest side.
     */
    public static int[] computeTargetWallpaperBounds(int windowW, int windowH,
            int desiredMinW, int desiredMinH, boolean isTabletOrLargeScreen) {
        if (windowW <= 0 || windowH <= 0) {
            return new int[] {FALLBACK_WIDTH, FALLBACK_HEIGHT};
        }
        int width = windowW;
        int height = windowH;
        if (!isTabletOrLargeScreen) {
            width = Math.min(windowW, windowH);
            height = Math.max(windowW, windowH);
            if (desiredMinW > 0 && desiredMinH > 0
                    && (width < desiredMinW || height < desiredMinH)) {
                double scale = Math.max(
                    (double) desiredMinW / width,
                    (double) desiredMinH / height);
                width = (int) Math.ceil(width * scale - 1e-9);
                height = (int) Math.ceil(height * scale - 1e-9);
            }
        }
        int longest = Math.max(width, height);
        if (longest > MAX_DECODE_LONG_EDGE) {
            double scale = (double) MAX_DECODE_LONG_EDGE / longest;
            width = Math.max(1, Math.min(MAX_DECODE_LONG_EDGE, (int) Math.round(width * scale)));
            height = Math.max(1, Math.min(MAX_DECODE_LONG_EDGE, (int) Math.round(height * scale)));
            if (Math.max(width, height) > MAX_DECODE_LONG_EDGE) {
                if (width >= height) {
                    width = MAX_DECODE_LONG_EDGE;
                } else {
                    height = MAX_DECODE_LONG_EDGE;
                }
            }
        }
        return new int[] {width, height};
    }

    /**
     * Generates deterministic opaque grayscale ARGB pixels using xorshift32 (13/17/5).
     * A zero seed is replaced with a fixed nonzero constant so it never collapses to black.
     */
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
        int x = seed == 0 ? NONZERO_SEED_FALLBACK : seed;
        int span = high - low;
        int pixelCount = width * height;
        int[] pixels = new int[pixelCount];
        for (int i = 0; i < pixelCount; i++) {
            x ^= x << 13;
            x ^= x >>> 17;
            x ^= x << 5;
            int raw = x & 0xFF;
            int lum = low + (int) (((long) raw * span) / CHANNEL_MAX);
            pixels[i] = 0xFF000000 | (lum << 16) | (lum << 8) | lum;
        }
        return pixels;
    }

    /**
     * Returns the WallpaperColors hint bitmask for the seed background:
     * light backgrounds request dark text (1), dark backgrounds request dark theme (2).
     */
    public static int computeLiveWallpaperHints(boolean darkBackground) {
        return darkBackground ? HINT_SUPPORTS_DARK_THEME : HINT_SUPPORTS_DARK_TEXT;
    }

    /**
     * Clamps the home scrim percentage to [0, 85] and converts it to an ARGB black
     * alpha byte in [0, 217].
     */
    public static int clampScrimAlpha(int percent) {
        int clamped = Math.max(0, Math.min(MAX_SCRIM_PERCENT, percent));
        return Math.round(clamped * (float) ARGB_ALPHA_MAX / 100f);
    }

    /**
     * Clamps the wallpaper blur percentage to [0, 100] and maps it linearly to a
     * RenderEffect blur radius in [0f, 32f] pixels.
     */
    public static float clampBlurRadius(int percent) {
        int clamped = Math.max(0, Math.min(100, percent));
        return clamped * 32f / 100f;
    }

    private static int clampChannel(int value) {
        if (value < 0) {
            return 0;
        }
        if (value > CHANNEL_MAX) {
            return CHANNEL_MAX;
        }
        return value;
    }
}
