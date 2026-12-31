package com.monoui.app.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Pure-Java immutable launcher configuration models with schema-versioned,
 * fault-tolerant org.json serialization. Corrupt/missing/wrong-typed JSON degrades
 * to safe defaults and never throws. Zero Android imports.
 */
public final class LauncherConfigModels {

    public static final int SCHEMA_VERSION = 1;
    private static final int DEFAULT_WIDGET_STACK_HEIGHT_DP = 120;

    private LauncherConfigModels() {
    }

    public enum SlotType {
        APP,
        FOLDER,
        EMPTY;

        public static SlotType fromString(String raw) {
            if (raw == null) {
                return EMPTY;
            }
            String normalized = raw.trim();
            for (SlotType type : values()) {
                if (type.name().equalsIgnoreCase(normalized)) {
                    return type;
                }
            }
            return EMPTY;
        }
    }

    /** Home screen slot binding: primary app/folder, optional double-tap secondary. */
    public static final class HomeSlot {
        public final int slotId;
        public final SlotType type;
        public final String primaryComponent;
        public final String doubleTapComponent;
        public final int doubleTapWidgetId;
        public final String folderId;

        public HomeSlot(int slotId, SlotType type, String primaryComponent,
                String doubleTapComponent, int doubleTapWidgetId, String folderId) {
            this.slotId = Math.max(0, slotId);
            this.type = type != null ? type : SlotType.EMPTY;
            this.primaryComponent = safe(primaryComponent);
            this.doubleTapComponent = safe(doubleTapComponent);
            this.doubleTapWidgetId = doubleTapWidgetId >= 0 ? doubleTapWidgetId : -1;
            this.folderId = safe(folderId);
        }

        public JSONObject toJson() {
            JSONObject json = new JSONObject();
            try {
                json.put("slotId", slotId);
                json.put("type", type.name());
                json.put("primaryComponent", primaryComponent);
                json.put("doubleTapComponent", doubleTapComponent);
                json.put("doubleTapWidgetId", doubleTapWidgetId);
                json.put("folderId", folderId);
            } catch (JSONException ignored) {
                // Fields are simple primitives/strings; stay fault-tolerant.
            }
            return json;
        }

        public static HomeSlot fromJson(JSONObject json) {
            if (json == null) {
                return defaultSlot();
            }
            int slotId = readInt(json, "slotId", 0);
            SlotType type = SlotType.fromString(readString(json, "type", ""));
            String primary = readString(json, "primaryComponent", "");
            String doubleTap = readString(json, "doubleTapComponent", "");
            int widgetId = readInt(json, "doubleTapWidgetId", -1);
            String folderId = readString(json, "folderId", "");
            return new HomeSlot(slotId, type, primary, doubleTap, widgetId, folderId);
        }

        public static HomeSlot fromJson(String json) {
            JSONObject object = parseObject(json);
            return object != null ? fromJson(object) : defaultSlot();
        }

        private static HomeSlot defaultSlot() {
            return new HomeSlot(0, SlotType.EMPTY, "", "", -1, "");
        }
    }

    /** Home screen folder with ordered component keys. */
    public static final class FolderData {
        public final String folderId;
        public final String name;
        public final List<String> componentKeys;

        public FolderData(String folderId, String name, List<String> componentKeys) {
            this.folderId = safe(folderId);
            this.name = safe(name);
            List<String> copy = new ArrayList<>();
            if (componentKeys != null) {
                for (String key : componentKeys) {
                    if (key == null) {
                        continue;
                    }
                    String trimmed = key.trim();
                    if (!trimmed.isEmpty()) {
                        copy.add(trimmed);
                    }
                }
            }
            this.componentKeys = Collections.unmodifiableList(copy);
        }

        public JSONObject toJson() {
            JSONObject json = new JSONObject();
            try {
                json.put("folderId", folderId);
                json.put("name", name);
                JSONArray array = new JSONArray();
                for (String key : componentKeys) {
                    array.put(key);
                }
                json.put("componentKeys", array);
            } catch (JSONException ignored) {
                // Simple primitives/strings; stay fault-tolerant.
            }
            return json;
        }

        public static FolderData fromJson(JSONObject json) {
            if (json == null) {
                return defaultFolder();
            }
            String folderId = readString(json, "folderId", "");
            String name = readString(json, "name", "");
            List<String> keys = new ArrayList<>();
            JSONArray array = json.optJSONArray("componentKeys");
            if (array != null) {
                for (int i = 0; i < array.length(); i++) {
                    Object value = array.opt(i);
                    if (value instanceof String) {
                        keys.add((String) value);
                    }
                }
            }
            return new FolderData(folderId, name, keys);
        }

        public static FolderData fromJson(String json) {
            JSONObject object = parseObject(json);
            return object != null ? fromJson(object) : defaultFolder();
        }

        private static FolderData defaultFolder() {
            return new FolderData("", "", null);
        }
    }

    /** Swipeable widget stack metadata. */
    public static final class WidgetStackData {
        public final String stackId;
        public final List<Integer> appWidgetIds;
        public final int activeIndex;
        public final int heightDp;

