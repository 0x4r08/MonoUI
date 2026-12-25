package com.monoui.app.core;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.Locale;

import org.junit.Test;

public class ColorMathTest {

    private static final int GRAY_BLACK = 0xFF000000;
    private static final int GRAY_WHITE = 0xFFFFFFFF;
    private static final int GRAY_RED = 0xFF4C4C4C;
    private static final int GRAY_GREEN = 0xFF969696;
    private static final int GRAY_BLUE = 0xFF1D1D1D;

    private static final String[] INVALID_HEX_INPUTS = {
        null,
        "",
        "   ",
        "#FFF",
        "FFF",
        "12345",
        "1234567",
        "ZZZZZZ",
        "#12345G",
        "FF 0000",
        "##FFFFFF",
        "0xFF0000",
        "🎨🎨🎨",
        "ＦＦＦＦＦＦ",
        "FF00AA\n00"
    };

    // ------------------------------------------------------------------
    // Utility shape
    // ------------------------------------------------------------------

    @Test
    public void utilityClassCannotBeInstantiated() throws Exception {
        Constructor<ColorMath> constructor = ColorMath.class.getDeclaredConstructor();
        assertTrue("ColorMath constructor must be private", Modifier.isPrivate(constructor.getModifiers()));
    }

    // ------------------------------------------------------------------
    // parseHexToRgb
    // ------------------------------------------------------------------

    @Test
    public void parseHexToRgb_parsesBoundaryAndMixedColors() {
        assertArrayEquals(new int[] {0, 0, 0}, ColorMath.parseHexToRgb("000000"));
        assertArrayEquals(new int[] {255, 255, 255}, ColorMath.parseHexToRgb("FFFFFF"));
        assertArrayEquals(new int[] {255, 0, 0}, ColorMath.parseHexToRgb("FF0000"));
        assertArrayEquals(new int[] {0, 255, 0}, ColorMath.parseHexToRgb("00FF00"));
        assertArrayEquals(new int[] {0, 0, 255}, ColorMath.parseHexToRgb("0000FF"));
        assertArrayEquals(new int[] {255, 0, 170}, ColorMath.parseHexToRgb("#ff00aa"));
        assertArrayEquals(new int[] {0, 255, 0}, ColorMath.parseHexToRgb(" 00ff00 "));
        assertArrayEquals(new int[] {171, 205, 239}, ColorMath.parseHexToRgb("AbCdEf"));
        assertArrayEquals(new int[] {128, 128, 128}, ColorMath.parseHexToRgb("808080"));
        assertArrayEquals(new int[] {15, 30, 45}, ColorMath.parseHexToRgb("  #0f1e2d  "));
        assertArrayEquals(new int[] {1, 2, 254}, ColorMath.parseHexToRgb("0102FE"));
    }

    @Test
    public void parseHexToRgb_propagatesStrictHexRejection() {
        for (String candidate : INVALID_HEX_INPUTS) {
            assertParseRejects(candidate);
        }
    }

    // ------------------------------------------------------------------
    // toLuminanceGray
    // ------------------------------------------------------------------

    @Test
    public void toLuminanceGray_producesExactPerceptualPackedValues() {
        assertEquals(0xFF000000, ColorMath.toLuminanceGray(0, 0, 0));
        assertEquals(0xFFFFFFFF, ColorMath.toLuminanceGray(255, 255, 255));
        assertEquals(GRAY_RED, ColorMath.toLuminanceGray(255, 0, 0));
        assertEquals(GRAY_GREEN, ColorMath.toLuminanceGray(0, 255, 0));
        assertEquals(GRAY_BLUE, ColorMath.toLuminanceGray(0, 0, 255));
        // 0.299*255 + 0.587*255 = 225.93 -> 226 (0xE2)
        assertEquals(0xFFE2E2E2, ColorMath.toLuminanceGray(255, 255, 0));
        // 0.587*255 + 0.114*255 = 178.755 -> 179 (0xB3)
        assertEquals(0xFFB3B3B3, ColorMath.toLuminanceGray(0, 255, 255));
        // 0.299*255 + 0.114*255 = 105.315 -> 105 (0x69)
        assertEquals(0xFF696969, ColorMath.toLuminanceGray(255, 0, 255));
        // 0.299*128 + 0.587*127 + 0.114*128 = 127.413 -> 127 (0x7F)
        assertEquals(0xFF7F7F7F, ColorMath.toLuminanceGray(128, 127, 128));
        // 0.299*127 + 0.587*128 + 0.114*127 = 127.587 -> 128 (0x80)
        assertEquals(0xFF808080, ColorMath.toLuminanceGray(127, 128, 127));
    }

