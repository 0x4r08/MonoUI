package com.monoui.app.core;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Schema-versioned JSON-in-SharedPreferences store for v2.0 launcher state:
 * home slots, folders, widget stacks, custom categories, hidden keys, category
 * overrides, and the header widget id. Reads are fault-tolerant and degrade to
 * empty defaults; writes are single-key atomic apply calls. On first v2 launch
 * legacy v1.3 favorite_keys are migrated into 17 LEFT_RAIL home slots without
 * ever overwriting an existing home_slots value.
 */
public final class LauncherConfigStore {

    public static final String PREFS_NAME = "monoui_prefs";
    public static final String KEY_HOME_SLOTS = "home_slots";
    public static final String KEY_FOLDERS = "folders";
    public static final String KEY_WIDGET_STACKS = "widget_stacks";
    public static final String KEY_CUSTOM_CATEGORIES = "custom_categories";
    public static final String KEY_HIDDEN_KEYS = "hidden_keys";
    public static final String KEY_CATEGORY_OVERRIDES = "category_overrides";
    public static final String KEY_HEADER_WIDGET_ID = "header_widget_id";
    public static final String KEY_SCHEMA_VERSION = "launcher_config_schema_version";
    public static final int SCHEMA_VERSION = LauncherConfigModels.SCHEMA_VERSION;

    private static final String KEY_LEGACY_FAVORITE_KEYS = "favorite_keys";
    private static final int LEFT_RAIL_SLOT_COUNT = 17;

    private final SharedPreferences prefs;
    private final Object migrationLock = new Object();
    private volatile boolean migrationEnsured;

    public LauncherConfigStore(Context context) {
        Context application = context.getApplicationContext();
        Context safe = application != null ? application : context;
        this.prefs = safe.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        ensureMigrated();
    }

    /** Package-private constructor bound to the exact SharedPreferences instance. */
    LauncherConfigStore(SharedPreferences sharedPreferences) {
        this.prefs = sharedPreferences;
        ensureMigrated();
    }

    private void ensureMigrated() {
        if (migrationEnsured || prefs == null) {
            return;
        }
        synchronized (migrationLock) {
            if (migrationEnsured) {
                return;
            }
            if (!prefs.contains(KEY_HOME_SLOTS)) {
                migrateLegacyFavorites();
            }
            migrationEnsured = true;
        }
    }

    private void migrateLegacyFavorites() {
        List<String> favorites = new ArrayList<>();
        String raw = readString(KEY_LEGACY_FAVORITE_KEYS, "");
        if (!raw.trim().isEmpty()) {
            try {
                JSONArray array = new JSONArray(raw);
                for (int i = 0; i < array.length(); i++) {
                    Object value = array.opt(i);
                    if (value instanceof String) {
                        String key = ((String) value).trim();
                        if (!key.isEmpty()) {
                            favorites.add(key);
                        }
                    }
                }
            } catch (JSONException ignored) {
                // Corrupt legacy favorites degrade to all-empty slots.
                favorites.clear();
            }
        }
        List<LauncherConfigModels.HomeSlot> slots = new ArrayList<>(LEFT_RAIL_SLOT_COUNT);
        for (int i = 0; i < LEFT_RAIL_SLOT_COUNT; i++) {
            if (i < favorites.size()) {
                slots.add(new LauncherConfigModels.HomeSlot(
                    i, LauncherConfigModels.SlotType.APP, favorites.get(i), "", -1, ""));
            } else {
                slots.add(new LauncherConfigModels.HomeSlot(
                    i, LauncherConfigModels.SlotType.EMPTY, "", "", -1, ""));
            }
        }
        String json = LauncherConfigModels.toHomeSlotsJson(slots);
        prefs.edit()
            .putString(KEY_HOME_SLOTS, json)
            .putInt(KEY_SCHEMA_VERSION, SCHEMA_VERSION)
            .apply();
    }

