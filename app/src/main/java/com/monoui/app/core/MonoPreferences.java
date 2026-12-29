package com.monoui.app.core;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;

/**
 * SharedPreferences store for all v1.3.0 MonoUI state: favorites, icon style,
 * home scrim/clock/search behavior, static wallpaper choices, and live wallpaper
 * seed/photo state. Listeners keep MonoHomeActivity and MonoLiveWallpaperService
 * synced live with edits from the Studio hub.
 */
public final class MonoPreferences {

    public enum WallpaperMode {
        PHOTO,
        PROCEDURAL
    }

    public static final String PREFS_NAME = "monoui_prefs";

    public static final String KEY_FAVORITE_KEYS = "favorite_keys";
    public static final String KEY_ICON_STYLE = "icon_style";
    public static final String KEY_SHOW_CLOCK = "show_clock";
    public static final String KEY_AUTO_LAUNCH_SINGLE_MATCH = "auto_launch_single_match";
    public static final String KEY_HOME_SCRIM_PERCENT = "home_scrim_percent";
    public static final String KEY_WALLPAPER_FILTER = "wallpaper_filter";
    public static final String KEY_WALLPAPER_STYLE = "wallpaper_style";
    public static final String KEY_WALLPAPER_TARGET = "wallpaper_target";
    public static final String KEY_WALLPAPER_MODE = "wallpaper_mode";
    public static final String KEY_LIVE_COLOR_SEED = "live_color_seed";
    public static final String KEY_LIVE_WALLPAPER_USES_PHOTO = "live_wallpaper_uses_photo";
    public static final String KEY_LAST_PHOTO_URI = "last_photo_uri";
    public static final String KEY_LIVE_WALLPAPER_REVISION = "live_wallpaper_revision";

    private static final int DEFAULT_SCRIM_PERCENT = 45;
    private static final int MIN_SCRIM_PERCENT = 0;
    private static final int MAX_SCRIM_PERCENT = 85;

    private final SharedPreferences prefs;

    public MonoPreferences(Context context) {
        Context application = context.getApplicationContext();
        Context safe = application != null ? application : context;
        prefs = safe.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public SharedPreferences getSharedPreferences() {
        return prefs;
    }

    /** Registers a listener; callers must keep a strong reference and unregister it. */
    public void registerListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        if (listener != null) {
            prefs.registerOnSharedPreferenceChangeListener(listener);
        }
    }