    @Test
    public void toLuminanceGray_alwaysProducesOpaqueEqualChannels() {
        int[][] samples = {
            {0, 0, 0}, {255, 255, 255}, {1, 2, 3}, {17, 200, 99}, {127, 127, 127},
            {128, 128, 128}, {12, 240, 77}, {254, 1, 130}, {64, 192, 33}
        };
        for (int[] sample : samples) {
            int packed = ColorMath.toLuminanceGray(sample[0], sample[1], sample[2]);
            int a = (packed >>> 24) & 0xFF;
            int r = (packed >>> 16) & 0xFF;
            int g = (packed >>> 8) & 0xFF;
            int b = packed & 0xFF;
            assertEquals("Alpha must be opaque", 0xFF, a);
            assertEquals("R must equal G", r, g);
            assertEquals("G must equal B", g, b);
        }
    }

    @Test
    public void toLuminanceGray_clampsOutOfRangeChannelsAfterRounding() {
        // High out-of-range channels clamp to 255.
        assertEquals(GRAY_WHITE, ColorMath.toLuminanceGray(300, 300, 300));
        assertEquals(GRAY_WHITE, ColorMath.toLuminanceGray(256, 256, 256));
        assertEquals(GRAY_WHITE, ColorMath.toLuminanceGray(1000, 1000, 1000));

        // Low out-of-range channels clamp to 0.
        assertEquals(GRAY_BLACK, ColorMath.toLuminanceGray(-1, -1, -1));
        assertEquals(GRAY_BLACK, ColorMath.toLuminanceGray(-100, -100, -100));
        assertEquals(GRAY_BLACK, ColorMath.toLuminanceGray(-300, -300, -300));

        // Mixed out-of-range: only the final luminance is clamped.
        // 0.299*300 = 89.7 -> 90 (0x5A)
        assertEquals(0xFF5A5A5A, ColorMath.toLuminanceGray(300, 0, 0));
        // 0.587*300 = 176.1 -> 176 (0xB0)
        assertEquals(0xFFB0B0B0, ColorMath.toLuminanceGray(0, 300, 0));
        // 0.114*300 = 34.2 -> 34 (0x22)
        assertEquals(0xFF222222, ColorMath.toLuminanceGray(0, 0, 300));
        // Negative channels that still sum above zero.
        // 0.299*(-100) + 0.587*100 + 0.114*(-40) = -29.9 + 58.7 - 4.56 = 24.24 -> 24 (0x18)
        assertEquals(0xFF181818, ColorMath.toLuminanceGray(-100, 100, -40));
        // Sum below zero after rounding clamps to 0.
        // 0.299*(-50) = -14.95 -> -15 -> 0
        assertEquals(GRAY_BLACK, ColorMath.toLuminanceGray(-50, 0, 0));
        // 0.299*300 - 0.587*1000 + 0.114*300 = 89.7 - 587 + 34.2 = -463.1 -> 0
        assertEquals(GRAY_BLACK, ColorMath.toLuminanceGray(300, -1000, 300));
        // Sum above 255 from channel values that individually exceed 255.
        // 0.299*1000 + 0.587*1000 + 0.114*1000 = 1000 -> clamps to 255.
        assertEquals(GRAY_WHITE, ColorMath.toLuminanceGray(1000, 1000, 1000));
        // Extreme int values must not overflow before clamping.
        assertEquals(GRAY_WHITE, ColorMath.toLuminanceGray(Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE));
        assertEquals(GRAY_BLACK, ColorMath.toLuminanceGray(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE));
    }