    private String readString(String key, String fallback) {
        if (prefs == null) {
            return fallback;
        }
        try {
            String value = prefs.getString(key, fallback);
            return value != null ? value : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private int readInt(String key, int fallback) {
        if (prefs == null) {
            return fallback;
        }
        try {
            return prefs.getInt(key, fallback);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    public List<LauncherConfigModels.HomeSlot> getHomeSlots() {
        ensureMigrated();
        try {
            return LauncherConfigModels.parseHomeSlots(readString(KEY_HOME_SLOTS, ""));
        } catch (RuntimeException e) {
            return new ArrayList<>();
        }
    }

    public void setHomeSlots(List<LauncherConfigModels.HomeSlot> slots) {
        String json = LauncherConfigModels.toHomeSlotsJson(slots);
        prefs.edit().putString(KEY_HOME_SLOTS, json).apply();
    }

    public List<LauncherConfigModels.FolderData> getFolders() {
        try {
            return LauncherConfigModels.parseFolders(readString(KEY_FOLDERS, ""));
        } catch (RuntimeException e) {
            return new ArrayList<>();
        }
    }

    public void setFolders(List<LauncherConfigModels.FolderData> folders) {
        String json = LauncherConfigModels.toFoldersJson(folders);
        prefs.edit().putString(KEY_FOLDERS, json).apply();
    }

    public List<LauncherConfigModels.WidgetStackData> getWidgetStacks() {
        try {
            return LauncherConfigModels.parseWidgetStacks(readString(KEY_WIDGET_STACKS, ""));
        } catch (RuntimeException e) {
            return new ArrayList<>();
        }
    }

    public void setWidgetStacks(List<LauncherConfigModels.WidgetStackData> stacks) {
        String json = LauncherConfigModels.toWidgetStacksJson(stacks);
        prefs.edit().putString(KEY_WIDGET_STACKS, json).apply();
    }

    public List<LauncherConfigModels.CustomCategoryData> getCustomCategories() {
        try {
            return LauncherConfigModels.parseCustomCategories(
                readString(KEY_CUSTOM_CATEGORIES, ""));
        } catch (RuntimeException e) {
            return new ArrayList<>();
        }
    }

    public void setCustomCategories(List<LauncherConfigModels.CustomCategoryData> categories) {
        String json = LauncherConfigModels.toCustomCategoriesJson(categories);
        prefs.edit().putString(KEY_CUSTOM_CATEGORIES, json).apply();
    }

    public Set<String> getHiddenKeys() {
        Set<String> result = new LinkedHashSet<>();
        String raw = readString(KEY_HIDDEN_KEYS, "");
        if (raw.trim().isEmpty()) {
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
            result.clear();
        } catch (RuntimeException ignored) {
            result.clear();
        }
        return result;
    }

    public void setHiddenKeys(Set<String> keys) {
        JSONArray array = new JSONArray();
        if (keys != null) {
            for (String key : keys) {
                if (key != null && !key.trim().isEmpty()) {
                    array.put(key.trim());
                }
            }
        }
        prefs.edit().putString(KEY_HIDDEN_KEYS, array.toString()).apply();
    }

    public Map<String, String> getCategoryOverrides() {
        Map<String, String> result = new LinkedHashMap<>();
        String raw = readString(KEY_CATEGORY_OVERRIDES, "");
        if (raw.trim().isEmpty()) {
            return result;
        }
        try {
            JSONObject object = new JSONObject(raw);
            Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (key == null) {
                    continue;
                }
                String trimmedKey = key.trim();
                if (trimmedKey.isEmpty()) {
                    continue;
                }
                Object value = object.opt(key);
                if (value instanceof String) {
                    String category = ((String) value).trim();
                    if (!category.isEmpty()) {
                        result.put(trimmedKey, category);
                    }
                }
            }
        } catch (JSONException ignored) {
            result.clear();
        } catch (RuntimeException ignored) {
            result.clear();
        }
        return result;
    }

    public void setCategoryOverrides(Map<String, String> overrides) {
        JSONObject object = new JSONObject();
        if (overrides != null) {
            for (Map.Entry<String, String> entry : overrides.entrySet()) {
                if (entry == null || entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                String key = entry.getKey().trim();
                String value = entry.getValue().trim();
                if (key.isEmpty() || value.isEmpty()) {
                    continue;
                }
                try {
                    object.put(key, value);
                } catch (JSONException ignored) {
                    // Skip malformed entries; remaining overrides still persist.
                }
            }
        }
        prefs.edit().putString(KEY_CATEGORY_OVERRIDES, object.toString()).apply();
    }

    public int getHeaderWidgetId() {
        int id = readInt(KEY_HEADER_WIDGET_ID, -1);
        return id >= 0 ? id : -1;
    }

    public void setHeaderWidgetId(int appWidgetId) {
        int safe = appWidgetId >= 0 ? appWidgetId : -1;
        prefs.edit().putInt(KEY_HEADER_WIDGET_ID, safe).apply();
    }
}
