package com.monoui.app.core;

import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.provider.Settings;
import android.service.quicksettings.TileService;

/**
 * Controls Android's display daltonizer so the entire screen renders in hardware grayscale.
 */
public final class GrayscaleEngine {

    public static final String KEY_ENABLED = "accessibility_display_daltonizer_enabled";
    public static final String KEY_DALTONIZER = "accessibility_display_daltonizer";
    private static final String GRAY_TILE_CLASS = "com.monoui.app.tiles.GrayscaleTileService";

    private GrayscaleEngine() {
    }

    /**
     * True only when the daltonizer is enabled AND set to grayscale (mode 0).
     * A missing daltonizer key defaults to -1 so an unknown mode is never reported as grayscale.
     */
    public static boolean isEnabled(ContentResolver resolver) {
        return Settings.Secure.getInt(resolver, KEY_ENABLED, 0) == 1
            && Settings.Secure.getInt(resolver, KEY_DALTONIZER, -1) == 0;
    }

    /**
     * Enables or disables hardware grayscale. Returns false without throwing when the permission is missing.
     */
    public static boolean setEnabled(Context context, boolean enable) {
        ContentResolver resolver = context.getContentResolver();
        try {
            if (enable) {
                if (!Settings.Secure.putInt(resolver, KEY_DALTONIZER, 0)) {
                    return false;
                }
                if (!Settings.Secure.putInt(resolver, KEY_ENABLED, 1)) {
                    return false;
                }
            } else {
                if (!Settings.Secure.putInt(resolver, KEY_ENABLED, 0)) {
                    return false;
                }
                if (!Settings.Secure.putInt(resolver, KEY_DALTONIZER, -1)) {
                    return false;
                }
            }
        } catch (SecurityException e) {
            return false;
        }
        Context appContext = context.getApplicationContext();
        Context tileContext = appContext != null ? appContext : context;
        try {
            TileService.requestListeningState(
                tileContext,
                new ComponentName(context.getPackageName(), GRAY_TILE_CLASS)
            );
        } catch (SecurityException | IllegalArgumentException ignored) {
            // Best-effort tile refresh: the grayscale toggle is already persisted.
        }
        return true;
    }
}
