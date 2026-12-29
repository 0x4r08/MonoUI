package com.monoui.app.core;

import android.Manifest;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.service.quicksettings.TileService;

/**
 * Applies, restores, and inspects the universal SystemUI theme customization setting
 * (theme_customization_overlay_packages) across Android 12-17 and OEM skins.
 */
public final class ThemeEngine {

    public static final String SETTING_KEY = "theme_customization_overlay_packages";
    private static final String MONO_TILE_CLASS = "com.monoui.app.tiles.MonoThemeTileService";

    private ThemeEngine() {
    }

    public static boolean hasPermission(Context context) {
        return context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
            == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Merges the requested color and style into the live setting while preserving unrelated keys.
     * Captures the immutable first-run backup before the first write.
     *
     * @throws IllegalArgumentException if {@code hex} is invalid; nothing is written in that case
     */
    public static boolean applyTheme(Context context, String hex, ThemeStyle style) {
        String normalizedHex = ThemeJsonMerger.normalizeHex(hex);
        if (!hasPermission(context)) {
            return false;
        }
        ThemeStyle safeStyle = style != null ? style : ThemeStyle.MONOCHROMATIC;
        ContentResolver resolver = context.getContentResolver();
        try {
            String current = Settings.Secure.getString(resolver, SETTING_KEY);
            PresetStore.saveBackupIfAbsent(context, current);
            String merged = ThemeJsonMerger.mergeForApi(
                current, normalizedHex, safeStyle, System.currentTimeMillis(), Build.VERSION.SDK_INT);
            if (!Settings.Secure.putString(resolver, SETTING_KEY, merged)) {
                return false;
            }
            PresetStore.saveLastApplied(context, normalizedHex, safeStyle);
            PresetStore.saveMonoIntentEnabled(
                context, safeStyle == ThemeStyle.MONOCHROMATIC);
            syncMonoTile(context);
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    /**
     * Restores the exact first-run backup (bumping its timestamp so SystemUI reloads immediately).
     * If the factory setting was null or blank, removes all four managed color keys
     * (system_palette, accent_color, theme_style, color_source) instead.
     */
    public static boolean resetToDefault(Context context) {
        if (!hasPermission(context)) {
            return false;
        }
        ContentResolver resolver = context.getContentResolver();
        try {
            String current = Settings.Secure.getString(resolver, SETTING_KEY);
            // Capture the untouched factory configuration even if reset is pressed before any apply.
            PresetStore.saveBackupIfAbsent(context, current);
            String backup = PresetStore.getBackupJson(context);
            String restored;
            long now = System.currentTimeMillis();
            if (backup != null && !backup.trim().isEmpty()) {
                restored = ThemeJsonMerger.restoreBackup(backup, now);
            } else {
                restored = ThemeJsonMerger.stripColorKeys(current, now);
            }
            if (!Settings.Secure.putString(resolver, SETTING_KEY, restored)) {
                return false;
            }
            PresetStore.saveLastApplied(
                context,
                ThemeJsonMerger.extractPalette(restored),
                ThemeJsonMerger.extractStyle(restored)
            );
            PresetStore.saveMonoIntentEnabled(context, false);
            syncMonoTile(context);
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    /**
     * Tier-consistent monochrome state: API 31-32 require mono intent plus a neutral legacy
     * palette; API 33 requires mono intent plus stored SPRITZ; API 34+ require stored
     * MONOCHROMATIC.
     */
    public static boolean isMonochromeActive(Context context) {
        String raw = readRawSetting(context);
        return ThemeJsonMerger.isMonochromeActiveForApi(
            raw, Build.VERSION.SDK_INT, PresetStore.isMonoIntentEnabled(context));
    }

    public static ThemeStyle getCurrentStyle(Context context) {
        return ThemeJsonMerger.extractStyle(readRawSetting(context));
    }

    public static String getCurrentPalette(Context context) {
        return ThemeJsonMerger.extractPalette(readRawSetting(context));
    }

    private static String readRawSetting(Context context) {
        try {
            return Settings.Secure.getString(context.getContentResolver(), SETTING_KEY);
        } catch (SecurityException e) {
            return null;
        }
    }

    private static void syncMonoTile(Context context) {
        try {
            TileService.requestListeningState(
                context,
                new ComponentName(context.getPackageName(), MONO_TILE_CLASS)
            );
        } catch (SecurityException | IllegalArgumentException ignored) {
            // Best-effort tile refresh: missing or unusable tile plumbing must never fail a theme write.
        }
    }
}
