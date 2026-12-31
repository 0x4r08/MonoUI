package com.monoui.app.core;

/**
 * Pure-Java Android API 31-37 capability matrix for the Play-safe MonoUI v1.3.0
 * baseline. All decisions take an explicit sdkInt/targetSdk so unit tests cover
 * every tier on the JVM without Android imports.
 */
public final class ApiCapabilities {

    public static final int MIN_SUPPORTED_SDK = 31;
    public static final int MAX_TESTED_SDK = 37;

    private ApiCapabilities() {
    }

    /** System Photo Picker (ACTION_PICK_IMAGES) arrived in Android 13 (API 33). */
    public static boolean supportsSystemPhotoPicker(int sdkInt) {
        return sdkInt >= 33;
    }

    /** Public themed-icons opt-in exists from Android 13 (API 33). */
    public static boolean supportsThemedIcons(int sdkInt) {
        return sdkInt >= 33;
    }

    /** Android 16 QPR2+/17 can auto-theme third-party icons without monochrome assets. */
    public static boolean supportsAutoForcedThemedIcons(int sdkInt) {
        return sdkInt >= 36;
    }

    /** Predictive back (OnBackInvokedDispatcher) is available from Android 13 (API 33). */
    public static boolean supportsPredictiveBackApi(int sdkInt) {
        return sdkInt >= 33;
    }

    /** WallpaperColors color-hint support exists from Android 8.1 (API 27); always true here. */
    public static boolean supportsWallpaperColorHints(int sdkInt) {
        return sdkInt >= 27;
    }

    /** RoleManager.ROLE_HOME exists from Android 10 (API 29); always true for API 31-37. */
    public static boolean supportsRoleHome(int sdkInt) {
        return sdkInt >= 29;
    }

    /** Edge-to-edge is enforced when both the device and the app target API 35+. */
    public static boolean requiresEdgeToEdge(int sdkInt, int targetSdk) {
        return sdkInt >= 35 && targetSdk >= 35;
    }

    /** Android 16+ enforces large-screen resizability at 600dp for targetSdk 36+. */
    public static boolean enforcesLargeScreenResizability(int sdkInt, int targetSdk) {
        return sdkInt >= 36 && targetSdk >= 36;
    }

    /** AdaptiveIconDrawable.getMonochrome() layer exists from Android 13 (API 33). */
    public static boolean supportsNativeMonochromeLayer(int sdkInt) {
        return sdkInt >= 33;
    }

    /** RenderEffect.createBlurEffect exists from Android 12 (API 31); always true here. */
    public static boolean supportsRenderEffectBlur(int sdkInt) {
        return sdkInt >= 31;
    }

    /** ApplicationInfo.category exists from Android 8 (API 26); always true on API 31-37. */
    public static boolean supportsAppCategory(int sdkInt) {
        return sdkInt >= 26;
    }
}
