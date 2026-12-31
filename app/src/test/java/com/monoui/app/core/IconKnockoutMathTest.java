package com.monoui.app.core;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;

import org.junit.Test;

public class IconKnockoutMathTest {

    private static final int WHITE = 0xFFFFFFFF;
    private static final int DARK = 0xFF121212;
    private static final int RED = 0xFFC82828;

    private static int argb(int r, int g, int b, int a) {
        return ((a & 0xFF) << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    private static int alphaOf(int pixel) {
        return (pixel >>> 24) & 0xFF;
    }

    private static int redOf(int pixel) {
        return (pixel >>> 16) & 0xFF;
    }

    private static int greenOf(int pixel) {
        return (pixel >>> 8) & 0xFF;
    }

    private static int blueOf(int pixel) {
        return pixel & 0xFF;
    }

    private static void fillRect(int[] pixels, int w, int h, int left, int top, int right,
            int bottom, int color) {
        for (int y = Math.max(0, top); y < Math.min(h, bottom); y++) {
            for (int x = Math.max(0, left); x < Math.min(w, right); x++) {
                pixels[y * w + x] = color;
            }
        }
    }

    private static int[] roundedWhitePlateWithRedRingLogo(int w, int h) {
        int[] pixels = new int[w * h];
        fillRect(pixels, w, h, 0, 0, w, h, WHITE);
        int radius = Math.max(8, Math.min(w, h) / 10);
        for (int y = 0; y < radius; y++) {
            for (int x = 0; x < radius; x++) {
                if (inCornerCut(x, y, radius)) {
                    pixels[y * w + x] = 0;
                    pixels[y * w + (w - 1 - x)] = 0;
                    pixels[(h - 1 - y) * w + x] = 0;
                    pixels[(h - 1 - y) * w + (w - 1 - x)] = 0;
                }
            }
        }
        int cx = w / 2;
        int cy = h / 2;
        int outerHalf = Math.max(8, w / 5);
        int innerHalf = Math.max(4, outerHalf / 2);
        fillRect(pixels, w, h, cx - outerHalf, cy - outerHalf, cx + outerHalf, cy + outerHalf, RED);
        fillRect(pixels, w, h, cx - innerHalf, cy - innerHalf, cx + innerHalf, cy + innerHalf,
            WHITE);
        return pixels;
    }

    private static boolean inCornerCut(int x, int y, int radius) {
        int dx = radius - x;
        int dy = radius - y;
        return dx * dx + dy * dy > radius * radius;
    }

    private static void drawFilledCircle(int[] pixels, int w, int h, int cx, int cy,
            int radius, int color) {
        int r2 = radius * radius;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int dx = x - cx;
                int dy = y - cy;
                if (dx * dx + dy * dy <= r2) {
                    pixels[y * w + x] = color;
                }
            }
        }
    }

