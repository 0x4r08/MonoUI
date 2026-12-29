package com.monoui.app.core;

import java.util.Locale;

/**
 * Pure-Java OEM compatibility registry. Callers pass Build.MANUFACTURER,
 * Build.BRAND and Build.VERSION.SDK_INT explicitly; this class has no Android imports.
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

    private static final String XIAOMI_TIP =
        "HyperOS/MIUI tip: Enable 'USB debugging (Security settings)' in Developer Options "
            + "if Shizuku grant is blocked.";
    private static final String OPLUS_TIP =
        "OxygenOS/ColorOS tip: Enable 'Disable permission monitoring' in Developer Options "
            + "if Shizuku grant is blocked.";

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
        String normalized = value.trim().toLowerCase(Locale.US);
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
     * Returns a concise, truthful inline note when an OEM or legacy API tier restricts
     * non-root theming, or null when no note is needed.
     */
    public static String getThemeCompatibilityNote(OemFamily family, int sdkInt) {
        if (family == null) {
            family = OemFamily.GENERIC;
        }
        switch (family) {
            case SAMSUNG:
                if (sdkInt >= 36) {
                    return "Samsung One UI: Quick Settings follow Samsung Color Palette (Google and "
                        + "Material You apps update immediately). On Android 16+/One UI 8.5+, an "
                        + "active Dual Messenger profile can revert palette updates.";
                }
                return "Samsung One UI: Quick Settings follow Samsung Color Palette (Google and "
                    + "Material You apps update immediately). Re-apply Color Palette in Settings if "
                    + "the look reverts.";
            case XIAOMI:
                return "HyperOS/MIUI: Control Center uses its own skin while Material You apps "
                    + "update cleanly. Hardware Grayscale converts the entire screen to B&W.";
            case OPLUS:
                return "ColorOS/OxygenOS: Material You apps update immediately; Hardware Grayscale "
                    + "gives full-screen B&W.";
            case VIVO:
                return "OriginOS/Funtouch OS: Material You apps update immediately; Hardware "
                    + "Grayscale gives full-screen B&W.";
            case GOOGLE:
            case MOTOROLA:
            case NOTHING:
            case GENERIC:
            default:
                if (sdkInt <= 32) {
                    return "Android 12/12L uses the accent palette and Hardware Grayscale for "
                        + "full-screen B&W.";
                }
                if (sdkInt == 33) {
                    return "Android 13 uses low-chroma Spritz; Hardware Grayscale covers remaining "
                        + "non-adaptive icons.";
                }
                return null;
        }
    }

    /**
     * Returns a one-line OEM developer-options tip for the Shizuku onboarding card,
     * or null on devices without a known extra toggle.
     */
    public static String getShizukuSetupTip(OemFamily family) {
        if (family == OemFamily.XIAOMI) {
            return XIAOMI_TIP;
        }
        if (family == OemFamily.OPLUS) {
            return OPLUS_TIP;
        }
        return null;
    }
}