    // ------------------------------------------------------------------
    // isLightColor
    // ------------------------------------------------------------------

    @Test
    public void isLightColor_respectsExactThresholdAt128() {
        assertTrue(ColorMath.isLightColor(0xFFFFFFFF));
        assertFalse(ColorMath.isLightColor(0xFF000000));
        assertFalse("Luminance 127 must be dark", ColorMath.isLightColor(0xFF7F7F7F));
        assertTrue("Luminance 128 must be light", ColorMath.isLightColor(0xFF808080));
    }

    @Test
    public void isLightColor_evaluatesPurePrimariesByPerceptualLuminance() {
        assertFalse("Red luminance 76 is dark", ColorMath.isLightColor(0xFFFF0000));
        assertTrue("Green luminance 150 is light", ColorMath.isLightColor(0xFF00FF00));
        assertFalse("Blue luminance 29 is dark", ColorMath.isLightColor(0xFF0000FF));
        assertTrue(ColorMath.isLightColor(0xFFFFFF00));
        assertTrue(ColorMath.isLightColor(0xFF00FFFF));
        assertFalse(ColorMath.isLightColor(0xFFFF00FF));
    }

    @Test
    public void isLightColor_ignoresAlphaChannelEntirely() {
        assertTrue(ColorMath.isLightColor(0x00FFFFFF));
        assertFalse(ColorMath.isLightColor(0x00000000));
        assertFalse(ColorMath.isLightColor(0x017F7F7F));
        assertTrue(ColorMath.isLightColor(0x7F808080));
        assertFalse(ColorMath.isLightColor(0x7F7F7F7F));
        assertFalse(ColorMath.isLightColor(0x33FF0000));
        assertTrue(ColorMath.isLightColor(0xCC00FF00));
        assertFalse(ColorMath.isLightColor(0x00008080));
        assertTrue(ColorMath.isLightColor(0x0000FFFF));
        assertFalse(ColorMath.isLightColor(0xFFFF00FF));
    }

    @Test
    public void isLightColor_usesRoundingBeforeThresholdComparison() {
        // 0.299*127 + 0.587*128 + 0.114*127 = 127.587 -> 128 -> light
        assertTrue(ColorMath.isLightColor(0xFF7F807F));
        // 0.299*128 + 0.587*127 + 0.114*127 = 127.299 -> 127 -> dark
        assertFalse(ColorMath.isLightColor(0xFF807F7F));
        // 0.299*127 + 0.587*127 + 0.114*128 = 127.113 -> 127 -> dark
        assertFalse(ColorMath.isLightColor(0xFF7F7F80));
        // 0.299*128 + 0.587*128 + 0.114*127 = 127.886 -> 128 -> light
        assertTrue(ColorMath.isLightColor(0xFF80807F));
    }

