package com.monoui.app.core;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * SharedPreferences store for all MonoUI state: v1.3.0 wallpaper/favorites keys
 * plus v2.0 icon pack/style/shape/scale, Smart Launcher layout presets, blur,
 * immersive/gesture actions, PIN state, and delegated launcher-config JSON
 * backed by a lazily created LauncherConfigStore on the same prefs file.
 * Listeners keep MonoHomeActivity and MonoLiveWallpaperService synced live.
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

    public static final String KEY_SELECTED_ICON_PACK_PKG = "selected_icon_pack_pkg";
    public static final String KEY_FORCE_MONO_ON_PACK = "force_mono_on_pack";
    public static final String KEY_ICON_SHAPE = "icon_shape";
    public static final String KEY_ICON_SCALE_PERCENT = "icon_scale_percent";
    public static final String KEY_ICON_SIZE_DP = "icon_size_dp";
    public static final String KEY_HOME_LAYOUT_PRESET = "home_layout_preset";
    public static final String KEY_SHOW_WIDGET_PAGE = "show_widget_page";
    public static final String KEY_SHOW_ALARM_LINE = "show_alarm_line";
    public static final String KEY_BLUR_PERCENT = "blur_percent";
    public static final String KEY_ULTRA_IMMERSIVE = "ultra_immersive";
    public static final String KEY_SWIPE_DOWN_ACTION = "swipe_down_action";
    public static final String KEY_DOUBLE_TAP_EMPTY_ACTION = "double_tap_empty_action";
    public static final String KEY_PIN_HASH = "pin_hash";
    public static final String KEY_PIN_FAIL_COUNT = "pin_fail_count";
    public static final String KEY_PIN_LOCKOUT_UNTIL_MS = "pin_lockout_until_ms";

    public static final String KEY_HOME_SLOTS = LauncherConfigStore.KEY_HOME_SLOTS;
    public static final String KEY_FOLDERS = LauncherConfigStore.KEY_FOLDERS;
    public static final String KEY_WIDGET_STACKS = LauncherConfigStore.KEY_WIDGET_STACKS;
    public static final String KEY_CUSTOM_CATEGORIES = LauncherConfigStore.KEY_CUSTOM_CATEGORIES;
    public static final String KEY_HIDDEN_KEYS = LauncherConfigStore.KEY_HIDDEN_KEYS;
    public static final String KEY_CATEGORY_OVERRIDES = LauncherConfigStore.KEY_CATEGORY_OVERRIDES;
    public static final String KEY_HEADER_WIDGET_ID = LauncherConfigStore.KEY_HEADER_WIDGET_ID;
    public static final String KEY_SCHEMA_VERSION = LauncherConfigStore.KEY_SCHEMA_VERSION;

    private static final int DEFAULT_SCRIM_PERCENT = 45;
    private static final int MIN_SCRIM_PERCENT = 0;
    private static final int MAX_SCRIM_PERCENT = 85;
    private static final int DEFAULT_ICON_SCALE_PERCENT = 100;
    private static final int DEFAULT_ICON_SIZE_DP = 46;
    private static final int DEFAULT_BLUR_PERCENT = 0;
    private static final int MIN_PERCENT = 0;
    private static final int MAX_BLUR_PERCENT = 100;
    private static final String ACTION_SEARCH = "search";
    private static final String ACTION_STUDIO = "studio";
    private static final String DEFAULT_SWIPE_DOWN_ACTION = ACTION_SEARCH;
    private static final String DEFAULT_DOUBLE_TAP_ACTION = ACTION_STUDIO;

    private final SharedPreferences prefs;
    private volatile LauncherConfigStore configStore;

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

    /** True for every v1.3/v2.0 preference key that affects the launcher surface. */
    public boolean isLauncherPreferenceKey(String key) {
        if (key == null) {
            return false;
        }
        return KEY_FAVORITE_KEYS.equals(key)
            || KEY_ICON_STYLE.equals(key)
            || KEY_SHOW_CLOCK.equals(key)
            || KEY_AUTO_LAUNCH_SINGLE_MATCH.equals(key)
            || KEY_HOME_SCRIM_PERCENT.equals(key)
            || KEY_SELECTED_ICON_PACK_PKG.equals(key)
            || KEY_FORCE_MONO_ON_PACK.equals(key)
            || KEY_ICON_SHAPE.equals(key)
            || KEY_ICON_SCALE_PERCENT.equals(key)
            || KEY_ICON_SIZE_DP.equals(key)
            || KEY_HOME_LAYOUT_PRESET.equals(key)
            || KEY_SHOW_WIDGET_PAGE.equals(key)
            || KEY_SHOW_ALARM_LINE.equals(key)
            || KEY_BLUR_PERCENT.equals(key)
            || KEY_ULTRA_IMMERSIVE.equals(key)
            || KEY_SWIPE_DOWN_ACTION.equals(key)
            || KEY_DOUBLE_TAP_EMPTY_ACTION.equals(key)
            || KEY_PIN_HASH.equals(key)
            || KEY_PIN_FAIL_COUNT.equals(key)
            || KEY_PIN_LOCKOUT_UNTIL_MS.equals(key)
            || KEY_HOME_SLOTS.equals(key)
            || KEY_FOLDERS.equals(key)
            || KEY_WIDGET_STACKS.equals(key)
            || KEY_CUSTOM_CATEGORIES.equals(key)
            || KEY_HIDDEN_KEYS.equals(key)
            || KEY_CATEGORY_OVERRIDES.equals(key)
            || KEY_HEADER_WIDGET_ID.equals(key)
            || KEY_SCHEMA_VERSION.equals(key);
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
            prefs.getString(KEY_ICON_STYLE,
                IconRenderMath.IconVisualStyle.FRAMELESS_AUTO.name()));
    }

    public void setIconStyle(IconRenderMath.IconVisualStyle style) {
        IconRenderMath.IconVisualStyle safe =
            style != null ? style : IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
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

    public String getSelectedIconPackPackage() {
        String value = prefs.getString(KEY_SELECTED_ICON_PACK_PKG, "");
        return value != null ? value.trim() : "";
    }

    public void setSelectedIconPackPackage(String packageName) {
        String safe = packageName != null ? packageName.trim() : "";
        prefs.edit().putString(KEY_SELECTED_ICON_PACK_PKG, safe).apply();
    }

    public boolean getForceMonoOnPack() {
        return prefs.getBoolean(KEY_FORCE_MONO_ON_PACK, false);
    }

    public boolean isForceMonoOnPack() {
        return getForceMonoOnPack();
    }

    public void setForceMonoOnPack(boolean enabled) {
        prefs.edit().putBoolean(KEY_FORCE_MONO_ON_PACK, enabled).apply();
    }

    public IconRenderMath.IconShape getIconShape() {
        return IconRenderMath.IconShape.fromString(
            prefs.getString(KEY_ICON_SHAPE, IconRenderMath.IconShape.FRAMELESS.name()));
    }

    public void setIconShape(IconRenderMath.IconShape shape) {
        IconRenderMath.IconShape safe =
            shape != null ? shape : IconRenderMath.IconShape.FRAMELESS;
        prefs.edit().putString(KEY_ICON_SHAPE, safe.name()).apply();
    }

    public int getIconScalePercent() {
        return IconRenderMath.clampIconScalePercent(
            prefs.getInt(KEY_ICON_SCALE_PERCENT, DEFAULT_ICON_SCALE_PERCENT));
    }

    public void setIconScalePercent(int percent) {
        prefs.edit().putInt(KEY_ICON_SCALE_PERCENT,
            IconRenderMath.clampIconScalePercent(percent)).apply();
    }

    public int getIconSizeDp() {
        return IconRenderMath.clampIconSizeDp(
            prefs.getInt(KEY_ICON_SIZE_DP, DEFAULT_ICON_SIZE_DP));
    }

    public void setIconSizeDp(int dp) {
        prefs.edit().putInt(KEY_ICON_SIZE_DP, IconRenderMath.clampIconSizeDp(dp)).apply();
    }

    public HomeLayoutMath.HomeLayoutPreset getHomeLayoutPreset() {
        return HomeLayoutMath.HomeLayoutPreset.fromString(
            prefs.getString(KEY_HOME_LAYOUT_PRESET,
                HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL.name()));
    }

    public void setHomeLayoutPreset(HomeLayoutMath.HomeLayoutPreset preset) {
        HomeLayoutMath.HomeLayoutPreset safe = preset != null
            ? preset : HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL;
        prefs.edit().putString(KEY_HOME_LAYOUT_PRESET, safe.name()).apply();
    }

    public boolean getShowWidgetPage() {
        return prefs.getBoolean(KEY_SHOW_WIDGET_PAGE, true);
    }

    public boolean isShowWidgetPage() {
        return getShowWidgetPage();
    }

    public void setShowWidgetPage(boolean show) {
        prefs.edit().putBoolean(KEY_SHOW_WIDGET_PAGE, show).apply();
    }

    public boolean getShowAlarmLine() {
        return prefs.getBoolean(KEY_SHOW_ALARM_LINE, true);
    }

    public boolean isShowAlarmLine() {
        return getShowAlarmLine();
    }

    public void setShowAlarmLine(boolean show) {
        prefs.edit().putBoolean(KEY_SHOW_ALARM_LINE, show).apply();
    }

    public int getBlurPercent() {
        return clampPercent(prefs.getInt(KEY_BLUR_PERCENT, DEFAULT_BLUR_PERCENT),
            MIN_PERCENT, MAX_BLUR_PERCENT);
    }

    public void setBlurPercent(int percent) {
        prefs.edit().putInt(KEY_BLUR_PERCENT,
            clampPercent(percent, MIN_PERCENT, MAX_BLUR_PERCENT)).apply();
    }

    public boolean getUltraImmersive() {
        return prefs.getBoolean(KEY_ULTRA_IMMERSIVE, false);
    }

    public boolean isUltraImmersive() {
        return getUltraImmersive();
    }

    public void setUltraImmersive(boolean enabled) {
        prefs.edit().putBoolean(KEY_ULTRA_IMMERSIVE, enabled).apply();
    }

    public String getSwipeDownAction() {
        return sanitizeLauncherAction(
            prefs.getString(KEY_SWIPE_DOWN_ACTION, DEFAULT_SWIPE_DOWN_ACTION),
            DEFAULT_SWIPE_DOWN_ACTION);
    }

    public void setSwipeDownAction(String action) {
        prefs.edit().putString(KEY_SWIPE_DOWN_ACTION,
            sanitizeLauncherAction(action, DEFAULT_SWIPE_DOWN_ACTION)).apply();
    }

    public String getDoubleTapEmptyAction() {
        return sanitizeLauncherAction(
            prefs.getString(KEY_DOUBLE_TAP_EMPTY_ACTION, DEFAULT_DOUBLE_TAP_ACTION),
            DEFAULT_DOUBLE_TAP_ACTION);
    }

    public void setDoubleTapEmptyAction(String action) {
        prefs.edit().putString(KEY_DOUBLE_TAP_EMPTY_ACTION,
            sanitizeLauncherAction(action, DEFAULT_DOUBLE_TAP_ACTION)).apply();
    }

    public String getPinHash() {
        String value = prefs.getString(KEY_PIN_HASH, "");
        return value != null ? value : "";
    }

    public void setPinHash(String hash) {
        prefs.edit().putString(KEY_PIN_HASH, hash != null ? hash : "").apply();
    }

    public int getPinFailCount() {
        int value = prefs.getInt(KEY_PIN_FAIL_COUNT, 0);
        return Math.max(0, value);
    }

    public void setPinFailCount(int count) {
        prefs.edit().putInt(KEY_PIN_FAIL_COUNT, Math.max(0, count)).apply();
    }

    public long getPinLockoutUntilMs() {
        long value = prefs.getLong(KEY_PIN_LOCKOUT_UNTIL_MS, 0L);
        return Math.max(0L, value);
    }

    public void setPinLockoutUntilMs(long timestampMs) {
        prefs.edit().putLong(KEY_PIN_LOCKOUT_UNTIL_MS, Math.max(0L, timestampMs)).apply();
    }

    public boolean isPinSet() {
        return getPinHash() != null && !getPinHash().isEmpty();
    }

    private static int clampPercent(int percent, int min, int max) {
        return Math.max(min, Math.min(max, percent));
    }

    private static String sanitizeLauncherAction(String raw, String fallback) {
        if (raw != null) {
            String normalized = raw.trim().toLowerCase(Locale.ROOT);
            if (isAllowedLauncherAction(normalized)) {
                return normalized;
            }
        }
        return fallback;
    }

    private static boolean isAllowedLauncherAction(String normalized) {
        return "search".equals(normalized)
            || "apps".equals(normalized)
            || "widgets".equals(normalized)
            || "studio".equals(normalized)
            || "none".equals(normalized);
    }

    private LauncherConfigStore getConfigStore() {
        LauncherConfigStore store = configStore;
        if (store == null) {
            synchronized (this) {
                store = configStore;
                if (store == null) {
                    store = new LauncherConfigStore(prefs);
                    configStore = store;
                }
            }
        }
        return store;
    }

    public List<LauncherConfigModels.HomeSlot> getHomeSlots() {
        return getConfigStore().getHomeSlots();
    }

    public void setHomeSlots(List<LauncherConfigModels.HomeSlot> slots) {
        getConfigStore().setHomeSlots(slots);
    }

    public List<LauncherConfigModels.FolderData> getFolders() {
        return getConfigStore().getFolders();
    }

    public void setFolders(List<LauncherConfigModels.FolderData> folders) {
        getConfigStore().setFolders(folders);
    }

    public List<LauncherConfigModels.WidgetStackData> getWidgetStacks() {
        return getConfigStore().getWidgetStacks();
    }

    public void setWidgetStacks(List<LauncherConfigModels.WidgetStackData> stacks) {
        getConfigStore().setWidgetStacks(stacks);
    }

    public List<LauncherConfigModels.CustomCategoryData> getCustomCategories() {
        return getConfigStore().getCustomCategories();
    }

    public void setCustomCategories(List<LauncherConfigModels.CustomCategoryData> categories) {
        getConfigStore().setCustomCategories(categories);
    }

    public Set<String> getHiddenKeys() {
        return getConfigStore().getHiddenKeys();
    }

    public void setHiddenKeys(Set<String> keys) {
        getConfigStore().setHiddenKeys(keys);
    }

    public Map<String, String> getCategoryOverrides() {
        return getConfigStore().getCategoryOverrides();
    }

    public void setCategoryOverrides(Map<String, String> overrides) {
        getConfigStore().setCategoryOverrides(overrides);
    }

    public int getHeaderWidgetId() {
        return getConfigStore().getHeaderWidgetId();
    }

    public void setHeaderWidgetId(int appWidgetId) {
        getConfigStore().setHeaderWidgetId(appWidgetId);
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
