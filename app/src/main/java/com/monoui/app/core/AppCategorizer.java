package com.monoui.app.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Pure-Java Smart Launcher 6 style auto-categorization: Android
 * ApplicationInfo.category integer mapping, compact offline keyword heuristics,
 * user overrides, custom categories, hidden-app filtering, and ordered grouping.
 * Zero Android imports.
 */
public final class AppCategorizer {

    public enum AppCategory {
        COMMUNICATION("Communication"),
        INTERNET("Internet"),
        GAMES("Games"),
        MEDIA("Media"),
        UTILITIES("Utilities"),
        SETTINGS("Settings"),
        CUSTOM("Custom");

        public final String label;

        AppCategory(String label) {
            this.label = label;
        }

        /** Null-safe, case-insensitive lookup by enum name or label; defaults to UTILITIES. */
        public static AppCategory fromString(String value) {
            if (value == null) {
                return UTILITIES;
            }
            String normalized = value.trim();
            if (normalized.isEmpty()) {
                return UTILITIES;
            }
            for (AppCategory category : values()) {
                if (category.name().equalsIgnoreCase(normalized)
                        || category.label.equalsIgnoreCase(normalized)) {
                    return category;
                }
            }
            return UTILITIES;
        }
    }

    private static final String[] STANDARD_IDS = {
        "communication", "internet", "games", "media", "utilities", "settings"
    };

    private static final String[] COMMUNICATION_KEYWORDS = {
        "dialer", "phone", "call", "contact", "sms", "mms", "message", "whatsapp",
        "telegram", "signal", "discord", "slack", "mail", "gmail", "chat", "meet", "zoom"
    };
    private static final String[] INTERNET_KEYWORDS = {
        "browser", "chrome", "firefox", "brave", "opera", "edge", "maps", "youtube",
        "reddit", "twitter", "x", "instagram", "search", "news", "duckduckgo"
    };
    private static final String[] GAMES_KEYWORDS = {
        "game", "minecraft", "bgmi", "pubg", "cod", "chess", "roblox", "militia",
        "clash", "arcade", "puzzle"
    };
    private static final String[] MEDIA_KEYWORDS = {
        "camera", "gallery", "photo", "music", "spotify", "vlc", "video", "podcast",
        "audio", "recorder", "netflix", "prime", "hotstar", "tv"
    };
    private static final String[] SETTINGS_KEYWORDS = {
        "settings", "preference", "config", "security", "device", "battery",
        "wellbeing", "systemui", "personalize", "theme"
    };
    private static final String[] UTILITIES_KEYWORDS = {
        "files", "calculator", "clock", "calendar", "notes", "bank", "pay", "bhim",
        "upi", "shopping", "ride", "food"
    };

    private AppCategorizer() {
    }

    /**
     * Maps Android ApplicationInfo.category ints without importing Android:
     * 0 GAMES; 1/2/3 MEDIA; 4 COMMUNICATION; 5/6 INTERNET; 7 UTILITIES; else null.
     */
    public static AppCategory mapAndroidCategory(int categoryInt) {
        switch (categoryInt) {
            case 0:
                return AppCategory.GAMES;
            case 1:
            case 2:
            case 3:
                return AppCategory.MEDIA;
            case 4:
                return AppCategory.COMMUNICATION;
            case 5:
            case 6:
                return AppCategory.INTERNET;
            case 7:
                return AppCategory.UTILITIES;
            default:
                return null;
        }
    }

    /**
     * Classifies using the explicit Android category when non-null, otherwise the
     * lowercased package+label keyword heuristic, falling back to UTILITIES.
     */
    public static AppCategory classify(int categoryInt, String packageName, String label) {
        AppCategory mapped = mapAndroidCategory(categoryInt);
        if (mapped != null) {
            return mapped;
        }
        String haystack = (packageName == null ? "" : packageName.toLowerCase(Locale.ROOT))
            + " " + (label == null ? "" : label.toLowerCase(Locale.ROOT));
        if (containsAny(haystack, COMMUNICATION_KEYWORDS)) {
            return AppCategory.COMMUNICATION;
        }
        if (containsAny(haystack, INTERNET_KEYWORDS)) {
            return AppCategory.INTERNET;
        }
        if (containsAny(haystack, GAMES_KEYWORDS)) {
            return AppCategory.GAMES;
        }
        if (containsAny(haystack, MEDIA_KEYWORDS)) {
            return AppCategory.MEDIA;
        }
        if (containsAny(haystack, SETTINGS_KEYWORDS)) {
            return AppCategory.SETTINGS;
        }
        if (containsAny(haystack, UTILITIES_KEYWORDS)) {
            return AppCategory.UTILITIES;
        }
        return AppCategory.UTILITIES;
    }

    /** Convenience overload delegating with Android categoryInt = -1 (undefined). */
    public static AppCategory classify(String packageName, String label) {
        return classify(-1, packageName, label);
    }