    @Test
    public void isLightColor_matchesToLuminanceGrayAcrossColorGrid() {
        for (int r = 0; r <= 255; r += 17) {
            for (int g = 0; g <= 255; g += 17) {
                for (int b = 0; b <= 255; b += 17) {
                    int argb = 0xFF000000 | (r << 16) | (g << 8) | b;
                    int gray = ColorMath.toLuminanceGray(r, g, b);
                    int lum = gray & 0xFF;
                    assertEquals(
                        "Threshold mismatch for " + r + "," + g + "," + b,
                        lum >= 128,
                        ColorMath.isLightColor(argb)
                    );
                    int transparentArgb = 0x00000000 | (r << 16) | (g << 8) | b;
                    assertEquals(
                        "Alpha must be ignored for " + r + "," + g + "," + b,
                        lum >= 128,
                        ColorMath.isLightColor(transparentArgb)
                    );
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // computePreviewAccent
    // ------------------------------------------------------------------

    @Test
    public void computePreviewAccent_monochromaticIsPureGrayscaleLuminance() {
        assertEquals(GRAY_BLACK, ColorMath.computePreviewAccent("000000", ThemeStyle.MONOCHROMATIC));
        assertEquals(GRAY_WHITE, ColorMath.computePreviewAccent("FFFFFF", ThemeStyle.MONOCHROMATIC));
        assertEquals(GRAY_RED, ColorMath.computePreviewAccent("FF0000", ThemeStyle.MONOCHROMATIC));
        assertEquals(GRAY_GREEN, ColorMath.computePreviewAccent("00FF00", ThemeStyle.MONOCHROMATIC));
        assertEquals(GRAY_BLUE, ColorMath.computePreviewAccent("0000FF", ThemeStyle.MONOCHROMATIC));
        assertEquals(0xFF808080, ColorMath.computePreviewAccent("808080", ThemeStyle.MONOCHROMATIC));
        // 0.299*255 + 0.114*170 = 76.245 + 19.38 = 95.625 -> 96 (0x60)
        assertEquals(0xFF606060, ColorMath.computePreviewAccent("#ff00aa", ThemeStyle.MONOCHROMATIC));
        // 0.299*18 + 0.587*52 + 0.114*86 = 5.382 + 30.524 + 9.804 = 45.71 -> 46 (0x2E)
        assertEquals(0xFF2E2E2E, ColorMath.computePreviewAccent("123456", ThemeStyle.MONOCHROMATIC));

        int accent = ColorMath.computePreviewAccent("ff00aa", ThemeStyle.MONOCHROMATIC);
        assertEquals(0xFF, (accent >>> 24) & 0xFF);
        assertEquals((accent >>> 16) & 0xFF, (accent >>> 8) & 0xFF);
        assertEquals((accent >>> 8) & 0xFF, accent & 0xFF);
    }

    @Test
    public void computePreviewAccent_spritzBlendsDesaturatedChannelsExactly() {
        // lum=76: r=round(57+63.75)=121(0x79), g=round(57+0)=57(0x39), b=57
        assertEquals(0xFF793939, ColorMath.computePreviewAccent("FF0000", ThemeStyle.SPRITZ));
        // lum=150: r=round(112.5)=113(0x71), g=round(112.5+63.75)=176(0xB0), b=113
        assertEquals(0xFF71B071, ColorMath.computePreviewAccent("00FF00", ThemeStyle.SPRITZ));
        // lum=29: r=round(21.75)=22(0x16), g=22, b=round(21.75+63.75)=86(0x56)
        assertEquals(0xFF161656, ColorMath.computePreviewAccent("0000FF", ThemeStyle.SPRITZ));
        // Mid-grey stays identical because 0.75*128 + 0.25*128 = 128.
        assertEquals(0xFF808080, ColorMath.computePreviewAccent("808080", ThemeStyle.SPRITZ));
        assertEquals(GRAY_BLACK, ColorMath.computePreviewAccent("000000", ThemeStyle.SPRITZ));
        assertEquals(GRAY_WHITE, ColorMath.computePreviewAccent("FFFFFF", ThemeStyle.SPRITZ));
        // lum=96: r=round(72+63.75)=136(0x88), g=72(0x48), b=round(72+42.5)=115(0x73)
        assertEquals(0xFF884873, ColorMath.computePreviewAccent("#ff00aa", ThemeStyle.SPRITZ));
    }

    @Test
    public void computePreviewAccent_spritzChannelsStayInRangeAndFullyOpaque() {
        String[] colors = {"000000", "010101", "0F1E2D", "7F7F7F", "808080", "FF0000", "00FF00", "0000FF", "FFFF00", "FF00FF", "00FFFF", "FFFFFF"};
        for (String hex : colors) {
            int accent = ColorMath.computePreviewAccent(hex, ThemeStyle.SPRITZ);
            assertEquals("Alpha must be opaque for " + hex, 0xFF, (accent >>> 24) & 0xFF);
            int r = (accent >>> 16) & 0xFF;
            int g = (accent >>> 8) & 0xFF;
            int b = accent & 0xFF;
            assertTrue(r >= 0 && r <= 255);
            assertTrue(g >= 0 && g <= 255);
            assertTrue(b >= 0 && b <= 255);
        }
    }

    @Test
    public void computePreviewAccent_nonMonochromaticStylesReturnDirectOpaqueRgb() {
        ThemeStyle[] directStyles = {ThemeStyle.TONAL_SPOT, ThemeStyle.VIBRANT, ThemeStyle.EXPRESSIVE};
        String[] colors = {"FF0000", "00FF00", "0000FF", "808080", "ff00aa", "000000", "FFFFFF", "123456"};
        for (ThemeStyle style : directStyles) {
            for (String hex : colors) {
                int expected = 0xFF000000
                    | (Integer.parseInt(hex.substring(0, 2), 16) << 16)
                    | (Integer.parseInt(hex.substring(2, 4), 16) << 8)
                    | Integer.parseInt(hex.substring(4, 6), 16);
                assertEquals("Wrong accent for " + hex + " / " + style, expected, ColorMath.computePreviewAccent(hex, style));
            }
        }
        assertEquals(0xFFFF00AA, ColorMath.computePreviewAccent("#ff00aa", ThemeStyle.TONAL_SPOT));
        assertEquals(0xFFFF00AA, ColorMath.computePreviewAccent("FF00AA", ThemeStyle.VIBRANT));
        assertEquals(0xFFFF00AA, ColorMath.computePreviewAccent(" ff00aa ", ThemeStyle.EXPRESSIVE));
    }

    @Test
    public void computePreviewAccent_nullStyleIsTreatedAsMonochromatic() {
        assertEquals(GRAY_RED, ColorMath.computePreviewAccent("FF0000", null));
        assertEquals(GRAY_GREEN, ColorMath.computePreviewAccent("00FF00", null));
        assertEquals(GRAY_BLUE, ColorMath.computePreviewAccent("0000FF", null));
        assertEquals(0xFF808080, ColorMath.computePreviewAccent("#808080", null));
        assertEquals(GRAY_WHITE, ColorMath.computePreviewAccent("ffffff", null));
        assertEquals(GRAY_BLACK, ColorMath.computePreviewAccent("000000", null));
    }

    @Test
    public void computePreviewAccent_rejectsInvalidHexForEveryStyleIncludingNull() {
        ThemeStyle[] styles = {ThemeStyle.MONOCHROMATIC, ThemeStyle.SPRITZ, ThemeStyle.TONAL_SPOT, ThemeStyle.VIBRANT, ThemeStyle.EXPRESSIVE, null};
        for (ThemeStyle style : styles) {
            for (String candidate : INVALID_HEX_INPUTS) {
                assertPreviewRejects(candidate, style);
            }
        }
    }

    @Test
    public void computePreviewAccent_monochromaticAlwaysEqualsLuminanceGray() {
        for (int r = 0; r <= 255; r += 51) {
            for (int g = 0; g <= 255; g += 51) {
                for (int b = 0; b <= 255; b += 51) {
                    String hex = String.format(Locale.US, "%02X%02X%02X", r, g, b);
                    assertEquals(
                        "Mono preview mismatch for " + hex,
                        ColorMath.toLuminanceGray(r, g, b),
                        ColorMath.computePreviewAccent(hex, ThemeStyle.MONOCHROMATIC)
                    );
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static void assertParseRejects(String candidate) {
        try {
            int[] result = ColorMath.parseHexToRgb(candidate);
            fail("Expected IllegalArgumentException for hex [" + candidate + "] but got " + result.length + " channels");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }

    private static void assertPreviewRejects(String candidate, ThemeStyle style) {
        try {
            int result = ColorMath.computePreviewAccent(candidate, style);
            fail("Expected IllegalArgumentException for hex [" + candidate + "] / " + style + " but got " + Integer.toHexString(result));
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }
}