    public void unregisterListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        if (listener != null) {
            prefs.unregisterOnSharedPreferenceChangeListener(listener);
        }
    }

    /** Bumps a revision key so live wallpaper surfaces redraw even if values repeat. */
    public void notifyLiveWallpaperChanged() {
        long next = prefs.getLong(KEY_LIVE_WALLPAPER_REVISION, 0L) + 1L;
        prefs.edit().putLong(KEY_LIVE_WALLPAPER_REVISION, next).apply();
    }

    public boolean isLiveWallpaperPreferenceKey(String key) {
        return KEY_WALLPAPER_STYLE.equals(key)
            || KEY_WALLPAPER_MODE.equals(key)
            || KEY_LIVE_COLOR_SEED.equals(key)
            || KEY_LIVE_WALLPAPER_USES_PHOTO.equals(key)
            || KEY_LIVE_WALLPAPER_REVISION.equals(key);
    }

    public List<String> getFavoriteKeys() {
        List<String> result = new ArrayList<>();
        String raw = prefs.getString(KEY_FAVORITE_KEYS, "");
        if (raw == null || raw.trim().isEmpty()) {
            return result;
        }
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                Object value = array.opt(i);
                if (value instanceof String) {
                    String key = ((String) value).trim();
                    if (!key.isEmpty()) {
                        result.add(key);
                    }
                }
            }
        } catch (JSONException ignored) {
            // Corrupt preference falls back to an empty favorites dock.
        }
        return result;
    }

    public void setFavoriteKeys(List<String> keys) {
        JSONArray array = new JSONArray();
        if (keys != null) {
            for (String key : keys) {
                if (key != null && !key.trim().isEmpty()) {
                    array.put(key.trim());
                }
            }
        }
        prefs.edit().putString(KEY_FAVORITE_KEYS, array.toString()).apply();
    }

    public IconRenderMath.IconVisualStyle getIconStyle() {
        return IconRenderMath.IconVisualStyle.fromString(
            prefs.getString(KEY_ICON_STYLE, IconRenderMath.IconVisualStyle.MONO_LIGHT.name()));
    }

    public void setIconStyle(IconRenderMath.IconVisualStyle style) {
        IconRenderMath.IconVisualStyle safe =
            style != null ? style : IconRenderMath.IconVisualStyle.MONO_LIGHT;
        prefs.edit().putString(KEY_ICON_STYLE, safe.name()).apply();
    }

    public boolean getShowClock() {
        return prefs.getBoolean(KEY_SHOW_CLOCK, true);
    }

    public void setShowClock(boolean show) {
        prefs.edit().putBoolean(KEY_SHOW_CLOCK, show).apply();
    }

    public boolean getAutoLaunchSingleMatch() {
        return prefs.getBoolean(KEY_AUTO_LAUNCH_SINGLE_MATCH, false);
    }

    public void setAutoLaunchSingleMatch(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_LAUNCH_SINGLE_MATCH, enabled).apply();
    }

    public int getHomeScrimPercent() {
        return clampScrimPercent(prefs.getInt(KEY_HOME_SCRIM_PERCENT, DEFAULT_SCRIM_PERCENT));
    }

    public void setHomeScrimPercent(int percent) {
        prefs.edit().putInt(KEY_HOME_SCRIM_PERCENT, clampScrimPercent(percent)).apply();
    }

    private static int clampScrimPercent(int percent) {
        return Math.max(MIN_SCRIM_PERCENT, Math.min(MAX_SCRIM_PERCENT, percent));
    }

    public WallpaperMath.BwFilterPreset getWallpaperFilter() {
        return parseFilter(prefs.getString(
            KEY_WALLPAPER_FILTER, WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE.name()));
    }

    public void setWallpaperFilter(WallpaperMath.BwFilterPreset preset) {
        WallpaperMath.BwFilterPreset safe =
            preset != null ? preset : WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE;
        prefs.edit().putString(KEY_WALLPAPER_FILTER, safe.name()).apply();
    }

    public WallpaperMath.ProceduralStyle getWallpaperStyle() {
        return parseProceduralStyle(prefs.getString(
            KEY_WALLPAPER_STYLE, WallpaperMath.ProceduralStyle.PURE_AMOLED.name()));
    }

    public void setWallpaperStyle(WallpaperMath.ProceduralStyle style) {
        WallpaperMath.ProceduralStyle safe =
            style != null ? style : WallpaperMath.ProceduralStyle.PURE_AMOLED;
        prefs.edit().putString(KEY_WALLPAPER_STYLE, safe.name()).apply();
    }

    public WallpaperMath.WallpaperTarget getWallpaperTarget() {
        return parseTarget(prefs.getString(
            KEY_WALLPAPER_TARGET, WallpaperMath.WallpaperTarget.BOTH.name()));
    }

    public void setWallpaperTarget(WallpaperMath.WallpaperTarget target) {
        WallpaperMath.WallpaperTarget safe =
            target != null ? target : WallpaperMath.WallpaperTarget.BOTH;
        prefs.edit().putString(KEY_WALLPAPER_TARGET, safe.name()).apply();
    }

    public WallpaperMode getWallpaperMode() {
        return parseWallpaperMode(prefs.getString(
            KEY_WALLPAPER_MODE, WallpaperMode.PROCEDURAL.name()));
    }

    public void setWallpaperMode(WallpaperMode mode) {
        WallpaperMode safe = mode != null ? mode : WallpaperMode.PROCEDURAL;
        prefs.edit().putString(KEY_WALLPAPER_MODE, safe.name()).apply();
    }

    public WallpaperMath.LiveColorSeed getLiveColorSeed() {
        return WallpaperMath.LiveColorSeed.fromName(
            prefs.getString(KEY_LIVE_COLOR_SEED, WallpaperMath.LiveColorSeed.PURE_DARK.name()));
    }

    public void setLiveColorSeed(WallpaperMath.LiveColorSeed seed) {
        WallpaperMath.LiveColorSeed safe =
            seed != null ? seed : WallpaperMath.LiveColorSeed.PURE_DARK;
        prefs.edit().putString(KEY_LIVE_COLOR_SEED, safe.name()).apply();
    }

    public boolean isLiveWallpaperUsesPhoto() {
        return prefs.getBoolean(KEY_LIVE_WALLPAPER_USES_PHOTO, false);
    }

    public void setLiveWallpaperUsesPhoto(boolean usesPhoto) {
        prefs.edit().putBoolean(KEY_LIVE_WALLPAPER_USES_PHOTO, usesPhoto).apply();
    }

    public String getLastPhotoUri() {
        String value = prefs.getString(KEY_LAST_PHOTO_URI, "");
        return value != null ? value : "";
    }

    public void setLastPhotoUri(String uri) {
        prefs.edit().putString(KEY_LAST_PHOTO_URI, uri != null ? uri : "").apply();
    }

    public long getLiveWallpaperRevision() {
        return prefs.getLong(KEY_LIVE_WALLPAPER_REVISION, 0L);
    }

    private static WallpaperMath.BwFilterPreset parseFilter(String name) {
        if (name != null) {
            for (WallpaperMath.BwFilterPreset value : WallpaperMath.BwFilterPreset.values()) {
                if (value.name().equalsIgnoreCase(name.trim())) {
                    return value;
                }
            }
        }
        return WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE;
    }

    private static WallpaperMath.ProceduralStyle parseProceduralStyle(String name) {
        if (name != null) {
            for (WallpaperMath.ProceduralStyle value : WallpaperMath.ProceduralStyle.values()) {
                if (value.name().equalsIgnoreCase(name.trim())) {
                    return value;
                }
            }
        }
        return WallpaperMath.ProceduralStyle.PURE_AMOLED;
    }

    private static WallpaperMath.WallpaperTarget parseTarget(String name) {
        if (name != null) {
            for (WallpaperMath.WallpaperTarget value : WallpaperMath.WallpaperTarget.values()) {
                if (value.name().equalsIgnoreCase(name.trim())) {
                    return value;
                }
            }
        }
        return WallpaperMath.WallpaperTarget.BOTH;
    }

    private static WallpaperMode parseWallpaperMode(String name) {
        if (name != null) {
            for (WallpaperMode value : WallpaperMode.values()) {
                if (value.name().equalsIgnoreCase(name.trim())) {
                    return value;
                }
            }
        }
        return WallpaperMode.PROCEDURAL;
    }
}
