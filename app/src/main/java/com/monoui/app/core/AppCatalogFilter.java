package com.monoui.app.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java app catalog search, sorting, bucket headers, and favorite management.
 * Zero Android imports so all ranking and cap rules are JVM-testable.
 */
public final class AppCatalogFilter {

    public static final int MAX_FAVORITES = 6;

    private static final Comparator<AppRecord> ALPHABETICAL =
        (left, right) -> {
            int labelCompare = left.normalizedLabel.compareTo(right.normalizedLabel);
            if (labelCompare != 0) {
                return labelCompare;
            }
            return left.componentKey.compareTo(right.componentKey);
        };

    private AppCatalogFilter() {
    }

    /** Immutable launcher entry with a deterministic package/class component key. */
    public static final class AppRecord {
        public final String packageName;
        public final String className;
        public final String label;
        public final String componentKey;
        /** Android ApplicationInfo.category int, or -1 when unavailable/undefined. */
        public final int categoryInt;
        private final String normalizedLabel;

        public AppRecord(String packageName, String className, String label) {
            this(packageName, className, label, -1);
        }

        public AppRecord(String packageName, String className, String label, int categoryInt) {
            this.packageName = packageName != null ? packageName : "";
            this.className = className != null ? className : "";
            String safeLabel = label != null ? label : "";
            this.label = safeLabel;
            this.componentKey = this.packageName + "/" + this.className;
            this.categoryInt = categoryInt;
            this.normalizedLabel = safeLabel.trim().toLowerCase(Locale.ROOT);
        }

