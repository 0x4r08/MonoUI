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
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import org.junit.Test;

public class IconRenderMathTest {

    private static final Pattern SHORTCUT_ID_PATTERN =
        Pattern.compile("^mono_pin_[a-zA-Z0-9_]+$");
    private static final int TWO_MB = 2 * 1024 * 1024;
    private static final int EIGHT_MB = 8 * 1024 * 1024;

    @Test
    public void utilityClassCannotBeInstantiated() throws Exception {
        Constructor<IconRenderMath> constructor =
            IconRenderMath.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(constructor.getModifiers()));
    }

    @Test
    public void iconVisualStylesHaveStableLabelsAndNames() {
        IconRenderMath.IconVisualStyle[] styles = IconRenderMath.IconVisualStyle.values();
        assertEquals(5, styles.length);
        assertEquals(IconRenderMath.IconVisualStyle.FRAMELESS_AUTO, styles[0]);
        assertEquals(IconRenderMath.IconVisualStyle.EXTERNAL_PACK, styles[1]);
        assertEquals(IconRenderMath.IconVisualStyle.NOIR_GLYPH, styles[2]);
        assertEquals(IconRenderMath.IconVisualStyle.LEGACY_BOXED, styles[3]);
        assertEquals(IconRenderMath.IconVisualStyle.TEXT_ONLY, styles[4]);
        assertEquals("Frameless B&W", styles[0].label);
        assertEquals("Icon Pack", styles[1].label);
        assertEquals("Noir Glyph", styles[2].label);
        assertEquals("Soft Plate", styles[3].label);
        assertEquals("Text Only", styles[4].label);

        assertEquals(IconRenderMath.IconVisualStyle.FRAMELESS_AUTO,
            IconRenderMath.IconVisualStyle.fromString("FRAMELESS_AUTO"));
        assertEquals(IconRenderMath.IconVisualStyle.FRAMELESS_AUTO,
            IconRenderMath.IconVisualStyle.fromString("frameless_auto"));
        assertEquals(IconRenderMath.IconVisualStyle.EXTERNAL_PACK,
            IconRenderMath.IconVisualStyle.fromString("external_pack"));
        assertEquals(IconRenderMath.IconVisualStyle.NOIR_GLYPH,
            IconRenderMath.IconVisualStyle.fromString("NOIR_GLYPH"));
        assertEquals(IconRenderMath.IconVisualStyle.LEGACY_BOXED,
            IconRenderMath.IconVisualStyle.fromString(" legacy_boxed "));
        assertEquals(IconRenderMath.IconVisualStyle.TEXT_ONLY,
            IconRenderMath.IconVisualStyle.fromString("text_only"));
    }

    @Test
    public void legacyIconStyleAliasesMigrateToV2StylesAndUnknownIsFrameless() {
        assertEquals(IconRenderMath.IconVisualStyle.FRAMELESS_AUTO,
            IconRenderMath.IconVisualStyle.fromString("MONO_LIGHT"));
        assertEquals(IconRenderMath.IconVisualStyle.FRAMELESS_AUTO,
            IconRenderMath.IconVisualStyle.fromString("mono_light"));
        assertEquals(IconRenderMath.IconVisualStyle.FRAMELESS_AUTO,
            IconRenderMath.IconVisualStyle.fromString("MONO_DARK"));
        assertEquals(IconRenderMath.IconVisualStyle.FRAMELESS_AUTO,
            IconRenderMath.IconVisualStyle.fromString("mono_dark"));
        assertEquals(IconRenderMath.IconVisualStyle.NOIR_GLYPH,
            IconRenderMath.IconVisualStyle.fromString("MONO_NOIR"));
        assertEquals(IconRenderMath.IconVisualStyle.NOIR_GLYPH,
            IconRenderMath.IconVisualStyle.fromString("mono_noir"));
        assertEquals(IconRenderMath.IconVisualStyle.FRAMELESS_AUTO,
            IconRenderMath.IconVisualStyle.fromString("unknown"));
        assertEquals(IconRenderMath.IconVisualStyle.FRAMELESS_AUTO,
            IconRenderMath.IconVisualStyle.fromString(null));
        assertEquals(IconRenderMath.IconVisualStyle.FRAMELESS_AUTO,
            IconRenderMath.IconVisualStyle.fromString(""));
    }

    @Test
    public void iconShapesHaveStableLabelsAndNames() {
        assertEquals(4, IconRenderMath.IconShape.values().length);
        assertEquals("Frameless", IconRenderMath.IconShape.FRAMELESS.label);
        assertEquals("Circle", IconRenderMath.IconShape.CIRCLE.label);
        assertEquals("Squircle", IconRenderMath.IconShape.SQUIRCLE.label);
        assertEquals("Rounded", IconRenderMath.IconShape.ROUNDED.label);
        assertEquals(IconRenderMath.IconShape.CIRCLE,
            IconRenderMath.IconShape.fromString("circle"));
        assertEquals(IconRenderMath.IconShape.SQUIRCLE,
            IconRenderMath.IconShape.fromString(" SQUIRCLE "));
        assertEquals(IconRenderMath.IconShape.ROUNDED,
            IconRenderMath.IconShape.fromString("Rounded"));
        assertEquals(IconRenderMath.IconShape.FRAMELESS,
            IconRenderMath.IconShape.fromString("unknown"));
        assertEquals(IconRenderMath.IconShape.FRAMELESS,
            IconRenderMath.IconShape.fromString(null));
        assertEquals(IconRenderMath.IconShape.FRAMELESS,
            IconRenderMath.IconShape.fromString(""));
    }

    @Test
    public void clampIconSizeDpAndScalePercentClampBounds() {
        assertEquals(32, IconRenderMath.clampIconSizeDp(Integer.MIN_VALUE));
        assertEquals(32, IconRenderMath.clampIconSizeDp(-1));
        assertEquals(32, IconRenderMath.clampIconSizeDp(0));
        assertEquals(32, IconRenderMath.clampIconSizeDp(31));
        assertEquals(32, IconRenderMath.clampIconSizeDp(32));
        assertEquals(48, IconRenderMath.clampIconSizeDp(48));
        assertEquals(64, IconRenderMath.clampIconSizeDp(64));
        assertEquals(64, IconRenderMath.clampIconSizeDp(65));
        assertEquals(64, IconRenderMath.clampIconSizeDp(Integer.MAX_VALUE));

        assertEquals(50, IconRenderMath.clampIconScalePercent(Integer.MIN_VALUE));
        assertEquals(50, IconRenderMath.clampIconScalePercent(-10));
        assertEquals(50, IconRenderMath.clampIconScalePercent(0));
        assertEquals(50, IconRenderMath.clampIconScalePercent(49));
        assertEquals(50, IconRenderMath.clampIconScalePercent(50));
        assertEquals(100, IconRenderMath.clampIconScalePercent(100));
        assertEquals(150, IconRenderMath.clampIconScalePercent(150));
        assertEquals(150, IconRenderMath.clampIconScalePercent(151));
        assertEquals(150, IconRenderMath.clampIconScalePercent(Integer.MAX_VALUE));
    }

    @Test
    public void computeOpticalFillFractionScalesAndClampsGracefully() {
        assertEquals(0.80f, IconRenderMath.computeOpticalFillFraction(1.0f), 0.0001f);
        assertEquals(0.60f, IconRenderMath.computeOpticalFillFraction(0.75f), 0.0001f);
        assertEquals(0.50f, IconRenderMath.computeOpticalFillFraction(0.5f), 0.0001f);
        assertEquals(1.00f, IconRenderMath.computeOpticalFillFraction(1.5f), 0.0001f);
        assertEquals(1.00f, IconRenderMath.computeOpticalFillFraction(2.0f), 0.0001f);
        assertEquals(0.80f, IconRenderMath.computeOpticalFillFraction(0f), 0.0001f);
        assertEquals(0.80f, IconRenderMath.computeOpticalFillFraction(-1f), 0.0001f);
        assertEquals(0.80f, IconRenderMath.computeOpticalFillFraction(Float.NaN), 0.0001f);
        assertEquals(0.80f, IconRenderMath.computeOpticalFillFraction(Float.POSITIVE_INFINITY), 0.0001f);
        for (float scale = 0.1f; scale <= 3.0f; scale += 0.1f) {
            float fraction = IconRenderMath.computeOpticalFillFraction(scale);
            assertTrue("fraction in [0.5, 1.0]: " + fraction,
                fraction >= 0.5f && fraction <= 1.0f);
        }
    }

    @Test
    public void computeOpticalDestinationSizeFitsTargetBoxAspectPreserving() {
        assertArrayEquals(new int[] {38, 38},
            IconRenderMath.computeOpticalDestinationSize(117, 117, 38));
        assertArrayEquals(new int[] {48, 48},
            IconRenderMath.computeOpticalDestinationSize(117, 117, 48));
        assertArrayEquals(new int[] {48, 48},
            IconRenderMath.computeOpticalDestinationSize(192, 192, 48));
        assertArrayEquals(new int[] {40, 20},
            IconRenderMath.computeOpticalDestinationSize(200, 100, 40));
        assertArrayEquals(new int[] {1, 40},
            IconRenderMath.computeOpticalDestinationSize(1, 100, 40));
        assertArrayEquals(new int[] {40, 1},
            IconRenderMath.computeOpticalDestinationSize(100, 1, 40));
        assertArrayEquals(new int[] {30, 15},
            IconRenderMath.computeOpticalDestinationSize(100, 50, 30));

        int[][] cases = {
            {117, 117, 38}, {117, 117, 48}, {200, 100, 40}, {1, 100, 40},
            {100, 1, 40}, {999, 1, 17}, {5, 999, 64}, {1920, 1080, 96}
        };
        for (int[] c : cases) {
            int[] size = IconRenderMath.computeOpticalDestinationSize(c[0], c[1], c[2]);
            assertEquals(2, size.length);
            assertTrue("dstW>=1", size[0] >= 1);
            assertTrue("dstH>=1", size[1] >= 1);
            assertTrue("dstW<=target", size[0] <= c[2]);
            assertTrue("dstH<=target", size[1] <= c[2]);
            assertEquals("max dimension fills target", c[2], Math.max(size[0], size[1]));
        }

        int[][] invalid = {
            {0, 10, 10}, {10, 0, 10}, {10, 10, 0}, {-5, 10, 10},
            {10, -5, 10}, {10, 10, -5}, {Integer.MIN_VALUE, 5, 5}
        };
        for (int[] c : invalid) {
            assertArrayEquals("invalid " + Arrays.toString(c), new int[] {0, 0},
                IconRenderMath.computeOpticalDestinationSize(c[0], c[1], c[2]));
        }
    }

    @Test
    public void computeIconPixelSizeClampsAcrossDensities() {
        float[] densities = {0.5f, 0.75f, 1f, 1.5f, 2f, 2.625f, 3f, 3.5f, 4f, 5f};
        for (float density : densities) {
            int tiny = IconRenderMath.computeIconPixelSize(density, 5f);
            assertEquals("tiny density=" + density, 48, tiny);
            int huge = IconRenderMath.computeIconPixelSize(density, 1000f);
            assertEquals("huge density=" + density, 192, huge);
            int normal = IconRenderMath.computeIconPixelSize(density, 48f);
            assertTrue("range density=" + density, normal >= 48 && normal <= 192);
            assertEquals("rounded density=" + density,
                Math.max(48, Math.min(192, Math.round(48f * density))), normal);
        }
        assertEquals(48, IconRenderMath.computeIconPixelSize(1f, 0.1f));
        assertEquals(192, IconRenderMath.computeIconPixelSize(1f, 500f));
    }

    @Test
    public void computeIconPixelSizeRejectsNonPositiveOrNonFiniteInputs() {
        float[][] invalid = {
            {0f, 48f}, {-1f, 48f}, {2f, 0f}, {2f, -10f},
            {Float.NaN, 48f}, {2f, Float.NaN},
            {Float.POSITIVE_INFINITY, 48f}, {2f, Float.POSITIVE_INFINITY}
        };
        for (float[] pair : invalid) {
            try {
                IconRenderMath.computeIconPixelSize(pair[0], pair[1]);
                fail("Expected IllegalArgumentException for density=" + pair[0]
                    + " dp=" + pair[1]);
            } catch (IllegalArgumentException expected) {
                // expected
            }
        }
    }

    @Test
    public void computeCacheByteBudgetClampsBetweenTwoAndEightMegabytes() {
        assertEquals(TWO_MB, IconRenderMath.computeCacheByteBudget(16L * 1024 * 1024));
        assertEquals(TWO_MB, IconRenderMath.computeCacheByteBudget(0L));
        assertEquals(TWO_MB, IconRenderMath.computeCacheByteBudget(-5L));
        assertEquals(TWO_MB, IconRenderMath.computeCacheByteBudget(48L * 1024 * 1024));
        assertEquals(4 * 1024 * 1024,
            IconRenderMath.computeCacheByteBudget(96L * 1024 * 1024));
        assertEquals(EIGHT_MB,
            IconRenderMath.computeCacheByteBudget(512L * 1024 * 1024));
        assertEquals(EIGHT_MB, IconRenderMath.computeCacheByteBudget(Long.MAX_VALUE));

        long[] heaps = {
            1L, 16L * 1024 * 1024, 64L * 1024 * 1024, 128L * 1024 * 1024,
            256L * 1024 * 1024, 512L * 1024 * 1024, Long.MAX_VALUE
        };
        for (long heap : heaps) {
            int budget = IconRenderMath.computeCacheByteBudget(heap);
            assertTrue("budget in [2MB, 8MB] for heap=" + heap,
                budget >= TWO_MB && budget <= EIGHT_MB);
        }
    }

    @Test
    public void computeIconByteCountIsPositiveAndOverflowSafe() {
        assertEquals(4 * 48 * 48, IconRenderMath.computeIconByteCount(48, 48));
        assertEquals(4, IconRenderMath.computeIconByteCount(1, 1));
        assertEquals(1, IconRenderMath.computeIconByteCount(0, 48));
        assertEquals(1, IconRenderMath.computeIconByteCount(48, 0));
        assertEquals(1, IconRenderMath.computeIconByteCount(-4, 48));
        assertEquals(1, IconRenderMath.computeIconByteCount(48, -1));
        int huge = IconRenderMath.computeIconByteCount(Integer.MAX_VALUE, Integer.MAX_VALUE);
        assertTrue("overflow must stay positive", huge > 0);
        assertTrue("cap at Integer.MAX_VALUE", huge <= Integer.MAX_VALUE);
    }

    @Test
    public void shouldEvictIconCacheOnTrimMatchesUiHiddenAndCriticalLevels() {
        assertTrue(IconRenderMath.shouldEvictIconCacheOnTrim(10));
        assertTrue(IconRenderMath.shouldEvictIconCacheOnTrim(15));
        assertTrue(IconRenderMath.shouldEvictIconCacheOnTrim(20));
        assertTrue(IconRenderMath.shouldEvictIconCacheOnTrim(40));
        assertTrue(IconRenderMath.shouldEvictIconCacheOnTrim(60));
        assertTrue(IconRenderMath.shouldEvictIconCacheOnTrim(80));
        assertFalse(IconRenderMath.shouldEvictIconCacheOnTrim(5));
        assertFalse(IconRenderMath.shouldEvictIconCacheOnTrim(0));
        assertFalse(IconRenderMath.shouldEvictIconCacheOnTrim(-1));
    }

    @Test
    public void buildShortcutIdIsDeterministicSanitizedBoundedAndCollisionResistant() {
        String key = "com.example.camera/com.example.camera.MainActivity";
        String id = IconRenderMath.buildShortcutId(key);
        assertNotNull(id);
        assertEquals(id, IconRenderMath.buildShortcutId(key));
        assertTrue("matches regex: " + id, SHORTCUT_ID_PATTERN.matcher(id).matches());
        assertTrue("length <= 64: " + id.length(), id.length() <= 64);
        assertTrue(id.startsWith("mono_pin_"));

        String spaced = IconRenderMath.buildShortcutId("com.p kg/Na me$Odd\u0001");
        assertTrue(spaced, SHORTCUT_ID_PATTERN.matcher(spaced).matches());
        assertFalse(spaced.contains("/"));
        assertFalse(spaced.contains(" "));
        assertFalse(spaced.contains("\u0001"));

        String longPrefix = "com.example.verylongpackagename.with.a.verylongsegment/"
            + "com.example.verylongpackagename.with.a.verylongsegment.MainActivity";
        String longA = IconRenderMath.buildShortcutId(longPrefix + "A");
        String longB = IconRenderMath.buildShortcutId(longPrefix + "B");
        assertTrue(longA.length() <= 64);
        assertTrue(longB.length() <= 64);
        assertNotEquals("hash suffix must separate long shared prefixes", longA, longB);
        assertTrue(longA, SHORTCUT_ID_PATTERN.matcher(longA).matches());
        assertTrue(longB, SHORTCUT_ID_PATTERN.matcher(longB).matches());

        String a = IconRenderMath.buildShortcutId("com.same.prefix.AppOne");
        String b = IconRenderMath.buildShortcutId("com.same.prefix.AppTwo");
        assertNotEquals(a, b);

        String nullId = IconRenderMath.buildShortcutId(null);
        String emptyId = IconRenderMath.buildShortcutId("");
        assertTrue(nullId, SHORTCUT_ID_PATTERN.matcher(nullId).matches());
        assertTrue(emptyId, SHORTCUT_ID_PATTERN.matcher(emptyId).matches());
        assertEquals(nullId, emptyId);
        String blankId = IconRenderMath.buildShortcutId("   ");
        assertTrue(blankId, SHORTCUT_ID_PATTERN.matcher(blankId).matches());
        assertNotEquals("full componentKey hash must separate blank keys", emptyId, blankId);

        Set<String> ids = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            String generated = IconRenderMath.buildShortcutId("com.prefix.shared.App" + i);
            assertTrue(SHORTCUT_ID_PATTERN.matcher(generated).matches());
            assertTrue(ids.add(generated));
        }
    }

    @Test
    public void selectBadgeForegroundUsesColorMathLuminanceThreshold() {
        assertEquals(0xFFFFFFFF, IconRenderMath.selectBadgeForeground(0xFF000000));
        assertEquals(0xFFFFFFFF, IconRenderMath.selectBadgeForeground(0xFF141414));
        assertEquals(0xFFFFFFFF, IconRenderMath.selectBadgeForeground(0xFF7F7F7F));
        assertEquals(0xFF000000, IconRenderMath.selectBadgeForeground(0xFF808080));
        assertEquals(0xFF000000, IconRenderMath.selectBadgeForeground(0xFFF0F0F0));
        assertEquals(0xFF000000, IconRenderMath.selectBadgeForeground(0xFFFFFFFF));
        // Alpha is ignored; transparent white is still light.
        assertEquals(0xFF000000, IconRenderMath.selectBadgeForeground(0x00FFFFFF));
        assertEquals(0xFFFFFFFF, IconRenderMath.selectBadgeForeground(0x00000000));
    }

    @Test
    public void buildFallbackInitialKeepsFullCodePointsAndUppercasesLetters() {
        assertEquals("A", IconRenderMath.buildFallbackInitial("alpha"));
        assertEquals("Y", IconRenderMath.buildFallbackInitial("YouTube"));
        assertEquals("B", IconRenderMath.buildFallbackInitial("   beta"));
        assertEquals("1", IconRenderMath.buildFallbackInitial("1Password"));
        assertEquals("A", IconRenderMath.buildFallbackInitial("\u0000\u0007alpha"));
        assertEquals("\u00c9", IconRenderMath.buildFallbackInitial("\u00e9clair"));
        assertEquals("?", IconRenderMath.buildFallbackInitial(""));
        assertEquals("?", IconRenderMath.buildFallbackInitial("   \t\n"));
        assertEquals("?", IconRenderMath.buildFallbackInitial(null));

        String emoji = new String(Character.toChars(0x1F600));
        String initial = IconRenderMath.buildFallbackInitial(emoji + "App");
        assertEquals(emoji, initial);
        assertEquals(2, initial.length());
        assertEquals(1, initial.codePointCount(0, initial.length()));
        assertTrue(Character.isHighSurrogate(initial.charAt(0)));
        assertTrue(Character.isLowSurrogate(initial.charAt(1)));

        String emojiInitial = IconRenderMath.buildFallbackInitial("\ud83d\ude00");
        assertEquals(emoji, emojiInitial);
    }
}