    private static void drawRing(int[] pixels, int w, int h, int cx, int cy,
            int outerRadius, int innerRadius, int color) {
        int outer2 = outerRadius * outerRadius;
        int inner2 = innerRadius * innerRadius;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int dx = x - cx;
                int dy = y - cy;
                int d2 = dx * dx + dy * dy;
                if (d2 <= outer2 && d2 > inner2) {
                    pixels[y * w + x] = color;
                }
            }
        }
    }

    private static void fillRoundedRect(int[] pixels, int w, int h, int left, int top,
            int rightExclusive, int bottomExclusive, int radius, int color) {
        int width = rightExclusive - left;
        int height = bottomExclusive - top;
        int farX = width - 1 - radius;
        int farY = height - 1 - radius;
        for (int y = top; y < bottomExclusive; y++) {
            for (int x = left; x < rightExclusive; x++) {
                int lx = x - left;
                int ly = y - top;
                int dx = lx < radius ? radius - lx : (lx > farX ? lx - farX : 0);
                int dy = ly < radius ? radius - ly : (ly > farY ? ly - farY : 0);
                if (dx * dx + dy * dy <= radius * radius) {
                    pixels[y * w + x] = color;
                }
            }
        }
    }

    private static void fillRoundedOutline(int[] pixels, int w, int h, int border,
            int outerRadius, int innerRadius, int color) {
        fillRoundedRect(pixels, w, h, 0, 0, w, h, outerRadius, color);
        fillRoundedRect(pixels, w, h, border, border, w - border, h - border,
            innerRadius, 0);
    }

    private static int[] roundedWhitePlate(int size, int radius) {
        int[] pixels = new int[size * size];
        int far = size - 1 - radius;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int dx = x < radius ? radius - x : (x > far ? x - far : 0);
                int dy = y < radius ? radius - y : (y > far ? y - far : 0);
                if (dx * dx + dy * dy <= radius * radius) {
                    pixels[y * size + x] = WHITE;
                }
            }
        }
        return pixels;
    }

    @Test
    public void utilityClassCannotBeInstantiated() throws Exception {
        Constructor<IconKnockoutMath> constructor =
            IconKnockoutMath.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(constructor.getModifiers()));
    }

    @Test
    public void samplesWhitePlateWithHighConfidence() {
        int w = 192;
        int h = 192;
        int[] pixels = roundedWhitePlateWithRedRingLogo(w, h);
        int[] sample = IconKnockoutMath.sampleCornerPlateColor(pixels, w, h);
        assertEquals(4, sample.length);
        assertEquals(255, sample[0]);
        assertEquals(255, sample[1]);
        assertEquals(255, sample[2]);
        assertTrue("white plate confidence should be high: " + sample[3], sample[3] >= 70);
        assertTrue(sample[3] <= 100);
    }

    @Test
    public void samplesLargeRadiusRoundedPlateFromEdgeMidpointsAndKnocksOutPlate() {
        int w = 192;
        int h = 192;
        int[] pixels = roundedWhitePlate(w, 42);
        fillRect(pixels, w, h, 72, 72, 120, 120, RED);

        int[] sample = IconKnockoutMath.sampleCornerPlateColor(pixels, w, h);
        assertTrue("red edge fallback: " + sample[0], sample[0] >= 200);
        assertTrue("green edge fallback: " + sample[1], sample[1] >= 200);
        assertTrue("blue edge fallback: " + sample[2], sample[2] >= 200);
        assertTrue("edge fallback confidence >= 45: " + sample[3], sample[3] >= 45);
        assertTrue(sample[3] <= 100);

        IconKnockoutMath.knockoutBackgroundToAlpha(pixels, w, h,
            sample[0], sample[1], sample[2], 30, 20);
        assertEquals("corner should be transparent", 0, alphaOf(pixels[0]));
        assertEquals("top edge midpoint should be transparent", 0,
            alphaOf(pixels[4 * w + 96]));
        assertEquals("left edge midpoint should be transparent", 0,
            alphaOf(pixels[96 * w + 4]));
        assertEquals("interior logo preserved", 255,
            alphaOf(pixels[96 * w + 96]));
    }

    @Test
    public void fullBleedSquareOutlineAndRoundedOutlineAreNotMisclassifiedAsPlate() {
        int w = 192;
        int h = 192;
        int[] squareOutline = new int[w * h];
        fillRect(squareOutline, w, h, 0, 0, w, 10, WHITE);
        fillRect(squareOutline, w, h, 0, h - 10, w, h, WHITE);
        fillRect(squareOutline, w, h, 0, 0, 10, h, WHITE);
        fillRect(squareOutline, w, h, w - 10, 0, w, h, WHITE);
        assertArrayEquals("10px square outline", new int[] {0, 0, 0, 0},
            IconKnockoutMath.sampleCornerPlateColor(squareOutline, w, h));

        int[] roundedOutline = new int[w * h];
        fillRoundedOutline(roundedOutline, w, h, 10, 30, 20, WHITE);
        assertArrayEquals("10px rounded outline", new int[] {0, 0, 0, 0},
            IconKnockoutMath.sampleCornerPlateColor(roundedOutline, w, h));

        int[] outlineWithGlyph = squareOutline.clone();
        fillRect(outlineWithGlyph, w, h, 76, 76, 116, 116, RED);
        int[] sample = IconKnockoutMath.sampleCornerPlateColor(outlineWithGlyph, w, h);
        assertArrayEquals("outline plus enclosed colored glyph", new int[] {0, 0, 0, 0},
            sample);
        IconKnockoutMath.knockoutBackgroundToAlpha(outlineWithGlyph, w, h,
            sample[0], sample[1], sample[2], 20, 10);
        assertEquals("outline survives non-plate knockout", 255,
            alphaOf(outlineWithGlyph[5 * w + 96]));
        assertEquals("interior glyph survives non-plate knockout", 255,
            alphaOf(outlineWithGlyph[96 * w + 96]));
    }

    @Test
    public void sparseCornerAndEdgeBlocksAreNotPlate() {
        int w = 192;
        int h = 192;
        int[] sparse = new int[w * h];
        fillRect(sparse, w, h, 0, 0, 24, 24, WHITE);
        fillRect(sparse, w, h, w - 24, 0, w, 24, WHITE);
        fillRect(sparse, w, h, 0, h - 24, 24, h, WHITE);
        fillRect(sparse, w, h, w - 24, h - 24, w, h, WHITE);
        int mid = w / 2;
        fillRect(sparse, w, h, mid - 10, 0, mid + 10, 20, WHITE);
        fillRect(sparse, w, h, mid - 10, h - 20, mid + 10, h, WHITE);
        fillRect(sparse, w, h, 0, mid - 10, 20, mid + 10, WHITE);
        fillRect(sparse, w, h, w - 20, mid - 10, w, mid + 10, WHITE);
        assertArrayEquals("sparse corner + edge blocks", new int[] {0, 0, 0, 0},
            IconKnockoutMath.sampleCornerPlateColor(sparse, w, h));
    }

    @Test
    public void truePlateEvidenceConfidenceIsBoundedAndNotSaturated() {
        int w = 192;
        int h = 192;
        int[] largeRadius = roundedWhitePlate(w, 42);
        fillRect(largeRadius, w, h, 72, 72, 120, 120, RED);
        int[] largeSample = IconKnockoutMath.sampleCornerPlateColor(largeRadius, w, h);
        assertTrue("r42 confidence >=45: " + largeSample[3], largeSample[3] >= 45);
        assertTrue("r42 confidence <=100: " + largeSample[3], largeSample[3] <= 100);
        assertTrue("r42 evidence must not saturate to 100: " + largeSample[3],
            largeSample[3] < 100);

        int[] rounded20 = roundedWhitePlate(w, 20);
        int[] rounded20Sample = IconKnockoutMath.sampleCornerPlateColor(rounded20, w, h);
        assertTrue("r20 plate confidence >=70: " + rounded20Sample[3],
            rounded20Sample[3] >= 70 && rounded20Sample[3] <= 100);

        int[] dark = new int[w * h];
        fillRect(dark, w, h, 0, 0, w, h, DARK);
        fillRect(dark, w, h, 76, 76, 116, 116, WHITE);
        int[] darkSample = IconKnockoutMath.sampleCornerPlateColor(dark, w, h);
        assertTrue("dark plate confidence >=70: " + darkSample[3],
            darkSample[3] >= 70 && darkSample[3] <= 100);
    }

    @Test
    public void framelessRingAndFilledCircleAreNotMisclassifiedAsPlate() {
        int w = 192;
        int h = 192;

        int[] ringNear = new int[w * h];
        drawRing(ringNear, w, h, 96, 96, 94, 82, WHITE);
        fillRect(ringNear, w, h, 92, 92, 100, 100, WHITE);
        assertArrayEquals("near-edge white ring", new int[] {0, 0, 0, 0},
            IconKnockoutMath.sampleCornerPlateColor(ringNear, w, h));
        IconKnockoutMath.knockoutBackgroundToAlpha(ringNear, w, h, 0, 0, 0, 20, 10);
        assertEquals(255, alphaOf(ringNear[96 * w + 96]));

        int[] ringTouch = new int[w * h];
        drawRing(ringTouch, w, h, 96, 96, 96, 84, WHITE);
        assertArrayEquals("perimeter-touching white ring", new int[] {0, 0, 0, 0},
            IconKnockoutMath.sampleCornerPlateColor(ringTouch, w, h));

        int[] circle90 = new int[w * h];
        drawFilledCircle(circle90, w, h, 96, 96, 90, WHITE);
        assertArrayEquals("radius-90 filled white circle", new int[] {0, 0, 0, 0},
            IconKnockoutMath.sampleCornerPlateColor(circle90, w, h));

        int[] circle96 = new int[w * h];
        drawFilledCircle(circle96, w, h, 96, 96, 96, WHITE);
        assertArrayEquals("radius-96 filled white circle", new int[] {0, 0, 0, 0},
            IconKnockoutMath.sampleCornerPlateColor(circle96, w, h));
    }

    @Test
    public void framelessPlusBarAndCornerSpeckAreNotMisclassifiedAsPlate() {
        int w = 192;
        int h = 192;

        int[] plus = new int[w * h];
        fillRect(plus, w, h, 72, 0, 120, h, WHITE);
        fillRect(plus, w, h, 0, 72, w, 120, WHITE);
        assertArrayEquals("plus sign spanning all edges", new int[] {0, 0, 0, 0},
            IconKnockoutMath.sampleCornerPlateColor(plus, w, h));

        int[] bar = new int[w * h];
        fillRect(bar, w, h, 0, 76, w, 116, WHITE);
        assertArrayEquals("horizontal bar touching left/right", new int[] {0, 0, 0, 0},
            IconKnockoutMath.sampleCornerPlateColor(bar, w, h));

        int[] speck = new int[w * h];
        fillRect(speck, w, h, 66, 0, 126, 60, WHITE);
        speck[0] = WHITE;
        fillRect(speck, w, h, 88, 88, 104, 104, WHITE);
        int[] sample = IconKnockoutMath.sampleCornerPlateColor(speck, w, h);
        assertArrayEquals("edge bar plus single corner pixel", new int[] {0, 0, 0, 0},
            sample);
        IconKnockoutMath.knockoutBackgroundToAlpha(speck, w, h,
            sample[0], sample[1], sample[2], 20, 10);
        assertEquals("unrelated interior marker must survive", 255,
            alphaOf(speck[96 * w + 96]));
    }

    @Test
    public void framelessCenteredGlyphWithoutPerimeterContactStaysUntouched() {
        int w = 192;
        int h = 192;
        int[] pixels = new int[w * h];
        fillRect(pixels, w, h, 72, 72, 120, 120, WHITE);
        int[] sample = IconKnockoutMath.sampleCornerPlateColor(pixels, w, h);
        assertArrayEquals(new int[] {0, 0, 0, 0}, sample);
        IconKnockoutMath.knockoutBackgroundToAlpha(pixels, w, h,
            sample[0], sample[1], sample[2], 20, 10);
        assertEquals(255, alphaOf(pixels[96 * w + 96]));
        assertEquals(0, alphaOf(pixels[0]));
    }

    @Test
    public void framelessGlyphWithTinyEdgeTouchIsNotMisclassifiedAsPlate() {
        int w = 192;
        int h = 192;
        int[] pixels = new int[w * h];
        // Narrow bar touches only the top perimeter within <20% of edge-midpoint samples.
        fillRect(pixels, w, h, 94, 0, 102, 60, WHITE);
        int[] sample = IconKnockoutMath.sampleCornerPlateColor(pixels, w, h);
        assertArrayEquals(new int[] {0, 0, 0, 0}, sample);
        IconKnockoutMath.knockoutBackgroundToAlpha(pixels, w, h,
            sample[0], sample[1], sample[2], 20, 10);
        assertEquals(255, alphaOf(pixels[5 * w + 96]));
        assertEquals(255, alphaOf(pixels[40 * w + 96]));
        assertEquals(0, alphaOf(pixels[0]));
    }

    @Test
    public void samplesDarkPlateWithHighConfidence() {
        int w = 128;
        int h = 128;
        int[] pixels = new int[w * h];
        fillRect(pixels, w, h, 0, 0, w, h, DARK);
        fillRect(pixels, w, h, 48, 48, 80, 80, WHITE);
        int[] sample = IconKnockoutMath.sampleCornerPlateColor(pixels, w, h);
        assertEquals(18, sample[0]);
        assertEquals(18, sample[1]);
        assertEquals(18, sample[2]);
        assertTrue("dark plate confidence should be high: " + sample[3], sample[3] >= 70);
    }

    @Test
    public void alreadyTransparentIconsReturnZeroConfidenceAndKeepGlyph() {
        int w = 96;
        int h = 96;
        int[] empty = new int[w * h];
        assertArrayEquals(new int[] {0, 0, 0, 0},
            IconKnockoutMath.sampleCornerPlateColor(empty, w, h));

        int[] logoOnly = new int[w * h];
        fillRect(logoOnly, w, h, 32, 32, 64, 64, WHITE);
        assertArrayEquals(new int[] {0, 0, 0, 0},
            IconKnockoutMath.sampleCornerPlateColor(logoOnly, w, h));
        IconKnockoutMath.knockoutBackgroundToAlpha(logoOnly, w, h, 0, 0, 0, 20, 10);
        assertEquals(255, alphaOf(logoOnly[48 * w + 48]));
        assertEquals(0, alphaOf(logoOnly[0]));
    }

    @Test
    public void handlesInvalidArraysSafely() {
        assertArrayEquals(new int[] {0, 0, 0, 0},
            IconKnockoutMath.sampleCornerPlateColor(null, 10, 10));
        assertArrayEquals(new int[] {0, 0, 0, 0},
            IconKnockoutMath.sampleCornerPlateColor(new int[5], 10, 10));
        assertArrayEquals(new int[] {0, 0, 0, 0},
            IconKnockoutMath.sampleCornerPlateColor(new int[100], 0, 10));
        assertArrayEquals(new int[] {0, 0, 0, 0},
            IconKnockoutMath.sampleCornerPlateColor(new int[100], 10, -1));

        IconKnockoutMath.knockoutBackgroundToAlpha(null, 10, 10, 0, 0, 0, 10, 10);
        int[] shortArray = new int[] {WHITE, WHITE};
        IconKnockoutMath.knockoutBackgroundToAlpha(shortArray, 10, 10, 255, 255, 255, 10, 10);
        assertEquals(WHITE, shortArray[0]);
        IconKnockoutMath.convertToMonochromeGlyph(null, 10, 10, 0xFFFFFF, false);
        IconKnockoutMath.convertToMonochromeGlyph(new int[2], 0, 10, 0xFFFFFF, false);
        assertArrayEquals(new int[] {0, 0, 0, 0},
            IconKnockoutMath.computeOpaqueBoundingBox(null, 0, 0, 16));
    }

    @Test
    public void knocksOutWhitePlateButPreservesInteriorLogoDetails() {
        int w = 192;
        int h = 192;
        int[] pixels = roundedWhitePlateWithRedRingLogo(w, h);
        int[] sampled = IconKnockoutMath.sampleCornerPlateColor(pixels, w, h);
        assertEquals(255, sampled[0]);
        assertEquals(255, sampled[1]);
        assertEquals(255, sampled[2]);

        IconKnockoutMath.knockoutBackgroundToAlpha(pixels, w, h,
            sampled[0], sampled[1], sampled[2], 30, 20);

        // Outer plate is transparent.
        assertEquals(0, alphaOf(pixels[10 * w + 100]));
        assertEquals(0, alphaOf(pixels[180 * w + 100]));
        // Red logo ring stays opaque.
        assertEquals(255, alphaOf(pixels[(h / 2) * w + (w / 2 - w / 5 + 2)]));
        // Enclosed white center is unreachable from the perimeter and stays opaque.
        assertEquals(255, alphaOf(pixels[(h / 2) * w + (w / 2)]));

        IconKnockoutMath.convertToMonochromeGlyph(pixels, w, h, 0xFFFFFF, false);
        assertEquals(0, alphaOf(pixels[10 * w + 100]));
        int ringPixel = pixels[(h / 2) * w + (w / 2 - w / 5 + 2)];
        assertEquals(255, alphaOf(ringPixel));
        assertEquals(255, redOf(ringPixel));
        assertEquals(255, greenOf(ringPixel));
        assertEquals(255, blueOf(ringPixel));
        int centerPixel = pixels[(h / 2) * w + (w / 2)];
        assertEquals(255, alphaOf(centerPixel));
        assertEquals(255, redOf(centerPixel));
        assertEquals(255, greenOf(centerPixel));
        assertEquals(255, blueOf(centerPixel));
    }

    @Test
    public void knocksOutDarkPlatePreservingWhiteGlyphWithoutInversion() {
        int w = 128;
        int h = 128;
        int[] pixels = new int[w * h];
        fillRect(pixels, w, h, 0, 0, w, h, DARK);
        fillRect(pixels, w, h, 48, 48, 80, 80, WHITE);

        int[] sampled = IconKnockoutMath.sampleCornerPlateColor(pixels, w, h);
        assertEquals(18, sampled[0]);
        IconKnockoutMath.knockoutBackgroundToAlpha(pixels, w, h,
            sampled[0], sampled[1], sampled[2], 30, 20);
        assertEquals(0, alphaOf(pixels[10 * w + 10]));
        int glyph = pixels[64 * w + 64];
        assertEquals(255, alphaOf(glyph));
        assertEquals(255, redOf(glyph));
        assertEquals(255, greenOf(glyph));
        assertEquals(255, blueOf(glyph));

        IconKnockoutMath.convertToMonochromeGlyph(pixels, w, h, 0xFFFFFF, false);
        int glyphOut = pixels[64 * w + 64];
        assertEquals(255, alphaOf(glyphOut));
        assertEquals(255, redOf(glyphOut));
        assertEquals(255, greenOf(glyphOut));
        assertEquals(255, blueOf(glyphOut));
        assertEquals(0, alphaOf(pixels[10 * w + 10]));
    }

    @Test
    public void featherRangeScalesAlphaLinearlyBetweenThresholdAndCutoff() {
        int w = 8;
        int h = 8;
        int[] pixels = new int[w * h];
        int base = argb(100, 100, 100, 255);
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = base;
        }
        pixels[0 * w + 0] = argb(110, 110, 110, 255); // distance ~17.3 <= threshold 30
        pixels[0 * w + 1] = argb(120, 120, 120, 255); // distance ~34.6 -> feather
        pixels[0 * w + 2] = argb(126, 126, 126, 255); // distance ~45.0 -> feather
        pixels[0 * w + 3] = argb(135, 135, 135, 255); // distance ~60.6 > cutoff 60

        int threshold = 30;
        int feather = 30;
        IconKnockoutMath.knockoutBackgroundToAlpha(pixels, w, h, 100, 100, 100,
            threshold, feather);

        assertEquals(0, alphaOf(pixels[0 * w + 0]));
        int expectedMid = (int) Math.round(255.0
            * (Math.sqrt(3.0 * 20.0 * 20.0) - threshold) / feather);
        assertEquals(expectedMid, alphaOf(pixels[0 * w + 1]));
        assertTrue(alphaOf(pixels[0 * w + 1]) > 0 && alphaOf(pixels[0 * w + 1]) < 255);
        int expectedNearCutoff = (int) Math.round(255.0
            * (Math.sqrt(3.0 * 26.0 * 26.0) - threshold) / feather);
        assertEquals(expectedNearCutoff, alphaOf(pixels[0 * w + 2]));
        assertEquals(255, alphaOf(pixels[0 * w + 3]));
        assertEquals(0, alphaOf(pixels[7 * w + 7]));
    }

    @Test
    public void zeroFeatherRemovesOnlyPixelsWithinThreshold() {
        int w = 4;
        int h = 4;
        int[] pixels = new int[w * h];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = argb(100, 100, 100, 255);
        }
        pixels[0] = argb(105, 100, 100, 255); // distance 5 <= threshold 10
        pixels[1] = argb(112, 100, 100, 255); // distance 12 > threshold 10
        IconKnockoutMath.knockoutBackgroundToAlpha(pixels, w, h, 100, 100, 100, 10, 0);
        assertEquals(0, alphaOf(pixels[0]));
        assertEquals(255, alphaOf(pixels[1]));
        assertEquals(0, alphaOf(pixels[3]));
    }

    @Test
    public void iterativeFloodFillHandles192AndLargerWithoutStackOverflow() {
        int w = 256;
        int h = 256;
        int[] pixels = new int[w * h];
        fillRect(pixels, w, h, 0, 0, w, h, WHITE);
        fillRect(pixels, w, h, 100, 100, 156, 156, RED);
        IconKnockoutMath.knockoutBackgroundToAlpha(pixels, w, h, 255, 255, 255, 20, 10);
        assertEquals(0, alphaOf(pixels[0]));
        assertEquals(0, alphaOf(pixels[(h - 1) * w + (w - 1)]));
        assertEquals(255, alphaOf(pixels[128 * w + 128]));
        assertEquals(0, alphaOf(pixels[99 * w + 128]));
    }

    @Test
    public void convertsToMonochromeGlyphPreservingAlphaAndTintingBothWays() {
        int[] pixels = {
            argb(0, 0, 0, 0),
            argb(255, 0, 0, 128),
            argb(32, 48, 64, 255),
            WHITE
        };
        IconKnockoutMath.convertToMonochromeGlyph(pixels, 2, 2, 0xFFFFFF, false);
        assertEquals(0, alphaOf(pixels[0]));
        assertEquals(128, alphaOf(pixels[1]));
        assertEquals(255, redOf(pixels[1]));
        assertEquals(255, greenOf(pixels[1]));
        assertEquals(255, blueOf(pixels[1]));
        assertEquals(255, alphaOf(pixels[2]));
        assertEquals(255, redOf(pixels[2]));
        assertEquals(255, greenOf(pixels[2]));
        assertEquals(255, blueOf(pixels[2]));
        assertEquals(255, redOf(pixels[3]));

        int[] darkGlyph = {
            0x00000000,
            argb(255, 255, 255, 255),
            argb(10, 20, 30, 255)
        };
        IconKnockoutMath.convertToMonochromeGlyph(darkGlyph, 3, 1, 0x000000, false);
        assertEquals(0, alphaOf(darkGlyph[0]));
        for (int i = 1; i < darkGlyph.length; i++) {
            assertEquals(255, alphaOf(darkGlyph[i]));
            assertEquals(0, redOf(darkGlyph[i]));
            assertEquals(0, greenOf(darkGlyph[i]));
            assertEquals(0, blueOf(darkGlyph[i]));
        }
    }

    @Test
    public void highContrastModeSharpensPartialAlphaWithoutWipingOpaqueSilhouette() {
        int[] pixels = {
            argb(255, 255, 255, 64),
            argb(32, 32, 32, 64),
            argb(20, 20, 20, 255)
        };
        IconKnockoutMath.convertToMonochromeGlyph(pixels, 3, 1, 0xFFFFFF, true);
        int brightEdge = alphaOf(pixels[0]);
        int darkEdge = alphaOf(pixels[1]);
        assertTrue("bright edge " + brightEdge + " should beat dark edge " + darkEdge,
            brightEdge > darkEdge);
        assertTrue(brightEdge > 0 && brightEdge <= 64);
        assertTrue(darkEdge >= 0 && darkEdge < brightEdge);
        assertEquals(255, alphaOf(pixels[2]));
        assertEquals(255, redOf(pixels[2]));
    }

    @Test
    public void computeOpaqueBoundingBoxFindsTightBoundsAndEmptyFallback() {
        int w = 10;
        int h = 8;
        int[] pixels = new int[w * h];
        pixels[2 * w + 3] = argb(255, 255, 255, 255);
        pixels[4 * w + 5] = argb(255, 255, 255, 128);
        pixels[6 * w + 4] = argb(255, 255, 255, 63);

        assertArrayEquals(new int[] {3, 2, 6, 5},
            IconKnockoutMath.computeOpaqueBoundingBox(pixels, w, h, 128));
        assertArrayEquals(new int[] {3, 2, 6, 5},
            IconKnockoutMath.computeOpaqueBoundingBox(pixels, w, h, 64));
        assertArrayEquals(new int[] {3, 2, 6, 7},
            IconKnockoutMath.computeOpaqueBoundingBox(pixels, w, h, 63));
        assertArrayEquals(new int[] {3, 2, 4, 3},
            IconKnockoutMath.computeOpaqueBoundingBox(pixels, w, h, 255));
        assertArrayEquals(new int[] {0, 0, w, h},
            IconKnockoutMath.computeOpaqueBoundingBox(new int[w * h], w, h, 16));
        assertArrayEquals(new int[] {0, 0, 5, 5},
            IconKnockoutMath.computeOpaqueBoundingBox(null, 5, 5, 16));
        assertArrayEquals(new int[] {0, 0, 0, 0},
            IconKnockoutMath.computeOpaqueBoundingBox(new int[0], 0, 0, 16));
    }

    @Test
    public void computeOpticalDrawScaleNormalizesGlyphsAndClamps() {
        assertEquals(1.0f, IconKnockoutMath.computeOpticalDrawScale(80, 80, 100, 1.0f), 0.0001f);
        assertEquals(1.6f, IconKnockoutMath.computeOpticalDrawScale(50, 50, 100, 1.0f), 0.0001f);
        assertEquals(0.8f, IconKnockoutMath.computeOpticalDrawScale(100, 100, 100, 1.0f),
            0.0001f);
        assertEquals(0.5f, IconKnockoutMath.computeOpticalDrawScale(200, 200, 100, 1.0f),
            0.0001f);
        assertEquals(3.0f, IconKnockoutMath.computeOpticalDrawScale(10, 10, 100, 1.0f), 0.0001f);
        assertEquals(1.0f, IconKnockoutMath.computeOpticalDrawScale(40, 80, 100, 1.0f), 0.0001f);
        assertEquals(1.25f, IconKnockoutMath.computeOpticalDrawScale(80, 80, 100, 1.25f),
            0.0001f);

        // User scale and clamping keep everything within [0.5, 3.0].
        float[] results = {
            IconKnockoutMath.computeOpticalDrawScale(0, 80, 100, 1.0f),
            IconKnockoutMath.computeOpticalDrawScale(80, -1, 100, 1.0f),
            IconKnockoutMath.computeOpticalDrawScale(80, 80, 0, 1.0f),
            IconKnockoutMath.computeOpticalDrawScale(80, 80, 100, 0f),
            IconKnockoutMath.computeOpticalDrawScale(80, 80, 100, -1f),
            IconKnockoutMath.computeOpticalDrawScale(80, 80, 100, Float.NaN),
            IconKnockoutMath.computeOpticalDrawScale(80, 80, 100, Float.POSITIVE_INFINITY),
            IconKnockoutMath.computeOpticalDrawScale(80, 80, 100, 50f)
        };
        for (float result : results) {
            assertTrue("scale finite and in range: " + result,
                Float.isFinite(result) && result >= 0.5f && result <= 3.0f);
        }
        assertEquals(1.0f, results[0], 0.0001f);
        assertEquals(1.0f, results[1], 0.0001f);
        assertEquals(1.0f, results[2], 0.0001f);
        assertEquals(1.0f, results[3], 0.0001f);
        assertEquals(1.0f, results[4], 0.0001f);
        assertEquals(1.0f, results[5], 0.0001f);
        assertEquals(1.0f, results[6], 0.0001f);
        assertEquals(3.0f, results[7], 0f);

        for (int size : new int[] {20, 50, 80, 100, 120}) {
            float scale = IconKnockoutMath.computeOpticalDrawScale(size, size, 100, 1.0f);
            float drawn = size * scale;
            if (scale > 0.5f && scale < 3.0f) {
                assertEquals(80f, drawn, 0.01f);
            }
            assertNotNull(scale);
        }
    }
}
