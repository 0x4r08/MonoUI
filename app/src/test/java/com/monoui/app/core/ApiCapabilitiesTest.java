package com.monoui.app.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;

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
            assertEquals("photo picker sdk=" + sdk, sdk >= 33,
                ApiCapabilities.supportsSystemPhotoPicker(sdk));
            assertEquals("themed icons sdk=" + sdk, sdk >= 33,
                ApiCapabilities.supportsThemedIcons(sdk));
            assertEquals("auto themed icons sdk=" + sdk, sdk >= 36,
                ApiCapabilities.supportsAutoForcedThemedIcons(sdk));
            assertEquals("predictive back sdk=" + sdk, sdk >= 33,
                ApiCapabilities.supportsPredictiveBackApi(sdk));
            assertEquals("wallpaper color hints sdk=" + sdk, sdk >= 27,
                ApiCapabilities.supportsWallpaperColorHints(sdk));
            assertEquals("role home sdk=" + sdk, sdk >= 29,
                ApiCapabilities.supportsRoleHome(sdk));
            assertEquals("native monochrome layer sdk=" + sdk, sdk >= 33,
                ApiCapabilities.supportsNativeMonochromeLayer(sdk));
            assertEquals("render effect blur sdk=" + sdk, sdk >= 31,
                ApiCapabilities.supportsRenderEffectBlur(sdk));
            assertEquals("app category sdk=" + sdk, sdk >= 26,
                ApiCapabilities.supportsAppCategory(sdk));
        }
    }

    @Test
    public void v2CapabilityBoundariesAreExact() {
        assertFalse(ApiCapabilities.supportsNativeMonochromeLayer(31));
        assertFalse(ApiCapabilities.supportsNativeMonochromeLayer(32));
        assertTrue(ApiCapabilities.supportsNativeMonochromeLayer(33));
        assertTrue(ApiCapabilities.supportsNativeMonochromeLayer(37));

        assertFalse(ApiCapabilities.supportsRenderEffectBlur(30));
        assertTrue(ApiCapabilities.supportsRenderEffectBlur(31));
        assertTrue(ApiCapabilities.supportsRenderEffectBlur(37));

        assertFalse(ApiCapabilities.supportsAppCategory(25));
        assertTrue(ApiCapabilities.supportsAppCategory(26));
        assertTrue(ApiCapabilities.supportsAppCategory(31));
    }

    @Test
    public void legacyCapabilityBoundariesAreExact() {
        assertFalse(ApiCapabilities.supportsWallpaperColorHints(26));
        assertTrue(ApiCapabilities.supportsWallpaperColorHints(27));
        assertFalse(ApiCapabilities.supportsRoleHome(28));
        assertTrue(ApiCapabilities.supportsRoleHome(29));
        assertFalse(ApiCapabilities.supportsPredictiveBackApi(32));
        assertTrue(ApiCapabilities.supportsPredictiveBackApi(33));
    }

    @Test
    public void edgeToEdgeRequiresBothSdkAndTargetAtLeast35() {
        for (int sdk : SUPPORTED_APIS) {
            for (int target : new int[] {31, 32, 33, 34, 35, 36, 37}) {
                assertEquals(
                    "edgeToEdge sdk=" + sdk + " target=" + target,
                    sdk >= 35 && target >= 35,
                    ApiCapabilities.requiresEdgeToEdge(sdk, target));
            }
        }
        assertTrue(ApiCapabilities.requiresEdgeToEdge(35, 35));
        assertFalse(ApiCapabilities.requiresEdgeToEdge(34, 36));
        assertFalse(ApiCapabilities.requiresEdgeToEdge(36, 34));
        assertTrue(ApiCapabilities.requiresEdgeToEdge(37, 37));
    }

    @Test
    public void largeScreenResizabilityRequiresBothSdkAndTargetAtLeast36() {
        for (int sdk : SUPPORTED_APIS) {
            for (int target : new int[] {31, 33, 35, 36, 37}) {
                assertEquals(
                    "resizability sdk=" + sdk + " target=" + target,
                    sdk >= 36 && target >= 36,
                    ApiCapabilities.enforcesLargeScreenResizability(sdk, target));
            }
        }
        assertTrue(ApiCapabilities.enforcesLargeScreenResizability(36, 36));
        assertFalse(ApiCapabilities.enforcesLargeScreenResizability(35, 36));
        assertFalse(ApiCapabilities.enforcesLargeScreenResizability(36, 35));
        assertTrue(ApiCapabilities.enforcesLargeScreenResizability(37, 37));
    }
}
