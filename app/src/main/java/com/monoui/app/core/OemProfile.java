package com.monoui.app.core;

import java.util.Locale;

/**
 * Pure-Java OEM compatibility registry. Callers pass Build.MANUFACTURER,
 * Build.BRAND and Build.VERSION.SDK_INT explicitly; this class has no Android imports.
 * v1.3.0 is zero-privilege and guides users through built-in settings only.
 */
public final class OemProfile {

    public enum OemFamily {
        GOOGLE,
        MOTOROLA,
        SAMSUNG,
        XIAOMI,
        OPLUS,
        NOTHING,
        VIVO,
        GENERIC
    }

    private static final String[] GOOGLE_PACKAGES = {
        "com.google.android.apps.wallpaper", "com.android.wallpaper"
    };
    private static final String[] GENERIC_PACKAGES = {
        "com.google.android.apps.wallpaper", "com.android.wallpaper"
    };
    private static final String[] MOTOROLA_PACKAGES = {
        "com.motorola.personalize", "com.google.android.apps.wallpaper"
    };
    private static final String[] SAMSUNG_PACKAGES = {
        "com.samsung.android.app.dressroom", "com.samsung.android.themestore"
    };
    private static final String[] XIAOMI_PACKAGES = {
        "com.android.thememanager", "com.miui.miwallpaper"
    };
    private static final String[] OPLUS_PACKAGES = {
        "com.oplus.wallpapers", "com.heytap.themestore"
    };
    private static final String[] NOTHING_PACKAGES = {
        "com.nothing.wallpaper", "com.google.android.apps.wallpaper"
    };
    private static final String[] VIVO_PACKAGES = {
        "com.bbk.theme"
    };

    private static final String STANDARD_GRAYSCALE_GUIDANCE =
        "Settings \u2192 Accessibility \u2192 Color correction (or Digital Wellbeing \u2192 Bedtime mode).";
    private static final String HONEST_LIVE_NOTE =
        "Some OEM Monet engines ignore pure grey/black/white seeds and fall back to a muted blue; "
            + "color changes usually apply after turning the screen off and back on.";

    private OemProfile() {
    }

    /**
     * Classifies a device from manufacturer and brand strings (case-insensitive, null-safe).
     * Unknown values fall back to GENERIC AOSP handling.
     */
    public static OemFamily detect(String manufacturer, String brand) {
        OemFamily fromManufacturer = detectToken(manufacturer);
        if (fromManufacturer != OemFamily.GENERIC) {
            return fromManufacturer;
        }
        return detectToken(brand);
    }

    /**
     * API-parameterized overload kept for callers that already hold Build.VERSION.SDK_INT.
     */
    public static OemFamily detect(String manufacturer, String brand, int sdkInt) {
        return detect(manufacturer, brand);
    }

    private static OemFamily detectToken(String value) {
        if (value == null) {
            return OemFamily.GENERIC;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return OemFamily.GENERIC;
        }
        if (normalized.contains("google")) {
            return OemFamily.GOOGLE;
        }
        if (normalized.contains("motorola") || normalized.contains("moto")) {
            return OemFamily.MOTOROLA;
        }
        if (normalized.contains("samsung")) {
            return OemFamily.SAMSUNG;
        }
        if (normalized.contains("xiaomi") || normalized.contains("redmi")
                || normalized.contains("poco")) {
            return OemFamily.XIAOMI;
        }
        if (normalized.contains("oneplus") || normalized.contains("oppo")
                || normalized.contains("realme")) {
            return OemFamily.OPLUS;
        }
        if (normalized.contains("nothing") || normalized.contains("cmf")) {
            return OemFamily.NOTHING;
        }
        if (normalized.contains("vivo") || normalized.contains("iqoo")) {
            return OemFamily.VIVO;
        }
        return OemFamily.GENERIC;
    }

    /**
     * Returns the ordered vendor personalization/wallpaper packages to try before the
     * generic ACTION_SET_WALLPAPER and display-settings fallbacks.
     */
    public static String[] getStyleShortcutPackages(OemFamily family) {
        if (family == null) {
            return GENERIC_PACKAGES.clone();
        }
        switch (family) {
            case GOOGLE:
                return GOOGLE_PACKAGES.clone();
            case MOTOROLA:
                return MOTOROLA_PACKAGES.clone();
            case SAMSUNG:
                return SAMSUNG_PACKAGES.clone();
            case XIAOMI:
                return XIAOMI_PACKAGES.clone();
            case OPLUS:
                return OPLUS_PACKAGES.clone();
            case NOTHING:
                return NOTHING_PACKAGES.clone();
            case VIVO:
                return VIVO_PACKAGES.clone();
            case GENERIC:
            default:
                return GENERIC_PACKAGES.clone();
        }
    }

    /**
     * Returns a concise one-line path into Android's built-in full-screen Color correction
     * settings for the detected OEM. MonoUI never runs an AccessibilityService.
     */
    public static String getGrayscaleGuidance(OemFamily family, int sdkInt) {
        if (family == null) {
            family = OemFamily.GENERIC;
        }
        switch (family) {
            case SAMSUNG:
                return "Settings \u2192 Accessibility \u2192 Vision enhancements \u2192 Color correction.";
            case XIAOMI:
                return "Settings \u2192 Additional settings \u2192 Accessibility \u2192 Vision "
                    + "\u2192 Color correction.";
            case OPLUS:
                return "Settings \u2192 Additional settings \u2192 Accessibility \u2192 Vision "
                    + "\u2192 Color correction (ColorOS/OxygenOS wording may vary).";
            case VIVO:
                return "Settings \u2192 Accessibility \u2192 Vision \u2192 Color correction "
                    + "(OriginOS/Funtouch wording may vary).";
            case GOOGLE:
            case MOTOROLA:
            case NOTHING:
            case GENERIC:
            default:
                return STANDARD_GRAYSCALE_GUIDANCE;
        }
    }

    /**
     * Honest note about OEM Monet engines and WallpaperColors seeds for the optional
     * static-render MonoLiveWallpaperService.
     */
    public static String getLiveWallpaperColorNote(OemFamily family) {
        if (family == null) {
            return HONEST_LIVE_NOTE;
        }
        switch (family) {
            case SAMSUNG:
                return "Samsung Color Palette may ignore pure grey/black/white seeds and fall back "
                    + "to a muted blue; color changes usually apply after turning the screen off "
                    + "and back on.";
            case XIAOMI:
                return "HyperOS/MIUI Monet may ignore pure grey/black/white seeds and fall back "
                    + "to a muted blue; color changes usually apply after turning the screen off "
                    + "and back on.";
            case OPLUS:
                return "ColorOS/OxygenOS Monet may ignore pure grey/black/white seeds and fall "
                    + "back to a muted blue; color changes usually apply after turning the screen "
                    + "off and back on.";
            case GOOGLE:
            case MOTOROLA:
            case NOTHING:
            case VIVO:
            case GENERIC:
            default:
                return HONEST_LIVE_NOTE;
        }
    }
}