        public WidgetStackData(String stackId, List<Integer> appWidgetIds, int activeIndex,
                int heightDp) {
            this.stackId = safe(stackId);
            List<Integer> ids = new ArrayList<>();
            if (appWidgetIds != null) {
                for (Integer id : appWidgetIds) {
                    if (id != null && id >= 0) {
                        ids.add(id);
                    }
                }
            }
            this.appWidgetIds = Collections.unmodifiableList(ids);
            if (ids.isEmpty()) {
                this.activeIndex = 0;
            } else {
                this.activeIndex = Math.max(0, Math.min(activeIndex, ids.size() - 1));
            }
            this.heightDp = heightDp > 0 ? heightDp : DEFAULT_WIDGET_STACK_HEIGHT_DP;
        }

        public JSONObject toJson() {
            JSONObject json = new JSONObject();
            try {
                json.put("stackId", stackId);
                JSONArray array = new JSONArray();
                for (Integer id : appWidgetIds) {
                    array.put(id.intValue());
                }
                json.put("appWidgetIds", array);
                json.put("activeIndex", activeIndex);
                json.put("heightDp", heightDp);
            } catch (JSONException ignored) {
                // Simple primitives/ints; stay fault-tolerant.
            }
            return json;
        }

        public static WidgetStackData fromJson(JSONObject json) {
            if (json == null) {
                return defaultStack();
            }
            String stackId = readString(json, "stackId", "");
            List<Integer> ids = new ArrayList<>();
            JSONArray array = json.optJSONArray("appWidgetIds");
            if (array != null) {
                for (int i = 0; i < array.length(); i++) {
                    Object value = array.opt(i);
                    if (value instanceof Number) {
                        double d = ((Number) value).doubleValue();
                        if (Double.isFinite(d)) {
                            int id = ((Number) value).intValue();
                            if (id >= 0) {
                                ids.add(id);
                            }
                        }
                    } else if (value instanceof String) {
                        try {
                            int id = Integer.parseInt(((String) value).trim());
                            if (id >= 0) {
                                ids.add(id);
                            }
                        } catch (NumberFormatException ignored) {
                            // Skip malformed widget ids.
                        }
                    }
                }
            }
            int activeIndex = readInt(json, "activeIndex", 0);
            int heightDp = readInt(json, "heightDp", DEFAULT_WIDGET_STACK_HEIGHT_DP);
            return new WidgetStackData(stackId, ids, activeIndex, heightDp);
        }

        public static WidgetStackData fromJson(String json) {
            JSONObject object = parseObject(json);
            return object != null ? fromJson(object) : defaultStack();
        }

        private static WidgetStackData defaultStack() {
            return new WidgetStackData("", null, 0, DEFAULT_WIDGET_STACK_HEIGHT_DP);
        }
    }

    /** User-created category id/name pair. */
    public static final class CustomCategoryData {
        public final String id;
        public final String name;

        public CustomCategoryData(String id, String name) {
            this.id = safe(id).trim();
            this.name = safe(name).trim();
        }

        public JSONObject toJson() {
            JSONObject json = new JSONObject();
            try {
                json.put("id", id);
                json.put("name", name);
            } catch (JSONException ignored) {
                // Simple strings; stay fault-tolerant.
            }
            return json;
        }

        public static CustomCategoryData fromJson(JSONObject json) {
            if (json == null) {
                return new CustomCategoryData("", "");
            }
            return new CustomCategoryData(
                readString(json, "id", ""),
                readString(json, "name", ""));
        }

        public static CustomCategoryData fromJson(String json) {
            JSONObject object = parseObject(json);
            return object != null ? fromJson(object) : new CustomCategoryData("", "");
        }
    }

    // ------------------------------------------------------------------
    // Schema-versioned list JSON helpers
    // ------------------------------------------------------------------

    public static String toHomeSlotsJson(List<HomeSlot> slots) {
        JSONArray array = new JSONArray();
        if (slots != null) {
            for (HomeSlot slot : slots) {
                if (slot != null) {
                    array.put(slot.toJson());
                }
            }
        }
        return toRootJson("slots", array);
    }

