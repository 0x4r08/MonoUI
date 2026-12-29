package com.monoui.app.core;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Constructor;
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
    }

    @Test
    public void shortcutPackageArraysAreDefensivelyCopied() {
        String[] first = OemProfile.getStyleShortcutPackages(OemProfile.OemFamily.SAMSUNG);
        first[0] = "corrupted";
        assertEquals("com.samsung.android.app.dressroom",
            OemProfile.getStyleShortcutPackages(OemProfile.OemFamily.SAMSUNG)[0]);
    }

    @Test
    public void compatibilityNotesAreTruthfulAndOemSpecific() {
        String samsung36 = OemProfile.getThemeCompatibilityNote(OemProfile.OemFamily.SAMSUNG, 36);
        assertNotNull(samsung36);
        assertTrue(samsung36.contains("Color Palette"));
        assertTrue(samsung36.contains("Dual Messenger"));

        String samsung34 = OemProfile.getThemeCompatibilityNote(OemProfile.OemFamily.SAMSUNG, 34);
        assertNotNull(samsung34);
        assertTrue(samsung34.contains("Color Palette"));

        String xiaomi = OemProfile.getThemeCompatibilityNote(OemProfile.OemFamily.XIAOMI, 35);
        assertNotNull(xiaomi);
        assertTrue(xiaomi.toLowerCase(Locale.US).contains("hyperos") || xiaomi.contains("MIUI"));
        assertTrue(xiaomi.contains("Hardware Grayscale"));

        assertNotNull(OemProfile.getThemeCompatibilityNote(OemProfile.OemFamily.OPLUS, 35));
        assertNotNull(OemProfile.getThemeCompatibilityNote(OemProfile.OemFamily.VIVO, 35));
        assertNull(OemProfile.getThemeCompatibilityNote(OemProfile.OemFamily.GOOGLE, 36));
        assertNull(OemProfile.getThemeCompatibilityNote(OemProfile.OemFamily.MOTOROLA, 36));
        assertNull(OemProfile.getThemeCompatibilityNote(OemProfile.OemFamily.NOTHING, 36));
        assertNull(OemProfile.getThemeCompatibilityNote(OemProfile.OemFamily.GENERIC, 36));
    }

    @Test
    public void legacyApiTiersGetConciseVersionNotes() {
        String android13 = OemProfile.getThemeCompatibilityNote(OemProfile.OemFamily.GOOGLE, 33);
        assertNotNull(android13);
        assertTrue(android13.contains("Spritz"));
        String android12 = OemProfile.getThemeCompatibilityNote(OemProfile.OemFamily.GENERIC, 31);
        assertNotNull(android12);
        assertTrue(android12.contains("Hardware Grayscale"));
    }

    @Test
    public void shizukuTipsExistOnlyForOemsWithExtraDeveloperToggles() {
        String xiaomi = OemProfile.getShizukuSetupTip(OemProfile.OemFamily.XIAOMI);
        assertNotNull(xiaomi);
        assertTrue(xiaomi.contains("USB debugging (Security settings)"));
        String oplus = OemProfile.getShizukuSetupTip(OemProfile.OemFamily.OPLUS);
        assertNotNull(oplus);
        assertTrue(oplus.contains("Disable permission monitoring"));
        assertNull(OemProfile.getShizukuSetupTip(OemProfile.OemFamily.GOOGLE));
        assertNull(OemProfile.getShizukuSetupTip(OemProfile.OemFamily.MOTOROLA));
        assertNull(OemProfile.getShizukuSetupTip(OemProfile.OemFamily.SAMSUNG));
        assertNull(OemProfile.getShizukuSetupTip(OemProfile.OemFamily.NOTHING));
        assertNull(OemProfile.getShizukuSetupTip(OemProfile.OemFamily.VIVO));
        assertNull(OemProfile.getShizukuSetupTip(OemProfile.OemFamily.GENERIC));
        assertNull(OemProfile.getShizukuSetupTip(null));
    }
}