        public AppRecord(String packageName, String className, String label, String componentKey) {
            this(packageName, className, label, -1);
            if (componentKey != null && !componentKey.equals(this.componentKey)) {
                // Preserve the documented package/class format; callers should not inject arbitrary keys.
                throw new IllegalArgumentException(
                    "componentKey must equal packageName + \"/\" + className");
            }
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof AppRecord)) {
                return false;
            }
            AppRecord that = (AppRecord) other;
            return componentKey.equals(that.componentKey);
        }

        @Override
        public int hashCode() {
            return componentKey.hashCode();
        }

        @Override
        public String toString() {
            return label + " (" + componentKey + ")";
        }
    }

    /** Result of toggling a favorite, including whether the six-item cap is full. */
    public static final class ToggleResult {
        public final List<String> favorites;
        public final boolean changed;
        public final boolean full;

        private ToggleResult(List<String> favorites, boolean changed, boolean full) {
            this.favorites = Collections.unmodifiableList(new ArrayList<>(favorites));
            this.changed = changed;
            this.full = full;
        }
    }

    /** Returns a new list sorted case-insensitively by label, then componentKey. */
    public static List<AppRecord> sortAlphabetically(List<AppRecord> apps) {
        if (apps == null || apps.isEmpty()) {
            return new ArrayList<>();
        }
        List<AppRecord> copy = new ArrayList<>();
        for (AppRecord app : apps) {
            if (app != null) {
                copy.add(app);
            }
        }
        Collections.sort(copy, ALPHABETICAL);
        return copy;
    }

    /** Drops MonoUI's own package so the drawer never offers a redundant launcher loop. */
    public static List<AppRecord> excludePackage(List<AppRecord> apps, String selfPackage) {
        List<AppRecord> result = new ArrayList<>();
        if (apps == null) {
            return result;
        }
        boolean exclude = selfPackage != null && !selfPackage.isEmpty();
        for (AppRecord app : apps) {
            if (app == null) {
                continue;
            }
            if (exclude && selfPackage.equals(app.packageName)) {
                continue;
            }
            result.add(app);
        }
        return result;
    }

    /**
     * Case-insensitive substring filter ranked prefix first, then word-boundary,
     * then mid-word substring, with alphabetical tie-breaking. Empty query returns
     * the full alphabetically sorted catalog.
     */
    public static List<AppRecord> filterByQuery(List<AppRecord> apps, String rawQuery) {
        List<AppRecord> sorted = sortAlphabetically(apps);
        if (rawQuery == null) {
            return sorted;
        }
        String query = rawQuery.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) {
            return sorted;
        }
        List<RankedRecord> matches = new ArrayList<>();
        for (AppRecord app : sorted) {
            int rank = matchRank(app.normalizedLabel, query);
            if (rank >= 0) {
                matches.add(new RankedRecord(app, rank));
            }
        }
        Collections.sort(matches, (left, right) -> {
            int rankCompare = Integer.compare(left.rank, right.rank);
            if (rankCompare != 0) {
                return rankCompare;
            }
            return ALPHABETICAL.compare(left.record, right.record);
        });
        List<AppRecord> result = new ArrayList<>(matches.size());
        for (RankedRecord match : matches) {
            result.add(match.record);
        }
        return result;
    }

    /**
     * Hidden-aware query filter: excludes hidden component keys first, then applies
     * the standard ranked search ordering.
     */
    public static List<AppRecord> filterByQuery(List<AppRecord> apps, String rawQuery,
            Set<String> hiddenKeys) {
        List<AppRecord> visible = new ArrayList<>();
        if (apps != null) {
            for (AppRecord app : apps) {
                if (app == null) {
                    continue;
                }
                if (AppCategorizer.isHiddenComponent(app.componentKey, hiddenKeys)) {
                    continue;
                }
                visible.add(app);
            }
        }
        return filterByQuery(visible, rawQuery);
    }

    /**
     * Returns alphabetically sorted non-hidden apps whose resolved category id
     * (override map first, then AppCategorizer heuristic/ApplicationInfo category)
     * matches categoryId. Null/blank categoryId or null apps yields an empty list.
     */
    public static List<AppRecord> filterByCategory(List<AppRecord> apps,
            Map<String, String> categoryByKey, String categoryId, Set<String> hiddenKeys) {
        List<AppRecord> result = new ArrayList<>();
        if (apps == null || categoryId == null) {
            return result;
        }
        String target = categoryId.trim();
        if (target.isEmpty()) {
            return result;
        }
        for (AppRecord app : apps) {
            if (app == null) {
                continue;
            }
            if (AppCategorizer.isHiddenComponent(app.componentKey, hiddenKeys)) {
                continue;
            }
            String resolved = AppCategorizer.resolveCategoryId(
                app.categoryInt, app.packageName, app.label, app.componentKey, categoryByKey);
            if (resolved != null && resolved.trim().equalsIgnoreCase(target)) {
                result.add(app);
            }
        }
        return sortAlphabetically(result);
    }

    private static int matchRank(String normalizedLabel, String query) {
        int index = normalizedLabel.indexOf(query);
        if (index < 0) {
            return -1;
        }
        if (index == 0) {
            return 0;
        }
        char previous = normalizedLabel.charAt(index - 1);
        if (!Character.isLetterOrDigit(previous)) {
            return 1;
        }
        return 2;
    }

    /**
     * Returns the uppercase ASCII first letter A-Z for the label, or "#" for digits,
     * symbols, non-ASCII starts, or empty/null labels.
     */
    public static String bucketHeaderFor(String label) {
        if (label == null) {
            return "#";
        }
        String trimmed = label.trim();
        if (trimmed.isEmpty()) {
            return "#";
        }
        char first = trimmed.charAt(0);
        if ((first >= 'a' && first <= 'z') || (first >= 'A' && first <= 'Z')) {
            return String.valueOf(Character.toUpperCase(first));
        }
        return "#";
    }

    /**
     * Deduplicates favorite component keys preserving insertion order, drops blank
     * or uninstalled keys, and caps the result at maxCount.
     */
    public static List<String> normalizeFavorites(List<String> keys, Set<String> installedKeys,
            int maxCount) {
        List<String> result = new ArrayList<>();
        if (keys == null || installedKeys == null || installedKeys.isEmpty() || maxCount <= 0) {
            return result;
        }
        Set<String> seen = new HashSet<>();
        for (String key : keys) {
            if (result.size() >= maxCount) {
                break;
            }
            if (key == null) {
                continue;
            }
            String trimmed = key.trim();
            if (trimmed.isEmpty() || !installedKeys.contains(trimmed)) {
                continue;
            }
            if (seen.add(trimmed)) {
                result.add(trimmed);
            }
        }
        return result;
    }

    /**
     * Reconciles favorites after a catalog refresh. A failed catalog load must
     * never drop or overwrite favorites; a successful load normalizes against
     * installed keys and enforces the cap.
     */
    public static List<String> normalizeFavoritesOnCatalogResult(List<String> keys,
            Set<String> installedKeys, boolean loadSucceeded, int maxCount) {
        if (!loadSucceeded) {
            List<String> preserved = new ArrayList<>();
            if (keys != null) {
                for (String key : keys) {
                    if (key != null) {
                        preserved.add(key);
                    }
                }
            }
            return preserved;
        }
        return normalizeFavorites(keys, installedKeys, maxCount);
    }

    /**
     * Removes the key when present; otherwise appends it if below maxCount. Returns
     * an immutable copy plus full/changed flags; never mutates the caller's list.
     */
    public static ToggleResult toggleFavorite(List<String> current, String key, int maxCount) {
        List<String> copy = new ArrayList<>();
        if (current != null) {
            for (String entry : current) {
                if (entry != null && !entry.trim().isEmpty()) {
                    copy.add(entry.trim());
                }
            }
        }
        if (key == null || key.trim().isEmpty()) {
            return new ToggleResult(copy, false, maxCount <= 0 || copy.size() >= maxCount);
        }
        String normalizedKey = key.trim();
        boolean removedAny = false;
        for (int i = copy.size() - 1; i >= 0; i--) {
            if (normalizedKey.equals(copy.get(i))) {
                copy.remove(i);
                removedAny = true;
            }
        }
        if (removedAny) {
            return new ToggleResult(copy, true, maxCount > 0 && copy.size() >= maxCount);
        }
        if (maxCount <= 0 || copy.size() >= maxCount) {
            return new ToggleResult(copy, false, true);
        }
        copy.add(normalizedKey);
        return new ToggleResult(copy, true, copy.size() >= maxCount);
    }

    private static final class RankedRecord {
        final AppRecord record;
        final int rank;

        RankedRecord(AppRecord record, int rank) {
            this.record = record;
            this.rank = rank;
        }
    }
}
