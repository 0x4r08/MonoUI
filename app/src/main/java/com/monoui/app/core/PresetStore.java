package com.monoui.app.core;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Persistent, immutable first-run backup and last-applied preset storage.
 */
public final class PresetStore {

    private static final String PREFS_NAME = "monoui_prefs";
    private static final String KEY_HAS_BACKUP = "has_backup";
    private static final String KEY_BACKUP_JSON = "backup_json";
    private static final String KEY_LAST_HEX = "last_hex";
    private static final String KEY_LAST_STYLE = "last_style";
    private static final String KEY_MONO_INTENT = "mono_intent_enabled";
    private static final String DEFAULT_HEX = "FFFFFF";

    private PresetStore() {
    }

    /**
     * Captures the factory theme JSON once. A boolean sentinel records even a null factory value,
     * and later calls never overwrite the original backup.
     */
    public static void saveBackupIfAbsent(Context context, String rawJson) {
        SharedPreferences prefs = preferences(context);
        if (prefs.getBoolean(KEY_HAS_BACKUP, false)) {
            return;
        }
        SharedPreferences.Editor editor = prefs.edit();
        editor.putBoolean(KEY_HAS_BACKUP, true);
        if (rawJson == null) {
            editor.remove(KEY_BACKUP_JSON);
        } else {
            editor.putString(KEY_BACKUP_JSON, rawJson);
        }
        editor.apply();
    }

    public static boolean hasBackup(Context context) {
        return preferences(context).getBoolean(KEY_HAS_BACKUP, false);
    }

    public static String getBackupJson(Context context) {
        return preferences(context).getString(KEY_BACKUP_JSON, null);
    }

    /**
     * Persists the last successfully applied hex and style, normalizing invalid hex to FFFFFF
     * and null styles to MONOCHROMATIC.
     */
    public static void saveLastApplied(Context context, String hex, ThemeStyle style) {
        String safeHex;
        try {
            safeHex = ThemeJsonMerger.normalizeHex(hex);
        } catch (IllegalArgumentException e) {
            safeHex = DEFAULT_HEX;
        }
        ThemeStyle safeStyle = style != null ? style : ThemeStyle.MONOCHROMATIC;
        preferences(context).edit()
            .putString(KEY_LAST_HEX, safeHex)
            .putString(KEY_LAST_STYLE, safeStyle.name())
            .apply();
    }

    public static String getLastHex(Context context) {
        String stored = preferences(context).getString(KEY_LAST_HEX, null);
        try {
            return ThemeJsonMerger.normalizeHex(stored);
        } catch (IllegalArgumentException e) {
            return DEFAULT_HEX;
        }
    }

    public static ThemeStyle getLastStyle(Context context) {
        return ThemeStyle.fromString(preferences(context).getString(KEY_LAST_STYLE, null));
    }

    /**
     * Persists the explicit MonoUI mono intent across API 31-33 tiers where the platform
     * lacks MONOCHROMATIC (legacy accent_color on API 31-32, SPRITZ fallback on API 33).
     */
    public static void saveMonoIntentEnabled(Context context, boolean enabled) {
        preferences(context).edit()
            .putBoolean(KEY_MONO_INTENT, enabled)
            .apply();
    }

    public static boolean isMonoIntentEnabled(Context context) {
        return preferences(context).getBoolean(KEY_MONO_INTENT, false);
    }

    private static SharedPreferences preferences(Context context) {
        Context appContext = context.getApplicationContext();
        Context target = appContext != null ? appContext : context;
        return target.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
