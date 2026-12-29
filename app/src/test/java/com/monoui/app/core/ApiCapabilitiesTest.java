package com.monoui.app.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.List;

import org.junit.Test;

public class ApiCapabilitiesTest {

    private static final int[] SUPPORTED_APIS = {31, 32, 33, 34, 35, 36, 37};

    @Test
    public void constantsAndUtilityShape() throws Exception {
        assertEquals(31, ApiCapabilities.MIN_SUPPORTED_SDK);
        assertEquals(37, ApiCapabilities.MAX_TESTED_SDK);
        Constructor<ApiCapabilities> constructor = ApiCapabilities.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(constructor.getModifiers()));
    }

    @Test
    public void featureFlagsMatchEveryApiLevel31Through37() {
        for (int sdk : SUPPORTED_APIS) {
            assertEquals("theme_style sdk=" + sdk, sdk >= 33, ApiCapabilities.supportsThemeStyle(sdk));
            assertEquals("monochromatic sdk=" + sdk, sdk >= 34, ApiCapabilities.supportsMonochromaticStyle(sdk));
            assertEquals("legacy accent sdk=" + sdk, sdk <= 32, ApiCapabilities.requiresLegacyAccentKey(sdk));
            assertEquals("photo picker sdk=" + sdk, sdk >= 33, ApiCapabilities.supportsSystemPhotoPicker(sdk));
            assertEquals("themed icons sdk=" + sdk, sdk >= 33, ApiCapabilities.supportsThemedIcons(sdk));
            assertEquals("auto themed icons sdk=" + sdk, sdk >= 36, ApiCapabilities.supportsAutoForcedThemedIcons(sdk));
            assertEquals("tile pending intent sdk=" + sdk, sdk >= 34, ApiCapabilities.requiresTilePendingIntent(sdk));
        }
    }

    @Test
    public void compatibilityAliasesDelegateToCanonicalFlags() {
        for (int sdk : SUPPORTED_APIS) {
            assertEquals(ApiCapabilities.supportsMonochromaticStyle(sdk),
                ApiCapabilities.supportsMonochromeStyle(sdk));
            assertEquals(ApiCapabilities.supportsSystemPhotoPicker(sdk),
                ApiCapabilities.supportsPhotoPicker(sdk));
            assertEquals(ApiCapabilities.requiresTilePendingIntent(sdk),
                ApiCapabilities.usesPendingIntentTileLaunch(sdk));
            assertEquals(sdk >= 35, ApiCapabilities.requiresEdgeToEdge(sdk, 36));
            assertEquals(sdk >= 36, ApiCapabilities.enforcesLargeScreenResizability(sdk, 36));
        }
        assertFalse(ApiCapabilities.requiresEdgeToEdge(35, 34));
        assertFalse(ApiCapabilities.enforcesLargeScreenResizability(36, 35));
        assertTrue(ApiCapabilities.requiresEdgeToEdge(35, 35));
        assertTrue(ApiCapabilities.enforcesLargeScreenResizability(36, 36));
        assertTrue(ApiCapabilities.requiresEdgeToEdge(37, 37));
    }

    @Test
    public void resolveEffectiveStyleMapsUnsupportedRequestsPerApiTier() {
        assertEquals(ThemeStyle.TONAL_SPOT, ApiCapabilities.resolveEffectiveStyle(ThemeStyle.MONOCHROMATIC, 31));
        assertEquals(ThemeStyle.TONAL_SPOT, ApiCapabilities.resolveEffectiveStyle(ThemeStyle.MONOCHROMATIC, 32));
        assertEquals(ThemeStyle.TONAL_SPOT, ApiCapabilities.resolveEffectiveStyle(ThemeStyle.VIBRANT, 31));
        assertEquals(ThemeStyle.TONAL_SPOT, ApiCapabilities.resolveEffectiveStyle(null, 32));

        assertEquals(ThemeStyle.SPRITZ, ApiCapabilities.resolveEffectiveStyle(ThemeStyle.MONOCHROMATIC, 33));
        assertEquals(ThemeStyle.SPRITZ, ApiCapabilities.resolveEffectiveStyle(null, 33));
        assertEquals(ThemeStyle.VIBRANT, ApiCapabilities.resolveEffectiveStyle(ThemeStyle.VIBRANT, 33));
        assertEquals(ThemeStyle.TONAL_SPOT, ApiCapabilities.resolveEffectiveStyle(ThemeStyle.TONAL_SPOT, 33));

        assertEquals(ThemeStyle.MONOCHROMATIC, ApiCapabilities.resolveEffectiveStyle(ThemeStyle.MONOCHROMATIC, 34));
        assertEquals(ThemeStyle.MONOCHROMATIC, ApiCapabilities.resolveEffectiveStyle(null, 34));
        assertEquals(ThemeStyle.VIBRANT, ApiCapabilities.resolveEffectiveStyle(ThemeStyle.VIBRANT, 34));
        assertEquals(ThemeStyle.MONOCHROMATIC, ApiCapabilities.resolveEffectiveStyle(ThemeStyle.MONOCHROMATIC, 37));
        assertEquals(ThemeStyle.EXPRESSIVE, ApiCapabilities.resolveEffectiveStyle(ThemeStyle.EXPRESSIVE, 37));
    }

    @Test
    public void availableStylesHidesUnsupportedStylesByApiTier() {
        assertTrue(ApiCapabilities.availableStyles(31).isEmpty());
        assertTrue(ApiCapabilities.availableStyles(32).isEmpty());
        assertTrue(ApiCapabilities.availableStyles(30).isEmpty());

        List<ThemeStyle> api33 = ApiCapabilities.availableStyles(33);
        assertEquals(4, api33.size());
        assertTrue(api33.contains(ThemeStyle.SPRITZ));
        assertTrue(api33.contains(ThemeStyle.TONAL_SPOT));
        assertTrue(api33.contains(ThemeStyle.VIBRANT));
        assertTrue(api33.contains(ThemeStyle.EXPRESSIVE));
        assertFalse(api33.contains(ThemeStyle.MONOCHROMATIC));

        for (int sdk = 34; sdk <= 37; sdk++) {
            List<ThemeStyle> styles = ApiCapabilities.availableStyles(sdk);
            assertEquals("size sdk=" + sdk, 5, styles.size());
            assertTrue("mono sdk=" + sdk, styles.contains(ThemeStyle.MONOCHROMATIC));
            for (ThemeStyle style : ThemeStyle.values()) {
                assertTrue("style " + style + " sdk=" + sdk, styles.contains(style));
            }
        }
    }

    @Test
    public void availableStylesIsDefensivelyCopied() {
        List<ThemeStyle> first = ApiCapabilities.availableStyles(36);
        try {
            first.clear();
        } catch (UnsupportedOperationException expected) {
            // Immutable list is also acceptable.
        }
        assertFalse(ApiCapabilities.availableStyles(36).isEmpty());
    }
}
