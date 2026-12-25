package com.monoui.app.core;

import android.Manifest;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.service.quicksettings.TileService;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Applies, restores, and inspects the Motorola theme customization overlay setting.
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
            String merged = ThemeJsonMerger.merge(current, normalizedHex, safeStyle, System.currentTimeMillis());
            if (!Settings.Secure.putString(resolver, SETTING_KEY, merged)) {
                return false;
            }
            PresetStore.saveLastApplied(context, normalizedHex, safeStyle);
            syncMonoTile(context);
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    /**
     * Restores the exact first-run backup (bumping its timestamp so SystemUI reloads immediately).
     * If the factory setting was null or blank, removes only the three color keys instead.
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
            syncMonoTile(context);
            return true;
        } catch (SecurityException e) {
            return false;
        }
    }

    /**
     * Returns true only when the live setting explicitly stores theme_style as MONOCHROMATIC
     * (ignoring case). Missing settings, corrupt JSON, and unknown styles are not monochrome-active.
     */
    public static boolean isMonochromeActive(Context context) {
        String raw = readRawSetting(context);
        if (raw == null) {
            return false;
        }
        try {
            JSONObject root = new JSONObject(raw);
            if (!root.has(ThemeJsonMerger.KEY_THEME_STYLE) || root.isNull(ThemeJsonMerger.KEY_THEME_STYLE)) {
                return false;
            }
            String storedStyle = root.getString(ThemeJsonMerger.KEY_THEME_STYLE);
            return ThemeStyle.MONOCHROMATIC.name().equalsIgnoreCase(storedStyle);
        } catch (JSONException e) {
            return false;
        }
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
