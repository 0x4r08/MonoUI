package com.monoui.app.core;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Locale;

import org.junit.Test;

public class OemProfileTest {

    @Test
    public void utilityClassCannotBeInstantiated() throws Exception {
        Constructor<OemProfile> constructor = OemProfile.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(constructor.getModifiers()));
    }

    @Test
    public void shizukuTipMethodIsGone() {
        for (Method method : OemProfile.class.getDeclaredMethods()) {
            assertFalse("Stale Shizuku helper must be removed: " + method.getName(),
                method.getName().toLowerCase(Locale.ROOT).contains("shizuku"));
        }
    }

    @Test
    public void detectRecognizesEveryDocumentedManufacturerAndBrand() {
        assertEquals(OemProfile.OemFamily.GOOGLE, OemProfile.detect("Google", "google"));
        assertEquals(OemProfile.OemFamily.MOTOROLA, OemProfile.detect("motorola", "motorola"));
        assertEquals(OemProfile.OemFamily.MOTOROLA, OemProfile.detect("Moto", "moto"));
        assertEquals(OemProfile.OemFamily.SAMSUNG, OemProfile.detect("SAMSUNG", "samsung"));
        assertEquals(OemProfile.OemFamily.XIAOMI, OemProfile.detect("Xiaomi", "Xiaomi"));
        assertEquals(OemProfile.OemFamily.XIAOMI, OemProfile.detect("Redmi", "Redmi"));
        assertEquals(OemProfile.OemFamily.XIAOMI, OemProfile.detect("POCO", "POCO"));
        assertEquals(OemProfile.OemFamily.OPLUS, OemProfile.detect("OnePlus", "OnePlus"));
        assertEquals(OemProfile.OemFamily.OPLUS, OemProfile.detect("OPPO", "OPPO"));
        assertEquals(OemProfile.OemFamily.OPLUS, OemProfile.detect("realme", "realme"));
        assertEquals(OemProfile.OemFamily.NOTHING, OemProfile.detect("Nothing", "Nothing"));
        assertEquals(OemProfile.OemFamily.NOTHING, OemProfile.detect("Nothing", "CMF"));
        assertEquals(OemProfile.OemFamily.VIVO, OemProfile.detect("vivo", "vivo"));
        assertEquals(OemProfile.OemFamily.VIVO, OemProfile.detect("iQOO", "iQOO"));
    }

    @Test
    public void detectFallsBackToGenericForUnknownNullAndBlankInputs() {
        assertEquals(OemProfile.OemFamily.GENERIC, OemProfile.detect("Fairphone", "Fairphone"));
        assertEquals(OemProfile.OemFamily.GENERIC, OemProfile.detect(null, null));
        assertEquals(OemProfile.OemFamily.GENERIC, OemProfile.detect("", "   "));
        assertEquals(OemProfile.OemFamily.GENERIC, OemProfile.detect(null, ""));
        assertEquals(OemProfile.OemFamily.GENERIC, OemProfile.detect("unknown", null));
    }

    @Test
    public void detectFallsBackToBrandAndIsLocaleIndependent() {
        assertEquals(OemProfile.OemFamily.SAMSUNG, OemProfile.detect("unknown", "Samsung"));
        assertEquals(OemProfile.OemFamily.SAMSUNG, OemProfile.detect("  ", "  samsung  "));
        assertEquals(OemProfile.OemFamily.MOTOROLA, OemProfile.detect("Motorola Mobility", "motorola"));
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            assertEquals(OemProfile.OemFamily.XIAOMI, OemProfile.detect("XIAOMI", "xiaomi"));
            assertEquals(OemProfile.OemFamily.GOOGLE, OemProfile.detect("google", "google"));
            assertEquals(OemProfile.OemFamily.NOTHING, OemProfile.detect("nothing", "cmf"));
            assertEquals(OemProfile.OemFamily.VIVO, OemProfile.detect("IQOO", "iqoo"));
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    public void shortcutPackagesAreOrderedNonEmptyAndNonNullForEveryFamily() {
        for (OemProfile.OemFamily family : OemProfile.OemFamily.values()) {
            String[] packages = OemProfile.getStyleShortcutPackages(family);
            assertNotNull("Null list for " + family, packages);
            assertTrue("Empty list for " + family, packages.length > 0);
            for (String pkg : packages) {
                assertNotNull("Null pkg for " + family, pkg);
                assertFalse("Blank pkg for " + family, pkg.trim().isEmpty());
            }
        }
        assertArrayEquals(new String[] {
            "com.samsung.android.app.dressroom", "com.samsung.android.themestore"
        }, OemProfile.getStyleShortcutPackages(OemProfile.OemFamily.SAMSUNG));
        assertArrayEquals(new String[] {
            "com.android.thememanager", "com.miui.miwallpaper"
        }, OemProfile.getStyleShortcutPackages(OemProfile.OemFamily.XIAOMI));
        assertArrayEquals(new String[] {
            "com.oplus.wallpapers", "com.heytap.themestore"
        }, OemProfile.getStyleShortcutPackages(OemProfile.OemFamily.OPLUS));
        assertArrayEquals(new String[] {
            "com.motorola.personalize", "com.google.android.apps.wallpaper"
        }, OemProfile.getStyleShortcutPackages(OemProfile.OemFamily.MOTOROLA));
        assertArrayEquals(new String[] {
            "com.nothing.wallpaper", "com.google.android.apps.wallpaper"
        }, OemProfile.getStyleShortcutPackages(OemProfile.OemFamily.NOTHING));
        assertArrayEquals(new String[] {
            "com.bbk.theme"
        }, OemProfile.getStyleShortcutPackages(OemProfile.OemFamily.VIVO));
        assertArrayEquals(new String[] {
            "com.google.android.apps.wallpaper", "com.android.wallpaper"
        }, OemProfile.getStyleShortcutPackages(OemProfile.OemFamily.GOOGLE));
        assertArrayEquals(new String[] {
            "com.google.android.apps.wallpaper", "com.android.wallpaper"
        }, OemProfile.getStyleShortcutPackages(OemProfile.OemFamily.GENERIC));
        assertArrayEquals(new String[] {
            "com.google.android.apps.wallpaper", "com.android.wallpaper"
        }, OemProfile.getStyleShortcutPackages(null));
    }

    @Test
    public void shortcutPackageArraysAreDefensivelyCopied() {
        String[] first = OemProfile.getStyleShortcutPackages(OemProfile.OemFamily.SAMSUNG);
        first[0] = "corrupted";
        assertEquals("com.samsung.android.app.dressroom",
            OemProfile.getStyleShortcutPackages(OemProfile.OemFamily.SAMSUNG)[0]);
    }

    @Test
    public void grayscaleGuidanceIsPresentAndSpecificForEveryFamilyAndTier() {
        for (int sdk : new int[] {31, 33, 36, 37}) {
            for (OemProfile.OemFamily family : OemProfile.OemFamily.values()) {
                String guidance = OemProfile.getGrayscaleGuidance(family, sdk);
                assertNotNull("Null guidance for " + family + " sdk=" + sdk, guidance);
                assertFalse("Blank guidance for " + family + " sdk=" + sdk,
                    guidance.trim().isEmpty());
                assertTrue("Guidance should mention Color correction for " + family,
                    guidance.toLowerCase(Locale.ROOT).contains("color correction"));
            }
            assertNotNull(OemProfile.getGrayscaleGuidance(null, sdk));
            assertFalse(OemProfile.getGrayscaleGuidance(null, sdk).trim().isEmpty());
        }
        String samsung = OemProfile.getGrayscaleGuidance(OemProfile.OemFamily.SAMSUNG, 36);
        assertTrue(samsung.contains("Vision enhancements"));
        assertTrue(samsung.contains("Color correction"));
        String xiaomi = OemProfile.getGrayscaleGuidance(OemProfile.OemFamily.XIAOMI, 36);
        assertTrue(xiaomi.contains("Additional settings"));
        assertTrue(xiaomi.contains("Vision"));
        String pixel = OemProfile.getGrayscaleGuidance(OemProfile.OemFamily.GOOGLE, 36);
        assertTrue(pixel.contains("Accessibility"));
        assertTrue(pixel.contains("Color correction"));
        String motorola = OemProfile.getGrayscaleGuidance(OemProfile.OemFamily.MOTOROLA, 36);
        assertTrue(motorola.contains("Color correction"));
        String generic = OemProfile.getGrayscaleGuidance(OemProfile.OemFamily.GENERIC, 31);
        assertTrue(generic.contains("Color correction"));
    }

    @Test
    public void liveWallpaperColorNoteIsHonestForEveryFamily() {
        for (OemProfile.OemFamily family : OemProfile.OemFamily.values()) {
            assertHonestLiveWallpaperNote(OemProfile.getLiveWallpaperColorNote(family));
        }
        assertHonestLiveWallpaperNote(OemProfile.getLiveWallpaperColorNote(null));
    }

    private static void assertHonestLiveWallpaperNote(String note) {
        assertNotNull(note);
        assertFalse(note.trim().isEmpty());
        String lower = note.toLowerCase(Locale.ROOT);
        assertTrue("Must mention muted blue fallback: " + note, lower.contains("muted blue"));
        assertTrue("Must mention grey/black/white seeds: " + note,
            lower.contains("grey") || lower.contains("gray") || lower.contains("neutral"));
        assertTrue("Must mention screen off/on application timing: " + note,
            lower.contains("screen off"));
    }
}
