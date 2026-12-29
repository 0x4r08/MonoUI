package com.monoui.app.core;

import java.util.List;

/**
 * Pure-Java Android API 31-37 capability matrix. All decisions take an explicit
 * sdkInt so unit tests can cover every tier on the JVM without Android imports.
 */
public final class ApiCapabilities {

    public static final int MIN_SUPPORTED_SDK = 31;
    public static final int MAX_TESTED_SDK = 37;

    private static final List<ThemeStyle> NO_STYLES = List.of();
    private static final List<ThemeStyle> API_33_STYLES = List.of(
        ThemeStyle.SPRITZ,
        ThemeStyle.TONAL_SPOT,
        ThemeStyle.VIBRANT,
        ThemeStyle.EXPRESSIVE);
    private static final List<ThemeStyle> API_34_PLUS_STYLES = List.of(
        ThemeStyle.MONOCHROMATIC,
        ThemeStyle.SPRITZ,
        ThemeStyle.TONAL_SPOT,
        ThemeStyle.VIBRANT,
        ThemeStyle.EXPRESSIVE);

    private ApiCapabilities() {
    }

    /** Android 13 (API 33) introduced the theme_style key. */
    public static boolean supportsThemeStyle(int sdkInt) {
        return sdkInt >= 33;
    }

    /** Native MONOCHROMATIC theme_style debuted in Android 14 (API 34). */
    public static boolean supportsMonochromaticStyle(int sdkInt) {
        return sdkInt >= 34;
    }

    /** Alias used by the OEM compatibility reference. */
    public static boolean supportsMonochromeStyle(int sdkInt) {
        return supportsMonochromaticStyle(sdkInt);
    }

    /** Android 12/12L use the legacy accent_color override key. */
    public static boolean requiresLegacyAccentKey(int sdkInt) {
        return sdkInt <= 32;
    }

    /** System Photo Picker (ACTION_PICK_IMAGES) arrived in Android 13. */
    public static boolean supportsSystemPhotoPicker(int sdkInt) {
        return sdkInt >= 33;
    }

    /** Alias used by the OEM compatibility reference. */
    public static boolean supportsPhotoPicker(int sdkInt) {
        return supportsSystemPhotoPicker(sdkInt);
    }

    /** Themed icons opt-in exists from Android 13 (API 33). */
    public static boolean supportsThemedIcons(int sdkInt) {
        return sdkInt >= 33;
    }

    /** Android 16 QPR2+/17 can auto-theme third-party icons without monochrome assets. */
    public static boolean supportsAutoForcedThemedIcons(int sdkInt) {
        return sdkInt >= 36;
    }

    /** TileService requires PendingIntent launch from Android 14 (API 34). */
    public static boolean requiresTilePendingIntent(int sdkInt) {
        return sdkInt >= 34;
    }

    /** Alias used by the OEM compatibility reference. */
    public static boolean usesPendingIntentTileLaunch(int sdkInt) {
        return requiresTilePendingIntent(sdkInt);
    }

    /** Edge-to-edge is enforced when both the device and the app target API 35+. */
    public static boolean requiresEdgeToEdge(int sdkInt, int targetSdk) {
        return sdkInt >= 35 && targetSdk >= 35;
    }

    /** Android 16+ enforces large-screen resizability at 600dp for targetSdk 36+. */
    public static boolean enforcesLargeScreenResizability(int sdkInt, int targetSdk) {
        return sdkInt >= 36 && targetSdk >= 36;
    }

    /**
     * Resolves the style that should actually be written for the running API level.
     * API 31-32 have no theme_style; API 33 maps MONOCHROMATIC to low-chroma SPRITZ.
     */
    public static ThemeStyle resolveEffectiveStyle(ThemeStyle requested, int sdkInt) {
        if (sdkInt <= 32) {
            return ThemeStyle.TONAL_SPOT;
        }
        if (sdkInt == 33) {
            if (requested == null || requested == ThemeStyle.MONOCHROMATIC) {
                return ThemeStyle.SPRITZ;
            }
            return requested;
        }
        return requested != null ? requested : ThemeStyle.MONOCHROMATIC;
    }

    /**
     * Returns the styles that are safe to offer in the UI for the API level.
     * API 31-32 expose none; API 33 excludes MONOCHROMATIC; API 34+ expose all.
     */
    public static List<ThemeStyle> availableStyles(int sdkInt) {
        if (sdkInt <= 32) {
            return NO_STYLES;
        }
        if (sdkInt == 33) {
            return API_33_STYLES;
        }
        return API_34_PLUS_STYLES;
    }
}
