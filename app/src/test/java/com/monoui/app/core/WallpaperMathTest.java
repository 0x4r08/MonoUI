package com.monoui.app.core;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.Arrays;

import org.junit.Test;

public class WallpaperMathTest {

    private static final int[][] COLOR_SAMPLES = {
        {0, 0, 0}, {255, 255, 255}, {255, 0, 0}, {0, 255, 0}, {0, 0, 255},
        {255, 255, 0}, {0, 255, 255}, {255, 0, 255}, {128, 128, 128},
        {1, 2, 3}, {17, 200, 99}, {254, 1, 130}, {64, 192, 33}, {12, 240, 77}
    };

    @Test
    public void utilityClassCannotBeInstantiated() throws Exception {
        Constructor<WallpaperMath> constructor = WallpaperMath.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(constructor.getModifiers()));
    }

    // ------------------------------------------------------------------
    // ColorMatrix recipes
    // ------------------------------------------------------------------

    @Test
    public void buildGrayscaleColorMatrixMatchesExactRec601Constants() {
        assertArrayEquals(new float[] {
            0.299f, 0.587f, 0.114f, 0f, 0f,
            0.299f, 0.587f, 0.114f, 0f, 0f,
            0.299f, 0.587f, 0.114f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        }, WallpaperMath.buildGrayscaleColorMatrix(WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE), 0.00001f);

        assertArrayEquals(new float[] {
            0.4485f, 0.8805f, 0.171f, 0f, -76.5f,
            0.4485f, 0.8805f, 0.171f, 0f, -76.5f,
            0.4485f, 0.8805f, 0.171f, 0f, -76.5f,
            0f, 0f, 0f, 1f, 0f
        }, WallpaperMath.buildGrayscaleColorMatrix(WallpaperMath.BwFilterPreset.NOIR_HIGH_CONTRAST), 0.00001f);

        assertArrayEquals(new float[] {
            0.22425f, 0.44025f, 0.0855f, 0f, 0f,
            0.22425f, 0.44025f, 0.0855f, 0f, 0f,
            0.22425f, 0.44025f, 0.0855f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        }, WallpaperMath.buildGrayscaleColorMatrix(WallpaperMath.BwFilterPreset.OLED_DIMMED), 0.00001f);

        assertArrayEquals(new float[] {
            0.2392f, 0.4696f, 0.0912f, 0f, 20.4f,
            0.2392f, 0.4696f, 0.0912f, 0f, 20.4f,
            0.2392f, 0.4696f, 0.0912f, 0f, 20.4f,
            0f, 0f, 0f, 1f, 0f
        }, WallpaperMath.buildGrayscaleColorMatrix(WallpaperMath.BwFilterPreset.SOFT_MATTE), 0.00001f);
    }

    @Test
    public void buildGrayscaleColorMatrixNullFallsBackToTrueGrayscaleCopy() {
        float[] fallback = WallpaperMath.buildGrayscaleColorMatrix(null);
        float[] expected = WallpaperMath.buildGrayscaleColorMatrix(WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE);
        assertEquals(20, fallback.length);
        assertArrayEquals(expected, fallback, 0.0f);
        fallback[0] = 123f;
        assertEquals(0.299f,
            WallpaperMath.buildGrayscaleColorMatrix(WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE)[0], 0.0f);
    }

    @Test
    public void everyMatrixPreservesAlphaRowAndProducesEqualGrayChannelsWithinBounds() {
        for (WallpaperMath.BwFilterPreset preset : WallpaperMath.BwFilterPreset.values()) {
            float[] matrix = WallpaperMath.buildGrayscaleColorMatrix(preset);
            assertEquals(20, matrix.length);
            assertEquals("alpha row R " + preset, 0f, matrix[15], 0f);
            assertEquals("alpha row G " + preset, 0f, matrix[16], 0f);
            assertEquals("alpha row B " + preset, 0f, matrix[17], 0f);
            assertEquals("alpha row A " + preset, 1f, matrix[18], 0f);
            assertEquals("alpha row offset " + preset, 0f, matrix[19], 0f);

            for (int[] color : COLOR_SAMPLES) {
                int[] out = WallpaperMath.applyMatrixToRgb(matrix, color[0], color[1], color[2]);
                assertEquals(3, out.length);
                for (int channel : out) {
                    assertTrue("out of range " + channel + " for " + preset + " " + Arrays.toString(color),
                        channel >= 0 && channel <= 255);
                }
                assertEquals("R!=G " + preset + " " + Arrays.toString(color), out[0], out[1]);
                assertEquals("G!=B " + preset + " " + Arrays.toString(color), out[1], out[2]);
            }
        }
    }

    @Test
    public void presetsDifferInContrastAndBrightness() {
        float[] trueGray = WallpaperMath.buildGrayscaleColorMatrix(WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE);
        float[] noir = WallpaperMath.buildGrayscaleColorMatrix(WallpaperMath.BwFilterPreset.NOIR_HIGH_CONTRAST);
        float[] oled = WallpaperMath.buildGrayscaleColorMatrix(WallpaperMath.BwFilterPreset.OLED_DIMMED);
        float[] matte = WallpaperMath.buildGrayscaleColorMatrix(WallpaperMath.BwFilterPreset.SOFT_MATTE);

        int[] midTrue = WallpaperMath.applyMatrixToRgb(trueGray, 128, 128, 128);
        int[] midNoir = WallpaperMath.applyMatrixToRgb(noir, 128, 128, 128);
        int[] midOled = WallpaperMath.applyMatrixToRgb(oled, 128, 128, 128);
        int[] midMatte = WallpaperMath.applyMatrixToRgb(matte, 128, 128, 128);
        assertEquals(128, midTrue[0]);
        assertEquals(96, midOled[0]);
        assertEquals(123, midMatte[0]);
        assertEquals(116, midNoir[0]);
        assertNotEquals(midTrue[0], midNoir[0]);
        assertNotEquals(midTrue[0], midOled[0]);
        assertNotEquals(midTrue[0], midMatte[0]);

        assertEquals(0, WallpaperMath.applyMatrixToRgb(noir, 30, 30, 30)[0]);
        assertEquals(254, WallpaperMath.applyMatrixToRgb(noir, 220, 220, 220)[0]);
        assertEquals(255, WallpaperMath.applyMatrixToRgb(noir, 255, 255, 255)[0]);
        assertEquals(224, WallpaperMath.applyMatrixToRgb(matte, 255, 255, 255)[0]);
        assertEquals(20, WallpaperMath.applyMatrixToRgb(matte, 0, 0, 0)[0]);
        assertEquals(0, WallpaperMath.applyMatrixToRgb(oled, 0, 0, 0)[0]);
        assertEquals(191, WallpaperMath.applyMatrixToRgb(oled, 255, 255, 255)[0]);
    }

    @Test
    public void applyMatrixRoundsAndClampsOutOfRangeChannelResults() {
        float[] identity = {
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        };
        assertArrayEquals(new int[] {1, 2, 3}, WallpaperMath.applyMatrixToRgb(identity, 1, 2, 3));
        float[] extreme = {
            2f, 0f, 0f, 0f, 40f,
            0f, 2f, 0f, 0f, -100f,
            0f, 0f, 1f, 0f, 100.6f,
            0f, 0f, 0f, 1f, 0f
        };
        assertArrayEquals(new int[] {255, 0, 101}, WallpaperMath.applyMatrixToRgb(extreme, 200, 20, 0));
    }

    // ------------------------------------------------------------------
    // Downsampling
    // ------------------------------------------------------------------

    @Test
    public void computeDownsampleFactorHandlesTinyExact4kAnd108mpSources() {
        assertEquals(1, WallpaperMath.computeDownsampleFactor(100, 100, 1080, 1920));
        assertEquals(1, WallpaperMath.computeDownsampleFactor(1080, 1920, 1080, 1920));
        assertEquals(1, WallpaperMath.computeDownsampleFactor(3840, 2160, 1080, 1920));
        assertEquals(4, WallpaperMath.computeDownsampleFactor(12000, 9000, 1080, 1920));
        assertEquals(4, WallpaperMath.computeDownsampleFactor(12000, 9000, 3840, 3840));
        assertEquals(4, WallpaperMath.computeDownsampleFactor(12000, 9000, 2560, 1600));
    }

    @Test
    public void computeDownsampleFactorIsAlwaysPowerOfTwoAndCapsDecodedLongEdge() {
        int[][] sources = {
            {12000, 9000, 1080, 1920},
            {9000, 12000, 1080, 2400},
            {8000, 6000, 2560, 1600},
            {7680, 4320, 1080, 1920},
            {24000, 18000, 3840, 2160},
            {3840, 3800, 1080, 1920}
        };
        for (int[] source : sources) {
            int factor = WallpaperMath.computeDownsampleFactor(source[0], source[1], source[2], source[3]);
            assertTrue("power of two " + factor, factor >= 1 && (factor & (factor - 1)) == 0);
            int maxDim = Math.max(source[0], source[1]);
            long decodedLongEdge = (maxDim + factor - 1L) / factor;
            assertTrue("decoded long edge " + decodedLongEdge + " exceeds 3840 for factor " + factor,
                decodedLongEdge <= 3840);
        }
    }

    @Test
    public void computeDownsampleFactorRejectsInvalidDimensions() {
        int[][] invalid = {
            {0, 100, 10, 10},
            {100, 0, 10, 10},
            {100, 100, 0, 10},
            {100, 100, 10, 0},
            {-1, 100, 10, 10},
            {100, -1, 10, 10},
            {100, 100, -1, 10},
            {100, 100, 10, -1}
        };
        for (int[] args : invalid) {
            try {
                WallpaperMath.computeDownsampleFactor(args[0], args[1], args[2], args[3]);
                fail("Expected IllegalArgumentException for " + Arrays.toString(args));
            } catch (IllegalArgumentException expected) {
                // expected
            }
        }
    }

    // ------------------------------------------------------------------
    // Center crop
    // ------------------------------------------------------------------

    @Test
    public void computeCenterCropRectMatchesReferenceExamples() {
        assertArrayEquals(new int[] {1156, 0, 1156 + 1687, 3000},
            WallpaperMath.computeCenterCropRect(4000, 3000, 1080, 1920));
        assertArrayEquals(new int[] {0, 1156, 3000, 1156 + 1687},
            WallpaperMath.computeCenterCropRect(3000, 4000, 1920, 1080));
        assertArrayEquals(new int[] {0, 0, 1000, 1000},
            WallpaperMath.computeCenterCropRect(1000, 1000, 500, 500));
        assertArrayEquals(new int[] {0, 0, 1, 1},
            WallpaperMath.computeCenterCropRect(1, 1, 1, 1));
        assertArrayEquals(new int[] {0, 0, 2560, 1600},
            WallpaperMath.computeCenterCropRect(2560, 1600, 2560, 1600));
    }

    @Test
    public void computeCenterCropRectProducesCenteredValidBoundsMatchingAspectWithinTwoPercent() {
        int[][] cases = {
            {4000, 3000, 1080, 1920},
            {3000, 4000, 1920, 1080},
            {1080, 2400, 1080, 2400},
            {2400, 1080, 1080, 2400},
            {4000, 1000, 1080, 1920},
            {1000, 4000, 1920, 1080},
            {2560, 1600, 1920, 1200},
            {1920, 1200, 2560, 1600},
            {3000, 3000, 1080, 1920},
            {1920, 1080, 1080, 1920}
        };
        for (int[] c : cases) {
            int[] rect = WallpaperMath.computeCenterCropRect(c[0], c[1], c[2], c[3]);
            assertEquals(4, rect.length);
            int left = rect[0];
            int top = rect[1];
            int right = rect[2];
            int bottom = rect[3];
            assertTrue("left<0 " + Arrays.toString(c), left >= 0);
            assertTrue("top<0 " + Arrays.toString(c), top >= 0);
            assertTrue("right>srcW " + Arrays.toString(c), right <= c[0]);
            assertTrue("bottom>srcH " + Arrays.toString(c), bottom <= c[1]);
            int cropW = right - left;
            int cropH = bottom - top;
            assertTrue("cropW<=0 " + Arrays.toString(c), cropW >= 1);
            assertTrue("cropH<=0 " + Arrays.toString(c), cropH >= 1);
            double cropAspect = (double) cropW / cropH;
            double targetAspect = (double) c[2] / c[3];
            double error = Math.abs(cropAspect - targetAspect) / targetAspect;
            assertTrue("aspect error " + error + " for " + Arrays.toString(c), error <= 0.02);
            assertTrue("not centered X " + Arrays.toString(c), Math.abs(left - (c[0] - right)) <= 1);
            assertTrue("not centered Y " + Arrays.toString(c), Math.abs(top - (c[1] - bottom)) <= 1);
            boolean cropX = cropW < c[0];
            boolean cropY = cropH < c[1];
            assertFalse("crops both axes " + Arrays.toString(c), cropX && cropY);
        }
    }

    @Test
    public void computeCenterCropRectHandlesExtremeAspectRatiosWithinBounds() {
        int[] extreme = WallpaperMath.computeCenterCropRect(10000, 1, 1, 10000);
        assertTrue(extreme[0] >= 0 && extreme[1] >= 0);
        assertTrue(extreme[2] <= 10000 && extreme[3] <= 1);
        assertTrue(extreme[2] - extreme[0] >= 1 && extreme[3] - extreme[1] >= 1);
    }

    @Test
    public void computeCenterCropRectRejectsNonPositiveDimensions() {
        int[][] invalid = {
            {0, 100, 10, 10}, {100, 0, 10, 10}, {100, 100, 0, 10}, {100, 100, 10, 0},
            {-1, 100, 10, 10}, {100, -1, 10, 10}, {100, 100, -1, 10}, {100, 100, 10, -1}
        };
        for (int[] args : invalid) {
            try {
                WallpaperMath.computeCenterCropRect(args[0], args[1], args[2], args[3]);
                fail("Expected IllegalArgumentException for " + Arrays.toString(args));
            } catch (IllegalArgumentException expected) {
                // expected
            }
        }
    }

    // ------------------------------------------------------------------
    // Target wallpaper bounds
    // ------------------------------------------------------------------

    @Test
    public void computeTargetWallpaperBoundsNormalizesPhonePortraitAndKeepsTabletAspect() {
        assertArrayEquals(new int[] {1080, 2400},
            WallpaperMath.computeTargetWallpaperBounds(2400, 1080, 1080, 1920, false));
        assertArrayEquals(new int[] {1080, 2400},
            WallpaperMath.computeTargetWallpaperBounds(2400, 1080, 0, 0, false));
        assertArrayEquals(new int[] {1080, 2400},
            WallpaperMath.computeTargetWallpaperBounds(1080, 2400, 1080, 2400, false));
        assertArrayEquals(new int[] {2560, 1600},
            WallpaperMath.computeTargetWallpaperBounds(2560, 1600, 1080, 1920, true));
        assertArrayEquals(new int[] {2560, 1600},
            WallpaperMath.computeTargetWallpaperBounds(2560, 1600, 0, 0, true));
        assertArrayEquals(new int[] {1600, 2560},
            WallpaperMath.computeTargetWallpaperBounds(1600, 2560, 0, 0, true));
    }

    @Test
    public void computeTargetWallpaperBoundsCapsOversizedTabletsAt3840() {
        int[] eightK = WallpaperMath.computeTargetWallpaperBounds(7680, 4320, 0, 0, true);
        assertEquals(3840, Math.max(eightK[0], eightK[1]));
        double aspect = (double) eightK[0] / eightK[1];
        assertEquals(16.0 / 9.0, aspect, 0.01);
        assertArrayEquals(new int[] {2160, 3840},
            WallpaperMath.computeTargetWallpaperBounds(4320, 7680, 0, 0, true));
    }

    @Test
    public void computeTargetWallpaperBoundsFallsBackOnInvalidWindowBounds() {
        int[][] invalid = {{0, 0}, {-1, 100}, {100, -1}, {0, 2400}, {1080, 0}};
        for (int[] bounds : invalid) {
            assertArrayEquals(new int[] {1080, 2400},
                WallpaperMath.computeTargetWallpaperBounds(bounds[0], bounds[1], 0, 0, false));
            assertArrayEquals(new int[] {1080, 2400},
                WallpaperMath.computeTargetWallpaperBounds(bounds[0], bounds[1], 0, 0, true));
        }
    }

    @Test
    public void computeTargetWallpaperBoundsHonorsPhoneDesiredMinWithoutBreakingPortrait() {
        assertArrayEquals(new int[] {1080, 1920},
            WallpaperMath.computeTargetWallpaperBounds(720, 1280, 1080, 1920, false));
        assertArrayEquals(new int[] {1080, 2400},
            WallpaperMath.computeTargetWallpaperBounds(1080, 2400, 1080, 1920, false));
    }

    // ------------------------------------------------------------------
    // Procedural noise
    // ------------------------------------------------------------------

    @Test
    public void generateNoisePixelsIsDeterministicOpaqueGrayAndWithinBounds() {
        int w = 64;
        int h = 48;
        int[] first = WallpaperMath.generateNoisePixels(w, h, 0x12345678, 40, 80);
        int[] second = WallpaperMath.generateNoisePixels(w, h, 0x12345678, 40, 80);
        int[] other = WallpaperMath.generateNoisePixels(w, h, 0x12345679, 40, 80);
        assertEquals(w * h, first.length);
        assertArrayEquals(first, second);
        assertFalse("distinct seeds must diverge", Arrays.equals(first, other));
        int distinct = 0;
        int last = -1;
        for (int pixel : first) {
            assertEquals("alpha must be opaque", 0xFF, (pixel >>> 24) & 0xFF);
            int r = (pixel >>> 16) & 0xFF;
            int g = (pixel >>> 8) & 0xFF;
            int b = pixel & 0xFF;
            assertEquals(r, g);
            assertEquals(g, b);
            assertTrue("lum below min: " + r, r >= 40);
            assertTrue("lum above max: " + r, r <= 80);
            if (r != last) {
                distinct++;
                last = r;
            }
        }
        assertTrue("expected gray variation", distinct > 2);
    }

    @Test
    public void generateNoisePixelsGuardsZeroSeedAndClampsRange() {
        int[] zeroA = WallpaperMath.generateNoisePixels(32, 32, 0, 0, 255);
        int[] zeroB = WallpaperMath.generateNoisePixels(32, 32, 0, 0, 255);
        assertNotNull(zeroA);
        assertArrayEquals(zeroA, zeroB);
        int firstLum = zeroA[0] & 0xFF;
        boolean sawDifferent = false;
        for (int pixel : zeroA) {
            assertEquals(0xFF, (pixel >>> 24) & 0xFF);
            int lum = pixel & 0xFF;
            assertTrue(lum >= 0 && lum <= 255);
            if (lum != firstLum) {
                sawDifferent = true;
            }
        }
        assertTrue("zero seed must not collapse to all-black", sawDifferent);

        int[] clamped = WallpaperMath.generateNoisePixels(16, 16, 7, -50, 999);
        for (int pixel : clamped) {
            int lum = pixel & 0xFF;
            assertTrue(lum >= 0 && lum <= 255);
        }

        int[] inverted = WallpaperMath.generateNoisePixels(16, 16, 9, 200, 50);
        for (int pixel : inverted) {
            int lum = pixel & 0xFF;
            assertTrue("inverted range should normalize to [50,200]: " + lum, lum >= 50 && lum <= 200);
        }
    }

    @Test
    public void generateNoisePixelsRejectsNonPositiveDimensions() {
        int[][] invalid = {{0, 10}, {10, 0}, {-1, 10}, {10, -1}};
        for (int[] dims : invalid) {
            try {
                WallpaperMath.generateNoisePixels(dims[0], dims[1], 1, 0, 255);
                fail("Expected IllegalArgumentException for " + Arrays.toString(dims));
            } catch (IllegalArgumentException expected) {
                // expected
            }
        }
    }

    // ------------------------------------------------------------------
    // Live wallpaper color seeds and scrim math
    // ------------------------------------------------------------------

    @Test
    public void liveColorSeedsMatchDocumentedPaletteExactly() {
        assertEquals(4, WallpaperMath.LiveColorSeed.values().length);
        assertLiveSeed(WallpaperMath.LiveColorSeed.PURE_DARK,
            "Pure Neutral", 0xFF000000, 0xFF1A1A1A, 0xFF404040, true);
        assertLiveSeed(WallpaperMath.LiveColorSeed.SOFT_SLATE,
            "Cool Slate", 0xFF3E4A59, 0xFF20262E, 0xFF6B7C93, true);
        assertLiveSeed(WallpaperMath.LiveColorSeed.WARM_ASH,
            "Warm Ash", 0xFF4F4A45, 0xFF24211E, 0xFF8C8279, true);
        assertLiveSeed(WallpaperMath.LiveColorSeed.MONO_LIGHT,
            "Silver Light", 0xFFE5E5E5, 0xFFBDBDBD, 0xFF757575, false);
    }

    private static void assertLiveSeed(WallpaperMath.LiveColorSeed seed, String label,
            int primary, int secondary, int tertiary, boolean darkBackground) {
        assertEquals(label, seed.label);
        assertEquals(primary, seed.primaryArgb);
        assertEquals(secondary, seed.secondaryArgb);
        assertEquals(tertiary, seed.tertiaryArgb);
        assertEquals(darkBackground, seed.darkBackground);
    }

    @Test
    public void liveWallpaperColorHintsMatchWallpaperColorsBitmask() {
        assertEquals(1, WallpaperMath.HINT_SUPPORTS_DARK_TEXT);
        assertEquals(2, WallpaperMath.HINT_SUPPORTS_DARK_THEME);
        assertEquals(WallpaperMath.HINT_SUPPORTS_DARK_THEME,
            WallpaperMath.computeLiveWallpaperHints(true));
        assertEquals(2, WallpaperMath.computeLiveWallpaperHints(true));
        assertEquals(WallpaperMath.HINT_SUPPORTS_DARK_TEXT,
            WallpaperMath.computeLiveWallpaperHints(false));
        assertEquals(1, WallpaperMath.computeLiveWallpaperHints(false));
        for (WallpaperMath.LiveColorSeed seed : WallpaperMath.LiveColorSeed.values()) {
            int expected = seed.darkBackground
                ? WallpaperMath.HINT_SUPPORTS_DARK_THEME
                : WallpaperMath.HINT_SUPPORTS_DARK_TEXT;
            assertEquals("seed " + seed, expected,
                WallpaperMath.computeLiveWallpaperHints(seed.darkBackground));
        }
    }

    @Test
    public void liveWallpaperVisibilityPolicyPreservesCompletedSurface() {
        assertFalse(LiveWallpaperRenderPolicy.shouldMarkDirtyAfterVisibilityLost(false));
        assertTrue(LiveWallpaperRenderPolicy.shouldMarkDirtyAfterVisibilityLost(true));
        assertFalse(LiveWallpaperRenderPolicy.shouldRenderOnVisibilityGained(false));
        assertTrue(LiveWallpaperRenderPolicy.shouldRenderOnVisibilityGained(true));
    }

    @Test
    public void liveWallpaperRequestRenderRequiresVisibleDirtyPositiveSurface() {
        assertTrue(LiveWallpaperRenderPolicy.shouldRequestRender(true, true, 1080, 2400));
        assertFalse(LiveWallpaperRenderPolicy.shouldRequestRender(false, true, 1080, 2400));
        assertFalse(LiveWallpaperRenderPolicy.shouldRequestRender(true, false, 1080, 2400));
        assertFalse(LiveWallpaperRenderPolicy.shouldRequestRender(true, true, 0, 2400));
        assertFalse(LiveWallpaperRenderPolicy.shouldRequestRender(true, true, 1080, 0));
        assertFalse(LiveWallpaperRenderPolicy.shouldRequestRender(true, true, -1, -1));
    }

    @Test
    public void clampScrimAlphaClampsBoundsAndRoundsToArgbAlpha() {
        assertEquals(0, WallpaperMath.clampScrimAlpha(-10));
        assertEquals(0, WallpaperMath.clampScrimAlpha(0));
        assertEquals(128, WallpaperMath.clampScrimAlpha(50));
        assertEquals(217, WallpaperMath.clampScrimAlpha(85));
        assertEquals(217, WallpaperMath.clampScrimAlpha(150));
        assertEquals(0, WallpaperMath.clampScrimAlpha(Integer.MIN_VALUE));
        assertEquals(217, WallpaperMath.clampScrimAlpha(Integer.MAX_VALUE));

        int previous = -1;
        for (int percent = -20; percent <= 150; percent++) {
            int alpha = WallpaperMath.clampScrimAlpha(percent);
            assertTrue("alpha in range " + alpha, alpha >= 0 && alpha <= 217);
            assertTrue("monotonic at " + percent, alpha >= previous);
            previous = alpha;
        }
    }

    @Test
    public void clampBlurRadiusMapsPercentLinearlyToZeroThrough32() {
        assertEquals(0f, WallpaperMath.clampBlurRadius(-5), 0f);
        assertEquals(0f, WallpaperMath.clampBlurRadius(0), 0f);
        assertEquals(8f, WallpaperMath.clampBlurRadius(25), 0.0001f);
        assertEquals(16f, WallpaperMath.clampBlurRadius(50), 0.0001f);
        assertEquals(24f, WallpaperMath.clampBlurRadius(75), 0.0001f);
        assertEquals(32f, WallpaperMath.clampBlurRadius(100), 0f);
        assertEquals(32f, WallpaperMath.clampBlurRadius(250), 0f);
        assertEquals(0f, WallpaperMath.clampBlurRadius(Integer.MIN_VALUE), 0f);
        assertEquals(32f, WallpaperMath.clampBlurRadius(Integer.MAX_VALUE), 0f);
        float previous = -1f;
        for (int percent = -10; percent <= 110; percent++) {
            float radius = WallpaperMath.clampBlurRadius(percent);
            assertTrue("radius in [0,32]: " + radius, radius >= 0f && radius <= 32f);
            assertTrue("monotonic at " + percent, radius >= previous);
            previous = radius;
        }
    }

    @Test
    public void clampBlurRadiusMatchesHomeLayoutMathContract() {
        int[] samples = {-1, 0, 10, 33, 50, 99, 100, 101, 500};
        for (int percent : samples) {
            assertEquals("percent=" + percent,
                HomeLayoutMath.clampBlurRadius(percent),
                WallpaperMath.clampBlurRadius(percent), 0f);
        }
    }
}