    /** Returns the lowercase category id ("communication", ..., "custom"). */
    public static String categoryId(AppCategory category) {
        if (category == null) {
            return "utilities";
        }
        return category.name().toLowerCase(Locale.ROOT);
    }

    /**
     * Resolves a component's category id: non-empty override for componentKey wins
     * (custom_ ids preserved verbatim), otherwise auto classification.
     */
    public static String resolveCategoryId(int categoryInt, String packageName, String label,
            String componentKey, Map<String, String> overrides) {
        if (overrides != null && componentKey != null) {
            String override = overrides.get(componentKey);
            if (override != null) {
                String trimmed = override.trim();
                if (!trimmed.isEmpty()) {
                    return trimmed;
                }
            }
        }
        return categoryId(classify(categoryInt, packageName, label));
    }

    /**
     * Creates a deterministic custom category: name trimmed (default "Custom"),
     * id "custom_" + sanitized lowercase slug with a deterministic FNV-1a suffix
     * when the raw name needs lossy normalization.
     */
    public static LauncherConfigModels.CustomCategoryData createCustomCategory(String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) {
            name = "Custom";
        }
        String lower = name.toLowerCase(Locale.ROOT);
        StringBuilder slug = new StringBuilder(lower.length());
        boolean lastUnderscore = false;
        boolean needsSuffix = false;
        for (int i = 0; i < lower.length(); i++) {
            char ch = lower.charAt(i);
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) {
                slug.append(ch);
                lastUnderscore = false;
            } else if (ch == ' ' || ch == '-' || ch == '_') {
                if (slug.length() > 0 && !lastUnderscore) {
                    slug.append('_');
                    lastUnderscore = true;
                }
            } else {
                needsSuffix = true;
                if (slug.length() > 0 && !lastUnderscore) {
                    slug.append('_');
                    lastUnderscore = true;
                }
            }
        }
        while (slug.length() > 0 && slug.charAt(slug.length() - 1) == '_') {
            slug.deleteCharAt(slug.length() - 1);
        }
        if (slug.length() > 24) {
            slug.setLength(24);
            while (slug.length() > 0 && slug.charAt(slug.length() - 1) == '_') {
                slug.deleteCharAt(slug.length() - 1);
            }
            needsSuffix = true;
        }
        if (slug.length() == 0) {
            slug.append("category");
            needsSuffix = true;
        }
        String id = "custom_" + slug;
        if (needsSuffix) {
            id += "_" + String.format(Locale.ROOT, "%04x", fnv1a32(name) & 0xFFFF);
        }
        return new LauncherConfigModels.CustomCategoryData(id, name);
    }

    /**
     * Canonicalizes "pkg/cls" component keys by trimming and expanding a leading
     * dot class shorthand ("com.foo/.Main" -> "com.foo/com.foo.Main"). Null/blank
     * inputs return ""; malformed keys are preserved trimmed without throwing.
     */
    public static String canonicalizeComponentKey(String componentKey) {
        if (componentKey == null) {
            return "";
        }
        String trimmed = componentKey.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        int slash = trimmed.indexOf('/');
        if (slash <= 0 || slash != trimmed.lastIndexOf('/') || slash == trimmed.length() - 1) {
            return trimmed;
        }
        String pkg = trimmed.substring(0, slash);
        String cls = trimmed.substring(slash + 1);
        if (cls.startsWith(".")) {
            if (cls.length() <= 1) {
                return trimmed;
            }
            cls = pkg + cls;
        }
        return pkg + "/" + cls;
    }

    /**
     * Returns true iff canonicalized componentKey equals any canonicalized
     * non-null hidden key. Null/blank keys and null sets are tolerated safely.
     */
    public static boolean isHiddenComponent(String componentKey, Set<String> hiddenKeys) {
        if (componentKey == null || hiddenKeys == null || hiddenKeys.isEmpty()) {
            return false;
        }
        String canonicalKey = canonicalizeComponentKey(componentKey);
        if (canonicalKey.isEmpty()) {
            return false;
        }
        for (String hidden : hiddenKeys) {
            if (hidden == null) {
                continue;
            }
            String canonicalHidden = canonicalizeComponentKey(hidden);
            if (!canonicalHidden.isEmpty() && canonicalKey.equals(canonicalHidden)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns a new list preserving order with null/blank component keys and hidden
     * keys removed; safe for null input list or null hidden set.
     */
    public static List<String> filterHiddenComponents(List<String> componentKeys,
            Set<String> hiddenKeys) {
        List<String> filtered = new ArrayList<>();
        if (componentKeys == null) {
            return filtered;
        }
        for (String key : componentKeys) {
            if (key == null) {
                continue;
            }
            String trimmed = key.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (isHiddenComponent(trimmed, hiddenKeys)) {
                continue;
            }
            filtered.add(trimmed);
        }
        return filtered;
    }

    /** Returns non-null apps whose componentKey is not in hiddenKeys, preserving order. */
    public static List<AppCatalogFilter.AppRecord> visibleApps(
            List<AppCatalogFilter.AppRecord> apps, Set<String> hiddenKeys) {
        List<AppCatalogFilter.AppRecord> visible = new ArrayList<>();
        if (apps == null) {
            return visible;
        }
        for (AppCatalogFilter.AppRecord app : apps) {
            if (app == null) {
                continue;
            }
            if (isHiddenComponent(app.componentKey, hiddenKeys)) {
                continue;
            }
            visible.add(app);
        }
        return visible;
    }

    /** Returns non-null apps whose componentKey is in hiddenKeys, preserving order. */
    public static List<AppCatalogFilter.AppRecord> hiddenApps(
            List<AppCatalogFilter.AppRecord> apps, Set<String> hiddenKeys) {
        List<AppCatalogFilter.AppRecord> hidden = new ArrayList<>();
        if (apps == null || hiddenKeys == null || hiddenKeys.isEmpty()) {
            return hidden;
        }
        for (AppCatalogFilter.AppRecord app : apps) {
            if (app == null) {
                continue;
            }
            if (isHiddenComponent(app.componentKey, hiddenKeys)) {
                hidden.add(app);
            }
        }
        return hidden;
    }

    /**
     * Groups visible apps into an ordered LinkedHashMap keyed by the six standard
     * category ids, then configured custom ids in customCategories order (plus any
     * unknown override ids sorted last). Only non-empty buckets are included and
     * each bucket is sorted alphabetically; hidden apps are excluded.
     */
    public static Map<String, List<AppCatalogFilter.AppRecord>> groupByCategory(
            List<AppCatalogFilter.AppRecord> apps, Map<String, String> overrides,
            Set<String> hiddenKeys,
            List<LauncherConfigModels.CustomCategoryData> customCategories) {
        Map<String, List<AppCatalogFilter.AppRecord>> buckets = new LinkedHashMap<>();
        for (String id : STANDARD_IDS) {
            buckets.put(id, new ArrayList<>());
        }
        if (customCategories != null) {
            for (LauncherConfigModels.CustomCategoryData custom : customCategories) {
                if (custom == null || custom.id == null) {
                    continue;
                }
                String id = custom.id.trim();
                if (!id.isEmpty() && !buckets.containsKey(id)) {
                    buckets.put(id, new ArrayList<>());
                }
            }
        }
        Map<String, List<AppCatalogFilter.AppRecord>> extras = new TreeMap<>();
        if (apps != null) {
            for (AppCatalogFilter.AppRecord app : apps) {
                if (app == null) {
                    continue;
                }
                if (isHiddenComponent(app.componentKey, hiddenKeys)) {
                    continue;
                }
                String id = resolveCategoryId(app.categoryInt, app.packageName, app.label,
                    app.componentKey, overrides);
                if (id == null) {
                    id = "utilities";
                }
                List<AppCatalogFilter.AppRecord> bucket = buckets.get(id);
                if (bucket == null) {
                    bucket = extras.get(id);
                    if (bucket == null) {
                        bucket = new ArrayList<>();
                        extras.put(id, bucket);
                    }
                }
                bucket.add(app);
            }
        }
        Map<String, List<AppCatalogFilter.AppRecord>> result = new LinkedHashMap<>();
        for (Map.Entry<String, List<AppCatalogFilter.AppRecord>> entry : buckets.entrySet()) {
            if (!entry.getValue().isEmpty()) {
                result.put(entry.getKey(),
                    AppCatalogFilter.sortAlphabetically(entry.getValue()));
            }
        }
        for (Map.Entry<String, List<AppCatalogFilter.AppRecord>> entry : extras.entrySet()) {
            if (!entry.getValue().isEmpty()) {
                result.put(entry.getKey(),
                    AppCatalogFilter.sortAlphabetically(entry.getValue()));
            }
        }
        return result;
    }

    private static boolean containsAny(String haystack, String[] keywords) {
        for (String keyword : keywords) {
            if (matchesKeyword(haystack, keyword)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesKeyword(String haystack, String keyword) {
        if (keyword.length() <= 3) {
            int from = 0;
            while (from <= haystack.length() - keyword.length()) {
                int index = haystack.indexOf(keyword, from);
                if (index < 0) {
                    return false;
                }
                int end = index + keyword.length();
                boolean leftBoundary = index == 0 || !isAsciiAlnum(haystack.charAt(index - 1));
                boolean rightBoundary = end == haystack.length()
                    || !isAsciiAlnum(haystack.charAt(end));
                if (leftBoundary && rightBoundary) {
                    return true;
                }
                from = index + 1;
            }
            return false;
        }
        return haystack.indexOf(keyword) >= 0;
    }

    private static boolean isAsciiAlnum(char ch) {
        return (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')
            || (ch >= '0' && ch <= '9');
    }

    private static int fnv1a32(String value) {
        int hash = 0x811C9DC5;
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            hash ^= (ch & 0xFF);
            hash *= 0x01000193;
        }
        return hash;
    }
}