    public static List<HomeSlot> parseHomeSlots(String json) {
        List<HomeSlot> result = new ArrayList<>();
        JSONArray array = parseArray(json, "slots");
        if (array == null) {
            return result;
        }
        for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.optJSONObject(i);
            if (object != null) {
                result.add(HomeSlot.fromJson(object));
            }
        }
        return result;
    }

    public static String toFoldersJson(List<FolderData> folders) {
        JSONArray array = new JSONArray();
        if (folders != null) {
            for (FolderData folder : folders) {
                if (folder != null) {
                    array.put(folder.toJson());
                }
            }
        }
        return toRootJson("folders", array);
    }

    public static List<FolderData> parseFolders(String json) {
        List<FolderData> result = new ArrayList<>();
        JSONArray array = parseArray(json, "folders");
        if (array == null) {
            return result;
        }
        for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.optJSONObject(i);
            if (object != null) {
                result.add(FolderData.fromJson(object));
            }
        }
        return result;
    }

    public static String toWidgetStacksJson(List<WidgetStackData> stacks) {
        JSONArray array = new JSONArray();
        if (stacks != null) {
            for (WidgetStackData stack : stacks) {
                if (stack != null) {
                    array.put(stack.toJson());
                }
            }
        }
        return toRootJson("stacks", array);
    }

    public static List<WidgetStackData> parseWidgetStacks(String json) {
        List<WidgetStackData> result = new ArrayList<>();
        JSONArray array = parseArray(json, "stacks");
        if (array == null) {
            return result;
        }
        for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.optJSONObject(i);
            if (object != null) {
                result.add(WidgetStackData.fromJson(object));
            }
        }
        return result;
    }

    public static String toCustomCategoriesJson(List<CustomCategoryData> categories) {
        JSONArray array = new JSONArray();
        if (categories != null) {
            for (CustomCategoryData category : categories) {
                if (category != null) {
                    array.put(category.toJson());
                }
            }
        }
        return toRootJson("customCategories", array);
    }

    public static List<CustomCategoryData> parseCustomCategories(String json) {
        List<CustomCategoryData> result = new ArrayList<>();
        JSONArray array = parseArray(json, "customCategories");
        if (array == null) {
            return result;
        }
        for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.optJSONObject(i);
            if (object != null) {
                result.add(CustomCategoryData.fromJson(object));
            }
        }
        return result;
    }

    /**
     * Counts references to appWidgetId across the header slot (when headerWidgetId
     * equals a non-negative id), all widget stack id occurrences, and every
     * HomeSlot.doubleTapWidgetId reference. Negative appWidgetId always returns 0;
     * null lists/slots are tolerated.
     */
    public static int countWidgetIdOwners(int appWidgetId, int headerWidgetId,
            List<WidgetStackData> stacks, List<HomeSlot> slots) {
        if (appWidgetId < 0) {
            return 0;
        }
        int count = 0;
        if (headerWidgetId >= 0 && headerWidgetId == appWidgetId) {
            count++;
        }
        if (stacks != null) {
            for (WidgetStackData stack : stacks) {
                if (stack == null || stack.appWidgetIds == null) {
                    continue;
                }
                for (Integer id : stack.appWidgetIds) {
                    if (id != null && id.intValue() == appWidgetId) {
                        count++;
                    }
                }
            }
        }
        if (slots != null) {
            for (HomeSlot slot : slots) {
                if (slot != null && slot.doubleTapWidgetId >= 0
                        && slot.doubleTapWidgetId == appWidgetId) {
                    count++;
                }
            }
        }
        return count;
    }

    /** Returns true when any header/stack/HomeSlot reference still owns appWidgetId. */
    public static boolean isWidgetIdReferencedElsewhere(int appWidgetId, int headerWidgetId,
            List<WidgetStackData> stacks, List<HomeSlot> slots) {
        return countWidgetIdOwners(appWidgetId, headerWidgetId, stacks, slots) > 0;
    }

    private static String toRootJson(String key, JSONArray array) {
        try {
            JSONObject root = new JSONObject();
            root.put("schemaVersion", SCHEMA_VERSION);
            root.put(key, array);
            return root.toString();
        } catch (JSONException e) {
            return "{\"schemaVersion\":" + SCHEMA_VERSION + "}";
        }
    }

    private static JSONArray parseArray(String json, String key) {
        if (json == null) {
            return null;
        }
        String trimmed = json.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            if (trimmed.charAt(0) == '[') {
                return new JSONArray(trimmed);
            }
            JSONObject root = new JSONObject(trimmed);
            return root.optJSONArray(key);
        } catch (JSONException e) {
            return null;
        }
    }

    private static JSONObject parseObject(String json) {
        if (json == null) {
            return null;
        }
        String trimmed = json.trim();
        if (trimmed.isEmpty() || trimmed.charAt(0) != '{') {
            return null;
        }
        try {
            return new JSONObject(trimmed);
        } catch (JSONException e) {
            return null;
        }
    }

    private static String readString(JSONObject json, String key, String fallback) {
        if (json == null || !json.has(key) || json.isNull(key)) {
            return fallback;
        }
        Object value = json.opt(key);
        return value instanceof String ? (String) value : fallback;
    }

    private static int readInt(JSONObject json, String key, int fallback) {
        if (json == null || !json.has(key) || json.isNull(key)) {
            return fallback;
        }
        Object value = json.opt(key);
        if (value instanceof Number) {
            double d = ((Number) value).doubleValue();
            if (!Double.isFinite(d)) {
                return fallback;
            }
            return ((Number) value).intValue();
        }
        if (value instanceof String) {
            try {
                return Integer.parseInt(((String) value).trim());
            } catch (NumberFormatException e) {
                return fallback;
            }
        }
        return fallback;
    }

    private static String safe(String value) {
        return value != null ? value : "";
    }
}
